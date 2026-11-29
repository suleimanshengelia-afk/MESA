package com.shenselstudio.mesa.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ChatWallpaperStore
import com.shenselstudio.mesa.ui.components.ChatWallpaperBackground
import com.shenselstudio.mesa.ui.theme.*

@Composable
fun ChatWallpaperContent() {
    val context = LocalContext.current

    val enabled = ChatWallpaperStore.enabled
    val source = ChatWallpaperStore.source
    @Suppress("UNUSED_VARIABLE")
    val v = ChatWallpaperStore.version

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            if (ChatWallpaperStore.useCustom(context, uri)) {
                Toast.makeText(context, context.getString(R.string.appearance_wallpaper_set), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item { SectionHeader(stringResource(id = R.string.appearance_preview)) }
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(280.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                ChatWallpaperBackground(fallbackColor = PurpleBackground)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceGray)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(id = R.string.appearance_preview_msg), color = LightText, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MintGreen)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(id = R.string.appearance_sent_msg), color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
        item { SectionHeader(stringResource(id = R.string.appearance_settings)) }

        item {
            SwitchRow(
                title = stringResource(id = R.string.appearance_use_bg),
                subtitle = if (source.isEmpty()) stringResource(id = R.string.appearance_pick_first) else stringResource(id = R.string.appearance_use_bg_desc),
                checked = enabled,
                onCheckedChange = {
                    if (source.isEmpty() && it) {
                        Toast.makeText(context, context.getString(R.string.appearance_pick_first), Toast.LENGTH_SHORT).show()
                    } else {
                        ChatWallpaperStore.setEnabled(context, it)
                    }
                }
            )
            SimpleDivider()
        }

        item {
            SimpleRow(
                title = stringResource(id = R.string.appearance_pick_gallery),
                subtitle = stringResource(id = R.string.appearance_custom_img),
                icon = Icons.Default.Image
            ) {
                pickLauncher.launch("image/*")
            }
            SimpleDivider()
        }

        item {
            SimpleRow(
                title = stringResource(id = R.string.appearance_reset_bg),
                subtitle = stringResource(id = R.string.appearance_reset_bg_desc),
                icon = Icons.Default.DeleteSweep
            ) {
                ChatWallpaperStore.clear(context)
            }
            SimpleDivider()
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }
}