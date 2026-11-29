package com.shenselstudio.mesa.utils

import android.content.Context
import java.io.File

data class StorageCategory(
    val name: String,
    val sizeBytes: Long,
    val path: File?
)

object StorageManager {

    fun getReport(context: Context): List<StorageCategory> {
        val filesDir = context.filesDir
        val cacheDir = context.cacheDir
        val externalFiles = context.getExternalFilesDir(null)

        val voiceDir = File(filesDir, "voice")
        val imagesDir = File(filesDir, "images")
        val videosDir = File(filesDir, "videos")
        val documentsDir = File(filesDir, "documents")
        val logsDir = File(filesDir, "logs")

        val categories = mutableListOf<StorageCategory>()

        if (voiceDir.exists()) {
            categories.add(StorageCategory("Голосовые сообщения", dirSize(voiceDir), voiceDir))
        }
        if (imagesDir.exists()) {
            categories.add(StorageCategory("Изображения", dirSize(imagesDir), imagesDir))
        }
        if (videosDir.exists()) {
            categories.add(StorageCategory("Видео", dirSize(videosDir), videosDir))
        }
        if (documentsDir.exists()) {
            categories.add(StorageCategory("Документы", dirSize(documentsDir), documentsDir))
        }
        if (logsDir.exists()) {
            categories.add(StorageCategory("Журналы", dirSize(logsDir), logsDir))
        }

        categories.add(StorageCategory("Кэш приложения", dirSize(cacheDir), cacheDir))

        externalFiles?.let {
            if (it.exists() && dirSize(it) > 0) {
                categories.add(StorageCategory("Внешние файлы", dirSize(it), it))
            }
        }

        return categories.sortedByDescending { it.sizeBytes }
    }

    fun getTotalAppSize(context: Context): Long {
        var total = 0L
        total += dirSize(context.filesDir)
        total += dirSize(context.cacheDir)
        context.getExternalFilesDir(null)?.let { total += dirSize(it) }
        return total
    }

    fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var size = 0L
        try {
            dir.listFiles()?.forEach { child ->
                size += if (child.isDirectory) dirSize(child) else child.length()
            }
        } catch (_: Exception) {
        }
        return size
    }

    fun clearCache(context: Context): Long {
        val before = dirSize(context.cacheDir)
        deleteContents(context.cacheDir)
        return before
    }

    fun clearCategory(category: StorageCategory): Long {
        val before = category.sizeBytes
        category.path?.let { deleteContents(it) }
        return before
    }

    private fun deleteContents(dir: File) {
        try {
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory) child.deleteRecursively() else child.delete()
            }
        } catch (_: Exception) {
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes Б"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f КБ", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format("%.1f МБ", mb)
        val gb = mb / 1024.0
        return String.format("%.2f ГБ", gb)
    }
}