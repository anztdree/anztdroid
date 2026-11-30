package com.anztdree.anztdroid.task.ui

import com.anztdree.anztdroid.settings.DeviceAccessConfig

internal enum class PlanBatteryPolicy { Restricted, Managed, Unrestricted, Unknown }

/**
 */
internal enum class PlanUnlockReadiness {
    Ready,
    NeedsCredential,
    Blocked,
    Off,
}

internal data class ScreenOffReadiness(
    val exactAlarm: Boolean,
    val battery: PlanBatteryPolicy,
    val unlock: PlanUnlockReadiness,
)

internal fun unlockReadiness(config: DeviceAccessConfig, deviceSecure: Boolean): PlanUnlockReadiness {
    if (!config.localEnabled && !config.enabled) return PlanUnlockReadiness.Off
    val blocked = if (config.localEnabled) config.localBlocked else config.blocked
    return when {
        blocked -> PlanUnlockReadiness.Blocked
        deviceSecure && config.kind == null -> PlanUnlockReadiness.NeedsCredential
        else -> PlanUnlockReadiness.Ready
    }
}
