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
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.DeviceContact
import com.shenselstudio.mesa.utils.readDeviceContacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateCommunityScreen(
    initialKind: String = "group",
    onBackClick: () -> Unit,
    onCreated: (Int) -> Unit
) {
    BackHandler { onBackClick() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    var kind by remember { mutableStateOf(initialKind) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf<String?>(null) }
    var visibility by remember { mutableStateOf("open") }
    var writePermission by remember { mutableStateOf("all") }
    var selectedContacts by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var contacts by remember { mutableStateOf<List<DeviceContact>>(emptyList()) }
    var isCreating by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        contacts = withContext(Dispatchers.IO) { readDeviceContacts(context) }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) avatarUri = uri.toString()
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = {
                Text(
                    if (kind == "channel") stringResource(id = R.string.create_new_channel) else stringResource(id = R.string.create_new_group),
                    color = LightText
                )
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        "Back",
                        tint = MintGreen
                    )
                }
            },
            actions = {
                IconButton(
                    enabled = title.isNotBlank() && !isCreating,
                    onClick = {
                        scope.launch {
                            isCreating = true
                            val base64 = withContext(Dispatchers.IO) {
                                avatarUri?.let { uriString ->
                                    try {
                                        val uri = Uri.parse(uriString)
                                        val input = context.contentResolver.openInputStream(uri)
                                        val bytes = input?.readBytes()
                                        input?.close()
                                        if (bytes == null || bytes.isEmpty()) ""
                                        else {
                                            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                                            "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                                        }
                                    } catch (_: Exception) { "" }
                                } ?: ""
                            }

                            val selectedPhones = contacts
                                .filter { selectedContacts.contains(it.id) }
                                .map { it.phoneNumber }

                            var memberIds = emptyList<Int>()
                            if (selectedPhones.isNotEmpty()) {
                                val contactsResult = ApiClient.getMesaContacts(selectedPhones)
                                if (contactsResult.success && contactsResult.data != null) {
                                    val arr = contactsResult.data.optJSONArray("contacts")
                                    val ids = mutableListOf<Int>()
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            ids.add(arr.getJSONObject(i).optInt("id"))
                                        }
                                    }
                                    memberIds = ids
                                }
                            }

                            val result = ApiClient.createCommunity(
                                userId = userId,
                                token = token,
                                kind = kind,
                                title = title.trim(),
                                description = description.trim(),
                                avatarBase64 = base64,
                                visibility = visibility,
                                writePermission = if (kind == "channel") "admins" else writePermission,
                                memberIds = memberIds
                            )
                            isCreating = false

                            if (result.success && result.data != null) {
                                val id = result.data.optInt("chat_id", 0)
                                onCreated(id)
                            } else {
                                Toast.makeText(
                                    context,
                                    result.message ?: context.getString(R.string.create_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                ) {
                    if (isCreating) {
                        CircularProgressIndicator(
                            color = MintGreen,
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Default.Check,
                            stringResource(id = R.string.create_btn),
                            tint = if (title.isNotBlank()) MintGreen else LightText.copy(alpha = 0.3f)
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                SectionHeader(stringResource(id = R.string.create_type))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TypeChip(
                        text = stringResource(id = R.string.create_group),
                        selected = kind == "group",
                        onClick = { kind = "group" },
                        modifier = Modifier.weight(1f)
                    )
                    TypeChip(
                        text = stringResource(id = R.string.create_channel),
                        selected = kind == "channel",
                        onClick = { kind = "channel" },
                        modifier = Modifier.weight(1f)
                    )
                }
                SimpleDivider()
            }

            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(MintGreen.copy(alpha = 0.2f))
                            .clickable { imagePicker.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarUri != null) {
                            AvatarImage(
                                url = avatarUri,
                                name = title.ifBlank { "?" },
                                size = 120.dp
                            )
                        } else {
                            Icon(
                                Icons.Default.AddAPhoto,
                                stringResource(id = R.string.create_choose_photo),
                                tint = MintGreen,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(id = R.string.create_title), color = LightText) },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            item {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(id = R.string.create_desc), color = LightText) },
                    minLines = 2,
                    maxLines = 4,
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeader(stringResource(id = R.string.create_visibility))
            }
            item {
                SimpleRow(
                    stringResource(id = R.string.create_visibility_list),
                    when (visibility) {
                        "open" -> stringResource(id = R.string.create_open)
                        else -> stringResource(id = R.string.create_closed)
                    }
                ) {
                    visibility = if (visibility == "open") "closed" else "open"
                }
                SimpleDivider()
            }

            if (kind == "group") {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    SectionHeader(stringResource(id = R.string.create_write))
                }
                item {
                    SimpleRow(
                        stringResource(id = R.string.create_write_perm),
                        when (writePermission) {
                            "all" -> stringResource(id = R.string.create_all)
                            "admins" -> stringResource(id = R.string.create_admins)
                            "selected" -> stringResource(id = R.string.create_selected)
                            else -> stringResource(id = R.string.create_all)
                        }
                    ) {
                        writePermission = when (writePermission) {
                            "all" -> "admins"
                            "admins" -> "selected"
                            else -> "all"
                        }
                    }
                    SimpleDivider()
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                if (kind == "channel") {
                    SectionHeader(stringResource(id = R.string.create_subscribers, selectedContacts.size))
                } else {
                    SectionHeader(stringResource(id = R.string.create_members, selectedContacts.size))
                }
            }

            if (contacts.isEmpty()) {
                item {
                    Text(
                        stringResource(id = R.string.create_no_contacts),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(contacts, key = { it.uniqueKey }) { contact ->
                    val isSelected = selectedContacts.contains(contact.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedContacts = if (isSelected) selectedContacts - contact.id
                                else selectedContacts + contact.id
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarImage(
                            url = null,
                            name = contact.name,
                            size = 44.dp
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contact.name, color = LightText, fontSize = 15.sp)
                            Text(
                                contact.phoneNumber,
                                color = LightText.copy(alpha = 0.5f),
                                fontSize = 12.sp
                            )
                        }
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { checked ->
                                selectedContacts = if (checked) selectedContacts + contact.id
                                else selectedContacts - contact.id
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MintGreen,
                                checkmarkColor = DarkText,
                                uncheckedColor = LightText.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun TypeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MintGreen.copy(alpha = 0.25f) else SurfaceGray)
            .clickable { onClick() }
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) MintGreen else LightText.copy(alpha = 0.7f),
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}