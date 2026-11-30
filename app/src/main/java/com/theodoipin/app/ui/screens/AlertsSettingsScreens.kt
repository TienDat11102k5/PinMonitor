package com.theodoipin.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.theodoipin.app.data.system.AppInfoResolver
import com.theodoipin.app.domain.model.AlertConfig
import com.theodoipin.app.domain.model.AlertHistoryItem
import com.theodoipin.app.domain.model.AlertType
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.AppThemeMode
import com.theodoipin.app.domain.model.TrackingMode
import com.theodoipin.app.ui.components.InfoCard
import com.theodoipin.app.ui.components.OfflinePrivacyCard
import com.theodoipin.app.ui.components.ScreenHeading
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun AlertsScreen(
    alertConfig: AlertConfig,
    recentAlerts: List<AlertHistoryItem>,
    hasNotificationPermission: Boolean,
    activeLanguage: AppLanguage,
    appInfoResolver: AppInfoResolver,
    onRequestNotificationPermission: () -> Unit,
    onUpdateAlertConfig: ((AlertConfig) -> AlertConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = activeLanguage.toLocale()
    val dateTimeFmt = remember(locale) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScreenHeading(R.string.nav_alerts)
        }

        if (!hasNotificationPermission) {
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
                            text = stringResource(R.string.perm_notifications_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = stringResource(R.string.perm_notifications_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Button(onClick = onRequestNotificationPermission) {
                            Text(stringResource(R.string.perm_notifications_grant))
                        }
                    }
                }
            }
        }

        // Quiet hours card
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.alert_quiet_hours),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.alert_quiet_hours_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = alertConfig.quietHoursEnabled,
                            onCheckedChange = { checked ->
                                onUpdateAlertConfig { it.copy(quietHoursEnabled = checked) }
                            }
                        )
                    }
                    if (alertConfig.quietHoursEnabled) {
                        Text(
                            text = stringResource(R.string.alert_quiet_start_label, alertConfig.quietStartHour),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = alertConfig.quietStartHour.toFloat(),
                            onValueChange = { valHr ->
                                onUpdateAlertConfig { it.copy(quietStartHour = valHr.roundToInt()) }
                            },
                            valueRange = 0f..23f,
                            steps = 22
                        )
                        Text(
                            text = stringResource(R.string.alert_quiet_end_label, alertConfig.quietEndHour),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = alertConfig.quietEndHour.toFloat(),
                            onValueChange = { valHr ->
                                onUpdateAlertConfig { it.copy(quietEndHour = valHr.roundToInt()) }
                            },
                            valueRange = 0f..23f,
                            steps = 22
                        )
                    }
                }
            }
        }

        // 1. Low battery
        item {
            ThresholdAlertCard(
                title = stringResource(R.string.alert_low_battery, alertConfig.lowBatteryThresholdPct),
                thresholdLabel = stringResource(R.string.alert_threshold_percent, alertConfig.lowBatteryThresholdPct),
                enabled = alertConfig.lowBatteryEnabled,
                value = alertConfig.lowBatteryThresholdPct.toFloat(),
                range = 5f..50f,
                steps = 8,
                onToggle = { on -> onUpdateAlertConfig { it.copy(lowBatteryEnabled = on) } },
                onValueChange = { v -> onUpdateAlertConfig { it.copy(lowBatteryThresholdPct = v.roundToInt()) } }
            )
        }

        // 2. Charge target
        item {
            ThresholdAlertCard(
                title = stringResource(R.string.alert_charge_target, alertConfig.chargeTargetThresholdPct),
                thresholdLabel = stringResource(R.string.alert_threshold_percent, alertConfig.chargeTargetThresholdPct),
                enabled = alertConfig.chargeTargetEnabled,
                value = alertConfig.chargeTargetThresholdPct.toFloat(),
                range = 50f..100f,
                steps = 9,
                onToggle = { on -> onUpdateAlertConfig { it.copy(chargeTargetEnabled = on) } },
                onValueChange = { v -> onUpdateAlertConfig { it.copy(chargeTargetThresholdPct = v.roundToInt()) } }
            )
        }

        // 3. High temperature
        item {
            val tempTitle = String.format(locale, stringResource(R.string.alert_high_temp), alertConfig.highTempThresholdC)
            val tempLabel = String.format(locale, stringResource(R.string.alert_threshold_temp), alertConfig.highTempThresholdC)
            ThresholdAlertCard(
                title = tempTitle,
                thresholdLabel = tempLabel,
                enabled = alertConfig.highTempEnabled,
                value = alertConfig.highTempThresholdC,
                range = 35f..55f,
                steps = 39,
                onToggle = { on -> onUpdateAlertConfig { it.copy(highTempEnabled = on) } },
                onValueChange = { v ->
                    val roundedHalf = (v * 2f).roundToInt() / 2f
                    onUpdateAlertConfig { it.copy(highTempThresholdC = roundedHalf) }
                }
            )
        }

        // 4. Fast drain
        item {
            ThresholdAlertCard(
                title = stringResource(R.string.alert_fast_drain, alertConfig.fastDrainThresholdPctPerHour),
                thresholdLabel = stringResource(R.string.alert_threshold_rate, alertConfig.fastDrainThresholdPctPerHour),
                enabled = alertConfig.fastDrainEnabled,
                value = alertConfig.fastDrainThresholdPctPerHour.toFloat(),
                range = 5f..50f,
                steps = 8,
                onToggle = { on -> onUpdateAlertConfig { it.copy(fastDrainEnabled = on) } },
                onValueChange = { v -> onUpdateAlertConfig { it.copy(fastDrainThresholdPctPerHour = v.roundToInt()) } }
            )
        }

        // 5. High app daily usage
        item {
            ThresholdAlertCard(
                title = stringResource(R.string.alert_high_app_usage, alertConfig.highAppUsageThresholdPct),
                thresholdLabel = stringResource(R.string.alert_threshold_app_day, alertConfig.highAppUsageThresholdPct),
                enabled = alertConfig.highAppUsageEnabled,
                value = alertConfig.highAppUsageThresholdPct.toFloat(),
                range = 5f..60f,
                steps = 10,
                onToggle = { on -> onUpdateAlertConfig { it.copy(highAppUsageEnabled = on) } },
                onValueChange = { v -> onUpdateAlertConfig { it.copy(highAppUsageThresholdPct = v.roundToInt()) } }
            )
        }

        item {
            Text(
                text = stringResource(R.string.alert_history_title),
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (recentAlerts.isEmpty()) {
            item {
                InfoCard(
                    title = stringResource(R.string.alert_history_title),
                    body = stringResource(R.string.alert_history_empty)
                )
            }
        } else {
            items(recentAlerts, key = { it.id }) { item ->
                val title = when (item.type) {
                    AlertType.LOW_BATTERY -> stringResource(R.string.alert_low_battery, item.measuredValue.toInt())
                    AlertType.CHARGE_TARGET -> stringResource(R.string.alert_charge_target, item.measuredValue.toInt())
                    AlertType.HIGH_TEMPERATURE -> String.format(locale, stringResource(R.string.alert_high_temp), item.measuredValue.toFloat())
                    AlertType.FAST_DRAIN -> stringResource(R.string.alert_fast_drain, item.measuredValue.toInt())
                    AlertType.HIGH_APP_USAGE -> {
                        val pkg = item.packageName ?: ""
                        val name = if (pkg.isNotBlank()) appInfoResolver.resolve(pkg).displayName else pkg
                        "$name • ${stringResource(R.string.alert_high_app_usage, item.measuredValue.toInt())}"
                    }
                }
                InfoCard(
                    title = title,
                    body = dateTimeFmt.format(Date(item.timestampMs))
                )
            }
        }
    }
}

