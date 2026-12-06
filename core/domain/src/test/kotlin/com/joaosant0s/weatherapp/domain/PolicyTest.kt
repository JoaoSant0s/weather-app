package com.joaosant0s.weatherapp.domain
import org.junit.Assert.*
import org.junit.Test
class PolicyTest {
    @Test fun pinnedSourceIsPreserved() { assertEquals(ForecastModel.ECMWF, selectedModel(Preferences(mode = SelectionMode.PINNED, model = ForecastModel.ECMWF))) }
    @Test fun automaticUsesBestMatch() { assertEquals(ForecastModel.BEST_MATCH, selectedModel(Preferences(model = ForecastModel.GFS))) }
    @Test fun retryDoesNotLoopOnConfigurationErrors() { assertFalse(canRetry(400)); assertFalse(canRetry(401)); assertTrue(canRetry(429)); assertTrue(canRetry(503)) }
    @Test fun registryKeepsRainAndProbabilitySeparate() { assertNotEquals(Metrics.rain.id, Metrics.probability.id); assertEquals(Aggregation.SUM, Metrics.rain.aggregation); assertEquals(Aggregation.PROBABILITY, Metrics.probability.aggregation) }
}
