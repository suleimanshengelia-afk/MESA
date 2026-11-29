package com.shenselstudio.mesa.utils

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.AvatarCache
import com.shenselstudio.mesa.data.CallManager
import com.shenselstudio.mesa.data.NotificationPrefs
import com.shenselstudio.mesa.data.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MyFirebaseMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("FCM_MESSAGING", "Новый FCM-токен: $token")

        getSharedPreferences("fcm_prefs", MODE_PRIVATE)
            .edit()
            .putString("fcm_token", token)
            .apply()

        val userId = SessionManager.getUserId(this)
        val authToken = SessionManager.getToken(this).orEmpty()
        if (userId > 0 && authToken.isNotEmpty()) {
            scope.launch {
                try { ApiClient.updateFcmToken(userId, authToken, token) }
                catch (e: Exception) { Log.e("FCM", "token update: ${e.message}") }
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val data = remoteMessage.data
        if (data.isEmpty()) return

        val receiverId = data["receiver_id"]?.toIntOrNull() ?: 0
        val currentUserId = SessionManager.getUserId(this)
        
        if (receiverId != 0 && currentUserId != 0 && receiverId != currentUserId) {
            Log.d("FCM_MESSAGING", "Ignored push for user $receiverId, current user is $currentUserId")
            return
        }

        when (data["type"]) {
            "new_message" -> handleNewMessage(data)
            "incoming_call" -> handleIncomingCall(data)
            "missed_call" -> handleMissedCall(data)
            "call_canceled" -> {
                CallNotificationHelper.cancelIncomingCall(applicationContext)
                CallSounds.stopAll()
            }
        }
    }

    private fun handleNewMessage(data: Map<String, String>) {
        val chatId = data["chat_id"]?.toIntOrNull() ?: 0
        if (chatId <= 0) return

        val senderId = data["sender_id"]?.toIntOrNull() ?: 0
        val myId = SessionManager.getUserId(this)
        if (senderId == myId && myId != 0) return

        if (NotificationPrefs.currentOpenChatId == chatId) return
        if (NotificationPrefs.isChatMuted(chatId)) return

        val peerName = data["peer_name"] ?: "Новое сообщение"
        val peerPhone = data["peer_phone"].orEmpty()
        val peerAvatar = data["peer_avatar"].orEmpty()
        val messageText = data["text"].orEmpty()
        val mediaType = data["media_type"].orEmpty()
        val audioUrl = data["audio_url"].orEmpty()

        val displayText = messageText.ifEmpty {
            when {
                audioUrl.isNotEmpty() || mediaType == "voice" -> "🎤 Голосовое сообщение"
                mediaType == "image" -> "🖼 Изображение"
                mediaType == "video" -> "🎥 Видео"
                mediaType == "document" -> "📎 Документ"
                mediaType == "location" -> "📍 Геолокация"
                else -> "Новое сообщение"
            }
        }

        scope.launch {
            val bmp = if (peerAvatar.isNotEmpty()) {
                try { AvatarCache.load(applicationContext, peerAvatar) } catch (_: Exception) { null }
            } else null

            NotificationHelper.showMessage(
                context = applicationContext,
                chatId = chatId,
                peerName = peerName,
                peerPhone = peerPhone,
                messageText = displayText,
                avatarBitmap = bmp
            )
        }
    }

    private fun handleIncomingCall(data: Map<String, String>) {
        val callId = data["call_id"] ?: return
        val peerId = data["from_id"]?.toIntOrNull()
            ?: data["peer_id"]?.toIntOrNull() ?: 0
        val peerName = data["peer_name"].orEmpty()
        val peerPhone = data["peer_phone"].orEmpty()
        val peerAvatar = data["peer_avatar"].orEmpty()
        val callType = data["call_type"] ?: "audio"

        if (CallManager.activeCall != null) return

        try { CallSounds.startIncoming(applicationContext) } catch (_: Exception) {}

        scope.launch {
            val bmp = if (peerAvatar.isNotEmpty()) {
                try { AvatarCache.load(applicationContext, peerAvatar) } catch (_: Exception) { null }
            } else null

            CallNotificationHelper.showIncomingCall(
                context = applicationContext,
                callId = callId,
                peerId = peerId,
                peerName = peerName,
                peerPhone = peerPhone,
                peerAvatar = peerAvatar,
                callType = callType,
                avatarBitmap = bmp
            )
        }
    }

    private fun handleMissedCall(data: Map<String, String>) {
        val peerId = data["peer_id"]?.toIntOrNull() ?: 0
        val peerName = data["peer_name"].orEmpty()
        val peerPhone = data["peer_phone"].orEmpty()
        val peerAvatar = data["peer_avatar"].orEmpty()
        val callType = data["call_type"] ?: "audio"

        CallSounds.stopAll()
        CallNotificationHelper.cancelIncomingCall(applicationContext)
        CallNotificationHelper.showMissedCall(
            context = applicationContext,
            peerId = peerId,
            peerName = peerName,
            peerPhone = peerPhone,
            peerAvatar = peerAvatar,
            callType = callType
        )
    }
}