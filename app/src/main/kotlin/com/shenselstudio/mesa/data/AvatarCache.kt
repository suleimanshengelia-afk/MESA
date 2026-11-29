package com.shenselstudio.mesa.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object AvatarCache {
    private const val DIR_NAME = "avatars"

    // Ключевое изменение: per-key state, а не единый Map
    private val bitmaps = mutableStateMapOf<String, Bitmap>()

    private fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun fileNameFor(url: String): String {
        val md = MessageDigest.getInstance("MD5")
        val bytes = md.digest(url.toByteArray())
        val sb = StringBuilder()
        bytes.forEach { sb.append(String.format("%02x", it)) }
        return sb.toString() + ".img"
    }

    fun getFromMemory(url: String): Bitmap? = bitmaps[url]

    suspend fun load(context: Context, url: String): Bitmap? {
        if (url.isEmpty()) return null
        bitmaps[url]?.let { return it }

        val file = File(dir(context), fileNameFor(url))

        if (file.exists()) {
            val bmp = withContext(Dispatchers.IO) {
                try { BitmapFactory.decodeFile(file.absolutePath) } catch (_: Exception) { null }
            }
            if (bmp != null) {
                bitmaps[url] = bmp
                return bmp
            }
        }

        val bmp = withContext(Dispatchers.IO) {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                conn.doInput = true
                val input = conn.inputStream
                val bytes = input.readBytes()
                input.close()
                file.writeBytes(bytes)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) { null }
        }

        if (bmp != null) {
            bitmaps[url] = bmp
        }
        return bmp
    }

    fun clear(context: Context) {
        bitmaps.clear()
        try {
            dir(context).listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {}
    }

    fun sizeOnDisk(context: Context): Long {
        var total = 0L
        try {
            dir(context).listFiles()?.forEach { total += it.length() }
        } catch (_: Exception) {}
        return total
    }
}