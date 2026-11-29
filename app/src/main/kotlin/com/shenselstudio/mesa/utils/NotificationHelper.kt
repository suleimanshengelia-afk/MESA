package com.shenselstudio.mesa.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.shenselstudio.mesa.MainActivity
import com.shenselstudio.mesa.R

object NotificationHelper {
    const val CHANNEL_ID = "mesa_messages_channel"
    const val CHANNEL_FILES_ID = "mesa_files_channel"
    private const val CHANNEL_NAME = "Сообщения MESA"
    private const val CHANNEL_FILES_NAME = "Сохранённые файлы MESA"

    // Действия
    const val ACTION_REPLY = "com.shenselstudio.mesa.ACTION_REPLY"
    const val ACTION_MARK_READ = "com.shenselstudio.mesa.ACTION_MARK_READ"
    const val ACTION_OPEN_CHAT = "com.shenselstudio.mesa.ACTION_OPEN_CHAT"

    // Extras
    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_PEER_NAME = "extra_peer_name"
    const val EXTRA_PEER_PHONE = "extra_peer_phone"

    const val KEY_TEXT_REPLY = "key_text_reply"

    private const val FILE_SAVED_NOTIF_ID = 88001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Уведомления о новых сообщениях"
                    enableLights(true)
                    enableVibration(true)
                    setShowBadge(true)
                }
                mgr.createNotificationChannel(channel)
            }

            if (mgr.getNotificationChannel(CHANNEL_FILES_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_FILES_ID,
                    CHANNEL_FILES_NAME,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Уведомления о сохранённых файлах"
                    enableLights(false)
                    enableVibration(false)
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    fun showMessage(
        context: Context,
        chatId: Int,
        peerName: String,
        peerPhone: String,
        messageText: String,
        avatarBitmap: Bitmap?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) return
        }

        ensureChannel(context)

        val safeName = peerName.ifBlank { "Новое сообщение" }

        // 1. Клик по плашке — открыть нужный чат
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = ACTION_OPEN_CHAT
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_PEER_NAME, safeName)
            putExtra(EXTRA_PEER_PHONE, peerPhone)
        }
        val contentPending = PendingIntent.getActivity(
            context, chatId, contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 2. Действие «Ответить»
        val replyIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_PEER_NAME, safeName)
            putExtra(EXTRA_PEER_PHONE, peerPhone)
        }
        val replyPending = PendingIntent.getActivity(
            context, chatId + 100000, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Ответить...")
            .build()
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_monochrome,
            "Ответить",
            replyPending
        ).addRemoteInput(remoteInput).build()

        // 3. Действие «Прочитано»
        val readIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CHAT_ID, chatId)
        }
        val readPending = PendingIntent.getActivity(
            context, chatId + 200000, readIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val readAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_monochrome,
            "Прочитано",
            readPending
        ).build()

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(safeName)
            .setContentText(messageText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(messageText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .addAction(replyAction)
            .addAction(readAction)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)

        val large = avatarBitmap ?: createLetterBitmap(
            safeName.trim().firstOrNull()?.uppercase()?.toString() ?: "?"
        )
        builder.setLargeIcon(large)

        try {
            NotificationManagerCompat.from(context).notify(chatId, builder.build())
        } catch (_: SecurityException) {}
    }

    fun cancel(context: Context, chatId: Int) {
        try {
            NotificationManagerCompat.from(context).cancel(chatId)
        } catch (_: Throwable) {}
    }

    /**
     * Уведомление о сохранении файла в Download/MESA/...
     * Используется после ручного и автоматического сохранения медиа.
     */
    fun showFileSavedNotification(context: Context, fileName: String, subFolder: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) return
        }
        ensureChannel(context)

        val openDownloads = Intent(Intent.ACTION_VIEW).apply {
            // Открываем системный файловый менеджер на папке Загрузки — это работает
            // почти везде и не требует прав. Точную папку Download/MESA/<sub> не
            // открыть универсально без FileProvider, поэтому открываем общий Download.
            setDataAndType(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, "*/*")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        val pending = PendingIntent.getActivity(
            context, FILE_SAVED_NOTIF_ID, openDownloads,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_FILES_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Файл сохранён")
            .setContentText("$fileName → Download/MESA/$subFolder")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$fileName сохранён в Download/MESA/$subFolder")
            )
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(FILE_SAVED_NOTIF_ID, notif)
        } catch (_: SecurityException) {}
    }

    private fun createLetterBitmap(letter: String, size: Int = 128): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFFA8E6CF.toInt()
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = 0xFF1E1E24.toInt()
        paint.textSize = size * 0.5f
        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true
        val yPos = (size / 2f) - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(letter, size / 2f, yPos, paint)
        return bmp
    }
}