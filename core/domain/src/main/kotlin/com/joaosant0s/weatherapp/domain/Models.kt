package com.joaosant0s.weatherapp.domain

import java.time.Instant

data class Place(val name: String, val latitude: Double, val longitude: Double, val timezone: String = "auto")
enum class Aggregation { INSTANT, MEAN, MIN, MAX, SUM, PROBABILITY }
data class MetricDefinition(val id: String, val label: String, val unit: String, val aggregation: Aggregation)
object Metrics {
    val feelsLike = MetricDefinition("apparent_temperature", "Feels like", "°C", Aggregation.INSTANT)
    val condition = MetricDefinition("weather_code", "Condition", "", Aggregation.INSTANT)
    val daylight = MetricDefinition("is_day", "Daylight", "", Aggregation.INSTANT)
    val temperature = MetricDefinition("temperature_2m", "Temperature", "°C", Aggregation.INSTANT)
    val wind = MetricDefinition("wind_speed_10m", "Wind", "km/h", Aggregation.INSTANT)
    val windDirection = MetricDefinition("wind_direction_10m", "Wind direction", "°", Aggregation.INSTANT)
    val humidity = MetricDefinition("relative_humidity_2m", "Humidity", "%", Aggregation.INSTANT)
    val rain = MetricDefinition("precipitation", "Precipitation", "mm", Aggregation.SUM)
    val probability = MetricDefinition("precipitation_probability", "Rain probability", "%", Aggregation.PROBABILITY)
    val aqi = MetricDefinition("us_aqi", "Air quality · US AQI", "US AQI", Aggregation.INSTANT)
    val pm25 = MetricDefinition("pm2_5", "PM2.5", "µg/m³", Aggregation.INSTANT)
    val uv = MetricDefinition("uv_index", "UV index", "", Aggregation.INSTANT)
    val all = listOf(temperature, feelsLike, condition, daylight, wind, windDirection, humidity, rain, probability, aqi, pm25, uv)
}
data class Provenance(val provider: String, val model: String, val fetchedAt: Instant, val modeled: Boolean = true)
data class Sample(val metricId: String, val value: Double, val validAt: Instant, val intervalSeconds: Int, val source: Provenance)
data class DailyForecast(val date: String, val low: Double?, val high: Double?, val rainMm: Double?, val rainProbability: Double?, val wind: Double?, val uvMax: Double?, val windDirection: Double? = null, val condition: Double? = null)
data class WeatherData(val current: List<Sample>, val hourly: List<Sample>, val days: List<DailyForecast>, val timezone: String, val source: Provenance)
data class AirData(val current: List<Sample>, val hourly: List<Sample>, val source: Provenance)
data class Section<T>(val value: T? = null, val error: String? = null, val cached: Boolean = false)
data class Dashboard(val weather: Section<WeatherData>, val air: Section<AirData>, val comparison: Section<WeatherData> = Section(), val refreshing: Boolean = false,
    val extraWeather: Map<ForecastModel, Section<WeatherData>> = emptyMap(), val globalAir: Section<AirData> = Section())
enum class SelectionMode { AUTOMATIC, PINNED, COMPARE }
enum class ForecastModel(val label: String, val apiName: String) {
    BEST_MATCH("Automatic best match", "best_match"),
    GFS("NOAA GFS", "gfs_seamless"),
    ECMWF("ECMWF IFS", "ecmwf_ifs")
}
data class Preferences(val mode: SelectionMode = SelectionMode.AUTOMATIC, val model: ForecastModel = ForecastModel.GFS, val fallback: Boolean = true, val sources: Map<Element, SourceChoice> = emptyMap(),
    val metricSources: Map<String, MetricSource> = emptyMap())
data class LocalDataSummary(val locations: Int, val forecastBytes: Long?, val hasPreferences: Boolean)
enum class DeletionPhase { CONFIRM, REMOVING, COMPLETE, FAILED }
data class DeletionState(val resetPreferences: Boolean, val phase: DeletionPhase)

interface ForecastRepository {
    suspend fun loadWeather(place: Place, model: ForecastModel): WeatherData
    suspend fun loadAir(place: Place): AirData
    suspend fun cachedWeather(place: Place, model: ForecastModel): WeatherData?
    suspend fun cachedAir(place: Place): AirData?
    suspend fun search(query: String): List<Place>
}
fun selectedModel(prefs: Preferences) = if (prefs.mode == SelectionMode.PINNED) prefs.model else ForecastModel.BEST_MATCH
fun canRetry(httpCode: Int) = httpCode == 408 || httpCode == 429 || httpCode in 500..599
