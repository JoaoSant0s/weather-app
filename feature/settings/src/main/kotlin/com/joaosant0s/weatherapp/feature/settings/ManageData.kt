package com.joaosant0s.weatherapp.feature.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.DeletionPhase
import com.joaosant0s.weatherapp.domain.DeletionState
import com.joaosant0s.weatherapp.domain.LocalDataSummary

@Composable
internal fun ManageData(summary: LocalDataSummary?, onDelete: () -> Unit) {
    Text("Manage my data", style = MaterialTheme.typography.titleLarge)
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (summary == null) {
                Text("Checking storage…")
            } else {
                DataRow("Selected & saved locations", summary.locations.toString(), "location_count")
                val size = summary.forecastBytes?.let { Formatter.formatShortFileSize(LocalContext.current, it) }
                DataRow("Cached forecasts", size ?: "Unavailable", "cache_size")
                DataRow("Forecast preferences", if (summary.hasPreferences) "Saved" else "Default", "prefs_status")
            }
        }
        HorizontalDivider()
        TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth().testTag("delete_local"),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Text("Delete all local data")
        }
    }
}

@Composable
private fun DataRow(label: String, value: String, tag: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.testTag(tag), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun DeletionDialog(state: DeletionState, confirm: () -> Unit, dismiss: () -> Unit) {
    val all = state.resetPreferences
    val title = when (state.phase) {
        DeletionPhase.CONFIRM -> if (all) "Delete all local data?" else "Forget all locations and forecasts?"
        DeletionPhase.REMOVING -> "Deleting and verifying…"
        DeletionPhase.COMPLETE -> if (all) "Local data deleted" else "Locations and forecasts deleted"
        DeletionPhase.FAILED -> "Couldn’t verify deletion"
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (state.phase) {
                    DeletionPhase.CONFIRM -> {
                        Text("This removes the selected location, saved places and downloaded forecasts from this device. " +
                            if (all) "Forecast preferences will reset to their defaults." else "Your forecast preferences will stay the same.")
                        Text("This cannot be undone. It does not change Android permissions or delete records held by external services.")
                    }
                    DeletionPhase.REMOVING -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    DeletionPhase.COMPLETE -> {
                        Text("✓ Selected and saved locations removed")
                        Text("✓ Forecast storage verified empty")
                        Text(if (all) "✓ Forecast preferences reset" else "Forecast preferences kept")
                    }
                    DeletionPhase.FAILED -> Text("Some data may remain. Try again or use Clear storage in Android app settings to reset all app data.")
                }
            }
        },
        confirmButton = {
            when (state.phase) {
                DeletionPhase.CONFIRM, DeletionPhase.FAILED -> TextButton(
                    onClick = confirm, modifier = Modifier.testTag("confirm_deletion"),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(if (state.phase == DeletionPhase.FAILED) "Try again" else "Delete") }
                DeletionPhase.COMPLETE -> TextButton(onClick = dismiss) { Text("Done") }
                DeletionPhase.REMOVING -> Unit
            }
        },
        dismissButton = {
            if (state.phase == DeletionPhase.CONFIRM || state.phase == DeletionPhase.FAILED) {
                TextButton(onClick = dismiss) { Text(if (state.phase == DeletionPhase.CONFIRM) "Cancel" else "Close") }
            }
        }
    )
}
