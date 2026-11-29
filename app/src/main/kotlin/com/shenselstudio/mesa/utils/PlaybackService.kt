package com.shenselstudio.mesa.utils

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.shenselstudio.mesa.MainActivity
import com.shenselstudio.mesa.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class PlaybackService : Service() {

    companion object {
        const val ACTION_PLAY = "com.shenselstudio.mesa.PLAY"
        const val ACTION_PAUSE = "com.shenselstudio.mesa.PAUSE"
        const val ACTION_STOP = "com.shenselstudio.mesa.STOP"

        const val EXTRA_FILE_PATH = "file_path"
        const val EXTRA_MESSAGE_ID = "message_id"
        const val EXTRA_CHAT_ID = "chat_id"
        const val EXTRA_PEER_NAME = "peer_name"
        const val EXTRA_TOTAL_MS = "total_ms"

        const val CHANNEL_ID = "mesa_playback_channel"
        private const val NOTIF_ID = 9911

        var currentlyPlayingId by mutableStateOf<String?>(null)
            private set
        var currentPositionMs by mutableStateOf(0L)
            private set
        var totalDurationMs by mutableStateOf(0L)
            private set
        var isPlaying by mutableStateOf(false)
            private set

        fun play(context: Context, messageId: String, filePath: String, chatId: Int, peerName: String, hintTotalMs: Long) {
            val i = Intent(context, PlaybackService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_MESSAGE_ID, messageId)
                putExtra(EXTRA_FILE_PATH, filePath)
                putExtra(EXTRA_CHAT_ID, chatId)
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_TOTAL_MS, hintTotalMs)
            }
            startService(context, i)
        }

        fun resume(context: Context) {
            val i = Intent(context, PlaybackService::class.java).apply { action = ACTION_PLAY }
            startService(context, i)
        }

        fun pause(context: Context) {
            val i = Intent(context, PlaybackService::class.java).apply { action = ACTION_PAUSE }
            startService(context, i)
        }

        // Безопасная остановка сервиса
        fun stop(context: Context) {
            context.stopService(Intent(context, PlaybackService::class.java))
        }

        private fun startService(context: Context, intent: Intent) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var currentMessageId: String? = null
    private var currentChatId: Int = 0
    private var currentPeerName: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(CHANNEL_ID, "Плеер MESA", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Воспроизведение голосовых сообщений"
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // ВАЖНО: Сразу переводим сервис в foreground, чтобы избежать краша
        startForeground(NOTIF_ID, buildNotification())

        when (intent?.action) {
            ACTION_PLAY -> {
                val newId = intent.getStringExtra(EXTRA_MESSAGE_ID)
                val newPath = intent.getStringExtra(EXTRA_FILE_PATH)

                if (newId == null) {
                    try {
                        player?.start()
                        isPlaying = true
                        currentlyPlayingId = currentMessageId
                        startProgressUpdates()
                        updateNotification()
                    } catch (_: Exception) {}
                } else if (newId == currentMessageId && player != null) {
                    try {
                        player?.start()
                        isPlaying = true
                        currentlyPlayingId = currentMessageId
                        startProgressUpdates()
                        updateNotification()
                    } catch (_: Exception) {}
                } else {
                    stopInternal()
                    currentMessageId = newId
                    currentChatId = intent.getIntExtra(EXTRA_CHAT_ID, 0)
                    currentPeerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty()
                    val total = intent.getLongExtra(EXTRA_TOTAL_MS, 0L)
                    startPlayback(newPath, total)
                }
            }
            ACTION_PAUSE -> {
                try { player?.pause() } catch (_: Exception) {}
                isPlaying = false
                updateNotification()
            }
            ACTION_STOP -> {
                stopInternal()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startPlayback(path: String?, hintTotal: Long) {
        if (path.isNullOrEmpty()) {
            stopForegroundCompat()
            stopSelf()
            return
        }
        val f = File(path)
        if (!f.exists()) {
            stopForegroundCompat()
            stopSelf()
            return
        }
        try {
            val mp = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                prepare()
                start()
            }
            player = mp
            currentPositionMs = 0L
            totalDurationMs = if (mp.duration > 0) mp.duration.toLong() else hintTotal
            isPlaying = true
            currentlyPlayingId = currentMessageId

            mp.setOnCompletionListener {
                stopInternal()
                stopForegroundCompat()
                stopSelf()
            }

            updateNotification()
            startProgressUpdates()
        } catch (_: Exception) {
            stopInternal()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            var lastUpdate = 0L
            while (true) {
                val p = player ?: break
                try {
                    currentPositionMs = p.currentPosition.toLong()
                } catch (_: Exception) { break }
                val now = System.currentTimeMillis()
                if (now - lastUpdate > 800) {
                    lastUpdate = now
                    updateNotification()
                }
                delay(150)
            }
        }
    }

    private fun stopInternal() {
        progressJob?.cancel()
        progressJob = null
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {}
        player = null
        isPlaying = false
        currentlyPlayingId = null
        currentPositionMs = 0L
        totalDurationMs = 0L
        currentMessageId = null
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun updateNotification() {
        try {
            val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.notify(NOTIF_ID, buildNotification())
        } catch (_: Exception) {}
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val toggleAction = if (isPlaying) ACTION_PAUSE else ACTION_PLAY
        val toggleIntent = Intent(this, PlaybackService::class.java).apply {
            action = toggleAction
            if (!isPlaying && currentMessageId != null) putExtra(EXTRA_MESSAGE_ID, currentMessageId)
        }
        val togglePending = PendingIntent.getService(this, 100, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, PlaybackService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(this, 200, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(currentPeerName.ifBlank { "Голосовое сообщение" })
            .setContentText("${formatTime(currentPositionMs)} / ${formatTime(totalDurationMs)}")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_launcher_monochrome, if (isPlaying) "Пауза" else "Играть", togglePending)
            .addAction(R.drawable.ic_launcher_monochrome, "Стоп", stopPending)
            .build()
    }

    private fun formatTime(ms: Long): String {
        val totalSeconds = (ms / 1000).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d", minutes, seconds)
    }

    override fun onDestroy() {
        super.onDestroy()
        stopInternal()
    }
}