@Composable
private fun ThresholdAlertCard(
    title: String,
    thresholdLabel: String,
    enabled: Boolean,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onToggle: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            if (enabled) {
                Text(
                    text = thresholdLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = value.coerceIn(range.start, range.endInclusive),
                    onValueChange = onValueChange,
                    valueRange = range,
                    steps = steps
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    activeLanguage: AppLanguage,
    activeTheme: AppThemeMode,
    trackingMode: TrackingMode,
    samplingIntervalSeconds: Int,
    manualCapacityMah: Double?,
    designCapacityMah: Double?,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectTrackingMode: (TrackingMode) -> Unit,
    onSelectSamplingInterval: (Int) -> Unit,
    onSaveManualCapacity: (Double?) -> Unit,
    onSaveDesignCapacity: (Double?) -> Unit,
    onClearAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var capacityInput by remember(manualCapacityMah) {
        mutableStateOf(manualCapacityMah?.roundToInt()?.toString() ?: "")
    }
    var capacityFeedbackRes by remember { mutableStateOf<Int?>(null) }
    var capacityError by remember { mutableStateOf(false) }

    var designInput by remember(designCapacityMah) {
        mutableStateOf(designCapacityMah?.roundToInt()?.toString() ?: "")
    }
    var designFeedbackRes by remember { mutableStateOf<Int?>(null) }
    var designError by remember { mutableStateOf(false) }

    var showClearDialog by remember { mutableStateOf(false) }
    var clearedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(manualCapacityMah) {
        capacityInput = manualCapacityMah?.roundToInt()?.toString() ?: ""
    }
    LaunchedEffect(designCapacityMah) {
        designInput = designCapacityMah?.roundToInt()?.toString() ?: ""
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.settings_clear_data)) },
            text = { Text(stringResource(R.string.settings_clear_data_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAllData()
                        clearedFeedback = true
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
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
        ScreenHeading(R.string.nav_settings)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_language_title),
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = activeLanguage == AppLanguage.VIETNAMESE,
                        onClick = { onSelectLanguage(AppLanguage.VIETNAMESE) },
                        label = { Text(stringResource(R.string.settings_language_vi)) }
                    )
                    FilterChip(
                        selected = activeLanguage == AppLanguage.ENGLISH,
                        onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                        label = { Text(stringResource(R.string.settings_language_en)) }
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_theme_title),
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = activeTheme == AppThemeMode.SYSTEM,
                        onClick = { onSelectTheme(AppThemeMode.SYSTEM) },
                        label = { Text(stringResource(R.string.settings_theme_system)) }
                    )
                    FilterChip(
                        selected = activeTheme == AppThemeMode.LIGHT,
                        onClick = { onSelectTheme(AppThemeMode.LIGHT) },
                        label = { Text(stringResource(R.string.settings_theme_light)) }
                    )
                    FilterChip(
                        selected = activeTheme == AppThemeMode.DARK,
                        onClick = { onSelectTheme(AppThemeMode.DARK) },
                        label = { Text(stringResource(R.string.settings_theme_dark)) }
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.label_current_mode),
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = trackingMode == TrackingMode.ACCURATE,
                        onClick = { onSelectTrackingMode(TrackingMode.ACCURATE) },
                        label = { Text(stringResource(R.string.tracking_mode_accurate_title)) }
                    )
                    FilterChip(
                        selected = trackingMode == TrackingMode.ULTRA_SAVER,
                        onClick = { onSelectTrackingMode(TrackingMode.ULTRA_SAVER) },
                        label = { Text(stringResource(R.string.tracking_mode_ultra_saver_title)) }
                    )
                }
                Surface(
                    color = if (trackingMode == TrackingMode.ULTRA_SAVER) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            if (trackingMode == TrackingMode.ACCURATE) {
                                R.string.tracking_mode_accurate_desc
                            } else {
                                R.string.tracking_mode_ultra_saver_desc
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (trackingMode == TrackingMode.ULTRA_SAVER) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        if (trackingMode == TrackingMode.ACCURATE) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sampling_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(15, 30, 60, 120, 300).forEach { seconds ->
                            FilterChip(
                                selected = samplingIntervalSeconds == seconds,
                                onClick = { onSelectSamplingInterval(seconds) },
                                label = { Text(stringResource(R.string.settings_sampling_value, seconds)) }
                            )
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_capacity_title),
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedTextField(
                    value = capacityInput,
                    onValueChange = {
                        capacityInput = it
                        capacityError = false
                        capacityFeedbackRes = null
                    },
                    placeholder = { Text(stringResource(R.string.settings_capacity_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = capacityError,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Button(
                        onClick = {
                            val trimmed = capacityInput.trim()
                            if (trimmed.isEmpty()) {
                                onSaveManualCapacity(null)
                                capacityError = false
                                capacityFeedbackRes = R.string.settings_capacity_saved
                            } else {
                                val parsed = trimmed.toDoubleOrNull()
                                if (parsed != null && parsed in 800.0..20_000.0) {
                                    onSaveManualCapacity(parsed)
                                    capacityError = false
                                    capacityFeedbackRes = R.string.settings_capacity_saved
                                } else {
                                    capacityError = true
                                    capacityFeedbackRes = R.string.settings_capacity_error
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.settings_capacity_save))
                    }
                    OutlinedButton(
                        onClick = {
                            capacityInput = ""
                            capacityError = false
                            onSaveManualCapacity(null)
                            capacityFeedbackRes = R.string.settings_capacity_saved
                        }
                    ) {
                        Text(stringResource(R.string.settings_capacity_auto))
                    }
                }
                capacityFeedbackRes?.let { resId ->
                    Text(
                        text = stringResource(resId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (capacityError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_design_capacity_title),
                    style = MaterialTheme.typography.titleMedium
                )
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
                            selected = designInput.trim() == preset.toString(),
                            onClick = {
                                designInput = preset.toString()
                                designError = false
                                designFeedbackRes = null
                            },
                            label = { Text(stringResource(R.string.preset_mah_format, preset)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = designInput,
                    onValueChange = {
                        designInput = it
                        designError = false
                        designFeedbackRes = null
                    },
                    placeholder = { Text(stringResource(R.string.settings_design_capacity_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = designError,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Button(
                        onClick = {
                            val trimmed = designInput.trim()
                            if (trimmed.isEmpty()) {
                                onSaveDesignCapacity(null)
                                designError = false
                                designFeedbackRes = R.string.settings_design_capacity_saved
                            } else {
                                val parsed = trimmed.toDoubleOrNull()
                                if (parsed != null && parsed in 800.0..20_000.0) {
                                    onSaveDesignCapacity(parsed)
                                    designError = false
                                    designFeedbackRes = R.string.settings_design_capacity_saved
                                } else {
                                    designError = true
                                    designFeedbackRes = R.string.settings_capacity_error
                                }
                            }
                        }
                    ) {
                        Text(stringResource(R.string.settings_design_capacity_save))
                    }
                    OutlinedButton(
                        onClick = {
                            designInput = ""
                            designError = false
                            onSaveDesignCapacity(null)
                            designFeedbackRes = R.string.settings_design_capacity_saved
                        }
                    ) {
                        Text(stringResource(R.string.settings_design_capacity_clear))
                    }
                }
                designFeedbackRes?.let { resId ->
                    Text(
                        text = stringResource(resId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (designError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showClearDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.settings_clear_data))
                }
                if (clearedFeedback) {
                    Text(
                        text = stringResource(R.string.settings_clear_data_done),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        OfflinePrivacyCard()
    }
}
