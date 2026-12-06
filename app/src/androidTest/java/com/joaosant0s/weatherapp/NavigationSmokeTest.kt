package com.joaosant0s.weatherapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class NavigationSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun sourceSettingsAndLocationAreReachable() {
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Sources & settings").assertIsDisplayed()
        compose.onNodeWithText("Compare weather models").performClick()
        compose.onNodeWithText("Compare best match against").assertIsDisplayed()
        compose.onNodeWithText("Automatic best match").performClick()
        compose.onAllNodesWithText("Location").onLast().performClick()
        compose.onNodeWithText("Choose your location").assertIsDisplayed()
        compose.onNodeWithText("Use my location").assertIsDisplayed()
        compose.onNodeWithText("Forecast").performClick()
    }
}
