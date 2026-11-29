package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * Типы медиа для автозагрузки.
 * Совпадают с чекбоксами на экране «Данные и хранилище».
 */
enum class MediaKind {
    PHOTO, AUDIO, VIDEO, DOCUMENT;

    fun label(): String = when (this) {
        PHOTO -> "Фото"
        AUDIO -> "Аудио"
        VIDEO -> "Видео"
        DOCUMENT -> "Документы"
    }

    companion object {
        fun fromLabel(label: String): MediaKind? = when (label) {
            "Фото" -> PHOTO
            "Аудио" -> AUDIO
            "Видео" -> VIDEO
            "Документы" -> DOCUMENT
            else -> null
        }
    }
}

/**
 * Настройки автозагрузки медиа для одного типа сети.
 */
data class MediaSaverRule(
    val enabledKinds: Set<MediaKind> = emptySet()
) {
    fun allows(kind: MediaKind): Boolean = kind in enabledKinds

    fun toLabels(): Set<String> = enabledKinds.map { it.label() }.toSet()

    companion object {
        fun fromLabels(labels: Set<String>): MediaSaverRule =
            MediaSaverRule(labels.mapNotNull { MediaKind.fromLabel(it) }.toSet())
    }
}

object MediaSaverPrefs {
    private const val PREFS = "mesa_media_saver_prefs"
    private const val KEY_MOBILE = "mobile"
    private const val KEY_WIFI = "wifi"
    private const val KEY_ROAMING = "roaming"

    private var appContext: Context? = null

    /**
     * Автозагрузка по мобильному трафику.
     * По умолчанию — только фото (как в DataStorageScreen).
     */
    var mobile by mutableStateOf(
        MediaSaverRule(setOf(MediaKind.PHOTO))
    )
        private set

    /**
     * Автозагрузка по Wi-Fi.
     * По умолчанию — всё (как в DataStorageScreen).
     */
    var wifi by mutableStateOf(
        MediaSaverRule(MediaKind.values().toSet())
    )
        private set

    /**
     * Автозагрузка в роуминге.
     * По умолчанию — ничего.
     */
    var roaming by mutableStateOf(
        MediaSaverRule(emptySet())
    )
        private set

    /**
     * Голосовые сообщения всегда скачиваются автоматически —
     * независимо от этих настроек. Флаг для информации в UI.
     */
    val alwaysDownloadVoice: Boolean = true

    fun init(context: Context) {
        appContext = context.applicationContext
        load()
    }

    private fun load() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        prefs.getString(KEY_MOBILE, null)?.let { raw ->
            runCatching { mobile = parseRule(raw) }
        }
        prefs.getString(KEY_WIFI, null)?.let { raw ->
            runCatching { wifi = parseRule(raw) }
        }
        prefs.getString(KEY_ROAMING, null)?.let { raw ->
            runCatching { roaming = parseRule(raw) }
        }
    }

    private fun save() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_MOBILE, ruleToJson(mobile).toString())
            .putString(KEY_WIFI, ruleToJson(wifi).toString())
            .putString(KEY_ROAMING, ruleToJson(roaming).toString())
            .apply()
    }

    fun updateMobile(rule: MediaSaverRule) {
        mobile = rule
        save()
    }

    fun updateWifi(rule: MediaSaverRule) {
        wifi = rule
        save()
    }

    fun updateRoaming(rule: MediaSaverRule) {
        roaming = rule
        save()
    }

    /**
     * Определяет, нужно ли автоматически скачивать указанный тип медиа
     * при текущем состоянии сети.
     *
     * @param kind   тип медиа
     * @param isWifi  true — Wi-Fi, false — мобильный трафик
     * @param isRoaming  true — роуминг (имеет приоритет над isWifi)
     */
    fun shouldAutoDownload(
        kind: MediaKind,
        isWifi: Boolean,
        isRoaming: Boolean = false
    ): Boolean {
        val rule = when {
            isRoaming -> roaming
            isWifi -> wifi
            else -> mobile
        }
        return rule.allows(kind)
    }

    fun clear() {
        mobile = MediaSaverRule(setOf(MediaKind.PHOTO))
        wifi = MediaSaverRule(MediaKind.values().toSet())
        roaming = MediaSaverRule(emptySet())
        save()
    }

    // ---------- JSON ----------

    private fun parseRule(raw: String): MediaSaverRule {
        val arr = JSONArray(raw)
        val labels = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            labels.add(arr.getString(i))
        }
        return MediaSaverRule.fromLabels(labels)
    }

    private fun ruleToJson(rule: MediaSaverRule): JSONArray {
        val arr = JSONArray()
        rule.enabledKinds.sortedBy { it.ordinal }.forEach { arr.put(it.label()) }
        return arr
    }
}