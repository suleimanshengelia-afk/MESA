package com.shenselstudio.mesa.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

object CallSounds {
    private var tone: ToneGenerator? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    fun startOutgoing() {
        stopAll()
        try {
            tone = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
            tone?.startTone(ToneGenerator.TONE_SUP_DIAL, 3000)
            scheduleDialRepeat()
        } catch (e: Exception) {
            Log.e("CallSounds", "outgoing: ${e.message}")
        }
    }

    fun startIncoming(context: Context) {
        stopAll()
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(context, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
            }
            ringtone?.play()

            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val pattern = longArrayOf(0, 800, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (e: Exception) {
            Log.e("CallSounds", "incoming: ${e.message}")
        }
    }

    fun playConnected() {
        try {
            val t = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
            t.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
            Handler(Looper.getMainLooper()).postDelayed({
                try { t.release() } catch (_: Exception) {}
            }, 500)
        } catch (_: Exception) {}
    }

    fun playEnd() {
        stopAll()
        try {
            val t = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80)
            t.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
            Handler(Looper.getMainLooper()).postDelayed({
                try { t.release() } catch (_: Exception) {}
            }, 600)
        } catch (_: Exception) {}
    }

    fun stopAll() {
        try { tone?.stopTone() } catch (_: Exception) {}
        try { tone?.release() } catch (_: Exception) {}
        tone = null

        try { ringtone?.stop() } catch (_: Exception) {}
        ringtone = null

        try { vibrator?.cancel() } catch (_: Exception) {}
        vibrator = null
    }

    private fun scheduleDialRepeat() {
        Handler(Looper.getMainLooper()).postDelayed({
            val call = com.shenselstudio.mesa.data.CallManager.activeCall
            if (call?.status == com.shenselstudio.mesa.data.CallStatus.RINGING) {
                try {
                    tone?.startTone(ToneGenerator.TONE_SUP_DIAL, 3000)
                    scheduleDialRepeat()
                } catch (_: Exception) {}
            }
        }, 4000)
    }
}