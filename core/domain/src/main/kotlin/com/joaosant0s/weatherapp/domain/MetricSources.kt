package com.joaosant0s.weatherapp.domain

enum class MetricSource(val title: String, val model: ForecastModel? = null) {
    DEFAULT("Main model"),
    AUTO("Automatic", ForecastModel.BEST_MATCH),
    GFS("NOAA GFS", ForecastModel.GFS),
    ECMWF("ECMWF IFS", ForecastModel.ECMWF),
    GLOBAL("CAMS Global"),
    COMPARE("Compare sources")
}

val weatherMetrics = listOf(Metrics.wind, Metrics.humidity, Metrics.rain, Metrics.probability)
val airMetrics = listOf(Metrics.aqi, Metrics.pm25)
val configurableMetrics = weatherMetrics + airMetrics

fun MetricDefinition.options() = if (this in airMetrics)
    listOf(MetricSource.AUTO, MetricSource.GLOBAL, MetricSource.COMPARE)
else listOf(MetricSource.DEFAULT, MetricSource.AUTO, MetricSource.GFS, MetricSource.ECMWF, MetricSource.COMPARE)

fun Preferences.sourceFor(metric: MetricDefinition) =
    metricSources[metric.id]?.takeIf { it in metric.options() } ?: metric.options().first()

fun Preferences.requestedModels(): Set<ForecastModel> = buildSet {
    weatherMetrics.forEach {
        val choice = sourceFor(it)
        if (choice == MetricSource.COMPARE) addAll(ForecastModel.entries)
        choice.model?.let { model -> add(model) }
    }
    remove(selectedModel(this@requestedModels))
    if (mode == SelectionMode.COMPARE) remove(model)
}

fun Preferences.needsGlobalAir() = airMetrics.any { sourceFor(it) != MetricSource.AUTO }

fun Dashboard.forModel(model: ForecastModel): Section<WeatherData>? =
    listOfNotNull(weather, comparison, extraWeather[model]).firstOrNull { it.value?.source?.model == model.label }

fun Dashboard.weatherFor(metric: MetricDefinition, prefs: Preferences): Section<WeatherData> {
    val choice = prefs.sourceFor(metric)
    val target = choice.model ?: return weather
    return forModel(target) ?: if (prefs.fallback) weather else Section()
}

fun Dashboard.airFor(metric: MetricDefinition, prefs: Preferences): Section<AirData> =
    if (prefs.sourceFor(metric) == MetricSource.GLOBAL && (globalAir.value != null || !prefs.fallback)) globalAir else air
