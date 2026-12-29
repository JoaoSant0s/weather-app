package com.joaosant0s.weatherapp

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.joaosant0s.weatherapp.core.data.PreferenceStore
import com.joaosant0s.weatherapp.domain.Place
import com.joaosant0s.weatherapp.domain.Preferences
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class DataDeletionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun cancelFailureRetryAndReset() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Only exercise destructive operations on the disposable test package.
        assumeTrue(context.packageName.endsWith(".deletiontest"))
        val store = PreferenceStore(context)
        val prefs = context.getSharedPreferences("atmos_settings", Context.MODE_PRIVATE)
        assertTrue(prefs.all.isEmpty())
        val defaults = store.load()
        val directory = File(context.filesDir, "forecasts")
        val cached = File(directory, "fixture.json")
        val place = Place("Sample", 0.0, 0.0)
        store.savePlace(place)
        store.saveFavorite(place)
        store.saveFavorite(Place("Other", 1.0, 2.0))
        store.save(Preferences(fallback = false))
        cached.writeText("x".repeat(2048))
        compose.onNodeWithContentDescription("Settings").performClick()
        fun tapDelete() = compose.onNodeWithTag("delete_local").performScrollTo().performClick()
        fun confirm() = compose.onNodeWithTag("confirm_deletion").performClick()
        fun waitFor(label: String) = compose.waitUntil(8000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        tapDelete()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag("location_count").assertTextEquals("2")
        compose.onNodeWithTag("prefs_status").assertTextEquals("Saved")
        assertTrue(cached.exists())
        assertEquals(place, store.place())

        // A directory is not a forecast file. Refuse to report success with it present.
        val unexpected = File(directory, "unexpected")
        assertTrue(unexpected.mkdir())
        tapDelete()
        confirm()
        waitFor("Couldn’t verify deletion")
        compose.onNodeWithText("Local data deleted").assertDoesNotExist()
        assertTrue(unexpected.delete())
        confirm()
        waitFor("Local data deleted")
        compose.onNodeWithText("Done").performClick()
        assertTrue(prefs.all.isEmpty())
        assertTrue(directory.listFiles()!!.isEmpty())
        compose.onNodeWithTag("location_count").assertTextEquals("0")
        compose.onNodeWithTag("prefs_status").assertTextEquals("Default")

        // Also verify the narrower action keeps the user's forecast preferences.
        store.savePlace(place)
        store.save(Preferences(fallback = false))
        cached.writeText("{}")
        compose.runOnIdle {
            ViewModelProvider(compose.activity)[AtmosViewModel::class.java].requestDeletion(false)
        }
        confirm()
        waitFor("Locations and forecasts deleted")
        compose.onNodeWithText("Done").performClick()
        assertNull(store.place())
        assertFalse(store.load().fallback)
        assertTrue(directory.listFiles()!!.isEmpty())
        tapDelete()
        confirm()
        waitFor("Local data deleted")
        compose.onNodeWithText("Done").performClick()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertTrue(prefs.all.isEmpty())
        assertEquals(defaults, store.load())
        assertTrue(directory.listFiles()!!.isEmpty())
    }
}
