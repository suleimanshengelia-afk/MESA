package com.shenselstudio.mesa.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.*
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val MAX_DOCUMENTS = 5
private const val MAX_DOCUMENT_SIZE = 10L * 1024 * 1024

private data class PickedDocument(
    val uri: Uri,
    val name: String,
    val mime: String,
    val size: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationRequestScreen(
    chatId: Int,
    chatTitle: String,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userId = SessionManager.getUserId(context)
    val token = SessionManager.getToken(context).orEmpty()
    BackHandler { onBackClick() }

    var isLoading by remember { mutableStateOf(true) }
    var currentRequest by remember { mutableStateOf<VerificationRequest?>(null) }
    var submitting by remember { mutableStateOf(false) }

    var contact by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var pickedDocs by remember { mutableStateOf<List<PickedDocument>>(emptyList()) }

    fun reload() {
        if (token.isEmpty() || userId == 0) { isLoading = false; return }
        scope.launch {
            isLoading = true
            val res = ApiClient.getVerificationStatus(userId, token, chatId)
            if (res.success && res.data != null) {
                val r = res.data.optJSONObject("request")
                currentRequest = if (r == null || r == JSONObject.NULL) null else parseVerificationRequest(r)
            } else {
                Toast.makeText(context, res.message ?: context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
            }
            isLoading = false
        }
    }

    LaunchedEffect(chatId) { reload() }

    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val newUris = extractUris(result.data)
            val toAdd = mutableListOf<PickedDocument>()
            for (uri in newUris) {
                if (pickedDocs.size + toAdd.size >= MAX_DOCUMENTS) break
                val info = MediaUtils.getFileInfo(context, uri) ?: continue
                if (info.size > MAX_DOCUMENT_SIZE) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.verify_file_too_large, info.name, MediaUtils.formatSize(MAX_DOCUMENT_SIZE)),
                        Toast.LENGTH_LONG
                    ).show()
                    continue
                }
                toAdd.add(PickedDocument(uri, info.name, info.mime, info.size))
            }
            if (toAdd.isNotEmpty()) {
                pickedDocs = pickedDocs + toAdd
            }
        }
    }

    fun launchDocPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/*", "image/*"))
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try { docPickerLauncher.launch(intent) }
        catch (_: Exception) {
            Toast.makeText(context, context.getString(R.string.error_occurred), Toast.LENGTH_SHORT).show()
        }
    }

    fun submit() {
        if (submitting) return
        if (contact.isBlank()) {
            Toast.makeText(context, context.getString(R.string.verify_contact_err), Toast.LENGTH_SHORT).show(); return
        }
        if (message.isBlank()) {
            Toast.makeText(context, context.getString(R.string.verify_reason_err), Toast.LENGTH_SHORT).show(); return
        }
        submitting = true
        scope.launch {
            val submitRes = ApiClient.submitVerificationRequest(
                userId = userId, token = token, chatId = chatId,
                contact = contact.trim(), message = message.trim()
            )
            if (!submitRes.success || submitRes.data == null) {
                submitting = false
                Toast.makeText(context, submitRes.message ?: context.getString(R.string.verify_submit_err), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val requestId = submitRes.data.optInt("request_id", 0)
            var failedDocs = 0
            for (doc in pickedDocs) {
                try {
                    val base64 = withContext(Dispatchers.IO) {
                        MediaUtils.encodeToBase64(context, doc.uri, doc.mime)
                    }
                    if (base64.isNullOrEmpty()) { failedDocs++; continue }
                    val up = ApiClient.uploadVerificationDocument(
                        userId = userId, token = token, requestId = requestId,
                        fileBase64 = base64, fileName = doc.name, mimeType = doc.mime
                    )
                    if (!up.success) failedDocs++
                } catch (_: Exception) {
                    failedDocs++
                }
            }
            submitting = false
            if (failedDocs > 0) {
                Toast.makeText(context, context.getString(R.string.verify_docs_err, failedDocs), Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, context.getString(R.string.verify_submit_ok), Toast.LENGTH_SHORT).show()
            }
            contact = ""
            message = ""
            pickedDocs = emptyList()
            reload()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PurpleBackground)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
        TopAppBar(
            title = {
                Text(
                    stringResource(id = R.string.verify_title),
                    color = LightText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = MintGreen)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MintGreen)
            }
            return@Column
        }

        val req = currentRequest
        when {
            req == null -> NoRequestForm(
                chatTitle = chatTitle,
                contact = contact,
                message = message,
                onContactChange = { contact = it },
                onMessageChange = { message = it },
                pickedDocs = pickedDocs,
                onRemoveDoc = { idx -> pickedDocs = pickedDocs.filterIndexed { i, _ -> i != idx } },
                onAddDoc = { if (pickedDocs.size < MAX_DOCUMENTS) launchDocPicker() },
                onSubmit = ::submit,
                submitting = submitting
            )
            req.status == "pending" -> StatusCard(
                title = stringResource(id = R.string.verify_pending_title),
                subtitle = stringResource(id = R.string.verify_pending_desc),
                color = Color(0xFFFFB74D),
                icon = Icons.Default.HourglassTop,
                extra = {
                    if (req.documents.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(stringResource(id = R.string.verify_docs_attached, req.documents.size), color = LightText, fontSize = 13.sp)
                    }
                }
            )
            req.status == "approved" -> StatusCard(
                title = stringResource(id = R.string.verify_approved_title),
                subtitle = stringResource(id = R.string.verify_approved_desc),
                color = Color(0xFF4FC3F7),
                icon = Icons.Default.Verified,
                extra = {}
            )
            req.status == "rejected" -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    StatusCard(
                        title = stringResource(id = R.string.verify_rejected_title),
                        subtitle = req.adminComment?.takeIf { it.isNotBlank() }
                            ?: stringResource(id = R.string.verify_rejected_desc),
                        color = Color(0xFFE57373),
                        icon = Icons.Default.Cancel,
                        extra = {}
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = {
                            currentRequest = null
                            contact = ""
                            message = ""
                            pickedDocs = emptyList()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MintGreen,
                            contentColor = DarkText
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(id = R.string.verify_resubmit), fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> NoRequestForm(
                chatTitle = chatTitle,
                contact = contact,
                message = message,
                onContactChange = { contact = it },
                onMessageChange = { message = it },
                pickedDocs = pickedDocs,
                onRemoveDoc = { idx -> pickedDocs = pickedDocs.filterIndexed { i, _ -> i != idx } },
                onAddDoc = { if (pickedDocs.size < MAX_DOCUMENTS) launchDocPicker() },
                onSubmit = ::submit,
                submitting = submitting
            )
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    subtitle: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    extra: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .background(SurfaceGray, RoundedCornerShape(16.dp))
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(title, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(subtitle, color = LightText.copy(alpha = 0.8f), fontSize = 14.sp)
        extra()
    }
}

@Composable
private fun NoRequestForm(
    chatTitle: String,
    contact: String,
    message: String,
    onContactChange: (String) -> Unit,
    onMessageChange: (String) -> Unit,
    pickedDocs: List<PickedDocument>,
    onRemoveDoc: (Int) -> Unit,
    onAddDoc: () -> Unit,
    onSubmit: () -> Unit,
    submitting: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            stringResource(id = R.string.verify_req_title),
            color = LightText,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            stringResource(id = R.string.verify_req_desc, chatTitle),
            color = LightText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(20.dp))

        Text(stringResource(id = R.string.verify_contact), color = LightText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = contact,
            onValueChange = onContactChange,
            placeholder = { Text(stringResource(id = R.string.verify_contact_hint), color = LightText.copy(alpha = 0.5f)) },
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

        Spacer(modifier = Modifier.height(16.dp))

        Text(stringResource(id = R.string.verify_reason), color = LightText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = message,
            onValueChange = onMessageChange,
            placeholder = { Text(stringResource(id = R.string.verify_reason_hint), color = LightText.copy(alpha = 0.5f)) },
            minLines = 4,
            maxLines = 8,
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

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            stringResource(id = R.string.verify_docs, MAX_DOCUMENTS, MediaUtils.formatSize(MAX_DOCUMENT_SIZE)),
            color = LightText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(8.dp))

        pickedDocs.forEachIndexed { idx, doc ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(SurfaceGray, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.InsertDriveFile,
                    null,
                    tint = MintGreen,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        doc.name,
                        color = LightText,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        MediaUtils.formatSize(doc.size),
                        color = LightText.copy(alpha = 0.6f),
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = { onRemoveDoc(idx) }) {
                    Icon(Icons.Default.Close, stringResource(id = R.string.common_delete), tint = Color(0xFFE57373))
                }
            }
        }

        if (pickedDocs.size < MAX_DOCUMENTS) {
            OutlinedButton(
                onClick = onAddDoc,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.AttachFile, null, tint = MintGreen)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(id = R.string.verify_attach), color = MintGreen)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onSubmit,
            enabled = !submitting && contact.isNotBlank() && message.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MintGreen,
                contentColor = DarkText,
                disabledContainerColor = MintGreen.copy(alpha = 0.4f),
                disabledContentColor = DarkText.copy(alpha = 0.5f)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (submitting) {
                CircularProgressIndicator(
                    color = DarkText,
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text(stringResource(id = R.string.verify_submit), fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

private fun parseVerificationRequest(o: JSONObject): VerificationRequest {
    val docs = mutableListOf<VerificationDocument>()
    val docsArr = o.optJSONArray("documents")
    if (docsArr != null) {
        for (i in 0 until docsArr.length()) {
            val d = docsArr.optJSONObject(i) ?: continue
            docs.add(
                VerificationDocument(
                    id = d.optInt("id", 0),
                    fileName = d.optString("file_name", ""),
                    fileUrl = d.optString("file_url", ""),
                    fileSize = d.optLong("file_size", 0L),
                    mimeType = d.optString("mime_type", "")
                )
            )
        }
    }
    return VerificationRequest(
        id = o.optInt("id", 0),
        chatId = o.optInt("chat_id", 0),
        userId = o.optInt("user_id", 0),
        contact = o.optString("contact", ""),
        message = o.optString("message", ""),
        status = o.optString("status", "pending"),
        adminComment = o.optString("admin_comment").takeIf { it.isNotEmpty() && it != "null" },
        createdAt = o.optString("created_at", ""),
        documents = docs
    )
}

private fun extractUris(intent: Intent?): List<Uri> {
    if (intent == null) return emptyList()
    val uris = mutableListOf<Uri>()
    val clip = intent.clipData
    if (clip != null) {
        for (i in 0 until clip.itemCount) {
            clip.getItemAt(i)?.uri?.let { uris.add(it) }
        }
    } else {
        intent.data?.let { uris.add(it) }
    }
    return uris
}