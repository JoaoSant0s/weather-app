package com.joaosant0s.weatherapp

import android.app.Application
import android.location.Geocoder
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.joaosant0s.weatherapp.core.data.OpenMeteoRepository
import com.joaosant0s.weatherapp.core.data.PreferenceStore
import com.joaosant0s.weatherapp.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

class AtmosViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = OpenMeteoRepository(application)
    private val store = PreferenceStore(application)
    private val mutablePrefs = MutableStateFlow(store.load())
    val prefs = mutablePrefs.asStateFlow()
    private val mutablePlace = MutableStateFlow(store.place())
    val place = mutablePlace.asStateFlow()
    private val mutableDashboard = MutableStateFlow(Dashboard(Section(), Section()))
    val dashboard = mutableDashboard.asStateFlow()
    private val mutableResults = MutableStateFlow<List<Place>>(emptyList())
    val results = mutableResults.asStateFlow()
    private val mutableBusy = MutableStateFlow(false)
    val busy = mutableBusy.asStateFlow()
    private val mutableMessage = MutableStateFlow<String?>(null)
    val message = mutableMessage.asStateFlow()
    private var refreshJob: Job? = null
    private var searchJob: Job? = null
    private var generation = 0
    init { refresh() }
    fun updatePrefs(p: Preferences) {
        val old = mutablePrefs.value
        mutablePrefs.value = p; store.save(p)
        if(old.mode != p.mode || old.model != p.model || old.fallback != p.fallback) refresh()
    }
    fun select(p: Place) { mutablePlace.value = p; store.savePlace(p); mutableDashboard.value = Dashboard(Section(), Section()); refresh() }
    fun message(text: String) { mutableMessage.value = text }
    fun forget() {
        generation++; refreshJob?.cancel(); searchJob?.cancel()
        mutablePlace.value = null; store.clearPlace(); mutableResults.value = emptyList(); mutableBusy.value = false
        mutableDashboard.value = Dashboard(Section(), Section())
        viewModelScope.launch(Dispatchers.IO) { getApplication<Application>().filesDir.resolve("forecasts").listFiles()?.forEach { it.delete() } }
        mutableMessage.value = "Saved location and forecasts cleared."
    }
    fun search(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            mutableBusy.value = true; mutableMessage.value = null; mutableResults.value = emptyList()
            try {
                // A platform geocoder can resolve street addresses; city search remains keyless.
                val addressResults = withContext(Dispatchers.IO) {
                    if (!Geocoder.isPresent()) emptyList() else runCatching {
                        @Suppress("DEPRECATION")
                        Geocoder(getApplication(), Locale.getDefault()).getFromLocationName(query.trim(), 6).orEmpty().map { address ->
                            Place(address.getAddressLine(0) ?: query, address.latitude, address.longitude)
                        }
                    }.getOrDefault(emptyList())
                }
                val cityResults = try { repository.search(query.trim()) } catch (e: CancellationException) { throw e } catch (e: Exception) { if(addressResults.isEmpty()) throw e else emptyList() }
                mutableResults.value = (addressResults + cityResults).distinctBy { "${it.latitude}_${it.longitude}" }
                if(mutableResults.value.isEmpty()) mutableMessage.value = "No matching location. Try a city, postal code, or a more complete address."
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { mutableMessage.value = "Location search failed: ${e.message}" }
            finally { mutableBusy.value = false }
        }
    }
    fun refresh(airOnly: Boolean = false) {
        val location = mutablePlace.value ?: return
        refreshJob?.cancel()
        val id = ++generation
        val pref = mutablePrefs.value
        val model = selectedModel(pref)
        refreshJob = viewModelScope.launch {
            mutableDashboard.update { it.copy(refreshing = true) }
            try {
                supervisorScope {
                    if(!airOnly) launch {
                        val cached = repository.cachedWeather(location, model)
                        if(id != generation) return@launch
                        mutableDashboard.update { it.copy(weather = Section(cached ?: it.weather.value, cached = true)) }
                        try {
                            val fresh = repository.loadWeather(location, model)
                            if(id == generation) mutableDashboard.update { it.copy(weather = Section(fresh)) }
                        } catch(e: CancellationException) { throw e }
                        catch(e: Exception) {
                            val alternate = if(pref.mode == SelectionMode.PINNED && pref.fallback) try { repository.loadWeather(location, ForecastModel.BEST_MATCH) } catch(cancel: CancellationException) { throw cancel } catch(_: Exception) { null } else null
                            if(id == generation) mutableDashboard.update { old -> old.copy(weather = if(alternate != null) Section(alternate, "Pinned ${model.label} failed; using labeled best-match fallback.") else old.weather.copy(error = e.message ?: "Weather request failed", cached = old.weather.value != null)) }
                        }
                    }
                    launch {
                        val cached = repository.cachedAir(location)
                        if(id != generation) return@launch
                        mutableDashboard.update { it.copy(air = Section(cached ?: it.air.value, cached = true)) }
                        try {
                            val fresh = repository.loadAir(location)
                            if(id == generation) mutableDashboard.update { it.copy(air = Section(fresh)) }
                        } catch(e: CancellationException) { throw e }
                        catch(e: Exception) { if(id == generation) mutableDashboard.update { it.copy(air = it.air.copy(error = e.message ?: "Air quality request failed", cached = it.air.value != null)) } }
                    }
                    if(!airOnly && pref.mode == SelectionMode.COMPARE) launch {
                        val cached = repository.cachedWeather(location, pref.model)
                        if(id != generation) return@launch
                        mutableDashboard.update { it.copy(comparison = Section(cached, cached = cached != null)) }
                        try {
                            val data = repository.loadWeather(location, pref.model)
                            if(id == generation) mutableDashboard.update { it.copy(comparison = Section(data)) }
                        } catch(e: CancellationException) { throw e }
                        catch(e: Exception) { if(id == generation) mutableDashboard.update { it.copy(comparison = it.comparison.copy(error = e.message ?: "Comparison unavailable")) } }
                    }
                }
            } finally { if(id == generation) mutableDashboard.update { it.copy(refreshing = false) } }
        }
    }
}
