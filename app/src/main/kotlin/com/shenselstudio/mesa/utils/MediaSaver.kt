package com.shenselstudio.mesa.utils

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.shenselstudio.mesa.data.ChatMessage
import com.shenselstudio.mesa.data.MediaKind
import com.shenselstudio.mesa.data.MediaSaverPrefs
import com.shenselstudio.mesa.data.MessageType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

/**
 * Сохраняет вложения из чатов в публичную папку
 * Download/MESA/{Pictures|Documents|Audio|Video|Other}.
 *
 * На Android 10+ (API 29+) используется MediaStore.Downloads — обычная
 * запись файлов в общий Download запрещена scoped storage.
 * На API < 29 используется обычный File IO + Environment.getExternalStoragePublicDirectory.
 *
 * Логика автосохранения опирается на MediaSaverPrefs: правила по мобильной
 * сети / Wi-Fi / роумингу и по типу медиа (Фото / Аудио / Видео / Документы).
 */
object MediaSaver {

    private const val TAG = "MediaSaver"
    private const val PREFS = "mesa_media_saver_v1"
    private const val KEY_SAVED = "saved_keys"

    const val ROOT_FOLDER = "MESA"
    const val SUB_PICTURES = "Pictures"
    const val SUB_DOCUMENTS = "Documents"
    const val SUB_AUDIO = "Audio"
    const val SUB_VIDEO = "Video"
    const val SUB_OTHER = "Other"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var appContext: Context? = null

    /** Ключи уже сохранённых файлов — "chatId:messageId". */
    private val savedKeys = Collections.synchronizedSet(mutableSetOf<String>())

    /** Ключи, которые сейчас скачиваются (защита от параллельного дублирования). */
    private val inFlight = Collections.synchronizedSet(mutableSetOf<String>())

    // ==================== Init ====================

    fun init(context: Context) {
        appContext = context.applicationContext
        loadSaved()
        ensureFolders()
    }

