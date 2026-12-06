package com.joaosant0s.weatherapp.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.*

@Composable fun SettingsScreen(prefs: Preferences, onChange: (Preferences) -> Unit, ageTitle: String, ageMessage: String, checkingAge: Boolean, verificationRequired: Boolean, onCheckAge: () -> Unit, onPlayStore: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Sources & settings", style = MaterialTheme.typography.headlineSmall)
        Text("Selection method", style = MaterialTheme.typography.titleMedium)
        SelectionMode.entries.forEach { mode ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onChange(prefs.copy(mode = mode)) }) { Text(when(mode) { SelectionMode.AUTOMATIC -> "Automatic best match"; SelectionMode.PINNED -> "Choose a weather model"; SelectionMode.COMPARE -> "Compare weather models" }) }
                RadioButton(selected = prefs.mode == mode, onClick = { onChange(prefs.copy(mode = mode)) })
            }
        }
        if (prefs.mode != SelectionMode.AUTOMATIC) {
            Text(if (prefs.mode == SelectionMode.COMPARE) "Compare best match against" else "Pinned weather model")
            ForecastModel.entries.filter { it != ForecastModel.BEST_MATCH }.forEach { model ->
                FilterChip(selected = prefs.model == model, onClick = { onChange(prefs.copy(model = model)) }, label = { Text(model.label) })
            }
        }
        SettingSwitch("Allow labeled fallback when a pinned model fails", prefs.fallback) { onChange(prefs.copy(fallback = it)) }
        Text("Models are accessed through Open-Meteo. Comparing models is not an independent-provider accuracy ranking. Air quality uses CAMS and may have a shorter horizon.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        SettingSwitch("Show daily maximum UV index", prefs.showUv) { onChange(prefs.copy(showUv = it)) }
        Text("Hourly display interval")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 3).forEach { step -> FilterChip(selected = prefs.hourlyStep == step, onClick = { onChange(prefs.copy(hourlyStep = step)) }, label = { Text("$step hour${if(step > 1) "s" else ""}") }) } }
        Text("Foreground weather refresh: every 15 minutes while viewing the forecast. Source data updates on its own schedule.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Privacy & age settings", style = MaterialTheme.typography.titleLarge)
        Text(ageTitle, style = MaterialTheme.typography.titleMedium)
        Text(ageMessage, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onCheckAge, enabled = !checkingAge) { Text(if(checkingAge) "Checking…" else "Check with Google Play") }
        if (verificationRequired) OutlinedButton(onClick = onPlayStore) { Text("Open Google Play") }
        Text("Google Play handles sharing and verification. Age signals stay in memory and are not sent to weather services, advertising, or analytics. Weather location is not used to infer age-law applicability.", style = MaterialTheme.typography.bodySmall)
        Text("This prototype has no age-restricted features. Unknown age never implies adult status; release policies require review before distribution.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Data: Open-Meteo; air quality: CAMS. Location search: GeoNames via Open-Meteo and Android geocoding. Forecasts are modeled estimates, not guaranteed street-level observations.", style = MaterialTheme.typography.bodySmall)
        Text("Noncommercial prototype · No API keys or backend required", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
    }
}
@Composable private fun SettingSwitch(label: String, checked: Boolean, changed: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(label, Modifier.weight(1f)); Switch(checked, changed) }
}
