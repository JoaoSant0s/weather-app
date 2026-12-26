package com.joaosant0s.weatherapp

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.joaosant0s.weatherapp.core.ui.AtmosTheme
import com.joaosant0s.weatherapp.domain.*
import com.joaosant0s.weatherapp.feature.weather.WeatherScreen
import com.joaosant0s.weatherapp.feature.settings.SettingsScreen
import java.time.*
import org.junit.Rule
import org.junit.Test

class SkyInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun missingUvAndLinkedCharts() {
        val date = LocalDate.now(ZoneOffset.UTC).plusDays(1)
        val morning = date.atTime(7,0).toInstant(ZoneOffset.UTC)
        val later = morning.plusSeconds(10800)
        val src = Provenance("Open-Meteo","Test",morning)
        val samples = listOf(morning,later).map { Sample(Metrics.temperature.id,25.0,it,3600,src) }
        val weather = WeatherData(emptyList(),samples,listOf(DailyForecast(date.toString(),22.0,30.0,null,null,null,null)),"UTC",src)
        val air = AirData(emptyList(),listOf(Sample(Metrics.uv.id,3.0,morning,3600,src.copy(model="CAMS"))),src)
        val sky = SkyData(sun=Reading(Orbit(300,1080),morning,false), moon=Reading(Orbit(1200,540,"Waning Gibbous",83),morning,false),
            station="Example station",tides=Reading(listOf(Tide(180,2.0,true),Tide(540,0.3,false),Tide(920,2.0,true)),morning,false))
        compose.setContent { AtmosTheme {
            WeatherScreen(Place("Example",0.0,0.0),Dashboard(Section(weather),Section(air)),Preferences(),{},{},{},{},
                loadSky = { _,_,_,_ -> sky })
        } }
        val panel = compose.onNodeWithTag("weather_panel")
        fun show(tag:String) { panel.performScrollToNode(hasTestTag(tag)) }
        show("source_UV")
        compose.onNodeWithText("Backup",substring=true).assertExists()
        compose.onNodeWithTag("source_UV").performClick()
        compose.onNodeWithTag("details_UV").assertExists()
        for (metric in listOf("SUN","MOON","TIDE")) {
            show("card_$metric")
            compose.onNodeWithTag("source_$metric").performScrollTo().performClick()
            compose.onNodeWithTag("details_$metric").assertExists()
        }
        compose.onNodeWithTag("tide_trend").assertTextContains("Falling",substring=true)
        show("hour_timeline")
        compose.onNodeWithTag("hour_${later.epochSecond}").performClick()
        show("card_TIDE")
        compose.onNodeWithTag("tide_trend").assertTextContains("Rising",substring=true)
    }

    @Test fun independentSourceMenus() {
        var p by mutableStateOf(Preferences())
        compose.setContent { AtmosTheme {
            SettingsScreen(p,{p=it},"UNCHECKED","Example",false,false,{},{})
        } }
        for (metric in configurableMetrics) {
            compose.onNodeWithTag("choose_${metric.id}").performScrollTo().performClick()
            val option = if (metric in airMetrics) MetricSource.GLOBAL else MetricSource.GFS
            compose.onNodeWithTag("choose_${metric.id}_$option").performClick()
            compose.runOnIdle { check(p.sourceFor(metric) == option) }
        }
        for (element in Element.entries) {
            compose.onNodeWithTag("choose_$element").performScrollTo().performClick()
            compose.onNodeWithTag("choose_${element}_COMPARE").performClick()
            compose.runOnIdle { check(p.choice(element)==SourceChoice.COMPARE) }
        }
        compose.onNodeWithTag("choose_UV").performScrollTo().performClick()
        compose.onNodeWithTag("choose_UV_ALTERNATE").performClick()
        compose.runOnIdle { check(p.choice(Element.UV)==SourceChoice.ALTERNATE && p.choice(Element.SUN)==SourceChoice.COMPARE) }
    }
}
