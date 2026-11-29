package com.shenselstudio.mesa.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Base64OutputStream
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.ln
import kotlin.math.pow

object MediaUtils {

    const val MAX_SIZE_BYTES = 20L * 1024 * 1024
    private const val MAX_IMAGE_DIMENSION = 1920
    private const val JPEG_QUALITY = 85

    data class FileInfo(
        val uri: Uri,
        val name: String,
        val mime: String,
        val size: Long
    )

    fun getFileInfo(context: Context, uri: Uri): FileInfo? {
        return try {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            var name = "file"
            var size = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (c.moveToFirst()) {
                    if (nameIdx >= 0) name = c.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = c.getLong(sizeIdx)
                }
            }
            FileInfo(uri, name, mime, size)
        } catch (e: Exception) {
            null
        }
    }

    fun encodeToBase64(context: Context, uri: Uri, mime: String): String? {
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val byteStream = ByteArrayOutputStream()
            val encoder = Base64OutputStream(byteStream, Base64.NO_WRAP)
            val buffer = ByteArray(64 * 1024)
            var read: Int
            while (input.read(buffer).also { read = it } > 0) {
                encoder.write(buffer, 0, read)
            }
            encoder.close()
            input.close()
            val body = byteStream.toString("UTF-8")
            "data:$mime;base64,$body"
        } catch (e: OutOfMemoryError) {
            try { System.gc() } catch (t: Throwable) {}
            null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun encodeToBase64WithCompression(
        context: Context,
        uri: Uri,
        mime: String
    ): String? {
        return when {
            mime.startsWith("image/") ->
                withContext(Dispatchers.IO) { compressImageForSend(context, uri) }

            mime.startsWith("video/") -> {
                val info = getFileInfo(context, uri) ?: return null
                if (info.size <= MAX_SIZE_BYTES) {
                    withContext(Dispatchers.IO) { encodeToBase64(context, uri, mime) }
                } else {
                    val compressed = VideoCompressor.compress(context, uri, MAX_SIZE_BYTES)
                        ?: return null
                    val cinfo = getFileInfo(context, compressed)
                    if (cinfo == null || cinfo.size > MAX_SIZE_BYTES) {
                        if (compressed.scheme == "file") {
                            try { File(compressed.path!!).delete() } catch (e: Exception) {}
                        }
                        null
                    } else {
                        val r = withContext(Dispatchers.IO) {
                            encodeToBase64(context, compressed, mime)
                        }
                        if (compressed.scheme == "file") {
                            try { File(compressed.path!!).delete() } catch (e: Exception) {}
                        }
                        r
                    }
                }
            }

            else -> {
                val info = getFileInfo(context, uri) ?: return null
                if (info.size > MAX_SIZE_BYTES) return null
                withContext(Dispatchers.IO) { encodeToBase64(context, uri, mime) }
            }
        }
    }

    fun compressImageForSend(context: Context, uri: Uri): String? {
        return try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > MAX_IMAGE_DIMENSION ||
                bounds.outHeight / sample > MAX_IMAGE_DIMENSION
            ) {
                sample *= 2
            }

            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null

            val oriented = applyExifOrientation(context, uri, decoded)
            val scaled = scaleIfNeeded(oriented, MAX_IMAGE_DIMENSION)

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            val bytes = out.toByteArray()

            if (scaled !== oriented) scaled.recycle()
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()

            "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (e: OutOfMemoryError) {
            try { System.gc() } catch (t: Throwable) {}
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val exif = context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream)
            } ?: return bitmap
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
                else -> return bitmap
            }
            val result = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (result !== bitmap) bitmap.recycle()
            result
        } catch (e: Exception) {
            bitmap
        }
    }

    private fun scaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val scale = maxDim.toFloat() / maxSide
        val newW = (bitmap.width * scale).toInt()
        val newH = (bitmap.height * scale).toInt()
        return Bitmap.createScaledBitmap(
            bitmap,
            if (newW < 1) 1 else newW,
            if (newH < 1) 1 else newH,
            true
        )
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes Б"
        val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(1, 5)
        val pre = "KMGTPE"[exp - 1]
        return String.format("%.1f %cБ", bytes / 1024.0.pow(exp.toDouble()), pre)
    }

    fun detectMediaType(mime: String): String {
        return when {
            mime.startsWith("image/") -> "image"
            mime.startsWith("video/") -> "video"
            mime.startsWith("audio/") -> "audio"
            else -> "document"
        }
    }

    fun mediaPreviewLabel(mediaType: String?): String {
        return when (mediaType) {
            "image" -> "Изображение"
            "video" -> "Видео"
            "audio" -> "Аудио"
            "voice" -> "Голосовое"
            else -> "Файл"
        }
    }

    fun mediaFileFor(context: Context, url: String): File {
        val dir = File(context.filesDir, "media")
        dir.mkdirs()
        val hash = hashOf(url)
        val ext = url.substringAfterLast('.', "bin")
        return File(dir, "$hash.$ext")
    }

    fun isImageOrVideo(mime: String): Boolean {
        return mime.startsWith("image/") || mime.startsWith("video/")
    }

    private fun hashOf(str: String): String {
        val md = java.security.MessageDigest.getInstance("MD5")
        val bytes = md.digest(str.toByteArray())
        val sb = StringBuilder()
        bytes.forEach { b -> sb.append(String.format("%02x", b)) }
        return sb.toString()
    }
}