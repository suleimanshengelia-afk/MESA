package com.shenselstudio.mesa.utils

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Запись голосовых в AAC (контейнер MPEG-4 / .m4a).
 * 96 kbps, 44100 Hz, моно.
 *
 * Во время записи захватывает audio focus в режиме
 * AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE — система попросит
 * любую музыку (Spotify / YouTube / системный плеер) замолчать
 * на время записи.
 */
class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isRecording = false

    // --- audio focus ---
    private val audioManager: AudioManager? =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var focusHeld = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { /* no-op */ }

    /** Захватить audio focus для записи. true — если фокус получен. */
    private fun acquireFocus(): Boolean {
        val am = audioManager ?: return false
        if (focusHeld) return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                focusRequest = req
                val result = am.requestAudioFocus(req)
                focusHeld = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            } else {
                @Suppress("DEPRECATION")
                val result = am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
                focusHeld = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            }
            focusHeld
        } catch (_: Throwable) {
            false
        }
    }

    /** Освободить audio focus. Безопасно вызывать сколько угодно раз. */
    private fun releaseFocus() {
        val am = audioManager ?: return
        if (!focusHeld) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest
                if (req != null) am.abandonAudioFocusRequest(req)
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Throwable) {
        } finally {
            focusRequest = null
            focusHeld = false
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (isRecording) return false
        // Сначала фокус — если не получили, всё равно пытаемся писать,
        // но при этом система может уже приглушила музыку.
        acquireFocus()
        return try {
            val dir = File(context.filesDir, "voice").apply { mkdirs() }
            val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            outputFile = file

            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(96000)
                setAudioChannels(1)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            isRecording = true
            true
        } catch (e: Exception) {
            release()
            outputFile?.delete()
            outputFile = null
            releaseFocus()
            false
        }
    }

    fun stop(): File? {
        if (!isRecording) return null
        try {
            recorder?.stop()
        } catch (_: Exception) {
            // stop() часто падает, если запись короче 1 секунды.
            // Файл при этом часто остаётся валидным — проверим ниже.
        }
        try {
            recorder?.release()
        } catch (_: Exception) {}
        recorder = null
        isRecording = false
        releaseFocus()
        val f = outputFile
        outputFile = null
        // Файл меньше 1000 байт считается пустым (только заголовок)
        return if (f != null && f.exists() && f.length() > 1000) f else null
    }

    fun cancel() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        isRecording = false
        outputFile?.delete()
        outputFile = null
        releaseFocus()
    }

    fun release() {
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        isRecording = false
        outputFile?.delete()
        outputFile = null
        releaseFocus()
    }

    /** Идёт ли сейчас запись (для внешних проверок). */
    fun isActive(): Boolean = isRecording
}