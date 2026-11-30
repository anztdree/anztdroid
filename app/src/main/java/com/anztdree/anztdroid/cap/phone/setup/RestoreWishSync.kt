package com.anztdree.anztdroid.cap.phone.setup

import android.util.Log
import com.anztdree.anztdroid.cap.phone.shell.HelperHub
import com.anztdree.anztdroid.capsule.CapsuleMode
import com.anztdree.anztdroid.core.device.shell.A11yObservation
import com.anztdree.anztdroid.core.device.shell.RecoveryCapability
import com.anztdree.anztdroid.core.device.shell.RecoveryConsent
import com.anztdree.anztdroid.core.device.shell.RestoreWish
import com.anztdree.anztdroid.core.device.shell.RestoreWishSender
import com.anztdree.anztdroid.shell.IAnztdroidShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch

/**
 */
class RestoreWishSync(
    private val hub: HelperHub,
    private val capsuleMode: Flow<CapsuleMode>,
    private val taskRunning: Flow<Boolean>,
    private val consent: Flow<RecoveryConsent>,
    private val accessibility: Flow<A11yObservation>,
    private val quit: Flow<Boolean>,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sender = RestoreWishSender<IAnztdroidShell> { shell, wish ->
        runCatching { shell.setRestoreWish(wish.flags) }
            .onFailure { Log.w(TAG, "cannot hand the restore wish to the helper", it) }
            .isSuccess
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        var lastOn: Boolean? = null
        val accessibilityOn = accessibility.map { it.enabled }.distinctUntilChanged().mapLatest { on ->
            if (!on && lastOn == true) delay(OFF_SETTLE_MS)
            lastOn = on
            on
        }
        val wishes = combine(capsuleMode, taskRunning, consent, accessibilityOn, quit) { mode, busy, c, on, quit ->
            RestoreWish.of(mode == CapsuleMode.Always && !quit, busy && !quit, c.wants(RecoveryCapability.Accessibility), on, quit)
        }.distinctUntilChanged()
        scope.launch { combine(hub.shell, wishes, ::Pair).collect { (shell, wish) -> sender.update(shell, wish) } }
    }

    private companion object {
        const val TAG = "AnztdroidRestoreWish"
        const val OFF_SETTLE_MS = 3_000L
    }
}
