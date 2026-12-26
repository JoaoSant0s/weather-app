package com.joaosant0s.weatherapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test

class NavigationSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun sourceSettingsAndLocationAreReachable() {
        compose.onNodeWithText("ATMOS").assertDoesNotExist()
        compose.onNodeWithText("Weather in focus").assertDoesNotExist()
        compose.onNodeWithText("Weather: Nature Elements").assertDoesNotExist()
        compose.onNodeWithText("Settings").assertDoesNotExist()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Forecast sources").assertIsDisplayed()
        compose.onNodeWithTag("selection_method").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to forecast").performClick()
        compose.onNodeWithTag("location_picker").performClick()
        compose.onNodeWithText("Choose your location").assertIsDisplayed()
        compose.onNodeWithText("Use my location").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Choose your location").assertDoesNotExist()
        compose.onNodeWithTag("location_picker").assertIsDisplayed()
    }
}
