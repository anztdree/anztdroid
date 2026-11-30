package com.anztdree.anztdroid.setup

import com.anztdree.anztdroid.cap.phone.setup.BootRestoreHandler
import com.anztdree.anztdroid.task.TriggerRuntime
import android.content.Context
import android.content.Intent
import android.app.AlarmManager

class BootRestoreReceiver : BootRestoreHandler() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED) TriggerRuntime.rearm(context)
        if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) TriggerRuntime.syncTimeZone(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) (context.applicationContext as com.anztdree.anztdroid.AnztdroidApp).mcp.ensureRunning()
        if (intent.action == Intent.ACTION_BOOT_COMPLETED &&
            com.anztdree.anztdroid.calls.CallTelecomAccess(context.applicationContext).preparedOnEarlierBoot()
        ) (context.applicationContext as com.anztdree.anztdroid.AnztdroidApp).calls
    }
}
