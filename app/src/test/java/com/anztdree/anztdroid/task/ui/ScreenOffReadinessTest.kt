package com.anztdree.anztdroid.task.ui

import com.anztdree.anztdroid.core.device.CredentialKind
import com.anztdree.anztdroid.settings.DeviceAccessConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenOffReadinessTest {
    @Test
    fun bothSwitchesOffMeansPhoneStepsWaitForTheUser() {
        assertEquals(PlanUnlockReadiness.Off, unlockReadiness(DeviceAccessConfig(kind = CredentialKind.Pin), deviceSecure = true))
        assertEquals(PlanUnlockReadiness.Off, unlockReadiness(DeviceAccessConfig(), deviceSecure = false))
    }

    @Test
    fun eitherSwitchAuthorizesScheduledUnlockLikeTheRunDoes() {
        val pin = CredentialKind.Pin
        assertEquals(PlanUnlockReadiness.Ready, unlockReadiness(DeviceAccessConfig(localEnabled = true, kind = pin), deviceSecure = true))
        assertEquals(PlanUnlockReadiness.Ready, unlockReadiness(DeviceAccessConfig(enabled = true, kind = pin), deviceSecure = true))
    }

    @Test
    fun secureLockWithoutASavedCredentialNeedsSetupButASwipeLockDoesNot() {
        assertEquals(PlanUnlockReadiness.NeedsCredential, unlockReadiness(DeviceAccessConfig(localEnabled = true), deviceSecure = true))
        assertEquals(PlanUnlockReadiness.Ready, unlockReadiness(DeviceAccessConfig(localEnabled = true), deviceSecure = false))
    }

    @Test
    fun blockedFlagFollowsThePathTheRunWillTake() {
        val pin = CredentialKind.Pin
        assertEquals(PlanUnlockReadiness.Blocked,
            unlockReadiness(DeviceAccessConfig(localEnabled = true, kind = pin, localBlocked = true), deviceSecure = true))
        assertEquals(PlanUnlockReadiness.Ready,
            unlockReadiness(DeviceAccessConfig(localEnabled = true, enabled = true, kind = pin, blocked = true), deviceSecure = true))
        assertEquals(PlanUnlockReadiness.Blocked,
            unlockReadiness(DeviceAccessConfig(enabled = true, kind = pin, blocked = true), deviceSecure = true))
    }
}
