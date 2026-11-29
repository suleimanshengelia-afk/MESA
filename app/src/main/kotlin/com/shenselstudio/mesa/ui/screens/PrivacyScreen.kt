package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.ui.theme.*

@Composable
fun PrivacyContent() {
    val context = LocalContext.current
    var showLastSeenDialog by remember { mutableStateOf(false) }
    var showPhotoDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showLinksDialog by remember { mutableStateOf(false) }
    var showCallsDialog by remember { mutableStateOf(false) }
    var showContactsDialog by remember { mutableStateOf(false) }

    // Используем context.getString ВНЕ Composable-вызова
    var lastSeen by remember { mutableStateOf(context.getString(R.string.privacy_my_contacts)) }
    var photo by remember { mutableStateOf(context.getString(R.string.privacy_my_contacts)) }
    var info by remember { mutableStateOf(context.getString(R.string.privacy_my_contacts)) }
    var links by remember { mutableStateOf(context.getString(R.string.privacy_my_contacts)) }
    var readReceipts by remember { mutableStateOf(true) }

    var muteUnknownCalls by remember { mutableStateOf(true) }
    val blockedContacts = remember { emptyList<String>() }

    val privacyOptions = listOf(
        stringResource(id = R.string.privacy_everyone),
        stringResource(id = R.string.privacy_my_contacts),
        stringResource(id = R.string.privacy_nobody)
    )

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item { SectionHeader(stringResource(id = R.string.privacy_who_sees)) }

        item {
            SimpleRow(stringResource(id = R.string.privacy_last_seen), lastSeen) { showLastSeenDialog = true }
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.privacy_profile_photo), photo) { showPhotoDialog = true }
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.privacy_info), info) { showInfoDialog = true }
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.privacy_links), links) { showLinksDialog = true }
            SimpleDivider()
        }

        item {
            SwitchRow(
                title = stringResource(id = R.string.privacy_read_receipts),
                subtitle = stringResource(id = R.string.privacy_read_receipts_desc),
                checked = readReceipts,
                onCheckedChange = { readReceipts = it }
            )
            SimpleDivider()
        }

        item {
            SimpleRow(stringResource(id = R.string.privacy_calls), stringResource(id = R.string.privacy_calls_desc)) {
                showCallsDialog = true
            }
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.privacy_contacts), stringResource(id = R.string.privacy_contacts_desc)) {
                showContactsDialog = true
            }
            SimpleDivider()
        }
    }

    if (showLastSeenDialog) RadioDialog(stringResource(id = R.string.privacy_last_seen), privacyOptions, lastSeen,
        onDismiss = { showLastSeenDialog = false },
        onSelect = { lastSeen = it; showLastSeenDialog = false })

    if (showPhotoDialog) RadioDialog(stringResource(id = R.string.privacy_profile_photo), privacyOptions, photo,
        onDismiss = { showPhotoDialog = false },
        onSelect = { photo = it; showPhotoDialog = false })

    if (showInfoDialog) RadioDialog(stringResource(id = R.string.privacy_info), privacyOptions, info,
        onDismiss = { showInfoDialog = false },
        onSelect = { info = it; showInfoDialog = false })

    if (showLinksDialog) RadioDialog(stringResource(id = R.string.privacy_links), privacyOptions, links,
        onDismiss = { showLinksDialog = false },
        onSelect = { links = it; showLinksDialog = false })

    if (showCallsDialog) {
        AlertDialog(
            onDismissRequest = { showCallsDialog = false },
            title = { Text(stringResource(id = R.string.privacy_calls), color = LightText, fontSize = 20.sp) },
            text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { muteUnknownCalls = !muteUnknownCalls },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(id = R.string.privacy_mute_unknown), color = LightText, fontSize = 15.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            stringResource(id = R.string.privacy_mute_unknown_desc),
                            color = LightText.copy(alpha = 0.6f),
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = muteUnknownCalls,
                        onCheckedChange = { muteUnknownCalls = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MintGreen,
                            checkedTrackColor = MintGreen.copy(alpha = 0.5f)
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showCallsDialog = false }) {
                    Text(stringResource(id = R.string.common_ok), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showContactsDialog) {
        AlertDialog(
            onDismissRequest = { showContactsDialog = false },
            title = { Text(stringResource(id = R.string.privacy_blocked_title), color = LightText, fontSize = 20.sp) },
            text = {
                if (blockedContacts.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(id = R.string.privacy_blocked_empty),
                            color = LightText.copy(alpha = 0.6f),
                            fontSize = 15.sp
                        )
                    }
                } else {
                    Column {
                        blockedContacts.forEach { name ->
                            Text(name, color = LightText, fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showContactsDialog = false }) {
                    Text(stringResource(id = R.string.common_ok), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }
}

@Composable
fun RadioDialog(
    title: String,
    options: List<String>,
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = LightText, fontSize = 20.sp) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = option == selected,
                            onClick = { onSelect(option) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MintGreen,
                                unselectedColor = LightText.copy(alpha = 0.6f)
                            )
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(option, color = LightText, fontSize = 16.sp)
                    }
                }
            }
        },
        confirmButton = {},
        containerColor = SurfaceGray
    )
}