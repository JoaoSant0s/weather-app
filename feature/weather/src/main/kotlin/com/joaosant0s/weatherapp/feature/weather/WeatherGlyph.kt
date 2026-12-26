package com.joaosant0s.weatherapp.feature.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.joaosant0s.weatherapp.domain.SkySymbol
import kotlin.math.cos
import kotlin.math.sin

@Composable internal fun WeatherGlyph(kind: String, description: String, modifier: Modifier = Modifier, bearing: Double? = null, night: Boolean = false) {
    val color = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.secondaryContainer
    Canvas(modifier.size(26.dp).clipToBounds().semantics { contentDescription = description }) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            fun line(x: Float, y: Float, xx: Float, yy: Float, tint: Color = color) = drawLine(tint, Offset(x,y), Offset(xx,yy), 1.7f, StrokeCap.Round)
            fun cloud() {
                val p = Path().apply { moveTo(5f,17f); cubicTo(0f,17f,0f,10f,5f,10f); cubicTo(5f,3f,16f,3f,17f,10f); cubicTo(24f,9f,25f,17f,19f,17f); close() }
                drawPath(p, surface); drawPath(p, color, style = Stroke(1.5f))
            }
            fun sun() {
                if (night) {
                    val p = Path().apply { moveTo(15f,2f); cubicTo(3f,1f,0f,18f,13f,21f); cubicTo(17f,22f,21f,19f,22f,16f); cubicTo(11f,20f,6f,8f,15f,2f); close() }
                    drawPath(p, color)
                } else {
                    drawCircle(Color(0xFFFFBE45),5f,Offset(12f,10f))
                    repeat(8) { val a=it*Math.PI/4; line(12f+7f*cos(a).toFloat(),10f+7f*sin(a).toFloat(),12f+9f*cos(a).toFloat(),10f+9f*sin(a).toFloat(),Color(0xFFFFBE45)) }
                }
            }
            when(kind) {
                "CLEAR" -> sun()
                "SUN_AND_RAIN" -> {
                    scale(0.77f, 0.77f, pivot = Offset.Zero) { sun() }
                    translate(left = 6f, top = 5.5f) {
                        scale(0.75f, 0.75f, pivot = Offset.Zero) {
                            cloud()
                            line(7f, 19f, 5f, 23f)
                            line(13f, 19f, 11f, 23f)
                            line(19f, 19f, 17f, 23f)
                        }
                    }
                }
                "PARTLY_CLOUDY" -> {
                    // Keep the celestial body above/left and the smaller cloud below/right.
                    translate(left=0.5f,top=0f) { scale(0.76f,0.76f,pivot=Offset.Zero) { sun() } }
                    translate(left=7f,top=9f) { scale(0.67f,0.67f,pivot=Offset.Zero) { cloud() } }
                }
                "CLOUDY" -> cloud()
                "FOG" -> { cloud(); line(3f,20f,20f,20f); line(7f,23f,23f,23f) }
                "RAIN", "rain" -> { cloud(); line(6f,19f,4f,23f); line(13f,19f,11f,23f); line(20f,19f,18f,23f) }
                "SNOW" -> { cloud(); listOf(6f,13f,20f).forEach { drawCircle(color,1.2f,Offset(it,21f)) } }
                "THUNDER" -> {
                    translate(top = -3f) { cloud() }
                    line(6f, 17f, 4f, 21f)
                    line(20f, 17f, 18f, 21f)
                    val bolt = Path().apply {
                        moveTo(12f, 11f)
                        lineTo(16f, 11f)
                        lineTo(13f, 16f)
                        lineTo(16f, 16f)
                        lineTo(9f, 23.5f)
                        lineTo(11f, 18f)
                        lineTo(8f, 18f)
                        close()
                    }
                    drawPath(bolt, Color(0xFFFFBE45))
                }
                "wind" -> { if(bearing != null && bearing.isFinite() && bearing in 0.0..360.0) rotate(((bearing+180)%360).toFloat(),pivot=Offset(12f,12f)) { line(12f,21f,12f,3f); line(12f,3f,6f,10f); line(12f,3f,18f,10f) } else { line(2f,7f,20f,7f); line(2f,12f,17f,12f); line(2f,17f,22f,17f) } }
                "humidity", "chance" -> { val p=Path().apply { moveTo(12f,2f); cubicTo(10f,7f,4f,12f,5f,17f); cubicTo(6f,25f,20f,25f,20f,16f); cubicTo(20f,12f,15f,6f,12f,2f); close() }; drawPath(p,color,style=Stroke(1.7f)) }
                "temperature", "feels" -> { drawCircle(color,4f,Offset(12f,18f)); line(12f,16f,12f,3f); drawRoundRect(color,Offset(9f,1f),Size(6f,18f),androidx.compose.ui.geometry.CornerRadius(3f),style=Stroke(1.7f)) }
                "aqi", "pm" -> repeat(3) { i -> val p=Path().apply { moveTo(1f,5f+i*6f); cubicTo(7f,-1f+i*6f,14f,11f+i*6f,23f,5f+i*6f) }; drawPath(p,color,style=Stroke(1.7f)) }
                "uv" -> sun()
                else -> { drawCircle(color,9f,Offset(12f,12f),style=Stroke(1.5f)); line(12f,6f,12f,13f); drawCircle(color,1f,Offset(12f,17f)) }
            }
        }
    }
}

@Composable internal fun ConditionGlyph(code: Double?, isDay: Boolean?, modifier: Modifier = Modifier) {
    val symbol = com.joaosant0s.weatherapp.domain.skySymbol(code)
    WeatherGlyph(symbol.name, if(symbol==SkySymbol.UNKNOWN) "Condition unavailable" else symbol.name.lowercase().replace('_',' ') + if(isDay==false) " at night" else "", modifier, night=isDay==false)
}
