package com.joaosant0s.weatherapp.domain
import org.junit.Assert.*
import org.junit.Test
class PolicyTest {
    @Test fun pinnedSourceIsPreserved() { assertEquals(ForecastModel.ECMWF, selectedModel(Preferences(mode = SelectionMode.PINNED, model = ForecastModel.ECMWF))) }
    @Test fun automaticUsesBestMatch() { assertEquals(ForecastModel.BEST_MATCH, selectedModel(Preferences(model = ForecastModel.GFS))) }
    @Test fun retryDoesNotLoopOnConfigurationErrors() { assertFalse(canRetry(400)); assertFalse(canRetry(401)); assertTrue(canRetry(429)); assertTrue(canRetry(503)) }
    @Test fun registryKeepsRainAndProbabilitySeparate() { assertNotEquals(Metrics.rain.id, Metrics.probability.id); assertEquals(Aggregation.SUM, Metrics.rain.aggregation); assertEquals(Aggregation.PROBABILITY, Metrics.probability.aggregation) }
    @Test fun distinctModelsAndIndependentAirSources() {
        val prefs = Preferences(metricSources = mapOf(Metrics.wind.id to MetricSource.GFS,
            Metrics.rain.id to MetricSource.GFS, Metrics.aqi.id to MetricSource.GLOBAL))
        assertEquals(setOf(ForecastModel.GFS), prefs.requestedModels())
        assertTrue(prefs.needsGlobalAir())
        assertEquals(MetricSource.AUTO, prefs.sourceFor(Metrics.pm25))
        assertTrue(prefs.copy(mode=SelectionMode.COMPARE).requestedModels().isEmpty())
    }
    @Test fun unavailablePinnedMetricRespectsFallback() {
        val prefs = Preferences(metricSources = mapOf(Metrics.wind.id to MetricSource.ECMWF))
        val data = WeatherData(emptyList(),emptyList(),emptyList(),"UTC",Provenance("Test","Default",java.time.Instant.EPOCH))
        val dashboard = Dashboard(Section(data),Section())
        assertSame(data,dashboard.weatherFor(Metrics.wind,prefs).value)
        assertNull(dashboard.weatherFor(Metrics.wind,prefs.copy(fallback=false)).value)
    }
}
