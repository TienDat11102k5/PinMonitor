package com.theodoipin.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.theodoipin.app.TheoDoiPinApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores the selected tracking mode and marks reboot gaps after device restart or app update.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as TheoDoiPinApplication
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.appContainer.trackingCoordinator.handleDeviceBoot()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
