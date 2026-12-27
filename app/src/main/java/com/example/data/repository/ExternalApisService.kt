package com.example.data.repository

import com.example.data.model.CurrencyQuote
import com.example.data.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Real zero-key public APIs:
 * - Weather & geocoding via Open-Meteo (https://open-meteo.com)
 * - Currency exchange rates via Frankfurter / ECB (https://frankfurter.app)
 */
class ExternalApisService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchWeatherByCity(city: String): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(city.trim(), "UTF-8")
            val geoReq = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
                .build()
            val geoBody = client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(Exception("Geocoding failed (${resp.code})"))
                resp.body?.string().orEmpty()
            }
            val geoJson = JSONObject(geoBody)
            val results = geoJson.optJSONArray("results")
            if (results == null || results.length() == 0) {
                return@withContext Result.failure(Exception("City \"$city\" not found."))
            }
            val place = results.getJSONObject(0)
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")
            val resolvedName = place.optString("name", city)
            fetchWeatherByCoords(lat, lon, resolvedName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchWeatherByCoords(
        latitude: Double,
        longitude: Double,
        cityLabel: String = "Current Location"
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        try {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
            val req = Request.Builder().url(url).build()
            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext Result.failure(Exception("Weather API failed (${resp.code})"))
                resp.body?.string().orEmpty()
            }
            val current = JSONObject(body).getJSONObject("current")
            val code = current.optInt("weather_code", 0)
            Result.success(
                WeatherSnapshot(
                    city = cityLabel,
                    temperatureC = current.optDouble("temperature_2m", 0.0),
                    feelsLikeC = current.optDouble("apparent_temperature", 0.0),
                    humidityPercent = current.optInt("relative_humidity_2m", 0),
                    windKmh = current.optDouble("wind_speed_10m", 0.0),
                    condition = wmoCodeLabel(code),
                    isLive = true
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun convertCurrency(from: String, to: String, amount: Double): Result<Pair<Double, CurrencyQuote>> =
        withContext(Dispatchers.IO) {
            try {
                val base = from.uppercase().trim()
                val target = to.uppercase().trim()
                if (base == target) {
                    return@withContext Result.success(amount to CurrencyQuote(base, target, 1.0, "Today", true))
                }
                val req = Request.Builder()
                    .url("https://api.frankfurter.app/latest?from=$base&to=$target")
                    .build()
                val body = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext Result.failure(Exception("Rate lookup failed (${resp.code})"))
                    resp.body?.string().orEmpty()
                }
                val json = JSONObject(body)
                val rates = json.getJSONObject("rates")
                val rate = rates.getDouble(target)
                val date = json.optString("date", "Latest")
                Result.success((amount * rate) to CurrencyQuote(base, target, rate, date, true))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun wmoCodeLabel(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light drizzle"
        61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snowfall"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Moderate weather"
    }
}
