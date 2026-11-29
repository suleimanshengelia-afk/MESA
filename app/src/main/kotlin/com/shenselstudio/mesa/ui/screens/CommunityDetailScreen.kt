package com.shenselstudio.mesa.ui.screens

import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.Community
import com.shenselstudio.mesa.data.CommunityMember
import com.shenselstudio.mesa.data.CommunityStore
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.data.VerificationDocument
import com.shenselstudio.mesa.data.VerificationRequest
import com.shenselstudio.mesa.data.VerificationStore
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.DeviceContact
import com.shenselstudio.mesa.utils.readDeviceContacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityDetailScreen(
    communityId: Int,
    onBackClick: () -> Unit,
    onOpenChat: () -> Unit
) {
    BackHandler { onBackClick() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    var community by remember { mutableStateOf(CommunityStore.getDetail(communityId)) }
    var isLoading by remember { mutableStateOf(community == null) }

    var showEditDialog by remember { mutableStateOf(false) }
    var showAddMembers by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showVisibilityDialog by remember { mutableStateOf(false) }

    var showVerificationScreen by remember { mutableStateOf(false) }
    var verificationRequest by remember { mutableStateOf<VerificationRequest?>(null) }

    fun reloadVerification() {
        if (token.isEmpty() || userId == 0) return
        scope.launch {
            val res = ApiClient.getVerificationStatus(userId, token, communityId)
            if (res.success && res.data != null) {
                val r = res.data.optJSONObject("request")
                val parsed = if (r == null || r == JSONObject.NULL) null else parseVerificationRequestForDetail(r)
                verificationRequest = parsed
                VerificationStore.update(communityId, parsed)
            }
        }
    }

    LaunchedEffect(communityId) {
        if (token.isEmpty() || userId == 0) return@LaunchedEffect
        val result = ApiClient.getCommunity(userId, token, communityId)
        if (result.success && result.data != null) {
            val c = result.data.optJSONObject("community")
            if (c != null) {
                val membersArr = c.optJSONArray("members")
                val members = mutableListOf<CommunityMember>()
                if (membersArr != null) {
                    for (i in 0 until membersArr.length()) {
                        val m = membersArr.getJSONObject(i)
                        members.add(
                            CommunityMember(
                                userId = m.getInt("user_id"),
                                role = m.optString("role"),
                                username = m.optString("username"),
                                phone = m.optString("phone"),
                                avatarUrl = m.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" }
                            )
                        )
                    }
                }
                val writersArr = c.optJSONArray("writers")
                val writers = mutableListOf<Int>()
                if (writersArr != null) for (i in 0 until writersArr.length()) writers.add(writersArr.getInt(i))
                val loaded = Community(
                    id = c.getInt("id"),
                    kind = c.optString("kind", "group"),
                    title = c.optString("title"),
                    description = c.optString("description"),
                    avatarUrl = c.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" },
                    visibility = c.optString("visibility", "open"),
                    writePermission = c.optString("write_permission", "all"),
                    verified = c.optBoolean("verified"),
                    createdBy = c.optInt("created_by", 0),
                    myRole = c.optString("my_role", "member"),
                    membersCount = members.size,
                    members = members,
                    membersVisible = c.optBoolean("members_visible", true),
                    writerIds = writers
                )
                community = loaded
                CommunityStore.updateDetails(loaded)
            }
        }
        isLoading = false
        reloadVerification()
    }

    LaunchedEffect(communityId) {
        while (true) {
            delay(15000)
            if (token.isEmpty() || userId == 0) continue
            val result = ApiClient.getCommunity(userId, token, communityId)
            if (result.success && result.data != null) {
                val c = result.data.optJSONObject("community") ?: continue
                val membersArr = c.optJSONArray("members")
                val members = mutableListOf<CommunityMember>()
                if (membersArr != null) {
                    for (i in 0 until membersArr.length()) {
                        val m = membersArr.getJSONObject(i)
                        members.add(
                            CommunityMember(
                                userId = m.getInt("user_id"),
                                role = m.optString("role"),
                                username = m.optString("username"),
                                phone = m.optString("phone"),
                                avatarUrl = m.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" }
                            )
                        )
                    }
                }
                val writersArr = c.optJSONArray("writers")
                val writers = mutableListOf<Int>()
                if (writersArr != null) for (i in 0 until writersArr.length()) writers.add(writersArr.getInt(i))
                val loaded = Community(
                    id = c.getInt("id"),
                    kind = c.optString("kind", "group"),
                    title = c.optString("title"),
                    description = c.optString("description"),
                    avatarUrl = c.optString("avatar_url").takeIf { it.isNotEmpty() && it != "null" },
                    visibility = c.optString("visibility", "open"),
                    writePermission = c.optString("write_permission", "all"),
                    verified = c.optBoolean("verified"),
                    createdBy = c.optInt("created_by", 0),
                    myRole = c.optString("my_role", "member"),
                    membersCount = members.size,
                    members = members,
                    membersVisible = c.optBoolean("members_visible", true),
                    writerIds = writers
                )
                community = loaded
                CommunityStore.updateDetails(loaded)
            }
        }
    }

    val c = community
    if (c == null) {
        Box(modifier = Modifier.fillMaxSize().background(PurpleBackground), contentAlignment = Alignment.Center) {
            if (isLoading) CircularProgressIndicator(color = MintGreen)
            else Text(stringResource(id = R.string.comm_nothing_found), color = LightText)
        }
        return
    }

    if (showVerificationScreen) {
        VerificationRequestScreen(
            chatId = communityId,
            chatTitle = c.title,
            onBackClick = {
                showVerificationScreen = false
                reloadVerification()
            }
        )
        return
    }

    val canEdit = c.myRole == "owner" || c.myRole == "admin"
    val isOwner = c.myRole == "owner"
    val canWrite = when (c.kind) {
        "channel" -> canEdit
        else -> when (c.writePermission) {
            "all" -> true
            "admins" -> canEdit
            "selected" -> c.writerIds.contains(userId)
            else -> true
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(if (c.kind == "channel") stringResource(id = R.string.comm_detail_channel) else stringResource(id = R.string.comm_detail_group), color = LightText) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MintGreen)
                }
            },
            actions = {
                if (canEdit) {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Default.Edit, stringResource(id = R.string.comm_detail_edit), tint = LightText)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AvatarImage(url = c.avatarUrl, name = c.title, size = 120.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (c.kind == "channel") Icons.Default.Campaign else Icons.Default.Groups,
                            contentDescription = null, tint = MintGreen, modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(c.title, color = LightText, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        if (c.verified) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Verified, "Verified", tint = Color(0xFF4FC3F7), modifier = Modifier.size(20.dp))
                        }
                    }
                    if (c.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(c.description, color = LightText.copy(alpha = 0.6f), fontSize = 14.sp, textAlign = TextAlign.Center)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (c.kind == "channel") stringResource(id = R.string.comm_subscribers_count, c.membersCount)
                        else stringResource(id = R.string.comm_members_count, c.membersCount),
                        color = LightText.copy(alpha = 0.5f), fontSize = 13.sp
                    )
                }
                SimpleDivider()
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenChat() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Chat, null, tint = MintGreen, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (c.kind == "channel") stringResource(id = R.string.comm_detail_open_channel) else stringResource(id = R.string.comm_detail_open_chat),
                            color = LightText, fontSize = 16.sp
                        )
                        Text(
                            if (canWrite) stringResource(id = R.string.comm_detail_can_write) else stringResource(id = R.string.comm_detail_admins_only),
                            color = LightText.copy(alpha = 0.5f), fontSize = 12.sp
                        )
                    }
                    Icon(Icons.Default.ChevronRight, null, tint = LightText.copy(alpha = 0.5f))
                }
                SimpleDivider()
            }

            if (canEdit) {
                item {
                    SimpleRow(
                        stringResource(id = R.string.comm_detail_write_perm),
                        when (c.writePermission) {
                            "all" -> stringResource(id = R.string.create_all)
                            "admins" -> stringResource(id = R.string.create_admins)
                            "selected" -> stringResource(id = R.string.create_selected)
                            else -> stringResource(id = R.string.create_all)
                        },
                        Icons.Default.EditNote
                    ) {
                        if (c.kind == "group") showPermissionDialog = true
                    }
                    SimpleDivider()
                }
                item {
                    SimpleRow(
                        stringResource(id = R.string.comm_detail_visibility),
                        if (c.visibility == "open") stringResource(id = R.string.create_open) else stringResource(id = R.string.create_closed),
                        Icons.Default.Visibility
                    ) { showVisibilityDialog = true }
                    SimpleDivider()
                }
            }

            if (c.kind == "channel") {
                item {
                    when {
                        c.verified -> {
                            SimpleRow(
                                stringResource(id = R.string.comm_detail_verified),
                                stringResource(id = R.string.comm_detail_ver_confirmed),
                                Icons.Default.Verified
                            ) { }
                            SimpleDivider()
                        }
                        canEdit -> {
                            val vr = verificationRequest
                            val (subtitle, icon) = when (vr?.status) {
                                "pending" -> stringResource(id = R.string.comm_detail_ver_pending) to Icons.Default.HourglassTop
                                "rejected" -> stringResource(id = R.string.comm_detail_ver_rejected) to Icons.Default.Cancel
                                else -> stringResource(id = R.string.comm_detail_req_ver) to Icons.Default.Verified
                            }
                            SimpleRow(
                                stringResource(id = R.string.comm_detail_verification),
                                subtitle,
                                icon
                            ) {
                                showVerificationScreen = true
                            }
                            SimpleDivider()
                        }
                    }
                }
            }

            if (c.membersVisible && c.members.isNotEmpty()) {
                item { SectionHeader(stringResource(id = R.string.comm_detail_members)) }
                items(c.members, key = { it.userId }) { m ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarImage(url = m.avatarUrl, name = m.username, size = 44.dp)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.username, color = LightText, fontSize = 15.sp)
                            Text(roleLabel(m.role), color = LightText.copy(alpha = 0.5f), fontSize = 12.sp)
                        }
                        if (isOwner && m.userId != userId) {
                            IconButton(onClick = {
                                scope.launch {
                                    val r = ApiClient.removeCommunityMember(userId, token, communityId, m.userId)
                                    if (r.success) {
                                        val updated = c.copy(
                                            members = c.members.filterNot { it.userId == m.userId },
                                            membersCount = c.membersCount - 1
                                        )
                                        community = updated
                                        CommunityStore.updateDetails(updated)
                                    }
                                }
                            }) {
                                Icon(Icons.Default.RemoveCircleOutline, stringResource(id = R.string.comm_detail_remove), tint = Color(0xFFE57373))
                            }
                        }
                    }
                }
            } else if (!c.membersVisible) {
                item {
                    Text(
                        stringResource(id = R.string.comm_detail_members_hidden),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            if (canEdit) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAddMembers = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PersonAdd, null, tint = MintGreen, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            if (c.kind == "channel") stringResource(id = R.string.comm_detail_add_subscribers) else stringResource(id = R.string.comm_detail_add_members),
                            color = MintGreen, fontSize = 15.sp
                        )
                    }
                    SimpleDivider()
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                if (isOwner) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDeleteConfirm = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Delete, null, tint = Color(0xFFE57373), modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(stringResource(id = R.string.comm_detail_delete), color = Color(0xFFE57373), fontSize = 15.sp)
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLeaveConfirm = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ExitToApp, null, tint = Color(0xFFE57373), modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(stringResource(id = R.string.comm_detail_leave), color = Color(0xFFE57373), fontSize = 15.sp)
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    if (showEditDialog) {
        EditCommunityDialog(
            community = c,
            onDismiss = { showEditDialog = false },
            onSaved = { updated ->
                community = updated
                CommunityStore.updateDetails(updated)
                showEditDialog = false
            }
        )
    }

    if (showAddMembers) {
        AddMembersDialog(
            existingIds = c.members.map { it.userId }.toSet(),
            onDismiss = { showAddMembers = false },
            onAdd = { memberIds ->
                scope.launch {
                    val r = ApiClient.addCommunityMembers(userId, token, communityId, memberIds)
                    if (r.success) {
                        showAddMembers = false
                        Toast.makeText(context, "+${memberIds.size}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, r.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showPermissionDialog) {
        val options = listOf(
            "all" to stringResource(id = R.string.create_all),
            "admins" to stringResource(id = R.string.create_admins),
            "selected" to stringResource(id = R.string.create_selected)
        )
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text(stringResource(id = R.string.comm_detail_write_perm), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    options.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val r = ApiClient.updateCommunity(userId, token, communityId, writePermission = value)
                                        if (r.success) {
                                            val updated = c.copy(writePermission = value)
                                            community = updated
                                            CommunityStore.updateDetails(updated)
                                        }
                                        showPermissionDialog = false
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = c.writePermission == value,
                                onClick = null,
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
                TextButton(onClick = { showPermissionDialog = false }) {
                    Text(stringResource(id = R.string.common_close), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showVisibilityDialog) {
        val options = listOf(
            "open" to stringResource(id = R.string.create_open),
            "closed" to stringResource(id = R.string.create_closed)
        )
        AlertDialog(
            onDismissRequest = { showVisibilityDialog = false },
            title = { Text(stringResource(id = R.string.comm_detail_visibility), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    options.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val r = ApiClient.updateCommunity(userId, token, communityId, visibility = value)
                                        if (r.success) {
                                            val updated = c.copy(visibility = value)
                                            community = updated
                                            CommunityStore.updateDetails(updated)
                                        }
                                        showVisibilityDialog = false
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = c.visibility == value,
                                onClick = null,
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
                TextButton(onClick = { showVisibilityDialog = false }) {
                    Text(stringResource(id = R.string.common_close), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(id = R.string.comm_detail_delete_confirm), color = Color(0xFFE57373), fontSize = 20.sp) },
            text = {
                Text(
                    stringResource(id = R.string.comm_detail_delete_desc),
                    color = LightText, fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val r = ApiClient.deleteCommunity(userId, token, communityId)
                        if (r.success) {
                            CommunityStore.updateList(CommunityStore.communities.filterNot { it.id == communityId })
                            showDeleteConfirm = false
                            onBackClick()
                        } else {
                            Toast.makeText(context, r.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                            showDeleteConfirm = false
                        }
                    }
                }) { Text(stringResource(id = R.string.common_delete), color = Color(0xFFE57373), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text(stringResource(id = R.string.comm_detail_leave_confirm), color = LightText, fontSize = 20.sp) },
            text = {
                Text(
                    stringResource(id = R.string.comm_detail_leave_desc),
                    color = LightText, fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val r = ApiClient.leaveCommunity(userId, token, communityId)
                        if (r.success) {
                            CommunityStore.updateList(CommunityStore.communities.filterNot { it.id == communityId })
                            showLeaveConfirm = false
                            onBackClick()
                        } else {
                            Toast.makeText(context, r.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                            showLeaveConfirm = false
                        }
                    }
                }) { Text(stringResource(id = R.string.comm_detail_leave_btn), color = Color(0xFFE57373), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }
}

private fun parseVerificationRequestForDetail(o: JSONObject): VerificationRequest {
    val docs = mutableListOf<VerificationDocument>()
    val docsArr: JSONArray? = o.optJSONArray("documents")
    if (docsArr != null) {
        for (i in 0 until docsArr.length()) {
            val d = docsArr.optJSONObject(i) ?: continue
            docs.add(
                VerificationDocument(
                    id = d.optInt("id", 0),
                    fileName = d.optString("file_name", ""),
                    fileUrl = d.optString("file_url", ""),
                    fileSize = d.optLong("file_size", 0L),
                    mimeType = d.optString("mime_type", "")
                )
            )
        }
    }
    return VerificationRequest(
        id = o.optInt("id", 0),
        chatId = o.optInt("chat_id", 0),
        userId = o.optInt("user_id", 0),
        contact = o.optString("contact", ""),
        message = o.optString("message", ""),
        status = o.optString("status", "pending"),
        adminComment = o.optString("admin_comment").takeIf { it.isNotEmpty() && it != "null" },
        createdAt = o.optString("created_at", ""),
        documents = docs
    )
}

@Composable
private fun roleLabel(role: String): String = when (role) {
    "owner" -> stringResource(id = R.string.comm_detail_role_owner)
    "admin" -> stringResource(id = R.string.comm_detail_role_admin)
    "subscriber" -> stringResource(id = R.string.comm_detail_role_subscriber)
    else -> stringResource(id = R.string.comm_detail_role_member)
}

@Composable
private fun EditCommunityDialog(
    community: Community,
    onDismiss: () -> Unit,
    onSaved: (Community) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    var title by remember { mutableStateOf(community.title) }
    var description by remember { mutableStateOf(community.description) }
    var avatarUri by remember { mutableStateOf<String?>(community.avatarUrl) }
    var isSaving by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? -> if (uri != null) avatarUri = uri.toString() }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(stringResource(id = R.string.comm_detail_edit_title), color = LightText, fontSize = 20.sp) },
        text = {
            Column {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(90.dp)
                            .clip(CircleShape)
                            .background(MintGreen.copy(alpha = 0.2f))
                            .clickable { imagePicker.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarUri != null) {
                            AvatarImage(url = avatarUri, name = title, size = 90.dp)
                        } else {
                            Icon(Icons.Default.AddAPhoto, stringResource(id = R.string.create_choose_photo), tint = MintGreen, modifier = Modifier.size(32.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(id = R.string.comm_detail_edit_name), color = LightText) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintGreen,
                        unfocusedBorderColor = LightText.copy(alpha = 0.4f),
                        focusedTextColor = LightText,
                        unfocusedTextColor = LightText,
                        cursorColor = MintGreen,
                        focusedLabelColor = MintGreen,
                        unfocusedLabelColor = LightText.copy(alpha = 0.7f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(id = R.string.comm_detail_edit_desc_hint), color = LightText) },
                    minLines = 2, maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintGreen,
                        unfocusedBorderColor = LightText.copy(alpha = 0.4f),
                        focusedTextColor = LightText,
                        unfocusedTextColor = LightText,
                        cursorColor = MintGreen,
                        focusedLabelColor = MintGreen,
                        unfocusedLabelColor = LightText.copy(alpha = 0.7f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving && title.isNotBlank(),
                onClick = {
                    scope.launch {
                        isSaving = true
                        val base64 = withContext(Dispatchers.IO) {
                            if (avatarUri != null && avatarUri!!.startsWith("content://")) {
                                try {
                                    val uri = Uri.parse(avatarUri)
                                    val input = context.contentResolver.openInputStream(uri)
                                    val bytes = input?.readBytes()
                                    input?.close()
                                    if (bytes == null || bytes.isEmpty()) ""
                                    else {
                                        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                                        "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                                    }
                                } catch (_: Exception) { "" }
                            } else ""
                        }
                        val r = ApiClient.updateCommunity(
                            userId, token, community.id,
                            title = title.trim(),
                            description = description.trim(),
                            avatarBase64 = base64
                        )
                        isSaving = false
                        if (r.success) {
                            val updated = community.copy(
                                title = title.trim(),
                                description = description.trim(),
                                avatarUrl = avatarUri?.takeIf { it.isNotEmpty() }
                            )
                            onSaved(updated)
                        } else {
                            Toast.makeText(context, r.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            ) {
                if (isSaving) CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp))
                else Text(stringResource(id = R.string.common_save), color = MintGreen, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f)) }
        },
        containerColor = SurfaceGray
    )
}

@Composable
private fun AddMembersDialog(
    existingIds: Set<Int>,
    onDismiss: () -> Unit,
    onAdd: (List<Int>) -> Unit
) {
    val context = LocalContext.current
    var contacts by remember { mutableStateOf<List<DeviceContact>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        contacts = withContext(Dispatchers.IO) { readDeviceContacts(context) }
        isLoading = false
    }

    val filteredContacts = remember(searchQuery, contacts) {
        if (searchQuery.isBlank()) contacts
        else contacts.filter {
            it.name.contains(searchQuery, true) || it.phoneNumber.contains(searchQuery)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(id = R.string.comm_detail_add_members), color = LightText, fontSize = 20.sp) },
        text = {
            Column {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(id = R.string.common_search), color = LightText.copy(alpha = 0.5f)) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = LightText.copy(alpha = 0.5f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintGreen,
                        unfocusedBorderColor = LightText.copy(alpha = 0.4f),
                        focusedTextColor = LightText,
                        unfocusedTextColor = LightText,
                        cursorColor = MintGreen
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (isLoading) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MintGreen)
                    }
                } else if (filteredContacts.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(id = R.string.create_no_contacts),
                            color = LightText.copy(alpha = 0.5f),
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(filteredContacts, key = { it.uniqueKey }) { contact ->
                            val isSel = selected.contains(contact.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selected = if (isSel) selected - contact.id else selected + contact.id
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isSel,
                                    onCheckedChange = { ch ->
                                        selected = if (ch) selected + contact.id else selected - contact.id
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MintGreen,
                                        checkmarkColor = DarkText,
                                        uncheckedColor = LightText.copy(alpha = 0.6f)
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(contact.name, color = LightText, fontSize = 15.sp)
                                    Text(contact.phoneNumber, color = LightText.copy(alpha = 0.5f), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty(),
                onClick = {
                    val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.Main)
                    scope.launch {
                        val phones = contacts
                            .filter { selected.contains(it.id) }
                            .map { it.phoneNumber }
                        val r = ApiClient.getMesaContacts(phones)
                        if (r.success && r.data != null) {
                            val arr = r.data.optJSONArray("contacts")
                            val ids = mutableListOf<Int>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val id = arr.getJSONObject(i).optInt("id")
                                    if (!existingIds.contains(id)) ids.add(id)
                                }
                            }
                            onAdd(ids)
                        } else {
                            Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            ) {
                Text(stringResource(id = R.string.comm_detail_add_members), color = MintGreen, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f)) }
        },
        containerColor = SurfaceGray
    )
}