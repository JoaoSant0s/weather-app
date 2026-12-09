package com.joaosant0s.weatherapp

import androidx.compose.runtime.*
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
        compose.onNodeWithTag("selection_method").assertTextContains("Automatic best match")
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
}
