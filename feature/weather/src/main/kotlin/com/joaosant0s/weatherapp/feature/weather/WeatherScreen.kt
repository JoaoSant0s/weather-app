package com.joaosant0s.weatherapp.feature.weather

import com.joaosant0s.weatherapp.core.ui.attributed
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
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
@Composable fun WeatherScreen(place: Place?, dashboard: Dashboard, prefs: Preferences, onRefresh: () -> Unit, onLocation: () -> Unit, onSources: () -> Unit, onRetryAir: () -> Unit, offline: Boolean = false,
    loadSky: (suspend (Place, LocalDate, ZoneId, Boolean) -> SkyData)? = null) {
    var dateChoice by rememberSaveable(place?.latitude, place?.longitude) { mutableStateOf<String?>(null) }
    var hourChoice by rememberSaveable(place?.latitude, place?.longitude) { mutableStateOf<Long?>(null) }
    var detail by remember { mutableStateOf<Sample?>(null) }
    var summary by rememberSaveable { mutableStateOf(false) }
    val weather=dashboard.weather.value
    val air=dashboard.air.value
    val windData = dashboard.weatherFor(Metrics.wind, prefs).value
    val humidityData = dashboard.weatherFor(Metrics.humidity, prefs).value
    val rainData = dashboard.weatherFor(Metrics.rain, prefs).value
    val chanceData = dashboard.weatherFor(Metrics.probability, prefs).value
    val aqiData = dashboard.airFor(Metrics.aqi, prefs).value
    val zone=runCatching { ZoneId.of(weather?.timezone ?: "UTC") }.getOrDefault(ZoneId.of("UTC"))
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(zone) { while(true) { now=Instant.now(); kotlinx.coroutines.delay(30_000) } }
    val today=now.atZone(zone).toLocalDate()
    val days=weather?.days.orEmpty().filter { runCatching { LocalDate.parse(it.date)>=today }.getOrDefault(false) }
    val date=days.find { it.date==dateChoice }?.let { LocalDate.parse(it.date) } ?: days.firstOrNull()?.let { LocalDate.parse(it.date) } ?: today
    val day=days.find { it.date==date.toString() }
    val hours = forecastHoursForDay(weather?.hourly.orEmpty(), date, zone, now)
    val skyByDay = remember(weather, zone) {
        val grouped = weather?.hourly.orEmpty().groupBy { it.validAt.atZone(zone).toLocalDate().toString() }
        weather?.days.orEmpty().associate { it.date to dailySky(it, grouped[it.date].orEmpty()) }
    }
    val current=weather?.current.orEmpty()
    val canShowNow=date==today && current.any { it.metricId==Metrics.temperature.id && it.validAt.atZone(zone).toLocalDate()==today }
    val showNow=canShowNow && hourChoice==null
    val selectedAt=hours.find { it.epochSecond==hourChoice } ?: if(date==today) hours.firstOrNull() else morningHour(hours, zone)
    val moment = if (showNow) current.first().validAt else selectedAt ?: date.atTime(7,0).atZone(zone).toInstant()
    val minute = moment.atZone(zone).toLocalTime().toSecondOfDay()/60
    var sky by remember(place,date,zone) { mutableStateOf<SkyData?>(null) }
    LaunchedEffect(place,date,zone,offline,weather?.source?.fetchedAt) {
        if (place != null && weather != null && loadSky != null) sky = loadSky(place,date,zone,offline)
    }
    val uvChoice = prefs.choice(Element.UV)
    fun uvAt(samples: List<Sample>, at: Instant, cached: Boolean) = samples.firstOrNull {
        it.metricId == Metrics.uv.id && it.validAt >= at && it.validAt < at.plusSeconds(3600)
    }?.let { Reading(it, it.source.fetchedAt, cached) }
    fun firstUv(at: Instant) = uvAt(weather?.hourly.orEmpty(), at, dashboard.weather.cached)
    fun otherUv(at: Instant) = uvAt(air?.hourly.orEmpty(), at, dashboard.air.cached)
    fun withUv(samples: List<Sample>, at: Instant): List<Sample> {
        val chosenUv = uvChoice.pick(firstUv(at),otherUv(at))?.data
        val wind = if (samples === current) windData?.current else windData?.hourly?.filter { it.validAt == at }
        val ids = setOf(Metrics.wind.id, Metrics.windDirection.id)
        return samples.filterNot { it.metricId == Metrics.uv.id || it.metricId in ids } +
            wind.orEmpty().filter { it.metricId in ids } + listOfNotNull(chosenUv)
    }
    val chosen=if(showNow) current else weather?.hourly.orEmpty().filter { it.validAt==selectedAt }
    fun reading(id: String)=chosen.find { it.metricId==id }
    fun weatherReading(data: WeatherData?, metric: MetricDefinition): Sample? {
        if (showNow && metric != Metrics.probability) return data?.current?.find { it.metricId == metric.id }
        return data?.hourly?.find { it.metricId == metric.id && it.validAt >= moment && it.validAt < moment.plusSeconds(3600) }
    }
    fun airReading(data: AirData?, metric: MetricDefinition) =
        if (showNow) data?.current?.find { it.metricId == metric.id }
        else data?.hourly?.find { it.metricId == metric.id && it.validAt == selectedAt }
    fun dayFor(data: WeatherData?) = data?.days?.find { it.date == date.toString() }
    val timeLabel=if(showNow && (offline || dashboard.weather.cached)) stamp(current.first().validAt, zone) else if(showNow) "Now" else selectedAt?.let { DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(it) } ?: "No hourly data"
    val dayLabel=if(date==today) "Today" else date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    val listState=rememberLazyListState()
    LaunchedEffect(place) { listState.scrollToItem(0) }
    val savedAt = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm z").withZone(zone)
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(onClick = onLocation, shape = RoundedCornerShape(22.dp), shadowElevation = 4.dp,
                    modifier = Modifier.weight(1f).testTag("location_picker")) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(painterResource(R.drawable.ic_pin), null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(place?.name?.substringBefore(",") ?: "Choose location",
                                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            place?.name?.substringAfter(",", "")?.trim()?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Icon(painterResource(R.drawable.ic_expand), "Change location")
                    }
                }
                IconButton(onClick = onSources) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
            }
        }
        if (offline || dashboard.weather.cached || dashboard.air.cached) item {
            Column(Modifier.padding(horizontal = 4.dp).testTag("cache_status")) {
                val status = when {
                    !offline -> "Using saved data"
                    place == null -> "Offline · Connect to find a location"
                    weather == null -> "Offline · No saved forecast for this location"
                    else -> "Offline · Using saved weather"
                }
                Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (weather != null && (offline || dashboard.weather.cached))
                    Text("Weather saved " + savedAt.format(weather.source.fetchedAt), style = MaterialTheme.typography.bodySmall)
                if (air != null && (offline || dashboard.air.cached) && (weather == null || !dashboard.weather.cached || air.source.fetchedAt != weather.source.fetchedAt))
                    Text("Air quality saved " + savedAt.format(air.source.fetchedAt), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (place == null) item {
            Text("Choose a location above to see your forecast.", style = MaterialTheme.typography.bodyMedium)
        } else {
            if (!offline) dashboard.weather.error?.let { item { Notice("Weather",it,dashboard.weather.cached,::refreshFromTop) } }
            if (!offline) dashboard.air.error?.let { item { Notice("Air quality",it,dashboard.air.cached,onRetryAir) } }
            if (weather == null && air == null) return@LazyColumn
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
                            Text(attributed("Temperature & feels like · "+source(temperature?.source ?: weatherSource)), style=MaterialTheme.typography.labelSmall)
                        } else {
                            Text(attributed("Temperature · "+source(temperature?.source ?: weatherSource)), style=MaterialTheme.typography.labelSmall)
                            Text(attributed("Feels like · "+source(feels?.source ?: weatherSource)), style=MaterialTheme.typography.labelSmall)
                        }
                        day?.let { Text("${value(it.high,"°")} / ${value(it.low,"°")} · High / Low",style=MaterialTheme.typography.bodySmall) }
                        Text("${if(dashboard.weather.cached) "Saved · " else ""}${zone.id}",style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item {
                Text(if(date==today) "Rest of today" else date.format(DateTimeFormatter.ofPattern("EEEE")),style=MaterialTheme.typography.titleMedium)
                Text("Wind (km/h) · ${source(windData?.source)}", style = MaterialTheme.typography.labelSmall)
                Text("Daily UV peak ${value(day?.uvMax)} · ${source(weatherSource)}", style = MaterialTheme.typography.labelSmall)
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
                            val currentTime = current.first().validAt
                            HourTile(if (offline || dashboard.weather.cached) DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(current.first().validAt) else "Now",withUv(current,currentTime),showNow,"hour_now") { hourChoice=null }
                        }
                        items(displayedHours,key={it.epochSecond}) { at ->
                            val samples=weather?.hourly.orEmpty().filter { it.validAt==at }
                            HourTile(DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(at),withUv(samples,at),!showNow && at==selectedAt,"hour_${at.epochSecond}") { hourChoice=at.epochSecond }
                        }
                    }
                }
                if(hours.isEmpty() && !canShowNow) Text("Hourly forecast unavailable for this day.",style=MaterialTheme.typography.bodySmall)
            }
            item {
                Sources(Element.UV,uvChoice,firstUv(moment),otherUv(moment),
                    place.name + " · " + timeLabel + " · Hourly mean / CAMS instant",zone) {
                    "UV %.1f".format(it.value) + " · " + it.source.model + " · " + stamp(it.validAt,zone)
                }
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
                                val symbol = skyByDay[preview.date] ?: skySymbol(preview.condition)
                                WeatherGlyph(symbol.name, symbol.name.lowercase().replace('_', ' '), Modifier.size(32.dp))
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
            item {
                MetricGrid {
                    weatherMetrics.forEach { metric ->
                        val section = dashboard.weatherFor(metric, prefs)
                        val sample = weatherReading(section.value, metric)
                        val kind = when (metric) {
                            Metrics.wind -> "wind"
                            Metrics.humidity -> "humidity"
                            Metrics.rain -> "rain"
                            else -> "chance"
                        }
                        val requested = prefs.sourceFor(metric).model
                        val backup = requested != null && section.value != null && section.value?.source?.model != requested.label
                        MetricTile(metric, kind, sample, section.value?.source,
                            if (metric == Metrics.wind) weatherReading(windData, Metrics.windDirection)?.value else null,
                            section.cached, backup, Modifier) { detail = sample }
                    }
                }
            }
            item {
                OutlinedCard(Modifier.fillMaxWidth().testTag("air_card")) {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            WeatherGlyph("aqi","Air quality",Modifier.size(20.dp))
                            Text("Air quality",style=MaterialTheme.typography.titleMedium)
                        }
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            airMetrics.forEachIndexed { i, metric ->
                                if (i == 1) VerticalDivider()
                                val section = dashboard.airFor(metric,prefs)
                                val sample = airReading(section.value,metric)
                                val backup = prefs.sourceFor(metric)==MetricSource.GLOBAL && section.value != null && section.value !== dashboard.globalAir.value
                                Column(Modifier.weight(1f).testTag("metric_${metric.id}").clickable(enabled=sample!=null) { detail=sample },
                                    verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                    Text(if (i==0) "US AQI" else "PM2.5 · µg/m³",style=MaterialTheme.typography.labelMedium)
                                    Text(if (i==0) value(sample?.value) else sample?.let { "%.1f".format(it.value) } ?: "—",
                                        style=MaterialTheme.typography.titleLarge)
                                    SourceLabel(sample,section.value?.source,section.cached,backup)
                                }
                            }
                        }
                        if (air != null || dashboard.globalAir.value != null) {
                            Text(attributed("Copernicus CAMS Global · CAMS ENSEMBLE where available · Open-Meteo"),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            if (loadSky != null && weather != null) {
                if (sky == null) item { Text("Loading sun, moon and tides…") }
                sky?.let { data ->
                    item { OrbitCard(Element.SUN,prefs.choice(Element.SUN),data.sun,data.otherSun,minute,place.name,zone) }
                    item { OrbitCard(Element.MOON,prefs.choice(Element.MOON),data.moon,data.otherMoon,minute,place.name,zone) }
                    if (data.station != null) item { TideCard(data,prefs.choice(Element.TIDE),minute,zone) }
                }
            }
            item { TextButton(onClick={summary=!summary}) { Text(if(summary) "Hide day summary" else "Day summary") } }
            if(summary) item {
                val dayHumidity=humidityData?.hourly.orEmpty().filter { it.metricId==Metrics.humidity.id && it.validAt.atZone(zone).toLocalDate()==date }
                val dayAir=aqiData?.hourly.orEmpty().filter { it.metricId==Metrics.aqi.id && it.validAt.atZone(zone).toLocalDate()==date }
                Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("Precipitation total ${value(dayFor(rainData)?.rainMm,"mm")} · Max hourly probability ${value(dayFor(chanceData)?.rainProbability,"%")}")
                    Text("Max wind ${value(dayFor(windData)?.wind,"km/h")} · Dominant ${windDirectionDescription(dayFor(windData)?.windDirection,dayFor(windData)?.wind)}")
                    Text("Humidity ${value(dayHumidity.minOfOrNull{it.value},"%")}–${value(dayHumidity.maxOfOrNull{it.value},"%")}")
                    Text(attributed(listOf(rainData,chanceData,windData,humidityData).map { source(it?.source) }.distinct().joinToString(" / ")), style=MaterialTheme.typography.labelSmall)
                    Text("Max available hourly US AQI ${value(dayAir.maxOfOrNull{it.value})}${if(dashboard.airFor(Metrics.aqi,prefs).cached) " · Saved" else ""}")
                    Text(attributed(source(aqiData?.source)), style=MaterialTheme.typography.labelSmall)
                }
            }
            if(prefs.mode==SelectionMode.COMPARE) item {
                val comparison=dashboard.comparison.value
                val other=if(showNow) comparison?.current?.find { it.metricId==Metrics.temperature.id } else comparison?.hourly?.find { it.metricId==Metrics.temperature.id && it.validAt==selectedAt }
                Text("${weather?.source?.model}: ${value(reading(Metrics.temperature.id)?.value,"°")} · ${comparison?.source?.model ?: prefs.model.label}: ${value(other?.value,"°")}",style=MaterialTheme.typography.bodySmall)
                if (comparison != null && dashboard.comparison.cached)
                    Text("Comparison saved " + savedAt.format(comparison.source.fetchedAt), style = MaterialTheme.typography.bodySmall)
                if (!offline) dashboard.comparison.error?.let { Notice("Comparison",it,dashboard.comparison.cached,onRefresh) }
            }
            item { Text("Modeled forecasts · Arrows show wind travel direction. Missing measurements stay unavailable. Daily air-quality summaries use available hours only.",style=MaterialTheme.typography.labelSmall) }
        }
    }
    }
    detail?.let { sample ->
        val metric=Metrics.all.find { it.id==sample.metricId }
        AlertDialog(onDismissRequest={detail=null},title={Text(metric?.label ?: sample.metricId)},text={ Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(value(sample.value,metric?.unit.orEmpty()),style=MaterialTheme.typography.headlineMedium)
            if(sample.metricId==Metrics.wind.id) {
                val direction=(windData?.current.orEmpty()+windData?.hourly.orEmpty()).find { it.metricId==Metrics.windDirection.id && it.validAt==sample.validAt }
                Text(windDirectionDescription(direction?.value,sample.value)); Text("Arrow points toward travel, opposite the source bearing.")
            }
            if (metric != null && prefs.sourceFor(metric) == MetricSource.COMPARE) {
                if (metric in airMetrics) {
                    listOf("CAMS auto" to air, "CAMS Global" to dashboard.globalAir.value).forEach { (name,data) ->
                        Text(name + " · " + value(airReading(data,metric)?.value,metric.unit))
                    }
                } else ForecastModel.entries.forEach { model ->
                    Text(model.label + " · " + value(weatherReading(dashboard.forModel(model)?.value,metric)?.value,metric.unit))
                }
            }
            Text(attributed(source(sample.source))); Text("Valid ${stamp(sample.validAt,zone)}\nFetched ${stamp(sample.source.fetchedAt,zone)}")
            if(metric?.aggregation==Aggregation.SUM) Text("Accumulation over the preceding ${sample.intervalSeconds/60} minutes.")
            Text("Modeled estimate")
        } },confirmButton={TextButton(onClick={detail=null}) {Text("Close")} })
    }
}

