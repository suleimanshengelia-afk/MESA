package com.shenselstudio.mesa.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class MesaContactInfo(
    val userId: Int,
    val avatarUrl: String?
)

object MesaContactsCache {
    private const val PREFS = "mesa_contacts_cache_v2"
    private const val KEY_PHONES = "phones_json"
    private const val KEY_TIMESTAMP = "timestamp"

    /** Срок жизни кэша: 1 минута. */
    private const val TTL_MS = 60 * 1000L

    fun save(context: Context, contacts: Map<String, MesaContactInfo>) {
        val arr = JSONArray()
        contacts.forEach { (phone, info) ->
            val obj = JSONObject()
            obj.put("phone", phone)
            obj.put("id", info.userId)
            obj.put("avatar_url", info.avatarUrl ?: "")
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PHONES, arr.toString())
            .putLong(KEY_TIMESTAMP, System.currentTimeMillis())
            .apply()
    }

    fun load(context: Context): Map<String, MesaContactInfo>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PHONES, null) ?: return null
        return try {
            val arr = JSONArray(raw)
            val result = mutableMapOf<String, MesaContactInfo>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result[obj.getString("phone")] = MesaContactInfo(
                    userId = obj.getInt("id"),
                    avatarUrl = obj.optString("avatar_url")
                        .takeIf { it.isNotEmpty() && it != "null" }
                )
            }
            result
        } catch (_: Exception) {
            null
        }
    }

    fun isStale(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val timestamp = prefs.getLong(KEY_TIMESTAMP, 0L)
        return System.currentTimeMillis() - timestamp > TTL_MS
    }

    fun hasCache(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.contains(KEY_PHONES)
    }

    fun invalidate(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_TIMESTAMP, 0L)
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}