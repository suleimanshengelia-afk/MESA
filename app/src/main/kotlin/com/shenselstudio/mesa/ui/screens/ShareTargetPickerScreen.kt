package com.shenselstudio.mesa.ui.screens

import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.ChatSummary
import com.shenselstudio.mesa.data.ChatsStore
import com.shenselstudio.mesa.data.ContactLookup
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SharedContent(
    val text: String?,
    val uri: Uri?,
    val mime: String?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareTargetPickerScreen(
    content: SharedContent,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    var searchQuery by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    BackHandler { onDismiss() }

    val allChats = ChatsStore.chats
    val filtered = remember(searchQuery, allChats) {
        if (searchQuery.isBlank()) allChats
        else allChats.filter {
            it.peerName.contains(searchQuery, true) ||
                    it.peerPhone.contains(searchQuery, true) ||
                    (it.title?.contains(searchQuery, true) == true)
        }
    }

    fun sendTo(chat: ChatSummary) {
        if (isSending) return
        isSending = true
        scope.launch {
            try {
                if (!content.text.isNullOrBlank()) {
                    ApiClient.sendMessage(userId, token, chat.chatId, content.text)
                }
                if (content.uri != null) {
                    val info = withContext(Dispatchers.IO) { MediaUtils.getFileInfo(context, content.uri) }
                    if (info != null) {
                        if (info.size > MediaUtils.MAX_SIZE_BYTES) {
                            Toast.makeText(
                                context,
                                "${context.getString(R.string.media_file)} > ${MediaUtils.formatSize(MediaUtils.MAX_SIZE_BYTES)}",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            val base64 = withContext(Dispatchers.IO) {
                                MediaUtils.encodeToBase64(context, content.uri, info.mime)
                            }
                            if (!base64.isNullOrEmpty()) {
                                val upload = ApiClient.uploadMedia(userId, token, base64, info.name, info.mime)
                                if (upload.success && upload.data != null) {
                                    val mediaUrl = upload.data.optString("media_url")
                                    val mediaType = upload.data.optString("media_type")
                                    val fileSize = upload.data.optLong("file_size", info.size)
                                    ApiClient.sendMediaMessage(
                                        userId, token, chat.chatId,
                                        mediaUrl, mediaType, info.name, fileSize
                                    )
                                } else {
                                    Toast.makeText(context, upload.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
                Toast.makeText(context, context.getString(R.string.share_sent), Toast.LENGTH_SHORT).show()
                onDismiss()
            } catch (e: Exception) {
                Toast.makeText(context, context.getString(R.string.share_error, e.message), Toast.LENGTH_SHORT).show()
            } finally {
                isSending = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(stringResource(id = R.string.share_title), color = LightText) },
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MintGreen)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(id = R.string.common_search), color = LightText.copy(alpha = 0.5f)) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = LightText.copy(alpha = 0.5f)) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MintGreen,
                unfocusedBorderColor = SurfaceGray,
                focusedTextColor = LightText,
                unfocusedTextColor = LightText,
                cursorColor = MintGreen
            ),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(id = R.string.share_no_chats),
                    color = LightText.copy(alpha = 0.6f),
                    fontSize = 15.sp
                )
            }
            return@Column
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filtered, key = { it.chatId }) { chat ->
                val isCommunity = chat.kind == "group" || chat.kind == "channel"
                val displayName = if (isCommunity)
                    chat.title ?: stringResource(id = R.string.forward_community)
                else
                    ContactLookup.getName(chat.peerPhone) ?: chat.peerName
                val avatarUrl = if (isCommunity) chat.chatAvatar else chat.peerAvatar

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isSending) { sendTo(chat) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarImage(url = avatarUrl, name = displayName, size = 48.dp)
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
                                color = LightText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        if (!isCommunity) {
                            Text(
                                chat.peerPhone,
                                color = LightText.copy(alpha = 0.5f),
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}