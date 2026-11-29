package com.shenselstudio.mesa.utils

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.shenselstudio.mesa.data.ChatMessage
import com.shenselstudio.mesa.data.MessageType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Экспорт истории чата в .txt (или .json) в Download/MESA/Exports/.
 */
object ChatExporter {

    private const val TAG = "ChatExporter"
    const val ROOT_FOLDER = "MESA"
    const val SUB_FOLDER = "Exports"

    enum class Format { TXT, JSON }

    /**
     * Экспортирует список сообщений чата.
     *
     * @return имя файла при успехе, null при ошибке.
     */
    suspend fun export(
        context: Context,
        chatName: String,
        messages: List<ChatMessage>,
        format: Format = Format.TXT
    ): String? = withContext(Dispatchers.IO) {
        try {
            val safeName = sanitizeFileName(chatName).ifBlank { "chat" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "${safeName}_$stamp.${if (format == Format.JSON) "json" else "txt"}"
            val content = when (format) {
                Format.TXT -> buildTextExport(chatName, messages)
                Format.JSON -> buildJsonExport(chatName, messages)
            }
            val mime = if (format == Format.JSON) "application/json" else "text/plain"

            val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(context, fileName, content, mime)
            } else {
                saveViaFile(fileName, content)
            }
            if (ok) fileName else null
        } catch (e: Exception) {
            Log.e(TAG, "export: ${e.message}")
            null
        }
    }

    // ==================== Builders ====================

    private fun buildTextExport(chatName: String, messages: List<ChatMessage>): String {
        val sb = StringBuilder()
        sb.append("Чат: ").append(chatName).append("\n")
        sb.append("Всего сообщений: ").append(messages.size).append("\n")
        sb.append("Экспортировано: ").append(localNow()).append("\n")
        sb.append("========================================\n\n")

        val dayFmt = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        var lastDay: String? = null

        for (m in messages) {
            val date = Date(m.timestamp)
            val day = dayFmt.format(date)
            if (day != lastDay) {
                sb.append("\n=== ").append(day).append(" ===\n\n")
                lastDay = day
            }

            val who = if (m.isMe) "Вы" else (m.senderName.ifBlank { "Собеседник" })
            val time = timeFmt.format(date)
            sb.append("[").append(time).append("] ").append(who).append(": ")

            if (m.isDeleted) {
                sb.append("(сообщение удалено)\n")
                continue
            }

            when (m.type) {
                MessageType.TEXT -> sb.append(m.text.ifBlank { "(пусто)" })
                MessageType.VOICE -> sb.append("[Голосовое ").append(formatDuration(m.durationMs)).append("]")
                MessageType.IMAGE -> sb.append("[Изображение] ").append(m.mediaUrl ?: "")
                MessageType.VIDEO -> sb.append("[Видео] ").append(m.mediaUrl ?: "")
                MessageType.DOCUMENT -> sb.append("[Файл] ")
                    .append(m.fileName ?: "документ")
                    .append(" → ").append(m.mediaUrl ?: "")
                MessageType.LOCATION -> sb.append("[Геолокация] ").append(m.text)
            }
            sb.append("\n")
        }

        sb.append("\n\n--- Конец экспорта ---\n")
        return sb.toString()
    }

    private fun buildJsonExport(chatName: String, messages: List<ChatMessage>): String {
        val arr = org.json.JSONArray()
        for (m in messages) {
            val o = org.json.JSONObject()
            o.put("id", m.id)
            o.put("serverId", m.serverId)
            o.put("chatId", m.chatId)
            o.put("isMe", m.isMe)
            o.put("senderId", m.senderId)
            o.put("senderName", m.senderName)
            o.put("senderPhone", m.senderPhone)
            o.put("type", m.type.name)
            o.put("text", m.text)
            o.put("timestamp", m.timestamp)
            o.put("timestampIso", isoUtc(m.timestamp))
            o.put("durationMs", m.durationMs)
            o.put("audioPath", m.audioPath ?: "")
            o.put("mediaUrl", m.mediaUrl ?: "")
            o.put("mediaType", m.mediaType ?: "")
            o.put("fileName", m.fileName ?: "")
            o.put("fileSize", m.fileSize)
            o.put("status", m.status.name)
            o.put("editedAt", m.editedAt)
            o.put("isDeleted", m.isDeleted)
            arr.put(o)
        }
        val root = org.json.JSONObject().apply {
            put("chatName", chatName)
            put("exportedAt", isoUtc(System.currentTimeMillis()))
            put("messages", arr)
        }
        return root.toString(2)
    }

    // ==================== Helpers ====================

    private fun saveViaMediaStore(context: Context, fileName: String, content: String, mime: String): Boolean {
        val resolver = context.contentResolver
        val relative = "${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/$SUB_FOLDER"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri: Uri = try {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        } catch (e: Exception) {
            Log.e(TAG, "MediaStore.insert: ${e.message}")
            return false
        }
        return try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: run {
                resolver.delete(uri, null, null); return false
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (e: Exception) {
            Log.e(TAG, "MediaStore.write: ${e.message}")
            try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            false
        }
    }

    private fun saveViaFile(fileName: String, content: String): Boolean {
        return try {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "$ROOT_FOLDER/$SUB_FOLDER"
            )
            dir.mkdirs()
            val f = uniqueFile(dir, fileName)
            f.writeText(content, Charsets.UTF_8)
            true
        } catch (e: Exception) {
            Log.e(TAG, "saveViaFile: ${e.message}")
            false
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var f = File(dir, name)
        var i = 1
        while (f.exists()) {
            f = File(dir, "$base ($i)$ext")
            i++
        }
        return f
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim().take(40)
    }

    private fun localNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return sdf.format(Date())
    }

    private fun isoUtc(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }

    private fun formatDuration(ms: Long): String {
        val s = (ms / 1000).toInt()
        return "%02d:%02d".format(s / 60, s % 60)
    }
}