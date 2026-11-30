package com.theodoipin.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theodoipin.app.R
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.Battery24hChartData
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

@Composable
fun Battery24hLineChart(
    data: Battery24hChartData,
    activeLanguage: AppLanguage,
    modifier: Modifier = Modifier
) {
    val locale = activeLanguage.toLocale()
    val timeFormat = remember(locale) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
    val chartCd = stringResource(R.string.cd_chart_24h)
    val insufficientText = stringResource(R.string.label_insufficient_data)
    val textMeasurer = rememberTextMeasurer()

    var selectedIndex by remember(data) { mutableStateOf<Int?>(null) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val chargingColor = MaterialTheme.colorScheme.tertiary
    val gapColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = remember(labelColor) { TextStyle(color = labelColor, fontSize = 10.sp) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.chart_24h_title),
                style = MaterialTheme.typography.titleMedium
            )

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendSwatch(color = chargingColor, label = stringResource(R.string.chart_24h_legend_charging))
                LegendSwatch(color = gapColor.copy(alpha = 0.45f), label = stringResource(R.string.chart_24h_legend_gap))
            }

            if (data.points.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = insufficientText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val points = data.points
                val windowSpan = (data.windowEndMs - data.windowStartMs).coerceAtLeast(1L).toFloat()

                val selectedPoint = selectedIndex?.let { points.getOrNull(it) }
                Text(
                    text = if (selectedPoint != null) {
                        val stateStr = stringResource(
                            if (selectedPoint.isPlugged) {
                                R.string.chart_state_charging
                            } else {
                                R.string.chart_state_discharging
                            }
                        )
                        stringResource(
                            R.string.chart_24h_selected_point,
                            timeFormat.format(Date(selectedPoint.timestampMs)),
                            selectedPoint.levelPercent,
                            stateStr
                        )
                    } else {
                        stringResource(R.string.chart_24h_touch_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selectedPoint != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                val tickLabels = remember(data.windowStartMs, data.windowEndMs, locale) {
                    val step = (data.windowEndMs - data.windowStartMs) / 4L
                    (0..4).map { idx ->
                        timeFormat.format(Date(data.windowStartMs + idx * step))
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .semantics { contentDescription = chartCd }
                        .pointerInput(points, data.windowStartMs, windowSpan) {
                            val leftPad = 36.dp.toPx()
                            val rightPad = 12.dp.toPx()
                            fun selectByX(xPx: Float) {
                                val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                                val frac = ((xPx - leftPad) / chartWidth).coerceIn(0f, 1f)
                                val targetTs = data.windowStartMs + (frac * windowSpan).toLong()
                                var bestIdx = 0
                                var bestDist = Long.MAX_VALUE
                                points.forEachIndexed { i, pt ->
                                    val d = abs(pt.timestampMs - targetTs)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = i
                                    }
                                }
                                selectedIndex = bestIdx
                            }
                            detectTapGestures { offset -> selectByX(offset.x) }
                        }
                        .pointerInput(points, data.windowStartMs, windowSpan) {
                            val leftPad = 36.dp.toPx()
                            val rightPad = 12.dp.toPx()
                            detectDragGestures { change, _ ->
                                change.consume()
                                val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                                val frac = ((change.position.x - leftPad) / chartWidth).coerceIn(0f, 1f)
                                val targetTs = data.windowStartMs + (frac * windowSpan).toLong()
                                var bestIdx = 0
                                var bestDist = Long.MAX_VALUE
                                points.forEachIndexed { i, pt ->
                                    val d = abs(pt.timestampMs - targetTs)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = i
                                    }
                                }
                                selectedIndex = bestIdx
                            }
                        }
                ) {
                    val leftPad = 36.dp.toPx()
                    val rightPad = 12.dp.toPx()
                    val topPad = 12.dp.toPx()
                    val bottomPad = 26.dp.toPx()
                    val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                    fun xFor(ts: Long): Float =
                        leftPad + (((ts - data.windowStartMs).toFloat() / windowSpan).coerceIn(0f, 1f) * plotW)

                    fun yFor(level: Int): Float =
                        topPad + ((1f - (level.coerceIn(0, 100) / 100f)) * plotH)

                    // Horizontal percentage grid lines (0%, 50%, 100%)
                    listOf(0, 50, 100).forEach { pct ->
                        val y = yFor(pct)
                        drawLine(
                            color = gridColor,
                            start = Offset(leftPad, y),
                            end = Offset(leftPad + plotW, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                        )
                        val measured = textMeasurer.measure("$pct%", style = labelStyle)
                        val labelY = (y - measured.size.height / 2f)
                            .coerceIn(0f, (topPad + plotH - measured.size.height).coerceAtLeast(0f))
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(0f, labelY)
                        )
                    }

                    // Shaded gap intervals
                    data.gaps.forEach { gap ->
                        val gx1 = xFor(gap.startTimeMs)
                        val gx2 = xFor(gap.endTimeMs)
                        drawRect(
                            color = gapColor,
                            topLeft = Offset(gx1, topPad),
                            size = Size((gx2 - gx1).coerceAtLeast(2.dp.toPx()), plotH)
                        )
                    }

                    // Subtle fill under curve
                    val fillPath = Path().apply {
                        val first = points.first()
                        moveTo(xFor(first.timestampMs), topPad + plotH)
                        lineTo(xFor(first.timestampMs), yFor(first.levelPercent))
                        for (i in 1 until points.size) {
                            lineTo(xFor(points[i].timestampMs), yFor(points[i].levelPercent))
                        }
                        lineTo(xFor(points.last().timestampMs), topPad + plotH)
                        close()
                    }
                    drawPath(path = fillPath, color = primaryColor.copy(alpha = 0.12f))

                    // Line segments colored by charging state
                    for (i in 0 until points.size - 1) {
                        val p1 = points[i]
                        val p2 = points[i + 1]
                        val segColor = if (p1.isPlugged || p2.isPlugged) chargingColor else primaryColor
                        drawLine(
                            color = segColor,
                            start = Offset(xFor(p1.timestampMs), yFor(p1.levelPercent)),
                            end = Offset(xFor(p2.timestampMs), yFor(p2.levelPercent)),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Bottom time tick labels
                    tickLabels.forEachIndexed { idx, label ->
                        val measured = textMeasurer.measure(label, style = labelStyle)
                        val tx = leftPad + (idx / 4f) * plotW - measured.size.width / 2f
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                tx.coerceIn(leftPad, (size.width - measured.size.width).coerceAtLeast(leftPad)),
                                topPad + plotH + 6.dp.toPx()
                            )
                        )
                    }

                    // Selected point indicator
                    selectedPoint?.let { pt ->
                        val sx = xFor(pt.timestampMs)
                        val sy = yFor(pt.levelPercent)
                        drawLine(
                            color = primaryColor.copy(alpha = 0.6f),
                            start = Offset(sx, topPad),
                            end = Offset(sx, topPad + plotH),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 5.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                        drawCircle(
                            color = if (pt.isPlugged) chargingColor else primaryColor,
                            radius = 5.dp.toPx(),
                            center = Offset(sx, sy),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LegendSwatch(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Spacer(
            modifier = Modifier
                .size(10.dp)
                .background(color = color, shape = MaterialTheme.shapes.extraSmall)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
