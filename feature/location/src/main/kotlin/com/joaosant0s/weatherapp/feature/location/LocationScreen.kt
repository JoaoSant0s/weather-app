package com.joaosant0s.weatherapp.feature.location

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.Place

@Composable fun LocationScreen(results: List<Place>, busy: Boolean, message: String?, onSearch: (String) -> Unit, onGps: () -> Unit, onSelect: (Place) -> Unit, onForget: () -> Unit) {
    var query by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item { Text("Choose your location", style = MaterialTheme.typography.headlineSmall) }
        item { Text("Use approximate GPS location, or search for a city, postal code, or address.", style = MaterialTheme.typography.bodyMedium) }
        item { Button(onClick = onGps, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Use my location") } }
        item { OutlinedTextField(query, { query = it }, label = { Text("City, postal code, or address") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        item { Button(onClick = { onSearch(query) }, enabled = query.trim().length >= 2 && !busy) { Text("Search") } }
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        message?.let { item { Text(it, color = MaterialTheme.colorScheme.primary) } }
        items(results) { place ->
            OutlinedCard(onClick = { onSelect(place) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) { Text(place.name); Text("%.3f, %.3f".format(place.latitude, place.longitude), style = MaterialTheme.typography.bodySmall) }
            }
        }
        item { Text("Confirm a result before loading the forecast. Only the selected location is stored on this device.", style = MaterialTheme.typography.bodySmall) }
        item { TextButton(onClick = onForget) { Text("Forget saved location and forecasts") } }
    }
}
