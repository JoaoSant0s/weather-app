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

    @Test fun temperatureIsCombinedWithoutBottomButtons() {
        val calls=AtomicInteger()
        show({calls.incrementAndGet()})
        compose.onNodeWithTag("temperature_cell").assertIsDisplayed()
        compose.onNodeWithTag("panel_temperature").assertTextEquals("22°")
        compose.onNodeWithTag("panel_feels").assertTextEquals("Feels like 24°")
        compose.onNodeWithTag("metric_temperature_2m").assertDoesNotExist()
        compose.onNodeWithTag("metric_apparent_temperature").assertDoesNotExist()
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasText("Day summary"))
        compose.onNodeWithText("Refresh").assertDoesNotExist()
        compose.onNodeWithText("Settings").assertDoesNotExist()
    }

    @Test fun offlineShowsOriginalSaveTimesAndHandlesMissingCache() {
        val weather = weatherFixture(false)
        val at = Instant.parse("2026-01-05T11:37:00Z")
        val data = weather.copy(source = weather.source.copy(fetchedAt = at))
        val air = AirData(emptyList(), emptyList(), weather.source.copy(fetchedAt = at.minusSeconds(600)))
        var dashboard by mutableStateOf(Dashboard(Section(data, cached = true), Section(air, cached = true)))
        compose.setContent {
            AtmosTheme { WeatherScreen(Place("Test", 0.0, 0.0), dashboard, Preferences(), {}, {}, {}, {}, offline = true) }
        }
        compose.onNodeWithText("Offline · Using saved weather").assertIsDisplayed()
        compose.onNodeWithText("11:37", substring = true).assertIsDisplayed()
        compose.onNodeWithText("11:27", substring = true).assertIsDisplayed()
        compose.runOnIdle { dashboard = Dashboard(Section(), Section()) }
        compose.onNodeWithText("Offline · No saved forecast for this location").assertIsDisplayed()
        compose.onNodeWithTag("day_panel").assertDoesNotExist()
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
        compose.runOnIdle { assertEquals(0,calls.get()) }
    }

    @Test fun heavyThunderstormIconPreview() {
        val fixture = weatherFixture(true)
        val storm = fixture.current.map {
            when (it.metricId) {
                Metrics.condition.id -> it.copy(value = 97.0)
                Metrics.rain.id -> it.copy(value = 5.0)
                Metrics.probability.id -> it.copy(value = 90.0)
                else -> it
            }
        }
        // Keep the simulated conditions confined to this instrumented preview.
        val at = storm.first().validAt
        val today = at.atZone(ZoneOffset.UTC).toLocalDate()
        val codes = listOf(97.0, 95.0, 61.0, 2.0, 0.0)
        val hourly = codes.flatMapIndexed { i, code ->
            val time = at.plusSeconds(i * 3600L)
            val readings = if (code >= 95) storm else fixture.current
            readings.map { sample ->
                val value = when (sample.metricId) {
                    Metrics.condition.id -> code
                    Metrics.rain.id -> if (code == 61.0) 1.0 else sample.value
                    Metrics.probability.id -> if (code == 61.0) 65.0 else sample.value
                    else -> sample.value
                }
                sample.copy(validAt = time, value = value)
            } + Sample(Metrics.uv.id, i.toDouble(), time, 3600, fixture.source)
        }
        val days = codes.mapIndexed { i, code ->
            fixture.days.first().copy(date = today.plusDays(i.toLong()).toString(), condition = code,
                rainMm = if (code >= 95) 11.0 else if (code == 61.0) 1.0 else 0.0,
                rainProbability = if (code >= 95) 90.0 else if (code == 61.0) 65.0 else 10.0)
        }
        val data = fixture.copy(current = storm, hourly = hourly, days = days)
        compose.setContent {
            AtmosTheme {
                WeatherScreen(Place("Storm preview", 0.0, 0.0), Dashboard(Section(data), Section()),
                    Preferences(), {}, {}, {}, {})
            }
        }
        val icon = compose.onNodeWithTag("panel_condition")
        icon.assertIsDisplayed().assertContentDescriptionEquals("thunder")
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "ui-previews")
        directory.mkdirs()
        val bitmap = icon.captureToImage().asAndroidBitmap()
        File(directory, "thunder.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val panel = compose.onRoot().captureToImage().asAndroidBitmap()
        File(directory, "thunder-panel.png").outputStream().use { panel.compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.onNode(hasContentDescription("thunder") and hasAnyAncestor(hasTestTag("hour_now")), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("day_timeline"))
        compose.onNode(hasContentDescription("thunder") and hasAnyAncestor(hasTestTag("day_$today")), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("day_${today.plusDays(1)}").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("day_timeline"))
        compose.onNodeWithTag("day_${today.plusDays(1)}").assertIsSelected()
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
    @Test fun equalGridAndCombinedAirCard() {
        show()
        val panel = compose.onNodeWithTag("weather_panel")
        panel.performScrollToNode(hasTestTag("metric_wind_speed_10m"))
        val sizes = weatherMetrics.map { compose.onNodeWithTag("metric_${it.id}").fetchSemanticsNode().size }
        assertEquals(1, sizes.distinct().size)
        panel.performScrollToNode(hasTestTag("air_card"))
        airMetrics.forEach { compose.onNodeWithTag("metric_${it.id}").assert(hasAnyAncestor(hasTestTag("air_card"))) }
        panel.performScrollToNode(hasText("Daily UV peak 4", substring = true))
        compose.onNodeWithText("Daily UV peak 4", substring = true).assertIsDisplayed()
        panel.performScrollToNode(hasTestTag("hour_now"))
        compose.onNodeWithTag("hour_now").assertTextContains("UV ",substring=true)
    }
}
