package com.monettv.launcher.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.monettv.launcher.data.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class WeatherInfo(
    val temperatureC: Int,
    val conditionLabel: String,
    val city: String,
    val weatherCode: Int = 0,
    val isDay: Boolean = true
) {
    val formatted: String
        get() = "${temperatureC}° $conditionLabel"

    fun formatted(lang: AppLanguage): String =
        "${temperatureC}° ${WeatherService.localizedCondition(weatherCode, lang)}"
}

object WeatherService {

    private data class DetectedCoords(
        val lat: Double,
        val lon: Double,
        val city: String
    )

    suspend fun fetchWeatherAuto(context: Context, fallbackCity: String = "Jakarta"): WeatherInfo? =
        withContext(Dispatchers.IO) {
            val deviceCoords = getDeviceLocation(context)
            if (deviceCoords != null) {
                val city = resolveCityFromCoords(context, deviceCoords.first, deviceCoords.second)
                    ?.takeIf { it.isNotBlank() }
                    ?: detectLocationFromIp()?.city?.takeIf { it.isNotBlank() }
                    ?: fallbackCity
                fetchByCoords(deviceCoords.first, deviceCoords.second, city)?.let { return@withContext it }
            }

            val ipLoc = detectLocationFromIp()
            if (ipLoc != null) {
                fetchByCoords(ipLoc.lat, ipLoc.lon, ipLoc.city)?.let { return@withContext it }
            }

            fetchWeather(fallbackCity)
        }

    suspend fun fetchWeather(cityName: String): WeatherInfo? = withContext(Dispatchers.IO) {
        val cleanCity = cityName.trim().ifBlank { "Jakarta" }
        runCatching {
            val encoded = URLEncoder.encode(cleanCity, "UTF-8")
            val geoJson = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
                ?: return@runCatching null
            val results = JSONObject(geoJson).optJSONArray("results") ?: return@runCatching null
            if (results.length() == 0) return@runCatching null

            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val resolvedName = first.optString("name", cleanCity)
            fetchByCoords(lat, lon, resolvedName)
        }.getOrNull()
    }

    private fun fetchByCoords(lat: Double, lon: Double, cityLabel: String): WeatherInfo? = runCatching {
        val weatherJson = httpGet(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day&timezone=auto"
        ) ?: return@runCatching null

        val current = JSONObject(weatherJson).getJSONObject("current")
        val temp = current.getDouble("temperature_2m").toInt()
        val code = current.getInt("weather_code")
        val isDay = current.optInt("is_day", 1) == 1

        WeatherInfo(
            temperatureC = temp,
            conditionLabel = localizedCondition(code, AppLanguage.EN),
            city = cityLabel.trim().ifBlank { "Jakarta" },
            weatherCode = code,
            isDay = isDay
        )
    }.getOrNull()

    @SuppressLint("MissingPermission")
    private fun getDeviceLocation(context: Context): Pair<Double, Double>? {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return null

        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@runCatching null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var best: Location? = null
            for (provider in providers) {
                val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
                if (best == null || loc.time > best.time) {
                    best = loc
                }
            }
            best?.let { it.latitude to it.longitude }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun resolveCityFromCoords(context: Context, lat: Double, lon: Double): String? {
        runCatching {
            if (Geocoder.isPresent()) {
                val addresses = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
                val first = addresses?.firstOrNull()
                val name = first?.locality?.takeIf { it.isNotBlank() }
                    ?: first?.subAdminArea?.takeIf { it.isNotBlank() }
                    ?: first?.adminArea?.takeIf { it.isNotBlank() }
                if (!name.isNullOrBlank()) return name
            }
        }
        return runCatching {
            val json = httpGet(
                "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=$lat&longitude=$lon&localityLanguage=id"
            ) ?: return@runCatching null
            val obj = JSONObject(json)
            obj.optString("city").takeIf { it.isNotBlank() }
                ?: obj.optString("locality").takeIf { it.isNotBlank() }
                ?: obj.optString("principalSubdivision").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun detectLocationFromIp(): DetectedCoords? {
        runCatching {
            val body = httpGet("https://ipwho.is/") ?: return@runCatching
            val obj = JSONObject(body)
            if (obj.optBoolean("success", false)) {
                val lat = obj.optDouble("latitude", Double.NaN)
                val lon = obj.optDouble("longitude", Double.NaN)
                val city = obj.optString("city").takeIf { it.isNotBlank() }
                    ?: obj.optString("region").takeIf { it.isNotBlank() }
                if (!lat.isNaN() && !lon.isNaN() && !city.isNullOrBlank()) {
                    return DetectedCoords(lat, lon, city)
                }
            }
        }
        runCatching {
            val body = httpGet("https://get.geojs.io/v1/ip/geo.json") ?: return@runCatching
            val obj = JSONObject(body)
            val lat = obj.optString("latitude").toDoubleOrNull()
            val lon = obj.optString("longitude").toDoubleOrNull()
            val city = obj.optString("city").takeIf { it.isNotBlank() }
                ?: obj.optString("region").takeIf { it.isNotBlank() }
            if (lat != null && lon != null && !city.isNullOrBlank()) {
                return DetectedCoords(lat, lon, city)
            }
        }
        runCatching {
            val body = httpGet("https://ipapi.co/json/") ?: return@runCatching
            val obj = JSONObject(body)
            val lat = obj.optDouble("latitude", Double.NaN)
            val lon = obj.optDouble("longitude", Double.NaN)
            val city = obj.optString("city").takeIf { it.isNotBlank() }
                ?: obj.optString("region").takeIf { it.isNotBlank() }
            if (!lat.isNaN() && !lon.isNaN() && !city.isNullOrBlank()) {
                return DetectedCoords(lat, lon, city)
            }
        }
        return null
    }

    private fun httpGet(urlStr: String): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            requestMethod = "GET"
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }

    fun localizedCondition(code: Int, lang: AppLanguage): String = if (lang == AppLanguage.EN) {
        when (code) {
            0 -> "Clear"
            1, 2 -> "Partly Cloudy"
            3 -> "Cloudy"
            45, 48 -> "Foggy"
            51, 53, 55, 56, 57 -> "Drizzle"
            61, 63, 65, 66, 67 -> "Rain"
            71, 73, 75, 77 -> "Snow"
            80, 81, 82 -> "Heavy Rain"
            95, 96, 99 -> "Thunderstorm"
            else -> "Cloudy"
        }
    } else {
        when (code) {
            0 -> "Cerah"
            1, 2 -> "Cerah Berawan"
            3 -> "Berawan"
            45, 48 -> "Berkabut"
            51, 53, 55, 56, 57 -> "Gerimis"
            61, 63, 65, 66, 67 -> "Hujan"
            71, 73, 75, 77 -> "Salju"
            80, 81, 82 -> "Hujan Deras"
            95, 96, 99 -> "Badai Petir"
            else -> "Berawan"
        }
    }
}
