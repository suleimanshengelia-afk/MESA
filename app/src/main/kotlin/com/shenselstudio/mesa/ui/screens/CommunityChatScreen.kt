package com.shenselstudio.mesa.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.ContactsContract
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.*
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.components.ChatWallpaperBackground
import com.shenselstudio.mesa.ui.components.LinkPreviewCard
import com.shenselstudio.mesa.ui.components.LinkText
import com.shenselstudio.mesa.ui.components.MediaCache
import com.shenselstudio.mesa.ui.components.MediaThumb
import com.shenselstudio.mesa.ui.components.QuickReactionsBar
import com.shenselstudio.mesa.ui.components.ReactionBar
import com.shenselstudio.mesa.ui.components.ReactionPickerSheet
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.AudioPlayerHelper
import com.shenselstudio.mesa.utils.ChatExporter
import com.shenselstudio.mesa.utils.LocationHelper
import com.shenselstudio.mesa.utils.MediaSaver
import com.shenselstudio.mesa.utils.MediaUtils
import com.shenselstudio.mesa.utils.NotificationHelper
import com.shenselstudio.mesa.utils.PlaybackService
import com.shenselstudio.mesa.utils.UrlUtils
import com.shenselstudio.mesa.utils.VoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

private enum class GroupSheetMode { NONE, EMOJI, ATTACH }

private sealed class GroupRenderItem {
    data class Header(val label: String, val key: String) : GroupRenderItem()
    data class Single(val msg: ChatMessage) : GroupRenderItem()
    data class Album(val albumId: String, val msgs: List<ChatMessage>) : GroupRenderItem()
}

