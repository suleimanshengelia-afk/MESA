package com.shenselstudio.mesa.ui.screens

import android.content.Intent
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.MesaContactInfo
import com.shenselstudio.mesa.data.MesaContactsCache
import com.shenselstudio.mesa.data.MesaContactsSyncHelper
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.DeviceContact
import com.shenselstudio.mesa.utils.QrCodeUtils
import com.shenselstudio.mesa.utils.readDeviceContacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SHARE_URL =
    "https://mesa.shensel.com"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(
    onBackClick: () -> Unit,
    onContactClick: (DeviceContact) -> Unit,
    onNewCommunityClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var contacts by remember { mutableStateOf<List<DeviceContact>>(emptyList()) }
    var mesaContacts by remember {
        mutableStateOf<Map<String, MesaContactInfo>>(
            MesaContactsCache.load(context) ?: emptyMap()
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableStateOf(0) }
    var showQrScanner by remember { mutableStateOf(false) }

    fun handleQrRaw(raw: String) {
        val parsed = QrCodeUtils.parseUserQr(raw)
        if (parsed == null) {
            Toast.makeText(context, context.getString(R.string.newchat_qr_invalid), Toast.LENGTH_SHORT).show()
        } else {
            val success = QrCodeUtils.addContactFromQr(context, parsed)
            if (success) {
                Toast.makeText(context, context.getString(R.string.newchat_qr_added), Toast.LENGTH_SHORT).show()
                reloadKey++
            } else {
                Toast.makeText(context, context.getString(R.string.newchat_qr_exists), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun inviteByShare() {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Присоединяйся к MESA: $SHARE_URL")
            }
            context.startActivity(Intent.createChooser(intent, "MESA"))
        } catch (_: Exception) {
            Toast.makeText(context, context.getString(R.string.newchat_share_error), Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(reloadKey) {
        isLoading = true
        val deviceContacts = withContext(Dispatchers.IO) { readDeviceContacts(context) }
        contacts = deviceContacts
        if (deviceContacts.isEmpty()) {
            isLoading = false
            return@LaunchedEffect
        }
        val hasCache = MesaContactsCache.hasCache(context)
        val stale = MesaContactsCache.isStale(context)
        if (!hasCache || stale || reloadKey > 0) {
            val phones = deviceContacts.map { it.phoneNumber }
            val result = ApiClient.getMesaContacts(phones)
            if (result.success && result.data != null) {
                val arr = result.data.optJSONArray("contacts")
                val freshMap = mutableMapOf<String, MesaContactInfo>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val raw = obj.optString("phone")
                        val mesaId = obj.optInt("id")
                        val avatar = obj.optString("avatar_url")
                            .takeIf { it.isNotEmpty() && it != "null" }
                        freshMap[normalizePhone(raw)] = MesaContactInfo(mesaId, avatar)
                    }
                }
                mesaContacts = freshMap
                MesaContactsCache.save(context, freshMap)
                withContext(Dispatchers.IO) {
                    MesaContactsSyncHelper.ensureAccount(context)
                    deviceContacts.forEach { contact ->
                        val info = freshMap[normalizePhone(contact.phoneNumber)] ?: return@forEach
                        MesaContactsSyncHelper.addMesaToContact(
                            context = context,
                            deviceContactId = contact.id,
                            mesaUserId = info.userId,
                            mesaUsername = "MESA"
                        )
                    }
                }
            }
        }
        isLoading = false
    }

    val filteredContacts = remember(searchQuery, contacts) {
        if (searchQuery.isBlank()) contacts
        else contacts.filter {
            it.name.contains(searchQuery, true) || it.phoneNumber.contains(searchQuery)
        }
    }
    val mesaList = remember(filteredContacts, mesaContacts) {
        filteredContacts.filter { mesaContacts.containsKey(normalizePhone(it.phoneNumber)) }
    }
    val otherList = remember(filteredContacts, mesaContacts) {
        filteredContacts.filter { !mesaContacts.containsKey(normalizePhone(it.phoneNumber)) }
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = {
                Column {
                    Text(stringResource(id = R.string.newchat_title), color = LightText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(id = R.string.newchat_contacts_count, contacts.size), color = LightText.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MintGreen)
                }
            },
            actions = {
                IconButton(onClick = { showQrScanner = true }) {
                    Icon(Icons.Default.QrCodeScanner, "QR", tint = MintGreen)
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
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item(key = "action_new_contact") {
                ActionRow(
                    icon = Icons.Default.PersonAdd,
                    title = stringResource(id = R.string.newchat_new_contact),
                    iconBg = MintGreen
                ) {
                    try {
                        val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                        context.startActivity(intent)
                    } catch (_: Exception) {}
                }
            }
            item(key = "action_new_community") {
                ActionRow(
                    icon = Icons.Default.Groups,
                    title = stringResource(id = R.string.newchat_new_community),
                    iconBg = MintGreen
                ) { onNewCommunityClick() }
            }
            item(key = "action_invite") {
                ActionRow(
                    icon = Icons.Default.Share,
                    title = stringResource(id = R.string.newchat_invite),
                    iconBg = MintGreen
                ) { inviteByShare() }
            }

            item(key = "header_mesa") {
                Text(
                    stringResource(id = R.string.newchat_mesa_contacts),
                    color = MintGreen,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            if (mesaList.isEmpty()) {
                item(key = "mesa_empty") {
                    Text(
                        stringResource(id = R.string.newchat_no_mesa_contacts),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(items = mesaList, key = { "mesa_${it.uniqueKey}" }) { contact ->
                    val info = mesaContacts[normalizePhone(contact.phoneNumber)]
                    ContactRow(
                        contact = contact,
                        avatarUrl = info?.avatarUrl,
                        showInvite = false,
                        onClick = { onContactClick(contact) },
                        onInviteClick = {}
                    )
                }
            }

            item(key = "header_all") {
                Text(
                    stringResource(id = R.string.newchat_all_contacts),
                    color = MintGreen,
                    fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            if (otherList.isEmpty() && searchQuery.isNotBlank()) {
                item(key = "all_empty_search") {
                    Text(
                        stringResource(id = R.string.chats_nothing_found),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else if (otherList.isEmpty() && contacts.isNotEmpty()) {
                item(key = "all_empty") {
                    Text(
                        stringResource(id = R.string.newchat_all_in_mesa),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(items = otherList, key = { "other_${it.uniqueKey}" }) { contact ->
                    ContactRow(
                        contact = contact,
                        avatarUrl = null,
                        showInvite = true,
                        onClick = { onContactClick(contact) },
                        onInviteClick = { inviteByShare() }
                    )
                }
            }

            if (isLoading && contacts.isEmpty()) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator(color = MintGreen) }
                }
            }
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onResult = { raw ->
                showQrScanner = false
                handleQrRaw(raw)
            },
            onDismiss = { showQrScanner = false }
        )
    }
}

private fun normalizePhone(raw: String): String {
    var p = raw.replace(Regex("[^0-9+]"), "")
    if (p.length == 11 && p[0] == '8') p = "+7" + p.substring(1)
    else if (p.length == 10) p = "+7$p"
    return p
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    iconBg: Color,
    trailing: ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) { Icon(icon, title, tint = DarkText, modifier = Modifier.size(24.dp)) }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            color = LightText,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Icon(trailing, null, tint = LightText.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun ContactRow(
    contact: DeviceContact,
    avatarUrl: String?,
    showInvite: Boolean,
    onClick: () -> Unit,
    onInviteClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarImage(
            url = avatarUrl,
            name = contact.name,
            size = 48.dp
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(contact.name, color = LightText, fontSize = 16.sp, maxLines = 1)
            Text(contact.phoneNumber, color = LightText.copy(alpha = 0.5f), fontSize = 13.sp, maxLines = 1)
        }
        if (showInvite) {
            TextButton(onClick = onInviteClick) {
                Text(stringResource(id = R.string.newchat_invite_btn), color = MintGreen, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}