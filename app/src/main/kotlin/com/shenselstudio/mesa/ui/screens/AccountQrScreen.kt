package com.shenselstudio.mesa.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.QrCodeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountQrScreen(onBackClick: () -> Unit) {
    BackHandler { onBackClick() }

    val context = LocalContext.current

    val firstName = SessionManager.getFirstName(context).orEmpty()
    val lastName = SessionManager.getLastName(context).orEmpty()
    val phone = SessionManager.getPhone(context).orEmpty()
    val email = SessionManager.getEmail(context).orEmpty()

    // Генерируем QR один раз при открытии экрана
    val qrBitmap = remember {
        val content = QrCodeUtils.buildUserQr(firstName, lastName, phone, email)
        QrCodeUtils.generateQr(content, 768)
    }

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(stringResource(id = R.string.qr_my_code), color = LightText) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(id = R.string.common_back),
                        tint = MintGreen
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(id = R.string.qr_show_to_add),
                color = LightText.copy(alpha = 0.75f),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // QR-код на белой подложке с тенью
            Surface(
                color = androidx.compose.ui.graphics.Color.White,
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 10.dp,
                modifier = Modifier.size(280.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = stringResource(id = R.string.qr_code_desc),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                        )
                    } else {
                        Text(
                            stringResource(id = R.string.qr_failed),
                            color = DarkText,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Карточка с данными — используем ElevatedSurface
            Surface(
                color = ElevatedSurface,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    if (firstName.isNotEmpty() || lastName.isNotEmpty()) {
                        InfoRow(
                            stringResource(id = R.string.qr_name),
                            listOf(firstName, lastName)
                                .filter { it.isNotEmpty() }
                                .joinToString(" ")
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                    if (phone.isNotEmpty()) {
                        InfoRow(stringResource(id = R.string.qr_phone), phone)
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                    if (email.isNotEmpty()) {
                        InfoRow(stringResource(id = R.string.qr_email), email)
                    } else {
                        InfoRow(stringResource(id = R.string.qr_email), stringResource(id = R.string.qr_not_specified))
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = MintGreen,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 20.sp,
            modifier = Modifier.width(90.dp)
        )
        Text(
            text = value,
            color = LightText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 20.sp,
            modifier = Modifier.weight(1f)
        )
    }
}