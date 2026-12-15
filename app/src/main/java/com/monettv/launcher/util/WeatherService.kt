package com.monettv.launcher.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WeatherInfo(
    val temperatureC: Int,
    val conditionLabel: String,
    val city: String,
    val weatherCode: Int = 0,
    val isDay: Boolean = true
) {
    val formatted: String
        get() = "${temperatureC}° $conditionLabel"
}

object WeatherService {

    suspend fun fetchWeather(cityName: String): WeatherInfo? = withContext(Dispatchers.IO) {
        val cleanCity = cityName.trim().ifBlank { "Jakarta" }
        runCatching {
            val encoded = URLEncoder.encode(cleanCity, "UTF-8")
            val geoJson = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=id&format=json")
                ?: return@runCatching null
            val results = JSONObject(geoJson).optJSONArray("results") ?: return@runCatching null
            if (results.length() == 0) return@runCatching null

            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val resolvedName = first.optString("name", cleanCity)

            val weatherJson = httpGet(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day&timezone=auto"
            ) ?: return@runCatching null

            val current = JSONObject(weatherJson).getJSONObject("current")
            val temp = current.getDouble("temperature_2m").toInt()
            val code = current.getInt("weather_code")
            val isDay = current.optInt("is_day", 1) == 1

            WeatherInfo(
                temperatureC = temp,
                conditionLabel = mapWmoCode(code),
                city = resolvedName,
                weatherCode = code,
                isDay = isDay
            )
        }.getOrNull()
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

    private fun mapWmoCode(code: Int): String = when (code) {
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
