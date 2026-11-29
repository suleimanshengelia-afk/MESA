package com.shenselstudio.mesa.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ListsStorage
import com.shenselstudio.mesa.data.UserList
import com.shenselstudio.mesa.ui.theme.*

@Composable
fun ListsScreenHost(onBackClick: () -> Unit) {
    var openedListId by remember { mutableStateOf<String?>(null) }

    val openedList = openedListId?.let { ListsStorage.getList(it) }

    if (openedList != null && openedList.isActive) {
        ListDetailScreen(
            list = openedList,
            onBackClick = { openedListId = null }
        )
        return
    }

    MainListsScreen(
        onBackClick = onBackClick,
        onOpenList = { id -> openedListId = id }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainListsScreen(
    onBackClick: () -> Unit,
    onOpenList: (String) -> Unit
) {
    val context = LocalContext.current

    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val activeLists = ListsStorage.activeLists()
    val disabledPresets = ListsStorage.disabledPresets()

    BackHandler { onBackClick() }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = {
                Text(
                    if (selectionMode) stringResource(id = R.string.lists_select_lists) else stringResource(id = R.string.lists_title),
                    color = LightText
                )
            },
            navigationIcon = {
                IconButton(onClick = {
                    if (selectionMode) {
                        selectionMode = false
                        selectedIds = emptySet()
                    } else {
                        onBackClick()
                    }
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(id = R.string.common_back),
                        tint = MintGreen
                    )
                }
            },
            actions = {
                if (selectionMode) {
                    IconButton(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            ListsStorage.deleteLists(context, selectedIds)
                            selectionMode = false
                            selectedIds = emptySet()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(id = R.string.common_delete),
                            tint = if (selectedIds.isNotEmpty()) Color(0xFFE57373)
                            else LightText.copy(alpha = 0.3f)
                        )
                    }
                    IconButton(onClick = {
                        selectionMode = false
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Default.Close, stringResource(id = R.string.common_cancel), tint = LightText)
                    }
                } else {
                    IconButton(onClick = { selectionMode = true }) {
                        Icon(Icons.Default.Edit, stringResource(id = R.string.lists_edit), tint = LightText)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ListIconBubble(Icons.Default.Favorite)
                    Spacer(modifier = Modifier.width((-12).dp))
                    ListIconBubble(Icons.Default.Work)
                    Spacer(modifier = Modifier.width((-12).dp))
                    ListIconBubble(Icons.Default.Add)
                }
            }

            item {
                Text(
                    text = stringResource(id = R.string.lists_list_filter_desc),
                    color = LightText.copy(alpha = 0.7f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp)
                )
            }

            item {
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintGreen.copy(alpha = 0.2f),
                        contentColor = MintGreen
                    ),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .height(56.dp)
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(id = R.string.lists_create_custom), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }

            item { SectionHeader(stringResource(id = R.string.lists_your_lists)) }

            items(activeLists, key = { it.id }) { list ->
                ListRow(
                    list = list,
                    selectionMode = selectionMode,
                    isSelected = selectedIds.contains(list.id),
                    onClick = {
                        if (selectionMode) {
                            selectedIds = if (selectedIds.contains(list.id))
                                selectedIds - list.id else selectedIds + list.id
                        } else {
                            onOpenList(list.id)
                        }
                    }
                )
                SimpleDivider()
            }

            if (disabledPresets.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    SectionHeader(stringResource(id = R.string.lists_available_presets))
                }
                item {
                    Text(
                        text = stringResource(id = R.string.lists_preset_desc),
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                items(disabledPresets, key = { "disabled_${it.id}" }) { list ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { ListsStorage.restorePreset(context, list.id) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(id = R.string.lists_add_to),
                            tint = MintGreen,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(list.name, color = LightText, fontSize = 16.sp)
                            Text(
                                stringResource(id = R.string.lists_click_to_restore),
                                color = LightText.copy(alpha = 0.5f),
                                fontSize = 12.sp
                            )
                        }
                    }
                    SimpleDivider()
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }
    }

    // Диалог создания списка
    if (showCreateDialog) {
        var nameInput by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(id = R.string.lists_new_list), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    Text(
                        stringResource(id = R.string.lists_enter_name_desc),
                        color = LightText.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it; error = null },
                        label = { Text(stringResource(id = R.string.lists_name), color = LightText) },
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
                    if (error != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(error!!, color = Color(0xFFE57373), fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nameInput.isNotBlank(),
                    onClick = {
                        val trimmed = nameInput.trim()
                        if (trimmed.length < 2) {
                            error = context.getString(R.string.lists_too_short)
                            return@TextButton
                        }
                        ListsStorage.addCustomList(context, trimmed)
                        showCreateDialog = false
                    }
                ) {
                    Text(stringResource(id = R.string.lists_create_btn), color = MintGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }
}

@Composable
private fun ListRow(
    list: UserList,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onClick() },
                colors = CheckboxDefaults.colors(
                    checkedColor = MintGreen,
                    checkmarkColor = DarkText,
                    uncheckedColor = LightText.copy(alpha = 0.6f)
                )
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(list.name, color = LightText, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (list.isPreset) {
                Text(stringResource(id = R.string.lists_preset), color = LightText.copy(alpha = 0.5f), fontSize = 12.sp)
            } else {
                Text(
                    if (list.itemIds.isEmpty()) stringResource(id = R.string.lists_empty_subtitle)
                    else stringResource(id = R.string.lists_items_count, list.itemIds.size),
                    color = LightText.copy(alpha = 0.5f),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun ListIconBubble(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(MintGreen.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MintGreen,
            modifier = Modifier.size(32.dp)
        )
    }
}