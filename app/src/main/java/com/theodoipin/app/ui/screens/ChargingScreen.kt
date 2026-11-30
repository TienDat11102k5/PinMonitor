package com.theodoipin.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.theodoipin.app.R
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.ChargingPeriodStats
import com.theodoipin.app.domain.model.ChargingSession
import com.theodoipin.app.domain.model.DailyChartStat
import com.theodoipin.app.domain.model.StatsPeriod
import com.theodoipin.app.ui.components.ChargingAndScreenBarChart
import com.theodoipin.app.ui.components.InfoCard
import com.theodoipin.app.ui.components.ScreenHeading
import com.theodoipin.app.ui.components.formatDurationText
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChargingScreen(
    sessions: List<ChargingSession>,
    selectedPeriod: StatsPeriod,
    periodStats: ChargingPeriodStats,
    dailyBarStats: List<DailyChartStat>,
    selectedBarWindowDays: Int,
    activeLanguage: AppLanguage,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onSelectBarWindowDays: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = activeLanguage.toLocale()
    val dateTimeFormat = remember(locale) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
    }
    val insufficient = stringResource(R.string.label_insufficient_data)
    val notSupported = stringResource(R.string.label_device_not_supported)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeading(R.string.nav_charging)
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = selectedPeriod == StatsPeriod.DAY,
                    onClick = { onSelectPeriod(StatsPeriod.DAY) },
                    label = { Text(stringResource(R.string.period_day)) }
                )
                FilterChip(
                    selected = selectedPeriod == StatsPeriod.WEEK,
                    onClick = { onSelectPeriod(StatsPeriod.WEEK) },
                    label = { Text(stringResource(R.string.period_7_days)) }
                )
                FilterChip(
                    selected = selectedPeriod == StatsPeriod.MONTH,
                    onClick = { onSelectPeriod(StatsPeriod.MONTH) },
                    label = { Text(stringResource(R.string.period_30_days)) }
                )
                FilterChip(
                    selected = selectedPeriod == StatsPeriod.ALL_TIME,
                    onClick = { onSelectPeriod(StatsPeriod.ALL_TIME) },
                    label = { Text(stringResource(R.string.period_all_time)) }
                )
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("${stringResource(R.string.label_plug_count)}: ${periodStats.plugInCount}")
                    val cyclesText = String.format(
                        locale,
                        stringResource(R.string.format_cycle_equivalent),
                        periodStats.equivalentCycles
                    )
                    Text("${stringResource(R.string.label_equivalent_cycles)}: $cyclesText")
                    val sysCycleText = periodStats.latestReportedCycleCount?.toString() ?: notSupported
                    Text("${stringResource(R.string.label_system_cycle_count)}: $sysCycleText")
                }
            }
        }

        item {
            ChargingAndScreenBarChart(
                stats = dailyBarStats,
                selectedDaysWindow = selectedBarWindowDays,
                activeLanguage = activeLanguage,
                onSelectDaysWindow = onSelectBarWindowDays
            )
        }

        item {
            Text(
                text = stringResource(R.string.label_recent_charging_sessions),
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (sessions.isEmpty()) {
            item {
                InfoCard(
                    title = stringResource(R.string.label_recent_charging_sessions),
                    body = stringResource(R.string.label_no_charging_sessions)
                )
            }
        } else {
            items(sessions, key = { it.id }) { session ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val sourceText = when (session.chargeSource) {
                            ChargeSource.AC -> stringResource(R.string.charge_source_ac)
                            ChargeSource.USB -> stringResource(R.string.charge_source_usb)
                            ChargeSource.WIRELESS -> stringResource(R.string.charge_source_wireless)
                            ChargeSource.UNKNOWN -> stringResource(R.string.charge_source_unknown)
                        }
                        val statusBadge = if (session.isOngoing) {
                            " • ${stringResource(R.string.label_ongoing_charging)}"
                        } else {
                            ""
                        }
                        val pctDelta = stringResource(
                            R.string.label_charging_delta,
                            session.startLevel,
                            session.endLevel,
                            session.chargedPercent
                        )
                        Text(
                            text = "$sourceText • $pctDelta$statusBadge",
                            style = MaterialTheme.typography.titleMedium
                        )

                        val startStr = dateTimeFormat.format(Date(session.startTimeMs))
                        val endStr = dateTimeFormat.format(Date(session.endTimeMs))
                        Text(
                            text = "$startStr → $endStr",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val durationStr = formatDurationText((session.endTimeMs - session.startTimeMs).coerceAtLeast(0L))
                        Text(
                            text = stringResource(R.string.label_charging_duration, durationStr),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val startMahStr = session.startMah?.let {
                            String.format(locale, stringResource(R.string.format_mah), it)
                        } ?: insufficient
                        val endMahStr = session.endMah?.let {
                            String.format(locale, stringResource(R.string.format_mah), it)
                        } ?: insufficient
                        val mahRangeStr = if (session.startMah != null && session.endMah != null) {
                            stringResource(R.string.label_charging_mah_range, startMahStr, endMahStr)
                        } else {
                            insufficient
                        }

                        val tempText = session.maxTempTenthsC?.let {
                            String.format(locale, stringResource(R.string.format_temp_c), it / 10f)
                        } ?: insufficient
                        Text(
                            text = "$mahRangeStr • ${stringResource(R.string.label_temperature)}: $tempText",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
