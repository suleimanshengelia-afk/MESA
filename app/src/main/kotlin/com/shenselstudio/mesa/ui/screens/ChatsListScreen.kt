package com.shenselstudio.mesa.ui.screens

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.*
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsListScreen(
    searchQuery: String,
    onChatClick: (name: String, phone: String) -> Unit,
    onCommunityClick: (Int) -> Unit,
    onCommunityOpenChat: (Int) -> Unit = onCommunityClick
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    var contextMenuChat by remember { mutableStateOf<ChatSummary?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (userId <= 0 || token.isEmpty()) return@LaunchedEffect
        delay(200)
        while (true) {
            val list = withContext(Dispatchers.IO) {
                val result = ApiClient.getChats(userId, token)
                if (result.success && result.data != null) parseChats(result.data) else null
            }
            if (list != null) ChatsStore.updateChats(list)
            delay(5000)
        }
    }

    val allChats = ChatsStore.chats
    val messagesMap = ChatMessagesStore.messages

    val filtered = remember(searchQuery, allChats) {
        if (searchQuery.isBlank()) allChats
        else allChats.filter {
            it.peerName.contains(searchQuery, true) ||
                    it.peerPhone.contains(searchQuery, true) ||
                    (it.title?.contains(searchQuery, true) == true) ||
                    (it.lastText?.contains(searchQuery, true) == true)
        }
    }

    if (allChats.isEmpty() && searchQuery.isBlank()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.ChatBubbleOutline, null,
                    tint = MintGreen.copy(alpha = 0.4f),
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    stringResource(id = R.string.chats_empty_title),
                    color = MintGreen.copy(alpha = 0.7f),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(id = R.string.chats_empty_subtitle),
                    color = MintGreen.copy(alpha = 0.5f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    if (filtered.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(id = R.string.chats_nothing_found), color = MintGreen.copy(alpha = 0.6f), fontSize = 14.sp)
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(filtered, key = { it.chatId }) { chat ->
            val isCommunity = chat.kind == "group" || chat.kind == "channel"

            val displayName = remember(chat) {
                if (isCommunity) chat.title ?: "Community"
                else ContactLookup.getName(chat.peerPhone) ?: chat.peerName
            }
            val avatarUrl = if (isCommunity) chat.chatAvatar else chat.peerAvatar
            val lastTimeFormatted = remember(chat.lastTime) { formatChatTime(context, chat.lastTime) }

            val localList = messagesMap[chat.chatId]
            val lastTextFormatted: String = remember(
                chat.chatId,
                localList?.size,
                chat.lastText,
                chat.lastTime
            ) {
                val last = localList
                    ?.filter { !it.isDeleted }
                    ?.maxWithOrNull(compareBy<ChatMessage> { it.timestamp }.thenBy { it.serverId })

  
                when {
                    last != null && (chat.lastText.isNullOrEmpty() || last.serverId == 0 || last.timestamp >= parseUtcTime(chat.lastTime)) -> {
                        when (last.type) {
                            MessageType.VOICE -> context.getString(R.string.chat_media_voice)
                            MessageType.IMAGE -> context.getString(R.string.chat_media_image)
                            MessageType.VIDEO -> context.getString(R.string.chat_media_video)
                            MessageType.DOCUMENT -> context.getString(R.string.chat_media_doc) + " " + (last.fileName ?: "File")
                            MessageType.LOCATION -> context.getString(R.string.chat_media_location)
                            else -> last.text.ifBlank { chat.lastText ?: context.getString(R.string.common_no_messages) }
                        }
                    }
                    !chat.lastText.isNullOrEmpty() -> chat.lastText
                    else -> context.getString(R.string.common_no_messages)
                }.toString()
            }



            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (isCommunity) onCommunityOpenChat(chat.chatId)
                            else onChatClick(displayName, chat.peerPhone)
                        },
                        onLongClick = {
                            showDeleteConfirm = false
                            showBlockConfirm = false
                            contextMenuChat = chat
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarImage(url = avatarUrl, name = displayName, size = 56.dp)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (chat.kind == "channel") {
                            Icon(Icons.Default.Campaign, null, tint = MintGreen, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                        } else if (chat.kind == "group") {
                            Icon(Icons.Default.Groups, null, tint = MintGreen, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            displayName,
                            color = MintGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1
                        )
                        if (chat.verified) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.Verified,
                                "Verified",
                                tint = Color(0xFF4FC3F7),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        lastTextFormatted,
                        color = MintGreen.copy(alpha = 0.7f),
                        maxLines = 1,
                        fontSize = 14.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        lastTimeFormatted,
                        color = MintGreen,
                        fontSize = 12.sp
                    )
                    if (chat.unread > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(MintGreen, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (chat.unread > 99) "99+" else chat.unread.toString(),
                                color = DarkText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    // ==== Контекстное меню ====
    contextMenuChat?.let { chat ->
        val isCommunity = chat.kind == "group" || chat.kind == "channel"
        val displayName = if (isCommunity)
            chat.title ?: "Community"
        else
            ContactLookup.getName(chat.peerPhone) ?: chat.peerName

        AlertDialog(
            onDismissRequest = { contextMenuChat = null },
            title = { Text(displayName, color = MintGreen, fontSize = 18.sp) },
            text = {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ChatsStore.markChatRead(chat.chatId)
                                WebSocketManager.sendMarkRead(chat.chatId)
                                if (userId > 0 && token.isNotEmpty()) {
                                    scope.launch { ApiClient.markRead(userId, token, chat.chatId) }
                                }
                                contextMenuChat = null
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.DoneAll, null, tint = MintGreen, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(stringResource(id = R.string.chat_mark_read), color = MintGreen, fontSize = 15.sp)
                    }

                    if (!isCommunity) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDeleteConfirm = true }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Delete, null, tint = Color(0xFFE57373), modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(stringResource(id = R.string.chat_delete), color = Color(0xFFE57373), fontSize = 15.sp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showBlockConfirm = true }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Block, null, tint = Color(0xFFE57373), modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(stringResource(id = R.string.chat_block), color = Color(0xFFE57373), fontSize = 15.sp)
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onCommunityClick(chat.chatId)
                                    contextMenuChat = null
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Info, null, tint = MintGreen, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(stringResource(id = R.string.chat_info), color = MintGreen, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { contextMenuChat = null }) {
                    Text(stringResource(id = R.string.common_close), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )

        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text(stringResource(id = R.string.chat_delete_confirm), color = Color(0xFFE57373), fontSize = 20.sp) },
                text = {
                    Text(
                        stringResource(id = R.string.chat_delete_desc),
                        color = MintGreen, fontSize = 15.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val chatId = chat.chatId
                        ChatMessagesStore.clear(chatId)
                        showDeleteConfirm = false
                        contextMenuChat = null
                        if (userId > 0 && token.isNotEmpty()) {
                            scope.launch { ApiClient.deleteChat(userId, token, chatId) }
                        }
                    }) {
                        Text(stringResource(id = R.string.common_delete), color = Color(0xFFE57373), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text(stringResource(id = R.string.common_cancel), color = MintGreen)
                    }
                },
                containerColor = SurfaceGray
            )
        }

        if (showBlockConfirm) {
            AlertDialog(
                onDismissRequest = { showBlockConfirm = false },
                title = { Text(stringResource(id = R.string.chat_block_confirm), color = MintGreen, fontSize = 20.sp) },
                text = {
                    Text(
                        stringResource(id = R.string.chat_block_desc),
                        color = MintGreen, fontSize = 15.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val peerId = chat.peerId
                        val peerName = ContactLookup.getName(chat.peerPhone) ?: chat.peerName
                        BlockedUsersStore.add(
                            BlockedPeer(id = peerId, username = peerName, phone = chat.peerPhone)
                        )
                        BlockedUsers.toggle(context, chat.peerPhone)
                        showBlockConfirm = false
                        contextMenuChat = null
                        if (userId > 0 && token.isNotEmpty()) {
                            scope.launch { ApiClient.blockUser(userId, token, peerId) }
                        }
                    }) {
                        Text(stringResource(id = R.string.chat_block), color = Color(0xFFE57373), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBlockConfirm = false }) {
                        Text(stringResource(id = R.string.common_cancel), color = MintGreen)
                    }
                },
                containerColor = SurfaceGray
            )
        }
    }
}

private fun parseChats(data: JSONObject): List<ChatSummary> {
    val arr = data.optJSONArray("chats") ?: return emptyList()
    val seen = HashSet<Int>(arr.length())
    val out = ArrayList<ChatSummary>(arr.length())
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.optInt("chat_id", 0)
        if (id == 0 || !seen.add(id)) continue
        out.add(
            ChatSummary(
                chatId = id,
                kind = o.optString("kind", "private"),
                title = o.optString("title").takeIf { it.isNotEmpty() && it != "null" },
                chatAvatar = o.optString("chat_avatar").takeIf { it.isNotEmpty() && it != "null" },
                verified = o.optBoolean("verified"),
                myRole = o.optString("my_role", "member"),
                membersCount = o.optInt("members_count", 0),
                peerId = o.optInt("peer_id", 0),
                peerName = o.optString("peer_name", "").takeIf { it != "null" }.orEmpty(),
                peerPhone = o.optString("peer_phone"),
                peerAvatar = o.optString("peer_avatar").takeIf { it.isNotEmpty() && it != "null" },
                peerOnline = o.optBoolean("peer_online"),
                peerLastSeen = o.optString("peer_last_seen").takeIf { it.isNotEmpty() && it != "null" },
                lastText = o.optString("last_text").takeIf { it.isNotEmpty() && it != "null" },
                lastTime = o.optString("last_time").takeIf { it.isNotEmpty() && it != "null" },
                unread = o.optInt("unread", 0)
            )
        )
    }
    return out
}

private object DateParsers {
    private val utcFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("dd.MM", Locale.getDefault())

    @Synchronized
    fun parseUtc(str: String): Date? = try {
        utcFormat.parse(str)
    } catch (_: Exception) {
        null
    }

    @Synchronized
    fun formatTime(date: Date): String = timeFormat.format(date)

    @Synchronized
    fun formatDate(date: Date): String = dateFormat.format(date)
}

private fun formatChatTime(context: Context, timeStr: String?): String {
    if (timeStr.isNullOrEmpty()) return ""
    val date = DateParsers.parseUtc(timeStr) ?: return ""

    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = date.time }

    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)

    val isYesterday = run {
        val y = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        y.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
                y.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    }

    return when {
        sameDay -> DateParsers.formatTime(date)
        isYesterday -> context.getString(R.string.common_yesterday).toString()
        else -> DateParsers.formatDate(date)
    }
}

private fun parseUtcTime(timeStr: String?): Long {
    if (timeStr.isNullOrEmpty()) return 0L
    return DateParsers.parseUtc(timeStr)?.time ?: 0L
}
