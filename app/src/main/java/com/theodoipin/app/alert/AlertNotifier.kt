package com.theodoipin.app.alert

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.theodoipin.app.R
import com.theodoipin.app.data.system.AppInfoResolver
import com.theodoipin.app.domain.model.AlertType
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.TriggeredAlert
import com.theodoipin.app.ui.MainActivity

/**
 * Posts localized battery/temperature/app-drain notifications while respecting
 * Android 13+ [Manifest.permission.POST_NOTIFICATIONS] permission checks.
 */
class AlertNotifier(
    private val context: Context,
    private val appInfoResolver: AppInfoResolver
) {
    private val notificationManager: NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyAlert(alert: TriggeredAlert, language: AppLanguage) {
        if (!hasNotificationPermission()) return
        val localizedContext = createLocalizedContext(language)
        ensureAlertChannel(localizedContext)

        val (title, body) = formatTitleAndBody(localizedContext, alert)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            alert.type.ordinal,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_alerts)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val notifId = BASE_ALERT_NOTIF_ID + alert.type.ordinal * 100 +
            (alert.packageName?.hashCode()?.and(0x3F) ?: 0)

        try {
            notificationManager.notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission was revoked concurrently.
        }
    }

    private fun formatTitleAndBody(resContext: Context, alert: TriggeredAlert): Pair<String, String> {
        val locale = resContext.resources.configuration.locales[0]
        return when (alert.type) {
            AlertType.LOW_BATTERY -> {
                val pct = alert.measuredValueTextArg.toInt()
                resContext.getString(R.string.alert_low_battery, pct) to
                    resContext.getString(R.string.alert_body_low_battery, pct)
            }
            AlertType.CHARGE_TARGET -> {
                val pct = alert.measuredValueTextArg.toInt()
                resContext.getString(R.string.alert_charge_target, pct) to
                    resContext.getString(R.string.alert_body_charge_target, pct)
            }
            AlertType.HIGH_TEMPERATURE -> {
                val tempC = alert.measuredValueTextArg.toFloat()
                String.format(locale, resContext.getString(R.string.alert_high_temp), tempC) to
                    String.format(locale, resContext.getString(R.string.alert_body_high_temp), tempC)
            }
            AlertType.FAST_DRAIN -> {
                val rate = alert.measuredValueTextArg
                resContext.getString(R.string.alert_fast_drain, rate.toInt()) to
                    String.format(locale, resContext.getString(R.string.alert_body_fast_drain), rate)
            }
            AlertType.HIGH_APP_USAGE -> {
                val pkg = alert.packageName ?: ""
                val appName = if (pkg.isNotBlank()) appInfoResolver.resolve(pkg).displayName else pkg
                val pct = alert.measuredValueTextArg
                resContext.getString(R.string.alert_high_app_usage, pct.toInt()) to
                    String.format(locale, resContext.getString(R.string.alert_body_high_app_usage), appName, pct)
            }
        }
    }

    private fun ensureAlertChannel(resContext: Context) {
        val existing = notificationManager.getNotificationChannel(ALERT_CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            ALERT_CHANNEL_ID,
            resContext.getString(R.string.notif_channel_alerts_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = resContext.getString(R.string.notif_channel_alerts_desc)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun createLocalizedContext(language: AppLanguage): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocale(language.toLocale())
        return context.createConfigurationContext(config)
    }

    companion object {
        const val ALERT_CHANNEL_ID = "pin_alerts_channel"
        private const val BASE_ALERT_NOTIF_ID = 2000
    }
}
