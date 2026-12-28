package com.shenselstudio.mesa.utils

import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.AvatarCache
import com.shenselstudio.mesa.data.CallManager
import com.shenselstudio.mesa.data.CallStatus
import com.shenselstudio.mesa.data.NotificationPrefs
import com.shenselstudio.mesa.data.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MyFirebaseMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    companion object {
        private const val TAG = "FCM_MESSAGING"
        private const val PREFS = "fcm_prefs"
        private const val KEY_TOKEN = "fcm_token"
        private const val KEY_SYNCED_TOKEN = "fcm_synced_token"
        private const val KEY_SYNCED_USER = "fcm_synced_user"

        @Volatile
        private var lastCallId: String? = null

        @Volatile
        private var lastCallAtMs: Long = 0L
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannel(applicationContext)
        CallNotificationHelper.ensureChannels(applicationContext)
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Новый FCM-токен: $token")

        getSharedPreferences(PREFS, MODE_PRIVATE)
            .edit()
            .putString(KEY_TOKEN, token)
            .remove(KEY_SYNCED_TOKEN)
            .remove(KEY_SYNCED_USER)
            .apply()

        syncTokenToServer(force = true)
    }

    private fun syncTokenToServer(force: Boolean = false) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val savedToken = prefs.getString(KEY_TOKEN, null)
        val syncedToken = prefs.getString(KEY_SYNCED_TOKEN, null)
        val syncedUser = prefs.getInt(KEY_SYNCED_USER, 0)

        val userId = SessionManager.getUserId(this)
        val authToken = SessionManager.getToken(this).orEmpty()
        if (userId <= 0 || authToken.isEmpty()) return

        val needsCheck = force ||
            savedToken.isNullOrEmpty() ||
            syncedUser != userId ||
            syncedToken != savedToken

        if (!needsCheck) return

        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                val fresh = if (task.isSuccessful) task.result else null
                val tokenToUse = fresh?.takeIf { it.isNotEmpty() } ?: savedToken
                if (tokenToUse.isNullOrEmpty()) return@addOnCompleteListener

                if (fresh != null && fresh != savedToken) {
                    prefs.edit().putString(KEY_TOKEN, fresh).apply()
                }

                if (!force && syncedUser == userId && syncedToken == tokenToUse) {
                    return@addOnCompleteListener
                }

                scope.launch {
                    try {
                        val res = ApiClient.updateFcmToken(userId, authToken, tokenToUse)
                        if (res.success) {
                            prefs.edit()
                                .putInt(KEY_SYNCED_USER, userId)
                                .putString(KEY_SYNCED_TOKEN, tokenToUse)
                                .apply()
                            Log.d(TAG, "FCM token synced for user $userId")
                        } else {
                            Log.e(TAG, "FCM token sync failed: ${res.message}")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "FCM token sync error: ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "FirebaseMessaging.getToken error: ${e.message}")
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        NotificationHelper.ensureChannel(applicationContext)
        CallNotificationHelper.ensureChannels(applicationContext)

        val data = remoteMessage.data
        if (data.isEmpty()) return

        syncTokenToServer(force = false)

        val receiverId = data["receiver_id"]?.toIntOrNull() ?: 0
        val currentUserId = SessionManager.getUserId(this)

        if (currentUserId <= 0) {
            Log.d(TAG, "Ignored push: user not logged in")
            return
        }
        if (receiverId != 0 && receiverId != currentUserId) {
            Log.d(TAG, "Ignored push for user $receiverId, current user is $currentUserId")
            return
        }

        when (data["type"]) {
            "new_message" -> handleNewMessage(data)
            "incoming_call" -> handleIncomingCall(data)
            "missed_call" -> handleMissedCall(data)
            "call_canceled" -> {
                val callId = data["call_id"]
                val active = CallManager.activeCall
                if (active != null && (callId.isNullOrEmpty() || active.callId == callId)) {
                    CallManager.update { it.copy(status = CallStatus.CANCELED) }
                }
                if (callId == lastCallId) {
                    lastCallId = null
                    lastCallAtMs = 0L
                }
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

        val now = System.currentTimeMillis()
        if (callId == lastCallId && now - lastCallAtMs < 30_000L) {
            Log.d(TAG, "Duplicate incoming_call push ignored callId=$callId")
            return
        }

        val existing = CallManager.activeCall
        if (existing != null) {
            val sameCall = existing.callId == callId
            val activeOther = !sameCall && (
                existing.status == CallStatus.RINGING ||
                    existing.status == CallStatus.CONNECTING ||
                    existing.status == CallStatus.ACTIVE
                )
            if (sameCall || activeOther) {
                Log.d(TAG, "incoming_call ignored, activeCall exists callId=${existing.callId}")
                return
            }
        }

        lastCallId = callId
        lastCallAtMs = now

        try { PlaybackService.stop(applicationContext) } catch (_: Exception) {}
        try { CallAudioFocusManager.acquire(applicationContext) } catch (_: Exception) {}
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
