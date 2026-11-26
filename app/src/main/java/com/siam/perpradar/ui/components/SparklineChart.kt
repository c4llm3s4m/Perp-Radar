package com.siam.perpradar.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.siam.perpradar.ui.theme.CoralNegative
import com.siam.perpradar.ui.theme.GrayText
import com.siam.perpradar.ui.theme.GreenPositive
import com.siam.perpradar.ui.utils.FormatUtils

@Composable
fun SparklineChart(
    points: List<Double>,
    modifier: Modifier = Modifier.fillMaxWidth().height(80.dp),
    isTrendingUp: Boolean? = null,
    valueFormatter: (Double) -> String = { FormatUtils.formatVol(it) }
) {
    if (points.size < 2) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("Collecting telemetry data...", color = GrayText, fontSize = 11.sp)
        }
        return
    }

    val minVal = points.minOrNull() ?: 0.0
    val maxVal = points.maxOrNull() ?: 1.0
    val range = (maxVal - minVal).let { if (it == 0.0) 1.0 else it }

    val trendingUp = isTrendingUp ?: ((points.lastOrNull() ?: 0.0) >= (points.firstOrNull() ?: 0.0))
    val lineColor = if (trendingUp) GreenPositive else CoralNegative

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 12.dp, horizontal = 4.dp)) {
            val width = size.width
            val height = size.height

            val stepX = width / (points.size - 1)
            val path = Path()
            val fillPath = Path()

            points.forEachIndexed { i, pt ->
                val x = i * stepX
                val y = height - (((pt - minVal) / range) * height).toFloat()
                if (i == 0) {
                    path.moveTo(x, y)
                    fillPath.moveTo(x, height)
                    fillPath.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }

            fillPath.lineTo(width, height)
            fillPath.close()

            // Fill gradient
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.3f), Color.Transparent),
                    startY = 0f,
                    endY = height
                )
            )

            // Line stroke
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        // Min / Max indicators
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(valueFormatter(minVal), color = GrayText, fontSize = 9.sp)
            Text(valueFormatter(maxVal), color = GrayText, fontSize = 9.sp)
        }
    }
}
