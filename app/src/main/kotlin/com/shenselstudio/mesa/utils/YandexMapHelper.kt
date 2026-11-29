package com.shenselstudio.mesa.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale

object YandexMapHelper {
    private const val YANDEX_MAPS_BASE = "https://yandex.ru/maps/"

    // Статические карты OpenStreetMap — бесплатно, без ключа
    private const val OSM_STATIC = "https://staticmap.openstreetmap.de/staticmap.php"

    fun getLastKnownLocation(context: Context): Location? {
        if (ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) return null

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var best: Location? = null
        listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).forEach { p ->
            try {
                val loc = lm.getLastKnownLocation(p) ?: return@forEach
                if (best == null || loc.time > best!!.time) best = loc
            } catch (_: Exception) {}
        }
        return best
    }

    fun formatGeoUri(lat: Double, lon: Double): String =
        String.format(Locale.US, "geo:%f,%f", lat, lon)

    fun parseGeoUri(text: String): Pair<Double, Double>? {
        if (!text.startsWith("geo:")) return null
        val parts = text.removePrefix("geo:").split(",")
        if (parts.size != 2) return null
        return try {
            parts[0].toDouble() to parts[1].toDouble()
        } catch (_: Exception) { null }
    }

    /**
     * Статическая карта OSM. Работает бесплатно, без API-ключа.
     * Размер 450x300 — как у старого Яндекса, чтобы UI не менялся.
     */
    fun buildStaticMapUrl(lat: Double, lon: Double, zoom: Int = 15): String {
        val center = String.format(Locale.US, "%f,%f", lat, lon)
        val marker = String.format(Locale.US, "%f,%f,red-pushpin", lat, lon)
        return "$OSM_STATIC?center=$center&zoom=$zoom&size=450x300&maptype=mapnik&markers=$marker"
    }

    fun buildYandexMapsLink(lat: Double, lon: Double): String {
        val pt = String.format(Locale.US, "%f,%f", lon, lat)
        return "$YANDEX_MAPS_BASE?pt=$pt&z=17&l=map"
    }
}