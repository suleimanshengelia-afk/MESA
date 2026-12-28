package com.shenselstudio.mesa.data

import android.content.Context
import android.util.Log
import com.shenselstudio.mesa.utils.WebRtcClient
import org.json.JSONObject
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer
import java.util.UUID

object CallSignalingManager {

    private const val TAG = "CallSignaling"
    private var appContext: Context? = null
    private var webRtcClient: WebRtcClient? = null

    // Очередь для SDP/ICE, пришедших до создания клиента
    private var pendingOffer: String? = null
    private data class PendingIce(val mid: String, val idx: Int, val cand: String)
    private val pendingIce = mutableListOf<PendingIce>()

    fun init(context: Context) {
        appContext = context.applicationContext
        VideoCallQualityPrefs.init(context.applicationContext)
    }

    fun startOutgoingCall(
        peerId: Int,
        peerName: String,
        peerPhone: String,
        peerAvatar: String?,
        chatId: Int,
        callType: CallKind
    ): ActiveCall {
        clearPendingState()
        releaseWebRtcClient()

        val callId = UUID.randomUUID().toString()
        val call = ActiveCall(
            callId = callId,
            peerId = peerId,
            peerName = peerName,
            peerPhone = peerPhone,
            peerAvatar = peerAvatar,
            direction = CallDirection.OUTGOING,
            type = callType,
            status = CallStatus.RINGING
        )
        CallManager.set(call)

        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_offer")
            put("call_id", callId)
            put("peer_id", peerId)
            put("chat_id", chatId)
            put("call_type", if (callType == CallKind.VIDEO) "video" else "audio")
        })

        createWebRtcClient(isVideo = callType == CallKind.VIDEO, isInitiator = true)

        return call
    }

    fun acceptCall() {
        val call = CallManager.activeCall ?: return
        CallManager.update {
            it.copy(
                status = CallStatus.CONNECTING,
                connectedAtMs = it.connectedAtMs ?: System.currentTimeMillis()
            )
        }

        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_answer")
            put("call_id", call.callId)
            put("peer_id", call.peerId)
        })

        // ВАЖНО: не чистим очереди — в них может лежать уже полученный offer
        releaseWebRtcClient()
        createWebRtcClient(isVideo = call.type == CallKind.VIDEO, isInitiator = false)
    }

    fun declineCall() {
        val call = CallManager.activeCall ?: return
        CallManager.update { it.copy(status = CallStatus.DECLINED) }
        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_decline")
            put("call_id", call.callId)
            put("peer_id", call.peerId)
        })
        releaseWebRtcClient()
        clearPendingState()
    }

    fun cancelCall() {
        val call = CallManager.activeCall ?: return
        CallManager.update { it.copy(status = CallStatus.CANCELED) }
        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_cancel")
            put("call_id", call.callId)
            put("peer_id", call.peerId)
        })
        releaseWebRtcClient()
        clearPendingState()
    }

    fun endCall() {
        val call = CallManager.activeCall ?: return
        val duration = ((System.currentTimeMillis() - (call.connectedAtMs ?: call.startedAtMs)) / 1000)
            .toInt()
            .coerceAtLeast(0)
        CallManager.update { it.copy(status = CallStatus.ENDED) }
        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_end")
            put("call_id", call.callId)
            put("peer_id", call.peerId)
            put("duration_sec", duration)
        })
        releaseWebRtcClient()
        clearPendingState()
    }

    private fun sendSdpOffer(peerId: Int, sdp: String) {
        val call = CallManager.activeCall ?: return
        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_sdp_offer")
            put("call_id", call.callId)
            put("peer_id", peerId)
            put("sdp", sdp)
        })
        Log.d(TAG, "sendSdpOffer len=${sdp.length}")
    }

    private fun sendSdpAnswer(peerId: Int, sdp: String) {
        val call = CallManager.activeCall ?: return
        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_sdp_answer")
            put("call_id", call.callId)
            put("peer_id", peerId)
            put("sdp", sdp)
        })
        Log.d(TAG, "sendSdpAnswer len=${sdp.length}")
    }

    private fun sendIceCandidateToPeer(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val call = CallManager.activeCall ?: return
        WebSocketManager.sendJson(JSONObject().apply {
            put("type", "call_ice")
            put("call_id", call.callId)
            put("peer_id", call.peerId)
            put("sdp_mid", sdpMid)
            put("sdp_mline_index", sdpMLineIndex)
            put("candidate", candidate)
        })
    }

    fun handleRemoteSdp(sdp: String, isOffer: Boolean) {
        val client = webRtcClient
        if (client == null) {
            if (isOffer) {
                pendingOffer = sdp
                Log.d(TAG, "handleRemoteSdp: клиент не готов, сохраняем offer len=${sdp.length}")
            } else {
                Log.w(TAG, "handleRemoteSdp: answer получен, но клиент null — пропуск")
            }
            return
        }
        Log.d(TAG, "handleRemoteSdp isOffer=$isOffer len=${sdp.length}")
        client.setRemoteSdp(sdp, isOffer) {
            flushPendingIce(client)
        }
    }

    fun handleRemoteIce(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val client = webRtcClient
        if (client == null) {
            pendingIce.add(PendingIce(sdpMid, sdpMLineIndex, candidate))
            Log.d(TAG, "handleRemoteIce: клиент не готов, сохраняем ICE (${pendingIce.size} в очереди)")
            return
        }
        client.addIceCandidate(sdpMid, sdpMLineIndex, candidate)
    }

    private fun flushPendingIce(client: WebRtcClient) {
        if (pendingIce.isEmpty()) return
        Log.d(TAG, "flushPendingIce: применяем ${pendingIce.size} ICE-кандидатов")
        val snapshot = pendingIce.toList()
        pendingIce.clear()
        snapshot.forEach { item ->
            client.addIceCandidate(item.mid, item.idx, item.cand)
        }
    }

    fun switchCamera() {
        webRtcClient?.switchCamera()
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient?.attachLocalRenderer(renderer)
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        webRtcClient?.attachRemoteRenderer(renderer)
    }

    fun getEglBase(): EglBase? {
        return webRtcClient?.getEglBase()
    }

    private fun createWebRtcClient(isVideo: Boolean, isInitiator: Boolean) {
        val ctx = appContext ?: run {
            Log.e(TAG, "appContext == null — вызови CallSignalingManager.init() в onCreate")
            return
        }

        VideoCallQualityPrefs.init(ctx)
        val quality = VideoCallQualityPrefs.current
        if (isVideo) {
            Log.d(TAG, "createWebRtcClient video quality=${quality.prefValue}")
        }

        releaseWebRtcClient()

        try {
            webRtcClient = WebRtcClient(
                context = ctx,
                isVideo = isVideo,
                isInitiator = isInitiator,
                videoQuality = quality,
                onLocalSdp = { sdp ->
                    val peerId = CallManager.activeCall?.peerId ?: 0
                    if (peerId > 0) {
                        if (isInitiator) sendSdpOffer(peerId, sdp)
                        else sendSdpAnswer(peerId, sdp)
                    }
                },
                onIceCandidate = { mid, idx, cand ->
                    sendIceCandidateToPeer(mid, idx, cand)
                },
                onRemoteTrack = { track, _ ->
                    Log.d(TAG, "onRemoteTrack: ${track.kind()}")
                },
                onConnectionState = { state ->
                    Log.d(TAG, "onConnectionState: $state")
                    if (
                        state == PeerConnection.IceConnectionState.CONNECTED ||
                        state == PeerConnection.IceConnectionState.COMPLETED
                    ) {
                        CallManager.update { current ->
                            if (current.status == CallStatus.ENDED ||
                                current.status == CallStatus.CANCELED ||
                                current.status == CallStatus.DECLINED
                            ) {
                                current
                            } else {
                                current.copy(
                                    status = CallStatus.ACTIVE,
                                    connectedAtMs = current.connectedAtMs ?: System.currentTimeMillis()
                                )
                            }
                        }
                    }
                }
            ).also { it.start() }

            Log.d(TAG, "createWebRtcClient OK, isInitiator=$isInitiator")

            if (!isInitiator) {
                val offer = pendingOffer
                if (offer != null) {
                    pendingOffer = null
                    Log.d(TAG, "applyPendingOffer: len=${offer.length}")
                    webRtcClient?.setRemoteSdp(offer, isOffer = true) {
                        webRtcClient?.let { flushPendingIce(it) }
                    }
                } else {
                    Log.d(TAG, "applyPendingOffer: нет сохранённого offer, ждём")
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "createWebRtcClient FAIL: ${e.message}", e)
        }
    }

    /** Освободить WebRTC-клиент, НЕ трогая очереди. */
    private fun releaseWebRtcClient() {
        try { webRtcClient?.dispose() } catch (_: Exception) {}
        webRtcClient = null
    }

    /** Очистить все очереди. Вызывается при завершении звонка / logout. */
    fun clearPendingState() {
        pendingOffer = null
        pendingIce.clear()
    }

    /** Публичный метод для logout. */
    fun disposeWebRtcClient() {
        releaseWebRtcClient()
        clearPendingState()
    }
}