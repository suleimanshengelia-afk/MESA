package com.shenselstudio.mesa.ui.screens

import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsItem(
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBackClick: () -> Unit, onItemClick: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var firstName by remember { mutableStateOf(SessionManager.getFirstName(context).orEmpty()) }
    var lastName by remember { mutableStateOf(SessionManager.getLastName(context).orEmpty()) }
    var avatarUrl by remember { mutableStateOf(SessionManager.getAvatar(context).orEmpty()) }
    var isUploading by remember { mutableStateOf(false) }

    val fullName = "$firstName $lastName".trim().ifEmpty { stringResource(id = R.string.settings_user_fallback) }
    val phone = SessionManager.getPhone(context).orEmpty().ifEmpty { "@unknown" }

    val appVersion = remember { getAppVersion(context) }

    LaunchedEffect(Unit) {
        val userId = SessionManager.getUserId(context)
        val token = SessionManager.getToken(context).orEmpty()
        if (userId > 0 && token.isNotEmpty()) {
            val result = ApiClient.getUserInfo(userId, token)
            if (result.success && result.data != null) {
                val user = result.data.optJSONObject("user")
                if (user != null) {
                    firstName = user.optString("first_name").ifEmpty { firstName }
                    lastName = user.optString("last_name").ifEmpty { lastName }
                    avatarUrl = user.optString("avatar_url").ifEmpty { avatarUrl }
                    SessionManager.updateAvatar(context, avatarUrl)
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult

        scope.launch {
            isUploading = true
            try {
                val base64 = withContext(Dispatchers.IO) {
                    try {
                        val input = context.contentResolver.openInputStream(uri)
                        val bytes = input?.readBytes()
                        input?.close()
                        if (bytes == null || bytes.isEmpty()) return@withContext ""
                        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                        "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                    } catch (_: Exception) {
                        ""
                    }
                }
                if (base64.isEmpty()) {
                    Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                    isUploading = false
                    return@launch
                }

                val userId = SessionManager.getUserId(context)
                val token = SessionManager.getToken(context).orEmpty()
                val result = ApiClient.uploadAvatar(userId, token, base64)
                if (result.success && result.data != null) {
                    val newUrl = result.data.optString("avatar_url")
                    if (newUrl.isNotEmpty()) {
                        avatarUrl = newUrl
                        SessionManager.updateAvatar(context, newUrl)
                        Toast.makeText(context, "Profile photo updated", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, result.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
            }
            isUploading = false
        }
    }

    val settingsItems = listOf(
        SettingsItem(R.string.settings_account, R.string.settings_account_desc, Icons.Default.Person),
        SettingsItem(R.string.settings_privacy, R.string.settings_privacy_desc, Icons.Default.Lock),
        SettingsItem(R.string.settings_lists, R.string.settings_lists_desc, Icons.Default.List),
        SettingsItem(R.string.settings_appearance, R.string.settings_appearance_desc, Icons.Default.Palette),
        SettingsItem(R.string.settings_notifications, R.string.settings_notifications_desc, Icons.Default.Notifications),
        SettingsItem(R.string.settings_data, R.string.settings_data_desc, Icons.Default.Storage),
        SettingsItem(R.string.settings_help, R.string.settings_help_desc, Icons.AutoMirrored.Filled.Help)
    )

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(stringResource(id = R.string.settings_title), color = LightText) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MintGreen
                    )
                }
            },
            actions = {
                IconButton(onClick = {}) {
                    Icon(Icons.Default.Search, "Search", tint = LightText)
                }
                IconButton(onClick = {}) {
                    Icon(Icons.Default.Edit, "Edit", tint = LightText)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        LazyColumn(modifier = Modifier.weight(1f)) {
            // ============ Профиль с плюсиком ============
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        AvatarImage(
                            url = avatarUrl.takeIf { it.isNotEmpty() },
                            name = fullName,
                            size = 88.dp,
                            showPlusBadge = !isUploading,
                            onPlusClick = {
                                if (!isUploading) {
                                    imagePicker.launch("image/*")
                                }
                            }
                        )
                        if (isUploading) {
                            CircularProgressIndicator(
                                color = MintGreen,
                                modifier = Modifier.size(88.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            fullName,
                            color = LightText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            phone,
                            color = LightText.copy(alpha = 0.6f),
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // ============ Пункты ============
            items(settingsItems.size) { index ->
                val item = settingsItems[index]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { 
                            // Передаем оригинальное название на русском для роутинга
                            val routeName = when(item.titleRes) {
                                R.string.settings_account -> "Аккаунт"
                                R.string.settings_privacy -> "Конфиденциальность"
                                R.string.settings_lists -> "Списки"
                                R.string.settings_appearance -> "Внешний вид"
                                R.string.settings_notifications -> "Уведомления"
                                R.string.settings_data -> "Данные и хранилище"
                                R.string.settings_help -> "Помощь и отзывы"
                                else -> ""
                            }
                            onItemClick(routeName) 
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = stringResource(id = item.titleRes),
                        tint = MintGreen,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(id = item.titleRes), color = LightText, fontSize = 16.sp)
                        Text(
                            stringResource(id = item.subtitleRes),
                            color = LightText.copy(alpha = 0.5f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // ============ Версия ============
            item {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = stringResource(id = R.string.settings_version, appVersion),
                    color = LightText.copy(alpha = 0.4f),
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}