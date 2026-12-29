package com.joaosant0s.weatherapp

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.joaosant0s.weatherapp.core.ui.AtmosTheme
import com.joaosant0s.weatherapp.domain.*
import com.joaosant0s.weatherapp.feature.settings.SettingsScreen
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsInteractionTest {
    @get:Rule val compose=createComposeRule()
    @Test fun singleChoiceDropdownAndPrivacyInfoDialog() {
        var prefs by mutableStateOf(Preferences())
        val ageRequests=AtomicInteger()
        compose.setContent { AtmosTheme { SettingsScreen(prefs,{prefs=it},"UNCHECKED","Example account status",false,false,{ageRequests.incrementAndGet()},{}) } }
        compose.onNodeWithTag("selection_method").assertTextContains("Automatic")
        listOf("Weather", "Air", "Sky & sea").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Compare weather models").assertDoesNotExist()
        compose.onNodeWithTag("selection_method").performClick()
        compose.onNodeWithTag("selection_mode_COMPARE").performClick()
        compose.onNodeWithTag("selection_method").assertTextContains("Compare weather models")
        compose.onNodeWithTag("selection_mode_AUTOMATIC").assertDoesNotExist()
        compose.onNodeWithText("Compare best match against").assertIsDisplayed()
        compose.onNodeWithTag("selection_method").performClick()
        compose.onNodeWithTag("selection_mode_AUTOMATIC").performClick()
        compose.runOnIdle { assertEquals(SelectionMode.AUTOMATIC,prefs.mode) }
        compose.onNodeWithText("Example account status").assertDoesNotExist()
        compose.onNodeWithTag("privacy_info").performScrollTo().performClick()
        compose.onNodeWithText("Privacy & age information").assertIsDisplayed()
        compose.onNodeWithText("Example account status").assertIsDisplayed()
        compose.onNodeWithText("Google Play handles sharing and verification.",substring=true).assertExists()
        compose.runOnIdle { assertEquals(0,ageRequests.get()) }
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Example account status").assertDoesNotExist()
    }

    @Test fun groupedHelpFollowsPreferencesWithoutChangingThem() {
        val prefs = Preferences(mode = SelectionMode.PINNED, model = ForecastModel.ECMWF,
            sources = mapOf(Element.SUN to SourceChoice.ALTERNATE))
        compose.setContent {
            AtmosTheme {
                SettingsScreen(prefs, { error("Help must not change preferences") }, "Unchecked", "", false, false, {}, {})
            }
        }
        fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()
        fun close() = compose.onNodeWithText("Close").performClick()
        tap("info_DEFAULT")
        compose.onNodeWithText("Choose NOAA GFS", substring = true).assertExists()
        tap("help_option_3")
        compose.onNodeWithText("NOAA GFS ↗").assertExists()
        close()
        tap("info_WEATHER")
        compose.onNodeWithText("Current choice is ECMWF IFS", substring = true).assertExists()
        tap("help_option_1")
        compose.onNodeWithText("best match for this reading", substring = true).assertExists()
        tap("help_topic_3")
        compose.onNodeWithText("ECMWF IFS ↗").assertExists()
        close()
        tap("info_AIR")
        tap("help_topic_1")
        compose.onNodeWithText("CAMS air quality and UV ↗").assertExists()
        close()
        tap("info_SKY")
        tap("help_topic_1")
        compose.onNodeWithText("US Naval Observatory ↗").assertExists()
        compose.onNodeWithText("Open-Meteo forecast ↗").assertDoesNotExist()
        tap("help_topic_3")
        compose.onNodeWithText("Tábua de Maré API ↗").assertExists()
        close()
        tap("info_FALLBACK")
        compose.onNodeWithText("If a selected feed fails", substring = true).assertExists()
        close()
    }

    @Test fun legalLinksAndOfflineCredits() {
        val opened = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) { opened.add(uri) }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                AtmosTheme { SettingsScreen(Preferences(), {}, "Unchecked", "", false, false, {}, {}) }
            }
        }
        fun tap(label: String) = compose.onNodeWithText(label).performScrollTo().performClick()
        tap("Privacy Policy")
        tap("Terms & Conditions")
        tap("Data deletion")
        tap("Data sources & attribution")
        compose.onNodeWithText("The app rounds", substring = true).assertExists()
        tap("CC BY 4.0")
        compose.onNodeWithText("CAMS ENSEMBLE").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Open-Meteo Marine").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Version ", substring = true).performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf(
                "https://joaosant0s.github.io/Settings/WeatherNatureElements/privacy-policy/",
                "https://joaosant0s.github.io/Settings/WeatherNatureElements/terms-and-conditions/",
                "https://joaosant0s.github.io/Settings/WeatherNatureElements/data-deletion/",
                "https://creativecommons.org/licenses/by/4.0/"
            ), opened)
        }
    }
}
