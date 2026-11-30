package com.theodoipin.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.theodoipin.app.R
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.Battery24hChartData
import com.theodoipin.app.domain.model.BatteryHealthEstimate
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargingPeriodStats
import com.theodoipin.app.domain.model.PeriodDrainSummary
import com.theodoipin.app.domain.model.TrackingMode
import com.theodoipin.app.ui.components.Battery24hLineChart
import com.theodoipin.app.ui.components.InfoCard
import com.theodoipin.app.ui.components.OfflinePrivacyCard
import com.theodoipin.app.ui.components.ScreenHeading
import com.theodoipin.app.ui.components.formatDurationText
import java.text.NumberFormat
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    latestReading: BatteryReading?,
    chart24hData: Battery24hChartData,
    stats7d: ChargingPeriodStats,
    drainSummary: PeriodDrainSummary,
    batteryHealth: BatteryHealthEstimate?,
    designCapacityMah: Double?,
    sampleCount: Int,
    gapCount: Int,
    trackingMode: TrackingMode,
    activeLanguage: AppLanguage,
    onRefreshNow: () -> Unit,
    onSaveDesignCapacity: (Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = activeLanguage.toLocale()
    val numberFormat = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val insufficient = stringResource(R.string.label_insufficient_data)
    val notSupported = stringResource(R.string.label_device_not_supported)
    val estimatedBadge = stringResource(R.string.label_estimated_badge)

    var showDesignCapDialog by remember { mutableStateOf(false) }
    var dialogInput by remember(designCapacityMah) {
        mutableStateOf(designCapacityMah?.roundToInt()?.toString() ?: "")
    }
    var dialogError by remember { mutableStateOf(false) }

    if (showDesignCapDialog) {
        AlertDialog(
            onDismissRequest = { showDesignCapDialog = false },
            title = { Text(stringResource(R.string.settings_design_capacity_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dialog_design_capacity_explain),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(4000, 4500, 5000, 5500, 6000).forEach { preset ->
                            FilterChip(
                                selected = dialogInput.trim() == preset.toString(),
                                onClick = {
                                    dialogInput = preset.toString()
                                    dialogError = false
                                },
                                label = { Text(stringResource(R.string.preset_mah_format, preset)) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = dialogInput,
                        onValueChange = {
                            dialogInput = it
                            dialogError = false
                        },
                        placeholder = { Text(stringResource(R.string.settings_design_capacity_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = dialogError,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (dialogError) {
                        Text(
                            text = stringResource(R.string.settings_capacity_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = dialogInput.trim()
                        if (trimmed.isEmpty()) {
                            onSaveDesignCapacity(null)
                            showDesignCapDialog = false
                        } else {
                            val parsed = trimmed.toDoubleOrNull()
                            if (parsed != null && parsed in 800.0..20_000.0) {
                                onSaveDesignCapacity(parsed)
                                showDesignCapDialog = false
                            } else {
                                dialogError = true
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDesignCapDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScreenHeading(R.string.nav_overview)
            Spacer(modifier = Modifier.weight(1f))
            Button(onClick = onRefreshNow) {
                Text(
                    text = stringResource(R.string.action_refresh_now),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val levelText = latestReading?.levelPercent?.let { "$it%" } ?: insufficient
                val stateLabel = if (latestReading?.isPlugged == true) {
                    stringResource(R.string.chart_state_charging)
                } else {
                    stringResource(R.string.chart_state_discharging)
                }
                Text(
                    text = "${stringResource(R.string.label_current_battery)}: $levelText • $stateLabel",
                    style = MaterialTheme.typography.titleMedium
                )
                val tempText = latestReading?.temperatureCelsius?.let {
                    String.format(locale, stringResource(R.string.format_temp_c), it)
                } ?: insufficient
                Text("${stringResource(R.string.label_temperature)}: $tempText")

                val voltText = latestReading?.voltageMv?.let {
                    String.format(locale, stringResource(R.string.format_voltage_mv), it)
                } ?: insufficient
                Text("${stringResource(R.string.label_voltage)}: $voltText")

                val currentText = latestReading?.currentNowUa?.let {
                    String.format(locale, stringResource(R.string.format_current_ua), it)
                } ?: notSupported
                Text("${stringResource(R.string.label_current_flow)}: $currentText")

                val counterText = latestReading?.chargeCounterMah?.let {
                    String.format(locale, stringResource(R.string.format_mah), it)
                } ?: notSupported
                Text("${stringResource(R.string.label_charge_counter)}: $counterText")

                val fullCapText = drainSummary.fullCapacityMah?.let { cap ->
                    val tag = if (drainSummary.isCapacityManual) {
                        stringResource(R.string.label_capacity_manual_tag)
                    } else {
                        stringResource(R.string.label_capacity_auto_tag)
                    }
                    "${String.format(locale, stringResource(R.string.format_mah), cap)} ($tag)"
                } ?: insufficient
                Text("${stringResource(R.string.label_full_capacity)}: $fullCapText")

                val cycleText = latestReading?.cycleCount?.let { numberFormat.format(it) } ?: notSupported
                Text("${stringResource(R.string.label_system_cycle_count)}: $cycleText")
            }
        }

        // Battery wear / health card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.label_battery_wear_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = estimatedBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                when {
                    batteryHealth != null -> {
                        Text(
                            text = String.format(
                                locale,
                                stringResource(R.string.label_battery_wear_value),
                                batteryHealth.wearPercent,
                                batteryHealth.healthPercent
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { (batteryHealth.healthPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = String.format(
                                locale,
                                stringResource(R.string.label_battery_wear_detail),
                                batteryHealth.currentFullMah,
                                batteryHealth.designCapacityMah
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    designCapacityMah == null -> {
                        Text(
                            text = stringResource(R.string.label_design_capacity_missing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        Text(
                            text = insufficient,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        dialogInput = designCapacityMah?.roundToInt()?.toString() ?: ""
                        dialogError = false
                        showDesignCapDialog = true
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_set_design_capacity),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Battery24hLineChart(
            data = chart24hData,
            activeLanguage = activeLanguage
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_period_7d),
                    style = MaterialTheme.typography.titleMedium
                )
                Text("${stringResource(R.string.label_plug_count)}: ${stats7d.plugInCount}")
                val eqCycles = String.format(locale, stringResource(R.string.format_cycle_equivalent), stats7d.equivalentCycles)
                Text("${stringResource(R.string.label_equivalent_cycles)}: $eqCycles")

                val screenTimeText = if (drainSummary.totalScreenOnMs > 0L) {
                    formatDurationText(drainSummary.totalScreenOnMs)
                } else {
                    insufficient
                }
                Text("${stringResource(R.string.label_screen_on_time)}: $screenTimeText")

                val offScreenText = drainSummary.offScreenDrainMah?.let {
                    "${String.format(locale, stringResource(R.string.format_mah), it)} ($estimatedBadge)"
                } ?: insufficient
                Text("${stringResource(R.string.label_off_screen_drain)}: $offScreenText")
            }
        }

        InfoCard(
            title = stringResource(R.string.label_current_mode),
            body = stringResource(
                if (trackingMode == TrackingMode.ACCURATE) {
                    R.string.tracking_mode_accurate_title
                } else {
                    R.string.tracking_mode_ultra_saver_title
                }
            )
        )

        InfoCard(
            title = stringResource(R.string.label_recorded_samples),
            body = "${numberFormat.format(sampleCount)} • ${stringResource(R.string.label_recorded_gaps)}: ${numberFormat.format(gapCount)}"
        )

        OfflinePrivacyCard()
    }
}
