package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class CallLogEntry(
    val id: Int,
    val peerId: Int,
    val peerName: String,
    val peerUsername: String,
    val peerPhone: String,
    val peerAvatar: String?,
    val callType: String,
    val status: String,
    val direction: String,
    val startedAt: String,
    val durationSec: Int
)

object CallLogStore {
    private const val PREFS = "mesa_calllog_cache_v1"
    private const val KEY = "calls_json"
    private var appContext: Context? = null

    var calls by mutableStateOf<List<CallLogEntry>>(emptyList())
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        loadFromDisk()
    }

    private fun loadFromDisk() {
        val ctx = appContext ?: return
        try {
            val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, null) ?: return
            val arr = JSONArray(raw)
            val list = ArrayList<CallLogEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    CallLogEntry(
                        id = o.optInt("id"),
                        peerId = o.optInt("peerId"),
                        peerName = o.optString("peerName"),
                        peerUsername = o.optString("peerUsername"),
                        peerPhone = o.optString("peerPhone"),
                        peerAvatar = o.optString("peerAvatar").takeIf { it.isNotEmpty() && it != "null" },
                        callType = o.optString("callType", "audio"),
                        status = o.optString("status", "outgoing"),
                        direction = o.optString("direction", "outgoing"),
                        startedAt = o.optString("startedAt"),
                        durationSec = o.optInt("durationSec")
                    )
                )
            }
            calls = list.sortedByDescending { it.startedAt }
        } catch (_: Exception) {}
    }

    private fun saveToDisk() {
        val ctx = appContext ?: return
        try {
            val arr = JSONArray()
            calls.forEach { c ->
                arr.put(JSONObject().apply {
                    put("id", c.id); put("peerId", c.peerId)
                    put("peerName", c.peerName); put("peerUsername", c.peerUsername)
                    put("peerPhone", c.peerPhone)
                    put("peerAvatar", c.peerAvatar ?: JSONObject.NULL)
                    put("callType", c.callType); put("status", c.status)
                    put("direction", c.direction); put("startedAt", c.startedAt)
                    put("durationSec", c.durationSec)
                })
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun updateFromServer(list: List<CallLogEntry>) {
        calls = list.sortedByDescending { it.startedAt }
        saveToDisk()
    }

    fun addLocal(entry: CallLogEntry) {
        calls = (listOf(entry) + calls).take(200)
        saveToDisk()
    }

    fun clear() {
        calls = emptyList()
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }
}