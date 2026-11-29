package com.shenselstudio.mesa.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object UpdateManager {
    var isDownloading by mutableStateOf(false)
        private set
    var downloadProgress by mutableStateOf(0f)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    /**
     * Скачивает APK и запускает установщик.
     */
    suspend fun downloadAndInstall(context: Context, url: String) {
        if (isDownloading) return
        isDownloading = true
        downloadProgress = 0f
        errorMessage = null

        try {
            withContext(Dispatchers.IO) {
                val apkUrl = URL(url)
                val conn = apkUrl.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.connect()
                
                val totalSize = conn.contentLengthLong
                val downloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: context.cacheDir
                if (!downloadDir.exists()) downloadDir.mkdirs()
                
                val apkFile = File(downloadDir, "mesa_update.apk")
                if (apkFile.exists()) apkFile.delete()

                conn.inputStream.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(8192)
                        var bytesRead: Int
                        var totalRead = 0L

                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            totalRead += bytesRead
                            if (totalSize > 0) {
                                downloadProgress = totalRead.toFloat() / totalSize
                            }
                        }
                        output.flush()
                    }
                }

                withContext(Dispatchers.Main) {
                    installApk(context, apkFile)
                    isDownloading = false
                }
            }
        } catch (e: Exception) {
            Log.e("UpdateManager", "Download failed: ${e.message}", e)
            withContext(Dispatchers.Main) {
                isDownloading = false
                errorMessage = "Ошибка загрузки: ${e.message}"
                Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                // Отправляем пользователя в настройки разрешить установку
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                Toast.makeText(context, "Разрешите установку приложений из этого источника", Toast.LENGTH_LONG).show()
                isDownloading = false
                return
            }
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile),
                "application/vnd.android.package-archive"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}