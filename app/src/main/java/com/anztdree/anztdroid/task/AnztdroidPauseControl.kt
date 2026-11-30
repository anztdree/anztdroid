package com.anztdree.anztdroid.task

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.anztdree.anztdroid.AnztdroidApp
import com.anztdree.anztdroid.a11y.AnztdroidAccessibilityService
import com.anztdree.anztdroid.cap.phone.PhoneServices
import com.anztdree.anztdroid.cap.phone.a11y.ScreenAccessibility
import com.anztdree.anztdroid.cap.phone.setup.DeveloperSettings
import com.anztdree.anztdroid.core.device.shell.BuiltinShellControl
import com.anztdree.anztdroid.core.device.shell.BuiltinShellStatus
import com.anztdree.anztdroid.core.device.shell.PermissionCommands
import com.anztdree.anztdroid.core.device.shell.RecoveryCapability
import com.anztdree.anztdroid.core.device.shell.RepairPhase
import com.anztdree.anztdroid.settings.AccessibilityState
import com.anztdree.anztdroid.settings.AnztdroidPause
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 *
 *
 *
 *
 */
class AnztdroidPauseControl private constructor(
    private val app: Context,
    private val pause: AnztdroidPause,
    private val shell: BuiltinShellControl,
    private val canWriteSecureSettings: () -> Boolean,
) {
    companion object {
        private const val HANDOFF_MS = 1_500L
        private const val REPAIR_WAIT_MS = 60_000L

        fun create(context: Context): AnztdroidPauseControl {
            val app = context.applicationContext
            return AnztdroidPauseControl(app, AnztdroidPause.get(app), PhoneServices.of(app).shellControl) {
                app.checkSelfPermission(PermissionCommands.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    fun snapshot(): PauseState {
        val instanceRunning = ScreenAccessibility.instance.value != null
        val enabled = Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').mapNotNull { ComponentName.unflattenFromString(it.trim()) }
        val me = ComponentName(app, AnztdroidAccessibilityService::class.java)
        val accessibility = when {
            instanceRunning -> AccessibilityState.On
            me in enabled -> AccessibilityState.EnabledNotRunning
            else -> AccessibilityState.Off
        }
        return PauseState(
            paused = pause.paused(),
            accessibility = accessibility,
            wirelessDebugging = DeveloperSettings.wirelessDebugging(app.contentResolver),
            helper = shell.status.value,
            helperPaired = shell.paired,
        )
    }

    /**
     */
    suspend fun pause(): PauseResult? = withContext(NonCancellable) { pauseNow() }

    private suspend fun pauseNow(): PauseResult? {
        val tasksRunning = (app as? AnztdroidApp)?.taskState?.runs?.value?.isNotEmpty() ?: false
        if (!withContext(Dispatchers.IO) { pause.set(true) }) return null
        val before = snapshot()
        TaskService.pauseAll(app)
        (app as? AnztdroidApp)?.workflows?.haltForPause()
        shell.pauseChanged()
        runCatching { PhoneServices.of(app).pairing.end() }
        var a11yOff = before.accessibility == AccessibilityState.Off
        var a11yNeedsManual = false
        if (!a11yOff) {
            val instance = ScreenAccessibility.instance.value
            if (instance != null) {
                a11yOff = runCatching { instance.disableSelf() }.isSuccess
                a11yNeedsManual = !a11yOff
            } else {
                a11yNeedsManual = true
            }
        }
        var wirelessOff = !before.wirelessDebugging
        var wirelessNeedsManual = false
        if (!wirelessOff) {
            wirelessOff = canWriteSecureSettings() &&
                DeveloperSettings.turnOffWirelessDebugging(app.contentResolver) &&
                !DeveloperSettings.wirelessDebugging(app.contentResolver)
            wirelessNeedsManual = !wirelessOff
        }
        return PauseResult(
            tasksStopped = tasksRunning,
            accessibilityOff = a11yOff,
            accessibilityNeedsManual = a11yNeedsManual,
            wirelessOff = wirelessOff,
            wirelessNeedsManual = wirelessNeedsManual,
            helperPaused = shell.status.value == BuiltinShellStatus.Paused,
        )
    }

    /**
     */
    suspend fun resume(): ResumeResult? = withContext(NonCancellable) { resumeNow() }

    private suspend fun resumeNow(): ResumeResult? {
        if (!withContext(Dispatchers.IO) { pause.set(false) }) return null
        val before = snapshot()
        if (!before.wirelessDebugging && before.helperPaired && canWriteSecureSettings()) {
            withContext(Dispatchers.IO) { DeveloperSettings.turnOnWirelessDebugging(app.contentResolver) }
        }
        shell.pauseChanged()
        withContext(Dispatchers.IO) { runCatching { TriggerRuntime.rearm(app) } }
        return ResumeResult(planResumeSteps(snapshot()))
    }

    private fun accessibilityRepairPossible(): Boolean {
        val phone = PhoneServices.of(app)
        if (!phone.recoverySettings.consent.value.wants(RecoveryCapability.Accessibility)) return false
        return canWriteSecureSettings() || shell.paired || shell.status.value == BuiltinShellStatus.Running
    }

    /**
     */
    suspend fun awaitAccessibilityRepair() {
        if (ScreenAccessibility.instance.value != null || !accessibilityRepairPossible()) return
        val repair = PhoneServices.of(app).recovery.accessibilityRepair
        val handedOff = flow { emit(false); delay(HANDOFF_MS); emit(true) }
        withTimeoutOrNull(REPAIR_WAIT_MS) {
            combine(ScreenAccessibility.instance, shell.status, repair.phase, handedOff) { service, helper, phase, waited ->
                service != null || (waited && phase == RepairPhase.Idle && helper != BuiltinShellStatus.Connecting)
            }.first { it }
        }
    }

}

data class PauseState(
    val paused: Boolean,
    val accessibility: AccessibilityState,
    val wirelessDebugging: Boolean,
    val helper: BuiltinShellStatus,
    val helperPaired: Boolean,
)

data class PauseResult(
    val tasksStopped: Boolean,
    val accessibilityOff: Boolean,
    val accessibilityNeedsManual: Boolean,
    val wirelessOff: Boolean,
    val wirelessNeedsManual: Boolean,
    val helperPaused: Boolean,
) {
    val complete: Boolean get() = accessibilityOff && wirelessOff && helperPaused
}

data class ResumeResult(val steps: List<ResumeStep>)

enum class ResumeStep {
    OpenAccessibilitySettings,
    OpenWirelessDebuggingPage,
    RePairHelper,
}

fun planResumeSteps(state: PauseState): List<ResumeStep> = buildList {
    if (state.accessibility != AccessibilityState.On) add(ResumeStep.OpenAccessibilitySettings)
    if (state.helperPaired && !state.wirelessDebugging) add(ResumeStep.OpenWirelessDebuggingPage)
    if (state.helper == BuiltinShellStatus.NotPaired) add(ResumeStep.RePairHelper)
}
