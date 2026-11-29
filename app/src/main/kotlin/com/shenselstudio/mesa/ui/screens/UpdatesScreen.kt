package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ChatMessagesStore
import com.shenselstudio.mesa.data.ChatsStore
import com.shenselstudio.mesa.data.ContactLookup
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*

data class UpdateContact(
    val name: String,
    val phone: String,
    val avatarUrl: String?,
    val count: Int
)

data class UpdateCommunity(
    val name: String,
    val chatId: Int,
    val avatarUrl: String?,
    val count: Int
)

@Composable
fun UpdatesScreen(
    searchQuery: String,
    onContactClick: (String) -> Unit,
    onCommunityClick: (Int) -> Unit
) {
    val allContacts by remember {
        derivedStateOf {
            ChatsStore.chats
                .filter { it.kind == "private" }
                .map { chat ->
                    val msgs = ChatMessagesStore.count(chat.chatId)
                    val name = ContactLookup.getName(chat.peerPhone) ?: chat.peerName
                    UpdateContact(name, chat.peerPhone, chat.peerAvatar, msgs)
                }
                .filter { it.count > 0 }
                .sortedByDescending { it.count }
                .take(20)
        }
    }

    val allCommunities by remember {
        derivedStateOf {
            ChatsStore.chats
                .filter { it.kind == "group" || it.kind == "channel" }
                .map { chat ->
                    val msgs = ChatMessagesStore.count(chat.chatId)
                    UpdateCommunity(chat.title ?: "Community", chat.chatId, chat.chatAvatar, msgs)
                }
                .filter { it.count > 0 }
                .sortedByDescending { it.count }
                .take(20)
        }
    }

    val filteredContacts by remember(searchQuery, allContacts) {
        derivedStateOf {
            if (searchQuery.isBlank()) allContacts
            else allContacts.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
    }
    val filteredCommunities by remember(searchQuery, allCommunities) {
        derivedStateOf {
            if (searchQuery.isBlank()) allCommunities
            else allCommunities.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
    }

    if (filteredContacts.isEmpty() && filteredCommunities.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.Update,
                    contentDescription = null,
                    tint = MintGreen.copy(alpha = 0.4f),
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (searchQuery.isBlank()) stringResource(id = R.string.updates_empty)
                    else stringResource(id = R.string.updates_no_found),
                    color = MintGreen.copy(alpha = 0.7f),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            }
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (filteredContacts.isNotEmpty()) {
            item { SectionHeader(stringResource(id = R.string.updates_freq_contacts)) }
            items(
                items = filteredContacts,
                key = { "contact_${it.phone}" },
                contentType = { "contact" }
            ) { contact ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onContactClick(contact.phone) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarImage(url = contact.avatarUrl, name = contact.name, size = 56.dp)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            contact.name,
                            color = MintGreen,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(id = R.string.updates_msg_count, contact.count),
                            color = MintGreen.copy(alpha = 0.6f),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        if (filteredCommunities.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeader(stringResource(id = R.string.updates_active_comms))
            }
            items(
                items = filteredCommunities,
                key = { "community_${it.chatId}" },
                contentType = { "community" }
            ) { community ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCommunityClick(community.chatId) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarImage(url = community.avatarUrl, name = community.name, size = 56.dp)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Groups, null, tint = MintGreen, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                community.name,
                                color = MintGreen,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Text(
                            stringResource(id = R.string.updates_msg_count, community.count),
                            color = MintGreen.copy(alpha = 0.6f),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }
}