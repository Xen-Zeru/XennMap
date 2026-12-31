package com.xennmap.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xennmap.domain.usecase.CompassMath
import com.xennmap.ui.theme.Inter
import com.xennmap.ui.theme.XennThemeExtended
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A rotating compass card: the ring turns so the current [headingDeg] (true) sits under the
 * fixed lubber line at the top. With [targetBearingDeg] it also draws a red arrow to the
 * destination and a translucent red arc for the course error.
 */
@Composable
fun CompassDial(
    headingDeg: Float?,
    modifier: Modifier = Modifier,
    targetBearingDeg: Float? = null,
    unreliable: Boolean = false,
    size: Dp = 132.dp,
) {
    // Cumulative angle so crossing north animates the short way (359° → 1° is +2°, not −358°).
    val rotation = remember { Animatable(headingDeg ?: 0f) }
    LaunchedEffect(headingDeg) {
        val target = headingDeg ?: return@LaunchedEffect
        val current = rotation.value
        val next = current + CompassMath.shortestDelta(current.toDouble(), target.toDouble()).toFloat()
        rotation.animateTo(next, tween(durationMillis = 350))
    }

    val tick = MaterialTheme.colorScheme.onSurface
    val minor = XennThemeExtended.colors.textSecondary
    val red = XennThemeExtended.colors.danger
    val face = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val rim = if (unreliable) XennThemeExtended.colors.warning else tick.copy(alpha = 0.25f)

    val measurer = rememberTextMeasurer()
    // Small dials (on the compact map cards) drop the 30° numbers and keep N/E/S/W readable.
    val compact = size < 90.dp
    val numberStyle = TextStyle(fontFamily = Inter, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = tick)
    val cardinalStyle = TextStyle(fontFamily = Inter, fontSize = if (compact) 11.sp else 13.sp, fontWeight = FontWeight.Bold, color = tick)
    val labels: Map<Int, TextLayoutResult> = remember(tick, red, compact) {
        (0 until 360 step if (compact) 90 else 30).associateWith { d ->
            when (d) {
                0 -> measurer.measure("N", cardinalStyle.copy(color = red))
                90 -> measurer.measure("E", cardinalStyle)
                180 -> measurer.measure("S", cardinalStyle)
                270 -> measurer.measure("W", cardinalStyle)
                else -> measurer.measure("$d", numberStyle)
            }
        }
    }
    val dash = remember(minor) { measurer.measure("—", cardinalStyle.copy(color = minor)) }

    val description = buildString {
        append("Compass")
        if (headingDeg != null) append(", heading ${headingDeg.roundToInt() % 360}°") else append(", no heading yet")
        if (targetBearingDeg != null) append(", destination bearing ${targetBearingDeg.roundToInt() % 360}°")
        if (unreliable) append(", needs calibration")
    }

    Canvas(modifier.size(size).semantics { contentDescription = description }) {
        val r = this.size.minDimension / 2f
        val c = center
        val heading = if (headingDeg == null) 0f else rotation.value

        drawCircle(face, radius = r, center = c)
        drawCircle(rim, radius = r - 1.dp.toPx(), center = c, style = Stroke(width = 2.dp.toPx()))

        // Course-error arc and destination arrow, drawn under the ring's ticks.
        if (headingDeg != null && targetBearingDeg != null) {
            val delta = CompassMath.shortestDelta(headingDeg.toDouble(), targetBearingDeg.toDouble()).toFloat()
            val arcR = r * 0.80f
            drawArc(
                color = red.copy(alpha = 0.30f),
                startAngle = -90f,
                sweepAngle = delta,
                useCenter = false,
                topLeft = Offset(c.x - arcR, c.y - arcR),
                size = Size(arcR * 2, arcR * 2),
                style = Stroke(width = r * 0.16f),
            )
            drawArrow(c, angleDeg = delta, length = r * 0.62f, color = red)
        }

        // Ticks every 5°, longer every 30°.
        for (d in 0 until 360 step if (compact) 10 else 5) {
            val major = d % 30 == 0
            val a = d - heading
            val outer = r * 0.95f
            val inner = r * if (major) 0.82f else 0.89f
            drawLine(
                color = if (major) tick else minor,
                start = polar(c, inner, a),
                end = polar(c, outer, a),
                strokeWidth = (if (major) 2f else 1f).dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        // Numbers / cardinal letters, kept upright.
        labels.forEach { (d, layout) ->
            val p = polar(c, r * if (compact) 0.60f else 0.66f, d - heading)
            drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
        }

        // Fixed lubber line (the bow) and centre crosshair.
        drawLine(tick, Offset(c.x, c.y - r * 1.0f), Offset(c.x, c.y - r * 0.76f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
        val cross = r * 0.12f
        drawLine(tick.copy(alpha = 0.6f), Offset(c.x - cross, c.y), Offset(c.x + cross, c.y), strokeWidth = 1.dp.toPx())
        drawLine(tick.copy(alpha = 0.6f), Offset(c.x, c.y - cross), Offset(c.x, c.y + cross), strokeWidth = 1.dp.toPx())

        if (headingDeg == null) {
            drawText(dash, topLeft = Offset(c.x - dash.size.width / 2f, c.y + r * 0.18f))
        }
    }
}

/** Point at [radius] from [c] at [angleDeg] clockwise from screen-up. */
private fun polar(c: Offset, radius: Float, angleDeg: Float): Offset {
    val rad = Math.toRadians(angleDeg.toDouble())
    return Offset(c.x + radius * sin(rad).toFloat(), c.y - radius * cos(rad).toFloat())
}

private fun DrawScope.drawArrow(c: Offset, angleDeg: Float, length: Float, color: androidx.compose.ui.graphics.Color) {
    val tip = polar(c, length, angleDeg)
    val tail = polar(c, length * 0.35f, angleDeg + 180f)
    drawLine(color, tail, tip, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    val head = length * 0.26f
    val left = polar(tip, head, angleDeg + 180f - 24f)
    val right = polar(tip, head, angleDeg + 180f + 24f)
    drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(left.x, left.y); lineTo(right.x, right.y); close() }, color)
}
