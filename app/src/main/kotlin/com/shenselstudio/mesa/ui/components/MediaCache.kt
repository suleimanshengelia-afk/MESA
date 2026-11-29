package com.shenselstudio.mesa.ui.components

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object MediaCache {
    /** url -> локальный File */
    var downloaded by mutableStateOf<Map<String, File>>(emptyMap())
        private set

    suspend fun ensureDownloaded(context: Context, url: String): File? {
        downloaded[url]?.let { if (it.exists()) return it }

        val dir = File(context.filesDir, "media").apply { mkdirs() }
        val name = hashOf(url) + "." + url.substringAfterLast('.', "bin")
        val file = File(dir, name)
        if (file.exists() && file.length() > 0) {
            downloaded = downloaded + (url to file)
            return file
        }

        val result = withContext(Dispatchers.IO) {
            try {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.doInput = true
                val input = conn.inputStream
                val bytes = input.readBytes()
                input.close()
                file.writeBytes(bytes)
                file
            } catch (_: Exception) { null }
        }
        if (result != null) downloaded = downloaded + (url to result)
        return result
    }

    private fun hashOf(str: String): String {
        val md = java.security.MessageDigest.getInstance("MD5")
        val bytes = md.digest(str.toByteArray())
        val sb = StringBuilder()
        bytes.forEach { sb.append(String.format("%02x", it)) }
        return sb.toString()
    }

    fun clear(context: Context) {
        downloaded = emptyMap()
        try {
            File(context.filesDir, "media").listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {}
    }

    fun sizeOnDisk(context: Context): Long {
        var total = 0L
        try {
            File(context.filesDir, "media").listFiles()?.forEach { total += it.length() }
        } catch (_: Exception) {}
        return total
    }
}