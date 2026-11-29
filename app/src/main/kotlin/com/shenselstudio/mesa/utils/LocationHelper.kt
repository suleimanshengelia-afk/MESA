package com.shenselstudio.mesa.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale

object LocationHelper {
    /**
     * Возвращает последнее известное местоположение.
     * Сначала пробует GPS, потом NETWORK, потом PASSIVE.
     */
    fun getLastKnownLocation(context: Context): Location? {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )

        var best: Location? = null
        for (p in providers) {
            try {
                val loc = lm.getLastKnownLocation(p) ?: continue
                if (best == null || loc.time > best!!.time) {
                    best = loc
                }
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
        return best
    }

    /** Форматирует координаты для отправки. */
    fun formatCoordinates(location: Location): String {
        return "📍 Моё местоположение: https://maps.google.com/?q=${location.latitude},${location.longitude}"
    }

    // ==================== Обёртки над YandexMapHelper ====================
    // Эти методы делегируют в YandexMapHelper, чтобы не дублировать код.

    /** Формирует geo-строку для хранения в тексте сообщения. */
    fun formatGeoUri(lat: Double, lon: Double): String =
        YandexMapHelper.formatGeoUri(lat, lon)

    /** Парсит geo-строку. Возвращает Pair(lat, lon) или null. */
    fun parseGeoUri(text: String): Pair<Double, Double>? =
        YandexMapHelper.parseGeoUri(text)

    /** Ссылка на статическую карту Яндекс.Карт. */
    fun buildStaticMapUrl(lat: Double, lon: Double, zoom: Int = 16): String =
        YandexMapHelper.buildStaticMapUrl(lat, lon, zoom)

    /** Ссылка на Яндекс.Карты для открытия. */
    fun buildYandexMapsLink(lat: Double, lon: Double): String =
        YandexMapHelper.buildYandexMapsLink(lat, lon)
}