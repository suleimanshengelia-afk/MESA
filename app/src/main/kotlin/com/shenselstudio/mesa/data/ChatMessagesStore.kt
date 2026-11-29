package com.shenselstudio.mesa.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object ChatMessagesStore {

    private const val MAX_STORED_PER_CHAT = 500
    private const val DIR_NAME = "chat_messages"
    private const val LOCAL_REPLACE_WINDOW_MS = 10 * 60_000L

    private val _messages = mutableStateMapOf<Int, SnapshotStateList<ChatMessage>>()
    val messages: Map<Int, SnapshotStateList<ChatMessage>> get() = _messages

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        loadFromDisk()
    }

    fun get(chatId: Int): List<ChatMessage> = _messages[chatId] ?: emptyList()
    fun count(chatId: Int): Int = _messages[chatId]?.size ?: 0

    fun add(message: ChatMessage) {
        val list = _messages.getOrPut(message.chatId) { mutableStateListOf() }
        val audioPath = message.audioPath?.takeIf { it.isNotEmpty() }
        if (list.any { it.id == message.id }) return
        if (audioPath != null && list.any { it.audioPath == audioPath }) return
        list.add(message)
        trimIfNeeded(list)
        persistChat(message.chatId)
    }

    fun addAll(chatId: Int, newMessages: List<ChatMessage>) {
        if (newMessages.isEmpty()) return
        val target = _messages.getOrPut(chatId) { mutableStateListOf() }
        val existingIds = target.mapTo(HashSet()) { it.id }

        newMessages.forEach { msg ->
            if (msg.id in existingIds) {
                val idx = target.indexOfFirst { it.id == msg.id }
                if (idx >= 0) {
                    val existing = target[idx]
                    val merged = if (msg.reactions.isEmpty() && existing.reactions.isNotEmpty()) msg.copy(reactions = existing.reactions) else msg
                    target[idx] = merged
                }
                return@forEach
            }
            if (msg.clientId.isNotEmpty()) {
                val idx = target.indexOfFirst { it.clientId == msg.clientId && it.id != msg.id }
                if (idx >= 0) {
                    val existing = target[idx]
                    val merged = if (msg.reactions.isEmpty() && existing.reactions.isNotEmpty()) msg.copy(reactions = existing.reactions) else msg
                    target[idx] = merged
                    existingIds.add(msg.id)
                    return@forEach
                }
            }
            if (msg.serverId > 0) {
                val idx = target.indexOfFirst { it.serverId == msg.serverId && it.id != msg.id }
                if (idx >= 0) {
                    val existing = target[idx]
                    val merged = if (msg.reactions.isEmpty() && existing.reactions.isNotEmpty()) msg.copy(reactions = existing.reactions) else msg
                    target[idx] = merged
                    existingIds.add(msg.id)
                    return@forEach
                }
            }
            val incomingPath = msg.audioPath?.takeIf { it.isNotEmpty() }
            if (incomingPath != null) {
                val idx = target.indexOfFirst { it.audioPath == incomingPath && it.id != msg.id }
                if (idx >= 0) {
                    val existing = target[idx]
                    val merged = if (msg.reactions.isEmpty() && existing.reactions.isNotEmpty()) msg.copy(reactions = existing.reactions) else msg
                    target[idx] = merged
                    existingIds.add(msg.id)
                    return@forEach
                }
            }
            if (msg.isMe) {
                val idx = target.indexOfFirst { local ->
                    local.isMe && local.status == MessageStatus.SENDING && local.id != msg.id &&
                    local.type == msg.type && timestampsClose(local.timestamp, msg.timestamp) && contentMatches(local, msg)
                }
                if (idx >= 0) {
                    target[idx] = msg
                    existingIds.add(msg.id)
                    return@forEach
                }
            }
            target.add(msg)
            existingIds.add(msg.id)
        }
        trimIfNeeded(target)
        persistChat(chatId)
    }

    fun markSent(chatId: Int, localId: String, serverId: Int) {
        val list = _messages[chatId] ?: return
        val idx = list.indexOfFirst { it.id == localId || it.clientId == localId }
        if (idx >= 0) {
            val old = list[idx]
            list[idx] = old.copy(serverId = serverId, status = MessageStatus.SENT)
            persistChat(chatId)
        }
    }

    fun markDeleted(chatId: Int, serverId: Int) {
        val list = _messages[chatId] ?: return
        val idx = list.indexOfFirst { it.serverId == serverId }
        if (idx >= 0) {
            val old = list[idx]
            list[idx] = old.copy(isDeleted = true, text = "")
            persistChat(chatId)
        }
    }

    fun removeLocal(chatId: Int, messageId: String) {
        val list = _messages[chatId] ?: return
        val idx = list.indexOfFirst { it.id == messageId }
        if (idx >= 0) {
            list.removeAt(idx)
            persistChat(chatId)
        }
    }

    fun updateEdited(chatId: Int, serverId: Int, newText: String, editedAt: Long) {
        val list = _messages[chatId] ?: return
        val idx = list.indexOfFirst { it.serverId == serverId }
        if (idx >= 0) {
            val old = list[idx]
            list[idx] = old.copy(text = newText, editedAt = editedAt)
            persistChat(chatId)
        }
    }

    fun markAllMineDelivered(chatId: Int) {
        val list = _messages[chatId] ?: return
        var changed = false
        for (i in list.indices) {
            val m = list[i]
            if (m.isMe && m.status == MessageStatus.SENT) {
                list[i] = m.copy(status = MessageStatus.DELIVERED)
                changed = true
            }
        }
        if (changed) persistChat(chatId)
    }

    fun markAllMineRead(chatId: Int) {
        val list = _messages[chatId] ?: return
        var changed = false
        for (i in list.indices) {
            val m = list[i]
            if (m.isMe && m.status != MessageStatus.READ) {
                list[i] = m.copy(status = MessageStatus.READ)
                changed = true
            }
        }
        if (changed) persistChat(chatId)
    }

    fun replaceByClientId(chatId: Int, clientId: String, newMessage: ChatMessage): Boolean {
        val list = _messages[chatId] ?: return false
        val idx = list.indexOfFirst { it.clientId == clientId }
        if (idx >= 0) {
            list[idx] = newMessage
            persistChat(chatId)
            return true
        }
        return false
    }

    fun updateReactions(chatId: Int, serverId: Int, reactions: List<MessageReaction>) {
        if (serverId <= 0) return
        val list = _messages[chatId] ?: return
        val idx = list.indexOfFirst { it.serverId == serverId }
        if (idx >= 0) {
            val old = list[idx]
            if (old.reactions == reactions) return
            list[idx] = old.copy(reactions = reactions)
            persistChat(chatId)
        }
    }

    fun toggleReactionLocally(chatId: Int, serverId: Int, userId: Int, emoji: String) {
        if (serverId <= 0 || userId <= 0) return
        val list = _messages[chatId] ?: return
        val idx = list.indexOfFirst { it.serverId == serverId }
        if (idx >= 0) {
            val old = list[idx]
            val existing = old.reactions.firstOrNull { it.userId == userId }
            val newReactions: List<MessageReaction> = if (existing != null) {
                if (existing.emoji == emoji) {
                    old.reactions.filterNot { it.userId == userId }
                } else {
                    old.reactions.map { if (it.userId == userId) it.copy(emoji = emoji) else it }
                }
            } else {
                old.reactions + MessageReaction(userId, emoji)
            }
            list[idx] = old.copy(reactions = newReactions)
            persistChat(chatId)
        }
    }

    fun clear(chatId: Int) {
        _messages.remove(chatId)
        try { fileFor(chatId).delete() } catch (_: Exception) {}
    }

    fun clearAll() {
        _messages.clear()
        try { dir()?.listFiles()?.forEach { it.delete() } } catch (_: Exception) {}
    }

    private fun contentMatches(a: ChatMessage, b: ChatMessage): Boolean {
        return when (a.type) {
            MessageType.TEXT -> a.text == b.text
            MessageType.VOICE -> a.audioPath != null && a.audioPath == b.audioPath
            MessageType.IMAGE, MessageType.VIDEO, MessageType.DOCUMENT -> a.mediaUrl != null && a.mediaUrl == b.mediaUrl
            MessageType.LOCATION -> a.text == b.text
        }
    }

    private fun timestampsClose(a: Long, b: Long): Boolean {
        if (a <= 0L || b <= 0L) return true
        val diff = a - b
        return diff > -LOCAL_REPLACE_WINDOW_MS && diff < LOCAL_REPLACE_WINDOW_MS
    }

    private fun dir(): File? {
        val ctx = appContext ?: return null
        return File(ctx.filesDir, DIR_NAME).apply { mkdirs() }
    }

    private fun fileFor(chatId: Int): File {
        val d = dir() ?: return File("")
        return File(d, "chat_$chatId.json")
    }

    private fun persistChat(chatId: Int) {
        val list = _messages[chatId] ?: return
        val snapshot = list.takeLast(MAX_STORED_PER_CHAT).toList()
        try {
            val arr = JSONArray()
            snapshot.forEach { arr.put(messageToJson(it)) }
            fileFor(chatId).writeText(arr.toString())
        } catch (_: Exception) {}
    }

    private fun trimIfNeeded(list: SnapshotStateList<ChatMessage>) {
        while (list.size > MAX_STORED_PER_CHAT) {
            list.removeAt(0)
        }
    }

    private fun messageToJson(m: ChatMessage): JSONObject = JSONObject().apply {
        put("id", m.id); put("clientId", m.clientId); put("serverId", m.serverId)
        put("chatId", m.chatId); put("senderId", m.senderId)
        put("senderName", m.senderName); put("senderPhone", m.senderPhone)
        put("isMe", m.isMe); put("type", m.type.name); put("text", m.text)
        put("audioPath", m.audioPath ?: ""); put("durationMs", m.durationMs)
        put("mediaUrl", m.mediaUrl ?: ""); put("mediaType", m.mediaType ?: "")
        put("fileName", m.fileName ?: ""); put("fileSize", m.fileSize)
        put("timestamp", m.timestamp); put("status", m.status.name)
        put("editedAt", m.editedAt); put("isDeleted", m.isDeleted)
        put("albumId", m.albumId); put("forwardedFromName", m.forwardedFromName)
        val reactionsArr = JSONArray()
        m.reactions.forEach { r ->
            reactionsArr.put(JSONObject().apply {
                put("userId", r.userId); put("emoji", r.emoji)
            })
        }
        put("reactions", reactionsArr)
    }

    private fun jsonToMessage(o: JSONObject): ChatMessage {
        val reactions = mutableListOf<MessageReaction>()
        val reactionsArr = o.optJSONArray("reactions")
        if (reactionsArr != null) {
            for (i in 0 until reactionsArr.length()) {
                val r = reactionsArr.optJSONObject(i) ?: continue
                reactions.add(MessageReaction(userId = r.optInt("userId", 0), emoji = r.optString("emoji", "")))
            }
        }
        return ChatMessage(
            id = o.optString("id"), clientId = o.optString("clientId"),
            serverId = o.optInt("serverId", 0), chatId = o.optInt("chatId", 0),
            senderId = o.optInt("senderId", 0), senderName = o.optString("senderName", ""),
            senderPhone = o.optString("senderPhone", ""), isMe = o.optBoolean("isMe", false),
            type = runCatching { MessageType.valueOf(o.optString("type")) }.getOrDefault(MessageType.TEXT),
            text = o.optString("text"),
            audioPath = o.optString("audioPath").takeIf { it.isNotEmpty() && it != "null" },
            durationMs = o.optLong("durationMs", 0L),
            mediaUrl = o.optString("mediaUrl").takeIf { it.isNotEmpty() && it != "null" },
            mediaType = o.optString("mediaType").takeIf { it.isNotEmpty() && it != "null" },
            fileName = o.optString("fileName").takeIf { it.isNotEmpty() && it != "null" },
            fileSize = o.optLong("fileSize", 0L), timestamp = o.optLong("timestamp", 0L),
            status = runCatching { MessageStatus.valueOf(o.optString("status")) }.getOrDefault(MessageStatus.SENT),
            editedAt = o.optLong("editedAt", 0L), isDeleted = o.optBoolean("isDeleted", false),
            albumId = o.optString("albumId", ""), forwardedFromName = o.optString("forwardedFromName", ""),
            reactions = reactions
        )
    }

    private fun loadFromDisk() {
        val d = dir() ?: return
        try {
            d.listFiles()?.forEach { file ->
                val name = file.name
                if (!name.startsWith("chat_") || !name.endsWith(".json")) return@forEach
                val chatId = name.removePrefix("chat_").removeSuffix(".json").toIntOrNull() ?: return@forEach
                try {
                    val arr = JSONArray(file.readText())
                    val list = mutableStateListOf<ChatMessage>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(jsonToMessage(o))
                    }
                    if (list.isNotEmpty()) _messages[chatId] = list
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }
}