package com.joaosant0s.weatherapp.feature.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.*

internal enum class HelpGroup(val title: String) {
    DEFAULT("Default model"), WEATHER("Weather"), AIR("Air"), SKY("Sky & sea"), FALLBACK("Model fallback")
}

internal fun MetricDefinition.settingsLabel() = when (this) {
    Metrics.aqi -> "Air quality"
    Metrics.probability -> "Rain chance"
    else -> label
}

internal fun Element.sourceLabel(choice: SourceChoice) = when (choice) {
    SourceChoice.AUTO -> "Automatic"
    SourceChoice.PRIMARY -> primary
    SourceChoice.ALTERNATE -> alternate
    SourceChoice.COMPARE -> "Compare both"
}

private const val DOCS = "https://open-meteo.com/en/docs"

internal enum class Reference(val label: String, val url: String) {
    WEATHER("Open-Meteo forecast", DOCS),
    GFS("NOAA GFS", "$DOCS/gfs-api"),
    IFS("ECMWF IFS", "$DOCS/ecmwf-api"),
    AIR("CAMS air quality and UV", "$DOCS/air-quality-api"),
    USNO("US Naval Observatory", "https://aa.usno.navy.mil/data/api"),
    TIDES("Tábua de Maré API", "https://tabuamare.api.br/docs"),
    MARINE("Open-Meteo Marine", "$DOCS/marine-weather-api")
}

private class Explanation(val name: String, val text: String, vararg val links: Reference)
private class Topic(val name: String, val selected: String, val items: List<Explanation>)

private val gfs = Explanation(ForecastModel.GFS.label,
    "NOAA’s Global Forecast System is a US model that predicts weather worldwide. Open-Meteo provides its forecast.", Reference.GFS)
private val ifs = Explanation(ForecastModel.ECMWF.label,
    "The European Centre for Medium-Range Weather Forecasts runs the Integrated Forecasting System. Open-Meteo provides its global forecast.", Reference.IFS)

private fun metricTopic(metric: MetricDefinition, prefs: Preferences): Topic {
    val main = selectedModel(prefs)
    val ref = when (main) {
        ForecastModel.GFS -> Reference.GFS
        ForecastModel.ECMWF -> Reference.IFS
        ForecastModel.BEST_MATCH -> Reference.WEATHER
    }
    val air = metric in airMetrics
    val items = metric.options().map { option ->
        when (option) {
            MetricSource.DEFAULT -> Explanation(option.title,
                "Follows your default forecast. Current choice is ${main.label}. Changing the default also changes this reading.", ref)
            MetricSource.AUTO -> if (air) Explanation(option.title,
                "Open-Meteo selects coverage from the Copernicus Atmosphere Monitoring Service (CAMS) for your location.", Reference.AIR)
            else Explanation(option.title,
                "Uses Open-Meteo’s best match for this reading even if you choose a specific default model.", Reference.WEATHER)
            MetricSource.GFS -> gfs
            MetricSource.ECMWF -> ifs
            MetricSource.GLOBAL -> Explanation(option.title,
                "Uses the worldwide CAMS forecast even where a regional forecast is available.", Reference.AIR)
            MetricSource.COMPARE -> if (air) Explanation(option.title,
                "Tap the reading to compare automatic and global forecasts. Both may use the same global data.", Reference.AIR)
            else Explanation(option.title,
                "Keeps the main reading visible. Tap it in the forecast to compare best match, GFS and IFS when available.",
                Reference.WEATHER, Reference.GFS, Reference.IFS)
        }
    }
    return Topic(metric.settingsLabel(), prefs.sourceFor(metric).title, items)
}

