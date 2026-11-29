package com.shenselstudio.mesa.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDetailScreen(
    title: String,
    onBackClick: () -> Unit,
    onLogout: () -> Unit = {},
    onShareAccount: () -> Unit = {}
) {
    if (title == "Списки") {
        ListsScreenHost(onBackClick = onBackClick)
        return
    }
    if (title == "Помощь и отзывы") {
        HelpScreenHost(onBackClick = onBackClick)
        return
    }
    if (title == "Внешний вид") {
        AppearanceScreenHost(onBackClick = onBackClick)
        return
    }

    val displayTitle = when (title) {
        "Аккаунт" -> stringResource(id = R.string.settings_account)
        "Конфиденциальность" -> stringResource(id = R.string.settings_privacy)
        "Уведомления" -> stringResource(id = R.string.settings_notifications)
        "Данные и хранилище" -> stringResource(id = R.string.settings_data)
        else -> title
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(displayTitle, color = LightText) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MintGreen
                    )
                }
            },
            actions = {},
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        when (title) {
            "Аккаунт" -> AccountContent(
                onLogout = onLogout,
                onShareAccount = onShareAccount
            )
            "Конфиденциальность" -> PrivacyContent()
            "Уведомления" -> NotificationsContent()
            "Данные и хранилище" -> DataStorageContent()
            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Раздел \"$title\" в разработке", color = MintGreen, fontSize = 18.sp)
                }
            }
        }
    }
}

data class AccountItem(@StringRes val titleRes: Int, val icon: ImageVector)

