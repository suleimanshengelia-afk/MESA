package com.shenselstudio.mesa.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.TelephonyManager

/**
 * Определяет текущее состояние сети: подключение, Wi-Fi / мобильный,
 * и находится ли устройство в роуминге.
 */
object NetworkUtils {

    data class NetState(
        val isConnected: Boolean,
        val isWifi: Boolean,
        val isRoaming: Boolean
    )

    fun current(context: Context): NetState {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                    as? ConnectivityManager
                ?: return NetState(false, false, false)

            val network = cm.activeNetwork
                ?: return NetState(false, false, false)

            val caps = cm.getNetworkCapabilities(network)
                ?: return NetState(false, false, false)

            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val isConnected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

            var isRoaming = false
            if (isCellular) {
                try {
                    val tm = context.getSystemService(Context.TELEPHONY_SERVICE)
                            as? TelephonyManager
                    isRoaming = tm?.isNetworkRoaming == true
                } catch (_: Exception) {}
            }

            NetState(isConnected = isConnected, isWifi = isWifi, isRoaming = isRoaming)
        } catch (_: Exception) {
            NetState(false, false, false)
        }
    }
}