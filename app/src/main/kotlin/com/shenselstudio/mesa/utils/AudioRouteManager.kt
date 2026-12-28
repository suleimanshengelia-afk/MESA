package com.shenselstudio.mesa.utils

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class AudioRoute { EARPIECE, SPEAKER, WIRED_HEADSET, BLUETOOTH }

object AudioRouteManager {
    private var audioManager: AudioManager? = null

    var currentRoute by mutableStateOf(AudioRoute.EARPIECE)
        private set
    var isSpeakerOn by mutableStateOf(false)
        private set
    var isMicMuted by mutableStateOf(false)
        private set
    var isWiredConnected by mutableStateOf(false)
        private set
    var isBluetoothConnected by mutableStateOf(false)
        private set
    var isFrontCamera by mutableStateOf(true)
        private set

    fun init(context: Context) {
        val am = context.applicationContext
            .getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager = am
        refreshDevices()
    }

    fun startCall(isVideo: Boolean) {
        val am = audioManager ?: return
        try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
        } catch (_: Exception) {}
        refreshDevices()
        when {
            isWiredConnected -> setRoute(AudioRoute.WIRED_HEADSET)
            isBluetoothConnected -> setRoute(AudioRoute.BLUETOOTH)
            isVideo -> setRoute(AudioRoute.SPEAKER)
            else -> setRoute(AudioRoute.EARPIECE)
        }
    }

    fun endCall() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                run {
                    am.isSpeakerphoneOn = false
                    am.stopBluetoothSco()
                }
            }
            am.isMicrophoneMute = false
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {}
        isSpeakerOn = false
        isMicMuted = false
        isFrontCamera = true
        currentRoute = AudioRoute.EARPIECE
    }

    fun refreshDevices() {
        val am = audioManager ?: return
        var wired = false
        var bt = false
        try {
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            for (d in devices) {
                when (d.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_USB_DEVICE -> wired = true
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_BLE_SPEAKER -> bt = true
                }
            }
        } catch (e: Exception) {
            Log.e("AudioRoute", "refreshDevices: ${e.message}")
        }
        isWiredConnected = wired
        isBluetoothConnected = bt
    }

    fun toggleSpeaker() {
        val next = when (currentRoute) {
            AudioRoute.SPEAKER -> when {
                isWiredConnected -> AudioRoute.WIRED_HEADSET
                isBluetoothConnected -> AudioRoute.BLUETOOTH
                else -> AudioRoute.EARPIECE
            }
            else -> AudioRoute.SPEAKER
        }
        setRoute(next)
    }

    fun cycleRoute() {
        val next = when (currentRoute) {
            AudioRoute.EARPIECE ->
                if (isBluetoothConnected) AudioRoute.BLUETOOTH
                else if (isWiredConnected) AudioRoute.WIRED_HEADSET
                else AudioRoute.SPEAKER
            AudioRoute.SPEAKER -> when {
                isBluetoothConnected -> AudioRoute.BLUETOOTH
                isWiredConnected -> AudioRoute.WIRED_HEADSET
                else -> AudioRoute.EARPIECE
            }
            AudioRoute.WIRED_HEADSET -> when {
                isBluetoothConnected -> AudioRoute.BLUETOOTH
                else -> AudioRoute.SPEAKER
            }
            AudioRoute.BLUETOOTH -> when {
                isWiredConnected -> AudioRoute.WIRED_HEADSET
                else -> AudioRoute.SPEAKER
            }
        }
        setRoute(next)
    }

    private fun setRoute(route: AudioRoute) {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = when (route) {
                    AudioRoute.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    AudioRoute.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                    AudioRoute.WIRED_HEADSET -> AudioDeviceInfo.TYPE_WIRED_HEADSET
                    AudioRoute.BLUETOOTH -> AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
                val dev = am.availableCommunicationDevices.firstOrNull {
                    it.type == targetType ||
                        (route == AudioRoute.WIRED_HEADSET && (
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                                it.type == AudioDeviceInfo.TYPE_USB_DEVICE
                            )) ||
                        (route == AudioRoute.BLUETOOTH && (
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                            ))
                }
                if (dev != null) {
                    am.setCommunicationDevice(dev)
                } else {
                    am.clearCommunicationDevice()
                }
                @Suppress("DEPRECATION")
                run { am.isSpeakerphoneOn = (route == AudioRoute.SPEAKER) }
            } else {
                @Suppress("DEPRECATION")
                run {
                    when (route) {
                        AudioRoute.SPEAKER -> {
                            am.stopBluetoothSco()
                            am.isSpeakerphoneOn = true
                        }
                        AudioRoute.EARPIECE -> {
                            am.stopBluetoothSco()
                            am.isSpeakerphoneOn = false
                        }
                        AudioRoute.WIRED_HEADSET -> {
                            am.stopBluetoothSco()
                            am.isSpeakerphoneOn = false
                        }
                        AudioRoute.BLUETOOTH -> {
                            am.isSpeakerphoneOn = false
                            try {
                                am.startBluetoothSco()
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
            isSpeakerOn = route == AudioRoute.SPEAKER
            currentRoute = route
        } catch (e: Exception) {
            Log.e("AudioRoute", "setRoute($route): ${e.message}")
        }
    }

    fun toggleMic() {
        val am = audioManager ?: return
        try {
            val next = !isMicMuted
            am.isMicrophoneMute = next
            isMicMuted = next
        } catch (e: Exception) {
            Log.e("AudioRoute", "toggleMic: ${e.message}")
        }
    }

    fun flipCamera() {
        isFrontCamera = !isFrontCamera
    }
}
