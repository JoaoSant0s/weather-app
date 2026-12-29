package com.joaosant0s.weatherapp.core.ui

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration

private val creditUrls = mapOf(
    "Open-Meteo" to "https://open-meteo.com/",
    "CAMS ENSEMBLE" to "https://confluence.ecmwf.int/spaces/CKB/pages/202173092/CAMS+Regional+European+air+quality+analysis+and+forecast+data+documentation",
    "GeoNames" to "https://www.geonames.org/"
)
private val sourceNames = Regex(creditUrls.keys.joinToString("|") { Regex.escape(it) })
private val linkStyle = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline))

/** Add links to existing provider labels without obscuring the selected forecast model. */
fun attributed(text: String) = buildAnnotatedString {
    append(text)
    sourceNames.findAll(text).forEach { match ->
        addLink(LinkAnnotation.Url(creditUrls.getValue(match.value), linkStyle), match.range.first, match.range.last + 1)
    }
}
