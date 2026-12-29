package com.joaosant0s.weatherapp.feature.location

import com.joaosant0s.weatherapp.core.ui.attributed
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.Place

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LocationScreen(
    results: List<Place>, busy: Boolean, message: String?, onSearch: (String) -> Unit,
    onGps: () -> Unit, onSelect: (Place) -> Unit, onForget: () -> Unit,
    offline: Boolean, saved: Map<Place, Instant?>, current: Place?,
    onSave: () -> Unit, onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val stamp = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm z").withZone(ZoneId.systemDefault())
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClickLabel = "Dismiss location selector", onClick = onDismiss
            ))
            Surface(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    .padding(top = if (maxHeight > 550.dp) 64.dp else 0.dp)
                    .widthIn(max = 460.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp), shadowElevation = 12.dp
            ) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Choose your location", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = onDismiss) { Text("Close") }
                        }
                    }
                    item {
                        OutlinedTextField(query, { query = it }, enabled = !offline,
                            label = { Text("City, postal code, or address") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onGps, enabled = !offline && !busy) { Text("Use my location") }
                            Button(onClick = { onSearch(query) }, enabled = !offline && !busy && query.trim().length >= 2) {
                                Text("Search")
                            }
                        }
                    }
                    item {
                        Text("Saved places and forecasts are stored on this device. The app sends search text and selected coordinates to external services to find places and provide forecasts.",
                            style = MaterialTheme.typography.bodySmall)
                        if (results.isNotEmpty()) {
                            Text(attributed("GeoNames via Open-Meteo · Android Geocoder"),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (offline) item {
                        Text("Offline · New forecasts and searches need internet.", style = MaterialTheme.typography.bodySmall)
                    }
                    message?.let { item { Text(it, color = MaterialTheme.colorScheme.primary) } }
                    if (!offline) items(results) { place ->
                        OutlinedCard(onClick = { onSelect(place) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(place.name)
                                Text("%.3f, %.3f".format(place.latitude, place.longitude), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (current != null && saved.keys.none { it.latitude == current.latitude && it.longitude == current.longitude }) {
                        item { TextButton(onClick = onSave) { Text("Save " + current.name) } }
                    }
                    if (saved.isNotEmpty()) item { Text("Saved locations", style = MaterialTheme.typography.titleMedium) }
                    items(saved.entries.toList()) { (place, time) ->
                        OutlinedCard(onClick = { onSelect(place) }, enabled = !offline || time != null,
                            modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(place.name)
                                Text(time?.let { "Saved " + stamp.format(it) } ?: "No saved weather",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (current != null || saved.isNotEmpty()) item {
                        TextButton(onClick = onForget) { Text("Forget all locations and forecasts") }
                    }
                }
            }
        }
    }
}
