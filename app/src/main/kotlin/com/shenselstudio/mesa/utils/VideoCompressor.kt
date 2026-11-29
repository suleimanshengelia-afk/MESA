package com.shenselstudio.mesa.utils

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

object VideoCompressor {
    private const val TAG = "VideoCompressor"

    suspend fun compress(context: Context, inputUri: Uri, targetBytes: Long): Uri? =
        withContext(Dispatchers.IO) {
            try {
                val durationMs = readDurationMs(context, inputUri)
                if (durationMs <= 0L) return@withContext null

                val targetBitrateBps = ((targetBytes * 8L * 850L) / (durationMs * 1000L))
                    .coerceIn(150_000L, 8_000_000L)

                val outputFile = File(
                    context.cacheDir,
                    "compressed_${System.currentTimeMillis()}.mp4"
                )

                val encoderSettings = VideoEncoderSettings.Builder()
                    .setBitrate(targetBitrateBps.toInt())
                    .build()

                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(encoderSettings)
                    .build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .build()

                val mediaItem = MediaItem.fromUri(inputUri)

                val success: Boolean = suspendCancellableCoroutine { cont ->
                    transformer.addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(true)
                        }
                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exception: ExportException
                        ) {
                            Log.e(TAG, "Transformer error: ${exception.message}", exception)
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    try {
                        transformer.start(mediaItem, outputFile.absolutePath)
                    } catch (e: Exception) {
                        Log.e(TAG, "start error: ${e.message}", e)
                        if (cont.isActive) cont.resume(false)
                    }
                }

                if (!success || !outputFile.exists() || outputFile.length() <= 0L) {
                    outputFile.delete()
                    return@withContext null
                }
                Uri.fromFile(outputFile)
            } catch (e: Throwable) {
                Log.e(TAG, "compress: ${e.message}", e)
                null
            }
        }

    private fun readDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (_: Exception) { 0L }
        finally { try { retriever.release() } catch (_: Exception) {} }
    }
}