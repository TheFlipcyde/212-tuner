package com.ryanbond.tuner212.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ryanbond.tuner212.ui.theme.Amber
import com.ryanbond.tuner212.ui.theme.Muted
import com.ryanbond.tuner212.ui.theme.Surface

@Composable
fun RpmGraph(
    samples: List<Float>,
    minRpm: Float,
    maxRpm: Float,
    agesSec: List<Float> = emptyList(),
    modifier: Modifier = Modifier,
) {
    val surface = Surface
    val muted = Muted
    val amber = Amber
    val density = LocalDensity.current
    val tickPx = with(density) { 10.sp.toPx() }
    val titlePx = with(density) { 11.sp.toPx() }
    val ages = GraphAxis.agesOrHop(samples.size, agesSec)
    val span = GraphAxis.timeSpanSec(samples.size, ages)
    val yTicks = GraphAxis.rpmTicks(minRpm, maxRpm)
    val xTicks = GraphAxis.timeTicks(span)
    val oldestTick = xTicks.maxOrNull() ?: 0

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp),
    ) {
        val left = 42.dp.toPx()
        val top = 16.dp.toPx()
        val bottom = 32.dp.toPx()
        val plotW = (size.width - left).coerceAtLeast(1f)
        val plotH = (size.height - top - bottom).coerceAtLeast(1f)
        val lo = minRpm
        val hi = maxRpm.coerceAtLeast(lo + 100f)

        fun yFor(rpm: Float): Float {
            val t = ((rpm - lo) / (hi - lo)).coerceIn(0f, 1f)
            return top + plotH - t * plotH
        }

        fun xForAge(ageSec: Float): Float {
            val t = (ageSec / span).coerceIn(0f, 1f)
            return left + plotW * (1f - t)
        }

        drawRect(surface, topLeft = Offset(left, top), size = Size(plotW, plotH))

        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted.toArgb()
            textSize = tickPx
            typeface = Typeface.SANS_SERIF
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted.toArgb()
            textSize = titlePx
            typeface = Typeface.SANS_SERIF
        }

        drawIntoCanvas { canvas ->
            titlePaint.textAlign = Paint.Align.LEFT
            canvas.nativeCanvas.drawText("RPM", 0f, titlePx, titlePaint)
        }

        yTicks.forEach { tick ->
            val y = yFor(tick.toFloat())
            drawLine(
                muted.copy(alpha = 0.28f),
                Offset(left, y),
                Offset(left + plotW, y),
                strokeWidth = 1.5f,
            )
            drawIntoCanvas { canvas ->
                tickPaint.textAlign = Paint.Align.RIGHT
                canvas.nativeCanvas.drawText(
                    tick.toString(),
                    left - 4.dp.toPx(),
                    y + tickPx * 0.35f,
                    tickPaint,
                )
            }
        }

        // Idle and governed guides for a stock 212.
        listOf(1800f, 3600f).forEach { mark ->
            if (mark in lo..hi) {
                val y = yFor(mark)
                drawLine(muted.copy(alpha = 0.55f), Offset(left, y), Offset(left + plotW, y), strokeWidth = 2f)
            }
        }

        if (samples.size >= 2) {
            val path = Path()
            samples.forEachIndexed { index, rpm ->
                val x = xForAge(ages.getOrElse(index) { 0f })
                val y = yFor(rpm)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, amber, style = Stroke(width = 5f, cap = StrokeCap.Round))
        }

        drawLine(muted.copy(alpha = 0.7f), Offset(left, top), Offset(left, top + plotH), strokeWidth = 1.5f)
        drawLine(
            muted.copy(alpha = 0.7f),
            Offset(left, top + plotH),
            Offset(left + plotW, top + plotH),
            strokeWidth = 1.5f,
        )

        xTicks.forEach { age ->
            val x = xForAge(age.toFloat())
            val label = if (age == oldestTick && age > 0) "$age ago" else age.toString()
            drawIntoCanvas { canvas ->
                tickPaint.textAlign = when (age) {
                    oldestTick -> Paint.Align.LEFT
                    0 -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                val textX = when (age) {
                    oldestTick -> left
                    0 -> left + plotW
                    else -> x
                }
                canvas.nativeCanvas.drawText(label, textX, top + plotH + tickPx + 3.dp.toPx(), tickPaint)
            }
        }

        drawIntoCanvas { canvas ->
            titlePaint.textAlign = Paint.Align.LEFT
            canvas.nativeCanvas.drawText("Time (s)", left, size.height - 1.dp.toPx(), titlePaint)
        }
    }
}
