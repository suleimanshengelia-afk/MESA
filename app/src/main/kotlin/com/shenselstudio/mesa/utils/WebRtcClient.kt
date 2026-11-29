package com.shenselstudio.mesa.utils

import android.content.Context
import android.util.Log
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.Collections

class WebRtcClient(
    private val context: Context,
    private val isVideo: Boolean,
    private val isInitiator: Boolean,
    private val onLocalSdp: (String) -> Unit,
    private val onIceCandidate: (String, Int, String) -> Unit,
    private val onRemoteTrack: (MediaStreamTrack, MediaStream) -> Unit,
    private val onConnectionState: (PeerConnection.IceConnectionState) -> Unit
) {
    companion object {
        private const val TAG = "WebRtcClient"

        // STUN
        private const val STUN_URL = "stun:stun.l.google.com:19302"
        private const val STUN_URL2 = "stun:stun1.l.google.com:19302"

        // TURN
        private const val TURN_HOST = "195.19.219.248"
        private const val TURN_PORT = 3478
        private const val TURN_USER = "mesa"
        private const val TURN_PASS = "MesA_TuRn_2026_StrongPass!"

        // Параметры видео: уменьшено для мобильной сети.
        private const val VIDEO_WIDTH = 640
        private const val VIDEO_HEIGHT = 480
        private const val VIDEO_FPS = 24

        // Целевой битрейт видео (kbps) — подставляется в SDP как b=AS:<kbps>.
        private const val VIDEO_TARGET_BITRATE_KBPS = 500
    }

    private var factory: PeerConnectionFactory? = null
    private var eglBase: EglBase? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceHelper: SurfaceTextureHelper? = null

    private var remoteRenderer: SurfaceViewRenderer? = null
    private var remoteVideoTrackRef: VideoTrack? = null

    var isFrontCamera: Boolean = true
        private set

    fun start() {
        try {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            eglBase = EglBase.create()
            factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(
                    DefaultVideoEncoderFactory(eglBase!!.eglBaseContext, true, true)
                )
                .setVideoDecoderFactory(
                    DefaultVideoDecoderFactory(eglBase!!.eglBaseContext)
                )
                .setOptions(PeerConnectionFactory.Options())
                .createPeerConnectionFactory()

            val iceServers = listOf(
                PeerConnection.IceServer.builder(STUN_URL).createIceServer(),
                PeerConnection.IceServer.builder(STUN_URL2).createIceServer(),
                PeerConnection.IceServer
                    .builder("turn:$TURN_HOST:$TURN_PORT?transport=udp")
                    .setUsername(TURN_USER)
                    .setPassword(TURN_PASS)
                    .createIceServer(),
                PeerConnection.IceServer
                    .builder("turn:$TURN_HOST:$TURN_PORT?transport=tcp")
                    .setUsername(TURN_USER)
                    .setPassword(TURN_PASS)
                    .createIceServer()
            )

            peerConnection = factory!!.createPeerConnection(iceServers, observer)

            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            audioSource = factory!!.createAudioSource(audioConstraints)
            audioTrack = factory!!.createAudioTrack("mesa_audio", audioSource)
            peerConnection!!.addTrack(audioTrack, Collections.singletonList("mesa_stream"))

            if (isVideo) {
                setupVideo()
            }

            if (isInitiator) {
                createOffer()
            } else {
                Log.d(TAG, "start() OK (answerer, ждём offer)")
            }
        } catch (e: Throwable) {
            Log.e(TAG, "start() FAIL: ${e.message}", e)
            throw e
        }
    }

    private fun setupVideo() {
        val f = factory ?: return
        try {
            val enumerator = Camera2Enumerator(context)
            val deviceNames = enumerator.deviceNames
            var deviceName: String? = null
            for (name in deviceNames) {
                if (enumerator.isFrontFacing(name)) { deviceName = name; break }
            }
            if (deviceName == null) {
                for (name in deviceNames) {
                    if (enumerator.isBackFacing(name)) { deviceName = name; break }
                }
            }
            if (deviceName == null) {
                Log.e(TAG, "No camera found")
                return
            }
            videoCapturer = enumerator.createCapturer(deviceName, null)
            surfaceHelper = SurfaceTextureHelper.create("CaptureThread", eglBase!!.eglBaseContext)
            videoSource = f.createVideoSource(videoCapturer!!.isScreencast)
            videoCapturer!!.initialize(surfaceHelper, context, videoSource!!.capturerObserver)
            // Разрешение/частота снижены для мобильной сети.
            videoCapturer!!.startCapture(VIDEO_WIDTH, VIDEO_HEIGHT, VIDEO_FPS)
            videoTrack = f.createVideoTrack("mesa_video", videoSource)
            peerConnection?.addTrack(videoTrack, Collections.singletonList("mesa_stream"))
            Log.d(TAG, "setupVideo OK (${VIDEO_WIDTH}x${VIDEO_HEIGHT}@${VIDEO_FPS})")
        } catch (e: Throwable) {
            Log.e(TAG, "setupVideo FAIL: ${e.message}", e)
        }
    }

    fun switchCamera() {
        try {
            videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFront: Boolean) {
                    isFrontCamera = isFront
                }
                override fun onCameraSwitchError(error: String?) {
                    Log.e(TAG, "switchCamera: $error")
                }
            })
        } catch (e: Throwable) {
            Log.e(TAG, "switchCamera FAIL: ${e.message}", e)
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        try {
            renderer.init(eglBase?.eglBaseContext, null)
            videoTrack?.addSink(renderer)
            Log.d(TAG, "attachLocalRenderer OK")
        } catch (e: Throwable) {
            Log.e(TAG, "attachLocalRenderer FAIL: ${e.message}", e)
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        try {
            renderer.init(eglBase?.eglBaseContext, null)
            remoteRenderer = renderer
            remoteVideoTrackRef?.addSink(renderer)
            Log.d(TAG, "attachRemoteRenderer OK, track ready=${remoteVideoTrackRef != null}")
        } catch (e: Throwable) {
            Log.e(TAG, "attachRemoteRenderer FAIL: ${e.message}", e)
        }
    }

    fun getEglBase(): EglBase? = eglBase

    fun setRemoteSdp(sdp: String, isOffer: Boolean, onRemoteSet: (() -> Unit)? = null) {
        try {
            val type = if (isOffer) SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
            val desc = SessionDescription(type, sdp)
            val observer = object : SdpObserver {
                override fun onCreateSuccess(p0: SessionDescription?) {}
                override fun onCreateFailure(p0: String?) {}
                override fun onSetSuccess() {
                    Log.d(TAG, "setRemoteSdp OK, isOffer=$isOffer")
                    if (isOffer) {
                        createAnswer()
                    }
                    onRemoteSet?.invoke()
                }
                override fun onSetFailure(p0: String?) {
                    Log.e(TAG, "setRemoteSdp FAIL: $p0")
                }
            }
            peerConnection?.setRemoteDescription(observer, desc)
        } catch (e: Throwable) {
            Log.e(TAG, "setRemoteSdp FAIL: ${e.message}", e)
        }
    }

    fun addIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        try {
            peerConnection?.addIceCandidate(
                IceCandidate(sdpMid, sdpMLineIndex, candidate)
            )
        } catch (e: Throwable) {
            Log.e(TAG, "addIceCandidate FAIL: ${e.message}", e)
        }
    }

    private fun createOffer() {
        try {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
            }
            peerConnection?.createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription) {
                    peerConnection?.setLocalDescription(simpleSdpObserver, sdp)
                    val outSdp = if (isVideo) applyBitrateLimit(sdp.description) else sdp.description
                    onLocalSdp(outSdp)
                    Log.d(TAG, "createOffer OK, SDP len=${outSdp.length}")
                }
                override fun onCreateFailure(error: String?) {
                    Log.e(TAG, "createOffer FAIL: $error")
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(error: String?) {}
            }, constraints)
        } catch (e: Throwable) {
            Log.e(TAG, "createOffer FAIL: ${e.message}", e)
        }
    }

    private fun createAnswer() {
        try {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
            }
            peerConnection?.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription) {
                    peerConnection?.setLocalDescription(simpleSdpObserver, sdp)
                    val outSdp = if (isVideo) applyBitrateLimit(sdp.description) else sdp.description
                    onLocalSdp(outSdp)
                    Log.d(TAG, "createAnswer OK, SDP len=${outSdp.length}")
                }
                override fun onCreateFailure(error: String?) {
                    Log.e(TAG, "createAnswer FAIL: $error")
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(error: String?) {}
            }, constraints)
        } catch (e: Throwable) {
            Log.e(TAG, "createAnswer FAIL: ${e.message}", e)
        }
    }

    /**
     * Ограничивает битрейт видео в SDP для более стабильной передачи
     * через мобильные сети. Добавляет/перезаписывает строку `b=AS:<kbps>`
     * в каждой секции m=video.
     */
    private fun applyBitrateLimit(sdp: String): String {
        return try {
            val eol = if (sdp.contains("\r\n")) "\r\n" else "\n"
            val lines = sdp.split(eol)
            val result = ArrayList<String>(lines.size + 4)
            var inVideo = false
            for (line in lines) {
                if (line.startsWith("m=")) {
                    inVideo = line.startsWith("m=video")
                }
                if (inVideo && line.startsWith("b=AS:")) {
                    // пропускаем старое значение, заменим ниже
                    continue
                }
                result.add(line)
                if (inVideo && line.startsWith("m=video")) {
                    result.add("b=AS:$VIDEO_TARGET_BITRATE_KBPS")
                }
            }
            result.joinToString(eol)
        } catch (e: Exception) {
            Log.e(TAG, "applyBitrateLimit: ${e.message}")
            sdp
        }
    }

    private val simpleSdpObserver = object : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) {}
        override fun onSetSuccess() {
            Log.d(TAG, "setLocalDescription OK")
        }
        override fun onCreateFailure(p0: String?) {}
        override fun onSetFailure(p0: String?) {
            Log.e(TAG, "setLocalDescription FAIL: $p0")
        }
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {
            Log.d(TAG, "onSignalingChange: $state")
        }

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            Log.d(TAG, "onIceConnectionChange: $state")
            state?.let { onConnectionState(it) }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) {}

        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
            Log.d(TAG, "onIceGatheringChange: $state")
        }

        override fun onIceCandidate(candidate: IceCandidate?) {
            candidate ?: return
            Log.d(TAG, "onIceCandidate: mid=${candidate.sdpMid} idx=${candidate.sdpMLineIndex}")
            onIceCandidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

        override fun onAddStream(stream: MediaStream?) {}

        override fun onRemoveStream(stream: MediaStream?) {}

        override fun onDataChannel(dc: DataChannel?) {}

        override fun onRenegotiationNeeded() {}

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track() ?: return
            if (track.kind() == "video") {
                remoteVideoTrackRef = track as? VideoTrack
                remoteRenderer?.let { r ->
                    try { remoteVideoTrackRef?.addSink(r) } catch (_: Throwable) {}
                }
                val stream = streams?.firstOrNull() ?: MediaStream(0L)
                onRemoteTrack(track, stream)
                Log.d(TAG, "onAddTrack: video track attached, renderer ready=${remoteRenderer != null}")
            }
        }
    }

    fun dispose() {
        try { videoCapturer?.stopCapture() } catch (_: Exception) {}
        try { videoCapturer?.dispose() } catch (_: Exception) {}
        try { surfaceHelper?.dispose() } catch (_: Exception) {}
        try { videoSource?.dispose() } catch (_: Exception) {}
        try { videoTrack?.dispose() } catch (_: Exception) {}
        try { audioSource?.dispose() } catch (_: Exception) {}
        try { audioTrack?.dispose() } catch (_: Exception) {}
        try { peerConnection?.close() } catch (_: Exception) {}
        try { peerConnection?.dispose() } catch (_: Exception) {}
        try { factory?.dispose() } catch (_: Exception) {}
        try { eglBase?.release() } catch (_: Exception) {}

        videoCapturer = null
        surfaceHelper = null
        videoSource = null
        videoTrack = null
        audioSource = null
        audioTrack = null
        peerConnection = null
        factory = null
        eglBase = null
        remoteRenderer = null
        remoteVideoTrackRef = null
    }
}