@Composable
fun AccountContent(
    onLogout: () -> Unit,
    onShareAccount: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var firstName by remember { mutableStateOf(SessionManager.getFirstName(context).orEmpty()) }
    var lastName by remember { mutableStateOf(SessionManager.getLastName(context).orEmpty()) }
    var phone by remember { mutableStateOf(SessionManager.getPhone(context).orEmpty()) }
    var email by remember { mutableStateOf(SessionManager.getEmail(context).orEmpty()) }

    var showEmailDialog by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showPhoneDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val userId = SessionManager.getUserId(context)
        val token = SessionManager.getToken(context)
        if (userId > 0 && !token.isNullOrEmpty()) {
            val result = ApiClient.getUserInfo(userId, token)
            if (result.success && result.data != null) {
                val user = result.data.optJSONObject("user")
                if (user != null) {
                    firstName = user.optString("first_name").ifEmpty { firstName }
                    lastName = user.optString("last_name").ifEmpty { lastName }
                    phone = user.optString("phone").ifEmpty { phone }
                    email = user.optString("email")
                    SessionManager.saveSession(
                        context = context,
                        userId = userId,
                        username = user.optString("username"),
                        firstName = firstName,
                        lastName = lastName,
                        phone = phone,
                        token = token,
                        email = email
                    )
                }
            }
        }
    }

    val items = listOf(
        AccountItem(R.string.acc_share, Icons.Default.QrCode),
        AccountItem(R.string.acc_email, Icons.Default.Email),
        AccountItem(R.string.acc_name, Icons.Default.Person),
        AccountItem(R.string.acc_phone, Icons.Default.Phone),
        AccountItem(R.string.acc_delete, Icons.Default.Delete)
    )

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(items) { item ->
            SimpleRow(title = stringResource(id = item.titleRes), icon = item.icon) {
                when (item.titleRes) {
                    R.string.acc_share -> onShareAccount()
                    R.string.acc_email -> showEmailDialog = true
                    R.string.acc_name -> showNameDialog = true
                    R.string.acc_phone -> showPhoneDialog = true
                    R.string.acc_delete -> showDeleteDialog = true
                }
            }
            SimpleDivider()
        }

        item {
            Spacer(modifier = Modifier.height(32.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showLogoutDialog = true }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = stringResource(id = R.string.acc_logout),
                    tint = Color(0xFFE57373),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = stringResource(id = R.string.acc_logout),
                    color = Color(0xFFE57373),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            SimpleDivider()
            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    // ============ EMAIL ============
    if (showEmailDialog) {
        var inputEmail by remember { mutableStateOf(email) }
        var isSaving by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isSaving) showEmailDialog = false },
            title = { Text(stringResource(id = R.string.acc_email), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    Text(
                        "Email нужен как дополнительный способ защиты и восстановления аккаунта. Указывать его необязательно.",
                        color = LightText.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = inputEmail,
                        onValueChange = { inputEmail = it; error = null },
                        label = { Text(stringResource(id = R.string.acc_email), color = LightText) },
                        placeholder = { Text("example@mail.ru", color = LightText.copy(alpha = 0.4f)) },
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
                    enabled = !isSaving,
                    onClick = {
                        val userId = SessionManager.getUserId(context)
                        val token = SessionManager.getToken(context)
                        if (token.isNullOrEmpty()) {
                            error = context.getString(R.string.session_expired)
                            return@TextButton
                        }
                        isSaving = true
                        scope.launch {
                            val result = ApiClient.updateEmail(userId, token, inputEmail.trim())
                            isSaving = false
                            if (result.success) {
                                email = inputEmail.trim()
                                SessionManager.updateEmail(context, email)
                                showEmailDialog = false
                            } else {
                                error = result.message ?: context.getString(R.string.error_occurred)
                            }
                        }
                    }
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp))
                    } else {
                        Text(stringResource(id = R.string.btn_save), color = MintGreen, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { showEmailDialog = false }
                ) {
                    Text(stringResource(id = R.string.btn_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }

    // ============ ИМЯ И ФАМИЛИЯ ============
    if (showNameDialog) {
        var inputFirstName by remember { mutableStateOf(firstName) }
        var inputLastName by remember { mutableStateOf(lastName) }
        var isSaving by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isSaving) showNameDialog = false },
            title = { Text(stringResource(id = R.string.acc_name), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    Text(
                        "Эти данные видят другие пользователи MESA.",
                        color = LightText.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = inputFirstName,
                        onValueChange = { inputFirstName = it; error = null },
                        label = { Text(stringResource(id = R.string.auth_first_name), color = LightText) },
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
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = inputLastName,
                        onValueChange = { inputLastName = it; error = null },
                        label = { Text(stringResource(id = R.string.auth_last_name), color = LightText) },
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
                    enabled = !isSaving && inputFirstName.isNotBlank(),
                    onClick = {
                        val userId = SessionManager.getUserId(context)
                        val token = SessionManager.getToken(context)
                        if (token.isNullOrEmpty()) {
                            error = context.getString(R.string.session_expired)
                            return@TextButton
                        }
                        isSaving = true
                        scope.launch {
                            val result = ApiClient.updateName(
                                userId, token,
                                inputFirstName.trim(),
                                inputLastName.trim()
                            )
                            isSaving = false
                            if (result.success) {
                                firstName = inputFirstName.trim()
                                lastName = inputLastName.trim()
                                SessionManager.updateName(context, firstName, lastName)
                                showNameDialog = false
                            } else {
                                error = result.message ?: context.getString(R.string.error_occurred)
                            }
                        }
                    }
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp))
                    } else {
                        Text(stringResource(id = R.string.btn_save), color = MintGreen, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { showNameDialog = false }
                ) {
                    Text(stringResource(id = R.string.btn_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }

    // ============ ТЕЛЕФОН ============
    if (showPhoneDialog) {
        AlertDialog(
            onDismissRequest = { showPhoneDialog = false },
            title = { Text(stringResource(id = R.string.auth_phone_number), color = LightText, fontSize = 20.sp) },
            text = {
                Column {
                    Text(
                        "Ваш номер используется для входа в MESA. Для изменения обратитесь в поддержку.",
                        color = LightText.copy(alpha = 0.7f),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        color = PurpleBackground,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = phone.ifEmpty { "—" },
                            color = LightText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPhoneDialog = false }) {
                    Text(stringResource(id = R.string.btn_ok), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    // ============ УДАЛЕНИЕ ============
    if (showDeleteDialog) {
        var isDeleting by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteDialog = false },
            title = {
                Text(stringResource(id = R.string.acc_delete), color = Color(0xFFE57373), fontSize = 20.sp)
            },
            text = {
                Column {
                    Text(
                        "Вы действительно хотите удалить аккаунт? Все ваши данные и чаты будут утеряны.",
                        color = LightText,
                        fontSize = 15.sp
                    )
                    if (error != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(error!!, color = Color(0xFFE57373), fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = {
                        val userId = SessionManager.getUserId(context)
                        val token = SessionManager.getToken(context)
                        if (token.isNullOrEmpty()) {
                            error = context.getString(R.string.session_expired)
                            return@TextButton
                        }
                        isDeleting = true
                        scope.launch {
                            val result = ApiClient.deleteAccount(userId, token)
                            isDeleting = false
                            if (result.success) {
                                showDeleteDialog = false
                                onLogout()
                            } else {
                                error = result.message ?: context.getString(R.string.error_occurred)
                            }
                        }
                    }
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(color = Color(0xFFE57373), modifier = Modifier.size(20.dp))
                    } else {
                        Text(stringResource(id = R.string.btn_delete), color = Color(0xFFE57373), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = { showDeleteDialog = false }
                ) {
                    Text(stringResource(id = R.string.btn_cancel), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }

    // ============ ВЫХОД ============
    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text(stringResource(id = R.string.acc_logout), color = LightText, fontSize = 20.sp) },
            text = {
                Text(
                    stringResource(id = R.string.acc_logout_confirm),
                    color = LightText.copy(alpha = 0.8f),
                    fontSize = 15.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogout()
                }) {
                    Text(stringResource(id = R.string.acc_logout_btn), color = Color(0xFFE57373), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text(stringResource(id = R.string.btn_cancel), color = MintGreen)
                }
            },
            containerColor = SurfaceGray
        )
    }
}

// ==================== ОБЩИЕ КОМПОНЕНТЫ ====================

@Composable
fun SimpleDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 56.dp)
            .height(1.dp)
            .background(LightText.copy(alpha = 0.08f))
    )
}

@Composable
fun SimpleRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MintGreen,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = LightText, fontSize = 16.sp)
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, color = LightText.copy(alpha = 0.5f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = LightText, fontSize = 16.sp)
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, color = LightText.copy(alpha = 0.5f), fontSize = 13.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MintGreen,
                checkedTrackColor = MintGreen.copy(alpha = 0.5f)
            )
        )
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        color = MintGreen,
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}