package com.anztdree.anztdroid.cap.phone

import android.content.Context
import com.anztdree.anztdroid.cap.phone.setup.BuiltinShellManager
import com.anztdree.anztdroid.cap.phone.setup.BuiltinShellRecovery
import com.anztdree.anztdroid.cap.phone.setup.PairingCoordinator
import com.anztdree.anztdroid.cap.phone.setup.PhoneSetupPrompt
import com.anztdree.anztdroid.cap.phone.shell.BuiltinShellConnection
import com.anztdree.anztdroid.cap.phone.shell.HelperHub
import com.anztdree.anztdroid.cap.phone.shell.SharedShell
import com.anztdree.anztdroid.core.device.shell.BuiltinShellControl
import com.anztdree.anztdroid.settings.RecoverySettings

/**
 */
class PhoneServices(context: Context) {
    private val app = context.applicationContext

    val hub = HelperHub(app)

    /** Opt-in incoming SMS login and process-wide single-attempt admission. */
    val smsLogin by lazy { com.anztdree.anztdroid.cap.phone.sms.SmsLoginRuntime(app) }

    val shellManager = BuiltinShellManager(app, hub) { recoverySettings.consent.value }

    val shellControl: BuiltinShellControl get() = shellManager.engine

    val recoverySettings: RecoverySettings by lazy { RecoverySettings(RecoverySettings.prefs(app)) }

    val recovery: BuiltinShellRecovery by lazy { BuiltinShellRecovery(app, shellManager.commandRunner, recoverySettings, shellControl) }

    val sharedShell = SharedShell { BuiltinShellConnection(hub) { shellManager.need() } }

    val pairing: PairingCoordinator by lazy { PairingCoordinator(app, shellControl) }

    val setupPrompt = PhoneSetupPrompt(app)

    interface Owner {
        val phone: PhoneServices
    }

    companion object {
        fun of(context: Context): PhoneServices = (context.applicationContext as? Owner)?.phone
            ?: error("the Application (${context.applicationContext.javaClass.name}) must implement PhoneServices.Owner to give the phone's shared services")
    }
}
