package com.shenselstudio.mesa.utils

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Фасад над PlaybackService. Compose-экраны читают состояние
 * напрямую из PlaybackService (там mutableStateOf).
 */
object AudioPlayerHelper {

    fun toggle(
        context: Context,
        messageId: String,
        file: File,
        chatId: Int,
        peerName: String,
        hintDurationMs: Long
    ) {
        val currently = PlaybackService.currentlyPlayingId
        val playing = PlaybackService.isPlaying
        when {
            currently == messageId && playing -> PlaybackService.pause(context)
            currently == messageId -> PlaybackService.resume(context)
            else -> PlaybackService.play(
                context = context,
                messageId = messageId,
                filePath = file.absolutePath,
                chatId = chatId,
                peerName = peerName,
                hintTotalMs = hintDurationMs
            )
        }
    }

    fun stop(context: Context) {
        PlaybackService.stop(context)
    }

    /**
     * Если url — http(s), скачивает в filesDir/voice/ и возвращает локальный File.
     * Если локальный путь — возвращает File как есть.
     * Блокирующий — вызывать из Dispatchers.IO.
     */
    fun downloadIfNeeded(context: Context, url: String): File? {
        if (url.isEmpty()) return null
        if (!url.startsWith("http")) {
            val f = File(url)
            return if (f.exists()) f else null
        }
        return try {
            val dir = File(context.filesDir, "voice").apply { mkdirs() }
            val filename = hashOf(url) + ".audio"
            val local = File(dir, filename)
            if (local.exists() && local.length() > 0) return local

            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.doInput = true
            val input = conn.inputStream
            val bytes = input.readBytes()
            input.close()
            local.writeBytes(bytes)
            local
        } catch (_: Exception) {
            null
        }
    }

    private fun hashOf(str: String): String {
        val md = MessageDigest.getInstance("MD5")
        val bytes = md.digest(str.toByteArray())
        val sb = StringBuilder()
        bytes.forEach { sb.append(String.format("%02x", it)) }
        return sb.toString()
    }
}