    private fun loadSaved() {
        val ctx = appContext ?: return
        try {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_SAVED, null) ?: return
            val arr = JSONArray(raw)
            synchronized(savedKeys) {
                for (i in 0 until arr.length()) savedKeys.add(arr.getString(i))
            }
        } catch (_: Exception) {}
    }

    private fun persistSaved() {
        val ctx = appContext ?: return
        try {
            val arr = JSONArray()
            synchronized(savedKeys) { savedKeys.forEach { arr.put(it) } }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_SAVED, arr.toString()).apply()
        } catch (_: Exception) {}
    }

    /** Создаёт Download/MESA/ и все подпапки. */
    private fun ensureFolders() {
        val ctx = appContext ?: return
        try {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
            )
            val root = File(downloadsDir, ROOT_FOLDER).apply { mkdirs() }
            File(root, SUB_PICTURES).mkdirs()
            File(root, SUB_DOCUMENTS).mkdirs()
            File(root, SUB_AUDIO).mkdirs()
            File(root, SUB_VIDEO).mkdirs()
            File(root, SUB_OTHER).mkdirs()
        } catch (e: Exception) {
            Log.e(TAG, "ensureFolders: ${e.message}")
        }
    }

    // ==================== Public API ====================

    /**
     * Запускает автосохранение новых медиа из чата.
     * Проверяет текущую сеть (Wi-Fi / мобильный / роуминг) и правила
     * из MediaSaverPrefs — для каждого типа медиа отдельно.
     */
    fun saveFromMessages(context: Context, chatId: Int, messages: List<ChatMessage>) {
        if (messages.isEmpty()) return
        appContext = context.applicationContext

        val net = NetworkUtils.current(context)
        if (!net.isConnected) return

        for (msg in messages) {
            val kind = mapMessageKind(msg) ?: continue
            if (!MediaSaverPrefs.shouldAutoDownload(
                    kind = kind,
                    isWifi = net.isWifi,
                    isRoaming = net.isRoaming
                )) continue
            tryScheduleSave(chatId, msg)
        }
    }

    /**
     * Ручное сохранение одного сообщения — по кнопке пользователя.
     * Игнорирует настройки сети и типов, но при успехе показывает уведомление.
     *
     * @return подпапка, куда сохранён файл, или null при ошибке.
     */
    suspend fun saveSingle(context: Context, chatId: Int, msg: ChatMessage): String? {
        appContext = context.applicationContext
        val (remoteUrl, suggestedName) = resolveRemote(msg) ?: return null
        return try {
            val sub = downloadAndSave(context, remoteUrl, suggestedName, msg)
            if (sub != null) {
                savedKeys.add("$chatId:${msg.id}")
                persistSaved()
            }
            sub
        } catch (e: Exception) {
            Log.e(TAG, "saveSingle: ${e.message}")
            null
        }
    }

    /** Очищает историю уже сохранённых — используется при logout. */
    fun clearHistory(context: Context) {
        savedKeys.clear()
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (_: Exception) {}
    }

    // ==================== Internal ====================

    /** Приводит тип сообщения к MediaKind (используется для проверки правил). */
    private fun mapMessageKind(msg: ChatMessage): MediaKind? = when (msg.type) {
        MessageType.IMAGE -> MediaKind.PHOTO
        MessageType.VIDEO -> MediaKind.VIDEO
        MessageType.VOICE -> MediaKind.AUDIO
        MessageType.DOCUMENT -> MediaKind.DOCUMENT
        else -> null
    }

    private fun tryScheduleSave(chatId: Int, msg: ChatMessage) {
        if (msg.isDeleted) return
        val (remoteUrl, suggestedName) = resolveRemote(msg) ?: return

        val key = "$chatId:${msg.id}"
        if (savedKeys.contains(key)) return
        if (!inFlight.add(key)) return

        val ctx = appContext ?: run { inFlight.remove(key); return }

        scope.launch {
            try {
                val sub = downloadAndSave(ctx, remoteUrl, suggestedName, msg)
                if (sub != null) {
                    savedKeys.add(key)
                    persistSaved()
                }
            } catch (e: Exception) {
                Log.e(TAG, "save ${msg.id}: ${e.message}")
            } finally {
                inFlight.remove(key)
            }
        }
    }

    private fun resolveRemote(msg: ChatMessage): Pair<String, String>? {
        return when (msg.type) {
            MessageType.IMAGE -> {
                val u = msg.mediaUrl?.takeIf { it.isNotBlank() } ?: return null
                u to (msg.fileName ?: ("image_${System.currentTimeMillis()}${guessExt(u, "jpg")}"))
            }
            MessageType.VIDEO -> {
                val u = msg.mediaUrl?.takeIf { it.isNotBlank() } ?: return null
                u to (msg.fileName ?: ("video_${System.currentTimeMillis()}${guessExt(u, "mp4")}"))
            }
            MessageType.DOCUMENT -> {
                val u = msg.mediaUrl?.takeIf { it.isNotBlank() } ?: return null
                u to (msg.fileName ?: ("document_${System.currentTimeMillis()}${guessExt(u, "bin")}"))
            }
            MessageType.VOICE -> {
                val u = msg.audioPath?.takeIf { it.isNotBlank() && it.startsWith("http") } ?: return null
                u to ("voice_${System.currentTimeMillis()}.m4a")
            }
            MessageType.LOCATION, MessageType.TEXT -> null
        }
    }

    private fun guessExt(url: String, fallback: String): String {
        val ext = url.substringAfterLast('.', "")
            .substringBefore('?')
            .substringBefore('#')
            .lowercase()
        return if (ext.isNotEmpty() && ext.length <= 5) ".$ext" else ".$fallback"
    }

    /** Возвращает имя подпапки при успехе, null при ошибке. */
    private suspend fun downloadAndSave(
        ctx: Context,
        url: String,
        fileName: String,
        msg: ChatMessage
    ): String? {
        val tmp = File(ctx.cacheDir, "dl_${System.currentTimeMillis()}_$fileName")

        val ok = try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.doInput = true
            conn.inputStream.use { input ->
                tmp.outputStream().use { out -> input.copyTo(out) }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "download: ${e.message}")
            false
        }

        if (!ok || !tmp.exists() || tmp.length() <= 0) {
            tmp.delete()
            return null
        }

        val sub = resolveSubFolder(fileName, msg)
        val mime = resolveMime(fileName, msg)

        val saved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(ctx, tmp, sub, mime)
        } else {
            saveViaFile(tmp, sub)
        }
        tmp.delete()
        return if (saved) sub else null
    }

    private fun resolveSubFolder(fileName: String, msg: ChatMessage): String {
        when (msg.type) {
            MessageType.IMAGE -> return SUB_PICTURES
            MessageType.VIDEO -> return SUB_VIDEO
            MessageType.VOICE -> return SUB_AUDIO
            else -> Unit
        }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif",
            "tiff", "tif", "svg" -> SUB_PICTURES

            "mp4", "avi", "mkv", "wmv", "3gp", "mov", "flv",
            "webm", "m4v", "mpeg", "mpg", "ts" -> SUB_VIDEO

            "mp3", "wav", "wma", "aac", "ogg", "flac", "m4a",
            "opus", "amr", "aiff", "ac3" -> SUB_AUDIO

            "pdf", "doc", "docx", "odt", "xls", "xlsx", "ods",
            "ppt", "pptx", "odp", "txt", "rtf", "csv", "md",
            "json", "xml", "html", "htm", "epub" -> SUB_DOCUMENTS

            else -> SUB_OTHER
        }
    }

    private fun resolveMime(fileName: String, msg: ChatMessage): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "webp" -> "image/webp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "svg" -> "image/svg+xml"
            "tif", "tiff" -> "image/tiff"

            "mp4" -> "video/mp4"
            "avi" -> "video/x-msvideo"
            "mkv" -> "video/x-matroska"
            "wmv" -> "video/x-ms-wmv"
            "3gp" -> "video/3gpp"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "m4v" -> "video/x-m4v"
            "mpeg", "mpg" -> "video/mpeg"

            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "wma" -> "audio/x-ms-wma"
            "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            "flac" -> "audio/flac"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            "amr" -> "audio/amr"

            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "odp" -> "application/vnd.oasis.opendocument.presentation"
            "txt" -> "text/plain"
            "rtf" -> "application/rtf"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "html", "htm" -> "text/html"
            "epub" -> "application/epub+zip"
            "zip" -> "application/zip"
            "rar" -> "application/vnd.rar"
            "7z" -> "application/x-7z-compressed"
            "tar" -> "application/x-tar"
            "gz" -> "application/gzip"

            else -> msg.mediaType?.let { mt ->
                when (mt) {
                    "image" -> "image/*"
                    "video" -> "video/*"
                    "audio" -> "audio/*"
                    else -> "application/octet-stream"
                }
            } ?: "application/octet-stream"
        }
    }

    private fun saveViaMediaStore(ctx: Context, src: File, sub: String, mime: String): Boolean {
        val resolver = ctx.contentResolver
        val relative = "${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/$sub"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, src.name)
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
                src.inputStream().use { it.copyTo(out) }
            } ?: run {
                resolver.delete(uri, null, null)
                return false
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

    private fun saveViaFile(src: File, sub: String): Boolean {
        return try {
            val root = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "$ROOT_FOLDER/$sub"
            )
            root.mkdirs()
            val dst = uniqueFile(root, src.name)
            src.copyTo(dst, overwrite = false)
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
}