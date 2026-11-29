package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class ChatSummary(
    val chatId: Int,
    val kind: String,
    val title: String?,
    val chatAvatar: String?,
    val verified: Boolean,
    val myRole: String,
    val membersCount: Int,
    val peerId: Int,
    val peerName: String,
    val peerPhone: String,
    val peerAvatar: String?,
    val peerOnline: Boolean,
    val peerLastSeen: String?,
    val lastText: String?,
    val lastTime: String?,
    val unread: Int
)

object ChatsStore {
    private const val PREFS = "mesa_chats_cache_v1"
    private const val KEY = "chats_json"
    private var appContext: Context? = null

    var chats by mutableStateOf<List<ChatSummary>>(emptyList())
        private set

    var isLoaded by mutableStateOf(false)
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
            val list = ArrayList<ChatSummary>(arr.length())
            for (i in 0 until arr.length()) list.add(fromJson(arr.getJSONObject(i)))
            chats = list
            isLoaded = true
        } catch (_: Exception) {}
    }

    private fun saveToDisk() {
        val ctx = appContext ?: return
        try {
            val arr = JSONArray()
            chats.forEach { arr.put(toJson(it)) }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun updateChats(list: List<ChatSummary>) {
        chats = list
        isLoaded = true
        saveToDisk()
    }

    fun clear() {
        chats = emptyList()
        isLoaded = false
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.clear()?.apply()
    }

    fun findChatByPhone(phone: String): ChatSummary? =
        chats.firstOrNull { it.kind == "private" && it.peerPhone == phone }

    fun findById(id: Int): ChatSummary? = chats.firstOrNull { it.chatId == id }

    fun markChatRead(chatId: Int) {
        val idx = chats.indexOfFirst { it.chatId == chatId }
        if (idx < 0) return
        val chat = chats[idx]
        if (chat.unread == 0) return
        val updated = chats.toMutableList()
        updated[idx] = chat.copy(unread = 0)
        chats = updated
        saveToDisk()
    }

    fun markAllRead() {
        if (chats.isEmpty()) return
        chats = chats.map { if (it.unread > 0) it.copy(unread = 0) else it }
        saveToDisk()
    }

    private fun toJson(c: ChatSummary) = JSONObject().apply {
        put("chatId", c.chatId); put("kind", c.kind)
        put("title", c.title ?: JSONObject.NULL)
        put("chatAvatar", c.chatAvatar ?: JSONObject.NULL)
        put("verified", c.verified); put("myRole", c.myRole)
        put("membersCount", c.membersCount); put("peerId", c.peerId)
        put("peerName", c.peerName); put("peerPhone", c.peerPhone)
        put("peerAvatar", c.peerAvatar ?: JSONObject.NULL)
        put("peerOnline", c.peerOnline)
        put("peerLastSeen", c.peerLastSeen ?: JSONObject.NULL)
        put("lastText", c.lastText ?: JSONObject.NULL)
        put("lastTime", c.lastTime ?: JSONObject.NULL)
        put("unread", c.unread)
    }

    private fun fromJson(o: JSONObject) = ChatSummary(
        chatId = o.optInt("chatId"),
        kind = o.optString("kind", "private"),
        title = o.optString("title").takeIf { it.isNotEmpty() && it != "null" },
        chatAvatar = o.optString("chatAvatar").takeIf { it.isNotEmpty() && it != "null" },
        verified = o.optBoolean("verified"),
        myRole = o.optString("myRole", "member"),
        membersCount = o.optInt("membersCount"),
        peerId = o.optInt("peerId"),
        peerName = o.optString("peerName"),
        peerPhone = o.optString("peerPhone"),
        peerAvatar = o.optString("peerAvatar").takeIf { it.isNotEmpty() && it != "null" },
        peerOnline = o.optBoolean("peerOnline"),
        peerLastSeen = o.optString("peerLastSeen").takeIf { it.isNotEmpty() && it != "null" },
        lastText = o.optString("lastText").takeIf { it.isNotEmpty() && it != "null" },
        lastTime = o.optString("lastTime").takeIf { it.isNotEmpty() && it != "null" },
        unread = o.optInt("unread")
    )
}