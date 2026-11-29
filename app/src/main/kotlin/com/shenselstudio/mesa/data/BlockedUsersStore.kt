package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

data class BlockedPeer(
    val id: Int,
    val username: String,
    val phone: String
)

object BlockedUsersStore {
    private const val PREFS = "mesa_blocked_store"
    private const val KEY = "blocked_json"

    private var appContext: Context? = null

    var blockedList by mutableStateOf<List<BlockedPeer>>(emptyList())
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        load()
    }

    private fun load() {
        val ctx = appContext ?: return
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return
        try {
            val arr = org.json.JSONArray(raw)
            val list = mutableListOf<BlockedPeer>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    BlockedPeer(
                        id = o.getInt("id"),
                        username = o.optString("username"),
                        phone = o.optString("phone")
                    )
                )
            }
            blockedList = list
        } catch (_: Exception) {
        }
    }

    private fun save() {
        val ctx = appContext ?: return
        try {
            val arr = org.json.JSONArray()
            blockedList.forEach { b ->
                val o = JSONObject()
                o.put("id", b.id)
                o.put("username", b.username)
                o.put("phone", b.phone)
                arr.put(o)
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun setList(list: List<BlockedPeer>) {
        blockedList = list
        save()
    }

    fun add(peer: BlockedPeer) {
        if (blockedList.any { it.id == peer.id }) return
        blockedList = blockedList + peer
        save()
    }

    fun remove(peerId: Int) {
        blockedList = blockedList.filterNot { it.id == peerId }
        save()
    }

    fun isBlocked(peerId: Int): Boolean = blockedList.any { it.id == peerId }

    fun clear() {
        blockedList = emptyList()
        save()
    }
}