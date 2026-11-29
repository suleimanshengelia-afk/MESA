package com.shenselstudio.mesa.utils

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri

object SoundPicker {
    private var currentRingtone: Ringtone? = null

    data class SoundItem(val uri: String, val name: String)

    fun listAvailable(context: Context): List<SoundItem> {
        val result = mutableListOf<SoundItem>()
        result.add(SoundItem("", "По умолчанию"))

        try {
            val manager = RingtoneManager(context)
            manager.setType(RingtoneManager.TYPE_NOTIFICATION)
            val cursor = manager.cursor
            while (cursor.moveToNext()) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                val uri = manager.getRingtoneUri(cursor.position)
                if (uri != null) {
                    result.add(SoundItem(uri.toString(), title))
                }
            }
        } catch (_: Exception) {}

        return result
    }

    fun displayName(context: Context, uri: String): String {
        if (uri.isEmpty()) return "По умолчанию"
        return try {
            val ringtone = RingtoneManager.getRingtone(context, Uri.parse(uri))
            ringtone?.getTitle(context) ?: "Выбранный"
        } catch (_: Exception) { "Выбранный" }
    }

    fun preview(context: Context, uri: String) {
        try {
            stop()
            val u = if (uri.isEmpty())
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            else Uri.parse(uri)
            currentRingtone = RingtoneManager.getRingtone(context, u)
            currentRingtone?.play()
        } catch (_: Exception) {}
    }

    fun stop() {
        try {
            currentRingtone?.stop()
        } catch (_: Exception) {}
        currentRingtone = null
    }
}