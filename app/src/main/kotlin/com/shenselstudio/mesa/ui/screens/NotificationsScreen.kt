package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.NotificationPrefs
import com.shenselstudio.mesa.data.NotificationSettings
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.SoundPicker

@Composable
fun NotificationsContent() {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(NotificationPrefs.global) }
    var showSoundPicker by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        NotificationPrefs.updateGlobal(settings)
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item { SectionHeader(stringResource(id = R.string.notif_title)) }

        item {
            SwitchRow(
                title = stringResource(id = R.string.notif_enable),
                subtitle = stringResource(id = R.string.notif_enable_desc),
                checked = settings.enabled,
                onCheckedChange = { settings = settings.copy(enabled = it) }
            )
            SimpleDivider()
        }
        item {
            SwitchRow(
                title = stringResource(id = R.string.notif_sound),
                subtitle = stringResource(id = R.string.notif_sound_desc),
                checked = settings.soundEnabled,
                onCheckedChange = { settings = settings.copy(soundEnabled = it) }
            )
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.notif_sound_pick), SoundPicker.displayName(context, settings.soundUri)) {
                showSoundPicker = true
            }
            SimpleDivider()
        }
        item {
            SwitchRow(
                title = stringResource(id = R.string.notif_vibe),
                subtitle = stringResource(id = R.string.notif_vibe_desc),
                checked = settings.vibrationEnabled,
                onCheckedChange = { settings = settings.copy(vibrationEnabled = it) }
            )
            SimpleDivider()
        }
        item {
            SwitchRow(
                title = stringResource(id = R.string.notif_preview),
                subtitle = stringResource(id = R.string.notif_preview_desc),
                checked = settings.previewEnabled,
                onCheckedChange = { settings = settings.copy(previewEnabled = it) }
            )
            SimpleDivider()
        }

        item { SectionHeader(stringResource(id = R.string.notif_calls)) }
        item {
            SimpleRow(stringResource(id = R.string.notif_ringtone), SoundPicker.displayName(context, settings.soundUri)) {
                showSoundPicker = true
            }
            SimpleDivider()
        }
        item {
            SimpleRow(
                stringResource(id = R.string.notif_vibe), 
                if (settings.vibrationEnabled) stringResource(id = R.string.notif_vibe_on) else stringResource(id = R.string.notif_vibe_off)
            ) {
                settings = settings.copy(vibrationEnabled = !settings.vibrationEnabled)
            }
            SimpleDivider()
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showSoundPicker) {
        SoundPickerDialog(
            currentUri = settings.soundUri,
            onSelect = {
                settings = settings.copy(soundUri = it)
                showSoundPicker = false
            },
            onDismiss = { showSoundPicker = false }
        )
    }
}

@Composable
fun SoundPickerDialog(
    currentUri: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val options = remember { SoundPicker.listAvailable(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(id = R.string.notif_sound_pick), color = LightText, fontSize = 20.sp) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                items(options.size) { idx ->
                    val (uri, name) = options[idx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                SoundPicker.preview(context, uri)
                                onSelect(uri)
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = uri == currentUri,
                            onClick = {
                                SoundPicker.preview(context, uri)
                                onSelect(uri)
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MintGreen,
                                unselectedColor = LightText.copy(alpha = 0.6f)
                            )
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(name, color = LightText, fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.common_close), color = MintGreen)
            }
        },
        containerColor = SurfaceGray
    )
}