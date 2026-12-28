package com.shenselstudio.mesa.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ApiResult(
    val success: Boolean,
    val message: String?,
    val data: JSONObject?
)

object ApiClient {
    private const val BASE_URL = "https://mesa.shensel.com/api"

    // ============ Auth / профиль ============

    suspend fun register(phone: String, firstName: String, lastName: String, password: String, verifyToken: String, avatarBase64: String = ""): ApiResult =
        postRequest("$BASE_URL/register.php", JSONObject().apply {
            put("phone_number", phone); put("first_name", firstName); put("last_name", lastName)
            put("password", password); put("verify_token", verifyToken)
            if (avatarBase64.isNotEmpty()) put("avatar_base64", avatarBase64)
        })

    suspend fun registerWithEmail(
        email: String,
        firstName: String,
        lastName: String,
        password: String,
        emailVerifyToken: String,
        phone: String = "",
        avatarBase64: String = ""
    ): ApiResult =
        postRequest("$BASE_URL/register.php", JSONObject().apply {
            put("email", email)
            put("first_name", firstName)
            put("last_name", lastName)
            put("password", password)
            put("email_verify_token", emailVerifyToken)
            if (phone.isNotEmpty()) put("phone_number", phone)
            if (avatarBase64.isNotEmpty()) put("avatar_base64", avatarBase64)
        })

    suspend fun login(phone: String, password: String): ApiResult =
        postRequest("$BASE_URL/login.php", JSONObject().apply { put("phone_number", phone); put("password", password) })

    suspend fun loginWithEmail(email: String, password: String): ApiResult =
        postRequest("$BASE_URL/login.php", JSONObject().apply { put("email", email); put("password", password) })

    suspend fun loginWithGoogle(
        idToken: String,
        phone: String = "",
        firstName: String = "",
        lastName: String = "",
        email: String = "",
        avatarUrl: String = "",
        verifyToken: String = ""
    ): ApiResult =
        postRequest("$BASE_URL/google_login.php", JSONObject().apply {
            put("id_token", idToken)
            if (phone.isNotEmpty()) put("phone_number", phone)
            if (firstName.isNotEmpty()) put("first_name", firstName)
            if (lastName.isNotEmpty()) put("last_name", lastName)
            if (email.isNotEmpty()) put("email", email)
            if (avatarUrl.isNotEmpty()) put("avatar_url", avatarUrl)
            if (verifyToken.isNotEmpty()) put("verify_token", verifyToken)
        })

    // ============ SMS подтверждение ============

    suspend fun sendSmsCode(phone: String): ApiResult =
        postRequest("$BASE_URL/send_sms_code.php", JSONObject().apply { put("phone_number", phone) })

    suspend fun verifySmsCode(phone: String, code: String): ApiResult =
        postRequest("$BASE_URL/verify_sms_code.php", JSONObject().apply { put("phone_number", phone); put("code", code) })

    // ============ Email подтверждение ============

    suspend fun sendEmailCode(email: String): ApiResult =
        postRequest("$BASE_URL/send_email_code.php", JSONObject().apply { put("email", email) })

    suspend fun verifyEmailCode(email: String, code: String): ApiResult =
        postRequest("$BASE_URL/verify_email_code.php", JSONObject().apply { put("email", email); put("code", code) })

    suspend fun resetPassword(phone: String, verifyToken: String, newPassword: String): ApiResult =
        postRequest("$BASE_URL/reset_password.php", JSONObject().apply {
            put("phone_number", phone); put("verify_token", verifyToken); put("new_password", newPassword)
        })

    // ============ FCM ============

