package com.joaosant0s.weatherapp.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.*

private fun methodLabel(mode: SelectionMode) = when(mode) {
    SelectionMode.AUTOMATIC -> "Automatic best match"
    SelectionMode.PINNED -> "Choose a weather model"
    SelectionMode.COMPARE -> "Compare weather models"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SettingsScreen(prefs: Preferences, onChange: (Preferences) -> Unit, ageTitle: String, ageMessage: String, checkingAge: Boolean, verificationRequired: Boolean, onCheckAge: () -> Unit, onPlayStore: () -> Unit) {
    var methodExpanded by remember { mutableStateOf(false) }
    var privacyInfo by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Sources & settings", style = MaterialTheme.typography.headlineSmall)
        ExposedDropdownMenuBox(expanded=methodExpanded,onExpandedChange={methodExpanded=it}) {
            OutlinedTextField(value=methodLabel(prefs.mode),onValueChange={},readOnly=true,label={Text("Selection method")},
                trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded=methodExpanded)},
                modifier=Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("selection_method"))
            ExposedDropdownMenu(expanded=methodExpanded,onDismissRequest={methodExpanded=false}) {
                SelectionMode.entries.forEach { mode ->
                    DropdownMenuItem(text={Text(methodLabel(mode))},onClick={onChange(prefs.copy(mode=mode));methodExpanded=false},modifier=Modifier.testTag("selection_mode_${mode.name}"))
                }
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
        Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text("Privacy & age settings",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
            IconButton(onClick={privacyInfo=true},modifier=Modifier.testTag("privacy_info").semantics { contentDescription="Privacy and age information" }) { Text("ⓘ",style=MaterialTheme.typography.headlineSmall) }
        }
        Text(ageTitle.lowercase().replaceFirstChar { it.uppercase() },style=MaterialTheme.typography.titleMedium)
        if(verificationRequired) Text("Action required in Google Play",style=MaterialTheme.typography.bodyMedium)
        Button(onClick = onCheckAge, enabled = !checkingAge) { Text(if(checkingAge) "Checking…" else "Check with Google Play") }
        if (verificationRequired) OutlinedButton(onClick = onPlayStore) { Text("Open Google Play") }
        HorizontalDivider()
        Text("Data: Open-Meteo; air quality: CAMS. Location search: GeoNames via Open-Meteo and Android geocoding. Forecasts are modeled estimates, not guaranteed street-level observations.", style = MaterialTheme.typography.bodySmall)
        Text("Noncommercial prototype · No API keys or backend required", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
    }
    if(privacyInfo) AlertDialog(onDismissRequest={privacyInfo=false},title={Text("Privacy & age information")},
        text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Text("Current status: $ageTitle",style=MaterialTheme.typography.titleSmall)
            Text(ageMessage)
            Text("Google Play handles sharing and verification. Age signals stay in memory and are not sent to weather services, advertising, or analytics. Weather location is not used to infer age-law applicability.")
            Text("This prototype has no age-restricted features. Unknown age never implies adult status; release policies require review before distribution.")
        }},confirmButton={TextButton(onClick={privacyInfo=false}) { Text("Close") }})
}

@Composable private fun SettingSwitch(label: String, checked: Boolean, changed: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(label, Modifier.weight(1f)); Switch(checked, changed) }
}
