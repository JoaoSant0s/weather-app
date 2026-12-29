package com.joaosant0s.weatherapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.joaosant0s.weatherapp.ageassurance.AgeAssuranceController
import com.joaosant0s.weatherapp.ageassurance.AgeState
import com.joaosant0s.weatherapp.core.ui.AtmosTheme
import com.joaosant0s.weatherapp.domain.Place
import com.joaosant0s.weatherapp.domain.LocalDataSummary
import com.joaosant0s.weatherapp.feature.settings.DeletionDialog
import com.joaosant0s.weatherapp.feature.location.LocationScreen
import com.joaosant0s.weatherapp.feature.settings.SettingsScreen
import com.joaosant0s.weatherapp.feature.weather.WeatherScreen
import kotlinx.coroutines.delay


class MainActivity : ComponentActivity() {
    private lateinit var age: AgeAssuranceController
    private var pendingLocation: CancellationSignal? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        age = AgeAssuranceController(applicationContext)
        setContent {
            AtmosTheme {
                val vm: AtmosViewModel = viewModel()
                val deletion by vm.deletion.collectAsStateWithLifecycle()
                val place by vm.place.collectAsStateWithLifecycle()
                val data by vm.dashboard.collectAsStateWithLifecycle()
                val prefs by vm.prefs.collectAsStateWithLifecycle()
                val results by vm.results.collectAsStateWithLifecycle()
                val busy by vm.busy.collectAsStateWithLifecycle()
                val message by vm.message.collectAsStateWithLifecycle()
                val ageSnapshot by age.state.collectAsStateWithLifecycle()
                val offline by vm.offline.collectAsStateWithLifecycle()
                val savedPlaces by vm.savedPlaces.collectAsStateWithLifecycle()
                var settings by rememberSaveable { mutableStateOf(false) }
                var choosing by rememberSaveable { mutableStateOf(false) }
                val screens = rememberSaveableStateHolder()
                fun closePicker() {
                    pendingLocation?.cancel()
                    vm.dismissSearch()
                    choosing = false
                }
                BackHandler(settings) { settings = false }
                val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
                    if (!choosing || offline) return@rememberLauncherForActivityResult
                    if(allowed) locate(vm) { closePicker() } else vm.message("Location permission denied. You can search an address instead.")
                }
                LaunchedEffect(Unit) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        val fetchedAt = vm.dashboard.value.weather.value?.source?.fetchedAt
                        if (!vm.dashboard.value.refreshing && (fetchedAt == null || java.time.Duration.between(fetchedAt, java.time.Instant.now()).toMinutes() >= 15)) vm.refresh()
                        while(true) { delay(15 * 60 * 1000L); if(!settings && !offline) vm.refresh() }
                    }
                }
                Scaffold { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        if (settings) Column {
                            Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { settings = false }, modifier = Modifier.semantics {
                                    contentDescription = "Back to forecast"
                                }) { Text("←", style = MaterialTheme.typography.headlineSmall) }
                                Text("Forecast sources", style = MaterialTheme.typography.titleLarge)
                            }
                            val summary by produceState<LocalDataSummary?>(null, prefs, deletion, data) {
                                value = vm.localSummary()
                            }
                            SettingsScreen(prefs, vm::updatePrefs, ageSnapshot.state.name.replace('_', ' '), ageSnapshot.explanation, ageSnapshot.state == AgeState.CHECKING, ageSnapshot.state == AgeState.VERIFICATION_REQUIRED,
                            { age.check(this@MainActivity) }, { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.android.vending"))) }.onFailure { vm.message("Google Play Store could not be opened.") } },
                            summary, { vm.requestDeletion(resetPreferences = true) })
                        } else screens.SaveableStateProvider("forecast") {
                            WeatherScreen(place, data, prefs, { vm.refresh() },
                                { choosing = true },
                                { settings = true }, { vm.refresh(airOnly = true) }, offline, vm::sky)
                        }
                        if (choosing) {
                            LaunchedEffect(offline, place) {
                                if (offline) pendingLocation?.cancel()
                                vm.loadSavedPlaces()
                            }
                            LocationScreen(results, busy, message, vm::search, {
                                if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                                    locate(vm) { closePicker() }
                                } else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }, { vm.select(it); closePicker() }, {
                                pendingLocation?.cancel()
                                vm.requestDeletion(resetPreferences = false)
                            }, offline, savedPlaces, place, vm::saveCurrentPlace, ::closePicker)
                        }
                        deletion?.let { state ->
                            DeletionDialog(state, confirm = {
                                closePicker()
                                screens.removeState("forecast")
                                vm.confirmDeletion()
                            }, dismiss = vm::dismissDeletion)
                        }
                    }
                }
            }
        }
    }
    @SuppressLint("MissingPermission")
    private fun locate(vm: AtmosViewModel, done: () -> Unit) {
        pendingLocation?.cancel()
        val manager = getSystemService(LocationManager::class.java)
        val providers = manager.getProviders(true).filter { it == LocationManager.NETWORK_PROVIDER || it == LocationManager.GPS_PROVIDER }
        if(providers.isEmpty()) { vm.message("Enable device location, or use address search."); return }
        vm.message("Getting a current approximate location…")
        if(android.os.Build.VERSION.SDK_INT >= 30) {
            val cancel = CancellationSignal(); pendingLocation = cancel
            val handler = android.os.Handler(mainLooper)
            val timeout = Runnable { if (cancel.isCanceled) return@Runnable; cancel.cancel(); vm.message("Location timed out. Try again or search an address.") }
            handler.postDelayed(timeout, 20_000)
            try {
                manager.getCurrentLocation(if(providers.contains(LocationManager.NETWORK_PROVIDER)) LocationManager.NETWORK_PROVIDER else providers.first(), cancel, mainExecutor) { location ->
                    handler.removeCallbacks(timeout)
                    if (cancel.isCanceled) return@getCurrentLocation
                    if(location != null) { vm.select(Place("Current location", location.latitude, location.longitude)); done() }
                    else vm.message("No current location fix. Try again or search an address.")
                }
            } catch(e: Exception) { handler.removeCallbacks(timeout); vm.message("Location unavailable: ${e.message}") }
        } else {
            val recent = providers.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }
            if(recent != null && android.os.SystemClock.elapsedRealtimeNanos() - recent.elapsedRealtimeNanos < 10L * 60 * 1_000_000_000) { vm.select(Place("Recent device location", recent.latitude, recent.longitude)); done() }
            else vm.message("No recent device location. Search an address or retry after enabling location.")
        }
    }
    override fun onDestroy() { pendingLocation?.cancel(); super.onDestroy() }
}