private const val QUICK_REACTION_EMOJI = "❤️"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CommunityChatScreen(
    communityId: Int,
    onBackClick: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val context = LocalContext.current
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    var community by remember { mutableStateOf(CommunityStore.getDetail(communityId)) }
    var isInitializing by remember { mutableStateOf(community == null) }

    var textState by remember { mutableStateOf(TextFieldValue("")) }
    var sheetMode by remember { mutableStateOf(GroupSheetMode.NONE) }
    val scope = rememberCoroutineScope()

    var pendingFiles by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val inputFocusRequester = remember { FocusRequester() }

    var menuExpanded by remember { mutableStateOf(false) }
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showMuteDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    var reportReason by remember { mutableStateOf("") }
    var reportComment by remember { mutableStateOf("") }
    var reportSubmitting by remember { mutableStateOf(false) }

    var typingUsers by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var lastTypingSentAt by remember { mutableStateOf(0L) }

    val wsAuthed by WebSocketManager.authed.collectAsState()

    var selectedMessageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showForwardPicker by remember { mutableStateOf(false) }

    var showReactionPicker by remember { mutableStateOf(false) }
    var reactionPickerTarget by remember { mutableStateOf<ChatMessage?>(null) }

    BackHandler(enabled = true) {
        if (showReactionPicker) {
            showReactionPicker = false; reactionPickerTarget = null
        } else if (selectedMessageIds.isNotEmpty()) selectedMessageIds = emptySet()
        else if (pendingFiles.isNotEmpty()) pendingFiles = emptyList()
        else onBackClick()
    }

    var isRecording by remember { mutableStateOf(false) }
    var isUploadingVoice by remember { mutableStateOf(false) }
    var isUploadingMedia by remember { mutableStateOf(false) }
    var recordingDurationMs by remember { mutableStateOf(0L) }
    var slideOffsetX by remember { mutableStateOf(0f) }

    var viewerOpen by remember { mutableStateOf(false) }
    var viewerStartIndex by remember { mutableStateOf(0) }

    val recorder = remember { VoiceRecorder(context) }
    val isMuted = MutedChats.isMuted(communityId.toString())

    val density = LocalDensity.current
    val keyboardVisible = WindowInsets.ime.getBottom(density) > 0

    fun toggleReaction(msg: ChatMessage, emoji: String) {
        if (msg.serverId <= 0 || userId <= 0 || communityId <= 0) return
        if (msg.isDeleted) return
        val existing = msg.reactions.firstOrNull { it.userId == userId }
        val remove = existing != null && existing.emoji == emoji
        ChatMessagesStore.toggleReactionLocally(communityId, msg.serverId, userId, emoji)
        val serverId = msg.serverId
        scope.launch {
            val wsOk = try {
                if (remove) WebSocketManager.sendReactionRemove(serverId)
                else WebSocketManager.sendReactionAdd(serverId, emoji)
            } catch (e: Exception) {
                Log.e("Reaction", "ws send failed: ${e.message}")
                false
            }
            if (!wsOk) {
                try {
                    if (remove) ApiClient.removeReaction(userId, token, serverId)
                    else ApiClient.addReaction(userId, token, serverId, emoji)
                } catch (_: Exception) {}
            }
        }
    }

    LaunchedEffect(sheetMode) {
        when (sheetMode) {
            GroupSheetMode.EMOJI, GroupSheetMode.ATTACH -> {
                focusManager.clearFocus()
                keyboardController?.hide()
            }
            GroupSheetMode.NONE -> { }
        }
    }

    var typingResetAt by remember { mutableStateOf(0L) }
    LaunchedEffect(typingUsers) {
        if (typingUsers.isNotEmpty()) {
            typingResetAt = System.currentTimeMillis() + 3500L
            delay(3500L)
            if (System.currentTimeMillis() >= typingResetAt) {
                typingUsers = emptySet()
            }
        }
    }

    val activeCall by produceState<ActiveCall?>(initialValue = CallManager.activeCall) {
        while (true) {
            value = CallManager.activeCall
            delay(300)
        }
    }
    LaunchedEffect(activeCall?.callId) {
        if (activeCall != null && isRecording) {
            try { recorder.cancel() } catch (_: Exception) {}
            isRecording = false
            slideOffsetX = 0f
            recordingDurationMs = 0L
        }
    }

    fun sendCurrentLocation() {
        val loc = LocationHelper.getLastKnownLocation(context)
        if (loc == null) {
            Toast.makeText(context, context.getString(R.string.profile_last_seen_recently), Toast.LENGTH_SHORT).show()
            return
        }
        if (communityId <= 0) return

        val geoUri = "geo:${loc.latitude},${loc.longitude}"
        val localId = java.util.UUID.randomUUID().toString()
        val local = ChatMessage(
            id = localId, clientId = localId, chatId = communityId, isMe = true, senderId = userId,
            type = MessageType.LOCATION, text = geoUri, status = MessageStatus.SENDING
        )
        ChatMessagesStore.add(local)

        scope.launch {
            val result = ApiClient.sendLocationMessage(userId, token, communityId, geoUri)
            if (result.success && result.data != null) {
                val serverId = result.data.optInt("message_id", 0)
                if (serverId > 0) {
                    ChatMessagesStore.markSent(communityId, localId, serverId)
                }
            } else {
                Toast.makeText(context, result.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun sendPendingFilesWithText() {
        val uris = pendingFiles
        val initialText = textState.text.trim()
        if (uris.isEmpty() && initialText.isBlank()) return

        pendingFiles = emptyList()
        textState = TextFieldValue("")

        if (uris.isEmpty()) {
            if (initialText.isNotBlank()) {
                val localId = java.util.UUID.randomUUID().toString()
                val local = ChatMessage(
                    id = localId, clientId = localId, chatId = communityId, isMe = true, senderId = userId,
                    type = MessageType.TEXT, text = initialText, status = MessageStatus.SENDING
                )
                ChatMessagesStore.add(local)
                scope.launch {
                    val result = ApiClient.sendMessage(userId, token, communityId, initialText, clientId = localId)
                    if (result.success && result.data != null) {
                        val serverId = result.data.optInt("message_id", 0)
                        if (serverId > 0) {
                            ChatMessagesStore.markSent(communityId, localId, serverId)
                        }
                    }
                }
            }
            return
        }

        scope.launch {
            isUploadingMedia = true
            try {
                val batches = uris.chunked(10)
                var textToSend = initialText

                for ((batchIndex, batch) in batches.withIndex()) {
                    val albumId = if (batch.size > 1) UUID.randomUUID().toString() else ""
                    for ((fileIndex, uri) in batch.withIndex()) {
                        try {
                            val info = withContext(Dispatchers.IO) { MediaUtils.getFileInfo(context, uri) } ?: continue
                            val base64 = withContext(Dispatchers.IO) { MediaUtils.encodeToBase64WithCompression(context, uri, info.mime) }

                            if (base64.isNullOrEmpty()) {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "${info.name}: ${MediaUtils.formatSize(MediaUtils.MAX_SIZE_BYTES)}", Toast.LENGTH_LONG).show()
                                }
                                continue
                            }

                            val upload = ApiClient.uploadMedia(userId, token, base64, info.name, info.mime)
                            if (!upload.success || upload.data == null) continue

                            val mediaUrl = upload.data.optString("media_url")
                            val mediaType = upload.data.optString("media_type")
                            val fileSize = upload.data.optLong("file_size", info.size)

                            val localId = java.util.UUID.randomUUID().toString()
                            val sendText = if (batchIndex == 0 && fileIndex == 0) textToSend else ""

                            val send = ApiClient.sendMediaMessage(
                                userId, token, communityId, mediaUrl, mediaType, info.name, fileSize,
                                albumId = albumId.takeIf { it.isNotBlank() },
                                text = sendText,
                                clientId = localId
                            )

                            if (send.success && send.data != null) {
                                val serverId = send.data.optInt("message_id", 0)
                                ChatMessagesStore.addAll(
                                    communityId,
                                    listOf(
                                        ChatMessage(
                                            id = localId, clientId = localId, serverId = serverId,
                                            chatId = communityId, senderId = userId, isMe = true,
                                            type = when (mediaType) {
                                                "image" -> MessageType.IMAGE
                                                "video" -> MessageType.VIDEO
                                                else -> MessageType.DOCUMENT
                                            },
                                            text = sendText,
                                            mediaUrl = mediaUrl, mediaType = mediaType,
                                            fileName = info.name, fileSize = fileSize,
                                            status = MessageStatus.SENT, albumId = albumId
                                        )
                                    )
                                )
                                if (sendText.isNotEmpty()) textToSend = ""
                            }
                        } catch (e: Exception) {
                            Log.e("CommunityChat", "batch item fail: ${e.message}")
                        }
                    }
                }

                if (textToSend.isNotBlank()) {
                    withContext(Dispatchers.Main) {
                        val localId = java.util.UUID.randomUUID().toString()
                        val local = ChatMessage(
                            id = localId, clientId = localId, chatId = communityId, isMe = true, senderId = userId,
                            type = MessageType.TEXT, text = textToSend, status = MessageStatus.SENDING
                        )
                        ChatMessagesStore.add(local)
                        val result = ApiClient.sendMessage(userId, token, communityId, textToSend, clientId = localId)
                        if (result.success && result.data != null) {
                            val serverId = result.data.optInt("message_id", 0)
                            if (serverId > 0) {
                                ChatMessagesStore.markSent(communityId, localId, serverId)
                            }
                        }
                    }
                }

            } finally {
                isUploadingMedia = false
            }
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uris = extractUrisFromIntent(result.data)
            if (uris.isNotEmpty()) pendingFiles = pendingFiles + uris
        }
    }
    val docPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uris = extractUrisFromIntent(result.data)
            if (uris.isNotEmpty()) pendingFiles = pendingFiles + uris
        }
    }

    fun launchMediaPicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try { mediaPickerLauncher.launch(intent) } catch (_: Exception) { Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show() }
    }

    fun launchDocPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/*", "audio/*", "text/*", "message/*", "font/*"))
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try { docPickerLauncher.launch(intent) } catch (_: Exception) { Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show() }
    }

    val contactLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            val name = readContactName(context, uri)
            Toast.makeText(context, name ?: "—", Toast.LENGTH_SHORT).show()
        }
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) sendCurrentLocation()
        else Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try { PlaybackService.stop(context) } catch (_: Exception) {}
            if (recorder.start()) { isRecording = true; slideOffsetX = 0f }
        }
    }

    LaunchedEffect(communityId) {
        if (token.isEmpty() || userId == 0) return@LaunchedEffect
        delay(220)
        val result = ApiClient.getCommunity(userId, token, communityId)
        if (result.success && result.data != null) {
            val c = result.data.optJSONObject("community")
            if (c != null) {
                val membersArr = c.optJSONArray("members")
                val members = mutableListOf<CommunityMember>()
                if (membersArr != null) {
                    for (i in 0 until membersArr.length()) {
                        val m = membersArr.getJSONObject(i)
                        members.add(CommunityMember(userId = m.getInt("user_id"), role = m.optString("role"), username = m.optString("username"), phone = m.optString("phone"), avatarUrl = m.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" }))
                    }
                }
                val writersArr = c.optJSONArray("writers")
                val writers = mutableListOf<Int>()
                if (writersArr != null) for (i in 0 until writersArr.length()) writers.add(writersArr.getInt(i))
                val loaded = Community(
                    id = c.getInt("id"), kind = c.optString("kind", "group"), title = c.optString("title"),
                    description = c.optString("description"), avatarUrl = c.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" },
                    visibility = c.optString("visibility", "open"), writePermission = c.optString("write_permission", "all"),
                    verified = c.optBoolean("verified"), createdBy = c.optInt("created_by", 0), myRole = c.optString("my_role", "member"),
                    membersCount = members.size, members = members, membersVisible = c.optBoolean("members_visible", true), writerIds = writers
                )
                community = loaded
                CommunityStore.updateDetails(loaded)
            }
        }
        isInitializing = false
        val msgResult = ApiClient.getMessages(userId, token, communityId, 0)
        if (msgResult.success && msgResult.data != null) {
            val arr = msgResult.data.optJSONArray("messages")
            val list = mutableListOf<ChatMessage>()
            if (arr != null) for (i in 0 until arr.length()) list.add(parseGroupMessage(arr.getJSONObject(i), communityId))
            ChatMessagesStore.addAll(communityId, list)
        }
    }

    LaunchedEffect(communityId) {
        if (communityId <= 0) return@LaunchedEffect
        delay(200)
        while (true) {
            if (token.isEmpty() || userId == 0) { delay(3000); continue }
            val existing = ChatMessagesStore.get(communityId)
            val lastServerId = existing.maxOfOrNull { it.serverId } ?: 0
            val result = ApiClient.getMessages(userId, token, communityId, lastServerId)
            if (result.success && result.data != null) {
                val arr = result.data.optJSONArray("messages")
                val list = mutableListOf<ChatMessage>()
                if (arr != null) for (i in 0 until arr.length()) list.add(parseGroupMessage(arr.getJSONObject(i), communityId))
                if (list.isNotEmpty()) ChatMessagesStore.addAll(communityId, list)
            }
            delay(3000)
        }
    }

    LaunchedEffect(communityId, userId) {
        if (communityId <= 0 || userId == 0) return@LaunchedEffect
        WebSocketManager.events.collect { msg ->
            try {
                when (msg.optString("type")) {
                    "new_message" -> {
                        val msgChatId = msg.optInt("chat_id")
                        if (msgChatId != communityId) return@collect
                        val serverId = msg.optInt("message_id")
                        val senderId = msg.optInt("sender_id")
                        val clientId = msg.optString("client_id")
                        val text = msg.optString("text")
                        val audioUrl = msg.optString("audio_url").takeIf { it.isNotEmpty() && it != "null" }
                        val mediaUrl = msg.optString("media_url").takeIf { it.isNotEmpty() && it != "null" }
                        val mediaType = msg.optString("media_type").takeIf { it.isNotEmpty() && it != "null" }
                        val fileName = msg.optString("file_name").takeIf { it.isNotEmpty() && it != "null" }
                        val fileSize = msg.optLong("file_size", 0L)
                        val durationMs = msg.optLong("duration_ms", 0L)
                        val createdAt = msg.optString("created_at")
                        val albumId = msg.optString("album_id").takeIf { it.isNotEmpty() && it != "null" } ?: ""
                        val forwardedFromName = msg.optString("forwarded_from_name").takeIf { it.isNotEmpty() && it != "null" } ?: ""

                        val type = when {
                            audioUrl != null -> MessageType.VOICE
                            mediaType == "location" -> MessageType.LOCATION
                            mediaType == "image" -> MessageType.IMAGE
                            mediaType == "video" -> MessageType.VIDEO
                            mediaType == "document" -> MessageType.DOCUMENT
                            else -> MessageType.TEXT
                        }

                        val incoming = ChatMessage(
                            id = "srv_$serverId", clientId = clientId, serverId = serverId,
                            chatId = msgChatId, senderId = senderId, isMe = senderId == userId,
                            type = type, text = text, audioPath = audioUrl, durationMs = durationMs,
                            mediaUrl = mediaUrl, mediaType = mediaType, fileName = fileName,
                            fileSize = fileSize, timestamp = parseDateGroup(createdAt),
                            status = MessageStatus.SENT, albumId = albumId, forwardedFromName = forwardedFromName
                        )

                        val replaced = if (clientId.isNotEmpty()) ChatMessagesStore.replaceByClientId(msgChatId, clientId, incoming) else false
                        if (!replaced) ChatMessagesStore.addAll(msgChatId, listOf(incoming))
                        typingUsers = typingUsers - senderId
                    }
                    "message_deleted" -> {
                        val msgChatId = msg.optInt("chat_id")
                        val serverId = msg.optInt("message_id")
                        if (msgChatId == communityId && serverId > 0) ChatMessagesStore.markDeleted(communityId, serverId)
                    }
                    "message_edited" -> {
                        val msgChatId = msg.optInt("chat_id")
                        val serverId = msg.optInt("message_id")
                        val newText = msg.optString("text")
                        val editedAtStr = msg.optString("edited_at")
                        if (msgChatId == communityId && serverId > 0) ChatMessagesStore.updateEdited(communityId, serverId, newText, parseDateGroup(editedAtStr))
                    }
                    "reaction_updated" -> {
                        val msgChatId = msg.optInt("chat_id")
                        val messageId = msg.optInt("message_id")
                        if (msgChatId == communityId && messageId > 0) {
                            val arr = msg.optJSONArray("reactions")
                            val reactions = mutableListOf<MessageReaction>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val o = arr.optJSONObject(i) ?: continue
                                    reactions.add(MessageReaction(userId = o.optInt("user_id", 0), emoji = o.optString("emoji", "")))
                                }
                            }
                            ChatMessagesStore.updateReactions(communityId, messageId, reactions)
                        }
                    }
                    "user_typing" -> {
                        if (msg.optInt("chat_id") == communityId) {
                            val fromId = msg.optInt("user_id")
                            if (fromId > 0 && fromId != userId) typingUsers = typingUsers + fromId
                        }
                    }
                }
            } catch (_: Exception) { }
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingDurationMs = 0L
            val start = System.currentTimeMillis()
            while (isRecording) {
                recordingDurationMs = System.currentTimeMillis() - start
                delay(80)
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "dot"
    )

    DisposableEffect(Unit) { onDispose { recorder.release() } }

    val allMessages = ChatMessagesStore.get(communityId)
    val filteredMessages = if (searchQuery.isBlank() || !searchActive) allMessages else allMessages.filter { it.text.contains(searchQuery, ignoreCase = true) }

    val messages = filteredMessages.distinctBy { it.id }

    val allMediaMessages = remember(allMessages) {
        allMessages.filter { !it.isDeleted && (it.type == MessageType.IMAGE || it.type == MessageType.VIDEO) && !it.mediaUrl.isNullOrBlank() }
    }

    val baseItems = buildListItemsWithDates(context, messages)
    val renderItems = remember(baseItems) { buildGroupRenderItems(baseItems) }

    val listState = rememberLazyListState()
    val itemCount = renderItems.size

    LaunchedEffect(itemCount) {
        if (itemCount == 0) return@LaunchedEffect
        if (listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0)
    }

    if (viewerOpen && allMediaMessages.isNotEmpty()) {
        MediaViewerScreen(
            mediaItems = allMediaMessages,
            startIndex = viewerStartIndex.coerceIn(0, allMediaMessages.lastIndex),
            onBackClick = { viewerOpen = false }
        )
        return
    }

    val c = community
    val displayName = c?.title ?: "Community"
    val avatarUrl = c?.avatarUrl
    val subtitle = when {
        c == null -> ""
        c.kind == "channel" -> stringResource(id = R.string.comm_subscribers_count, c.membersCount)
        else -> stringResource(id = R.string.comm_members_count, c.membersCount)
    }
    val canWrite = remember(c) {
        if (c == null) false
        else when (c.kind) {
            "channel" -> c.myRole == "owner" || c.myRole == "admin"
            else -> when (c.writePermission) {
                "all" -> true
                "admins" -> c.myRole == "owner" || c.myRole == "admin"
                "selected" -> c.writerIds.contains(userId)
                else -> true
            }
        }
    }
    val canReact = selectedMessageIds.size == 1 && allMessages.any {
        it.id in selectedMessageIds && it.serverId > 0 && !it.isDeleted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PurpleBackground)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
        if (selectedMessageIds.isEmpty()) {
            TopAppBar(
                title = {
                    if (searchActive) {
                        OutlinedTextField(
                            value = searchQuery, onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(id = R.string.chat_search_hint), color = LightText.copy(alpha = 0.5f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MintGreen, unfocusedBorderColor = LightText.copy(alpha = 0.4f),
                                focusedTextColor = LightText, unfocusedTextColor = LightText, cursorColor = MintGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(end = 8.dp)
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onOpenDetail() }) {
                            AvatarImage(url = avatarUrl, name = displayName, size = 40.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(displayName, color = LightText, fontSize = 17.sp, maxLines = 1)
                                    if (c?.verified == true) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(Icons.Default.Verified, contentDescription = "Verified", tint = Color(0xFF4FC3F7), modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text(
                                    text = if (typingUsers.isNotEmpty()) stringResource(id = R.string.chat_typing) else subtitle,
                                    color = if (typingUsers.isNotEmpty()) MintGreen else LightText.copy(alpha = 0.5f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (searchActive) { searchActive = false; searchQuery = "" } else onBackClick()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MintGreen) }
                },
                actions = {
                    if (!searchActive) {
                        IconButton(onClick = { onOpenDetail() }) { Icon(Icons.Default.Info, stringResource(id = R.string.comm_info), tint = MintGreen) }
                        IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Default.MoreVert, "Menu", tint = LightText) }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }, modifier = Modifier.background(SurfaceGray)) {
                            DropdownMenuItem(text = { Text(stringResource(id = R.string.comm_info), color = LightText) }, onClick = { menuExpanded = false; onOpenDetail() }, leadingIcon = { Icon(Icons.Default.Info, null, tint = MintGreen) })
                            DropdownMenuItem(text = { Text(stringResource(id = R.string.common_search), color = LightText) }, onClick = { menuExpanded = false; searchActive = true }, leadingIcon = { Icon(Icons.Default.Search, null, tint = MintGreen) })
                            DropdownMenuItem(text = { Text(stringResource(id = R.string.chat_export), color = LightText) }, onClick = { menuExpanded = false; showExportDialog = true }, leadingIcon = { Icon(Icons.Default.FileDownload, null, tint = MintGreen) })
                            DropdownMenuItem(text = { Text(if (isMuted) stringResource(id = R.string.chat_unmute) else stringResource(id = R.string.chat_mute), color = LightText) }, onClick = {
                                menuExpanded = false
                                if (isMuted) MutedChats.unmute(context, communityId.toString()) else showMuteDialog = true
                            }, leadingIcon = { Icon(if (isMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff, null, tint = MintGreen) })
                            DropdownMenuItem(text = { Text(stringResource(id = R.string.chat_report), color = LightText) }, onClick = { menuExpanded = false; showReportDialog = true }, leadingIcon = { Icon(Icons.Default.Flag, null, tint = MintGreen) })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
            )
        } else {
            SelectionTopBar(
                selectedCount = selectedMessageIds.size,
                canEdit = false,
                canDelete = selectedMessageIds.all { id -> val m = allMessages.firstOrNull { it.id == id }; m != null && m.isMe && !m.isDeleted },
                canDownload = selectedMessageIds.size == 1 && allMessages.any {
                    it.id in selectedMessageIds && !it.isDeleted && (it.type == MessageType.IMAGE || it.type == MessageType.VIDEO || it.type == MessageType.VOICE || it.type == MessageType.DOCUMENT) && !(it.mediaUrl.isNullOrBlank() && it.audioPath.isNullOrBlank())
                },
                canReact = canReact,
                onCancel = { selectedMessageIds = emptySet() },
                onForward = { showForwardPicker = true },
                onEdit = {},
                onDelete = { showDeleteConfirm = true },
                onDownload = {
                    val msg = allMessages.firstOrNull { it.id in selectedMessageIds }
                    if (msg != null && communityId > 0) {
                        scope.launch {
                            val sub = MediaSaver.saveSingle(context, communityId, msg)
                            if (sub != null) {
                                val name = msg.fileName ?: context.getString(R.string.msg_file)
                                Toast.makeText(context, context.getString(R.string.msg_saved_to, sub), Toast.LENGTH_SHORT).show()
                                NotificationHelper.showFileSavedNotification(context, name, sub)
                            } else Toast.makeText(context, context.getString(R.string.msg_save_error), Toast.LENGTH_SHORT).show()
                            selectedMessageIds = emptySet()
                        }
                    }
                },
                onReact = {
                    val msg = allMessages.firstOrNull { it.id in selectedMessageIds }
                    if (msg != null && msg.serverId > 0 && !msg.isDeleted) {
                        reactionPickerTarget = msg
                        showReactionPicker = true
                    }
                }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            ChatWallpaperBackground()

            if (renderItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.ChatBubbleOutline, null, tint = MintGreen.copy(alpha = 0.4f), modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(if (isInitializing) stringResource(id = R.string.chat_loading) else stringResource(id = R.string.chat_no_messages), color = LightText.copy(alpha = 0.6f), fontSize = 15.sp)
                    }
                }
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp), reverseLayout = true) {
                    itemsIndexed(
                        items = renderItems.asReversed(),
                        key = { index, item -> when (item) { is GroupRenderItem.Header -> "h_${item.key}_$index"; is GroupRenderItem.Single -> item.msg.id; is GroupRenderItem.Album -> "a_${item.albumId}" } },
                        contentType = { _, item -> when (item) { is GroupRenderItem.Header -> "header"; is GroupRenderItem.Single -> item.msg.type.name; is GroupRenderItem.Album -> "album" } }
                    ) { _, item ->
                        when (item) {
                            is GroupRenderItem.Header -> DateHeaderRow(item.label)
                            is GroupRenderItem.Single -> {
                                val msg = item.msg
                                GroupMessageBubble(
                                    msg = msg, communityId = communityId, communityName = displayName, myUserId = userId,
                                    selectionMode = selectedMessageIds.isNotEmpty(), isSelected = msg.id in selectedMessageIds,
                                    onToggleSelect = { selectedMessageIds = if (msg.id in selectedMessageIds) selectedMessageIds - msg.id else selectedMessageIds + msg.id },
                                    onLongPress = { if (selectedMessageIds.isEmpty()) selectedMessageIds = setOf(msg.id) },
                                    onMediaClick = { clicked ->
                                        val idx = allMediaMessages.indexOfFirst { it.id == clicked.id }
                                        if (idx >= 0) { viewerStartIndex = idx; viewerOpen = true }
                                    },
                                    onQuickReact = { if (selectedMessageIds.isEmpty() && msg.serverId > 0 && !msg.isDeleted) toggleReaction(msg, QUICK_REACTION_EMOJI) },
                                    onReactionToggle = { emoji -> toggleReaction(msg, emoji) }
                                )
                            }
                            is GroupRenderItem.Album -> {
                                GroupAlbumBubble(
                                    msgs = item.msgs, isMine = item.msgs.firstOrNull()?.isMe == true,
                                    selectionMode = selectedMessageIds.isNotEmpty(), isSelected = item.msgs.any { it.id in selectedMessageIds },
                                    onLongPress = { if (selectedMessageIds.isEmpty()) selectedMessageIds = item.msgs.map { it.id }.toSet() },
                                    onToggleSelect = {
                                        val anySelected = item.msgs.any { it.id in selectedMessageIds }
                                        selectedMessageIds = if (anySelected) selectedMessageIds - item.msgs.map { it.id }.toSet() else selectedMessageIds + item.msgs.map { it.id }
                                    },
                                    onMediaClick = { clicked ->
                                        val idx = allMediaMessages.indexOfFirst { it.id == clicked.id }
                                        if (idx >= 0) { viewerStartIndex = idx; viewerOpen = true }
                                    },
                                    onQuickReact = { msg -> if (selectedMessageIds.isEmpty() && msg.serverId > 0 && !msg.isDeleted) toggleReaction(msg, QUICK_REACTION_EMOJI) }
                                )
                            }
                        }
                    }
                }
            }
            if (isUploadingMedia) {
                Box(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(SurfaceGray.copy(alpha = 0.9f)).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(id = R.string.chat_uploading_files), color = LightText, fontSize = 14.sp)
                    }
                }
            }
        }

        if (selectedMessageIds.isEmpty() && canWrite) {
            if (pendingFiles.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().background(SurfaceGray).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pendingFiles) { uri ->
                            val mime = context.contentResolver.getType(uri) ?: ""
                            Box(modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.1f))) {
                                if (mime.startsWith("image/")) {
                                    androidx.compose.foundation.Image(
                                        bitmap = remember(uri) {
                                            try {
                                                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                                                var sample = 1
                                                while (opts.outWidth / sample > 256 || opts.outHeight / sample > 256) { sample *= 2 }
                                                val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
                                                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts2)?.asImageBitmap() }
                                            } catch (_: Exception) { null }
                                        } ?: androidx.compose.ui.graphics.ImageBitmap(1, 1),
                                        contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.InsertDriveFile, null, tint = MintGreen, modifier = Modifier.align(Alignment.Center).size(32.dp))
                                }
                                Box(
                                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(18.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable { pendingFiles = pendingFiles - uri },
                                    contentAlignment = Alignment.Center
                                ) { Icon(Icons.Default.Close, "Delete", tint = Color.White, modifier = Modifier.size(12.dp)) }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = if (keyboardVisible) 4.dp else 16.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Row(
                    modifier = Modifier.weight(1f).background(SurfaceGray, RoundedCornerShape(24.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isRecording || isUploadingVoice) {
                        Row(modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(10.dp).background(Color(0xFFE53935).copy(alpha = dotAlpha), CircleShape))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(if (isUploadingVoice) stringResource(id = R.string.chat_sending) else formatDurationGroup(recordingDurationMs), color = LightText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            if (isRecording) {
                                Spacer(modifier = Modifier.weight(1f))
                                val cancelAlpha = (1f - (abs(slideOffsetX) / 300f)).coerceIn(0f, 1f)
                                Text(stringResource(id = R.string.chat_cancel_recording), color = MintGreen.copy(alpha = cancelAlpha * 0.75f), fontSize = 12.sp)
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                                if (sheetMode == GroupSheetMode.EMOJI) {
                                    sheetMode = GroupSheetMode.NONE
                                    inputFocusRequester.requestFocus()
                                    keyboardController?.show()
                                } else {
                                    sheetMode = GroupSheetMode.EMOJI
                                    keyboardController?.hide()
                                }
                            },
                            contentAlignment = Alignment.Center
                        ) { Icon(if (sheetMode == GroupSheetMode.EMOJI) Icons.Default.Keyboard else Icons.Default.EmojiEmotions, "Emoji", tint = MintGreen, modifier = Modifier.size(22.dp)) }

                        BasicTextField(
                            value = textState.text, onValueChange = { newText ->
                                textState = TextFieldValue(newText)
                                val now = System.currentTimeMillis()
                                if (newText.isNotBlank() && communityId > 0 && wsAuthed && now - lastTypingSentAt > 3000L) {
                                    lastTypingSentAt = now
                                    WebSocketManager.sendTyping(communityId)
                                }
                            },
                            textStyle = TextStyle(color = LightText, fontSize = 15.sp),
                            cursorBrush = SolidColor(MintGreen), singleLine = false, maxLines = 4,
                            modifier = Modifier.weight(1f).focusRequester(inputFocusRequester).onFocusChanged { focusState ->
                                if (focusState.isFocused && sheetMode != GroupSheetMode.NONE) {
                                    sheetMode = GroupSheetMode.NONE
                                }
                            }.padding(horizontal = 4.dp, vertical = 10.dp),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (textState.text.isEmpty()) Text(stringResource(id = R.string.chat_message_hint), color = LightText.copy(alpha = 0.5f), fontSize = 15.sp)
                                    inner()
                                }
                            }
                        )

                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                                if (sheetMode == GroupSheetMode.ATTACH) {
                                    sheetMode = GroupSheetMode.NONE
                                    inputFocusRequester.requestFocus()
                                    keyboardController?.show()
                                } else {
                                    sheetMode = GroupSheetMode.ATTACH
                                    keyboardController?.hide()
                                }
                            },
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.AttachFile, "Attach", tint = MintGreen, modifier = Modifier.size(22.dp)) }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier.size(46.dp).clip(CircleShape).background(
                        when {
                            isRecording -> Color(0xFFE53935)
                            isUploadingVoice || isUploadingMedia -> MintGreen.copy(alpha = 0.5f)
                            else -> MintGreen
                        }
                    ).then(
                        if (isUploadingVoice || isUploadingMedia) Modifier
                        else if (isRecording || (textState.text.isBlank() && pendingFiles.isEmpty())) {
                            Modifier.pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (!isRecording) {
                                            val has = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                            if (!has) {
                                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val ch = ev.changes.firstOrNull { it.id == down.id }
                                                    if (ch == null || !ch.pressed) break
                                                    ch.consume()
                                                }
                                                continue
                                            }
                                            try { PlaybackService.stop(context) } catch (_: Exception) {}
                                            if (recorder.start()) { isRecording = true; slideOffsetX = 0f }
                                        }
                                        var totalX = 0f
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!ch.pressed) break
                                            totalX += ch.positionChange().x
                                            slideOffsetX = totalX.coerceAtMost(0f)
                                            ch.consume()
                                        }
                                        if (isRecording) {
                                            val cancelled = abs(slideOffsetX) > 200f
                                            val durationSnapshot = recordingDurationMs
                                            if (cancelled) recorder.cancel()
                                            else {
                                                val file = recorder.stop()
                                                if (file != null && communityId > 0) {
                                                    isUploadingVoice = true
                                                    val localId = UUID.randomUUID().toString()
                                                    val local = ChatMessage(
                                                        id = localId, clientId = localId, chatId = communityId, senderId = userId, isMe = true,
                                                        type = MessageType.VOICE, audioPath = null, durationMs = durationSnapshot,
                                                        status = MessageStatus.SENDING
                                                    )
                                                    ChatMessagesStore.add(local)

                                                    scope.launch {
                                                        val base64 = withContext(Dispatchers.IO) {
                                                            try {
                                                                val bytes = file.readBytes()
                                                                "data:audio/mp4;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                                                            } catch (_: Exception) { "" }
                                                        }
                                                        if (base64.isEmpty()) {
                                                            isUploadingVoice = false
                                                            return@launch
                                                        }

                                                        val result = ApiClient.sendVoiceMessage(userId, token, communityId, base64, durationSnapshot.toInt())

                                                        if (result.success && result.data != null) {
                                                            val url = result.data.optString("audio_url")
                                                            val serverMsgId = result.data.optInt("message_id", 0)

                                                            if (serverMsgId > 0) {
                                                                val updated = local.copy(
                                                                    id = "srv_$serverMsgId",
                                                                    serverId = serverMsgId,
                                                                    audioPath = url,
                                                                    status = MessageStatus.SENT
                                                                )
                                                                ChatMessagesStore.replaceByClientId(communityId, localId, updated)
                                                            } else {
                                                                val updated = local.copy(audioPath = url)
                                                                ChatMessagesStore.replaceByClientId(communityId, localId, updated)

                                                                val wsSent = if (wsAuthed) {
                                                                    WebSocketManager.sendMessage(chatId = communityId, audioUrl = url, durationMs = durationSnapshot, clientId = localId)
                                                                } else false
                                                                if (!wsSent) {
                                                                    val sendRes = ApiClient.sendVoiceUrlMessage(userId, token, communityId, url, durationSnapshot, clientId = localId)
                                                                    if (sendRes.success && sendRes.data != null) {
                                                                        val newServerId = sendRes.data.optInt("message_id", 0)
                                                                        if (newServerId > 0) {
                                                                            val sentMsg = updated.copy(
                                                                                id = "srv_$newServerId",
                                                                                serverId = newServerId,
                                                                                status = MessageStatus.SENT
                                                                            )
                                                                            ChatMessagesStore.replaceByClientId(communityId, localId, sentMsg)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        isUploadingVoice = false
                                                        try { file.delete() } catch (_: Exception) {}
                                                    }
                                                }
                                            }
                                            isRecording = false
                                            slideOffsetX = 0f
                                            recordingDurationMs = 0L
                                        }
                                    }
                                }
                            }
                        } else {
                            Modifier.clickable {
                                if (textState.text.isNotBlank() || pendingFiles.isNotEmpty()) sendPendingFilesWithText()
                            }
                        }
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isUploadingVoice || isUploadingMedia -> CircularProgressIndicator(color = DarkText, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        isRecording -> Icon(Icons.Default.Mic, "Recording", tint = Color.White, modifier = Modifier.size(22.dp))
                        textState.text.isBlank() && pendingFiles.isEmpty() -> Icon(Icons.Default.Mic, "Record", tint = DarkText, modifier = Modifier.size(22.dp))
                        else -> Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = DarkText, modifier = Modifier.size(22.dp))
                    }
                }
            }

            if (sheetMode != GroupSheetMode.NONE) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    when (sheetMode) {
                        GroupSheetMode.EMOJI -> EmojiPickerSheet(
                            onEmojiSelected = { textState = TextFieldValue(textState.text + it) },
                            onBackspace = { if (textState.text.isNotEmpty()) textState = TextFieldValue(textState.text.dropLast(1)) },
                            onDragDelta = {},
                            onDragEnd = { sheetMode = GroupSheetMode.NONE }
                        )
                        GroupSheetMode.ATTACH -> AttachmentSheet(
                            onGallery = { launchMediaPicker() },
                            onCamera = {
                                Toast.makeText(context, context.getString(R.string.attach_camera_toast), Toast.LENGTH_SHORT).show()
                                launchMediaPicker()
                            },
                            onVideo = { launchMediaPicker() },
                            onDocument = { launchDocPicker() },
                            onLocation = {
                                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (fine || coarse) sendCurrentLocation()
                                else locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            },
                            onContact = { contactLauncher.launch(null) },
                            onDragDelta = {},
                            onDragEnd = { sheetMode = GroupSheetMode.NONE }
                        )
                        GroupSheetMode.NONE -> {}
                    }
                }
            }
        } else if (selectedMessageIds.size == 1 && canReact) {
            QuickReactionsBar(
                onPick = { emoji ->
                    val msg = allMessages.firstOrNull { it.id in selectedMessageIds }
                    if (msg != null) toggleReaction(msg, emoji)
                    selectedMessageIds = emptySet()
                },
                onMore = {
                    val msg = allMessages.firstOrNull { it.id in selectedMessageIds }
                    if (msg != null && msg.serverId > 0 && !msg.isDeleted) {
                        reactionPickerTarget = msg
                        showReactionPicker = true
                    }
                }
            )
        } else if (selectedMessageIds.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(16.dp).background(SurfaceGray, RoundedCornerShape(12.dp)).padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = LightText.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (c?.kind == "channel") stringResource(id = R.string.comm_admin_only) else stringResource(id = R.string.comm_selected_only), color = LightText.copy(alpha = 0.6f), fontSize = 14.sp)
                }
            }
        }
    }

    if (showReactionPicker && reactionPickerTarget != null) {
        ReactionPickerSheet(
            onPick = { emoji ->
                val target = reactionPickerTarget
                if (target != null) toggleReaction(target, emoji)
                showReactionPicker = false; reactionPickerTarget = null; selectedMessageIds = emptySet()
            },
            onDismiss = { showReactionPicker = false; reactionPickerTarget = null }
        )
    }

    if (showDeleteConfirm) {
        val count = selectedMessageIds.size
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(id = R.string.chat_delete_msg), color = Color(0xFFE57373), fontSize = 18.sp) },
            text = { Text(stringResource(id = R.string.chat_delete_msg_desc, count), color = LightText, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    val toDelete = allMessages.filter { it.id in selectedMessageIds && it.isMe && !it.isDeleted }
                    toDelete.forEach { msg ->
                        if (msg.serverId > 0) {
                            ChatMessagesStore.markDeleted(communityId, msg.serverId)
                            WebSocketManager.sendDeleteMessage(msg.serverId)
                        } else ChatMessagesStore.removeLocal(communityId, msg.id)
                    }
                    showDeleteConfirm = false; selectedMessageIds = emptySet()
                }) { Text(stringResource(id = R.string.common_delete), color = Color(0xFFE57373), fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(id = R.string.common_cancel), color = MintGreen) } },
            containerColor = SurfaceGray
        )
    }

    if (showForwardPicker) {
        val toForward = allMessages.filter { it.id in selectedMessageIds && !it.isDeleted }
        ForwardPickerDialog(
            onDismiss = { showForwardPicker = false },
            onConfirm = { targetChats ->
                showForwardPicker = false
                if (toForward.isEmpty() || targetChats.isEmpty()) { selectedMessageIds = emptySet(); return@ForwardPickerDialog }
                scope.launch {
                    val senderName = if (toForward.first().isMe) "" else displayName
                    for (target in targetChats) {
                        for (msg in toForward) {
                            forwardMessage(msg, target.chatId, senderName)
                            delay(150)
                        }
                    }
                    Toast.makeText(context, context.getString(R.string.msg_forwarded_to, targetChats.size), Toast.LENGTH_SHORT).show()
                }
                selectedMessageIds = emptySet()
            }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { if (!isExporting) showExportDialog = false },
            title = { Text(stringResource(id = R.string.chat_export_title), color = LightText, fontSize = 18.sp) },
            text = {
                Column {
                    Text(stringResource(id = R.string.chat_export_desc, allMessages.size), color = LightText, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(stringResource(id = R.string.chat_export_path), color = LightText.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !isExporting, onClick = {
                    isExporting = true
                    scope.launch {
                        val fileName = ChatExporter.export(context, displayName, allMessages.toList(), ChatExporter.Format.TXT)
                        isExporting = false
                        if (fileName != null) {
                            Toast.makeText(context, context.getString(R.string.chat_export_success, fileName), Toast.LENGTH_LONG).show()
                            NotificationHelper.showFileSavedNotification(context, fileName, ChatExporter.SUB_FOLDER)
                        } else Toast.makeText(context, context.getString(R.string.chat_export_error), Toast.LENGTH_SHORT).show()
                        showExportDialog = false
                    }
                }) { if (isExporting) CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp)) else Text(stringResource(id = R.string.chat_export_btn), color = MintGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(enabled = !isExporting, onClick = { showExportDialog = false }) { Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f)) } },
            containerColor = SurfaceGray
        )
    }

    if (showMuteDialog) {
        val options = listOf(
            stringResource(id = R.string.chat_mute_1h) to 60L * 60 * 1000, 
            stringResource(id = R.string.chat_mute_8h) to 8L * 60 * 60 * 1000, 
            stringResource(id = R.string.chat_mute_1d) to 24L * 60 * 60 * 1000, 
            stringResource(id = R.string.chat_mute_1w) to 7L * 24 * 60 * 60 * 1000, 
            stringResource(id = R.string.chat_mute_1m) to 30L * 24 * 60 * 60 * 1000, 
            stringResource(id = R.string.chat_mute_always) to Long.MAX_VALUE
        )
        var selectedIdx by remember { mutableStateOf(0) }
        AlertDialog(
            onDismissRequest = { showMuteDialog = false },
            title = { Text(stringResource(id = R.string.chat_mute_title), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    options.forEachIndexed { idx, (label, _) ->
                        Row(modifier = Modifier.fillMaxWidth().clickable { selectedIdx = idx }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedIdx == idx, onClick = { selectedIdx = idx }, colors = RadioButtonDefaults.colors(selectedColor = MintGreen, unselectedColor = LightText.copy(alpha = 0.6f)))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label, color = LightText, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val until = options[selectedIdx].second
                    val absolute = if (until == Long.MAX_VALUE) Long.MAX_VALUE else System.currentTimeMillis() + until
                    MutedChats.mute(context, communityId.toString(), absolute); showMuteDialog = false
                }) { Text(stringResource(id = R.string.common_ok), color = MintGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showMuteDialog = false }) { Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f)) } },
            containerColor = SurfaceGray
        )
    }

    if (showReportDialog) {
        val reasons = listOf(
            stringResource(id = R.string.chat_report_reason_spam),
            stringResource(id = R.string.chat_report_reason_abuse),
            stringResource(id = R.string.chat_report_reason_scam),
            stringResource(id = R.string.chat_report_reason_18),
            stringResource(id = R.string.chat_report_reason_other)
        )
        AlertDialog(
            onDismissRequest = { if (!reportSubmitting) showReportDialog = false },
            title = { Text(stringResource(id = R.string.chat_report_title), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    Text(stringResource(id = R.string.chat_report_desc), color = LightText.copy(alpha = 0.7f), fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    reasons.forEach { reason ->
                        Row(modifier = Modifier.fillMaxWidth().clickable { reportReason = reason }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = reportReason == reason, onClick = { reportReason = reason }, colors = RadioButtonDefaults.colors(selectedColor = MintGreen, unselectedColor = LightText.copy(alpha = 0.6f)))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(reason, color = LightText, fontSize = 15.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = reportComment, onValueChange = { reportComment = it },
                        placeholder = { Text(stringResource(id = R.string.chat_report_comment_hint), color = LightText.copy(alpha = 0.5f)) },
                        minLines = 2, maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MintGreen, unfocusedBorderColor = LightText.copy(alpha = 0.4f),
                            focusedTextColor = LightText, unfocusedTextColor = LightText, cursorColor = MintGreen
                        ),
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = reportReason.isNotBlank() && !reportSubmitting, onClick = {
                    reportSubmitting = true
                    scope.launch {
                        val res = ApiClient.submitComplaint(userId, token, "community", communityId, reportReason, reportComment.trim())
                        reportSubmitting = false
                        if (res.success) {
                            Toast.makeText(context, context.getString(R.string.chat_report_success), Toast.LENGTH_SHORT).show()
                            showReportDialog = false; reportReason = ""; reportComment = ""
                        } else Toast.makeText(context, res.message ?: context.getString(R.string.chat_report_error), Toast.LENGTH_SHORT).show()
                    }
                }) { if (reportSubmitting) CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp)) else Text(stringResource(id = R.string.chat_report_send), color = MintGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !reportSubmitting, onClick = { showReportDialog = false; reportReason = ""; reportComment = "" }) {
                    Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }
}

// ==================== Группировка по альбомам ====================

private fun buildGroupRenderItems(items: List<ChatListItem>): List<GroupRenderItem> {
    val result = mutableListOf<GroupRenderItem>()
    var i = 0
    while (i < items.size) {
        when (val item = items[i]) {
            is ChatListItem.DateHeader -> { result.add(GroupRenderItem.Header(item.label, item.key)); i++ }
            is ChatListItem.MsgItem -> {
                val m = item.msg
                if (m.albumId.isNotBlank() && !m.isDeleted) {
                    val album = mutableListOf(m)
                    var j = i + 1
                    while (j < items.size) {
                        val next = items[j]
                        if (next is ChatListItem.MsgItem && next.msg.albumId == m.albumId && !next.msg.isDeleted) { album.add(next.msg); j++ } else break
                    }
                    if (album.size > 1) result.add(GroupRenderItem.Album(m.albumId, album)) else result.add(GroupRenderItem.Single(m))
                    i = j
                } else { result.add(GroupRenderItem.Single(m)); i++ }
            }
        }
    }
    return result
}

// ==================== Альбомная сетка ====================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupAlbumBubble(
    msgs: List<ChatMessage>, isMine: Boolean, selectionMode: Boolean, isSelected: Boolean,
    onLongPress: () -> Unit, onToggleSelect: () -> Unit, onMediaClick: (ChatMessage) -> Unit, onQuickReact: (ChatMessage) -> Unit
) {
    val count = msgs.size
    val cols = when { count == 1 -> 1; count == 2 -> 2; count == 3 -> 3; count == 4 -> 2; else -> 3 }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode && !isMine) { GroupSelectionCircle(isSelected, onToggleSelect); Spacer(modifier = Modifier.width(6.dp)) }
        Column(
            modifier = Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (isMine) 16.dp else 4.dp, bottomEnd = if (isMine) 4.dp else 16.dp))
                .background(if (isMine) MintGreen else SurfaceGray)
                .combinedClickable(onClick = { if (selectionMode) onToggleSelect() else onMediaClick(msgs.first()) }, onLongClick = { onLongPress() })
                .padding(2.dp)
        ) {
            var idx = 0
            while (idx < count) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (c in 0 until cols) {
                        if (idx < count) {
                            val m = msgs[idx]
                            Box(modifier = Modifier.weight(1f).aspectRatio(1f).padding(1.dp).clip(RoundedCornerShape(4.dp))) {
                                GroupMediaGridCell(msg = m, onClick = { if (selectionMode) onToggleSelect() else onMediaClick(m) }, onDoubleClick = { if (!selectionMode) onQuickReact(m) })
                            }
                            idx++
                        } else Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            val text = msgs.firstOrNull { it.text.isNotBlank() }?.text
            if (!text.isNullOrBlank()) {
                Text(
                    text = text,
                    color = if (isMine) DarkText else LightText,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(formatTimeGroup(msgs.last().timestamp), color = if (isMine) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 10.sp)
                if (isMine) { Spacer(modifier = Modifier.width(4.dp)); GroupMessageTicks(msgs.last().status) }
            }
        }
        if (selectionMode && isMine) { Spacer(modifier = Modifier.width(6.dp)); GroupSelectionCircle(isSelected, onToggleSelect) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupMediaGridCell(msg: ChatMessage, onClick: () -> Unit, onDoubleClick: () -> Unit) {
    val context = LocalContext.current
    val url = msg.mediaUrl ?: return

    if (msg.type == MessageType.DOCUMENT) {
        Box(
            modifier = Modifier.fillMaxSize().background(SurfaceGray).combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick).padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.InsertDriveFile, null, tint = if (msg.isMe) DarkText else MintGreen, modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.height(4.dp))
                Text(msg.fileName ?: stringResource(id = R.string.msg_file), color = if (msg.isMe) DarkText else LightText, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(MediaUtils.formatSize(msg.fileSize), color = if (msg.isMe) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 9.sp)
            }
        }
        return
    }

    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(url) { mutableStateOf(true) }

    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.IO) {
            try {
                if (msg.type == MessageType.VIDEO) { val fromNet = tryLoadVideoFrameFromUrl(url); if (fromNet != null) return@withContext fromNet }
                val cached = AvatarCache.getFromMemory(url)
                if (cached != null) return@withContext cached
                val file = MediaCache.ensureDownloaded(context, url) ?: return@withContext null
                if (msg.type == MessageType.VIDEO) { val fromFile = tryLoadVideoFrameFromFile(file.absolutePath); if (fromFile != null) return@withContext fromFile }
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                var sample = 1
                while (opts.outWidth / sample > 600 || opts.outHeight / sample > 600) {
                    sample *= 2
                }
                val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, opts2)
            } catch (_: Exception) { null }
        }
        loading = false
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)).combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick), contentAlignment = Alignment.Center) {
        when {
            loading -> CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            bitmap != null -> {
                androidx.compose.foundation.Image(bitmap = bitmap!!.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (msg.type == MessageType.VIDEO) { Box(modifier = Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) { Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp)) } }
            }
            else -> Icon(Icons.Default.Warning, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(24.dp))
        }
    }
}

private fun tryLoadVideoFrameFromUrl(url: String): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(url, HashMap())
        val bmp = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        if (bmp != null) {
            val maxSide = 600
            val scale = maxOf(bmp.width, bmp.height).toFloat() / maxSide
            if (scale > 1f) Bitmap.createScaledBitmap(bmp, (bmp.width / scale).toInt(), (bmp.height / scale).toInt(), true) else bmp
        } else null
    } catch (_: Exception) { null } finally { try { retriever.release() } catch (_: Exception) {} }
}

private fun tryLoadVideoFrameFromFile(path: String): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(path)
        val bmp = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        if (bmp != null) {
            val maxSide = 600
            val scale = maxOf(bmp.width, bmp.height).toFloat() / maxSide
            if (scale > 1f) Bitmap.createScaledBitmap(bmp, (bmp.width / scale).toInt(), (bmp.height / scale).toInt(), true) else bmp
        } else null
    } catch (_: Exception) { null } finally { try { retriever.release() } catch (_: Exception) {} }
}

private fun extractUrisFromIntent(intent: Intent?): List<Uri> {
    if (intent == null) return emptyList()
    val uris = mutableListOf<Uri>()
    val clip = intent.clipData
    if (clip != null) { for (i in 0 until clip.itemCount) { clip.getItemAt(i)?.uri?.let { uris.add(it) } } }
    else { intent.data?.let { uris.add(it) } }
    return uris
}

// ==================== BUBBLES ====================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupMessageBubble(
    msg: ChatMessage, communityId: Int, communityName: String, myUserId: Int,
    selectionMode: Boolean, isSelected: Boolean, onToggleSelect: () -> Unit, onLongPress: () -> Unit,
    onMediaClick: (ChatMessage) -> Unit, onQuickReact: () -> Unit, onReactionToggle: (String) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = if (msg.isMe) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
        if (selectionMode && !msg.isMe) { GroupSelectionCircle(isSelected, onToggleSelect); Spacer(modifier = Modifier.width(6.dp)) }
        Column(horizontalAlignment = if (msg.isMe) Alignment.End else Alignment.Start) {
            if (msg.forwardedFromName.isNotBlank()) {
                Row(modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Forward, null, tint = MintGreen.copy(alpha = 0.7f), modifier = Modifier.size(11.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(id = R.string.msg_forwarded, msg.forwardedFromName), color = MintGreen.copy(alpha = 0.7f), fontSize = 11.sp)
                }
            }
            Box(modifier = Modifier.combinedClickable(onClick = { if (selectionMode) onToggleSelect() }, onLongClick = { onLongPress() }, onDoubleClick = { if (!selectionMode) onQuickReact() })) {
                when {
                    msg.isDeleted -> GroupDeletedBubble(msg)
                    msg.type == MessageType.TEXT -> GroupTextBubble(msg)
                    msg.type == MessageType.VOICE -> GroupVoiceBubble(msg, communityId, communityName)
                    msg.type == MessageType.IMAGE -> GroupImageBubble(msg) { onMediaClick(it) }
                    msg.type == MessageType.VIDEO -> GroupVideoBubble(msg) { onMediaClick(it) }
                    msg.type == MessageType.DOCUMENT -> GroupDocumentBubble(msg) { onMediaClick(it) }
                    msg.type == MessageType.LOCATION -> GroupLocationBubble(msg)
                }
            }
            if (msg.reactions.isNotEmpty() && !msg.isDeleted) {
                ReactionBar(reactions = msg.reactions, myUserId = myUserId, isMine = msg.isMe, onToggle = { emoji -> onReactionToggle(emoji) })
            }
        }
        if (selectionMode && msg.isMe) { Spacer(modifier = Modifier.width(6.dp)); GroupSelectionCircle(isSelected, onToggleSelect) }
    }
}

@Composable
private fun GroupDeletedBubble(msg: ChatMessage) {
    Box(modifier = Modifier.background(if (msg.isMe) MintGreen.copy(alpha = 0.4f) else SurfaceGray.copy(alpha = 0.6f), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp).widthIn(max = 280.dp)) {
        Text(stringResource(id = R.string.msg_deleted), color = MintGreen.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GroupSelectionCircle(isSelected: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(if (isSelected) MintGreen else Color.Transparent).clickable { onClick() }, contentAlignment = Alignment.Center) {
        if (isSelected) Icon(Icons.Default.Check, "Selected", tint = DarkText, modifier = Modifier.size(16.dp))
        else Box(modifier = Modifier.size(20.dp).clip(CircleShape).border(2.dp, MintGreen, CircleShape))
    }
}

@Composable
private fun GroupMessageTicks(status: MessageStatus) {
    val greyColor = Color(0xFF9E9E9E)
    val blueColor = Color(0xFF4FC3F7)
    when (status) {
        MessageStatus.SENDING -> Icon(Icons.Default.Schedule, null, tint = greyColor, modifier = Modifier.size(14.dp))
        MessageStatus.SENT -> Icon(Icons.Default.Done, null, tint = greyColor, modifier = Modifier.size(14.dp))
        MessageStatus.DELIVERED -> Icon(Icons.Default.DoneAll, null, tint = greyColor, modifier = Modifier.size(14.dp))
        MessageStatus.READ -> Icon(Icons.Default.DoneAll, null, tint = blueColor, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun GroupTextBubble(msg: ChatMessage) {
    val firstUrl = remember(msg.text) { UrlUtils.findFirst(msg.text) }
    Box(modifier = Modifier.background(if (msg.isMe) MintGreen else SurfaceGray, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (msg.isMe) 16.dp else 4.dp, bottomEnd = if (msg.isMe) 4.dp else 16.dp)).padding(horizontal = 14.dp, vertical = 10.dp).widthIn(max = 280.dp)) {
        Column {
            if (!msg.isMe && msg.senderName.isNotEmpty()) { Text(msg.senderName, color = MintGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold); Spacer(modifier = Modifier.height(2.dp)) }
            LinkText(text = msg.text, color = if (msg.isMe) DarkText else LightText, fontSize = 15.sp)
            if (firstUrl != null) { Spacer(modifier = Modifier.height(8.dp)); LinkPreviewCard(url = firstUrl, isMine = msg.isMe) }
            Row(modifier = Modifier.align(Alignment.End).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (msg.editedAt > 0) { Text(stringResource(id = R.string.msg_edited), color = if (msg.isMe) DarkText.copy(alpha = 0.5f) else LightText.copy(alpha = 0.5f), fontSize = 10.sp); Spacer(modifier = Modifier.width(4.dp)) }
                Text(formatTimeGroup(msg.timestamp), color = if (msg.isMe) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 10.sp)
                if (msg.isMe) { Spacer(modifier = Modifier.width(4.dp)); GroupMessageTicks(msg.status) }
            }
        }
    }
}

@Composable
private fun GroupVoiceBubble(msg: ChatMessage, communityId: Int, communityName: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPlaying = PlaybackService.currentlyPlayingId == msg.id && PlaybackService.isPlaying
    val isCurrent = PlaybackService.currentlyPlayingId == msg.id
    val fg = if (msg.isMe) DarkText else MintGreen
    val bg = if (msg.isMe) MintGreen else SurfaceGray
    val total = if (isCurrent && PlaybackService.totalDurationMs > 0) PlaybackService.totalDurationMs else msg.durationMs
    val progress = if (isCurrent && total > 0) (PlaybackService.currentPositionMs.toFloat() / total).coerceIn(0f, 1f) else 0f
    val displayTime = if (isCurrent) "${formatDurationGroup(PlaybackService.currentPositionMs)} / ${formatDurationGroup(total)}" else formatDurationGroup(total)
    var isDownloading by remember { mutableStateOf(false) }

    Column(modifier = Modifier.background(bg, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (msg.isMe) 16.dp else 4.dp, bottomEnd = if (msg.isMe) 4.dp else 16.dp)).clickable {
        if (isDownloading) return@clickable
        val path = msg.audioPath ?: return@clickable
        scope.launch {
            val file: File? = if (path.startsWith("http")) {
                isDownloading = true
                val f = withContext(Dispatchers.IO) { AudioPlayerHelper.downloadIfNeeded(context, path) }
                isDownloading = false
                f
            } else File(path).takeIf { it.exists() }
            if (file != null && file.exists()) AudioPlayerHelper.toggle(context = context, messageId = msg.id, file = file, chatId = communityId, peerName = communityName, hintDurationMs = msg.durationMs)
        }
    }.padding(horizontal = 12.dp, vertical = 10.dp).widthIn(max = 280.dp)) {
        if (!msg.isMe && msg.senderName.isNotEmpty()) { Text(msg.senderName, color = MintGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold); Spacer(modifier = Modifier.height(2.dp)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isDownloading) CircularProgressIndicator(color = fg, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
            else Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isPlaying) stringResource(id = R.string.msg_pause) else stringResource(id = R.string.msg_play), tint = fg, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Row(modifier = Modifier.weight(1f).height(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                val barCount = 22
                val seed = msg.id.hashCode()
                val playedBars = (progress * barCount).toInt()
                for (i in 0 until barCount) {
                    val h = (6 + ((seed + i * 7).mod(14))).dp
                    val played = isCurrent && i < playedBars
                    Box(modifier = Modifier.width(2.dp).height(h).background(fg.copy(alpha = when { !isCurrent -> 0.6f; played -> 1f; else -> 0.3f })))
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(displayTime, color = fg, fontSize = 11.sp)
        }
        if (msg.isMe) {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(formatTimeGroup(msg.timestamp), color = fg.copy(alpha = 0.6f), fontSize = 10.sp)
                Spacer(modifier = Modifier.width(4.dp))
                GroupMessageTicks(msg.status)
            }
        }
    }
}

@Composable
private fun GroupImageBubble(msg: ChatMessage, onMediaClick: (ChatMessage) -> Unit) {
    val url = msg.mediaUrl ?: return
    Column(modifier = Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(16.dp)).background(if (msg.isMe) MintGreen else SurfaceGray)) {
        if (!msg.isMe && msg.senderName.isNotEmpty()) { Text(msg.senderName, color = MintGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp, top = 6.dp)) }
        MediaThumb(url = url, mediaType = "image", isMine = msg.isMe, onClick = { onMediaClick(msg) })
        if (msg.text.isNotBlank()) {
            Text(msg.text, color = if (msg.isMe) DarkText else LightText, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(formatTimeGroup(msg.timestamp), color = if (msg.isMe) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 10.sp)
            if (msg.isMe) { Spacer(modifier = Modifier.width(4.dp)); GroupMessageTicks(msg.status) }
        }
    }
}

@Composable
private fun GroupVideoBubble(msg: ChatMessage, onMediaClick: (ChatMessage) -> Unit) {
    val url = msg.mediaUrl ?: return
    Column(modifier = Modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(16.dp)).background(if (msg.isMe) MintGreen else SurfaceGray)) {
        if (!msg.isMe && msg.senderName.isNotEmpty()) { Text(msg.senderName, color = MintGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp, top = 6.dp)) }
        MediaThumb(url = url, mediaType = "video", isMine = msg.isMe, onClick = { onMediaClick(msg) })
        if (msg.text.isNotBlank()) {
            Text(msg.text, color = if (msg.isMe) DarkText else LightText, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(formatTimeGroup(msg.timestamp), color = if (msg.isMe) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 10.sp)
            if (msg.isMe) { Spacer(modifier = Modifier.width(4.dp)); GroupMessageTicks(msg.status) }
        }
    }
}

@Composable
private fun GroupDocumentBubble(msg: ChatMessage, onMediaClick: (ChatMessage) -> Unit) {
    val url = msg.mediaUrl ?: return
    val sizeLabel = MediaUtils.formatSize(msg.fileSize)
    Row(modifier = Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp)).background(if (msg.isMe) MintGreen else SurfaceGray).clickable { onMediaClick(msg) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.InsertDriveFile, null, tint = if (msg.isMe) DarkText else MintGreen, modifier = Modifier.size(36.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            if (!msg.isMe && msg.senderName.isNotEmpty()) { Text(msg.senderName, color = MintGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            if (msg.text.isNotBlank()) {
                Text(msg.text, color = if (msg.isMe) DarkText else LightText, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
            Text(msg.fileName ?: stringResource(id = R.string.msg_file), color = if (msg.isMe) DarkText else LightText, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2)
            Text(sizeLabel, color = if (msg.isMe) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 12.sp)
            Row(modifier = Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(formatTimeGroup(msg.timestamp), color = if (msg.isMe) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 10.sp)
                if (msg.isMe) { Spacer(modifier = Modifier.width(4.dp)); GroupMessageTicks(msg.status) }
            }
        }
    }
}

@Composable
private fun GroupLocationBubble(msg: ChatMessage) {
    val context = LocalContext.current
    val coords: Pair<Double, Double>? = remember(msg.text) { LocationHelper.parseGeoUri(msg.text) }
    if (coords == null) {
        Box(modifier = Modifier.background(if (msg.isMe) MintGreen else SurfaceGray, RoundedCornerShape(16.dp)).padding(12.dp).widthIn(max = 280.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, null, tint = if (msg.isMe) DarkText else MintGreen, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(id = R.string.msg_location), color = if (msg.isMe) DarkText else LightText, fontSize = 15.sp)
            }
        }
        return
    }
    val (lat, lon) = coords
    val mapUrl = remember(lat, lon) { LocationHelper.buildStaticMapUrl(lat, lon) }
    val yandexLink = remember(lat, lon) { LocationHelper.buildYandexMapsLink(lat, lon) }
    Column(modifier = Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(16.dp)).background(if (msg.isMe) MintGreen else SurfaceGray)) {
        if (!msg.isMe && msg.senderName.isNotEmpty()) { Text(msg.senderName, color = MintGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp, top = 6.dp)) }
        Box(modifier = Modifier.fillMaxWidth()) {
            MediaThumb(url = mapUrl, mediaType = "image", isMine = msg.isMe, onClick = { try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(yandexLink))) } catch (_: Exception) { Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show() } })
            Row(modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(id = R.string.msg_location), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(formatTimeGroup(msg.timestamp), color = if (msg.isMe) DarkText.copy(alpha = 0.6f) else LightText.copy(alpha = 0.5f), fontSize = 10.sp)
            if (msg.isMe) { Spacer(modifier = Modifier.width(4.dp)); GroupMessageTicks(msg.status) }
        }
    }
}

private fun parseGroupReactions(o: org.json.JSONObject): List<MessageReaction> {
    val arr: JSONArray? = o.optJSONArray("reactions") ?: return emptyList()
    val out = mutableListOf<MessageReaction>()
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val uid = r.optInt("user_id", 0)
            val em = r.optString("emoji", "")
            if (uid > 0 && em.isNotEmpty()) out.add(MessageReaction(userId = uid, emoji = em))
        }
    }
    return out
}

private fun parseGroupMessage(o: org.json.JSONObject, chatId: Int): ChatMessage {
    val audioUrl = o.optString("audio_url").takeIf { it.isNotEmpty() && it != "null" }
    val mediaUrl = o.optString("media_url").takeIf { it.isNotEmpty() && it != "null" }
    val mediaType = o.optString("media_type").takeIf { it.isNotEmpty() && it != "null" }
    val deleted = o.optInt("deleted", 0) == 1
    val type = when {
        audioUrl != null -> MessageType.VOICE
        mediaType == "location" -> MessageType.LOCATION
        mediaType == "image" -> MessageType.IMAGE
        mediaType == "video" -> MessageType.VIDEO
        mediaType == "document" -> MessageType.DOCUMENT
        else -> MessageType.TEXT
    }
    return ChatMessage(
        id = "srv_${o.getInt("id")}", serverId = o.getInt("id"), chatId = chatId,
        senderId = o.getInt("sender_id"), senderName = o.optString("sender_name", ""), senderPhone = o.optString("sender_phone", ""),
        isMe = o.optBoolean("is_me"), type = type, text = o.optString("text"), audioPath = audioUrl,
        durationMs = o.optLong("duration_ms", 0L), mediaUrl = mediaUrl, mediaType = mediaType,
        fileName = o.optString("file_name").takeIf { it.isNotEmpty() && it != "null" },
        fileSize = o.optLong("file_size", 0L), timestamp = parseDateGroup(o.optString("created_at")),
        status = when (o.optString("status")) { "delivered" -> MessageStatus.DELIVERED; "read" -> MessageStatus.READ; "sent" -> MessageStatus.SENT; else -> MessageStatus.SENT },
        isDeleted = deleted, reactions = parseGroupReactions(o),
        albumId = o.optString("album_id").takeIf { it.isNotEmpty() && it != "null" } ?: "",
        forwardedFromName = o.optString("forwarded_from_name").takeIf { it.isNotEmpty() && it != "null" } ?: ""
    )
}

private fun formatDurationGroup(ms: Long): String {
    val totalSeconds = (ms / 1000).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%02d:%02d", minutes, seconds)
}

private fun formatTimeGroup(timestamp: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

private fun parseDateGroup(str: String): Long {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        sdf.parse(str)?.time ?: System.currentTimeMillis()
    } catch (_: Exception) { System.currentTimeMillis() }
}

private fun readContactName(context: android.content.Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) { null }
}