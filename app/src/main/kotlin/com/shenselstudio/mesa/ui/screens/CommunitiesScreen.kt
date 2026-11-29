package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.Community
import com.shenselstudio.mesa.data.CommunityStore
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun CommunitiesScreen(
    searchQuery: String,
    onCommunityClick: (Int) -> Unit
) {
    val context = LocalContext.current
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    LaunchedEffect(Unit) {
        while (true) {
            if (userId > 0 && token.isNotEmpty()) {
                val result = ApiClient.getCommunities(userId, token)
                if (result.success && result.data != null) {
                    val arr = result.data.optJSONArray("communities")
                    val list = mutableListOf<Community>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            list.add(
                                Community(
                                    id = o.getInt("id"),
                                    kind = o.optString("kind", "group"),
                                    title = o.optString("title"),
                                    description = o.optString("description"),
                                    avatarUrl = o.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" },
                                    visibility = o.optString("visibility", "open"),
                                    writePermission = o.optString("write_permission", "all"),
                                    verified = o.optBoolean("verified"),
                                    createdBy = o.optInt("created_by", 0),
                                    myRole = o.optString("my_role", "member"),
                                    membersCount = o.optInt("members_count", 0),
                                    lastText = o.optString("last_text").takeIf { it.isNotEmpty() && it != "null" },
                                    lastTime = o.optString("last_time").takeIf { it.isNotEmpty() && it != "null" }
                                )
                            )
                        }
                    }
                    CommunityStore.updateList(list)
                }
            }
            delay(5000)
        }
    }

    val all = CommunityStore.communities
    val filtered = remember(searchQuery, all) {
        if (searchQuery.isBlank()) all
        else all.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                    it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    if (filtered.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.Groups, null,
                    tint = MintGreen.copy(alpha = 0.4f),
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    if (searchQuery.isBlank()) stringResource(id = R.string.comm_empty_title)
                    else stringResource(id = R.string.comm_nothing_found),
                    color = MintGreen.copy(alpha = 0.7f),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center
                )
                if (searchQuery.isBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        stringResource(id = R.string.comm_empty_subtitle),
                        color = MintGreen.copy(alpha = 0.5f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(filtered, key = { it.id }) { community ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onCommunityClick(community.id) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarImage(
                    url = community.avatarUrl,
                    name = community.title,
                    size = 56.dp
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (community.kind == "channel")
                                Icons.Default.Campaign
                            else Icons.Default.Groups,
                            contentDescription = null,
                            tint = MintGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            community.title,
                            color = MintGreen,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        if (community.verified) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified",
                                tint = Color(0xFF4FC3F7),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            if (community.kind == "channel") {
                                append(stringResource(id = R.string.comm_subscribers_count, community.membersCount))
                            } else {
                                append(stringResource(id = R.string.comm_members_count, community.membersCount))
                            }
                            if (community.lastText != null) {
                                append(" • ")
                                append(community.lastText)
                            }
                        },
                        color = MintGreen.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}