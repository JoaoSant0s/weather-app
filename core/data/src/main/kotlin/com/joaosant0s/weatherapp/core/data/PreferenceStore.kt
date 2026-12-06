package com.joaosant0s.weatherapp.core.data
import android.content.Context
import com.joaosant0s.weatherapp.domain.*

/** Small prototype preference store. Forecast payloads live separately in the private cache. */
class PreferenceStore(context: Context) {
    private val store = context.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE)
    fun load(): Preferences = Preferences(
        mode = runCatching { SelectionMode.valueOf(store.getString("mode", "AUTOMATIC")!!) }.getOrDefault(SelectionMode.AUTOMATIC),
        model = runCatching { ForecastModel.valueOf(store.getString("model", "GFS")!!) }.getOrDefault(ForecastModel.GFS),
        fallback = store.getBoolean("fallback", true), showUv = store.getBoolean("uv", false), hourlyStep = store.getInt("step", 1))
    fun save(p: Preferences) { store.edit().putString("mode", p.mode.name).putString("model", p.model.name).putBoolean("fallback", p.fallback).putBoolean("uv", p.showUv).putInt("step", p.hourlyStep).apply() }
    fun place(): Place? = store.getString("place", null)?.let { name -> Place(name, Double.fromBits(store.getLong("lat", 0)), Double.fromBits(store.getLong("lon", 0))) }
    fun savePlace(p: Place) { store.edit().putString("place", p.name).putLong("lat", p.latitude.toBits()).putLong("lon", p.longitude.toBits()).apply() }
    fun clearPlace() { store.edit().remove("place").remove("lat").remove("lon").apply() }
}
