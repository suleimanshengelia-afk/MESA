package com.shenselstudio.mesa.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Управляет audio focus во время звонков.
 *
 * Используем AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE — это самая «агрессивная»
 * форма фокуса: система просит сторонние плееры (музыку, видео, игры,
 * любые звуки в других приложениях) полностью прекратить воспроизведение,
 * а не просто снизить громкость. Это то, что нужно во время звонка.
 */
object CallAudioFocusManager {

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var isHolding = false
    private var changeListener: ((Int) -> Unit)? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        changeListener?.invoke(change)
    }

    /** Запросить фокус. Если уже удерживаем — no-op. */
    fun acquire(context: Context, onFocusChange: ((Int) -> Unit)? = null) {
        if (isHolding) return
        val am = context.applicationContext
            .getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = am
        changeListener = onFocusChange

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest
                    .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .setWillPauseWhenDucked(false)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
            isHolding = true
        } catch (_: Throwable) {
            // Если что-то пошло не так — не падаем, просто не удерживаем фокус.
        }
    }

    /** Освободить фокус. Безопасно вызывать несколько раз. */
    fun release() {
        if (!isHolding) return
        val am = audioManager
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest
                if (req != null && am != null) am.abandonAudioFocusRequest(req)
            } else {
                @Suppress("DEPRECATION")
                am?.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Throwable) {
        } finally {
            focusRequest = null
            audioManager = null
            changeListener = null
            isHolding = false
        }
    }

    /** Удерживается ли сейчас фокус. */
    fun isHeld(): Boolean = isHolding
}