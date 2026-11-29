package com.shenselstudio.mesa.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.auth.api.phone.SmsRetrieverClient
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ApiClient
import com.shenselstudio.mesa.data.PhoneCountry
import com.shenselstudio.mesa.data.SessionManager
import com.shenselstudio.mesa.ui.components.PhoneInputField
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private enum class AuthMode { LOGIN, REGISTER, FORGOT }
private enum class AuthMethod { PHONE, EMAIL }
private enum class SmsPurpose { REGISTER_PHONE, RESET_PASSWORD }

private const val PREFS_NAME = "mesa_auth_prefs"
private const val KEY_COUNTRY_ISO = "selected_country_iso"
private const val KEY_LAST_PHONE = "last_phone"
private const val MIN_PASSWORD_LENGTH = 10
private const val EMAIL_CODE_LENGTH = 6

@Composable
fun AuthScreen(onAuthSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember {
        context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
    }

    var selectedCountry by remember {
        mutableStateOf(
            PhoneCountry.findByIso(prefs.getString(KEY_COUNTRY_ISO, null))
                ?: PhoneCountry.DEFAULT
        )
    }

    LaunchedEffect(Unit) {
        if (prefs.getString(KEY_COUNTRY_ISO, null) == null) {
            val iso = detectCountryByIp()
            val detected = PhoneCountry.findByIso(iso)
            if (detected != null) {
                selectedCountry = detected
                prefs.edit().putString(KEY_COUNTRY_ISO, detected.iso).apply()
            }
        }
    }

    var authMethod by remember { mutableStateOf(AuthMethod.PHONE) }
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var localPhone by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var newPassword by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var agreeToTerms by remember { mutableStateOf(false) }

    fun fullPhone(country: PhoneCountry, local: String): String =
        "+${country.dialCode}$local"

    var googleIdToken by remember { mutableStateOf<String?>(null) }
    var googleEmail by remember { mutableStateOf("") }
    var googleFirstName by remember { mutableStateOf("") }
    var googleLastName by remember { mutableStateOf("") }
    var googleAvatarUrl by remember { mutableStateOf("") }

    var showPhoneDialog by remember { mutableStateOf(false) }
    var dialogCountry by remember { mutableStateOf(selectedCountry) }
    var dialogLocalPhone by remember { mutableStateOf("") }

    var showSmsDialog by remember { mutableStateOf(false) }
    var smsCode by remember { mutableStateOf("") }
    var smsPurpose by remember { mutableStateOf<SmsPurpose?>(null) }
    var smsPhone by remember { mutableStateOf("") }
    var smsVerifyToken by remember { mutableStateOf<String?>(null) }

    // === Email-flow ===
    var showEmailDialog by remember { mutableStateOf(false) }
    var emailCode by remember { mutableStateOf("") }
    var emailVerifyToken by remember { mutableStateOf<String?>(null) }

    val smsRetrieverClient: SmsRetrieverClient = remember {
        SmsRetriever.getClient(context)
    }

    LaunchedEffect(showSmsDialog) {
        if (showSmsDialog) {
            smsRetrieverClient.startSmsRetriever()
                .addOnFailureListener { e ->
                    errorMessage = "SMS Retriever error: ${e.message}"
                }
        }
    }

    fun performGoogleLogin(fullPhoneNumber: String) {
        val token = googleIdToken
        if (token.isNullOrEmpty()) {
            errorMessage = "Google: ID token missing"
            return
        }
        isLoading = true
        errorMessage = null
        scope.launch {
            try {
                val result = ApiClient.loginWithGoogle(
                    idToken = token,
                    phone = fullPhoneNumber,
                    firstName = googleFirstName,
                    lastName = googleLastName,
                    email = googleEmail,
                    avatarUrl = googleAvatarUrl
                )
                if (result.success) {
                    val d = result.data!!
                    SessionManager.saveSession(
                        context, d.optInt("user_id"), d.optString("username"),
                        d.optString("first_name"), d.optString("last_name"),
                        d.optString("phone").ifEmpty { fullPhoneNumber },
                        d.optString("token")
                    )
                    prefs.edit().putString(KEY_LAST_PHONE, fullPhoneNumber).apply()
                    onAuthSuccess()
                } else {
                    val isBanned = result.data?.optBoolean("banned") == true
                    errorMessage = if (isBanned)
                        "Account blocked. Contact support."
                    else
                        result.message ?: "Google login error"
                }
            } catch (e: Exception) {
                errorMessage = "Network error: ${e.localizedMessage}"
            } finally {
                isLoading = false
            }
        }
    }

    val googleSignInClient = remember {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .requestEmail()
            .requestProfile()
            .build()
        GoogleSignIn.getClient(context, gso)
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)!!
                val idToken = account.idToken
                if (idToken.isNullOrEmpty()) {
                    errorMessage = "Failed to get Google ID token."
                    return@rememberLauncherForActivityResult
                }
                googleIdToken = idToken
                googleEmail = account.email ?: ""
                googleFirstName = account.givenName ?: ""
                googleLastName = account.familyName ?: ""
                googleAvatarUrl = account.photoUrl?.toString() ?: ""

                val savedPhone = prefs.getString(KEY_LAST_PHONE, "").orEmpty()
                if (savedPhone.isNotBlank()) {
                    performGoogleLogin(savedPhone)
                } else {
                    dialogCountry = selectedCountry
                    dialogLocalPhone = ""
                    showPhoneDialog = true
                }
            } catch (e: ApiException) {
                errorMessage = "Google error: ${e.statusCode}"
            }
        }
    }

    fun startSmsVerification(phoneNumber: String, purpose: SmsPurpose) {
        smsPhone = phoneNumber
        smsCode = ""
        smsVerifyToken = null
        smsPurpose = purpose
        isLoading = true
        errorMessage = null
        scope.launch {
            val res = ApiClient.sendSmsCode(phoneNumber)
            isLoading = false
            if (res.success) {
                showSmsDialog = true
            } else {
                errorMessage = res.message ?: "Failed to send code"
            }
        }
    }

    fun startEmailVerification(targetEmail: String) {
        emailCode = ""
        emailVerifyToken = null
        isLoading = true
        errorMessage = null
        scope.launch {
            val res = ApiClient.sendEmailCode(targetEmail)
            isLoading = false
            if (res.success) {
                showEmailDialog = true
            } else {
                errorMessage = res.message ?: "Failed to send email"
            }
        }
    }

    fun submitSmsCode() {
        if (smsCode.length != 4) {
            errorMessage = "Enter 4-digit code"
            return
        }
        isLoading = true
        errorMessage = null
        scope.launch {
            val res = ApiClient.verifySmsCode(smsPhone, smsCode)
            if (!res.success) {
                isLoading = false
                errorMessage = res.message ?: "Invalid code"
                return@launch
            }
            val verifyToken = res.data?.optString("verify_token").orEmpty()
            if (verifyToken.isEmpty()) {
                isLoading = false
                errorMessage = "Error: empty verify_token"
                return@launch
            }
            smsVerifyToken = verifyToken

            when (smsPurpose) {
                SmsPurpose.REGISTER_PHONE -> {
                    val r = ApiClient.register(
                        phone = smsPhone,
                        firstName = firstName,
                        lastName = lastName,
                        password = password,
                        verifyToken = verifyToken
                    )
                    isLoading = false
                    if (r.success) {
                        val d = r.data!!
                        SessionManager.saveSession(
                            context, d.optInt("user_id"), d.optString("username"),
                            d.optString("first_name"), d.optString("last_name"),
                            smsPhone, d.optString("token")
                        )
                        prefs.edit().putString(KEY_LAST_PHONE, smsPhone).apply()
                        showSmsDialog = false
                        onAuthSuccess()
                    } else {
                        val isBanned = r.data?.optBoolean("banned") == true
                        errorMessage = if (isBanned)
                            "Account blocked. Contact support."
                        else
                            r.message ?: "Registration error"
                    }
                }
                SmsPurpose.RESET_PASSWORD -> {
                    isLoading = false
                    showSmsDialog = false
                    mode = AuthMode.FORGOT
                    newPassword = ""
                    errorMessage = null
                }
                null -> { isLoading = false }
            }
        }
    }

    fun submitEmailCode() {
        if (emailCode.length != EMAIL_CODE_LENGTH) {
            errorMessage = "Enter $EMAIL_CODE_LENGTH-digit code"
            return
        }
        isLoading = true
        errorMessage = null
        scope.launch {
            val res = ApiClient.verifyEmailCode(email.trim(), emailCode)
            if (!res.success) {
                isLoading = false
                errorMessage = res.message ?: "Invalid code"
                return@launch
            }
            val verifyToken = res.data?.optString("verify_token").orEmpty()
            if (verifyToken.isEmpty()) {
                isLoading = false
                errorMessage = "Error: empty verify_token"
                return@launch
            }
            emailVerifyToken = verifyToken

            val r = ApiClient.registerWithEmail(
                email = email.trim(),
                firstName = firstName,
                lastName = lastName,
                password = password,
                emailVerifyToken = verifyToken,
                phone = fullPhone(selectedCountry, localPhone)
            )
            isLoading = false
            if (r.success) {
                val d = r.data!!
                SessionManager.saveSession(
                    context, d.optInt("user_id"), d.optString("username"),
                    d.optString("first_name"), d.optString("last_name"),
                    d.optString("phone").ifEmpty { fullPhone(selectedCountry, localPhone) },
                    d.optString("token")
                )
                prefs.edit().putString(KEY_LAST_PHONE, fullPhone(selectedCountry, localPhone)).apply()
                showEmailDialog = false
                onAuthSuccess()
            } else {
                val isBanned = r.data?.optBoolean("banned") == true
                errorMessage = if (isBanned)
                    "Account blocked. Contact support."
                else
                    r.message ?: "Registration error"
            }
        }
    }

    fun submitNewPassword() {
        val vt = smsVerifyToken
        if (vt.isNullOrEmpty()) {
            errorMessage = "Confirm phone number first"
            return
        }
        if (newPassword.length < MIN_PASSWORD_LENGTH) {
            errorMessage = "Password must be at least $MIN_PASSWORD_LENGTH characters"
            return
        }
        isLoading = true
        errorMessage = null
        scope.launch {
            val r = ApiClient.resetPassword(smsPhone, vt, newPassword)
            isLoading = false
            if (r.success) {
                mode = AuthMode.LOGIN
                password = ""
                newPassword = ""
                smsVerifyToken = null
                errorMessage = null
            } else {
                errorMessage = r.message ?: "Password reset error"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PurpleBackground)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(40.dp))
        Text("MESA", color = MintGreen, fontSize = 42.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        
        val subtitle = when (mode) {
            AuthMode.LOGIN -> stringResource(id = R.string.auth_login_subtitle)
            AuthMode.REGISTER -> stringResource(id = R.string.auth_register_subtitle)
            AuthMode.FORGOT -> stringResource(id = R.string.auth_forgot_subtitle)
        }
        Text(subtitle, color = LightText.copy(alpha = 0.7f), fontSize = 15.sp)
        Spacer(modifier = Modifier.height(20.dp))

        // ===== Табы Телефон / Email =====
        if (mode != AuthMode.FORGOT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceGray, RoundedCornerShape(12.dp))
                    .padding(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (authMethod == AuthMethod.PHONE) MintGreen else Color.Transparent)
                        .clickable {
                            if (authMethod != AuthMethod.PHONE) {
                                authMethod = AuthMethod.PHONE
                                errorMessage = null
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(id = R.string.auth_tab_phone),
                        color = if (authMethod == AuthMethod.PHONE) DarkText else LightText,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (authMethod == AuthMethod.EMAIL) MintGreen else Color.Transparent)
                        .clickable {
                            if (authMethod != AuthMethod.EMAIL) {
                                authMethod = AuthMethod.EMAIL
                                errorMessage = null
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(id = R.string.auth_tab_email),
                        color = if (authMethod == AuthMethod.EMAIL) DarkText else LightText,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        if (mode == AuthMode.REGISTER) {
            OutlinedTextField(
                value = firstName, onValueChange = { firstName = it },
                label = { Text(stringResource(id = R.string.auth_first_name), color = LightText) }, singleLine = true,
                colors = fieldColors(), shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = lastName, onValueChange = { lastName = it },
                label = { Text(stringResource(id = R.string.auth_last_name), color = LightText) }, singleLine = true,
                colors = fieldColors(), shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (authMethod == AuthMethod.PHONE) {
            PhoneInputField(
                selectedCountry = selectedCountry,
                onCountryChange = {
                    selectedCountry = it
                    prefs.edit().putString(KEY_COUNTRY_ISO, it.iso).apply()
                },
                localNumber = localPhone,
                onLocalNumberChange = { localPhone = it },
                enabled = mode != AuthMode.FORGOT || smsVerifyToken == null,
                label = if (mode == AuthMode.FORGOT) stringResource(id = R.string.auth_reset_phone) else stringResource(id = R.string.auth_phone_number)
            )
        } else {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim() },
                label = { Text(stringResource(id = R.string.auth_tab_email), color = LightText) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = fieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            
            if (mode == AuthMode.REGISTER) {
                Spacer(modifier = Modifier.height(12.dp))
                PhoneInputField(
                    selectedCountry = selectedCountry,
                    onCountryChange = {
                        selectedCountry = it
                        prefs.edit().putString(KEY_COUNTRY_ISO, it.iso).apply()
                    },
                    localNumber = localPhone,
                    onLocalNumberChange = { localPhone = it },
                    label = stringResource(id = R.string.auth_phone_number)
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (mode != AuthMode.FORGOT) {
            OutlinedTextField(
                value = password, onValueChange = { password = it },
                label = { Text(stringResource(id = R.string.auth_password, MIN_PASSWORD_LENGTH), color = LightText) },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            null, tint = LightText.copy(alpha = 0.7f)
                        )
                    }
                },
                singleLine = true, colors = fieldColors(),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
            )
        }

        if (mode == AuthMode.FORGOT && !smsVerifyToken.isNullOrEmpty()) {
            OutlinedTextField(
                value = newPassword, onValueChange = { newPassword = it },
                label = { Text(stringResource(id = R.string.auth_new_password, MIN_PASSWORD_LENGTH), color = LightText) },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            null, tint = LightText.copy(alpha = 0.7f)
                        )
                    }
                },
                singleLine = true, colors = fieldColors(),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
            )
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(errorMessage!!, color = Color(0xFFE57373), fontSize = 13.sp)
        }

        if (mode == AuthMode.REGISTER) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { agreeToTerms = !agreeToTerms }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Checkbox(
                    checked = agreeToTerms,
                    onCheckedChange = { agreeToTerms = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MintGreen,
                        checkmarkColor = DarkText,
                        uncheckedColor = LightText.copy(alpha = 0.7f)
                    )
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f).padding(top = 12.dp)) {
                    Row {
                        Text(
                            stringResource(id = R.string.auth_terms_text),
                            color = LightText.copy(alpha = 0.7f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                        Text(
                            stringResource(id = R.string.auth_terms_link),
                            color = MintGreen,
                            fontSize = 13.sp,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable { openUrl(context, TERMS_URL) }
                        )
                    }
                    Row {
                        Text(stringResource(id = R.string.auth_and), color = LightText.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text(
                            stringResource(id = R.string.auth_pd_link),
                            color = MintGreen,
                            fontSize = 13.sp,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable { openUrl(context, PERSONAL_DATA_URL) }
                        )
                        Text(", ", color = LightText.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text(
                            stringResource(id = R.string.auth_privacy_link),
                            color = MintGreen,
                            fontSize = 13.sp,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable { openUrl(context, PRIVACY_URL) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val phoneForServer = fullPhone(selectedCountry, localPhone)
        val emailValid = email.isNotBlank() && email.contains('@') && email.contains('.')
        val mainEnabled = when (mode) {
            AuthMode.LOGIN -> {
                if (authMethod == AuthMethod.PHONE) {
                    !isLoading && localPhone.isNotBlank() && password.isNotBlank()
                } else {
                    !isLoading && emailValid && password.isNotBlank()
                }
            }
            AuthMode.REGISTER -> {
                val contactOk = if (authMethod == AuthMethod.PHONE) {
                    localPhone.isNotBlank()
                } else {
                    emailValid && localPhone.isNotBlank()
                }
                !isLoading && contactOk
                    && password.length >= MIN_PASSWORD_LENGTH
                    && firstName.isNotBlank() && lastName.isNotBlank()
                    && agreeToTerms
            }
            AuthMode.FORGOT -> !isLoading && (
                (smsVerifyToken.isNullOrEmpty() && localPhone.isNotBlank()) ||
                (!smsVerifyToken.isNullOrEmpty() && newPassword.length >= MIN_PASSWORD_LENGTH)
            )
        }

        Button(
            onClick = {
                errorMessage = null
                when (mode) {
                    AuthMode.LOGIN -> {
                        isLoading = true
                        scope.launch {
                            try {
                                val r = if (authMethod == AuthMethod.PHONE) {
                                    ApiClient.login(phoneForServer, password)
                                } else {
                                    ApiClient.loginWithEmail(email.trim(), password)
                                }
                                if (r.success) {
                                    val d = r.data!!
                                    val savedPhone = d.optString("phone")
                                    val finalPhone = savedPhone.ifEmpty {
                                        if (authMethod == AuthMethod.PHONE) phoneForServer else ""
                                    }
                                    SessionManager.saveSession(
                                        context, d.optInt("user_id"), d.optString("username"),
                                        d.optString("first_name"), d.optString("last_name"),
                                        finalPhone, d.optString("token")
                                    )
                                    if (finalPhone.isNotEmpty()) {
                                        prefs.edit().putString(KEY_LAST_PHONE, finalPhone).apply()
                                    }
                                    onAuthSuccess()
                                } else {
                                    val isBanned = r.data?.optBoolean("banned") == true
                                    errorMessage = if (isBanned)
                                        "Account blocked. Contact support."
                                    else
                                        r.message ?: "Error"
                                }
                            } catch (e: Exception) {
                                errorMessage = "Error: ${e.localizedMessage}"
                            } finally { isLoading = false }
                        }
                    }
                    AuthMode.REGISTER -> {
                        if (authMethod == AuthMethod.PHONE) {
                            startSmsVerification(phoneForServer, SmsPurpose.REGISTER_PHONE)
                        } else {
                            startEmailVerification(email.trim())
                        }
                    }
                    AuthMode.FORGOT -> {
                        if (smsVerifyToken.isNullOrEmpty()) {
                            startSmsVerification(phoneForServer, SmsPurpose.RESET_PASSWORD)
                        } else {
                            submitNewPassword()
                        }
                    }
                }
            },
            enabled = mainEnabled,
            colors = ButtonDefaults.buttonColors(
                containerColor = MintGreen, contentColor = DarkText,
                disabledContainerColor = MintGreen.copy(alpha = 0.3f),
                disabledContentColor = DarkText.copy(alpha = 0.5f)
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            if (isLoading) CircularProgressIndicator(color = DarkText, modifier = Modifier.size(24.dp))
            else Text(
                when (mode) {
                    AuthMode.LOGIN -> stringResource(id = R.string.auth_login_btn)
                    AuthMode.REGISTER -> stringResource(id = R.string.auth_register_btn)
                    AuthMode.FORGOT ->
                        if (smsVerifyToken.isNullOrEmpty()) stringResource(id = R.string.auth_get_code_btn) else stringResource(id = R.string.auth_change_pass_btn)
                },
                fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
        }

        if (mode != AuthMode.FORGOT) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = LightText.copy(alpha = 0.2f))
                Text(stringResource(id = R.string.auth_or), color = LightText.copy(alpha = 0.5f), fontSize = 12.sp)
                HorizontalDivider(modifier = Modifier.weight(1f), color = LightText.copy(alpha = 0.2f))
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { googleSignInLauncher.launch(googleSignInClient.signInIntent) },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = MintGreen, contentColor = DarkText),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_google),
                    contentDescription = "Google",
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    if (mode == AuthMode.REGISTER) stringResource(id = R.string.auth_google_register) else stringResource(id = R.string.auth_google_login),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = DarkText
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        when (mode) {
            AuthMode.LOGIN -> {
                if (authMethod == AuthMethod.PHONE) {
                    Text(
                        stringResource(id = R.string.auth_forgot_pass),
                        color = MintGreen, fontSize = 14.sp,
                        modifier = Modifier
                            .clickable { mode = AuthMode.FORGOT; errorMessage = null; smsVerifyToken = null }
                            .padding(8.dp)
                    )
                }
                Text(
                    stringResource(id = R.string.auth_no_account),
                    color = MintGreen, fontSize = 14.sp,
                    modifier = Modifier
                        .clickable { mode = AuthMode.REGISTER; errorMessage = null }
                        .padding(8.dp)
                )
            }
            AuthMode.REGISTER -> {
                Text(
                    stringResource(id = R.string.auth_have_account),
                    color = MintGreen, fontSize = 14.sp,
                    modifier = Modifier
                        .clickable { mode = AuthMode.LOGIN; errorMessage = null }
                        .padding(8.dp)
                )
            }
            AuthMode.FORGOT -> {
                Text(
                    stringResource(id = R.string.auth_back_to_login),
                    color = MintGreen, fontSize = 14.sp,
                    modifier = Modifier
                        .clickable {
                            mode = AuthMode.LOGIN
                            errorMessage = null
                            smsVerifyToken = null
                            newPassword = ""
                        }
                        .padding(8.dp)
                )
            }
        }

        if (mode != AuthMode.FORGOT) {
            Spacer(modifier = Modifier.height(24.dp))
            LegalLinksFooter(context)
        }

        Spacer(modifier = Modifier.height(40.dp))
    }

    if (showPhoneDialog) {
        AlertDialog(
            onDismissRequest = { showPhoneDialog = false },
            title = { Text("Enter phone number", color = LightText) },
            text = {
                Column {
                    Text(
                        "Google does not provide a phone number. Please enter it.",
                        color = LightText.copy(alpha = 0.7f), fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    PhoneInputField(
                        selectedCountry = dialogCountry,
                        onCountryChange = { dialogCountry = it },
                        localNumber = dialogLocalPhone,
                        onLocalNumberChange = { dialogLocalPhone = it }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (dialogLocalPhone.isNotBlank()) {
                        val full = fullPhone(dialogCountry, dialogLocalPhone)
                        prefs.edit().putString(KEY_COUNTRY_ISO, dialogCountry.iso).apply()
                        showPhoneDialog = false
                        performGoogleLogin(full)
                    }
                }) { Text("Continue", color = MintGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showPhoneDialog = false }) {
                    Text(stringResource(id = R.string.btn_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showSmsDialog) {
        AlertDialog(
            onDismissRequest = { showSmsDialog = false },
            title = { Text("Enter SMS code", color = LightText) },
            text = {
                Column {
                    Text(
                        "Code sent to $smsPhone. Valid for 5 minutes.",
                        color = LightText.copy(alpha = 0.7f), fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = smsCode,
                        onValueChange = { if (it.length <= 4) smsCode = it.filter { c -> c.isDigit() } },
                        label = { Text("Code", color = LightText) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = fieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { submitSmsCode() }, enabled = !isLoading) {
                    if (isLoading) CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp))
                    else Text("Confirm", color = MintGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSmsDialog = false }) {
                    Text(stringResource(id = R.string.btn_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }

    if (showEmailDialog) {
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            title = { Text("Email code", color = LightText) },
            text = {
                Column {
                    Text(
                        "We sent a code to $email. Valid for 10 minutes. Check spam folder.",
                        color = LightText.copy(alpha = 0.7f), fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = emailCode,
                        onValueChange = { if (it.length <= EMAIL_CODE_LENGTH) emailCode = it.filter { c -> c.isDigit() } },
                        label = { Text("Code", color = LightText) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = fieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { submitEmailCode() }, enabled = !isLoading) {
                    if (isLoading) CircularProgressIndicator(color = MintGreen, modifier = Modifier.size(20.dp))
                    else Text("Confirm", color = MintGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmailDialog = false }) {
                    Text(stringResource(id = R.string.btn_cancel), color = LightText.copy(alpha = 0.7f))
                }
            },
            containerColor = SurfaceGray
        )
    }

    val smsBroadcastReceiver = remember {
        object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: android.content.Intent?) {
                if (SmsRetriever.SMS_RETRIEVED_ACTION == intent?.action) {
                    val extras = intent.extras
                    val status = extras?.get(SmsRetriever.EXTRA_STATUS) as? com.google.android.gms.common.api.Status
                    when (status?.statusCode) {
                        com.google.android.gms.common.api.CommonStatusCodes.SUCCESS -> {
                            val message = extras.getString(SmsRetriever.EXTRA_SMS_MESSAGE) ?: ""
                            val codeMatch = Regex("\\b(\\d{4})\\b").find(message)
                            if (codeMatch != null) {
                                smsCode = codeMatch.groupValues[1]
                            }
                        }
                        com.google.android.gms.common.api.CommonStatusCodes.TIMEOUT -> {}
                    }
                }
            }
        }
    }

    DisposableEffect(showSmsDialog) {
        if (showSmsDialog) {
            val filter = android.content.IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
            androidx.core.content.ContextCompat.registerReceiver(
                context, smsBroadcastReceiver, filter,
                SmsRetriever.SEND_PERMISSION, null,
                androidx.core.content.ContextCompat.RECEIVER_EXPORTED
            )
        }
        onDispose {
            try { context.unregisterReceiver(smsBroadcastReceiver) } catch (_: Exception) {}
        }
    }
}

@Composable
private fun LegalLinksFooter(context: android.content.Context) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(id = R.string.auth_legal_info),
            color = LightText.copy(alpha = 0.4f),
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                stringResource(id = R.string.auth_terms_short),
                color = MintGreen.copy(alpha = 0.85f),
                fontSize = 12.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable { openUrl(context, TERMS_URL) }
                    .padding(horizontal = 6.dp)
            )
            Text("•", color = LightText.copy(alpha = 0.3f), fontSize = 12.sp)
            Text(
                stringResource(id = R.string.auth_pd_short),
                color = MintGreen.copy(alpha = 0.85f),
                fontSize = 12.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable { openUrl(context, PERSONAL_DATA_URL) }
                    .padding(horizontal = 6.dp)
            )
            Text("•", color = LightText.copy(alpha = 0.3f), fontSize = 12.sp)
            Text(
                stringResource(id = R.string.auth_privacy_short),
                color = MintGreen.copy(alpha = 0.85f),
                fontSize = 12.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable { openUrl(context, PRIVACY_URL) }
                    .padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MintGreen,
    unfocusedBorderColor = LightText.copy(alpha = 0.4f),
    focusedTextColor = LightText,
    unfocusedTextColor = LightText,
    cursorColor = MintGreen,
    focusedLabelColor = MintGreen,
    unfocusedLabelColor = LightText.copy(alpha = 0.7f)
)

private suspend fun detectCountryByIp(): String? = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://ipwho.is/")
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        conn.requestMethod = "GET"
        val response = conn.inputStream.bufferedReader().use { it.readText() }
        conn.disconnect()
        val json = JSONObject(response)
        json.optString("country_code").takeIf { it.length == 2 }
    } catch (_: Exception) {
        null
    }
}