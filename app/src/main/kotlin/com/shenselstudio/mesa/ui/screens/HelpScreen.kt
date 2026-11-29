package com.shenselstudio.mesa.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.launch

const val TERMS_URL = "https://shensel.com/terms_use_mesa/"
const val PERSONAL_DATA_URL = "https://shensel.com/personal_data_mesa/"
const val PRIVACY_URL = "https://shensel.com/confidence_mesa/"

fun openUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {}
}

fun getAppVersion(context: Context): String {
    try {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val v = info.versionName
        if (!v.isNullOrEmpty()) return v
    } catch (_: Throwable) {}
    return "1.0.0"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreenHost(onBackClick: () -> Unit) {
    val context = LocalContext.current
    var subScreen by remember { mutableStateOf<String?>(null) }

    BackHandler {
        if (subScreen != null) subScreen = null
        else onBackClick()
    }

    val currentTitle = when (subScreen) {
        "Справочный центр" -> stringResource(id = R.string.help_center)
        "О приложении" -> stringResource(id = R.string.help_about)
        else -> stringResource(id = R.string.help_title)
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(currentTitle, color = LightText) },
            navigationIcon = {
                IconButton(onClick = {
                    if (subScreen != null) subScreen = null
                    else onBackClick()
                }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MintGreen
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        when (subScreen) {
            null -> HelpMainList(
                onOpenPrivacy = { openUrl(context, PRIVACY_URL) },
                onOpenAbout = { subScreen = "О приложении" },
                onOpenSupport = { subScreen = "Справочный центр" }
            )
            "Справочный центр" -> SupportCenterContent()
            "О приложении" -> AboutAppContent()
        }
    }
}

@Composable
private fun HelpMainList(
    onOpenPrivacy: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSupport: () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            SimpleRow(stringResource(id = R.string.help_center), stringResource(id = R.string.help_center_desc), Icons.AutoMirrored.Filled.Help) {
                onOpenSupport()
            }
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.help_terms), null, Icons.Default.Description) {
                onOpenPrivacy()
            }
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.help_report), null, Icons.Default.ReportProblem) {}
            SimpleDivider()
        }
        item {
            SimpleRow(stringResource(id = R.string.help_about), null, Icons.Default.Info) {
                onOpenAbout()
            }
            SimpleDivider()
        }
    }
}

private data class FaqItem(val q: String, val a: String)

@Composable
private fun SupportCenterContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()

    var expandedFaq by remember { mutableStateOf<Set<Int>>(emptySet()) }

    var contact by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var sentOnce by remember { mutableStateOf(false) }

    val faq = remember {
        listOf(
            FaqItem(
                context.getString(R.string.help_faq), // Предполагается, что вы добавите реальные вопросы
                context.getString(R.string.help_feedback_desc)
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PurpleBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        SectionHeader(stringResource(id = R.string.help_faq))

        faq.forEachIndexed { idx, item ->
            val opened = idx in expandedFaq
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceGray, RoundedCornerShape(12.dp))
                    .clickable {
                        expandedFaq = if (opened) expandedFaq - idx else expandedFaq + idx
                    }
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.q,
                        color = LightText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (opened) "−" else "+",
                        color = MintGreen,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (opened) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(item.a, color = LightText.copy(alpha = 0.7f), fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))
        SectionHeader(stringResource(id = R.string.help_feedback))

        Text(
            stringResource(id = R.string.help_feedback_desc),
            color = LightText.copy(alpha = 0.7f),
            fontSize = 14.sp,
            lineHeight = 20.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = contact,
            onValueChange = { contact = it },
            label = { Text(stringResource(id = R.string.help_contact_hint), color = LightText) },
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
            value = message,
            onValueChange = { message = it },
            label = { Text(stringResource(id = R.string.help_message_hint), color = LightText) },
            placeholder = { Text(stringResource(id = R.string.help_message_placeholder), color = LightText.copy(alpha = 0.4f)) },
            minLines = 5,
            maxLines = 10,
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

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                if (message.isBlank()) {
                    Toast.makeText(context, context.getString(R.string.help_empty_msg), Toast.LENGTH_SHORT).show()
                    return@Button
                }
                if (userId <= 0 || token.isEmpty()) {
                    Toast.makeText(context, context.getString(R.string.help_session_err), Toast.LENGTH_SHORT).show()
                    return@Button
                }
                isSending = true
                scope.launch {
                    val res = ApiClient.submitFeedback(
                        userId = userId,
                        token = token,
                        text = message.trim(),
                        contact = contact.trim(),
                        appVersion = getAppVersion(context),
                        platform = "android"
                    )
                    isSending = false
                    if (res.success) {
                        sentOnce = true
                        contact = ""
                        message = ""
                        Toast.makeText(context, "Спасибо! Отзыв отправлен.", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, res.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            enabled = message.isNotBlank() && !isSending,
            colors = ButtonDefaults.buttonColors(
                containerColor = MintGreen,
                contentColor = DarkText,
                disabledContainerColor = MintGreen.copy(alpha = 0.3f),
                disabledContentColor = DarkText.copy(alpha = 0.5f)
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            if (isSending) {
                CircularProgressIndicator(color = DarkText, modifier = Modifier.size(22.dp))
            } else {
                Icon(Icons.AutoMirrored.Filled.Send, null, tint = DarkText, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(stringResource(id = R.string.help_send_btn), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (sentOnce) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                stringResource(id = R.string.help_thanks),
                color = MintGreen,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SectionHeader(stringResource(id = R.string.help_contact_direct))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceGray, RoundedCornerShape(12.dp))
                .clickable {
                    try {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:support@shensel.com")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
                    }
                }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Email, null, tint = MintGreen, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(id = R.string.help_support_email), color = LightText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("support@shensel.com", color = LightText.copy(alpha = 0.6f), fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }
}

@Composable
private fun AboutAppContent() {
    val context = LocalContext.current
    val version = remember { getAppVersion(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PurpleBackground)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .size(120.dp)
                .background(MintGreen.copy(alpha = 0.2f), shape = RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = "Logo",
                modifier = Modifier.size(96.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text("MESA", color = MintGreen, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(stringResource(id = R.string.help_version, version), color = LightText.copy(alpha = 0.6f), fontSize = 14.sp)

        Spacer(modifier = Modifier.height(32.dp))

        Surface(
            color = SurfaceGray,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                // ИСПОЛЬЗУЕМ НОВЫЕ СТРОКИ (about_*)
                LegalRow(
                    icon = Icons.Default.Description,
                    title = stringResource(id = R.string.about_terms)
                ) { openUrl(context, TERMS_URL) }
                SimpleDivider()
                LegalRow(
                    icon = Icons.Default.Security,
                    title = stringResource(id = R.string.about_pd)
                ) { openUrl(context, PERSONAL_DATA_URL) }
                SimpleDivider()
                LegalRow(
                    icon = Icons.Default.PrivacyTip,
                    title = stringResource(id = R.string.about_privacy)
                ) { openUrl(context, PRIVACY_URL) }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = stringResource(id = R.string.help_developed),
            color = LightText.copy(alpha = 0.7f),
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun LegalRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, title, tint = MintGreen, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(title, color = LightText, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Icon(Icons.Default.Policy, null, tint = LightText.copy(alpha = 0.4f), modifier = Modifier.size(18.dp))
    }
}