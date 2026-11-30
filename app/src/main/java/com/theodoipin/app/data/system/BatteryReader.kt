package com.theodoipin.app.data.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import kotlin.math.roundToInt

/**
 * Reads public hardware battery metrics from [BatteryManager] and [Intent.ACTION_BATTERY_CHANGED].
 * Never uses hidden APIs, root, or fabricated values; unsupported metrics are returned as null.
 */
class BatteryReader(private val context: Context) {

    private val batteryManager: BatteryManager? =
        context.getSystemService(BatteryManager::class.java)

    private val powerManager: PowerManager? =
        context.getSystemService(PowerManager::class.java)

    fun readCurrent(
        batteryChangedIntent: Intent? = null,
        isScreenOnOverride: Boolean? = null,
        nowMs: Long = System.currentTimeMillis(),
        elapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ): BatteryReading? {
        val validBatteryIntent = batteryChangedIntent?.takeIf {
            it.action == Intent.ACTION_BATTERY_CHANGED || it.hasExtra(BatteryManager.EXTRA_LEVEL)
        }
        val intent = validBatteryIntent ?: registerStickyBatteryIntent() ?: return null
        return parseIntent(
            intent = intent,
            isScreenOnOverride = isScreenOnOverride,
            nowMs = nowMs,
            elapsedRealtimeMs = elapsedRealtimeMs
        )
    }

    fun isScreenInteractive(): Boolean = powerManager?.isInteractive ?: false

    internal fun parseIntent(
        intent: Intent,
        isScreenOnOverride: Boolean?,
        nowMs: Long,
        elapsedRealtimeMs: Long
    ): BatteryReading {
        val rawLevel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val rawScale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val levelPercent = if (rawLevel >= 0 && rawScale > 0) {
            ((rawLevel.toFloat() / rawScale.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        val status = intent.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN
        )
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isPlugged = plugged > 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            (isPlugged && status == BatteryManager.BATTERY_STATUS_FULL)

        val chargeSource = mapChargeSource(plugged)

        val rawTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val temperatureTenthsC = if (rawTemp in -200..1200) rawTemp else null

        val rawVoltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val voltageMv = if (rawVoltage in 500..20000) rawVoltage else null

        val chargeCounterUah = readLongPropertySafely(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it > 0L }

        val currentNowUa = readLongPropertySafely(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1).takeIf { it >= 0 }
        } else {
            null
        }

        val isScreenOn = isScreenOnOverride ?: isScreenInteractive()

        return BatteryReading(
            timestampMs = nowMs,
            elapsedRealtimeMs = elapsedRealtimeMs,
            level = rawLevel.takeIf { it >= 0 },
            scale = rawScale.takeIf { it > 0 },
            levelPercent = levelPercent,
            chargeCounterUah = chargeCounterUah,
            currentNowUa = currentNowUa,
            voltageMv = voltageMv,
            temperatureTenthsC = temperatureTenthsC,
            status = status,
            plugged = plugged,
            isPlugged = isPlugged,
            isCharging = isCharging,
            chargeSource = chargeSource,
            isScreenOn = isScreenOn,
            cycleCount = cycleCount
        )
    }

    private fun registerStickyBatteryIntent(): Intent? {
        return try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
    }

    private fun readLongPropertySafely(propertyId: Int): Long? {
        val manager = batteryManager ?: return null
        val value = try {
            manager.getLongProperty(propertyId)
        } catch (_: Exception) {
            return null
        }
        return if (value == Long.MIN_VALUE || value == Int.MIN_VALUE.toLong()) {
            null
        } else {
            value
        }
    }

    private fun mapChargeSource(plugged: Int): ChargeSource {
        return when {
            (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> ChargeSource.AC
            (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> ChargeSource.USB
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> ChargeSource.WIRELESS
            else -> ChargeSource.UNKNOWN
        }
    }
}
