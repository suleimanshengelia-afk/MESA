package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class VideoCallQuality(val prefValue: String, val maxWidth: Int, val maxHeight: Int, val maxFps: Int) {
    AUTO("auto", 1280, 720, 30),
    LOW_360P("360p", 640, 360, 24),
    MEDIUM_720P("720p", 1280, 720, 30),
    MAX("max", 1920, 1080, 30);

    companion object {
        fun fromPref(value: String?): VideoCallQuality =
            entries.firstOrNull { it.prefValue == value } ?: AUTO
    }
}

object VideoCallQualityPrefs {
    private const val PREFS_NAME = "mesa_call_prefs"
    private const val KEY_QUALITY = "video_call_quality"

    var current by mutableStateOf(VideoCallQuality.AUTO)
        private set

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        current = VideoCallQuality.fromPref(prefs.getString(KEY_QUALITY, VideoCallQuality.AUTO.prefValue))
    }

    fun update(context: Context, quality: VideoCallQuality) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_QUALITY, quality.prefValue).apply()
        current = quality
    }
}