@Composable private fun HourTile(label: String, samples: List<Sample>, selected: Boolean, tag: String, onClick: () -> Unit) {
    fun v(id: String)=samples.find { it.metricId==id }?.value
    OutlinedCard(onClick=onClick,border=BorderStroke(if(selected) 2.dp else 1.dp,if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        colors=CardDefaults.outlinedCardColors(containerColor=if(selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface),
        modifier=Modifier.width(106.dp).testTag(tag).semantics { this.selected=selected }) {
        Column(Modifier.fillMaxWidth().padding(horizontal=5.dp,vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(label,style=MaterialTheme.typography.labelMedium)
            Text(value(v(Metrics.temperature.id),"°"),style=MaterialTheme.typography.titleLarge)
            ConditionGlyph(v(Metrics.condition.id),v(Metrics.daylight.id)?.let { it==1.0 },Modifier.size(29.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    WeatherGlyph("wind",windDirectionDescription(v(Metrics.windDirection.id),v(Metrics.wind.id)),
                        Modifier.size(16.dp),if(v(Metrics.wind.id)==0.0) null else v(Metrics.windDirection.id))
                    Text(value(v(Metrics.wind.id)),style=MaterialTheme.typography.labelMedium)
                }
                VerticalDivider(Modifier.height(16.dp))
                Text("UV " + (v(Metrics.uv.id)?.let { "%.1f".format(it) } ?: "—"),
                    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable private fun MetricGrid(content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { children, bounds ->
        val gap = 10.dp.roundToPx()
        val width = (bounds.maxWidth - gap) / 2
        val height = children.maxOf { it.maxIntrinsicHeight(width) }
        val cards = children.map { it.measure(Constraints.fixed(width, height)) }
        layout(bounds.maxWidth, height * 2 + gap) {
            cards.forEachIndexed { i, card -> card.placeRelative((i%2)*(width+gap), (i/2)*(height+gap)) }
        }
    }
}

@Composable private fun SourceLabel(sample: Sample?, fallbackSource: Provenance?, cached: Boolean, backup: Boolean) {
    val status = when {
        sample == null -> "Unavailable"
        cached && backup -> "Saved backup"
        cached -> "Saved"
        backup -> "Backup"
        else -> ""
    }
    val provider = sample?.source ?: fallbackSource
    val line = if (provider == null) "Source unavailable" else provider.provider + " · " +
        (if (provider.model == "Automatic best match") "Auto" else provider.model)
    Text(attributed(line + if(status.isEmpty()) "" else " · $status"), style=MaterialTheme.typography.labelSmall,minLines=2)
}

@Composable private fun MetricTile(metric: MetricDefinition, kind: String, sample: Sample?, fallbackSource: Provenance?,
    bearing: Double?, cached: Boolean, backup: Boolean, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(onClick=onClick,modifier=modifier.testTag("metric_${metric.id}")) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                WeatherGlyph(kind,metric.label,Modifier.size(18.dp),if(sample?.value==0.0) null else bearing)
                Text(if (kind=="chance") "Rain chance" else metric.label,style=MaterialTheme.typography.labelMedium)
            }
            Text(value(sample?.value,metric.unit),style=MaterialTheme.typography.titleLarge)
            Text(if(kind=="wind") windDirectionDescription(bearing,sample?.value) else
                when(kind) { "rain" -> "Accumulation"; "chance" -> "Hourly probability"; else -> "Relative humidity" },
                style=MaterialTheme.typography.labelSmall)
            SourceLabel(sample,fallbackSource,cached,backup)
        }
    }
}
@Composable private fun Notice(title: String, message: String, cached: Boolean, retry: () -> Unit) {
    Column { Text("$title${if(cached) " · Saved data" else ""}",style=MaterialTheme.typography.titleSmall); Text(message,style=MaterialTheme.typography.bodySmall); TextButton(onClick=retry) { Text("Retry") } }
}
