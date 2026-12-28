package com.shenselstudio.mesa

import android.Manifest
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.firebase.messaging.FirebaseMessaging
import com.shenselstudio.mesa.data.*
import com.shenselstudio.mesa.ui.components.MediaCache
import com.shenselstudio.mesa.ui.screens.*
import com.shenselstudio.mesa.ui.theme.MESATheme
import com.shenselstudio.mesa.ui.theme.PurpleBackground
import com.shenselstudio.mesa.ui.theme.ThemeState
import com.shenselstudio.mesa.utils.AudioRouteManager
import com.shenselstudio.mesa.utils.CallAudioFocusManager
import com.shenselstudio.mesa.utils.CallForegroundService
import com.shenselstudio.mesa.utils.CallNotificationHelper
import com.shenselstudio.mesa.utils.CallSounds
import com.shenselstudio.mesa.utils.MediaSaver
import com.shenselstudio.mesa.utils.NotificationHelper
import com.shenselstudio.mesa.utils.PlaybackService
import com.shenselstudio.mesa.utils.readDeviceContacts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {

    private val sharedState = mutableStateOf<SharedContent?>(null)
    private val pendingChatId = mutableStateOf(0)
    private val pendingChatName = mutableStateOf<String?>(null)
    private val pendingChatPhone = mutableStateOf<String?>(null)
    private val pendingAcceptCall = mutableStateOf(false)
    private val isInPipMode = mutableStateOf(false)

    private fun syncFcmTokenToServer(scope: CoroutineScope, force: Boolean = false) {
        val prefs = getSharedPreferences("fcm_prefs", MODE_PRIVATE)
        val savedToken = prefs.getString("fcm_token", null)
        val syncedToken = prefs.getString("fcm_synced_token", null)
        val syncedUser = prefs.getInt("fcm_synced_user", 0)

        val userId = SessionManager.getUserId(this)
        val authToken = SessionManager.getToken(this).orEmpty()
        if (userId <= 0 || authToken.isEmpty()) return

        fun trySend(token: String?) {
            if (token.isNullOrEmpty()) return
            if (!force && syncedUser == userId && syncedToken == token) return
            scope.launch {
                try {
                    val res = ApiClient.updateFcmToken(userId, authToken, token)
                    if (res.success) {
                        prefs.edit()
                            .putInt("fcm_synced_user", userId)
                            .putString("fcm_synced_token", token)
                            .apply()
                        Log.d("FCM_SYNC", "FCM token synced user=$userId")
                    } else {
                        Log.e("FCM_SYNC", "FCM token sync failed: ${res.message}")
                    }
                } catch (e: Exception) {
                    Log.e("FCM_SYNC", "FCM token sync error: ${e.message}")
                }
            }
        }

        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val fresh = task.result
                    if (!fresh.isNullOrEmpty()) {
                        if (fresh != savedToken) {
                            prefs.edit().putString("fcm_token", fresh).apply()
                        }
                        trySend(fresh)
                        return@addOnCompleteListener
                    }
                }
                trySend(savedToken)
            }
        } catch (e: Exception) {
            Log.e("FCM_SYNC", "getToken error: ${e.message}")
            trySend(savedToken)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        val crashFile = File(filesDir, "crash.txt")
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val isNetworkError = throwable.stackTrace.any {
                it.className.startsWith("okhttp3") || it.className.startsWith("okio")
            }
            if (isNetworkError) return@setDefaultUncaughtExceptionHandler
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                crashFile.writeText("${Date()}\nThread: ${thread.name}\n\n$sw")
            } catch (_: Exception) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }

        ThemeState.init(this)
        ListsStorage.init(this)
        ChatMessagesStore.init(this)
        ChatWallpaperStore.init(this)
        BlockedUsers.init(this)
        BlockedUsersStore.init(this)
        MutedChats.init(this)
        ContactLookup.init(this)
        CommunityStore.init(this)
        NotificationPrefs.init(this)
        LinkPreviewStore.init(this)
        ChatsStore.init(this)
        CallLogStore.init(this)
        MediaSaverPrefs.init(this)
        MediaSaver.init(this)
        NotificationHelper.ensureChannel(this)
        CallNotificationHelper.ensureChannels(this)
        AudioRouteManager.init(this)
        CallSignalingManager.init(this)
        WebSocketManager.registerNetworkCallback(this)

        applyWindowBackground()
        handleShareIntent(intent)
        handleNotificationAction(intent)
        handleContactViewIntent(intent)
        handleCallNotificationAction(intent)
        ensureFullScreenIntentPermission()

        setContent {
            var crashText by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                if (crashFile.exists()) crashText = crashFile.readText()
            }
            if (crashText != null) {
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(stringResource(R.string.crash_dialog_title)) },
                    text = {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            Text(crashText!!, fontSize = 11.sp)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            crashFile.delete()
                            crashText = null
                        }) { Text(stringResource(R.string.common_ok)) }
                    }
                )
            }

            MESATheme {
                RequestAppPermissions {
                    val context = LocalContext.current
                    val scope = rememberCoroutineScope()
                    val lifecycleOwner = LocalLifecycleOwner.current

                    var isLoggedIn by rememberSaveable { mutableStateOf(SessionManager.isLoggedIn(context)) }
                    var currentChatName by rememberSaveable { mutableStateOf<String?>(null) }
                    var currentChatPhone by rememberSaveable { mutableStateOf<String?>(null) }
                    var currentCommunityId by rememberSaveable { mutableStateOf(0) }
                    var openCommunityChat by rememberSaveable { mutableStateOf(false) }
                    var communityOpenedFromChats by rememberSaveable { mutableStateOf(false) }
                    var currentSettingsPage by rememberSaveable { mutableStateOf<String?>(null) }
                    var showAccountQr by rememberSaveable { mutableStateOf(false) }
                    var showContactProfile by rememberSaveable { mutableStateOf(false) }
                    var selectedTab by rememberSaveable { mutableStateOf(0) }

                    var isAppInForeground by remember { mutableStateOf(false) }

                    // === ПРОВЕРКА ОБНОВЛЕНИЙ ===
                    var updateAvailable by remember { mutableStateOf(false) }
                    var updateUrl by remember { mutableStateOf("") }
                    var updateVersion by remember { mutableStateOf("") }

                    LaunchedEffect(Unit) {
                        delay(1500)
                        try {
                            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                            val currentVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                pInfo.longVersionCode.toInt()
                            } else {
                                @Suppress("DEPRECATION")
                                pInfo.versionCode
                            }

                            val res = ApiClient.checkUpdate()
                            if (res.success && res.data != null) {
                                val serverVersionCode = res.data.optInt("version_code", 0)
                                val url = res.data.optString("download_url")
                                val name = res.data.optString("version_name")

                                if (serverVersionCode > currentVersionCode && url.isNotEmpty()) {
                                    updateUrl = url
                                    updateVersion = name
                                    updateAvailable = true
                                }
                            }
                        } catch (_: Exception) {}
                    }

                    if (updateAvailable) {
                        AlertDialog(
                            onDismissRequest = { if (!UpdateManager.isDownloading) updateAvailable = false },
                            title = { Text(stringResource(R.string.update_dialog_title)) },
                            text = {
                                Column {
                                    Text(stringResource(R.string.update_dialog_message, updateVersion))
                                    if (UpdateManager.isDownloading) {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        LinearProgressIndicator(
                                            progress = { UpdateManager.downloadProgress },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(stringResource(R.string.update_dialog_downloading, (UpdateManager.downloadProgress * 100).toInt()))
                                    }
                                }
                            },
                            confirmButton = {
                                if (!UpdateManager.isDownloading) {
                                    Button(onClick = {
                                        scope.launch {
                                            UpdateManager.downloadAndInstall(context, updateUrl)
                                        }
                                    }) {
                                        Text(stringResource(R.string.update_dialog_btn_update))
                                    }
                                }
                            },
                            dismissButton = {
                                if (!UpdateManager.isDownloading) {
                                    TextButton(onClick = { updateAvailable = false }) {
                                        Text(stringResource(R.string.update_dialog_btn_later))
                                    }
                                }
                            }
                        )
                    }
                    // === КОНЕЦ ПРОВЕРКИ ОБНОВЛЕНИЙ ===

                    val activeCall = CallManager.activeCall
                    val wsAuthed by WebSocketManager.authed.collectAsState()

                    var wsConnectedAtMs by remember { mutableStateOf(0L) }

                    LaunchedEffect(ThemeState.selectedTheme) {
                        applyWindowBackground()
                    }

                    // Управление статусом присутствия и синхронизация FCM при возврате в приложение
                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> {
                                    isAppInForeground = true
                                    WebSocketManager.onAppForeground()
                                    WebSocketManager.sendPresence(true)
                                    if (SessionManager.isLoggedIn(context)) {
                                        this@MainActivity.syncFcmTokenToServer(scope)
                                    }
                                }
                                Lifecycle.Event.ON_PAUSE -> {
                                    isAppInForeground = false
                                    WebSocketManager.sendPresence(false)
                                }
                                else -> {}
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }

                    // Периодический пинг и периодическая проверка FCM-токена
                    LaunchedEffect(isLoggedIn, isAppInForeground) {
                        if (!isLoggedIn || !isAppInForeground) return@LaunchedEffect
                        var tick = 0
                        while (true) {
                            delay(30_000L)
                            WebSocketManager.sendPresence(true)
                            tick++
                            if (tick % 5 == 0) {
                                this@MainActivity.syncFcmTokenToServer(scope)
                            }
                        }
                    }

                    LaunchedEffect(isLoggedIn) {
                        if (isLoggedIn) {
                            val authToken = SessionManager.getToken(context).orEmpty()
                            if (authToken.isNotEmpty()) {
                                WebSocketManager.connect(authToken)
                                this@MainActivity.syncFcmTokenToServer(scope, force = false)
                            }
                        } else {
                            WebSocketManager.disconnect()
                            CallForegroundService.stop(context)
                        }
                    }

                    LaunchedEffect(wsAuthed) {
                        if (wsAuthed) wsConnectedAtMs = System.currentTimeMillis()
                    }

                    LaunchedEffect(pendingAcceptCall.value, wsAuthed) {
                        if (wsAuthed && pendingAcceptCall.value && CallManager.activeCall != null) {
                            // Даём WebSocket-потоку обработать отложенные SDP/ICE после auth_ok
                            delay(350)
                            pendingAcceptCall.value = false
                            CallSignalingManager.acceptCall()
                        }
                    }

                    LaunchedEffect(activeCall?.callId, activeCall?.status) {
                        val c = activeCall
                        if (c == null) {
                            CallNotificationHelper.cancelIncomingCall(context)
                            CallForegroundService.stop(context)
                        } else if (c.status == CallStatus.RINGING && c.direction == CallDirection.INCOMING) {
                            // Ждём действий пользователя
                        } else if (c.status == CallStatus.ACTIVE || c.status == CallStatus.CONNECTING) {
                            CallNotificationHelper.cancelIncomingCall(context)
                            CallForegroundService.start(context)
                        } else {
                            CallNotificationHelper.cancelIncomingCall(context)
                            CallForegroundService.stop(context)
                        }
                    }

                    LaunchedEffect(activeCall?.callId, activeCall?.status) {
                        val c = activeCall
                        if (c != null &&
                            c.status == CallStatus.RINGING &&
                            c.direction == CallDirection.INCOMING
                        ) {
                            delay(60_000L)
                            val still = CallManager.activeCall
                            if (still != null && still.callId == c.callId && still.status == CallStatus.RINGING) {
                                CallManager.update { it.copy(status = CallStatus.MISSED) }

                                CallLogStore.addLocal(
                                    CallLogEntry(
                                        id = negativeId(),
                                        peerId = c.peerId,
                                        peerName = c.peerName,
                                        peerUsername = "",
                                        peerPhone = c.peerPhone,
                                        peerAvatar = c.peerAvatar,
                                        callType = if (c.type == CallKind.VIDEO) "video" else "audio",
                                        status = "missed",
                                        direction = "incoming",
                                        startedAt = utcNow(),
                                        durationSec = 0
                                    )
                                )

                                val uid = SessionManager.getUserId(context)
                                val tk = SessionManager.getToken(context).orEmpty()
                                if (uid > 0 && tk.isNotEmpty()) {
                                    scope.launch {
                                        try {
                                            ApiClient.saveCall(
                                                uid, tk, c.peerId, 0,
                                                if (c.type == CallKind.VIDEO) "video" else "audio",
                                                "missed", 0
                                            )
                                        } catch (_: Exception) {}
                                    }
                                }

                                CallSounds.stopAll()
                                CallNotificationHelper.cancelIncomingCall(context)
                                CallForegroundService.stop(context)
                                CallSignalingManager.disposeWebRtcClient()
                                scheduleClearCall()
                            }
                        }
                    }

                    LaunchedEffect(isLoggedIn) {
                        if (!isLoggedIn) return@LaunchedEffect
                        while (true) {
                            try {
                                val snapshot = ChatMessagesStore.messages.toMap()
                                for ((chatId, list) in snapshot) {
                                    MediaSaver.saveFromMessages(context, chatId, list.toList())
                                }
                            } catch (_: Exception) {}
                            delay(30_000L)
                        }
                    }

                    LaunchedEffect(isLoggedIn) {
                        if (!isLoggedIn) return@LaunchedEffect
                        val myId = SessionManager.getUserId(context)
                        WebSocketManager.events.collect { msg ->
                            when (msg.optString("type")) {
                                "incoming_call" -> {
                                    val fromId = msg.optInt("from_id")
                                    if (fromId <= 0 || fromId == myId) return@collect

                                    val serverTs = msg.optLong("created_at_ms", 0L).takeIf { it > 0L }
                                        ?: msg.optLong("timestamp", 0L)
                                    val now = System.currentTimeMillis()
                                    if (serverTs > 0L && now - serverTs > 45_000L) {
                                        Log.d("MESA", "Ignoring stale incoming_call (age=${now - serverTs}ms)")
                                        return@collect
                                    }
                                    if (wsConnectedAtMs > 0L && now - wsConnectedAtMs < 3_000L && serverTs == 0L) {
                                        Log.d("MESA", "Ignoring incoming_call right after WS reconnect")
                                        return@collect
                                    }

                                    val callId = msg.optString("call_id")
                                    val callTypeStr = msg.optString("call_type", "audio")
                                    val kind = if (callTypeStr == "video") CallKind.VIDEO else CallKind.AUDIO
                                    val chat = ChatsStore.chats.firstOrNull { it.peerId == fromId }
                                    val peerName = chat?.peerName?.takeIf { it.isNotBlank() } ?: "Пользователь"
                                    val peerPhone = chat?.peerPhone.orEmpty()
                                    val peerAvatar = chat?.peerAvatar
                                    if (CallManager.activeCall == null) {
                                        try { PlaybackService.stop(context) } catch (_: Exception) {}
                                        CallAudioFocusManager.acquire(context)
                                        try { CallSounds.startIncoming(context) } catch (_: Exception) {}
                                        CallManager.set(
                                            ActiveCall(
                                                callId = callId, peerId = fromId,
                                                peerName = peerName, peerPhone = peerPhone,
                                                peerAvatar = peerAvatar,
                                                direction = CallDirection.INCOMING,
                                                type = kind, status = CallStatus.RINGING
                                            )
                                        )
                                    }
                                }
                                "call_answered" -> {
                                    CallManager.update {
                                        it.copy(status = CallStatus.ACTIVE, connectedAtMs = System.currentTimeMillis())
                                    }
                                }
                                "call_declined" -> {
                                    val call = CallManager.activeCall ?: return@collect
                                    CallManager.update { it.copy(status = CallStatus.DECLINED) }
                                    scope.launch {
                                        val userId = SessionManager.getUserId(context)
                                        val token = SessionManager.getToken(context).orEmpty()
                                        if (userId > 0 && token.isNotEmpty()) {
                                            ApiClient.saveCall(userId, token, call.peerId, 0,
                                                if (call.type == CallKind.VIDEO) "video" else "audio",
                                                "declined", 0)
                                        }
                                    }
                                    if (call.direction == CallDirection.OUTGOING) {
                                        CallLogStore.addLocal(
                                            CallLogEntry(
                                                id = negativeId(),
                                                peerId = call.peerId,
                                                peerName = call.peerName,
                                                peerUsername = "",
                                                peerPhone = call.peerPhone,
                                                peerAvatar = call.peerAvatar,
                                                callType = if (call.type == CallKind.VIDEO) "video" else "audio",
                                                status = "declined",
                                                direction = "outgoing",
                                                startedAt = utcNow(),
                                                durationSec = 0
                                            )
                                        )
                                    }
                                    CallSignalingManager.disposeWebRtcClient()
                                    scheduleClearCall()
                                }
                                "call_canceled" -> {
                                    val call = CallManager.activeCall ?: return@collect
                                    CallManager.update { it.copy(status = CallStatus.CANCELED) }
                                    scope.launch {
                                        val userId = SessionManager.getUserId(context)
                                        val token = SessionManager.getToken(context).orEmpty()
                                        if (userId > 0 && token.isNotEmpty()) {
                                            ApiClient.saveCall(userId, token, call.peerId, 0,
                                                if (call.type == CallKind.VIDEO) "video" else "audio",
                                                "canceled", 0)
                                        }
                                    }
                                    if (call.direction == CallDirection.OUTGOING) {
                                        CallLogStore.addLocal(
                                            CallLogEntry(
                                                id = negativeId(),
                                                peerId = call.peerId,
                                                peerName = call.peerName,
                                                peerUsername = "",
                                                peerPhone = call.peerPhone,
                                                peerAvatar = call.peerAvatar,
                                                callType = if (call.type == CallKind.VIDEO) "video" else "audio",
                                                status = "canceled",
                                                direction = "outgoing",
                                                startedAt = utcNow(),
                                                durationSec = 0
                                            )
                                        )
                                    }
                                    CallSignalingManager.disposeWebRtcClient()
                                    scheduleClearCall()
                                }
                                "call_ended" -> {
                                    val call = CallManager.activeCall ?: return@collect
                                    val dur = msg.optInt("duration_sec", 0)
                                    CallManager.update { it.copy(status = CallStatus.ENDED) }
                                    scope.launch {
                                        val userId = SessionManager.getUserId(context)
                                        val token = SessionManager.getToken(context).orEmpty()
                                        if (userId > 0 && token.isNotEmpty()) {
                                            ApiClient.saveCall(userId, token, call.peerId, 0,
                                                if (call.type == CallKind.VIDEO) "video" else "audio",
                                                "answered", dur)
                                        }
                                    }
                                    CallSignalingManager.disposeWebRtcClient()
                                    scheduleClearCall()
                                }
                                "call_ice_candidate" -> {
                                    val sdpMid = msg.optString("sdp_mid")
                                    val idx = msg.optInt("sdp_mline_index", 0)
                                    val cand = msg.optString("candidate")
                                    if (cand.isNotEmpty()) CallSignalingManager.handleRemoteIce(sdpMid, idx, cand)
                                }
                                "call_sdp_offer" -> {
                                    val sdp = msg.optString("sdp")
                                    if (sdp.isNotEmpty()) CallSignalingManager.handleRemoteSdp(sdp, isOffer = true)
                                }
                                "call_sdp_answer" -> {
                                    val sdp = msg.optString("sdp")
                                    if (sdp.isNotEmpty()) CallSignalingManager.handleRemoteSdp(sdp, isOffer = false)
                                }
                                "new_message" -> {
                                    val senderId = msg.optInt("sender_id")
                                    if (senderId == myId) return@collect
                                    val chatId = msg.optInt("chat_id")
                                    if (chatId <= 0) return@collect
                                    if (NotificationPrefs.currentOpenChatId == chatId) return@collect
                                    if (NotificationPrefs.isChatMuted(chatId)) return@collect

                                    val currentCall = CallManager.activeCall
                                    if (currentCall != null &&
                                        (currentCall.status == CallStatus.ACTIVE ||
                                                currentCall.status == CallStatus.CONNECTING)) {
                                        return@collect
                                    }

                                    var chat = ChatsStore.findById(chatId)
                                    if (chat == null) {
                                        val token = SessionManager.getToken(context).orEmpty()
                                        if (token.isNotEmpty()) {
                                            val res = ApiClient.getChats(myId, token)
                                            if (res.success && res.data != null) {
                                                val arr = res.data.optJSONArray("chats")
                                                if (arr != null) {
                                                    val list = mutableListOf<ChatSummary>()
                                                    for (i in 0 until arr.length()) {
                                                        list.add(parseChatSummary(arr.getJSONObject(i)))
                                                    }
                                                    ChatsStore.updateChats(list)
                                                    chat = ChatsStore.findById(chatId)
                                                }
                                            }
                                        }
                                    }
                                    val rawName = chat?.peerName?.takeIf { it.isNotBlank() }
                                        ?: chat?.title?.takeIf { it.isNotBlank() } ?: "Новое сообщение"
                                    val rawPhone = chat?.peerPhone.orEmpty()
                                    val displayName = ContactLookup.getName(rawPhone) ?: rawName
                                    val avatarUrl = chat?.peerAvatar ?: chat?.chatAvatar
                                    val text = msg.optString("text").ifEmpty {
                                        val audioUrl = msg.optString("audio_url")
                                        when {
                                            audioUrl.isNotEmpty() -> "🎤 Голосовое сообщение"
                                            msg.optString("media_type") == "image" -> "🖼 Изображение"
                                            msg.optString("media_type") == "video" -> "🎥 Видео"
                                            msg.optString("media_type") == "document" -> "📎 Документ"
                                            msg.optString("media_type") == "location" -> "📍 Геолокация"
                                            else -> "Новое сообщение"
                                        }
                                    }
                                    val bmp = if (!avatarUrl.isNullOrEmpty()) AvatarCache.load(context, avatarUrl) else null
                                    NotificationHelper.showMessage(
                                        context, chatId, displayName, rawPhone, text, bmp
                                    )
                                }
                            }
                        }
                    }

                    LaunchedEffect(isLoggedIn) {
                        if (!isLoggedIn) return@LaunchedEffect
                        while (true) {
                            delay(15_000L)
                            val userId = SessionManager.getUserId(context)
                            val token = SessionManager.getToken(context).orEmpty()
                            if (userId > 0 && token.isNotEmpty()) {
                                val chatsResult = ApiClient.getChats(userId, token)
                                if (chatsResult.success && chatsResult.data != null) {
                                    val arr = chatsResult.data.optJSONArray("chats")
                                    if (arr != null) {
                                        val list = mutableListOf<ChatSummary>()
                                        for (i in 0 until arr.length()) {
                                            val o = arr.getJSONObject(i)
                                            val parsed = parseChatSummary(o)
                                            list.add(parsed)

                                            val oldChat = ChatsStore.findById(parsed.chatId)
                                            val isNewMessage = oldChat == null || (parsed.lastTime != null && parsed.lastTime != oldChat.lastTime)
                                            if (isNewMessage && parsed.unread > 0 && NotificationPrefs.currentOpenChatId != parsed.chatId && !NotificationPrefs.isChatMuted(parsed.chatId)) {
                                                val rawName = parsed.peerName?.takeIf { it.isNotBlank() } ?: parsed.title?.takeIf { it.isNotBlank() } ?: "Новое сообщение"
                                                val rawPhone = parsed.peerPhone.orEmpty()
                                                val displayName = ContactLookup.getName(rawPhone) ?: rawName
                                                val text = parsed.lastText ?: "Новое сообщение"
                                                val avatarUrl = parsed.peerAvatar ?: parsed.chatAvatar
                                                val bmp = if (!avatarUrl.isNullOrEmpty()) AvatarCache.load(context, avatarUrl) else null
                                                NotificationHelper.showMessage(context, parsed.chatId, displayName, rawPhone, text, bmp)
                                            }
                                        }
                                        ChatsStore.updateChats(list)
                                    }
                                }
                            }
                        }
                    }

                    LaunchedEffect(pendingChatId.value, isLoggedIn) {
                        if (!isLoggedIn) return@LaunchedEffect
                        val id = pendingChatId.value
                        if (id <= 0) return@LaunchedEffect
                        var chat = ChatsStore.findById(id)
                        if (chat == null) {
                            val userId = SessionManager.getUserId(context)
                            val token = SessionManager.getToken(context).orEmpty()
                            if (userId > 0 && token.isNotEmpty()) {
                                val res = ApiClient.getChats(userId, token)
                                if (res.success && res.data != null) {
                                    val arr = res.data.optJSONArray("chats")
                                    if (arr != null) {
                                        val list = mutableListOf<ChatSummary>()
                                        for (i in 0 until arr.length()) {
                                            list.add(parseChatSummary(arr.getJSONObject(i)))
                                        }
                                        ChatsStore.updateChats(list)
                                        chat = ChatsStore.findById(id)
                                    }
                                }
                            }
                        }
                        val phone = pendingChatPhone.value ?: chat?.peerPhone
                        val name = pendingChatName.value ?: chat?.peerName ?: chat?.title
                        if (!phone.isNullOrEmpty()) {
                            currentChatName = name ?: phone
                            currentChatPhone = phone
                            currentCommunityId = 0
                            openCommunityChat = false
                            communityOpenedFromChats = false
                        }
                        pendingChatId.value = 0
                        pendingChatPhone.value = null
                        pendingChatName.value = null
                    }

                    LaunchedEffect(isLoggedIn) {
                        if (!isLoggedIn) return@LaunchedEffect
                        MesaContactsSyncHelper.ensureAccount(context)
                        ContactLookup.refresh(context)
                        try {
                            val deviceContacts = readDeviceContacts(context)
                            if (deviceContacts.isNotEmpty()) {
                                val phones = deviceContacts.map { it.phoneNumber }.distinct()
                                val mesaContactsResult = ApiClient.getMesaContacts(phones)
                                if (mesaContactsResult.success && mesaContactsResult.data != null) {
                                    val arr = mesaContactsResult.data.optJSONArray("contacts")
                                    val map = mutableMapOf<String, String>()
                                    if (arr != null) {
                                        for (i in 0 until arr.length()) {
                                            val o = arr.getJSONObject(i)
                                            val phone = o.optString("phone")
                                            val username = o.optString("username")
                                            if (phone.isNotEmpty() && username.isNotEmpty()) map[phone] = username
                                        }
                                    }
                                    if (map.isNotEmpty()) MesaContactsSyncHelper.syncMesaContacts(context, map)
                                }
                            }
                        } catch (_: Exception) {}

                        val userId = SessionManager.getUserId(context)
                        val token = SessionManager.getToken(context).orEmpty()
                        if (userId > 0 && token.isNotEmpty()) {
                            val blockedResult = ApiClient.getBlockedUsers(userId, token)
                            if (blockedResult.success && blockedResult.data != null) {
                                val arr = blockedResult.data.optJSONArray("blocked")
                                val list = mutableListOf<BlockedPeer>()
                                if (arr != null) {
                                    for (i in 0 until arr.length()) {
                                        val o = arr.getJSONObject(i)
                                        list.add(BlockedPeer(
                                            id = o.getInt("id"),
                                            username = o.optString("username"),
                                            phone = o.optString("phone")
                                        ))
                                    }
                                }
                                BlockedUsersStore.setList(list)
                            }

                            val chatsResult = ApiClient.getChats(userId, token)
                            if (chatsResult.success && chatsResult.data != null) {
                                val arr = chatsResult.data.optJSONArray("chats")
                                if (arr != null) {
                                    val list = mutableListOf<ChatSummary>()
                                    for (i in 0 until arr.length()) {
                                        list.add(parseChatSummary(arr.getJSONObject(i)))
                                    }
                                    ChatsStore.updateChats(list)
                                }
                            }

                            val callsResult = ApiClient.getCalls(userId, token)
                            if (callsResult.success && callsResult.data != null) {
                                val callsArr = callsResult.data.optJSONArray("calls")
                                if (callsArr != null) {
                                    val callList = mutableListOf<CallLogEntry>()
                                    for (i in 0 until callsArr.length()) {
                                        val o = callsArr.getJSONObject(i)
                                        callList.add(
                                            CallLogEntry(
                                                id = o.optInt("id"),
                                                peerId = o.optInt("peer_id"),
                                                peerName = o.optString("peer_name"),
                                                peerUsername = o.optString("peer_username"),
                                                peerPhone = o.optString("peer_phone"),
                                                peerAvatar = o.optString("peer_avatar").takeIf { it.isNotEmpty() && it != "null" },
                                                callType = o.optString("call_type", "audio"),
                                                status = o.optString("status", "outgoing"),
                                                direction = o.optString("direction", "outgoing"),
                                                startedAt = o.optString("started_at"),
                                                durationSec = o.optInt("duration_sec", 0)
                                            )
                                        )
                                    }
                                    CallLogStore.updateFromServer(callList)
                                }
                            }
                        }
                    }

                    val sharedContent = sharedState.value
                    if (sharedContent != null && isLoggedIn) {
                        ShareTargetPickerScreen(
                            content = sharedContent,
                            onDismiss = { sharedState.value = null }
                        )
                        return@RequestAppPermissions
                    }

                    val screenKey: String = when {
                        !isLoggedIn -> "auth"
                        showAccountQr -> "qr"
                        showContactProfile -> "profile"
                        currentCommunityId > 0 && openCommunityChat -> "community_chat"
                        currentCommunityId > 0 -> "community"
                        currentChatName != null -> "chat"
                        currentSettingsPage == "main" -> "settings"
                        currentSettingsPage != null -> "settings_detail"
                        else -> "main"
                    }

                    BackHandler(
                        enabled = currentChatName != null ||
                                currentSettingsPage != null ||
                                currentCommunityId > 0
                    ) {
                        when {
                            currentCommunityId > 0 && openCommunityChat -> {
                                if (communityOpenedFromChats) {
                                    currentCommunityId = 0
                                    openCommunityChat = false
                                    communityOpenedFromChats = false
                                } else {
                                    openCommunityChat = false
                                }
                            }
                            currentCommunityId > 0 -> currentCommunityId = 0
                            currentSettingsPage != null -> {
                                if (currentSettingsPage == "main") currentSettingsPage = null
                                else currentSettingsPage = "main"
                            }
                            currentChatName != null -> {
                                currentChatName = null
                                currentChatPhone = null
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PurpleBackground)
                    ) {
                        AnimatedContent(
                            targetState = screenKey,
                            transitionSpec = {
                                val forward = targetState != "main" &&
                                        (initialState == "main" ||
                                                targetState == "settings_detail" ||
                                                targetState == "profile" ||
                                                targetState == "qr" ||
                                                targetState == "community" ||
                                                targetState == "community_chat")
                                if (forward) {
                                    (slideInHorizontally(
                                        animationSpec = tween(150, easing = LinearOutSlowInEasing)
                                    ) { it / 5 } + fadeIn(tween(120)))
                                        .togetherWith(
                                            slideOutHorizontally(
                                                animationSpec = tween(150, easing = LinearOutSlowInEasing)
                                            ) { -it / 10 } + fadeOut(tween(60))
                                        )
                                } else {
                                    (slideInHorizontally(
                                        animationSpec = tween(150, easing = LinearOutSlowInEasing)
                                    ) { -it / 5 } + fadeIn(tween(120)))
                                        .togetherWith(
                                            slideOutHorizontally(
                                                animationSpec = tween(150, easing = LinearOutSlowInEasing)
                                            ) { it / 10 } + fadeOut(tween(60))
                                        )
                                }
                            },
                            label = "screenTransition"
                        ) { _ ->
                            when {
                                !isLoggedIn -> AuthScreen(onAuthSuccess = { isLoggedIn = true })

                                showAccountQr -> AccountQrScreen(onBackClick = { showAccountQr = false })

                                showContactProfile && currentChatPhone != null -> {
                                    ContactProfileScreen(
                                        fallbackName = currentChatName ?: currentChatPhone!!,
                                        phone = currentChatPhone!!,
                                        onBackClick = { showContactProfile = false },
                                        onOpenMedia = { showContactProfile = false },
                                        onOpenChat = { showContactProfile = false },
                                        onStartCall = { kind ->
                                            val chat = ChatsStore.chats.firstOrNull { it.peerPhone == currentChatPhone }
                                            if (chat != null && chat.peerId > 0) {
                                                try { PlaybackService.stop(context) } catch (_: Exception) {}
                                                CallAudioFocusManager.acquire(context)
                                                CallSignalingManager.startOutgoingCall(
                                                    peerId = chat.peerId,
                                                    peerName = currentChatName ?: currentChatPhone!!,
                                                    peerPhone = currentChatPhone!!,
                                                    peerAvatar = chat.peerAvatar,
                                                    chatId = chat.chatId,
                                                    callType = kind
                                                )
                                            }
                                        }
                                    )
                                }

                                currentCommunityId > 0 && openCommunityChat -> {
                                    CommunityChatScreen(
                                        communityId = currentCommunityId,
                                        onBackClick = {
                                            if (communityOpenedFromChats) {
                                                currentCommunityId = 0
                                                openCommunityChat = false
                                                communityOpenedFromChats = false
                                            } else {
                                                openCommunityChat = false
                                            }
                                        },
                                        onOpenDetail = {
                                            openCommunityChat = false
                                            communityOpenedFromChats = false
                                        }
                                    )
                                }

                                currentCommunityId > 0 -> {
                                    CommunityDetailScreen(
                                        communityId = currentCommunityId,
                                        onBackClick = { currentCommunityId = 0 },
                                        onOpenChat = { openCommunityChat = true }
                                    )
                                }

                                currentChatName != null && currentChatPhone != null -> {
                                    ChatScreen(
                                        chatName = currentChatName!!,
                                        chatPhone = currentChatPhone!!,
                                        onBackClick = {
                                            currentChatName = null
                                            currentChatPhone = null
                                        },
                                        onOpenProfile = { showContactProfile = true },
                                        onStartCall = { kind ->
                                            val chat = ChatsStore.chats.firstOrNull { it.peerPhone == currentChatPhone }
                                            if (chat != null && chat.peerId > 0) {
                                                try { PlaybackService.stop(context) } catch (_: Exception) {}
                                                CallAudioFocusManager.acquire(context)
                                                CallSignalingManager.startOutgoingCall(
                                                    peerId = chat.peerId,
                                                    peerName = currentChatName ?: currentChatPhone!!,
                                                    peerPhone = currentChatPhone!!,
                                                    peerAvatar = chat.peerAvatar,
                                                    chatId = chat.chatId,
                                                    callType = kind
                                                )
                                            }
                                        }
                                    )
                                }

                                currentSettingsPage == "main" -> {
                                    SettingsScreen(
                                        onBackClick = { currentSettingsPage = null },
                                        onItemClick = { pageName -> currentSettingsPage = pageName }
                                    )
                                }

                                currentSettingsPage != null -> {
                                    SettingsDetailScreen(
                                        title = currentSettingsPage!!,
                                        onBackClick = { currentSettingsPage = "main" },
                                        onLogout = {
                                            try { PlaybackService.stop(context) } catch (_: Exception) {}
                                            WebSocketManager.disconnect()
                                            CallSounds.stopAll()
                                            CallManager.clear()
                                            CallAudioFocusManager.release()
                                            AudioRouteManager.endCall()
                                            CallSignalingManager.disposeWebRtcClient()
                                            CallForegroundService.stop(context)
                                            CallNotificationHelper.cancelIncomingCall(context)

                                            val oldUserId = SessionManager.getUserId(context)
                                            val oldToken = SessionManager.getToken(context).orEmpty()
                                            if (oldUserId > 0 && oldToken.isNotEmpty()) {
                                                scope.launch {
                                                    try {
                                                        ApiClient.updateFcmToken(oldUserId, oldToken, "")
                                                    } catch (_: Exception) {}
                                                }
                                            }

                                            getSharedPreferences("fcm_prefs", MODE_PRIVATE).edit()
                                                .remove("fcm_synced_user")
                                                .remove("fcm_synced_token")
                                                .apply()

                                            ChatMessagesStore.clearAll()
                                            ChatsStore.clear()
                                            CommunityStore.clear()
                                            BlockedUsersStore.clear()
                                            NotificationPrefs.clear()
                                            LinkPreviewStore.clear(context)
                                            CallLogStore.clear()
                                            MediaSaver.clearHistory(context)

                                            try { AvatarCache.clear(context) } catch (_: Exception) {}
                                            try { MediaCache.clear(context) } catch (_: Exception) {}

                                            try {
                                                File(context.filesDir, "voice").listFiles()?.forEach { it.delete() }
                                            } catch (_: Exception) {}

                                            try { MesaContactsSyncHelper.clear(context) } catch (_: Exception) {}

                                            SessionManager.clear(context)

                                            currentSettingsPage = null
                                            currentChatName = null
                                            currentChatPhone = null
                                            currentCommunityId = 0
                                            openCommunityChat = false
                                            communityOpenedFromChats = false
                                            selectedTab = 0
                                            isLoggedIn = false
                                        },
                                        onShareAccount = { showAccountQr = true }
                                    )
                                }

                                else -> {
                                    MainScreen(
                                        selectedTab = selectedTab,
                                        onTabChange = { selectedTab = it },
                                        onChatClick = { name, phone ->
                                            currentChatName = name
                                            currentChatPhone = phone
                                            currentCommunityId = 0
                                            openCommunityChat = false
                                            communityOpenedFromChats = false
                                        },
                                        onCommunityClick = { communityId ->
                                            currentCommunityId = communityId
                                            openCommunityChat = false
                                            communityOpenedFromChats = false
                                        },
                                        onCommunityOpenChat = { communityId ->
                                            currentCommunityId = communityId
                                            openCommunityChat = true
                                            communityOpenedFromChats = true
                                        },
                                        onSettingsClick = { currentSettingsPage = "main" },
                                        onCallClick = { entry ->
                                            if (entry.peerId > 0) {
                                                try { PlaybackService.stop(context) } catch (_: Exception) {}
                                                CallAudioFocusManager.acquire(context)
                                                CallSignalingManager.startOutgoingCall(
                                                    peerId = entry.peerId,
                                                    peerName = entry.peerName.ifBlank { entry.peerPhone },
                                                    peerPhone = entry.peerPhone,
                                                    peerAvatar = entry.peerAvatar,
                                                    chatId = 0,
                                                    callType = if (entry.callType == "video") CallKind.VIDEO else CallKind.AUDIO
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        activeCall?.let { call ->
                            CallScreen(
                                call = call,
                                isInPipMode = isInPipMode.value,
                                onCancel = {
                                    CallSounds.stopAll()
                                    if (call.direction == CallDirection.INCOMING) CallSignalingManager.declineCall()
                                    else CallSignalingManager.cancelCall()
                                    scheduleClearCall()
                                },
                                onAccept = {
                                    CallSounds.stopAll()
                                    CallSignalingManager.acceptCall()
                                },
                                onEnd = {
                                    CallSounds.stopAll()
                                    CallSignalingManager.endCall()
                                    scheduleClearCall()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // ===== PiP =====
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val call = CallManager.activeCall ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            call.type == CallKind.VIDEO &&
            (call.status == CallStatus.ACTIVE || call.status == CallStatus.CONNECTING)
        ) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(9, 16))
                    .build()
                enterPictureInPictureMode(params)
            } catch (e: Exception) {
                Log.e("MESA", "PiP: ${e.message}")
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode.value = isInPictureInPictureMode
    }

    private fun negativeId(): Int {
        val v = -(System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        return if (v == 0) -1 else v
    }

    private fun utcNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private fun parseChatSummary(o: org.json.JSONObject): ChatSummary = ChatSummary(
        chatId = o.getInt("chat_id"),
        kind = o.optString("kind", "private"),
        title = o.optString("title").takeIf { it.isNotEmpty() && it != "null" },
        chatAvatar = o.optString("chat_avatar").takeIf { it.isNotEmpty() && it != "null" },
        verified = o.optBoolean("verified"),
        myRole = o.optString("my_role", "member"),
        membersCount = o.optInt("members_count", 0),
        peerId = o.optInt("peer_id", 0),
        peerName = o.optString("peer_name"),
        peerPhone = o.optString("peer_phone"),
        peerAvatar = o.optString("peer_avatar").takeIf { it.isNotEmpty() && it != "null" },
        peerOnline = o.optBoolean("peer_online"),
        peerLastSeen = o.optString("peer_last_seen").takeIf { it.isNotEmpty() && it != "null" },
        lastText = o.optString("last_text").takeIf { it.isNotEmpty() && it != "null" },
        lastTime = o.optString("last_time").takeIf { it.isNotEmpty() && it != "null" },
        unread = o.optInt("unread", 0)
    )

    private fun scheduleClearCall() {
        try { CallAudioFocusManager.release() } catch (_: Exception) {}
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            CallManager.clear()
            CallForegroundService.stop(this)
        }, 1500)
    }

    private fun ensureFullScreenIntentPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.canUseFullScreenIntent()) return
            val i = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:$packageName")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(i)
        } catch (e: Exception) {
            Log.e("MESA", "Cannot open full-screen intent settings: ${e.message}")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
        handleNotificationAction(intent)
        handleContactViewIntent(intent)
        handleCallNotificationAction(intent)
    }

    private fun handleCallNotificationAction(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val callId = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ID).orEmpty()
        val peerId = intent.getIntExtra(CallNotificationHelper.EXTRA_PEER_ID, 0)
        val peerName = intent.getStringExtra(CallNotificationHelper.EXTRA_PEER_NAME).orEmpty()
        val peerPhone = intent.getStringExtra(CallNotificationHelper.EXTRA_PEER_PHONE).orEmpty()
        val peerAvatar = intent.getStringExtra(CallNotificationHelper.EXTRA_PEER_AVATAR)
        val callType = intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_TYPE) ?: "audio"

        fun restoreCall() {
            if (callId.isEmpty() || peerId <= 0) return
            val existing = CallManager.activeCall
            if (existing != null) {
                if (existing.callId == callId) return
                val isStaleEnded = existing.status == CallStatus.ENDED ||
                        existing.status == CallStatus.CANCELED ||
                        existing.status == CallStatus.DECLINED ||
                        existing.status == CallStatus.MISSED
                if (!isStaleEnded) return
            }
            CallManager.set(
                ActiveCall(
                    callId = callId, peerId = peerId,
                    peerName = peerName, peerPhone = peerPhone,
                    peerAvatar = peerAvatar,
                    direction = CallDirection.INCOMING,
                    type = if (callType == "video") CallKind.VIDEO else CallKind.AUDIO,
                    status = CallStatus.RINGING
                )
            )
        }

        when (action) {
            CallNotificationHelper.ACTION_ACCEPT_CALL -> {
                CallSounds.stopAll()
                CallNotificationHelper.cancelIncomingCall(this)
                try { PlaybackService.stop(this) } catch (_: Exception) {}
                CallAudioFocusManager.acquire(this)
                restoreCall()
                pendingAcceptCall.value = true
            }
            CallNotificationHelper.ACTION_DECLINE_CALL -> {
                CallSounds.stopAll()
                CallNotificationHelper.cancelIncomingCall(this)
                restoreCall()
                CallSignalingManager.declineCall()
                scheduleClearCall()
            }
            Intent.ACTION_VIEW -> {
                if (callId.isNotEmpty() && peerId > 0) {
                    try { PlaybackService.stop(this) } catch (_: Exception) {}
                    CallAudioFocusManager.acquire(this)
                    restoreCall()
                }
            }
        }
    }

    private fun handleNotificationAction(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        when (action) {
            NotificationHelper.ACTION_OPEN_CHAT -> {
                val chatId = intent.getIntExtra(NotificationHelper.EXTRA_CHAT_ID, 0)
                val peerPhone = intent.getStringExtra(NotificationHelper.EXTRA_PEER_PHONE).orEmpty()
                val peerName = intent.getStringExtra(NotificationHelper.EXTRA_PEER_NAME).orEmpty()
                if (chatId > 0) {
                    pendingChatId.value = chatId
                    pendingChatPhone.value = peerPhone.ifEmpty { null }
                    pendingChatName.value = peerName.ifEmpty { null }
                    NotificationHelper.cancel(this, chatId)
                }
            }
            NotificationHelper.ACTION_REPLY -> {
                val chatId = intent.getIntExtra(NotificationHelper.EXTRA_CHAT_ID, 0)
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(NotificationHelper.KEY_TEXT_REPLY)
                    ?.toString()
                    ?.trim()
                if (chatId > 0 && !text.isNullOrEmpty()) {
                    val userId = SessionManager.getUserId(this)
                    val localId = UUID.randomUUID().toString()
                    ChatMessagesStore.add(
                        ChatMessage(
                            id = localId, clientId = localId,
                            chatId = chatId, senderId = userId, isMe = true,
                            type = MessageType.TEXT, text = text,
                            status = MessageStatus.SENDING
                        )
                    )
                    WebSocketManager.sendMessage(chatId, text, clientId = localId)
                    NotificationHelper.cancel(this, chatId)
                }
            }
            NotificationHelper.ACTION_MARK_READ -> {
                val chatId = intent.getIntExtra(NotificationHelper.EXTRA_CHAT_ID, 0)
                if (chatId > 0) {
                    WebSocketManager.sendMarkRead(chatId)
                    NotificationHelper.cancel(this, chatId)
                }
            }
        }
    }

    private fun handleContactViewIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        try {
            val cursor = contentResolver.query(
                uri,
                arrayOf(
                    android.provider.ContactsContract.Data.DATA1,
                    android.provider.ContactsContract.Data.DATA3
                ),
                null, null, null
            )
            cursor?.use { c ->
                if (c.moveToFirst()) {
                    val data1 = c.getString(0)
                    val name = data1 ?: "MESA"
                    val chat = ChatsStore.chats.firstOrNull {
                        it.peerName.equals(name, ignoreCase = true) ||
                                (it.title?.equals(name, ignoreCase = true) == true)
                    }
                    if (chat != null) {
                        pendingChatId.value = chat.chatId
                        pendingChatName.value = chat.peerName.ifBlank { chat.title ?: "" }
                        pendingChatPhone.value = chat.peerPhone
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
        val mime = intent.type
        sharedState.value = SharedContent(text = text, uri = uri, mime = mime)
    }

    private fun applyWindowBackground() {
        try {
            val color = ThemeState.backgroundColor
            val argb = Color.argb(
                (color.alpha * 255f).toInt(),
                (color.red * 255f).toInt(),
                (color.green * 255f).toInt(),
                (color.blue * 255f).toInt()
            )
            window.setBackgroundDrawable(ColorDrawable(argb))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                window.statusBarColor = argb
                window.navigationBarColor = argb
            }
        } catch (_: Exception) {}
    }
}

@Composable
fun RequestAppPermissions(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val permissionsToRequest = remember {
        mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.GET_ACCOUNTS
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                    add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { }
    LaunchedEffect(Unit) {
        val allGranted = permissionsToRequest.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!allGranted) launcher.launch(permissionsToRequest.toTypedArray())
    }
    content()
}