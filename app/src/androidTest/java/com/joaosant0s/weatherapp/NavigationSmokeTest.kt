package com.joaosant0s.weatherapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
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
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Sources & settings").assertIsDisplayed()
        compose.onNodeWithTag("selection_method").performClick()
        compose.onNodeWithTag("selection_mode_COMPARE").performClick()
        compose.onNodeWithText("Compare best match against").assertIsDisplayed()
        compose.onNodeWithTag("selection_method").performClick()
        compose.onNodeWithTag("selection_mode_AUTOMATIC").performClick()
        compose.onAllNodesWithText("Location").onLast().performClick()
        compose.onNodeWithText("Choose your location").assertIsDisplayed()
        compose.onNodeWithText("Use my location").assertIsDisplayed()
        compose.onNodeWithText("Forecast").performClick()
    }
}
