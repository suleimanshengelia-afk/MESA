package com.shenselstudio.mesa.utils

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.shenselstudio.mesa.data.CallManager
import com.shenselstudio.mesa.data.CallStatus
import kotlinx.coroutines.*

class CallForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSafely()
            return START_NOT_STICKY
        }
        val call = CallManager.activeCall
        if (call == null) {
            stopSafely()
            return START_NOT_STICKY
        }
        startAsForeground()
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive) {
                val c = CallManager.activeCall
                if (c == null ||
                    c.status == CallStatus.ENDED ||
                    c.status == CallStatus.CANCELED ||
                    c.status == CallStatus.DECLINED ||
                    c.status == CallStatus.MISSED
                ) {
                    stopSafely()
                    break
                }
                try {
                    val notif = CallNotificationHelper.buildOngoingCall(this@CallForegroundService, c)
                    val mgr = getSystemService(Context.NOTIFICATION_SERVICE)
                            as android.app.NotificationManager
                    mgr.notify(CallNotificationHelper.ONGOING_NOTIF_ID, notif)
                } catch (e: Exception) {
                    Log.e("CallFg", "notify: ${e.message}")
                }
                delay(1000)
            }
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val call = CallManager.activeCall ?: return
        CallNotificationHelper.ensureChannels(this)
        val notif = CallNotificationHelper.buildOngoingCall(this, call)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        } else 0
        try {
            ServiceCompat.startForeground(this, CallNotificationHelper.ONGOING_NOTIF_ID, notif, type)
        } catch (e: Exception) {
            Log.e("CallFg", "startForeground: ${e.message}")
        }
    }

    private fun stopSafely() {
        tickJob?.cancel()
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        CallNotificationHelper.cancelOngoingCall(this)
        stopSelf()
    }

    override fun onDestroy() {
        tickJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.shenselstudio.mesa.CALL_FG_START"
        private const val ACTION_STOP = "com.shenselstudio.mesa.CALL_FG_STOP"

        fun start(context: Context) {
            val i = Intent(context, CallForegroundService::class.java).apply { action = ACTION_START }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i)
                else context.startService(i)
            } catch (e: Exception) {
                Log.e("CallFg", "start: ${e.message}")
            }
        }

        fun stop(context: Context) {
            val i = Intent(context, CallForegroundService::class.java).apply { action = ACTION_STOP }
            try { context.startService(i) } catch (_: Exception) {}
        }
    }
}