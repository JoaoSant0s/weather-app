package com.joaosant0s.weatherapp.core.ui
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable fun AtmosTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF9BCDFF), background = Color(0xFF101B2B), surface = Color(0xFF17263B), secondaryContainer = Color(0xFF263E5B))
    else lightColorScheme(primary = Color(0xFF185A9C), background = Color(0xFFF6F8FC), surface = Color(0xFFF6F8FC), secondaryContainer = Color(0xFFE4EFFC))
    MaterialTheme(colorScheme = colors, content = content)
}
