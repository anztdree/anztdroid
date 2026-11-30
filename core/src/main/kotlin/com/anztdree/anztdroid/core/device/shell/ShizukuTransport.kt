package com.anztdree.anztdroid.core.device.shell

/**
 */
enum class ShellTransport {
    Auto,
    WirelessDebugging,
    Shizuku;

    companion object {
        fun parse(raw: String?): ShellTransport {
            val normalized = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return Auto
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: Auto
        }
    }
}

data class ShizukuPlatformState(
    val installed: Boolean = false,
    val running: Boolean = false,
    val permissionGranted: Boolean = false,
) {
    val ready: Boolean get() = installed && running && permissionGranted

    fun failure(): BuiltinShellFailure = when {
        !installed -> BuiltinShellFailure.ShizukuNotInstalled
        !running -> BuiltinShellFailure.ShizukuNotRunning
        !permissionGranted -> BuiltinShellFailure.ShizukuPermissionNeeded
        else -> BuiltinShellFailure.ShizukuBindFailed
    }

    companion object {
        val Unavailable = ShizukuPlatformState()
    }
}
