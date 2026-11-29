package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

data class NotificationSettings(
    val enabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val previewEnabled: Boolean = true,
    val soundUri: String = "",
    val mutedUntil: Long = 0L
)

object NotificationPrefs {
    private const val PREFS = "mesa_notification_prefs"
    private const val KEY_GLOBAL = "global"
    private const val KEY_PER_CHAT = "per_chat"

    private var appContext: Context? = null

    var global by mutableStateOf(NotificationSettings())
        private set

    var perChat by mutableStateOf<Map<Int, NotificationSettings>>(emptyMap())
        private set

    /** Какой чат сейчас открыт на экране. Для этого чата уведомления не показываются. */
    var currentOpenChatId: Int = 0

    fun init(context: Context) {
        appContext = context.applicationContext
        load()
    }

    private fun load() {
        val ctx = appContext ?: return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val globalRaw = prefs.getString(KEY_GLOBAL, null)
        if (!globalRaw.isNullOrEmpty()) {
            try { global = jsonToSettings(JSONObject(globalRaw)) } catch (_: Exception) {}
        }

        val perChatRaw = prefs.getString(KEY_PER_CHAT, null)
        if (!perChatRaw.isNullOrEmpty()) {
            try {
                val root = JSONObject(perChatRaw)
                val map = mutableMapOf<Int, NotificationSettings>()
                root.keys().forEach { key ->
                    val chatId = key.toIntOrNull() ?: return@forEach
                    map[chatId] = jsonToSettings(root.getJSONObject(key))
                }
                perChat = map
            } catch (_: Exception) {}
        }
    }

    private fun save() {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            editor.putString(KEY_GLOBAL, settingsToJson(global).toString())
            val root = JSONObject()
            perChat.forEach { (chatId, s) -> root.put(chatId.toString(), settingsToJson(s)) }
            editor.putString(KEY_PER_CHAT, root.toString())
            editor.apply()
        } catch (_: Exception) {}
    }

    fun updateGlobal(settings: NotificationSettings) {
        global = settings
        save()
    }

    fun updateForChat(chatId: Int, settings: NotificationSettings) {
        perChat = perChat + (chatId to settings)
        save()
    }

    fun getForChat(chatId: Int): NotificationSettings = perChat[chatId] ?: global

    fun isChatMuted(chatId: Int): Boolean {
        val s = getForChat(chatId)
        if (!s.enabled) return true
        if (s.mutedUntil == Long.MAX_VALUE) return true
        return s.mutedUntil > System.currentTimeMillis()
    }

    fun clear() {
        global = NotificationSettings()
        perChat = emptyMap()
        currentOpenChatId = 0
        save()
    }

    private fun jsonToSettings(o: JSONObject): NotificationSettings =
        NotificationSettings(
            enabled = o.optBoolean("enabled", true),
            soundEnabled = o.optBoolean("soundEnabled", true),
            vibrationEnabled = o.optBoolean("vibrationEnabled", true),
            previewEnabled = o.optBoolean("previewEnabled", true),
            soundUri = o.optString("soundUri", ""),
            mutedUntil = o.optLong("mutedUntil", 0L)
        )

    private fun settingsToJson(s: NotificationSettings): JSONObject {
        val o = JSONObject()
        o.put("enabled", s.enabled)
        o.put("soundEnabled", s.soundEnabled)
        o.put("vibrationEnabled", s.vibrationEnabled)
        o.put("previewEnabled", s.previewEnabled)
        o.put("soundUri", s.soundUri)
        o.put("mutedUntil", s.mutedUntil)
        return o
    }
}