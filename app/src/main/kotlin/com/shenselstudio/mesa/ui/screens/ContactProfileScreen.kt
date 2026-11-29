package com.shenselstudio.mesa.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.BlockedUsers
import com.shenselstudio.mesa.data.CallKind
import com.shenselstudio.mesa.data.ChatsStore
import com.shenselstudio.mesa.data.ContactLookup
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactProfileScreen(
    fallbackName: String,
    phone: String,
    onBackClick: () -> Unit,
    onOpenMedia: () -> Unit,
    onOpenChat: () -> Unit,
    onStartCall: (CallKind) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()
    BackHandler { onBackClick() }

    val contactName = ContactLookup.getName(phone)
    val displayName = contactName ?: fallbackName.ifBlank { phone }

    var avatarUrl by remember {
        mutableStateOf(ChatsStore.findChatByPhone(phone)?.peerAvatar)
    }
    var peerId by remember { mutableStateOf(ChatsStore.findChatByPhone(phone)?.peerId ?: 0) }
    var peerOnline by remember { mutableStateOf(false) }
    var peerLastSeen by remember { mutableStateOf<String?>(null) }

    var showMuteDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showListPicker by remember { mutableStateOf(false) }

    val isBlocked = BlockedUsers.isBlocked(phone)

    LaunchedEffect(phone) {
        if (token.isEmpty() || userId == 0) return@LaunchedEffect

        if (peerId == 0) {
            val contactsResult = ApiClient.getMesaContacts(listOf(phone))
            if (contactsResult.success && contactsResult.data != null) {
                val arr = contactsResult.data.optJSONArray("contacts")
                if (arr != null && arr.length() > 0) {
                    peerId = arr.getJSONObject(0).optInt("id", 0)
                }
            }
        }

        if (peerId == 0) return@LaunchedEffect

        val statusResult = ApiClient.getPeerStatus(userId, token, peerId)
        if (statusResult.success && statusResult.data != null) {
            val p = statusResult.data.optJSONObject("peer")
            if (p != null) {
                val newAvatar = p.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" }
                if (newAvatar != null) avatarUrl = newAvatar
                peerOnline = p.optBoolean("is_online")
                peerLastSeen = p.optString("last_seen").takeIf { it.isNotEmpty() && it != "null" }
            }
        }
    }

    LaunchedEffect(peerId) {
        if (peerId == 0 || token.isEmpty()) return@LaunchedEffect
        while (true) {
            delay(15000)
            val st = ApiClient.getPeerStatus(userId, token, peerId)
            if (st.success && st.data != null) {
                val p = st.data.optJSONObject("peer")
                if (p != null) {
                    peerOnline = p.optBoolean("is_online")
                    peerLastSeen = p.optString("last_seen").takeIf { it.isNotEmpty() && it != "null" }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(stringResource(id = R.string.profile_title), color = LightText) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MintGreen)
                }
            },
            actions = {
                IconButton(onClick = {}) {
                    Icon(Icons.Default.MoreVert, stringResource(id = R.string.profile_more), tint = LightText)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AvatarImage(
                        url = avatarUrl,
                        name = displayName,
                        size = 140.dp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = displayName,
                        color = LightText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = phone,
                        color = LightText.copy(alpha = 0.6f),
                        fontSize = 15.sp
                    )
                    if (peerOnline || !peerLastSeen.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (peerOnline) stringResource(id = R.string.profile_online) else formatLastSeenProfile(context, peerLastSeen),
                            color = if (peerOnline) MintGreen else LightText.copy(alpha = 0.5f),
                            fontSize = 13.sp
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileAction(Icons.Default.Call, stringResource(id = R.string.profile_call)) { onStartCall(CallKind.AUDIO) }
                    ProfileAction(Icons.Default.Videocam, stringResource(id = R.string.profile_video)) { onStartCall(CallKind.VIDEO) }
                    ProfileAction(Icons.Default.Search, stringResource(id = R.string.profile_search)) { onOpenChat() }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMedia() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(id = R.string.profile_media),
                        color = MintGreen,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text("0", color = LightText.copy(alpha = 0.5f), fontSize = 13.sp)
                    Icon(
                        Icons.Default.ChevronRight,
                        null,
                        tint = LightText.copy(alpha = 0.5f)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) { }
                Spacer(modifier = Modifier.height(16.dp))
                SimpleDivider()
            }

            item {
                SimpleRow(stringResource(id = R.string.profile_notifications), icon = Icons.Default.Notifications) {
                    showMuteDialog = true
                }
                SimpleDivider()
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                SectionHeader(stringResource(id = R.string.profile_no_common_groups))
            }

            item {
                SimpleRow(stringResource(id = R.string.profile_create_group), icon = Icons.Default.GroupAdd) {}
                SimpleDivider()
            }
            item {
                SimpleRow(stringResource(id = R.string.profile_add_to_groups), icon = Icons.Default.Group) {}
                SimpleDivider()
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                SimpleRow(stringResource(id = R.string.profile_add_favorites), icon = Icons.Default.FavoriteBorder) {}
                SimpleDivider()
            }
            item {
                SimpleRow(stringResource(id = R.string.profile_add_list), icon = Icons.Default.PlaylistAdd) {
                    showListPicker = true
                }
                SimpleDivider()
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showClearConfirm = true }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.DeleteSweep, null, tint = Color(0xFFE57373), modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(stringResource(id = R.string.profile_clear_chat), color = Color(0xFFE57373), fontSize = 16.sp)
                }
                SimpleDivider()
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showBlockConfirm = true }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Block, null, tint = Color(0xFFE57373), modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        if (isBlocked) stringResource(id = R.string.profile_unblock_user, displayName) 
                        else stringResource(id = R.string.profile_block_user, displayName),
                        color = Color(0xFFE57373), fontSize = 16.sp
                    )
                }
                SimpleDivider()
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showReportDialog = true }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Flag, null, tint = Color(0xFFE57373), modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        stringResource(id = R.string.profile_report_user, displayName),
                        color = Color(0xFFE57373), fontSize = 16.sp
                    )
                }
                SimpleDivider()
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    if (showMuteDialog) {
        val options = listOf(
            "1 час" to 60L * 60 * 1000,
            "8 часов" to 8L * 60 * 60 * 1000,
            "1 день" to 24L * 60 * 60 * 1000,
            "1 неделя" to 7L * 24 * 60 * 60 * 1000,
            "1 месяц" to 30L * 24 * 60 * 60 * 1000,
            "Всегда" to Long.MAX_VALUE
        )
        var selectedIdx by remember { mutableStateOf(0) }

        AlertDialog(
            onDismissRequest = { showMuteDialog = false },
            title = { Text("Отключить уведомления", color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    Text(
                        "Другие участники не увидят, что вы отключили звук чата.",
                        color = LightText.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    options.forEachIndexed { idx, (label, _) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedIdx = idx }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedIdx == idx,
                                onClick = { selectedIdx = idx },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = MintGreen,
                                    unselectedColor = LightText.copy(alpha = 0.6f)
                                )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(label, color = LightText, fontSize = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMuteDialog = false }) {
                    Text(stringResource(id = R.string.btn_ok), color = MintGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMuteDialog = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(stringResource(id = R.string.profile_clear_chat_confirm), color = Color(0xFFE57373), fontSize = 20.sp) },
            text = { Text(stringResource(id = R.string.profile_clear_chat_desc), color = LightText, fontSize = 15.sp) },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(id = R.string.profile_clear_btn), color = Color(0xFFE57373), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = {
                Text(
                    if (isBlocked) stringResource(id = R.string.profile_unblock_confirm) 
                    else stringResource(id = R.string.profile_block_confirm),
                    color = LightText, fontSize = 20.sp
                )
            },
            text = {
                Text(
                    if (isBlocked) stringResource(id = R.string.profile_unblock_desc)
                    else stringResource(id = R.string.profile_block_desc),
                    color = LightText, fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    BlockedUsers.toggle(context, phone)
                    if (!isBlocked && peerId > 0) {
                        scope.launch { ApiClient.blockUser(userId, token, peerId) }
                    } else if (isBlocked && peerId > 0) {
                        scope.launch { ApiClient.unblockUser(userId, token, peerId) }
                    }
                    showBlockConfirm = false
                }) {
                    Text(
                        if (isBlocked) stringResource(id = R.string.profile_unblock_btn) 
                        else stringResource(id = R.string.profile_block_btn),
                        color = Color(0xFFE57373), fontWeight = FontWeight.Bold
                    )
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

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text(stringResource(id = R.string.profile_report_title), color = LightText, fontSize = 20.sp) },
            text = {
                Text(
                    stringResource(id = R.string.profile_report_desc),
                    color = LightText, fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text(stringResource(id = R.string.profile_report_send), color = MintGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showListPicker) {
        ListPickerDialog(itemId = phone, onDismiss = { showListPicker = false })
    }
}

@Composable
private fun ProfileAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(SurfaceGray),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = MintGreen, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, color = LightText, fontSize = 13.sp)
    }
}

private fun formatLastSeenProfile(context: Context, lastSeen: String?): String {
    if (lastSeen.isNullOrEmpty()) return context.getString(R.string.profile_last_seen_recently)
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        val date = sdf.parse(lastSeen) ?: return context.getString(R.string.profile_last_seen_recently)
        val diff = System.currentTimeMillis() - date.time
        when {
            diff < 60_000 -> context.getString(R.string.profile_last_seen_just_now)
            diff < 3_600_000 -> context.getString(R.string.profile_last_seen_mins, (diff / 60_000).toInt())
            diff < 86_400_000 -> context.getString(R.string.profile_last_seen_at, SimpleDateFormat("HH:mm", Locale.getDefault()).format(date))
            else -> context.getString(R.string.profile_last_seen_at, SimpleDateFormat("dd.MM", Locale.getDefault()).format(date))
        }
    } catch (_: Exception) { 
        context.getString(R.string.profile_last_seen_recently) 
    }
}