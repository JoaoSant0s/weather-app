package com.joaosant0s.weatherapp.core.data

import android.content.Context
import com.joaosant0s.weatherapp.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Provider DTOs never escape this module. Cached files retain their original fetch time. */
class OpenMeteoRepository(context: Context) : ForecastRepository {
    private val directory = File(context.filesDir, "forecasts").apply { mkdirs() }
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build()
    private fun key(place: Place, type: String) = "${place.latitude}_${place.longitude}_$type.json"
    private fun source(root: JSONObject, model: String) = Provenance("Open-Meteo", model, Instant.ofEpochSecond(root.getLong("_fetched")))
    private suspend fun request(url: String): JSONObject = withContext(Dispatchers.IO) {
        var latest: IOException = IOException("Request failed")
        for (attempt in 0..2) {
            var waitMs = (700L shl attempt) + Random.nextLong(300)
            try {
                client.newCall(Request.Builder().url(url).header("User-Agent", "Atmos-Android/0.1").build()).execute().use { response ->
                    if (response.isSuccessful) return@withContext JSONObject(response.body?.string() ?: throw IOException("Empty response"))
                    val message = response.body?.string()?.let { runCatching { JSONObject(it).optString("reason") }.getOrNull() }
                    latest = IOException("HTTP ${response.code}: ${message?.takeIf { it.isNotBlank() } ?: response.message}")
                    if (!canRetry(response.code)) throw PermanentRequestException(latest.message ?: "Invalid request")
                    val retrySeconds = response.header("Retry-After")?.toLongOrNull()
                    if (retrySeconds != null) {
                        // Do not retry before a long server deadline. Let the user retry later.
                        if (retrySeconds > 30) throw PermanentRequestException("Provider rate limit. Retry after $retrySeconds seconds.")
                        waitMs = maxOf(waitMs, retrySeconds * 1000)
                    }
                }
            } catch (e: PermanentRequestException) { throw e }
            catch (e: IOException) { latest = e }
            if (attempt < 2) delay(waitMs)
        }
        throw latest
    }
    private class PermanentRequestException(message: String) : IOException(message)
    private fun url(host: String, path: String, params: Map<String, String>): String = "https://$host/$path".toHttpUrl().newBuilder().apply {
        params.forEach { (key, value) -> addQueryParameter(key, value) }
    }.build().toString()
    private fun params(place: Place) = mapOf("latitude" to place.latitude.toString(), "longitude" to place.longitude.toString(), "timezone" to "auto", "timeformat" to "unixtime")
    private suspend fun write(place: Place, type: String, root: JSONObject) = withContext(Dispatchers.IO) {
        root.put("_fetched", Instant.now().epochSecond)
        val destination = File(directory, key(place, type))
        val temporary = File(directory, "${destination.name}.tmp")
        temporary.writeText(root.toString())
        if (!temporary.renameTo(destination)) { destination.writeText(root.toString()); temporary.delete() }
    }
    private suspend fun read(place: Place, type: String) = withContext(Dispatchers.IO) {
        runCatching { JSONObject(File(directory, key(place, type)).readText()) }.getOrNull()
    }
    override suspend fun loadWeather(place: Place, model: ForecastModel): WeatherData {
        val base = listOf(Metrics.temperature, Metrics.feelsLike, Metrics.condition, Metrics.daylight, Metrics.wind, Metrics.windDirection, Metrics.humidity, Metrics.rain)
        val root = request(url("api.open-meteo.com", "v1/forecast", params(place) + mapOf(
            "current" to base.joinToString(",") { it.id },
            "hourly" to (base + Metrics.probability).joinToString(",") { it.id },
            "daily" to "temperature_2m_min,temperature_2m_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,uv_index_max,wind_direction_10m_dominant,weather_code",
            "forecast_days" to "7", "models" to model.apiName, "wind_speed_unit" to "kmh"
        )))
        write(place, "weather_${model.name}", root)
        return parseWeather(root, model)
    }
    override suspend fun loadAir(place: Place): AirData {
        val root = request(url("air-quality-api.open-meteo.com", "v1/air-quality", params(place) + mapOf(
            "current" to "us_aqi,pm2_5", "hourly" to "us_aqi,pm2_5", "forecast_days" to "7"
        )))
        write(place, "air", root)
        return parseAir(root)
    }
    override suspend fun cachedWeather(place: Place, model: ForecastModel) = read(place, "weather_${model.name}")?.let { runCatching { parseWeather(it, model) }.getOrNull() }
    override suspend fun cachedAir(place: Place) = read(place, "air")?.let { runCatching { parseAir(it) }.getOrNull() }
    private fun number(obj: JSONObject, name: String): Double? = obj.optDouble(name).takeIf { it.isFinite() }
    private fun number(array: JSONArray?, index: Int): Double? = array?.optDouble(index)?.takeIf { it.isFinite() }
    private fun valid(metric: MetricDefinition, value: Double): Boolean = when (metric.id) {
        Metrics.humidity.id, Metrics.probability.id -> value in 0.0..100.0
        Metrics.windDirection.id -> value in 0.0..360.0
        Metrics.daylight.id -> value == 0.0 || value == 1.0
        Metrics.wind.id, Metrics.rain.id, Metrics.aqi.id, Metrics.pm25.id, Metrics.uv.id -> value >= 0
        else -> true
    }
    private fun current(root: JSONObject, metrics: List<MetricDefinition>, source: Provenance): List<Sample> {
        val obj = root.optJSONObject("current") ?: return emptyList()
        val instant = Instant.ofEpochSecond(obj.getLong("time"))
        return metrics.mapNotNull { metric -> number(obj, metric.id)?.takeIf { valid(metric, it) }?.let {
            Sample(metric.id, it, instant, obj.optInt("interval", 3600), source)
        } }
    }
    private fun hourly(root: JSONObject, metrics: List<MetricDefinition>, source: Provenance): List<Sample> {
        val obj = root.optJSONObject("hourly") ?: return emptyList()
        val times = obj.optJSONArray("time") ?: return emptyList()
        return (0 until times.length()).flatMap { i -> metrics.mapNotNull { metric ->
            number(obj.optJSONArray(metric.id), i)?.takeIf { valid(metric, it) }?.let {
                Sample(metric.id, it, Instant.ofEpochSecond(times.getLong(i)), 3600, source)
            }
        } }
    }
    private fun parseWeather(root: JSONObject, model: ForecastModel): WeatherData {
        val src = source(root, model.label)
        val metrics = listOf(Metrics.temperature, Metrics.feelsLike, Metrics.condition, Metrics.daylight, Metrics.wind, Metrics.windDirection, Metrics.humidity, Metrics.rain, Metrics.probability)
        val timezone = root.optString("timezone", "UTC")
        val daily = root.optJSONObject("daily")
        val times = daily?.optJSONArray("time") ?: JSONArray()
        val days = (0 until times.length()).map { i ->
            fun value(name: String) = number(daily?.optJSONArray(name), i)
            DailyForecast(Instant.ofEpochSecond(times.getLong(i)).atZone(java.time.ZoneId.of(timezone)).toLocalDate().toString(),
                value("temperature_2m_min"), value("temperature_2m_max"), value("precipitation_sum"),
                value("precipitation_probability_max"), value("wind_speed_10m_max"), value("uv_index_max"), value("wind_direction_10m_dominant"), value("weather_code"))
        }
        return WeatherData(current(root, metrics, src), hourly(root, metrics, src), days, timezone, src)
    }
    private fun parseAir(root: JSONObject): AirData {
        val src = source(root, "CAMS")
        val metrics = listOf(Metrics.aqi, Metrics.pm25)
        return AirData(current(root, metrics, src), hourly(root, metrics, src), src)
    }
    override suspend fun search(query: String): List<Place> {
        val root = request(url("geocoding-api.open-meteo.com", "v1/search", mapOf("name" to query, "count" to "8", "language" to "en", "format" to "json")))
        val results = root.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).map { i -> results.getJSONObject(i).let { obj ->
            Place(listOf(obj.getString("name"), obj.optString("admin1"), obj.optString("country")).filter { it.isNotBlank() }.distinct().joinToString(", "), obj.getDouble("latitude"), obj.getDouble("longitude"), obj.optString("timezone", "auto"))
        } }
    }
}
