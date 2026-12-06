package com.joaosant0s.weatherapp.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WindDirectionTest {
    @Test fun cardinalBearingsIndicateOrigin() {
        mapOf(0.0 to "N", 90.0 to "E", 180.0 to "S", 270.0 to "W", 360.0 to "N").forEach { (degrees, point) ->
            val normalized = if (degrees == 360.0) 0 else degrees.toInt()
            assertEquals("From $point · $normalized°", windDirectionDescription(degrees))
        }
    }
    @Test fun sixteenPointBoundariesWrapAcrossNorth() {
        assertEquals("From N · 11°", windDirectionDescription(11.24))
        assertEquals("From NNE · 11°", windDirectionDescription(11.25))
        assertEquals("From NE · 34°", windDirectionDescription(33.75))
        assertEquals("From N · 349°", windDirectionDescription(348.75))
        assertEquals("From ESE · 110°", windDirectionDescription(110.0))
    }
    @Test fun invalidOrMissingBearingsDoNotBecomeNorth() {
        listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0, 361.0).forEach {
            assertEquals("Direction unavailable", windDirectionDescription(it))
        }
    }
    @Test fun calmWindHasNoMeaningfulBearing() {
        assertEquals("Calm · no direction", windDirectionDescription(90.0, 0.0))
        assertEquals("Calm · no direction", windDirectionDescription(null, 0.0))
    }
}
