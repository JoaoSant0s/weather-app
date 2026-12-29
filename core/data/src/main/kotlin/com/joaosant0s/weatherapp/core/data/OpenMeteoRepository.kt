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
import java.time.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.math.*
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
    // A canceled refresh must never recreate a file after deletion has verified the directory.
    private val cacheLock = Any()

    fun forecastBytes(): Long? = synchronized(cacheLock) {
        directory.listFiles()?.sumOf { it.length() }
    }

    fun deleteAndVerifyForecasts(): Boolean = synchronized(cacheLock) {
        val files = directory.listFiles() ?: return@synchronized false
        var deleted = true
        for (file in files) {
            if (!file.isFile || !file.delete()) deleted = false
        }
        deleted && directory.listFiles()?.isEmpty() == true
    }

    private suspend fun write(place: Place, type: String, root: JSONObject) = withContext(Dispatchers.IO) {
        synchronized(cacheLock) {
            coroutineContext.ensureActive()
            root.put("_fetched", Instant.now().epochSecond)
            val destination = File(directory, key(place, type))
            val temporary = File(directory, "${destination.name}.tmp")
            temporary.writeText(root.toString())
            if (!temporary.renameTo(destination)) { destination.writeText(root.toString()); temporary.delete() }
        }
    }
    private suspend fun read(place: Place, type: String) = withContext(Dispatchers.IO) {
        runCatching { JSONObject(File(directory, key(place, type)).readText()) }.getOrNull()
    }
    override suspend fun loadWeather(place: Place, model: ForecastModel): WeatherData {
        val base = listOf(Metrics.temperature, Metrics.feelsLike, Metrics.condition, Metrics.daylight, Metrics.wind, Metrics.windDirection, Metrics.humidity, Metrics.rain)
        val root = request(url("api.open-meteo.com", "v1/forecast", params(place) + mapOf(
            "current" to base.joinToString(",") { it.id },
            "hourly" to (base + Metrics.probability + Metrics.uv).joinToString(",") { it.id },
            "daily" to "temperature_2m_min,temperature_2m_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,uv_index_max,wind_direction_10m_dominant,weather_code",
            "forecast_days" to "7", "models" to model.apiName, "wind_speed_unit" to "kmh"
        )))
        write(place, "weather_${model.name}", root)
        return parseWeather(root, model)
    }
    override suspend fun loadAir(place: Place) = loadAir(place, false)
    suspend fun loadAir(place: Place, global: Boolean): AirData {
        val root = request(url("air-quality-api.open-meteo.com", "v1/air-quality", params(place) + mapOf(
            "domains" to if (global) "cams_global" else "auto",
            "current" to "us_aqi,pm2_5", "hourly" to "us_aqi,pm2_5,uv_index", "forecast_days" to "7"
        )))
        write(place, if (global) "air_global" else "air", root)
        return parseAir(root, global)
    }
    override suspend fun cachedWeather(place: Place, model: ForecastModel) = read(place, "weather_${model.name}")?.let { runCatching { parseWeather(it, model) }.getOrNull() }
    suspend fun cachedGlobalAir(place: Place) = read(place, "air_global")?.let { runCatching { parseAir(it, true) }.getOrNull() }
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
        val metrics = listOf(Metrics.temperature, Metrics.feelsLike, Metrics.condition, Metrics.daylight, Metrics.wind, Metrics.windDirection, Metrics.humidity, Metrics.rain, Metrics.probability, Metrics.uv)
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
    private fun parseAir(root: JSONObject, global: Boolean = false): AirData {
        val src = source(root, if (global) "CAMS Global" else "CAMS")
        val metrics = listOf(Metrics.aqi, Metrics.pm25, Metrics.uv)
        return AirData(current(root, metrics, src), hourly(root, metrics, src), src)
    }
    override suspend fun search(query: String): List<Place> {
        val root = request(url("geocoding-api.open-meteo.com", "v1/search", mapOf("name" to query, "count" to "8", "language" to "en", "format" to "json")))
        val results = root.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).map { i -> results.getJSONObject(i).let { obj ->
            Place(listOf(obj.getString("name"), obj.optString("admin1"), obj.optString("country")).filter { it.isNotBlank() }.distinct().joinToString(", "), obj.getDouble("latitude"), obj.getDouble("longitude"), obj.optString("timezone", "auto"))
        } }
    }

    private suspend fun <T> optional(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun fetchDay(place: Place, type: String, endpoint: String, offline: Boolean): Reading<JSONObject>? {
        val old = read(place, type)?.let { Reading(it, Instant.ofEpochSecond(it.optLong("_fetched")), true) }
        if (offline || old != null && old.fetched.isAfter(Instant.now().minusSeconds(3600))) return old
        return optional {
            val root = withContext(Dispatchers.IO) {
                val req = Request.Builder().url(endpoint).header("User-Agent", "NatureElements/1.0").build()
                client.newCall(req).execute().use {
                    if (!it.isSuccessful) throw IOException("Source unavailable")
                    JSONObject(it.body!!.string())
                }
            }
            if (root.optBoolean("error") || root.optInt("total", 1) == 0) return@optional null
            write(place, type, root)
            Reading(root, Instant.ofEpochSecond(root.getLong("_fetched")), false)
        } ?: old
    }

    suspend fun sky(place: Place, date: LocalDate, zone: ZoneId, offline: Boolean): SkyData = coroutineScope {
        val coords = "${place.latitude},${place.longitude}"
        val offset = date.atTime(12, 0).atZone(zone).offset.totalSeconds / 3600.0
        val args = mapOf("latitude" to place.latitude.toString(), "longitude" to place.longitude.toString(),
            "timezone" to zone.id, "start_date" to date.toString(), "end_date" to date.toString())
        val forecast = async { fetchDay(place, "astro_$date", url("api.open-meteo.com", "v1/forecast",
            args + ("daily" to "sunrise,sunset,moonrise,moonset,moon_phase")), offline) }
        val naval = async { fetchDay(place, "usno_$date", url("aa.usno.navy.mil", "api/rstt/oneday",
            mapOf("date" to date.toString(), "coords" to coords, "tz" to offset.toString())), offline) }
        val coast = async { optional { coast(place, date, args, offset, offline) } }
        suspend fun orbit(source: Reading<JSONObject>?, moon: Boolean, usno: Boolean): Reading<Orbit>? = optional {
            val root = source?.data ?: return@optional null
            val name = if (moon) "moon" else "sun"
            val times = if (usno) root.getJSONObject("properties").getJSONObject("data") else root.getJSONObject("daily")
            fun clock(event: String): Int? {
                val value = if (usno) {
                    val events = times.getJSONArray(name + "data")
                    (0 until events.length()).map { events.getJSONObject(it) }
                        .find { it.optString("phen").equals(event, true) }?.optString("time")
                } else times.optJSONArray(name + event)?.optString(0)?.substringAfter('T')
                return runCatching { LocalTime.parse(value ?: "").toSecondOfDay()/60 }.getOrNull()
            }
            val phase = number(times.optJSONArray("moon_phase"), 0)
            val label = if (!moon) "" else if (usno) times.optString("curphase") else phase?.let {
                listOf("New Moon","Waxing Crescent","First Quarter","Waxing Gibbous","Full Moon",
                    "Waning Gibbous","Last Quarter","Waning Crescent")[(it*8).roundToInt() % 8]
            }.orEmpty()
            val light = if (usno) times.optString("fracillum").removeSuffix("%").toIntOrNull()
                else phase?.let { (50*(1-cos(2*PI*it))).roundToInt() }
            val value = Orbit(clock("rise"), clock("set"), label, if (moon) light else null)
            if (value.rise == null && value.set == null && label.isEmpty()) return@optional null
            Reading(value, source.fetched, source.saved)
        }
        val om = forecast.await()
        val us = naval.await()
        (coast.await() ?: SkyData()).copy(sun = orbit(om,false,false), otherSun = orbit(us,false,true),
            moon = orbit(us,true,true), otherMoon = orbit(om,true,false))
    }

    private suspend fun coast(place: Place, date: LocalDate, args: Map<String,String>, offset: Double, offline: Boolean): SkyData {
        if (place.latitude !in -35.0..6.0 || place.longitude !in -55.0..-32.0) return SkyData()
        val base = "https://tabuamare.api.br/api/v2"
        val port = fetchDay(place, "port_${date.year}",
            "$base/nearest-harbor-independent-state/[${place.latitude},${place.longitude}]?year=${date.year}", offline)
            ?.data?.getJSONArray("data")?.getJSONObject(0) ?: return SkyData()
        val geo = port.getJSONArray("geo_location").getJSONObject(0)
        val lat = geo.getDouble("lat")
        val lon = geo.getDouble("lng")
        val km = 111.2 * hypot(lat-place.latitude,(lon-place.longitude)*cos(Math.toRadians(lat)))
        if (km > 40) return SkyData()
        val id = port.getString("id")
        val name = port.getString("harbor_name").substringBefore(" (") + " · %.1f km".format(km)
        val table = optional {
            val result = fetchDay(place, "tide_$date", "$base/tabua-mare/$id/${date.monthValue}/[${date.dayOfMonth}]?year=${date.year}", offline)
                ?: return@optional null
            val station = result.data.getJSONArray("data").getJSONObject(0)
            if (station.getString("timezone").removePrefix("UTC").trim().toDoubleOrNull() != offset) return@optional null
            val month = station.getJSONArray("months").getJSONObject(0)
            val day = month.getJSONArray("days").getJSONObject(0)
            if (day.getInt("day") != date.dayOfMonth || month.getInt("month") != date.monthValue || station.getInt("year") != date.year) return@optional null
            val hours = day.getJSONArray("hours")
            val events = List(hours.length()) { i ->
                val event = hours.getJSONObject(i)
                val level = event.getDouble("level")
                Tide(LocalTime.parse(event.getString("hour")).toSecondOfDay()/60, level, level > station.getDouble("mean_level"))
            }
            if (events.size < 2) null else Reading(events, result.fetched, result.saved)
        }
        val marine = optional {
            val result = fetchDay(place, "marine_$date", url("marine-api.open-meteo.com","v1/marine",
                args + mapOf("latitude" to lat.toString(),"longitude" to lon.toString(),"hourly" to "sea_level_height_msl")),offline)
                ?: return@optional null
            val levels = result.data.getJSONObject("hourly").getJSONArray("sea_level_height_msl")
            val events = (1 until levels.length()-1).mapNotNull { i ->
                val a = levels.optDouble(i-1)
                val b = levels.optDouble(i)
                val c = levels.optDouble(i+1)
                if (b > a && b >= c || b < a && b <= c) Tide(i*60,b,b>a) else null
            }
            if (events.size < 2) null else Reading(events,result.fetched,result.saved)
        }
        return SkyData(station=name,tides=table,marine=marine)
    }
}
