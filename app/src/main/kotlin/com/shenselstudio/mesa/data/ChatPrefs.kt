package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shenselstudio.mesa.utils.readDeviceContacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object ContactLookup {
    private const val PREFS = "mesa_contact_lookup"
    private const val KEY_MAP = "map_json"

    var contactsByPhone by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    var isLoaded by mutableStateOf(false)
        private set

    /**
     * Мгновенно загружает кэш из SharedPreferences (синхронно).
     * Вызывается в onCreate, чтобы имена были доступны сразу.
     */
    fun init(context: Context) {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MAP, null) ?: return
        try {
            val json = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            json.keys().forEach { key ->
                map[key] = json.getString(key)
            }
            contactsByPhone = map
            isLoaded = true
        } catch (_: Exception) {
        }
    }

    /**
     * Читает телефонную книгу и обновляет кэш.
     */
    suspend fun refresh(context: Context) {
        val deviceContacts = withContext(Dispatchers.IO) { readDeviceContacts(context) }
        val map = mutableMapOf<String, String>()
        deviceContacts.forEach { map[normalizePhone(it.phoneNumber)] = it.name }
        contactsByPhone = map
        isLoaded = true
        save(context, map)
    }

    private fun save(context: Context, map: Map<String, String>) {
        try {
            val json = JSONObject()
            map.forEach { (phone, name) -> json.put(phone, name) }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MAP, json.toString())
                .apply()
        } catch (_: Exception) {
        }
    }

    fun getName(phone: String): String? = contactsByPhone[normalizePhone(phone)]
}

object BlockedUsers {
    private const val PREFS = "mesa_blocked"
    private const val KEY = "phones"

    var blockedPhones by mutableStateOf<Set<String>>(emptySet())
        private set

    fun init(context: Context) {
        blockedPhones = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet())?.toSet() ?: emptySet()
    }

    fun isBlocked(phone: String): Boolean = blockedPhones.contains(phone)

    fun toggle(context: Context, phone: String) {
        blockedPhones = if (blockedPhones.contains(phone)) blockedPhones - phone
                        else blockedPhones + phone
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY, blockedPhones).apply()
    }
}

object MutedChats {
    private const val PREFS = "mesa_muted"
    private const val KEY = "muted"

    var mutedUntil by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    fun init(context: Context) {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return
        try {
            val json = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            json.keys().forEach { key -> map[key] = json.getLong(key) }
            mutedUntil = map
        } catch (_: Exception) {}
    }

    fun isMuted(phone: String): Boolean {
        val until = mutedUntil[phone] ?: return false
        return until == Long.MAX_VALUE || until > System.currentTimeMillis()
    }

    fun mute(context: Context, phone: String, until: Long) {
        mutedUntil = mutedUntil + (phone to until)
        persist(context)
    }

    fun unmute(context: Context, phone: String) {
        mutedUntil = mutedUntil - phone
        persist(context)
    }

    private fun persist(context: Context) {
        val json = JSONObject()
        mutedUntil.forEach { (k, v) -> json.put(k, v) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json.toString()).apply()
    }
}

internal fun normalizePhone(raw: String): String {
    var p = raw.replace(Regex("[^0-9+]"), "")
    if (p.length == 11 && p[0] == '8') p = "+7" + p.substring(1)
    else if (p.length == 10) p = "+7$p"
    return p
}