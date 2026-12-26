package com.joaosant0s.weatherapp.core.data
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.joaosant0s.weatherapp.domain.*

/** Small prototype preference store. Forecast payloads live separately in the private cache. */
class PreferenceStore(context: Context) {
    private val store = context.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE)
    fun load(): Preferences = Preferences(
        metricSources = configurableMetrics.mapNotNull { metric ->
            val name = store.getString("metric_${metric.id}", null)
            metric.options().find { it.name == name }?.let { metric.id to it }
        }.toMap(),
        sources = Element.entries.associateWith { SourceChoice.valueOf(store.getString("source_$it", "AUTO")!!) },
        mode = runCatching { SelectionMode.valueOf(store.getString("mode", "AUTOMATIC")!!) }.getOrDefault(SelectionMode.AUTOMATIC),
        model = runCatching { ForecastModel.valueOf(store.getString("model", "GFS")!!) }.getOrDefault(ForecastModel.GFS),
        fallback = store.getBoolean("fallback", true))
    fun save(p: Preferences) { store.edit().apply {
        configurableMetrics.forEach { putString("metric_${it.id}", p.sourceFor(it).name) }
        Element.entries.forEach { putString("source_$it", p.choice(it).name) }
    }.putString("mode", p.mode.name).putString("model", p.model.name).putBoolean("fallback", p.fallback).apply() }
    fun place(): Place? = store.getString("place", null)?.let { name -> Place(name, Double.fromBits(store.getLong("lat", 0)), Double.fromBits(store.getLong("lon", 0))) }
    fun savePlace(p: Place) { store.edit().putString("place", p.name).putLong("lat", p.latitude.toBits()).putLong("lon", p.longitude.toBits()).apply() }
    fun savedPlaces(): List<Place> = runCatching {
        val entries = JSONArray(store.getString("saved_places", "[]"))
        List(entries.length()) { i ->
            val entry = entries.getJSONObject(i)
            Place(entry.getString("name"), entry.getDouble("lat"), entry.getDouble("lon"))
        }
    }.getOrDefault(emptyList())

    fun saveFavorite(place: Place) {
        val entries = JSONArray()
        (savedPlaces() + place).distinctBy { it.latitude to it.longitude }.forEach {
            entries.put(JSONObject().put("name", it.name).put("lat", it.latitude).put("lon", it.longitude))
        }
        store.edit().putString("saved_places", entries.toString()).apply()
    }

    fun clearPlace() { store.edit().remove("saved_places").remove("place").remove("lat").remove("lon").apply() }
}
