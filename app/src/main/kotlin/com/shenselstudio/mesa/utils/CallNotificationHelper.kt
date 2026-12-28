package com.shenselstudio.mesa.utils

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.shenselstudio.mesa.MainActivity
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ActiveCall
import com.shenselstudio.mesa.data.CallKind

object CallNotificationHelper {
    const val CHANNEL_INCOMING = "mesa_incoming_calls_v2"
    const val CHANNEL_MISSED = "mesa_missed_calls"
    const val CHANNEL_ONGOING = "mesa_ongoing_calls"

    const val ACTION_ACCEPT_CALL = "com.shenselstudio.mesa.ACCEPT_CALL"
    const val ACTION_DECLINE_CALL = "com.shenselstudio.mesa.DECLINE_CALL"

    const val EXTRA_CALL_ID = "call_id"
    const val EXTRA_PEER_ID = "peer_id"
    const val EXTRA_PEER_NAME = "peer_name"
    const val EXTRA_PEER_PHONE = "peer_phone"
    const val EXTRA_PEER_AVATAR = "peer_avatar"
    const val EXTRA_CALL_TYPE = "call_type"

    private const val INCOMING_NOTIF_ID = 77001
    private const val MISSED_NOTIF_ID = 77002
    const val ONGOING_NOTIF_ID = 77003

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (mgr.getNotificationChannel(CHANNEL_INCOMING) == null) {
            val ch = NotificationChannel(
                CHANNEL_INCOMING, "Входящие звонки", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Звонки в MESA"
                setShowBadge(true); enableVibration(false); setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            mgr.createNotificationChannel(ch)
        }

        if (mgr.getNotificationChannel(CHANNEL_MISSED) == null) {
            val ch = NotificationChannel(
                CHANNEL_MISSED, "Пропущенные звонки", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Пропущенные звонки MESA"; setShowBadge(true) }
            mgr.createNotificationChannel(ch)
        }

        if (mgr.getNotificationChannel(CHANNEL_ONGOING) == null) {
            val ch = NotificationChannel(
                CHANNEL_ONGOING, "Активные звонки", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Идёт звонок"
                setShowBadge(false); enableVibration(false); setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            mgr.createNotificationChannel(ch)
        }
    }

    fun showIncomingCall(
        context: Context,
        callId: String,
        peerId: Int,
        peerName: String,
        peerPhone: String,
        peerAvatar: String?,
        callType: String,
        avatarBitmap: Bitmap?
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) return
        }

        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_CALL_ID, callId); putExtra(EXTRA_PEER_ID, peerId)
            putExtra(EXTRA_PEER_NAME, peerName); putExtra(EXTRA_PEER_PHONE, peerPhone)
            putExtra(EXTRA_PEER_AVATAR, peerAvatar); putExtra(EXTRA_CALL_TYPE, callType)
        }
        val openPending = PendingIntent.getActivity(
            context, 100, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val acceptIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = ACTION_ACCEPT_CALL
            putExtra(EXTRA_CALL_ID, callId); putExtra(EXTRA_PEER_ID, peerId)
            putExtra(EXTRA_PEER_NAME, peerName); putExtra(EXTRA_PEER_PHONE, peerPhone)
            putExtra(EXTRA_PEER_AVATAR, peerAvatar); putExtra(EXTRA_CALL_TYPE, callType)
        }
        val acceptPending = PendingIntent.getActivity(
            context, 101, acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, callId); putExtra(EXTRA_PEER_ID, peerId)
            putExtra(EXTRA_PEER_NAME, peerName); putExtra(EXTRA_PEER_PHONE, peerPhone)
            putExtra(EXTRA_PEER_AVATAR, peerAvatar); putExtra(EXTRA_CALL_TYPE, callType)
        }
        val declinePending = PendingIntent.getActivity(
            context, 102, declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (callType == "video") "📹 Видеозвонок" else "📞 Входящий звонок"
        val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(peerName.ifBlank { peerPhone })
            .setContentIntent(openPending)
            .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(openPending, true)
            .setWhen(System.currentTimeMillis()).setShowWhen(false)
            .setTimeoutAfter(60_000L)
            .addAction(R.drawable.ic_launcher_monochrome, "Отклонить", declinePending)
            .addAction(R.drawable.ic_launcher_monochrome, "Ответить", acceptPending)

        if (avatarBitmap != null) builder.setLargeIcon(avatarBitmap)

        try {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.notify(INCOMING_NOTIF_ID, builder.build())
        } catch (_: Exception) {}
    }

    fun cancelIncomingCall(context: Context) {
        try {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.cancel(INCOMING_NOTIF_ID)
        } catch (_: Exception) {}
    }

    fun buildOngoingCall(context: Context, call: ActiveCall): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_CALL_ID, call.callId)
            putExtra(EXTRA_PEER_ID, call.peerId)
        }
        val openPending = PendingIntent.getActivity(
            context, 300, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isConnected = call.connectedAtMs != null
        val title = call.peerName.ifBlank { call.peerPhone }
        val text = when {
            call.type == CallKind.VIDEO && isConnected -> "Видеозвонок"
            call.type == CallKind.VIDEO -> "Исходящий видеозвонок"
            isConnected -> "Аудиозвонок"
            else -> "Идёт вызов..."
        }

        val b = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openPending)
            .setOngoing(true).setAutoCancel(false).setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (isConnected) {
            b.setUsesChronometer(true)
            b.setWhen(call.connectedAtMs!!)
            b.setShowWhen(true)
        }
        return b.build()
    }

    fun cancelOngoingCall(context: Context) {
        try {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.cancel(ONGOING_NOTIF_ID)
        } catch (_: Exception) {}
    }

    fun showMissedCall(
        context: Context,
        peerId: Int,
        peerName: String,
        peerPhone: String,
        peerAvatar: String?,
        callType: String
    ) {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_PEER_ID, peerId)
            putExtra(EXTRA_PEER_NAME, peerName)
            putExtra(EXTRA_PEER_PHONE, peerPhone)
        }
        val pending = PendingIntent.getActivity(
            context, 200, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (callType == "video") "Пропущенный видеозвонок" else "Пропущенный звонок"
        val n = NotificationCompat.Builder(context, CHANNEL_MISSED)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(peerName.ifBlank { peerPhone })
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .build()
        try {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.notify(MISSED_NOTIF_ID, n)
        } catch (_: Exception) {}
    }
}