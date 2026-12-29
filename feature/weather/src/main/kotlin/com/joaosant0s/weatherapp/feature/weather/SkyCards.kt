package com.joaosant0s.weatherapp.feature.weather

import com.joaosant0s.weatherapp.core.ui.attributed
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.*
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.*

private fun clock(minute: Int?) = minute?.let { "%02d:%02d".format(it/60,it%60) } ?: "—"

@Composable
internal fun <T> Sources(element: Element, choice: SourceChoice, primary: Reading<T>?,
    alternate: Reading<T>?, location: String, zone: ZoneId, format: (T) -> String) {
    val chosen = choice.pick(primary, alternate)
    val backup = chosen != null && chosen === alternate
    val provider = if (chosen == null) "Unavailable" else if (backup) element.alternate else element.primary
    val label = if (backup && choice != SourceChoice.ALTERNATE) " · Backup" else ""
    var expanded by rememberSaveable(choice) { mutableStateOf(choice == SourceChoice.COMPARE) }
    val stamp = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm z").withZone(zone)
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.testTag("source_$element")) {
        Text(element.title + " · " + provider + label + (if (chosen?.saved == true) " · Saved" else "") +
            if (expanded) "  ▴" else "  ▾", style = MaterialTheme.typography.labelMedium)
    }
    if (expanded) {
        Column(Modifier.fillMaxWidth().testTag("details_$element"), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(location, style = MaterialTheme.typography.labelMedium)
            listOf(element.primary to primary, element.alternate to alternate).forEach { (name, item) ->
                Text(attributed(name + " · " + (item?.let { format(it.data) } ?: "Unavailable")),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item != null && item === chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                if (item != null) Text((if (item.saved) "Saved " else "Updated ") + stamp.format(item.fetched),
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun Curve(points: List<Pair<Int,Double>>, minute: Int, tint: Color, tide: Boolean = false) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.fillMaxWidth().height(92.dp).padding(vertical = 6.dp)) {
        val min = if (tide) points.minOf { it.second } else -1.0
        val max = if (tide) points.maxOf { it.second } else 1.0
        fun x(m: Int) = m / 1440f * size.width
        fun y(v: Double) = size.height * (0.92f - .84f * ((v-min)/(max-min).coerceAtLeast(.001)).toFloat())
        val base = if (tide) size.height else y(0.0)
        drawLine(ink.copy(alpha=.35f), Offset(0f,base),Offset(size.width,base),1.dp.toPx())
        val path = Path()
        val start = max(0, points.first().first)
        val end = min(1440, points.last().first)
        fun at(m: Int): Double {
            val i = points.indexOfLast { it.first <= m }.coerceIn(0,points.size-2)
            val (a,b) = points[i]
            val (c,d) = points[i+1]
            val t = (m-a).toDouble()/(c-a).coerceAtLeast(1)
            return b+(d-b)*(1-cos(PI*t))/2
        }
        path.moveTo(x(start),y(at(start)))
        for (m in start..end step 3) path.lineTo(x(m), y(at(m)))
        path.lineTo(x(end),y(at(end)))
        drawPath(path,tint,style=Stroke(2.dp.toPx()))
        path.lineTo(x(end),base); path.lineTo(x(start),base); path.close()
        drawPath(path,tint.copy(alpha=.2f))
        drawLine(ink.copy(alpha=.52f),Offset(x(minute),0f),Offset(x(minute),size.height),1.dp.toPx())
        if (minute in start..end) drawCircle(tint,4.dp.toPx(),Offset(x(minute),y(at(minute))))
    }
}

@Composable
private fun Moon(light: Int, waning: Boolean) {
    Canvas(Modifier.size(50.dp)) {
        drawCircle(Color(0xff536788))
        val r = size.width / 2
        for (i in 0 until size.height.toInt()) {
            val dx = sqrt(max(0f,r*r-(i-r)*(i-r)))
            val start = if (waning) r-dx else r+dx
            val stop = start + (if (waning) 1 else -1)*2*dx*light/100f
            if (light > 0) drawLine(Color(0xffe5edfc),Offset(start,i.toFloat()),Offset(stop,i.toFloat()),1.2f)
        }
    }
}

@Composable
internal fun OrbitCard(element: Element, choice: SourceChoice, first: Reading<Orbit>?, second: Reading<Orbit>?,
    minute: Int, location: String, zone: ZoneId) {
    val moon = element == Element.MOON
    val orbit = choice.pick(first,second)?.data
    OutlinedCard(Modifier.fillMaxWidth().testTag("card_$element")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (moon) "Moon phase" else "Sunrise & sunset",style=MaterialTheme.typography.titleMedium)
            if (orbit == null) Text("No data for this day") else {
                if (moon) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    orbit.light?.let { Moon(it, orbit.phase.startsWith("Waning") || orbit.phase.startsWith("Last")) }
                    Column {
                        Text(orbit.phase)
                        orbit.light?.let { Text("$it% illuminated",style=MaterialTheme.typography.bodySmall) }
                    }
                }
                val rise = orbit.rise
                val set = orbit.set
                val events = listOf(rise to "↑ Rise",set to "↓ Set").sortedBy { it.first ?: 1441 }
                if (rise != null && set != null && rise != set) {
                    val a = min(rise,set)
                    val b = max(rise,set)
                    val sign = if (rise < set) 1.0 else -1.0
                    val mid = (a+b)/2
                    val outer = (1440-b+a)/2
                    val points = listOf(b-1440 to 0.0,a-outer to -sign,a to 0.0,mid to sign,b to 0.0,b+outer to -sign,a+1440 to 0.0)
                    Curve(points,minute,if(moon) MaterialTheme.colorScheme.primary else Color(0xffe7a632))
                    if (!moon) {
                        val duration = (set-rise+1440)%1440
                        Text("${duration/60} h ${duration%60} min daylight",style=MaterialTheme.typography.labelMedium)
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround) {
                    events.forEach { (time,label) -> Text("$label  "+clock(time)) }
                }
            }
            Sources(element,choice,first,second,location,zone) {
                "↑ "+clock(it.rise)+"   ↓ "+clock(it.set)+(if(moon) " · "+it.phase+" "+(it.light?.let { n -> "$n%" } ?: "") else "")
            }
            Text(if(moon) "USNO illumination at noon · Open-Meteo illumination estimated from phase" else "Local time · Schematic path",
                style=MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun TideCard(data: SkyData, choice: SourceChoice, minute: Int, zone: ZoneId) {
    val selected = choice.pick(data.tides,data.marine)
    val events = selected?.data.orEmpty()
    OutlinedCard(Modifier.fillMaxWidth().testTag("card_TIDE")) {
        Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Tábua de marés", style=MaterialTheme.typography.titleMedium)
            Text(data.station.orEmpty(),style=MaterialTheme.typography.bodySmall)
            if (events.isEmpty()) Text("No predictions for this day") else {
                val next = events.firstOrNull { it.minute > minute }
                val at = events.find { it.minute == minute }
                val trend = when {
                    at != null -> if (at.high) "High tide" else "Low tide"
                    next != null -> if (next.high) "↗ Rising" else "↘ Falling"
                    events.last().high -> "↘ Falling"
                    else -> "↗ Rising"
                }
                Text(clock(minute)+" · "+trend,Modifier.testTag("tide_trend"))
                Curve(events.map { it.minute to it.meters },minute,MaterialTheme.colorScheme.primary,true)
                events.chunked(4).forEach { group ->
                    Row(Modifier.fillMaxWidth()) {
                        group.forEach { event ->
                            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(if (event.high) "↑ High" else "↓ Low",style=MaterialTheme.typography.labelMedium)
                                Text(clock(event.minute),color=if (event==next) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                Text("%.2f m".format(event.meters),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (next != null) Text("Next "+(if(next.high) "high" else "low")+" at "+clock(next.minute))
                Text(if (selected === data.marine) "Hourly model extrema · Mean sea level" else "Station table · Local height reference",style=MaterialTheme.typography.bodySmall)
            }
            Sources(Element.TIDE,choice,data.tides,data.marine,"Station and mean sea level use different references.",zone) { list ->
                list.joinToString(" · ") { clock(it.minute)+" %.2f m".format(it.meters) }
            }
            if (data.marine != null) {
                Text(attributed("E.U. Copernicus Marine Service via Open-Meteo"), style = MaterialTheme.typography.labelSmall)
            }
            Text("Approximate curve between predictions · Not for navigation",style=MaterialTheme.typography.labelSmall)
        }
    }
}
