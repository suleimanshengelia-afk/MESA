package com.shenselstudio.mesa.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class CallDirection { OUTGOING, INCOMING }
enum class CallKind { AUDIO, VIDEO }
enum class CallStatus { RINGING, CONNECTING, ACTIVE, ENDED, DECLINED, MISSED, CANCELED }

data class ActiveCall(
    val callId: String,
    val peerId: Int,
    val peerName: String,
    val peerPhone: String,
    val peerAvatar: String?,
    val direction: CallDirection,
    val type: CallKind,
    val status: CallStatus,
    val startedAtMs: Long = System.currentTimeMillis(),
    val connectedAtMs: Long? = null
)

object CallManager {
    var activeCall by mutableStateOf<ActiveCall?>(null)
        private set

    fun set(call: ActiveCall?) { activeCall = call }

    fun update(transform: (ActiveCall) -> ActiveCall) {
        activeCall = activeCall?.let(transform)
    }

    fun clear() { activeCall = null }
}