package com.shenselstudio.mesa.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

object ChatWallpaperStore {
    private const val PREFS = "mesa_wallpaper_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SOURCE = "source"
    private const val FILE_NAME = "chat_wallpaper.bin"

    /**
     * source:
     *   ""       — ничего не выбрано
     *   "custom" — выбранный пользователем, лежит в filesDir
     */
    var enabled by mutableStateOf(false)
        private set

    var source by mutableStateOf("")
        private set

    /** Триггер для рекомпозиции при смене фона. */
    var version by mutableStateOf(0)
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        source = prefs.getString(KEY_SOURCE, "") ?: ""
    }

    fun getFile(context: Context): File? {
        if (source != "custom") return null
        val f = File(context.filesDir, FILE_NAME)
        return if (f.exists() && f.length() > 0) f else null
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, value).apply()
        version++
    }

    fun useCustom(context: Context, uri: Uri): Boolean {
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return false
            val f = File(context.filesDir, FILE_NAME)
            f.outputStream().use { out -> input.copyTo(out) }
            input.close()
            source = "custom"
            enabled = true
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SOURCE, "custom")
                .putBoolean(KEY_ENABLED, true)
                .apply()
            version++
            true
        } catch (_: Exception) {
            false
        }
    }

    fun clear(context: Context) {
        enabled = false
        source = ""
        try { File(context.filesDir, FILE_NAME).delete() } catch (_: Exception) {}
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
        version++
    }

    /** Декодирует файл со сжатием, чтобы не словить OOM на больших картинках. */
    fun decodeFile(file: File, maxSide: Int = 2048): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (opts.outWidth / sample > maxSide || opts.outHeight / sample > maxSide) {
                sample *= 2
            }
            val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts2)
        } catch (_: Exception) {
            null
        }
    }
}