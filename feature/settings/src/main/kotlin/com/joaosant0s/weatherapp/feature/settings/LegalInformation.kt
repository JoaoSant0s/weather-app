package com.joaosant0s.weatherapp.feature.settings

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private const val LEGAL = "https://joaosant0s.github.io/Settings/WeatherNatureElements/"

@Composable
internal fun LegalInformation() {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    var showCredits by rememberSaveable { mutableStateOf(false) }
    val version = remember(context) {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        "Version ${info.versionName} ($code)"
    }
    fun open(url: String) {
        try {
            uri.openUri(url)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, "No browser available to open this link", Toast.LENGTH_SHORT).show()
        }
    }

    Text("Legal information", style = MaterialTheme.typography.titleLarge)
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        LegalRow("Privacy Policy") { open(LEGAL + "privacy-policy/") }
        HorizontalDivider()
        LegalRow("Terms & Conditions") { open(LEGAL + "terms-and-conditions/") }
        HorizontalDivider()
        LegalRow("Data deletion") { open(LEGAL + "data-deletion/") }
        HorizontalDivider()
        LegalRow("Data sources & attribution", external = false) { showCredits = true }
    }
    Column {
        Text(context.applicationInfo.loadLabel(context.packageManager).toString(), style = MaterialTheme.typography.titleSmall)
        Text(version, style = MaterialTheme.typography.bodySmall)
    }
    if (showCredits) AlertDialog(
        onDismissRequest = { showCredits = false },
        title = { Text("Data sources & attribution") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("The app rounds values, groups forecasts by local day, draws charts and estimates some tide peaks and lunar illumination.")
                credits.forEach { credit ->
                    HorizontalDivider(Modifier.padding(top = 12.dp))
                    LegalRow(credit.title) { open(credit.url) }
                    Text(credit.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { showCredits = false }) { Text("Close") } }
    )
}

@Composable
private fun LegalRow(label: String, external: Boolean = true, action: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button,
            onClickLabel = if (external) "Open in browser" else "Show credits", onClick = action)
            .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(if (external) "↗" else "›", color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLarge)
    }
}

private data class Credit(val title: String, val url: String, val detail: String)

private val credits = listOf(
    Credit("Open-Meteo", "https://open-meteo.com/en/licence",
        "Weather, air quality, UV, astronomy and marine data. Automatic selection can use different models by region."),
    Credit("CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/",
        "Creative Commons Attribution 4.0 applies to Open-Meteo data. Individual provider terms also apply."),
    Credit("NOAA GFS", Reference.GFS.url, "Global Forecast System from NOAA/NCEP via Open-Meteo."),
    Credit("ECMWF IFS", Reference.IFS.url, "Integrated Forecasting System from ECMWF via Open-Meteo."),
    Credit("CAMS ENSEMBLE", "https://confluence.ecmwf.int/spaces/CKB/pages/202173092/CAMS+Regional+European+air+quality+analysis+and+forecast+data+documentation",
        "Air quality and UV from the Copernicus Atmosphere Monitoring Service via Open-Meteo. CAMS Global and regional CAMS ENSEMBLE coverage vary by location."),
    Credit("GeoNames", "https://www.geonames.org/",
        "Place search via Open-Meteo. Android Geocoder also provides address results when available."),
    Credit("U.S. Naval Observatory", Reference.USNO.url, "Sun and Moon events, phase and illumination."),
    Credit("Tábua de Maré API", Reference.TIDES.url, "Predicted tide times and heights for Brazilian harbors."),
    Credit("Open-Meteo Marine", Reference.MARINE.url,
        "Sea-level estimates generated using E.U. Copernicus Marine Service Information. Not for navigation.")
)
