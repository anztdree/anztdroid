package com.anztdree.anztdroid.selfcheck

import com.anztdree.anztdroid.core.selfcheck.Advice
import com.anztdree.anztdroid.core.selfcheck.CheckStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class MainScreenOutcomeTest {
    @Test fun unchangedMainScreenPasses() {
        val outcome = MainScreenOutcome.of(emptyList(), focusShared = true, who = "anztdroid")
        assertEquals(CheckStatus.Pass, outcome.status)
    }

    @Test fun changeWithSharedFocusIsKnownLimitNotFailure() {
        val outcome = MainScreenOutcome.of(listOf("actions", "end"), focusShared = true, who = "anztdroid")
        assertEquals(CheckStatus.Partial, outcome.status)
        assertEquals(Advice.FocusShared, outcome.advice)
        assertEquals("top task changed during: actions, end (virtual display has no own focus)", outcome.detail)
    }

    @Test fun changeWithOwnFocusStillFails() {
        val outcome = MainScreenOutcome.of(listOf("end"), focusShared = false, who = "anztdroid")
        assertEquals(CheckStatus.Fail, outcome.status)
        assertEquals(Advice.MainScreenChanged, outcome.advice)
    }
}
