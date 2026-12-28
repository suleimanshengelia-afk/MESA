package com.shenselstudio.mesa.ui.screens

import android.content.Context
import android.os.PowerManager
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.*
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import com.shenselstudio.mesa.utils.AudioRoute
import com.shenselstudio.mesa.utils.AudioRouteManager
import com.shenselstudio.mesa.utils.CallSounds
import kotlinx.coroutines.delay
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

private const val CALL_TAG = "CallScreen"

@Composable
fun CallScreen(
    call: ActiveCall,
    isInPipMode: Boolean = false,
    onCancel: () -> Unit,
    onAccept: () -> Unit,
    onEnd: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isVideo = call.type == CallKind.VIDEO

    val currentRoute = AudioRouteManager.currentRoute
    val isMicMuted = AudioRouteManager.isMicMuted

    DisposableEffect(isVideo) {
        if (isVideo) view.keepScreenOn = true
        onDispose { if (isVideo) view.keepScreenOn = false }
    }

    DisposableEffect(isVideo) {
        var wakeLock: PowerManager.WakeLock? = null
        if (!isVideo) {
            try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (pm != null) {
                    @Suppress("DEPRECATION")
                    wakeLock = pm.newWakeLock(
                        PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                        "MESA::ProximityLock"
                    )
                    wakeLock?.setReferenceCounted(false)
                    wakeLock?.acquire(2 * 60 * 60 * 1000L)
                }
            } catch (e: Exception) {
                Log.e(CALL_TAG, "proximity acquire: ${e.message}")
            }
        }
        onDispose {
            try {
                if (wakeLock?.isHeld == true) wakeLock?.release()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(call.callId) {
        AudioRouteManager.init(context)
        AudioRouteManager.startCall(isVideo)
    }

    LaunchedEffect(call.status) {
        when (call.status) {
            CallStatus.RINGING -> {
                if (call.direction == CallDirection.OUTGOING) CallSounds.startOutgoing()
                else CallSounds.startIncoming(context)
            }
            CallStatus.CONNECTING -> { CallSounds.stopAll(); CallSounds.playConnected() }
            CallStatus.DECLINED, CallStatus.CANCELED,
            CallStatus.MISSED, CallStatus.ENDED -> CallSounds.playEnd()
            else -> {}
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            CallSounds.stopAll()
            AudioRouteManager.endCall()
        }
    }

    var elapsedSec by remember { mutableStateOf(0) }
    LaunchedEffect(call.status, call.connectedAtMs) {
        if (call.status == CallStatus.ACTIVE || call.status == CallStatus.CONNECTING) {
            val base = call.connectedAtMs ?: System.currentTimeMillis()
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - base) / 1000).toInt()
                delay(500)
            }
        }
    }

    val localRenderer = remember(isVideo, call.callId) {
        if (!isVideo) null
        else SurfaceViewRenderer(context).apply {
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
            setMirror(true)
        }
    }
    val remoteRenderer = remember(isVideo, call.callId) {
        if (!isVideo) null
        else SurfaceViewRenderer(context).apply {
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
        }
    }

    var renderersAttached by remember(call.callId) { mutableStateOf(false) }
    LaunchedEffect(isVideo, call.callId) {
        if (!isVideo || renderersAttached) return@LaunchedEffect
        var attempts = 0
        while (CallSignalingManager.getEglBase() == null && attempts < 100) {
            delay(100); attempts++
        }
        val egl = CallSignalingManager.getEglBase()
        if (egl == null) { Log.e(CALL_TAG, "eglBase не появился"); return@LaunchedEffect }
        try {
            localRenderer?.let { CallSignalingManager.attachLocalRenderer(it) }
            remoteRenderer?.let { CallSignalingManager.attachRemoteRenderer(it) }
            renderersAttached = true
        } catch (e: Throwable) { Log.e(CALL_TAG, "attachRenderers FAIL: ${e.message}", e) }
    }

    DisposableEffect(call.callId) {
        var released = false
        onDispose {
            if (released) return@onDispose
            released = true
            try { localRenderer?.release() } catch (_: Exception) {}
            try { remoteRenderer?.release() } catch (_: Exception) {}
        }
    }

    val showRemoteVideo = isVideo && remoteRenderer != null &&
        (call.status == CallStatus.ACTIVE || (isInPipMode && call.status == CallStatus.CONNECTING))

    Box(
        modifier = Modifier.fillMaxSize().background(PurpleBackground)
    ) {
        if (showRemoteVideo) {
            AndroidView(factory = { remoteRenderer!! }, modifier = Modifier.fillMaxSize())
        }

        if (!isInPipMode) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(60.dp))

                if (!isVideo || call.status != CallStatus.ACTIVE) {
                    AvatarImage(
                        url = call.peerAvatar,
                        name = call.peerName.ifBlank { call.peerPhone },
                        size = 160.dp
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        call.peerName.ifBlank { call.peerPhone },
                        color = LightText,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(call.peerPhone, color = LightText.copy(alpha = 0.7f), fontSize = 16.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))

                val statusText = when (call.status) {
                    CallStatus.RINGING -> if (call.direction == CallDirection.OUTGOING) stringResource(id = R.string.call_status_calling) else stringResource(id = R.string.call_status_incoming)
                    CallStatus.CONNECTING -> stringResource(id = R.string.call_status_connecting)
                    CallStatus.ACTIVE -> formatCallDuration(elapsedSec)
                    CallStatus.DECLINED -> stringResource(id = R.string.call_status_declined)
                    CallStatus.CANCELED -> stringResource(id = R.string.call_status_canceled)
                    CallStatus.MISSED -> stringResource(id = R.string.call_status_missed)
                    CallStatus.ENDED -> stringResource(id = R.string.call_status_ended, formatCallDuration(elapsedSec))
                }
                Text(statusText, color = MintGreen, fontSize = 18.sp, fontWeight = FontWeight.Medium)

                Spacer(modifier = Modifier.weight(1f))

                val controlsEnabled = call.status == CallStatus.ACTIVE || call.status == CallStatus.CONNECTING
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallRoundToggle(
                        icon = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        active = !isMicMuted,
                        enabled = controlsEnabled,
                        onClick = { AudioRouteManager.toggleMic() }
                    )
                    SmallRoundToggle(
                        icon = when (currentRoute) {
                            AudioRoute.SPEAKER -> Icons.Default.VolumeUp
                            AudioRoute.WIRED_HEADSET -> Icons.Default.Headset
                            AudioRoute.BLUETOOTH -> Icons.Default.Bluetooth
                            AudioRoute.EARPIECE -> Icons.Default.VolumeDown
                        },
                        active = currentRoute == AudioRoute.SPEAKER,
                        enabled = controlsEnabled,
                        onClick = { AudioRouteManager.cycleRoute() }
                    )
                    if (isVideo) {
                        SmallRoundToggle(
                            icon = Icons.Default.Cameraswitch,
                            active = true,
                            enabled = controlsEnabled,
                            onClick = { CallSignalingManager.switchCamera() }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                if (call.status == CallStatus.RINGING && call.direction == CallDirection.INCOMING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BigRoundButton(
                            icon = Icons.Default.CallEnd,
                            background = Color(0xFFE53935),
                            contentColor = Color.White,
                            label = stringResource(id = R.string.call_decline_btn),
                            onClick = onCancel
                        )
                        BigRoundButton(
                            icon = Icons.Default.Call,
                            background = Color(0xFF43A047),
                            contentColor = Color.White,
                            label = stringResource(id = R.string.call_answer_btn),
                            onClick = onAccept
                        )
                    }
                } else {
                    val endLabel = if (call.status == CallStatus.RINGING && call.direction == CallDirection.OUTGOING) {
                        stringResource(id = R.string.call_cancel_btn)
                    } else {
                        stringResource(id = R.string.call_end_btn)
                    }
                    BigRoundButton(
                        icon = Icons.Default.CallEnd,
                        background = Color(0xFFE53935),
                        contentColor = Color.White,
                        label = endLabel,
                        onClick = onEnd
                    )
                }
                Spacer(modifier = Modifier.height(40.dp))
            }

            if (isVideo && localRenderer != null && renderersAttached) {
                AndroidView(
                    factory = { localRenderer },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 60.dp, end = 16.dp)
                        .size(width = 120.dp, height = 160.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
    }
}

@Composable
private fun SmallRoundToggle(
    icon: ImageVector, active: Boolean, enabled: Boolean, onClick: () -> Unit
) {
    val bg = if (active) MintGreen else SurfaceGray
    val tint = if (active) DarkText else if (enabled) MintGreen else MintGreen.copy(alpha = 0.35f)
    Box(
        modifier = Modifier.size(56.dp).clip(CircleShape).background(bg)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp)) }
}

@Composable
private fun BigRoundButton(
    icon: ImageVector, background: Color, contentColor: Color, label: String, onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(80.dp).clip(CircleShape).background(background)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) { Icon(icon, label, tint = contentColor, modifier = Modifier.size(34.dp)) }
        Spacer(modifier = Modifier.height(10.dp))
        Text(label, color = LightText.copy(alpha = 0.75f), fontSize = 14.sp)
    }
}

private fun formatCallDuration(sec: Int): String {
    val m = sec / 60; val s = sec % 60
    return "%02d:%02d".format(m, s)
}
