package com.theodoipin.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.theodoipin.app.R
import com.theodoipin.app.data.system.AppInfoResolver
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.ConfidenceLevel
import com.theodoipin.app.domain.model.PeriodDrainSummary
import com.theodoipin.app.domain.model.StatsPeriod
import com.theodoipin.app.domain.model.TopAppChartEntry
import com.theodoipin.app.domain.model.TopAppChartMetric
import com.theodoipin.app.ui.components.InfoCard
import com.theodoipin.app.ui.components.ScreenHeading
import com.theodoipin.app.ui.components.TopAppsHorizontalBarChart
import com.theodoipin.app.ui.components.formatDurationText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppsScreen(
    hasUsagePermission: Boolean,
    selectedPeriod: StatsPeriod,
    drainSummary: PeriodDrainSummary,
    topAppsChartEntries: List<TopAppChartEntry>,
    selectedMetric: TopAppChartMetric,
    activeLanguage: AppLanguage,
    appInfoResolver: AppInfoResolver,
    onSelectPeriod: (StatsPeriod) -> Unit,
    onSelectMetric: (TopAppChartMetric) -> Unit,
    onOpenUsageSettings: () -> Unit,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = activeLanguage.toLocale()
    val insufficient = stringResource(R.string.label_insufficient_data)
    val estimatedBadge = stringResource(R.string.label_estimated_badge)

    val periodTitle = when (selectedPeriod) {
        StatsPeriod.DAY -> stringResource(R.string.period_day)
        StatsPeriod.WEEK -> stringResource(R.string.label_period_7d)
        StatsPeriod.MONTH -> stringResource(R.string.label_period_30d)
        StatsPeriod.ALL_TIME -> stringResource(R.string.label_period_all_time)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScreenHeading(R.string.nav_apps)
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = estimatedBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (hasUsagePermission) {
                    OutlinedButton(
                        onClick = onSyncNow,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_sync_usage),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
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

        if (!hasUsagePermission) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.perm_usage_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = stringResource(R.string.perm_usage_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Button(onClick = onOpenUsageSettings) {
                            Text(stringResource(R.string.perm_open_settings))
                        }
                    }
                }
            }
        }

        item {
            InfoCard(
                title = estimatedBadge,
                body = stringResource(R.string.explain_app_estimate_scope)
            )
        }

        if (selectedPeriod == StatsPeriod.MONTH || selectedPeriod == StatsPeriod.ALL_TIME) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.note_apps_detail_retention_7d),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = periodTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                    val screenText = if (drainSummary.totalScreenOnMs > 0L) {
                        formatDurationText(drainSummary.totalScreenOnMs)
                    } else {
                        insufficient
                    }
                    Text("${stringResource(R.string.label_screen_on_time)}: $screenText")

                    val offScreenText = drainSummary.offScreenDrainMah?.let {
                        "${String.format(locale, stringResource(R.string.format_mah), it)} ($estimatedBadge)"
                    } ?: insufficient
                    Text("${stringResource(R.string.label_off_screen_drain)}: $offScreenText")

                    val totalDischargeText = drainSummary.totalDischargeMah?.let {
                        String.format(locale, stringResource(R.string.format_mah), it)
                    } ?: insufficient
                    Text("${stringResource(R.string.label_total_discharge)}: $totalDischargeText")
                }
            }
        }

        if (hasUsagePermission && topAppsChartEntries.isNotEmpty()) {
            item {
                TopAppsHorizontalBarChart(
                    entries = topAppsChartEntries,
                    metric = selectedMetric,
                    activeLanguage = activeLanguage,
                    onSelectMetric = onSelectMetric
                )
            }
        }

        if (hasUsagePermission && drainSummary.appEstimates.isEmpty()) {
            item {
                InfoCard(
                    title = stringResource(R.string.nav_apps),
                    body = stringResource(R.string.label_no_app_usage)
                )
            }
        } else {
            items(drainSummary.appEstimates, key = { it.packageName }) { item ->
                val resolved = remember(item.packageName) {
                    appInfoResolver.resolve(item.packageName)
                }
                val confidenceLabel = when (item.confidence) {
                    ConfidenceLevel.HIGH -> stringResource(R.string.label_confidence_high)
                    ConfidenceLevel.MEDIUM -> stringResource(R.string.label_confidence_medium)
                    ConfidenceLevel.LOW -> stringResource(R.string.label_confidence_low)
                }
                val mahText = item.estimatedMah?.let {
                    "${String.format(locale, stringResource(R.string.format_mah), it)} ($estimatedBadge)"
                } ?: insufficient
                val pctText = item.estimatedCapacityPercent?.let {
                    "${String.format(locale, stringResource(R.string.format_percent_decimal), it)} ($estimatedBadge)"
                } ?: insufficient

                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (resolved.iconBitmap != null) {
                            Image(
                                bitmap = resolved.iconBitmap,
                                contentDescription = resolved.displayName,
                                modifier = Modifier.size(40.dp)
                            )
                        } else {
                            Image(
                                painter = painterResource(R.drawable.ic_app_default),
                                contentDescription = stringResource(R.string.cd_app_default_icon),
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = resolved.displayName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${stringResource(R.string.label_foreground_time)}: ${formatDurationText(item.foregroundDurationMs)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.label_app_drain_summary, mahText, pctText),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = confidenceLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
