package com.shenselstudio.mesa.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

object WebSocketManager {
                private const val WS_URL = "wss://mesa.shensel.com/ws/"

    private val client = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()


    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var socket: WebSocket? = null
    @Volatile
    private var token: String? = null
    @Volatile
    private var autoReconnect = true

    private val connectionSeq = AtomicInteger(0)
    private var reconnectAttempts = 0
    private var reconnectJob: Job? = null
    private var networkCallbackRegistered = false

    private val pendingJson = mutableListOf<String>()
    private const val MAX_PENDING_JSON = 100

    private val _events = MutableSharedFlow<JSONObject>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<JSONObject> = _events.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _authed = MutableStateFlow(false)
    val authed: StateFlow<Boolean> = _authed.asStateFlow()

    fun registerNetworkCallback(context: Context) {
        if (networkCallbackRegistered) return
        try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (token != null && autoReconnect && !_connected.value) {
                        reconnectAttempts = 0
                        scope.launch {
                            delay(500)
                            if (token != null && autoReconnect && !_connected.value) {
                                forceReconnect()
                            }
                        }
                    }
                }
            })
            networkCallbackRegistered = true
        } catch (e: Throwable) {
            Log.e("WS", "registerNetworkCallback error: ${e.message}")
        }
    }

    fun connect(newToken: String) {
        token = newToken
        autoReconnect = true
        reconnectAttempts = 0
        reconnectJob?.cancel()
        synchronized(pendingJson) { pendingJson.clear() }
        forceReconnect()
    }

     private fun forceReconnect() {
        val t = token ?: return
        reconnectJob?.cancel()
        _connected.value = false
        _authed.value = false

        val oldSocket = socket
        socket = null
        scope.launch {
            try { oldSocket?.cancel() } catch (_: Exception) {}
        }

        val connId = connectionSeq.incrementAndGet()
                val request = Request.Builder()
            .url(WS_URL)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
            )
            .build()


        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (connectionSeq.get() != connId) {
                    webSocket.cancel()
                    return
                }
                _connected.value = true
                try {
                    val auth = JSONObject().apply {
                        put("type", "auth")
                        put("token", t)
                    }
                    webSocket.send(auth.toString())
                } catch (e: Throwable) {
                    Log.e("WS", "auth send error: ${e.message}")
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (connectionSeq.get() != connId) return
                try {
                    val json = JSONObject(text)
                    if (json.optString("type") == "auth_ok") {
                        _authed.value = true
                        reconnectAttempts = 0
                        flushPendingJson(webSocket)
                        sendPresence(true)
                    }
                    _events.tryEmit(json)
                } catch (e: Throwable) {
                    Log.e("WS", "onMessage parse error: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("WS", "onFailure: ${t.javaClass.simpleName}: ${t.message}")
                if (connectionSeq.get() == connId) {
                    socket = null
                    _connected.value = false
                    _authed.value = false
                    scheduleReconnect()
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("WS", "onClosed: code=$code, reason=$reason")
                if (connectionSeq.get() == connId) {
                    socket = null
                    _connected.value = false
                    _authed.value = false
                    scheduleReconnect()
                }
            }
        }
        socket = client.newWebSocket(request, listener)
    }

    private fun flushPendingJson(ws: WebSocket) {
        val toSend: List<String>
        synchronized(pendingJson) {
            toSend = pendingJson.toList()
            pendingJson.clear()
        }
        if (toSend.isEmpty()) return
        for (str in toSend) {
            try { ws.send(str) } catch (_: Throwable) { break }
        }
    }

    private fun scheduleReconnect() {
        if (!autoReconnect || token == null) return
        reconnectJob?.cancel()
        reconnectAttempts++
        val delayMs = when (reconnectAttempts) {
            1 -> 1_500L
            2 -> 3_000L
            3 -> 6_000L
            4 -> 12_000L
            else -> 20_000L
        }
        reconnectJob = scope.launch {
            delay(delayMs)
            if (autoReconnect && token != null && !_connected.value) {
                forceReconnect()
            }
        }
    }

    fun onAppForeground() {
        if (token == null || !autoReconnect) return
        reconnectAttempts = 0
        if (socket == null || !_connected.value || !_authed.value) {
            scope.launch { forceReconnect() }
        } else {
            scope.launch {
                try {
                    val sent = socket?.send(JSONObject().apply {
                        put("type", "presence")
                        put("online", 1)
                    }.toString()) ?: false
                    if (!sent) forceReconnect()
                } catch (_: Throwable) {
                    forceReconnect()
                }
            }
        }
    }

    fun sendMessage(
        chatId: Int,
        text: String = "",
        audioUrl: String? = null,
        mediaUrl: String? = null,
        mediaType: String? = null,
        fileName: String? = null,
        fileSize: Long = 0L,
        durationMs: Long = 0L,
        clientId: String? = null,
        albumId: String? = null,
        forwardedFromName: String? = null
    ): Boolean {
        if (!_connected.value) return false
        val s = socket ?: return false
        return try {
            val json = JSONObject().apply {
                put("type", "message")
                put("chat_id", chatId)
                if (text.isNotEmpty()) put("text", text)
                audioUrl?.let { put("audio_url", it) }
                mediaUrl?.let { put("media_url", it) }
                mediaType?.let { put("media_type", it) }
                fileName?.let { put("file_name", it) }
                if (fileSize > 0) put("file_size", fileSize)
                if (durationMs > 0) put("duration_ms", durationMs)
                clientId?.let { put("client_id", it) }
                albumId?.let { put("album_id", it) }
                forwardedFromName?.let { put("forwarded_from_name", it) }
            }
            s.send(json.toString())
        } catch (_: Throwable) { false }
    }

    fun sendTyping(chatId: Int) {
        val s = socket ?: return
        if (!_connected.value) return
        try {
            s.send(JSONObject().apply {
                put("type", "typing")
                put("chat_id", chatId)
            }.toString())
        } catch (_: Throwable) {}
    }

    fun sendMarkDelivered(chatId: Int) {
        val s = socket ?: return
        if (!_connected.value) return
        try {
            s.send(JSONObject().apply {
                put("type", "mark_delivered"); put("chat_id", chatId)
            }.toString())
        } catch (_: Throwable) {}
    }

    fun sendMarkRead(chatId: Int) {
        val s = socket ?: return
        if (!_connected.value) return
        try {
            s.send(JSONObject().apply {
                put("type", "mark_read"); put("chat_id", chatId)
            }.toString())
        } catch (_: Throwable) {}
    }

    fun sendDeleteMessage(serverId: Int): Boolean {
        val s = socket ?: return false
        if (!_connected.value) return false
        return try {
            s.send(JSONObject().apply {
                put("type", "delete_message")
                put("message_id", serverId)
            }.toString())
        } catch (_: Throwable) { false }
    }

    fun sendEditMessage(serverId: Int, newText: String): Boolean {
        val s = socket ?: return false
        if (!_connected.value) return false
        return try {
            s.send(JSONObject().apply {
                put("type", "edit_message")
                put("message_id", serverId)
                put("text", newText)
            }.toString())
        } catch (_: Throwable) { false }
    }

    fun sendReactionAdd(messageId: Int, emoji: String): Boolean {
        if (messageId <= 0 || emoji.isEmpty()) return false
        val s = socket ?: return false
        if (!_connected.value) return false
        return try {
            s.send(JSONObject().apply {
                put("type", "reaction_add")
                put("message_id", messageId)
                put("emoji", emoji)
            }.toString())
        } catch (_: Throwable) { false }
    }

    fun sendReactionRemove(messageId: Int): Boolean {
        if (messageId <= 0) return false
        val s = socket ?: return false
        if (!_connected.value) return false
        return try {
            s.send(JSONObject().apply {
                put("type", "reaction_remove")
                put("message_id", messageId)
            }.toString())
        } catch (_: Throwable) { false }
    }

    fun sendPresence(online: Boolean) {
        val s = socket ?: return
        if (!_connected.value) return
        try {
            s.send(JSONObject().apply {
                put("type", "presence"); put("online", if (online) 1 else 0)
            }.toString())
        } catch (_: Throwable) {}
    }

    fun sendJson(json: JSONObject) {
        val s = socket ?: return
        if (!_connected.value) return
        if (!_authed.value) {
            synchronized(pendingJson) {
                if (pendingJson.size >= MAX_PENDING_JSON) {
                    pendingJson.removeAt(0)
                }
                pendingJson.add(json.toString())
            }
            return
        }
        try {
            s.send(json.toString())
        } catch (_: Throwable) {}
    }

    fun disconnect() {
        autoReconnect = false
        token = null
        reconnectJob?.cancel()
        connectionSeq.incrementAndGet()
        synchronized(pendingJson) { pendingJson.clear() }
        try { socket?.close(1000, "logout") } catch (_: Throwable) {}
        socket = null
        _connected.value = false
        _authed.value = false
    }
}
