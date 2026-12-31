package com.ryanbond.tuner212.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ryanbond.tuner212.ui.theme.Amber
import com.ryanbond.tuner212.ui.theme.Muted
import com.ryanbond.tuner212.ui.theme.Surface

@Composable
fun RpmGraph(
    samples: List<Float>,
    minRpm: Float,
    maxRpm: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp),
    ) {
        drawRect(Surface)
        val lo = minRpm
        val hi = maxRpm.coerceAtLeast(lo + 100f)
        fun yFor(rpm: Float): Float {
            val t = ((rpm - lo) / (hi - lo)).coerceIn(0f, 1f)
            return size.height - t * size.height
        }
        // Idle and governed guides for a stock 212.
        listOf(1800f, 3600f).forEach { mark ->
            if (mark in lo..hi) {
                val y = yFor(mark)
                drawLine(Muted.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
            }
        }
        if (samples.size < 2) return@Canvas
        val path = Path()
        samples.forEachIndexed { i, rpm ->
            val x = size.width * i / (samples.size - 1).coerceAtLeast(1)
            val y = yFor(rpm)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Amber, style = Stroke(width = 5f, cap = StrokeCap.Round))
    }
}
