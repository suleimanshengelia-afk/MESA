package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.shenselstudio.mesa.data.ChatSummary
import com.shenselstudio.mesa.data.ChatsStore
import com.shenselstudio.mesa.data.ContactLookup
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*

@Composable
fun ForwardPickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (List<ChatSummary>) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedChatIds by remember { mutableStateOf<Set<Int>>(emptySet()) }

    val allChats = ChatsStore.chats
    val filtered = remember(searchQuery, allChats) {
        if (searchQuery.isBlank()) allChats
        else allChats.filter {
            (it.peerName.contains(searchQuery, true)) ||
                    (it.peerPhone.contains(searchQuery, true)) ||
                    (it.title?.contains(searchQuery, true) == true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (selectedChatIds.isEmpty()) stringResource(id = R.string.forward_title) else stringResource(id = R.string.forward_title_count, selectedChatIds.size),
                color = MintGreen,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(id = R.string.common_search), color = MintGreen.copy(alpha = 0.5f)) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, null, tint = MintGreen.copy(alpha = 0.5f))
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintGreen,
                        unfocusedBorderColor = MintGreen.copy(alpha = 0.4f),
                        focusedTextColor = MintGreen,
                        unfocusedTextColor = MintGreen,
                        cursorColor = MintGreen
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(id = R.string.forward_not_found),
                            color = MintGreen.copy(alpha = 0.6f),
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                        items(filtered, key = { it.chatId }) { chat ->
                            val isCommunity = chat.kind == "group" || chat.kind == "channel"
                            val displayName = if (isCommunity)
                                chat.title ?: stringResource(id = R.string.forward_community)
                            else
                                ContactLookup.getName(chat.peerPhone) ?: chat.peerName

                            val isChecked = selectedChatIds.contains(chat.chatId)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedChatIds = if (isChecked)
                                            selectedChatIds - chat.chatId
                                        else
                                            selectedChatIds + chat.chatId
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarImage(
                                    url = if (isCommunity) chat.chatAvatar else chat.peerAvatar,
                                    name = displayName,
                                    size = 44.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (chat.kind == "channel") {
                                            Icon(
                                                Icons.Default.Campaign, null,
                                                tint = MintGreen,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        } else if (chat.kind == "group") {
                                            Icon(
                                                Icons.Default.Groups, null,
                                                tint = MintGreen,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                        }
                                        Text(
                                            displayName,
                                            color = MintGreen,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedChatIds = if (checked)
                                            selectedChatIds + chat.chatId
                                        else
                                            selectedChatIds - chat.chatId
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MintGreen,
                                        checkmarkColor = DarkText,
                                        uncheckedColor = MintGreen.copy(alpha = 0.6f)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedChatIds.isNotEmpty(),
                onClick = {
                    val selectedChats = allChats.filter { selectedChatIds.contains(it.chatId) }
                    onConfirm(selectedChats)
                }
            ) {
                Text(
                    stringResource(id = R.string.forward_btn),
                    color = if (selectedChatIds.isEmpty()) MintGreen.copy(alpha = 0.4f) else MintGreen,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.common_cancel), color = MintGreen.copy(alpha = 0.7f))
            }
        },
        containerColor = SurfaceGray,
        shape = RoundedCornerShape(16.dp)
    )
}