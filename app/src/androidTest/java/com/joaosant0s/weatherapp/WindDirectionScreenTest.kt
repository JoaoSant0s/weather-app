package com.joaosant0s.weatherapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.joaosant0s.weatherapp.core.ui.AtmosTheme
import com.joaosant0s.weatherapp.domain.*
import com.joaosant0s.weatherapp.feature.weather.WeatherScreen
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import org.junit.Rule
import org.junit.Test

class WindDirectionScreenTest {
    @get:Rule val compose=createComposeRule()
    @Test fun dayAndHourSelectionUpdateTheSharedPanel() {
        val at=Instant.now().truncatedTo(ChronoUnit.HOURS)
        val today=at.atZone(ZoneOffset.UTC).toLocalDate()
        val tomorrow=today.plusDays(1)
        val morning=tomorrow.atTime(7,0).toInstant(ZoneOffset.UTC)
        val src=Provenance("Test provider","Fixture",at)
        fun readings(time: Instant,temp: Double,wind: Double)=listOf(Sample(Metrics.temperature.id,temp,time,3600,src),Sample(Metrics.feelsLike.id,temp+2,time,3600,src),Sample(Metrics.wind.id,wind,time,3600,src),Sample(Metrics.windDirection.id,90.0,time,3600,src),Sample(Metrics.condition.id,61.0,time,3600,src),Sample(Metrics.daylight.id,1.0,time,3600,src))
        val data=WeatherData(readings(at,22.0,12.0),readings(at,22.0,12.0)+readings(morning,32.0,16.0)+readings(morning.plusSeconds(18000),36.0,12.0)+readings(morning.plusSeconds(3600),33.0,17.0),listOf(DailyForecast(today.toString(),18.0,24.0,0.0,10.0,16.0,4.0,225.0,61.0),DailyForecast(tomorrow.toString(),25.0,34.0,1.0,30.0,20.0,5.0,90.0,61.0)),"UTC",src)
        compose.setContent { AtmosTheme { WeatherScreen(Place("Test location",0.0,0.0),Dashboard(Section(data),Section()),Preferences(),{},{},{},{}) } }
        compose.onNodeWithTag("panel_temperature").assertTextEquals("22°")
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("metric_wind_speed_10m"))
        compose.onNodeWithTag("metric_wind_speed_10m").assertIsDisplayed()
        compose.onNodeWithText("From E · 90°").assertIsDisplayed()
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("day_timeline"))
        compose.onNodeWithTag("day_$tomorrow").performClick()
        compose.onNodeWithTag("panel_temperature").assertTextEquals("32°")
        compose.onNodeWithTag("panel_feels").assertTextEquals("Feels like 34°")
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("hour_timeline"))
        compose.onNodeWithTag("hour_${morning.plusSeconds(3600).epochSecond}").performClick()
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("day_panel"))
        compose.onNodeWithTag("panel_temperature").assertTextEquals("33°")
        compose.onNodeWithTag("weather_panel").performScrollToNode(hasTestTag("day_timeline"))
        compose.onNodeWithTag("day_$today").performClick()
        compose.onNodeWithTag("panel_temperature").assertTextEquals("22°")
    }
}
