package com.shenselstudio.mesa.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import com.shenselstudio.mesa.data.MediaSaverPrefs
import com.shenselstudio.mesa.data.MediaSaverRule
import com.shenselstudio.mesa.data.VideoCallQuality
import com.shenselstudio.mesa.data.VideoCallQualityPrefs
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.StorageCategory
import com.shenselstudio.mesa.utils.StorageManager

@Composable
fun DataStorageContent() {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        VideoCallQualityPrefs.init(context)
    }

    val mobileSelection = MediaSaverPrefs.mobile.toLabels()
    val wifiSelection = MediaSaverPrefs.wifi.toLabels()
    val roamingSelection = MediaSaverPrefs.roaming.toLabels()

    val currentQuality = VideoCallQualityPrefs.current

    var showMobileDialog by remember { mutableStateOf(false) }
    var showWifiDialog by remember { mutableStateOf(false) }
    var showRoamingDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showStorageManager by remember { mutableStateOf(false) }

    var totalSize by remember { mutableStateOf(StorageManager.getTotalAppSize(context)) }
    var cacheSize by remember { mutableStateOf(StorageManager.dirSize(context.cacheDir)) }

    fun refresh() {
        totalSize = StorageManager.getTotalAppSize(context)
        cacheSize = StorageManager.dirSize(context.cacheDir)
    }

    if (showStorageManager) {
        StorageManagerScreen(
            onBackClick = {
                showStorageManager = false
                refresh()
            }
        )
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item { SectionHeader(stringResource(id = R.string.data_storage)) }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showStorageManager = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Storage,
                    contentDescription = null,
                    tint = MintGreen,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(id = R.string.data_mgmt), color = LightText, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        StorageManager.formatSize(totalSize),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 13.sp
                    )
                }
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = LightText.copy(alpha = 0.5f)
                )
            }
            SimpleDivider()
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showClearCacheConfirm = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CleaningServices,
                    contentDescription = null,
                    tint = MintGreen,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(id = R.string.data_clear_cache), color = LightText, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        StorageManager.formatSize(cacheSize),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 13.sp
                    )
                }
            }
            SimpleDivider()
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = MintGreen,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(id = R.string.data_app_settings), color = LightText, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        stringResource(id = R.string.data_app_settings_desc),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 13.sp
                    )
                }
                Icon(
                    Icons.Default.OpenInNew,
                    contentDescription = null,
                    tint = LightText.copy(alpha = 0.5f)
                )
            }
            SimpleDivider()
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            SectionHeader(stringResource(id = R.string.data_auto_download))
        }
        item {
            Text(
                text = stringResource(id = R.string.data_auto_desc),
                color = LightText.copy(alpha = 0.5f),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
        item {
            SimpleRow(
                stringResource(id = R.string.data_mobile),
                if (mobileSelection.isEmpty()) stringResource(id = R.string.data_none) else mobileSelection.joinToString(", ")
            ) { showMobileDialog = true }
            SimpleDivider()
        }
        item {
            SimpleRow(
                stringResource(id = R.string.data_wifi),
                if (wifiSelection.isEmpty()) stringResource(id = R.string.data_none) else wifiSelection.joinToString(", ")
            ) { showWifiDialog = true }
            SimpleDivider()
        }
        item {
            SimpleRow(
                stringResource(id = R.string.data_roaming),
                if (roamingSelection.isEmpty()) stringResource(id = R.string.data_none) else roamingSelection.joinToString(", ")
            ) { showRoamingDialog = true }
            SimpleDivider()
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            SectionHeader(stringResource(id = R.string.call_video_quality_title))
        }
        item {
            val qualityLabel = when (currentQuality) {
                VideoCallQuality.AUTO -> stringResource(id = R.string.call_video_quality_auto)
                VideoCallQuality.LOW_360P -> stringResource(id = R.string.call_video_quality_360p)
                VideoCallQuality.MEDIUM_720P -> stringResource(id = R.string.call_video_quality_720p)
                VideoCallQuality.MAX -> stringResource(id = R.string.call_video_quality_max)
            }
            SimpleRow(
                title = stringResource(id = R.string.call_video_quality_title),
                subtitle = qualityLabel
            ) { showQualityDialog = true }
            SimpleDivider()
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    if (showMobileDialog) {
        CheckboxDialog(
            title = stringResource(id = R.string.data_mobile),
            selected = mobileSelection,
            onDismiss = { showMobileDialog = false },
            onConfirm = {
                MediaSaverPrefs.updateMobile(MediaSaverRule.fromLabels(it))
                showMobileDialog = false
            }
        )
    }
    if (showWifiDialog) {
        CheckboxDialog(
            title = stringResource(id = R.string.data_wifi),
            selected = wifiSelection,
            onDismiss = { showWifiDialog = false },
            onConfirm = {
                MediaSaverPrefs.updateWifi(MediaSaverRule.fromLabels(it))
                showWifiDialog = false
            }
        )
    }
    if (showRoamingDialog) {
        CheckboxDialog(
            title = stringResource(id = R.string.data_roaming),
            selected = roamingSelection,
            onDismiss = { showRoamingDialog = false },
            onConfirm = {
                MediaSaverPrefs.updateRoaming(MediaSaverRule.fromLabels(it))
                showRoamingDialog = false
            }
        )
    }

    if (showQualityDialog) {
        VideoCallQualityDialog(
            selected = currentQuality,
            onDismiss = { showQualityDialog = false },
            onSelect = { quality ->
                VideoCallQualityPrefs.update(context, quality)
                showQualityDialog = false
            }
        )
    }

    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            title = { Text(stringResource(id = R.string.data_clear_cache_confirm), color = LightText, fontSize = 20.sp) },
            text = {
                Text(
                    stringResource(id = R.string.data_clear_cache_desc, StorageManager.formatSize(cacheSize)),
                    color = LightText,
                    fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    StorageManager.clearCache(context)
                    refresh()
                    showClearCacheConfirm = false
                }) {
                    Text(stringResource(id = R.string.data_clear_btn), color = MintGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }
}

@Composable
private fun VideoCallQualityDialog(
    selected: VideoCallQuality,
    onDismiss: () -> Unit,
    onSelect: (VideoCallQuality) -> Unit
) {
    val options = listOf(
        VideoCallQuality.AUTO to stringResource(id = R.string.call_video_quality_auto),
        VideoCallQuality.LOW_360P to stringResource(id = R.string.call_video_quality_360p),
        VideoCallQuality.MEDIUM_720P to stringResource(id = R.string.call_video_quality_720p),
        VideoCallQuality.MAX to stringResource(id = R.string.call_video_quality_max)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(id = R.string.call_video_quality_title), color = LightText, fontSize = 20.sp) },
        text = {
            Column {
                options.forEach { (quality, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(quality) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = quality == selected,
                            onClick = { onSelect(quality) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MintGreen,
                                unselectedColor = LightText.copy(alpha = 0.6f)
                            )
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(label, color = LightText, fontSize = 16.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.common_cancel), color = MintGreen)
            }
        },
        containerColor = SurfaceGray
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageManagerScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current

    var totalSize by remember { mutableStateOf(StorageManager.getTotalAppSize(context)) }
    var categories by remember { mutableStateOf(StorageManager.getReport(context)) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var pendingCategory by remember { mutableStateOf<StorageCategory?>(null) }

    fun refresh() {
        totalSize = StorageManager.getTotalAppSize(context)
        categories = StorageManager.getReport(context)
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(stringResource(id = R.string.data_storage), color = LightText) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        "Back",
                        tint = MintGreen
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        StorageManager.formatSize(totalSize),
                        color = MintGreen,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        stringResource(id = R.string.data_occupied),
                        color = LightText.copy(alpha = 0.6f),
                        fontSize = 14.sp
                    )
                }
            }

            item {
                val total = categories.sumOf { it.sizeBytes }.coerceAtLeast(1L)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .padding(horizontal = 16.dp)
                        .background(SurfaceGray, RoundedCornerShape(5.dp))
                ) {
                    categories.take(6).forEachIndexed { idx, cat ->
                        val fraction = cat.sizeBytes.toFloat() / total
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(fraction)
                                    .fillMaxHeight()
                                    .background(
                                        when (idx) {
                                            0 -> MintGreen
                                            1 -> Color(0xFF8E7CC3)
                                            2 -> Color(0xFFE57373)
                                            3 -> Color(0xFF66BB6A)
                                            4 -> Color(0xFF42A5F5)
                                            else -> Color(0xFF9575CD)
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
            item { SectionHeader(stringResource(id = R.string.data_by_category)) }

            items(categories) { cat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = cat.path != null) {
                            pendingCategory = cat
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cat.name, color = LightText, fontSize = 16.sp)
                    }
                    Text(
                        StorageManager.formatSize(cat.sizeBytes),
                        color = MintGreen,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (cat.path != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Default.ChevronRight,
                            null,
                            tint = LightText.copy(alpha = 0.5f)
                        )
                    }
                }
                SimpleDivider()
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showClearAllConfirm = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.DeleteSweep,
                        null,
                        tint = Color(0xFFE57373),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        stringResource(id = R.string.data_clear_all),
                        color = Color(0xFFE57373),
                        fontSize = 15.sp
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    if (pendingCategory != null) {
        val cat = pendingCategory!!
        AlertDialog(
            onDismissRequest = { pendingCategory = null },
            title = { Text(stringResource(id = R.string.data_clear_category_confirm), color = LightText, fontSize = 20.sp) },
            text = {
                Text(
                    stringResource(id = R.string.data_clear_category_desc, cat.name, StorageManager.formatSize(cat.sizeBytes)),
                    color = LightText, fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    StorageManager.clearCategory(cat)
                    pendingCategory = null
                    refresh()
                }) {
                    Text(stringResource(id = R.string.data_clear_btn), color = Color(0xFFE57373), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCategory = null }) {
                    Text(stringResource(id = R.string.common_cancel), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text(stringResource(id = R.string.data_clear_cache_confirm), color = LightText, fontSize = 20.sp) },
            text = {
                Text(
                    stringResource(id = R.string.data_clear_cache_desc, StorageManager.formatSize(StorageManager.dirSize(context.cacheDir))),
                    color = LightText, fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    StorageManager.clearCache(context)
                    showClearAllConfirm = false
                    refresh()
                }) {
                    Text(stringResource(id = R.string.data_clear_btn), color = Color(0xFFE57373), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllConfirm = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }
}

@Composable
fun CheckboxDialog(
    title: String,
    selected: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val mediaTypes = listOf("Фото", "Аудио", "Видео", "Документы")
    var localSelected by remember { mutableStateOf(selected) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = LightText, fontSize = 20.sp) },
        text = {
            Column {
                mediaTypes.forEach { type ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                localSelected = if (localSelected.contains(type))
                                    localSelected - type else localSelected + type
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = localSelected.contains(type),
                            onCheckedChange = { checked ->
                                localSelected = if (checked) localSelected + type else localSelected - type
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MintGreen,
                                checkmarkColor = DarkText,
                                uncheckedColor = LightText.copy(alpha = 0.6f)
                            )
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(type, color = LightText, fontSize = 16.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(localSelected) }) {
                Text(stringResource(id = R.string.common_ok), color = MintGreen)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.common_cancel), color = MintGreen)
            }
        },
        containerColor = SurfaceGray
    )
}
