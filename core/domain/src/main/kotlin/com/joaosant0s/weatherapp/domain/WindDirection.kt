package com.joaosant0s.weatherapp.domain

import kotlin.math.floor
import kotlin.math.roundToInt

/** Meteorological bearing: clockwise from north, indicating where wind comes FROM. */
fun windDirectionDescription(degrees: Double?, speedKmh: Double? = null): String {
    if (speedKmh == 0.0) return "Calm · no direction"
    if (degrees == null || !degrees.isFinite() || degrees !in 0.0..360.0) return "Direction unavailable"
    val normalized = degrees % 360.0
    val points = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    val index = floor((normalized + 11.25) / 22.5).toInt() % points.size
    return "From "+points[index]+" · "+normalized.roundToInt()+"°"
}
