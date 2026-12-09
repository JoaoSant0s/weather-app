package com.joaosant0s.weatherapp

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.joaosant0s.weatherapp.core.ui.AtmosTheme
import com.joaosant0s.weatherapp.domain.*
import com.joaosant0s.weatherapp.feature.weather.WeatherScreen
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private fun weatherFixture(daylight: Boolean): WeatherData {
    val at=Instant.now().truncatedTo(ChronoUnit.HOURS)
    val date=at.atZone(ZoneOffset.UTC).toLocalDate()
    val src=Provenance("Test provider","Fixture",at)
    val readings=listOf(
        Metrics.temperature to 22.0,Metrics.feelsLike to 24.0,Metrics.wind to 12.0,Metrics.windDirection to 90.0,
        Metrics.humidity to 70.0,Metrics.rain to 0.0,Metrics.probability to 10.0,Metrics.condition to 2.0,Metrics.daylight to if(daylight) 1.0 else 0.0
    ).map { (metric,value) -> Sample(metric.id,value,at,3600,src) }
    return WeatherData(readings,readings,listOf(DailyForecast(date.toString(),18.0,24.0,0.0,10.0,12.0,4.0,90.0,2.0)),"UTC",src)
}

class WeatherInteractionTest {
    @get:Rule val compose=createComposeRule()

    private fun show(onRefresh: () -> Unit = {}, refreshing: Boolean=false) {
        compose.setContent { AtmosTheme { WeatherScreen(Place("Test location",0.0,0.0),Dashboard(Section(weatherFixture(false)),Section(),refreshing=refreshing),Preferences(),onRefresh,{},{},{}) } }
    }

    @Test fun refreshButtonReturnsToTopAndTemperatureIsCombined() {
        val calls=AtomicInteger()
        show({calls.incrementAndGet()})
        compose.onNodeWithTag("temperature_cell").assertIsDisplayed()
        compose.onNodeWithTag("panel_temperature").assertTextEquals("22°")
        compose.onNodeWithTag("panel_feels").assertTextEquals("Feels like 24°")
        compose.onNodeWithTag("metric_temperature_2m").assertDoesNotExist()
        compose.onNodeWithTag("metric_apparent_temperature").assertDoesNotExist()
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("refresh_button"))
        compose.onNodeWithTag("refresh_button").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1,calls.get()) }
        compose.onNodeWithTag("temperature_cell").assertIsDisplayed()
    }

    @Test fun pullDownRefreshesOnlyAfterReachingTop() {
        val calls=AtomicInteger()
        show({calls.incrementAndGet()})
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("metric_wind_speed_10m"))
        compose.onNodeWithTag("weather_panel").performTouchInput { swipeDown(startY=height*0.4f,endY=height*0.55f,durationMillis=500) }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(0,calls.get()) }
        compose.onNodeWithTag("weather_panel").performScrollToIndex(0)
        compose.onNodeWithTag("weather_panel").performTouchInput { swipeDown(startY=height*0.12f,endY=height*0.85f,durationMillis=600) }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1,calls.get()) }
        compose.onNodeWithTag("temperature_cell").assertIsDisplayed()
    }

    @Test fun refreshInProgressDoesNotTriggerAnotherRequest() {
        val calls=AtomicInteger()
        show({calls.incrementAndGet()},refreshing=true)
        compose.onNodeWithTag("weather_panel").performTouchInput { swipeDown(startY=height*0.12f,endY=height*0.85f,durationMillis=600) }
        compose.waitForIdle()
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("refresh_button"))
        compose.onNodeWithTag("refresh_button").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0,calls.get()) }
    }

    @Test fun captureDayAndNightIconPreviews() {
        var daylight by mutableStateOf(false)
        compose.setContent { AtmosTheme { WeatherScreen(Place("Icon preview",0.0,0.0),Dashboard(Section(weatherFixture(daylight)),Section()),Preferences(),{},{},{},{}) } }
        val directory=File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"ui-previews").apply { mkdirs() }
        listOf(false,true).forEach { day ->
            compose.runOnIdle { daylight=day }
            compose.waitForIdle()
            compose.onNodeWithTag("panel_condition").assertIsDisplayed()
            val bitmap=compose.onNodeWithTag("day_panel").captureToImage().asAndroidBitmap()
            File(directory,if(day) "partly-cloudy-day.png" else "partly-cloudy-night.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
    }
}
