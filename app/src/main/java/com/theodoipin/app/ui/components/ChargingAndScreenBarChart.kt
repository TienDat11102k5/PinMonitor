package com.theodoipin.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.theodoipin.app.domain.model.DailyChartStat
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

@Composable
fun ChargingAndScreenBarChart(
    stats: List<DailyChartStat>,
    selectedDaysWindow: Int,
    activeLanguage: AppLanguage,
    onSelectDaysWindow: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = activeLanguage.toLocale()
    val shortDateFmt = remember(locale) { DateFormat.getDateInstance(DateFormat.SHORT, locale) }
    val chartCd = stringResource(R.string.cd_chart_charging_screen)
    val textMeasurer = rememberTextMeasurer()

    var selectedDayIndex by remember(stats) { mutableStateOf<Int?>(null) }

    val chargeBarColor = MaterialTheme.colorScheme.tertiary
    val screenBarColor = MaterialTheme.colorScheme.primary
    val highlightColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = remember(labelColor) { TextStyle(color = labelColor, fontSize = 10.sp) }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.chart_daily_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedDaysWindow == 7,
                        onClick = { onSelectDaysWindow(7) },
                        label = { Text(stringResource(R.string.period_7_days)) }
                    )
                    FilterChip(
                        selected = selectedDaysWindow == 30,
                        onClick = { onSelectDaysWindow(30) },
                        label = { Text(stringResource(R.string.period_30_days)) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendSwatch(color = chargeBarColor, label = stringResource(R.string.chart_daily_legend_charges))
                LegendSwatch(color = screenBarColor, label = stringResource(R.string.chart_daily_legend_screen))
            }

            if (stats.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.label_insufficient_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val selectedStat = selectedDayIndex?.let { stats.getOrNull(it) }
                Text(
                    text = if (selectedStat != null) {
                        val parsedEpochMs = LocalDate.parse(selectedStat.dateKey)
                            .atStartOfDay(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        val screenStr = formatDurationForChart(selectedStat.screenOnMs)
                        stringResource(
                            R.string.chart_daily_selected_point,
                            shortDateFmt.format(Date(parsedEpochMs)),
                            selectedStat.chargeCount,
                            screenStr
                        )
                    } else {
                        stringResource(R.string.chart_daily_touch_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selectedStat != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                val maxCharges = remember(stats) { (stats.maxOfOrNull { it.chargeCount } ?: 1).coerceAtLeast(1) }
                val maxScreenMs = remember(stats) { (stats.maxOfOrNull { it.screenOnMs } ?: 1L).coerceAtLeast(1L) }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .semantics { contentDescription = chartCd }
                        .pointerInput(stats) {
                            val leftPad = 8.dp.toPx()
                            val rightPad = 8.dp.toPx()
                            detectTapGestures { offset ->
                                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                                val slotW = plotW / stats.size.toFloat()
                                val idx = ((offset.x - leftPad) / slotW).toInt().coerceIn(0, stats.lastIndex)
                                selectedDayIndex = idx
                            }
                        }
                ) {
                    val leftPad = 8.dp.toPx()
                    val rightPad = 8.dp.toPx()
                    val topPad = 10.dp.toPx()
                    val bottomPad = 24.dp.toPx()
                    val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val slotW = plotW / stats.size.toFloat()

                    // Baseline
                    drawLine(
                        color = gridColor,
                        start = Offset(leftPad, topPad + plotH),
                        end = Offset(leftPad + plotW, topPad + plotH),
                        strokeWidth = 1.dp.toPx()
                    )

                    val labelStep = if (stats.size <= 7) 1 else 6

                    stats.forEachIndexed { idx, item ->
                        val slotX = leftPad + idx * slotW

                        if (selectedDayIndex == idx) {
                            drawRect(
                                color = highlightColor,
                                topLeft = Offset(slotX, topPad),
                                size = Size(slotW, plotH)
                            )
                        }

                        val barWidth = (slotW * 0.34f).coerceIn(2.dp.toPx(), 16.dp.toPx())
                        val gapBetween = (slotW * 0.08f).coerceAtLeast(1.dp.toPx())
                        val groupWidth = barWidth * 2 + gapBetween
                        val startX = slotX + (slotW - groupWidth) / 2f

                        val chargeFrac = (item.chargeCount.toFloat() / maxCharges.toFloat()).coerceIn(0f, 1f)
                        val chargeH = chargeFrac * plotH
                        if (chargeH > 0f) {
                            drawRoundRect(
                                color = chargeBarColor,
                                topLeft = Offset(startX, topPad + plotH - chargeH),
                                size = Size(barWidth, chargeH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }

                        val screenFrac = (item.screenOnMs.toFloat() / maxScreenMs.toFloat()).coerceIn(0f, 1f)
                        val screenH = screenFrac * plotH
                        if (screenH > 0f) {
                            drawRoundRect(
                                color = screenBarColor,
                                topLeft = Offset(startX + barWidth + gapBetween, topPad + plotH - screenH),
                                size = Size(barWidth, screenH),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                        }

                        val showLabel = (idx % labelStep == 0) || idx == stats.lastIndex
                        if (showLabel) {
                            val shortDay = item.dateKey.takeLast(5) // MM-dd
                            val measured = textMeasurer.measure(shortDay, style = labelStyle)
                            val tx = (slotX + slotW / 2f - measured.size.width / 2f)
                                .coerceIn(leftPad, (size.width - measured.size.width).coerceAtLeast(leftPad))
                            drawText(
                                textLayoutResult = measured,
                                topLeft = Offset(tx, topPad + plotH + 6.dp.toPx())
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun formatDurationForChart(durationMs: Long): String {
    val totalMinutes = (durationMs / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) {
        stringResource(R.string.format_duration_hm, hours, minutes)
    } else {
        val seconds = ((durationMs % 60_000L) / 1000L).coerceAtLeast(0L)
        stringResource(R.string.format_duration_ms, minutes, seconds)
    }
}
