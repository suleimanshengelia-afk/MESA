package com.shenselstudio.mesa.data

import java.util.UUID

enum class MessageType {
    TEXT,
    VOICE,
    IMAGE,
    VIDEO,
    DOCUMENT,
    LOCATION
}

enum class MessageStatus {
    SENDING,
    SENT,
    DELIVERED,
    READ
}

data class MessageReaction(
    val userId: Int,
    val emoji: String
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val clientId: String = "",
    val serverId: Int = 0,
    val chatId: Int,
    val senderId: Int = 0,
    val senderName: String = "",
    val senderPhone: String = "",
    val isMe: Boolean = false,
    val type: MessageType = MessageType.TEXT,
    val text: String = "",
    val audioPath: String? = null,
    val durationMs: Long = 0L,
    val mediaUrl: String? = null,
    val mediaType: String? = null,
    val fileName: String? = null,
    val fileSize: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val status: MessageStatus = MessageStatus.SENDING,
    val editedAt: Long = 0L,
    val isDeleted: Boolean = false,
    val albumId: String = "",
    val forwardedFromName: String = "",
    val reactions: List<MessageReaction> = emptyList()
)