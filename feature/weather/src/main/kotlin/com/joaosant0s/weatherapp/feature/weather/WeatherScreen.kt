package com.joaosant0s.weatherapp.feature.weather

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private fun value(n: Double?, unit: String = "") = n?.let { (if(unit=="mm" || unit=="µg/m³") "%.1f".format(it) else it.roundToInt().toString()) + unit } ?: "—"
private fun source(p: Provenance?) = p?.let { "${it.provider} · ${it.model}" } ?: "Source unavailable"
private fun stamp(at: Instant, zone: ZoneId) = DateTimeFormatter.ofPattern("EEE HH:mm").withZone(zone).format(at)

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun WeatherScreen(place: Place?, dashboard: Dashboard, prefs: Preferences, onRefresh: () -> Unit, onLocation: () -> Unit, onSources: () -> Unit, onRetryAir: () -> Unit) {
    var dateChoice by rememberSaveable(place?.latitude, place?.longitude) { mutableStateOf<String?>(null) }
    var hourChoice by rememberSaveable(place?.latitude, place?.longitude) { mutableStateOf<Long?>(null) }
    var detail by remember { mutableStateOf<Sample?>(null) }
    var summary by rememberSaveable { mutableStateOf(false) }
    val weather=dashboard.weather.value
    val air=dashboard.air.value
    val zone=runCatching { ZoneId.of(weather?.timezone ?: "UTC") }.getOrDefault(ZoneId.of("UTC"))
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(zone) { while(true) { now=Instant.now(); kotlinx.coroutines.delay(30_000) } }
    val today=now.atZone(zone).toLocalDate()
    val days=weather?.days.orEmpty().filter { runCatching { LocalDate.parse(it.date)>=today }.getOrDefault(false) }
    val date=days.find { it.date==dateChoice }?.let { LocalDate.parse(it.date) } ?: days.firstOrNull()?.let { LocalDate.parse(it.date) } ?: today
    val day=days.find { it.date==date.toString() }
    val hours=forecastHoursForDay(weather?.hourly.orEmpty(),date,zone,now).filterIndexed { i,_ -> i%prefs.hourlyStep==0 }
    val current=weather?.current.orEmpty()
    val canShowNow=date==today && current.any { it.metricId==Metrics.temperature.id && it.validAt.atZone(zone).toLocalDate()==today }
    val showNow=canShowNow && hourChoice==null
    val selectedAt=hours.find { it.epochSecond==hourChoice } ?: if(date==today) hours.firstOrNull() else hours.find { it.atZone(zone).hour==12 } ?: hours.firstOrNull()
    val chosen=if(showNow) current else weather?.hourly.orEmpty().filter { it.validAt==selectedAt }
    fun reading(id: String)=chosen.find { it.metricId==id }
    val airReadings=if(showNow) air?.current.orEmpty() else air?.hourly.orEmpty().filter { it.validAt==selectedAt }
    val timeLabel=if(showNow) "Now" else selectedAt?.let { DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(it) } ?: "No hourly data"
    val dayLabel=if(date==today) "Today" else date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    val listState=rememberLazyListState()
    val scope=rememberCoroutineScope()
    val weatherSource=weather?.source
    fun refreshFromTop() {
        if(place==null || dashboard.refreshing) return
        scope.launch { listState.animateScrollToItem(0) }
        onRefresh()
    }
    PullToRefreshBox(isRefreshing=dashboard.refreshing,onRefresh={refreshFromTop()},modifier=Modifier.fillMaxSize().testTag("weather_refresh")) {
    LazyColumn(state=listState, modifier=Modifier.fillMaxSize().testTag("weather_panel"), contentPadding=PaddingValues(18.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                Text(place?.name ?: "Your weather, precisely",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
                TextButton(onClick=onLocation) { Text("Location") }
            }
        }
        if(place==null) item { Button(onClick=onLocation) { Text("Choose location") } }
        else {
            if(dashboard.refreshing) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            dashboard.weather.error?.let { item { Notice("Weather",it,dashboard.weather.cached,::refreshFromTop) } }
            dashboard.air.error?.let { item { Notice("Air quality",it,dashboard.air.cached,onRetryAir) } }
            item {
                Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer), modifier=Modifier.fillMaxWidth().testTag("day_panel")) {
                    Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text("$dayLabel · $timeLabel",Modifier.testTag("panel_time"),style=MaterialTheme.typography.titleMedium)
                        val temperature=reading(Metrics.temperature.id)
                        val feels=reading(Metrics.feelsLike.id)
                        Row(Modifier.fillMaxWidth().testTag("temperature_cell"),horizontalArrangement=Arrangement.spacedBy(16.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                Text(value(temperature?.value,"°"),Modifier.testTag("panel_temperature").clickable(enabled=temperature!=null) { detail=temperature },style=MaterialTheme.typography.displayLarge)
                                Text("Feels like "+value(feels?.value,"°"),Modifier.testTag("panel_feels").clickable(enabled=feels!=null) { detail=feels },style=MaterialTheme.typography.titleMedium)
                            }
                            ConditionGlyph(reading(Metrics.condition.id)?.value,reading(Metrics.daylight.id)?.value?.let { it==1.0 },Modifier.size(64.dp).testTag("panel_condition"))
                        }
                        if(source(temperature?.source ?: weatherSource)==source(feels?.source ?: weatherSource)) {
                            Text("Temperature & feels like · "+source(temperature?.source ?: weatherSource),style=MaterialTheme.typography.labelSmall)
                        } else {
                            Text("Temperature · "+source(temperature?.source ?: weatherSource),style=MaterialTheme.typography.labelSmall)
                            Text("Feels like · "+source(feels?.source ?: weatherSource),style=MaterialTheme.typography.labelSmall)
                        }
                        day?.let { Text("${value(it.high,"°")} / ${value(it.low,"°")} · High / Low",style=MaterialTheme.typography.bodySmall) }
                        Text("${if(dashboard.weather.cached) "Saved · " else ""}${zone.id}",style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item {
                Text(if(date==today) "Rest of today" else date.format(DateTimeFormatter.ofPattern("EEEE")),style=MaterialTheme.typography.titleMedium)
                Text("${prefs.hourlyStep}-hour intervals · Local day ends at midnight",style=MaterialTheme.typography.labelSmall)
            }
            item {
                key(date,place.latitude,place.longitude) {
                    val hourState=rememberLazyListState()
                    val displayedHours=hours.filter { !canShowNow || it>current.firstOrNull { s->s.metricId==Metrics.temperature.id }!!.validAt }
                    LaunchedEffect(selectedAt,showNow) {
                        val index=if(showNow) 0 else displayedHours.indexOf(selectedAt).let { if(it<0) -1 else it+if(canShowNow) 1 else 0 }
                        if(index>=0) hourState.animateScrollToItem(index)
                    }
                    LazyRow(state=hourState,horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.testTag("hour_timeline")) {
                        if(canShowNow) item(key="now") {
                            HourTile("Now",current,showNow,"hour_now") { hourChoice=null }
                        }
                        items(displayedHours,key={it.epochSecond}) { at ->
                            val samples=weather?.hourly.orEmpty().filter { it.validAt==at }
                            HourTile(DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(at),samples,!showNow && at==selectedAt,"hour_${at.epochSecond}") { hourChoice=at.epochSecond }
                        }
                    }
                }
                if(hours.isEmpty() && !canShowNow) Text("Hourly forecast unavailable for this day.",style=MaterialTheme.typography.bodySmall)
            }
            item { Text("Next days",style=MaterialTheme.typography.titleMedium) }
            item {
                LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.testTag("day_timeline")) {
                    items(days,key={it.date}) { preview ->
                        val previewDate=LocalDate.parse(preview.date)
                        val selected=preview.date==date.toString()
                        OutlinedCard(onClick={ dateChoice=preview.date; hourChoice=null; summary=false; scope.launch { listState.animateScrollToItem(0) } },
                            border=BorderStroke(if(selected) 2.dp else 1.dp,if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            colors=CardDefaults.outlinedCardColors(containerColor=if(selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface),
                            modifier=Modifier.width(90.dp).testTag("day_${preview.date}").semantics { this.selected=selected }) {
                            Column(Modifier.fillMaxWidth().padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Text(if(previewDate==today) "Today" else previewDate.format(DateTimeFormatter.ofPattern("EEE")),style=MaterialTheme.typography.labelLarge)
                                ConditionGlyph(preview.condition,true,Modifier.size(32.dp))
                                Text("${value(preview.high,"°")}/${value(preview.low,"°")}",style=MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text("$dayLabel · $timeLabel",style=MaterialTheme.typography.titleMedium)
                    TextButton(onClick=onSources) { Text("Sources") }
                }
            }
            val metricSpecs=listOf(Triple(Metrics.wind,"wind",reading(Metrics.wind.id)),Triple(Metrics.humidity,"humidity",reading(Metrics.humidity.id)),Triple(Metrics.rain,"rain",reading(Metrics.rain.id)),Triple(Metrics.probability,"chance",reading(Metrics.probability.id)),Triple(Metrics.aqi,"aqi",airReadings.find { it.metricId==Metrics.aqi.id }),Triple(Metrics.pm25,"pm",airReadings.find { it.metricId==Metrics.pm25.id }))
            metricSpecs.chunked(2).forEach { pair -> item {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    pair.forEach { (metric,kind,sample) ->
                        MetricTile(metric,kind,sample,if(kind=="aqi" || kind=="pm") air?.source else weatherSource,
                            if(kind=="wind") reading(Metrics.windDirection.id)?.value else null,
                            if(kind=="aqi" || kind=="pm") dashboard.air.cached else dashboard.weather.cached,
                            Modifier.weight(1f)) { sample?.let { detail=it } }
                    }
                }
            } }
            if(prefs.showUv) item { Text("UV daily maximum ${value(day?.uvMax)} · ${source(weatherSource)}",style=MaterialTheme.typography.bodySmall) }
            item { TextButton(onClick={summary=!summary}) { Text(if(summary) "Hide day summary" else "Day summary") } }
            if(summary) item {
                val dayHumidity=weather?.hourly.orEmpty().filter { it.metricId==Metrics.humidity.id && it.validAt.atZone(zone).toLocalDate()==date }
                val dayAir=air?.hourly.orEmpty().filter { it.metricId==Metrics.aqi.id && it.validAt.atZone(zone).toLocalDate()==date }
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("Precipitation total ${value(day?.rainMm,"mm")} · Max hourly probability ${value(day?.rainProbability,"%")}")
                    Text("Max wind ${value(day?.wind,"km/h")} · Dominant ${windDirectionDescription(day?.windDirection,day?.wind)}")
                    Text("Humidity ${value(dayHumidity.minOfOrNull{it.value},"%")}–${value(dayHumidity.maxOfOrNull{it.value},"%")}")
                    Text(source(weatherSource),style=MaterialTheme.typography.labelSmall)
                    Text("Max available hourly US AQI ${value(dayAir.maxOfOrNull{it.value})}${if(dashboard.air.cached) " · Saved" else ""}")
                    Text(source(air?.source),style=MaterialTheme.typography.labelSmall)
                }
            }
            if(prefs.mode==SelectionMode.COMPARE) item {
                val comparison=dashboard.comparison.value
                val other=if(showNow) comparison?.current?.find { it.metricId==Metrics.temperature.id } else comparison?.hourly?.find { it.metricId==Metrics.temperature.id && it.validAt==selectedAt }
                Text("${weather?.source?.model}: ${value(reading(Metrics.temperature.id)?.value,"°")} · ${comparison?.source?.model ?: prefs.model.label}: ${value(other?.value,"°")}",style=MaterialTheme.typography.bodySmall)
                dashboard.comparison.error?.let { Notice("Comparison",it,dashboard.comparison.cached,onRefresh) }
            }
            item { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) { Button(onClick=::refreshFromTop,enabled=!dashboard.refreshing,modifier=Modifier.testTag("refresh_button")) { Text("Refresh") }; OutlinedButton(onClick=onSources) { Text("Settings") } } }
            item { Text("Modeled forecasts · Arrows show wind travel direction. Missing measurements stay unavailable. Daily air-quality summaries use available hours only.",style=MaterialTheme.typography.labelSmall) }
        }
    }
    }
    detail?.let { sample ->
        val metric=Metrics.all.find { it.id==sample.metricId }
        AlertDialog(onDismissRequest={detail=null},title={Text(metric?.label ?: sample.metricId)},text={ Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(value(sample.value,metric?.unit.orEmpty()),style=MaterialTheme.typography.headlineMedium)
            if(sample.metricId==Metrics.wind.id) {
                val direction=(weather?.current.orEmpty()+weather?.hourly.orEmpty()).find { it.metricId==Metrics.windDirection.id && it.validAt==sample.validAt }
                Text(windDirectionDescription(direction?.value,sample.value)); Text("Arrow points toward travel, opposite the source bearing.")
            }
            Text(source(sample.source)); Text("Valid ${stamp(sample.validAt,zone)}\nFetched ${stamp(sample.source.fetchedAt,zone)}")
            if(metric?.aggregation==Aggregation.SUM) Text("Accumulation over the preceding ${sample.intervalSeconds/60} minutes.")
            Text("Modeled estimate")
        } },confirmButton={TextButton(onClick={detail=null}) {Text("Close")} })
    }
}

@Composable private fun HourTile(label: String, samples: List<Sample>, selected: Boolean, tag: String, onClick: () -> Unit) {
    fun v(id: String)=samples.find { it.metricId==id }?.value
    OutlinedCard(onClick=onClick,border=BorderStroke(if(selected) 2.dp else 1.dp,if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        colors=CardDefaults.outlinedCardColors(containerColor=if(selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface), modifier=Modifier.width(92.dp).testTag(tag).semantics { this.selected=selected }) {
        Column(Modifier.fillMaxWidth().padding(10.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(value(v(Metrics.temperature.id),"°"),style=MaterialTheme.typography.titleLarge)
            ConditionGlyph(v(Metrics.condition.id),v(Metrics.daylight.id)?.let{it==1.0},Modifier.size(30.dp))
            Text(label,style=MaterialTheme.typography.labelLarge)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)) { WeatherGlyph("wind",windDirectionDescription(v(Metrics.windDirection.id),v(Metrics.wind.id)),Modifier.size(18.dp),if(v(Metrics.wind.id)==0.0) null else v(Metrics.windDirection.id)); Text(value(v(Metrics.wind.id)),style=MaterialTheme.typography.labelMedium) }
            Text("km/h",style=MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable private fun MetricTile(metric: MetricDefinition, kind: String, sample: Sample?, fallbackSource: Provenance?, bearing: Double?, cached: Boolean, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(onClick=onClick,modifier=modifier.testTag("metric_${metric.id}")) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) { WeatherGlyph(kind,metric.label,Modifier.size(20.dp),if(sample?.value==0.0) null else bearing); Text(metric.label,style=MaterialTheme.typography.labelMedium) }
            Text(value(sample?.value,metric.unit),style=MaterialTheme.typography.titleLarge)
            if(kind=="wind") Text(windDirectionDescription(bearing,sample?.value),style=MaterialTheme.typography.labelSmall)
            Text(source(sample?.source ?: fallbackSource),style=MaterialTheme.typography.labelSmall)
            if(sample==null) Text("Unavailable for this time",style=MaterialTheme.typography.labelSmall)
            else if(cached) Text("Saved",style=MaterialTheme.typography.labelSmall)
        }
    }
}
@Composable private fun Notice(title: String, message: String, cached: Boolean, retry: () -> Unit) {
    Column { Text("$title${if(cached) " · Saved data" else ""}",style=MaterialTheme.typography.titleSmall); Text(message,style=MaterialTheme.typography.bodySmall); TextButton(onClick=retry) { Text("Retry") } }
}