private fun skyTopic(element: Element, prefs: Preferences): Topic {
    val (first, second) = with(element) {
        when (this) {
            Element.UV -> Explanation(primary, "Average UV index over the preceding hour.", Reference.WEATHER) to
                Explanation(alternate, "UV index at the forecast hour from the Copernicus Atmosphere Monitoring Service.", Reference.AIR)
            Element.SUN -> Explanation(primary, "Daily sunrise and sunset from the local forecast.", Reference.WEATHER) to
                Explanation(alternate, "Sunrise and sunset calculated by the US Naval Observatory for this location.", Reference.USNO)
            Element.MOON -> Explanation(primary, "US Naval Observatory moonrise, moonset, phase and illumination at local noon.", Reference.USNO) to
                Explanation(alternate, "Uses forecast lunar data and estimates illumination from the phase.", Reference.WEATHER)
            Element.TIDE -> Explanation(primary, "Uses a Brazilian tide table when a station is within 40 km.", Reference.TIDES) to
                Explanation(alternate, "Estimates high and low tides from hourly modeled sea levels. Station tables may use a different reference height.", Reference.MARINE)
        }
    }
    val links = (first.links.toList() + second.links).toTypedArray()
    return Topic(element.title, element.sourceLabel(prefs.choice(element)), listOf(
        Explanation(element.sourceLabel(SourceChoice.AUTO),
            "Prefers ${first.name}. Uses ${second.name} if the first source is unavailable or only has saved data while the other has fresh data.", *links),
        first, second,
        Explanation(element.sourceLabel(SourceChoice.COMPARE),
            "Uses the automatic choice for the main reading and shows both available sources in the forecast panel.", *links)
    ))
}

private fun topics(group: HelpGroup, prefs: Preferences): List<Topic> = when (group) {
    HelpGroup.DEFAULT -> listOf(Topic(group.title, methodLabel(prefs.mode), listOf(
        Explanation(methodLabel(SelectionMode.AUTOMATIC), "Open-Meteo selects a suitable forecast for your location. Readings set to Main model follow this choice.", Reference.WEATHER),
        Explanation(methodLabel(SelectionMode.PINNED), "Choose NOAA GFS or ECMWF IFS for the main forecast and any reading set to Main model.", Reference.GFS, Reference.IFS),
        Explanation(methodLabel(SelectionMode.COMPARE), "Keep Open-Meteo best match as the main forecast and compare its temperature with the model you choose.", Reference.WEATHER, Reference.GFS, Reference.IFS),
        gfs, ifs
    )))
    HelpGroup.WEATHER -> weatherMetrics.map { metricTopic(it, prefs) }
    HelpGroup.AIR -> airMetrics.map { metricTopic(it, prefs) }
    HelpGroup.SKY -> Element.entries.map { skyTopic(it, prefs) }
    HelpGroup.FALLBACK -> listOf(Topic(group.title, if (prefs.fallback) "On" else "Off", listOf(
        Explanation("On", "If a selected feed fails, the app can use best match for the default model, the main forecast for a weather reading, or automatic coverage for CAMS Global. Sky & sea has separate rules."),
        Explanation("Off", "Unavailable feeds can leave readings blank. Automatic choices in Sky & sea still use their own backup sources.")
    )))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourceHelpDialog(group: HelpGroup, prefs: Preferences, dismiss: () -> Unit) {
    val pages = remember(group, prefs) { topics(group, prefs) }
    var index by rememberSaveable(group) { mutableIntStateOf(0) }
    val page = pages[index]
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    AlertDialog(onDismissRequest = dismiss, title = {
        Text(if (group == HelpGroup.FALLBACK) group.title else "${group.title} sources")
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } }, text = {
        Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
            if (pages.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pages.forEachIndexed { i, topic ->
                        FilterChip(selected = index == i, onClick = { index = i },
                            modifier = Modifier.testTag("help_topic_$i"), label = { Text(topic.name) })
                    }
                }
            }
            var expanded by rememberSaveable(index, page.selected) { mutableStateOf(page.selected) }
            page.items.forEachIndexed { i, item ->
                val open = expanded == item.name
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().testTag("help_option_$i")
                    .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                    .clickable(role = Role.Button) { expanded = if (open) "" else item.name }
                    .heightIn(min = 48.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    if (item.name == page.selected) Text("Selected", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium)
                    SourceIcon(if (open) "up" else "down", 16)
                }
                if (open) {
                    Text(item.text, Modifier.padding(bottom = 8.dp))
                    item.links.forEach { link ->
                        TextButton(onClick = {
                            try {
                                uri.openUri(link.url)
                            } catch (_: IllegalArgumentException) {
                                Toast.makeText(context, "No browser available to open this link", Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("${link.label} ↗") }
                    }
                }
            }
        }
    })
}
