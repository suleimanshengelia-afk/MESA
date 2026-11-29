package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ListsStorage
import com.shenselstudio.mesa.ui.theme.*

@Composable
fun ListPickerDialog(
    itemId: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activeLists = ListsStorage.activeLists().filter { !it.isPreset }

    var selected by remember {
        mutableStateOf(
            activeLists.filter { it.itemIds.contains(itemId) }.map { it.id }.toSet()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(id = R.string.lists_add_to), color = LightText, fontSize = 20.sp) },
        text = {
            if (activeLists.isEmpty()) {
                Text(
                    stringResource(id = R.string.lists_no_custom),
                    color = LightText.copy(alpha = 0.7f),
                    fontSize = 14.sp
                )
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    activeLists.forEach { list ->
                        val isChecked = selected.contains(list.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (isChecked) selected - list.id
                                               else selected + list.id
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + list.id
                                               else selected - list.id
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MintGreen,
                                    checkmarkColor = DarkText,
                                    uncheckedColor = LightText.copy(alpha = 0.6f)
                                )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(list.name, color = LightText, fontSize = 15.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeLists.isNotEmpty()) {
                TextButton(onClick = {
                    activeLists.forEach { list ->
                        val has = list.itemIds.contains(itemId)
                        val want = selected.contains(list.id)
                        if (want && !has) {
                            ListsStorage.addItemToList(context, list.id, itemId)
                        } else if (!want && has) {
                            ListsStorage.removeItemFromList(context, list.id, itemId)
                        }
                    }
                    onDismiss()
                }) {
                    Text(stringResource(id = R.string.common_save), color = MintGreen, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.common_cancel), color = LightText.copy(alpha = 0.7f))
            }
        },
        containerColor = SurfaceGray,
        shape = RoundedCornerShape(16.dp)
    )
}