    suspend fun updateFcmToken(userId: Int, token: String, fcmToken: String): ApiResult =
        postRequest("$BASE_URL/update_fcm_token.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("fcm_token", fcmToken)
        })

    // ============ Контакты ============

    suspend fun getMesaContacts(phones: List<String>): ApiResult {
        val arr = JSONArray(); phones.forEach { arr.put(it) }
        return postRequest("$BASE_URL/get_mesa_contacts.php", JSONObject().apply { put("phones", arr) })
    }

    suspend fun getUserInfo(userId: Int, token: String): ApiResult =
        postRequest("$BASE_URL/get_user_info.php", JSONObject().apply { put("user_id", userId); put("token", token) })

    suspend fun updateEmail(userId: Int, token: String, email: String): ApiResult =
        postRequest("$BASE_URL/update_email.php", JSONObject().apply { put("user_id", userId); put("token", token); put("email", email) })

    suspend fun updateName(userId: Int, token: String, firstName: String, lastName: String): ApiResult =
        postRequest("$BASE_URL/update_name.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("first_name", firstName); put("last_name", lastName)
        })

    suspend fun deleteAccount(userId: Int, token: String): ApiResult =
        postRequest("$BASE_URL/delete_account.php", JSONObject().apply { put("user_id", userId); put("token", token) })

    suspend fun uploadAvatar(userId: Int, token: String, base64: String): ApiResult =
        postRequest("$BASE_URL/upload_avatar.php", JSONObject().apply { put("user_id", userId); put("token", token); put("avatar_base64", base64) })

    suspend fun updatePrivacy(userId: Int, token: String, showAvatar: String? = null, showLastSeen: String? = null, showReadReceipts: Boolean? = null): ApiResult {
        val body = JSONObject().apply {
            put("user_id", userId); put("token", token)
            showAvatar?.let { put("show_avatar", it) }
            showLastSeen?.let { put("show_last_seen", it) }
            showReadReceipts?.let { put("show_read_receipts", if (it) 1 else 0) }
        }
        return postRequest("$BASE_URL/update_privacy.php", body)
    }

    // ============ Звонки ============

    suspend fun saveCall(userId: Int, token: String, peerId: Int, chatId: Int, callType: String, status: String, durationSec: Int): ApiResult =
        postRequest("$BASE_URL/save_call.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("peer_id", peerId)
            put("chat_id", chatId); put("call_type", callType); put("status", status); put("duration_sec", durationSec)
        })

    suspend fun getCalls(userId: Int, token: String): ApiResult =
        postRequest("$BASE_URL/get_calls.php", JSONObject().apply { put("user_id", userId); put("token", token) })

    // ============ Личные чаты ============

    suspend fun createChat(userId: Int, token: String, peerId: Int): ApiResult =
        postRequest("$BASE_URL/create_chat.php", JSONObject().apply { put("user_id", userId); put("token", token); put("peer_id", peerId) })

    suspend fun deleteChat(userId: Int, token: String, chatId: Int): ApiResult =
        postRequest("$BASE_URL/delete_chat.php", JSONObject().apply { put("user_id", userId); put("token", token); put("chat_id", chatId) })

    // ============ Сообщения ============

    suspend fun sendMessage(
        userId: Int, token: String, chatId: Int, text: String = "",
        albumId: String? = null, forwardedFromName: String? = null, clientId: String? = null
    ): ApiResult =
        postRequest("$BASE_URL/send_message.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("text", text)
            albumId?.let { put("album_id", it) }
            forwardedFromName?.let { put("forwarded_from_name", it) }
            clientId?.let { put("client_id", it) }
        })

    suspend fun sendLocationMessage(userId: Int, token: String, chatId: Int, geoUri: String): ApiResult =
        postRequest("$BASE_URL/send_message.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("text", geoUri); put("media_type", "location")
        })

    suspend fun sendVoiceMessage(userId: Int, token: String, chatId: Int, audioBase64: String, durationMs: Int): ApiResult =
        postRequest("$BASE_URL/send_voice.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("audio_base64", audioBase64); put("duration_ms", durationMs)
        })

    suspend fun sendVoiceUrlMessage(userId: Int, token: String, chatId: Int, audioUrl: String, durationMs: Long, clientId: String? = null): ApiResult =
        postRequest("$BASE_URL/send_message.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId)
            put("audio_url", audioUrl); put("duration_ms", durationMs)
            clientId?.let { put("client_id", it) }
        })

    suspend fun uploadMedia(userId: Int, token: String, fileBase64: String, fileName: String, mimeType: String): ApiResult =
        postRequest("$BASE_URL/upload_media.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("file_base64", fileBase64); put("file_name", fileName); put("mime_type", mimeType)
        })

    suspend fun sendMediaMessage(
        userId: Int, token: String, chatId: Int, mediaUrl: String, mediaType: String,
        fileName: String, fileSize: Long, albumId: String? = null, forwardedFromName: String? = null,
        text: String = "", clientId: String? = null
    ): ApiResult =
        postRequest("$BASE_URL/send_message.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId)
            put("text", text)
            put("media_url", mediaUrl); put("media_type", mediaType)
            put("file_name", fileName); put("file_size", fileSize)
            albumId?.let { put("album_id", it) }
            forwardedFromName?.let { put("forwarded_from_name", it) }
            clientId?.let { put("client_id", it) }
        })

    suspend fun getMessages(userId: Int, token: String, chatId: Int, afterId: Int = 0): ApiResult =
        postRequest("$BASE_URL/get_messages.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("after_id", afterId)
        })

    suspend fun markDelivered(userId: Int, token: String, chatId: Int): ApiResult =
        postRequest("$BASE_URL/mark_delivered.php", JSONObject().apply { put("user_id", userId); put("token", token); put("chat_id", chatId) })

    suspend fun markRead(userId: Int, token: String, chatId: Int): ApiResult =
        postRequest("$BASE_URL/mark_read.php", JSONObject().apply { put("user_id", userId); put("token", token); put("chat_id", chatId) })

    suspend fun getChats(userId: Int, token: String): ApiResult =
        postRequest("$BASE_URL/get_chats.php", JSONObject().apply { put("user_id", userId); put("token", token) })

    suspend fun updatePresence(userId: Int, token: String, online: Boolean): ApiResult =
        postRequest("$BASE_URL/update_presence.php", JSONObject().apply { put("user_id", userId); put("token", token); put("online", if (online) 1 else 0) })

    suspend fun getPeerStatus(userId: Int, token: String, peerId: Int): ApiResult =
        postRequest("$BASE_URL/get_peer_status.php", JSONObject().apply { put("user_id", userId); put("token", token); put("peer_id", peerId) })

    // ============ Реакции ============

    suspend fun addReaction(userId: Int, token: String, messageId: Int, emoji: String): ApiResult =
        postRequest("$BASE_URL/add_reaction.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("message_id", messageId); put("emoji", emoji)
        })

    suspend fun removeReaction(userId: Int, token: String, messageId: Int): ApiResult =
        postRequest("$BASE_URL/remove_reaction.php", JSONObject().apply { put("user_id", userId); put("token", token); put("message_id", messageId) })

    // ============ Верификация сообщества ============

    suspend fun submitVerificationRequest(userId: Int, token: String, chatId: Int, contact: String, message: String): ApiResult =
        postRequest("$BASE_URL/submit_verification_request.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("contact", contact); put("message", message)
        })

    suspend fun uploadVerificationDocument(userId: Int, token: String, requestId: Int, fileBase64: String, fileName: String, mimeType: String): ApiResult =
        postRequest("$BASE_URL/upload_verification_document.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("request_id", requestId)
            put("file_base64", fileBase64); put("file_name", fileName); put("mime_type", mimeType)
        })

    suspend fun getVerificationStatus(userId: Int, token: String, chatId: Int): ApiResult =
        postRequest("$BASE_URL/get_verification_status.php", JSONObject().apply { put("user_id", userId); put("token", token); put("chat_id", chatId) })

    // ============ Блокировки ============

    suspend fun blockUser(userId: Int, token: String, peerId: Int): ApiResult =
        postRequest("$BASE_URL/block_user.php", JSONObject().apply { put("user_id", userId); put("token", token); put("peer_id", peerId) })

    suspend fun unblockUser(userId: Int, token: String, peerId: Int): ApiResult =
        postRequest("$BASE_URL/unblock_user.php", JSONObject().apply { put("user_id", userId); put("token", token); put("peer_id", peerId) })

    suspend fun getBlockedUsers(userId: Int, token: String): ApiResult =
        postRequest("$BASE_URL/get_blocked_users.php", JSONObject().apply { put("user_id", userId); put("token", token) })

    // ============ Сообщества и каналы ============

    suspend fun createCommunity(userId: Int, token: String, kind: String, title: String, description: String, avatarBase64: String, visibility: String, writePermission: String, memberIds: List<Int>): ApiResult {
        val arr = JSONArray(); memberIds.forEach { arr.put(it) }
        return postRequest("$BASE_URL/create_community.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("kind", kind); put("title", title); put("description", description)
            put("visibility", visibility); put("write_permission", writePermission); put("member_ids", arr)
            if (avatarBase64.isNotEmpty()) put("avatar_base64", avatarBase64)
        })
    }

    suspend fun getCommunities(userId: Int, token: String): ApiResult =
        postRequest("$BASE_URL/get_communities.php", JSONObject().apply { put("user_id", userId); put("token", token) })

    suspend fun getCommunity(userId: Int, token: String, chatId: Int): ApiResult =
        postRequest("$BASE_URL/get_community.php", JSONObject().apply { put("user_id", userId); put("token", token); put("chat_id", chatId) })

    suspend fun updateCommunity(userId: Int, token: String, chatId: Int, title: String? = null, description: String? = null, avatarBase64: String = "", visibility: String? = null, writePermission: String? = null, verified: Boolean? = null): ApiResult {
        val body = JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId)
            title?.let { put("title", it) }; description?.let { put("description", it) }
            visibility?.let { put("visibility", it) }; writePermission?.let { put("write_permission", it) }
            verified?.let { put("verified", if (it) 1 else 0) }
            if (avatarBase64.isNotEmpty()) put("avatar_base64", avatarBase64)
        }
        return postRequest("$BASE_URL/update_community.php", body)
    }

    suspend fun addCommunityMembers(userId: Int, token: String, chatId: Int, memberIds: List<Int>): ApiResult {
        val arr = JSONArray(); memberIds.forEach { arr.put(it) }
        return postRequest("$BASE_URL/add_community_members.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("member_ids", arr)
        })
    }

    suspend fun removeCommunityMember(userId: Int, token: String, chatId: Int, targetUserId: Int): ApiResult =
        postRequest("$BASE_URL/remove_community_member.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("target_user_id", targetUserId)
        })

    suspend fun leaveCommunity(userId: Int, token: String, chatId: Int): ApiResult =
        postRequest("$BASE_URL/leave_community.php", JSONObject().apply { put("user_id", userId); put("token", token); put("chat_id", chatId) })

    suspend fun deleteCommunity(userId: Int, token: String, chatId: Int): ApiResult =
        postRequest("$BASE_URL/delete_community.php", JSONObject().apply { put("user_id", userId); put("token", token); put("chat_id", chatId) })

    suspend fun updateWriters(userId: Int, token: String, chatId: Int, writerIds: List<Int>): ApiResult {
        val arr = JSONArray(); writerIds.forEach { arr.put(it) }
        return postRequest("$BASE_URL/update_writers.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("chat_id", chatId); put("writer_ids", arr)
        })
    }

    // ============ Превью ссылок ============

    suspend fun getLinkPreview(url: String): ApiResult =
        postRequest("$BASE_URL/get_link_preview.php", JSONObject().apply { put("url", url) })

    // ============ Жалобы и отзывы ============

    suspend fun submitComplaint(userId: Int, token: String, targetType: String, targetId: Int, reason: String, comment: String = ""): ApiResult =
        postRequest("$BASE_URL/submit_complaint.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("target_type", targetType)
            put("target_id", targetId); put("reason", reason); put("comment", comment)
        })

    suspend fun submitFeedback(userId: Int, token: String, text: String, contact: String = "", appVersion: String = "", platform: String = "android"): ApiResult =
        postRequest("$BASE_URL/submit_feedback.php", JSONObject().apply {
            put("user_id", userId); put("token", token); put("text", text)
            put("contact", contact); put("app_version", appVersion); put("platform", platform)
        })

    // ============ Обновления ============

    suspend fun checkUpdate(): ApiResult =
        postRequest("$BASE_URL/check_update.php", JSONObject())

    // ============ Транспорт ============

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private suspend fun postRequest(urlString: String, body: JSONObject): ApiResult =
        withContext(Dispatchers.IO) {
            try {
                val requestBody = RequestBody.create(JSON_MEDIA_TYPE, body.toString())
                val request = Request.Builder()
                    .url(urlString)
                    .post(requestBody)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val code = response.code
                    val respText = response.body?.string().orEmpty()
                    val json = try {
                        JSONObject(respText)
                    } catch (_: Exception) {
                        JSONObject().put("error", "Некорректный ответ сервера ($code)")
                    }

                    ApiResult(
                        success = response.isSuccessful && json.optBoolean("success", false),
                        message = json.optString("error").takeIf { it.isNotEmpty() }
                            ?: json.optString("message").takeIf { it.isNotEmpty() },
                        data = json
                    )
                }
            } catch (e: Exception) {
                ApiResult(false, "Сеть недоступна: ${e.javaClass.simpleName}: ${e.message}", null)
            }
        }
}
