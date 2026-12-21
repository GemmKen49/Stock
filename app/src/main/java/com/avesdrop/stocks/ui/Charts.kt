package com.avesdrop.stocks.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Minimal line chart. Scales to the data's min/max. */
@Composable
fun LineChart(
    values: List<Double>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    fill: Boolean = true,
    strokeDp: Float = 2f,
    baseline: Double? = null,
) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        var lo = values.min()
        var hi = values.max()
        if (baseline != null) {
            if (baseline < lo) lo = baseline
            if (baseline > hi) hi = baseline
        }
        val range = if (hi - lo < 1e-9) 1.0 else hi - lo
        val padY = size.height * 0.06f
        val h = size.height - 2 * padY
        val stepX = size.width / (values.size - 1)

        fun y(v: Double): Float = (padY + h * (1.0 - (v - lo) / range)).toFloat()

        if (baseline != null) {
            val by = y(baseline)
            drawLine(grid, Offset(0f, by), Offset(size.width, by), strokeWidth = 1.dp.toPx())
        }
        val line = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            if (i == 0) line.moveTo(x, y(v)) else line.lineTo(x, y(v))
        }
        if (fill) {
            val area = Path()
            area.addPath(line)
            area.lineTo(size.width, size.height)
            area.lineTo(0f, size.height)
            area.close()
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
        }
        drawPath(line, color, style = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier, color: Color) {
    LineChart(values, modifier, color, fill = false, strokeDp = 1.5f)
}

/** Horizontal bar filled to [fraction] (0..1). */
@Composable
fun BarMeter(
    fraction: Double,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.surfaceVariant,
    heightDp: Int = 8,
) {
    val f = fraction.coerceIn(0.0, 1.0).toFloat()
    Box(modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(50)).background(track)) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(f)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
    }
}
