package com.shenselstudio.mesa.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.PhoneCountry
import com.shenselstudio.mesa.ui.theme.LightText
import com.shenselstudio.mesa.ui.theme.MintGreen
import com.shenselstudio.mesa.ui.theme.SurfaceGray
import java.util.Locale

@Composable
fun PhoneInputField(
    selectedCountry: PhoneCountry,
    onCountryChange: (PhoneCountry) -> Unit,
    localNumber: String,
    onLocalNumberChange: (String) -> Unit,
    enabled: Boolean = true,
    label: String = stringResource(id = R.string.auth_phone_number)
) {
    var showPicker by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Кнопка выбора страны (флаг + код)
        Surface(
            modifier = Modifier
                .width(130.dp)
                .height(56.dp)
                .clickable(enabled = enabled) { showPicker = true },
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            border = BorderStroke(
                1.dp,
                if (enabled) LightText.copy(alpha = 0.4f) else LightText.copy(alpha = 0.2f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedCountry.flag,
                    fontSize = 20.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "+${selectedCountry.dialCode}",
                    color = if (enabled) LightText else LightText.copy(alpha = 0.5f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = "Country",
                    tint = if (enabled) LightText.copy(alpha = 0.7f) else LightText.copy(alpha = 0.3f)
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Поле для оставшейся части номера
        OutlinedTextField(
            value = localNumber,
            onValueChange = { input ->
                val digits = input.filter { it.isDigit() }.take(15)
                onLocalNumberChange(digits)
            },
            enabled = enabled,
            label = { Text(label, color = LightText) },
            placeholder = { Text(stringResource(id = R.string.phone_hint), color = LightText.copy(alpha = 0.4f)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MintGreen,
                unfocusedBorderColor = LightText.copy(alpha = 0.4f),
                focusedTextColor = LightText,
                unfocusedTextColor = LightText,
                disabledTextColor = LightText.copy(alpha = 0.5f),
                disabledBorderColor = LightText.copy(alpha = 0.2f),
                cursorColor = MintGreen,
                focusedLabelColor = MintGreen,
                unfocusedLabelColor = LightText.copy(alpha = 0.7f)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        )
    }

    if (showPicker) {
        CountryPickerDialog(
            selected = selectedCountry,
            onSelect = {
                onCountryChange(it)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun CountryPickerDialog(
    selected: PhoneCountry,
    onSelect: (PhoneCountry) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val currentLocale = Locale.getDefault()

    val filtered = remember(query, currentLocale) {
        val list = if (query.isBlank()) {
            PhoneCountry.all
        } else {
            PhoneCountry.all.filter {
                it.name.contains(query, ignoreCase = true) ||
                it.dialCode.contains(query) ||
                it.iso.contains(query, ignoreCase = true)
            }
        }
        list.sortedBy { it.name }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(id = R.string.select_country), color = LightText, fontSize = 18.sp) },
        text = {
            Column(modifier = Modifier.heightIn(max = 400.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(id = R.string.search), color = LightText.copy(alpha = 0.4f)) },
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
                Spacer(modifier = Modifier.height(12.dp))
                Box(modifier = Modifier.weight(1f, fill = false)) {
                    LazyColumn {
                        items(filtered, key = { it.iso }) { country ->
                            val isSelected = country.iso == selected.iso
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(country) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    country.flag,
                                    fontSize = 22.sp,
                                    modifier = Modifier.width(36.dp)
                                )
                                Text(
                                    country.name,
                                    color = if (isSelected) MintGreen else LightText,
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "+${country.dialCode}",
                                    color = if (isSelected) MintGreen else LightText.copy(alpha = 0.7f),
                                    fontSize = 14.sp
                                )
                            }
                            HorizontalDivider(color = LightText.copy(alpha = 0.1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.close), color = MintGreen, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceGray
    )
}