package com.joaosant0s.weatherapp.domain

import java.time.Instant

enum class SourceChoice { AUTO, PRIMARY, ALTERNATE, COMPARE }
enum class Element(val title: String, val primary: String, val alternate: String) {
    UV("UV", "Open-Meteo", "CAMS via Open-Meteo"),
    SUN("Sun", "Open-Meteo", "USNO"),
    MOON("Moon", "USNO", "Open-Meteo"),
    TIDE("Tides", "Tábua de Maré API", "Open-Meteo Marine")
}

data class Reading<T>(val data: T, val fetched: Instant, val saved: Boolean)
data class Orbit(val rise: Int?, val set: Int?, val phase: String = "", val light: Int? = null)
data class Tide(val minute: Int, val meters: Double, val high: Boolean)
data class SkyData(
    val sun: Reading<Orbit>? = null, val otherSun: Reading<Orbit>? = null,
    val moon: Reading<Orbit>? = null, val otherMoon: Reading<Orbit>? = null,
    val station: String? = null, val tides: Reading<List<Tide>>? = null,
    val marine: Reading<List<Tide>>? = null
)

fun Preferences.choice(element: Element) = sources[element] ?: SourceChoice.AUTO

fun <T> SourceChoice.pick(first: Reading<T>?, second: Reading<T>?) = when(this) {
    SourceChoice.PRIMARY -> first
    SourceChoice.ALTERNATE -> second
    else -> if (first == null || (first.saved && second?.saved == false)) second else first
}
