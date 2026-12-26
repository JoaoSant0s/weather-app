package com.joaosant0s.weatherapp.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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

internal fun methodLabel(mode: SelectionMode) = when(mode) {
    SelectionMode.AUTOMATIC -> "Automatic"
    SelectionMode.PINNED -> "Choose a weather model"
    SelectionMode.COMPARE -> "Compare weather models"
}

@Composable fun SettingsScreen(prefs: Preferences, onChange: (Preferences) -> Unit, ageTitle: String, ageMessage: String, checkingAge: Boolean, verificationRequired: Boolean, onCheckAge: () -> Unit, onPlayStore: () -> Unit) {
    var help by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<HelpGroup?>(null) }
    help?.let { SourceHelpDialog(it, prefs) { help = null } }
    var privacyInfo by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SourceRow("Default model", "selection_method", null, prefs.mode, SelectionMode.entries,
                        ::methodLabel, { "selection_mode_$it" }) { onChange(prefs.copy(mode = it)) }
                }
                SourceInfo(HelpGroup.DEFAULT) { help = it }
            }
        }
        if (prefs.mode != SelectionMode.AUTOMATIC) {
            Text(if (prefs.mode == SelectionMode.COMPARE) "Compare best match against" else "Pinned weather model")
            ForecastModel.entries.filter { it != ForecastModel.BEST_MATCH }.forEach { model ->
                FilterChip(selected = prefs.model == model, onClick = { onChange(prefs.copy(model = model)) }, label = { Text(model.label) })
            }
        }
        for ((group, metrics) in listOf(HelpGroup.WEATHER to weatherMetrics, HelpGroup.AIR to airMetrics)) {
            SourceGroup(group, { help = it }) {
                metrics.forEachIndexed { index, metric ->
                    if (index > 0) SourceDivider()
                    val name = metric.settingsLabel()
                    val tag = "choose_${metric.id}"
                    SourceRow(name, tag, metric.id, prefs.sourceFor(metric), metric.options(),
                        { it.title }, { "${tag}_$it" }) { choice ->
                        onChange(prefs.copy(metricSources = prefs.metricSources + (metric.id to choice)))
                    }
                }
            }
        }
        SourceGroup(HelpGroup.SKY, { help = it }) {
            Element.entries.forEachIndexed { index, element ->
                if (index > 0) SourceDivider()
                val tag = "choose_$element"
                SourceRow(element.title, tag, element.name, prefs.choice(element), SourceChoice.entries,
                    { element.sourceLabel(it) }, { "${tag}_$it" }) { choice ->
                    onChange(prefs.copy(sources = prefs.sources + (element to choice)))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Allow fallback if a model fails", Modifier.weight(1f))
            Switch(prefs.fallback, { onChange(prefs.copy(fallback = it)) },
                Modifier.semantics { contentDescription = "Allow fallback if a model fails" })
            SourceInfo(HelpGroup.FALLBACK) { help = it }
        }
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

@Composable
private fun SourceInfo(group: HelpGroup, show: (HelpGroup) -> Unit) {
    IconButton(onClick = { show(group) }, modifier = Modifier.testTag("info_$group")
        .semantics { contentDescription = "${group.title} information" }) {
        Text("ⓘ", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SourceGroup(group: HelpGroup, show: (HelpGroup) -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(group.title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            SourceInfo(group, show)
        }
        OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), content = content)
    }
}

@Composable
private fun SourceDivider() {
    HorizontalDivider(Modifier.padding(start = 50.dp, end = 14.dp))
}

@Composable
private fun <T> SourceRow(
    name: String, tag: String, icon: String?, selected: T, options: List<T>,
    label: (T) -> String, optionTag: (T) -> String, onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().testTag(tag)
            .clickable(role = Role.Button) { expanded = true }
            .heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) SourceIcon(icon)
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(label(selected), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
            SourceIcon(if (expanded) "up" else "down", 16)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = {
                    Text(label(option), color = if (option == selected) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                }, modifier = Modifier.testTag(optionTag(option)), onClick = {
                    expanded = false
                    onSelect(option)
                })
            }
        }
    }
}

@Composable
internal fun SourceIcon(id: String, sizeDp: Int = 24) {
    val tint = MaterialTheme.colorScheme.primary
    val path = remember(id) {
        val cloud = "M6 17 C0 17 1 9 6 9 C7 1 18 2 18 9 C24 9 24 17 18 17 Z"
        val shape = when (id) {
            Metrics.wind.id -> "M2 8 H12 C17 8 16 1 12 3 M2 12 H19 C23 12 23 6 19 7 M2 16 H13 C18 16 17 23 13 21"
            Metrics.humidity.id -> "M12 2 C10 6 5 10 5 15 A7 7 0 0 0 19 15 C19 10 14 6 12 2 Z M8 15 Q8 18 11 18"
            Metrics.rain.id -> cloud + " M7 19 l-1 3 M13 19 l-1 3 M19 19 l-1 3"
            Metrics.probability.id -> "M2 12 A10 9 0 0 1 22 12 Q19 9 16 12 Q12 9 8 12 Q5 9 2 12 Z M12 11 V19 Q10 23 8 19 M12 2 V3"
            Metrics.aqi.id -> cloud
            Metrics.pm25.id -> "M6 5h.4 M14 3h.4 M19 8h.4 M10 10h.4 M4 14h.4 M16 15h.4 M10 20h.4 M20 20h.4"
            "UV" -> "M17 12 A5 5 0 1 1 7 12 A5 5 0 1 1 17 12 M12 1 V4 M12 20 V23 M1 12 H4 M20 12 H23 M4 4 L6 6 M18 18 L20 20 M4 20 L6 18 M18 6 L20 4"
            "SUN" -> "M2 17 H22 M6 17 A6 6 0 0 1 18 17 M12 4 V7 M4 8 L6 10 M20 8 L18 10 M5 21 H19"
            "MOON" -> "M14 2 A10 10 0 1 0 22 15 A9 9 0 0 1 14 2 Z"
            "TIDE" -> "M2 6 Q5 3 9 6 T16 6 T22 6 M2 12 Q5 9 9 12 T16 12 T22 12 M2 18 Q5 15 9 18 T16 18 T22 18"
            "up" -> "M5 15 L12 8 L19 15"
            else -> "M5 9 L12 16 L19 9"
        }
        PathParser().parsePathString(shape).toPath()
    }
    Canvas(Modifier.size(sizeDp.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(if (id == Metrics.pm25.id) 2.8f else 1.8f,
                cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
