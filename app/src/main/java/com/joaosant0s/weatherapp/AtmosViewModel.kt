package com.joaosant0s.weatherapp

import android.app.Application
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.time.Instant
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
    private val connectivity = application.getSystemService(ConnectivityManager::class.java)
    private fun disconnected() = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true
    private val mutableOffline = MutableStateFlow(disconnected())
    val offline = mutableOffline.asStateFlow()
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) = checkConnection()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = checkConnection()
    }

    private fun checkConnection() {
        viewModelScope.launch {
            val next = disconnected()
            if (next == mutableOffline.value) return@launch
            mutableOffline.value = next
            if (next) dismissSearch()
            refresh()
        }
    }

    init {
        connectivity.registerDefaultNetworkCallback(networkCallback)
        refresh()
    }

    override fun onCleared() {
        connectivity.unregisterNetworkCallback(networkCallback)
        super.onCleared()
    }

    private val mutableSavedPlaces = MutableStateFlow<Map<Place, Instant?>>(emptyMap())
    val savedPlaces = mutableSavedPlaces.asStateFlow()
    private var savedJob: Job? = null

    private suspend fun savedWeather(location: Place, pref: Preferences): WeatherData? {
        return repository.cachedWeather(location, selectedModel(pref))
            ?: if (pref.mode == SelectionMode.PINNED && pref.fallback)
                repository.cachedWeather(location, ForecastModel.BEST_MATCH) else null
    }

    fun loadSavedPlaces() {
        savedJob?.cancel()
        val places = store.savedPlaces()
        val preferences = prefs.value
        savedJob = viewModelScope.launch {
            mutableSavedPlaces.value = places.associateWith { savedWeather(it, preferences)?.source?.fetchedAt }
        }
    }

    fun saveCurrentPlace() {
        place.value?.let(store::saveFavorite)
        loadSavedPlaces()
    }

    fun dismissSearch() {
        searchJob?.cancel()
        mutableMessage.value = null
        mutableResults.value = emptyList()
        mutableBusy.value = false
    }

    fun updatePrefs(p: Preferences) {
        val old = mutablePrefs.value
        mutablePrefs.value = p; store.save(p)
        if(old.mode != p.mode || old.model != p.model || old.fallback != p.fallback || old.metricSources != p.metricSources) refresh()
    }
    fun select(p: Place) { mutablePlace.value = p; store.savePlace(p); mutableDashboard.value = Dashboard(Section(), Section()); refresh() }
    fun message(text: String) { mutableMessage.value = text }
    private val mutableDeletion = MutableStateFlow<DeletionState?>(null)
    val deletion = mutableDeletion.asStateFlow()
    private var skyJob: Job? = null

    suspend fun localSummary() = withContext(Dispatchers.IO) {
        store.summary(repository.forecastBytes())
    }

    fun requestDeletion(resetPreferences: Boolean) {
        if (mutableDeletion.value == null) {
            mutableDeletion.value = DeletionState(resetPreferences, DeletionPhase.CONFIRM)
        }
    }

    fun dismissDeletion() {
        if (mutableDeletion.value?.phase != DeletionPhase.REMOVING) mutableDeletion.value = null
    }

    fun confirmDeletion() {
        val request = mutableDeletion.value ?: return
        if (request.phase != DeletionPhase.CONFIRM && request.phase != DeletionPhase.FAILED) return
        mutableDeletion.value = request.copy(phase = DeletionPhase.REMOVING)
        generation++
        refreshJob?.cancel()
        savedJob?.cancel()
        skyJob?.cancel()
        dismissSearch()
        mutableSavedPlaces.value = emptyMap()
        mutablePlace.value = null
        mutableDashboard.value = Dashboard(Section(), Section())
        viewModelScope.launch {
            val verified = withContext(Dispatchers.IO) {
                val preferences = runCatching { store.deleteAndVerify(request.resetPreferences) }.getOrDefault(false)
                val forecasts = runCatching { repository.deleteAndVerifyForecasts() }.getOrDefault(false)
                preferences && forecasts
            }
            mutablePrefs.value = store.load()
            mutableDeletion.value = request.copy(phase = if (verified) DeletionPhase.COMPLETE else DeletionPhase.FAILED)
        }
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
    suspend fun sky(location: Place, date: java.time.LocalDate, zone: java.time.ZoneId, offline: Boolean) =
        coroutineScope {
            if (location != place.value) return@coroutineScope SkyData()
            skyJob?.cancel()
            val job = coroutineContext.job
            skyJob = job
            try {
                repository.sky(location, date, zone, offline)
            } finally {
                if (skyJob === job) skyJob = null
            }
        }

    fun refresh(airOnly: Boolean = false) {
        val location = mutablePlace.value ?: return
        refreshJob?.cancel()
        val id = ++generation
        val pref = mutablePrefs.value
        val model = selectedModel(pref)
        val cacheOnly = offline.value
        refreshJob = viewModelScope.launch {
            mutableDashboard.update { it.copy(refreshing = !cacheOnly,
                extraWeather = it.extraWeather.filterKeys { key -> key in pref.requestedModels() },
                comparison = if (pref.mode == SelectionMode.COMPARE) it.comparison else Section(),
                globalAir = if (pref.needsGlobalAir()) it.globalAir else Section()) }
            try {
                supervisorScope {
                    if (!airOnly) pref.requestedModels().forEach { requested ->
                        launch {
                            val stored = repository.cachedWeather(location, requested)
                            fun publish(section: Section<WeatherData>) {
                                if (id == generation) mutableDashboard.update {
                                    it.copy(extraWeather = it.extraWeather + (requested to section))
                                }
                            }
                            publish(Section(stored, cached = stored != null))
                            if (!cacheOnly) try {
                                publish(Section(repository.loadWeather(location, requested)))
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { publish(Section(stored, "Model unavailable", stored != null)) }
                        }
                    }
                    if (pref.needsGlobalAir()) launch {
                        val stored = repository.cachedGlobalAir(location)
                        fun publish(section: Section<AirData>) {
                            if (id == generation) mutableDashboard.update { it.copy(globalAir = section) }
                        }
                        publish(Section(stored, cached = stored != null))
                        if (!cacheOnly) try {
                            publish(Section(repository.loadAir(location, true)))
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { publish(Section(stored, "CAMS Global unavailable", stored != null)) }
                    }
                    if(!airOnly) launch {
                        val cached = savedWeather(location, pref)
                        if(id != generation) return@launch
                        mutableDashboard.update { it.copy(weather = Section(cached, cached = cached != null)) }
                        if (cacheOnly) return@launch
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
                        mutableDashboard.update { it.copy(air = Section(cached, cached = cached != null)) }
                        if (cacheOnly) return@launch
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
                        if (cacheOnly) return@launch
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
