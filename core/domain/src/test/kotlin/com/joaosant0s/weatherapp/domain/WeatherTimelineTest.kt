package com.joaosant0s.weatherapp.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class WeatherTimelineTest {
    private val source=Provenance("Fixture","Fixture",Instant.EPOCH)
    private fun sample(at: String)=Sample(Metrics.temperature.id,20.0,Instant.parse(at),3600,source)
    @Test fun todayStopsAtLocalMidnightAndExcludesPastHours() {
        val zone=ZoneId.of("America/Recife")
        val values=listOf(sample("2026-12-03T21:00:00Z"),sample("2026-12-03T22:00:00Z"),sample("2026-12-04T02:00:00Z"),sample("2026-12-04T03:00:00Z"))
        assertEquals(listOf(Instant.parse("2026-12-03T22:00:00Z"),Instant.parse("2026-12-04T02:00:00Z")),forecastHoursForDay(values,LocalDate.parse("2026-12-03"),zone,Instant.parse("2026-12-03T22:35:00Z")))
    }
    @Test fun futureDayStartsAtItsOwnMidnight() {
        val values=listOf(sample("2026-12-04T03:00:00Z"),sample("2026-12-04T15:00:00Z"))
        assertEquals(2,forecastHoursForDay(values,LocalDate.parse("2026-12-04"),ZoneId.of("America/Recife"),Instant.parse("2026-12-03T22:35:00Z")).size)
    }
    @Test fun repeatedFallBackHourIsPreserved() {
        val values=listOf(sample("2026-11-01T05:00:00Z"),sample("2026-11-01T06:00:00Z"),sample("2026-11-02T05:00:00Z"))
        assertEquals(2,forecastHoursForDay(values,LocalDate.parse("2026-11-01"),ZoneId.of("America/New_York"),Instant.parse("2026-10-31T12:00:00Z")).size)
    }
    @Test fun conditionsUseCodesRatherThanProbability() {
        assertEquals(SkySymbol.CLEAR,skySymbol(0.0)); assertEquals(SkySymbol.RAIN,skySymbol(61.0))
        listOf(95.0, 96.0, 97.0, 99.0).forEach { assertEquals(SkySymbol.THUNDER, skySymbol(it)) }
        assertEquals(SkySymbol.UNKNOWN,skySymbol(null))
        assertEquals(SkySymbol.UNKNOWN,skySymbol(Double.NaN))
    }

    @Test fun futureDayHasHourlyForecastWithLocalMorningDefault() {
        val zone = ZoneId.of("America/Recife")
        val start = Instant.parse("2026-12-04T03:00:00Z")
        val hours = (0L..23L).map { start.plusSeconds(it * 3600) }
        val strip = forecastHoursForDay(hours.map { sample(it.toString()) },
            LocalDate.parse("2026-12-04"), zone, start.minusSeconds(3600))
        assertEquals(hours, strip)
        assertEquals(hours[7], morningHour(strip, zone))
        assertEquals(hours[8], morningHour(hours - hours[7], zone))
    }

    @Test fun onlyDaylightSunCombinesWithRainAndStormsTakePriority() {
        val day = DailyForecast("2026-12-04", null, null, null, null, null, null, condition = 61.0)
        val clear = sample("2026-12-04T10:00:00Z").copy(metricId = Metrics.condition.id, value = 0.0)
        val light = clear.copy(metricId = Metrics.daylight.id, value = 1.0)
        assertEquals(SkySymbol.RAIN, dailySky(day, listOf(clear, light.copy(value = 0.0))))
        assertEquals(SkySymbol.SUN_AND_RAIN, dailySky(day, listOf(clear, light)))
        assertEquals(SkySymbol.THUNDER, dailySky(day, listOf(clear, light, clear.copy(value = 95.0))))
    }
}
