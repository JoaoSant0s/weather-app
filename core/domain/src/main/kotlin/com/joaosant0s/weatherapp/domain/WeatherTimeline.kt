package com.joaosant0s.weatherapp.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Uses local calendar boundaries, including 23/25-hour DST days. */
fun forecastHoursForDay(samples: List<Sample>, date: LocalDate, zone: ZoneId, now: Instant): List<Instant> {
    val start = date.atStartOfDay(zone).toInstant()
    val end = date.plusDays(1).atStartOfDay(zone).toInstant()
    val localNow = now.atZone(zone)
    val cutoff = if (date == localNow.toLocalDate()) localNow.withMinute(0).withSecond(0).withNano(0).toInstant() else start
    return samples.asSequence().filter { it.metricId == Metrics.temperature.id && it.validAt >= start && it.validAt < end && it.validAt >= cutoff }
        .map { it.validAt }.distinct().sorted().toList()
}

enum class SkySymbol { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, RAIN, SUN_AND_RAIN, SNOW, THUNDER, UNKNOWN }
fun skySymbol(code: Double?): SkySymbol {
    if(code==null || !code.isFinite() || code%1.0!=0.0) return SkySymbol.UNKNOWN
    return when(code.toInt()) {
    0 -> SkySymbol.CLEAR
    1, 2 -> SkySymbol.PARTLY_CLOUDY
    3 -> SkySymbol.CLOUDY
    45, 48 -> SkySymbol.FOG
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> SkySymbol.RAIN
    71, 73, 75, 77, 85, 86 -> SkySymbol.SNOW
    95, 96, 97, 99 -> SkySymbol.THUNDER
    else -> SkySymbol.UNKNOWN
    }
}

fun morningHour(hours: List<Instant>, zone: ZoneId): Instant? =
    hours.firstOrNull { it.atZone(zone).hour >= 7 } ?: hours.lastOrNull()

fun dailySky(day: DailyForecast, samples: List<Sample>): SkySymbol {
    val daily = skySymbol(day.condition)
    val conditions = samples.filter { it.metricId == Metrics.condition.id }
    val symbols = conditions.map { skySymbol(it.value) }
    if (daily == SkySymbol.THUNDER || SkySymbol.THUNDER in symbols) return SkySymbol.THUNDER
    if (daily == SkySymbol.SNOW || SkySymbol.SNOW in symbols) return SkySymbol.SNOW
    val daylight = samples.filter { it.metricId == Metrics.daylight.id && it.value == 1.0 }.mapTo(mutableSetOf()) { it.validAt }
    val sunny = conditions.any { it.validAt in daylight && it.value in 0.0..2.0 }
    val rainy = daily == SkySymbol.RAIN || SkySymbol.RAIN in symbols
    return when {
        sunny && rainy -> SkySymbol.SUN_AND_RAIN
        rainy -> SkySymbol.RAIN
        sunny && (daily == SkySymbol.CLOUDY || SkySymbol.CLOUDY in symbols || SkySymbol.PARTLY_CLOUDY in symbols) -> SkySymbol.PARTLY_CLOUDY
        sunny && daily == SkySymbol.UNKNOWN -> SkySymbol.CLEAR
        else -> daily
    }
}
