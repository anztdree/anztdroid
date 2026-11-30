package com.anztdree.anztdroid.core.agent

import com.anztdree.anztdroid.core.safety.guard.GuardVerdict
import com.anztdree.anztdroid.core.safety.guard.Severity
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 */
class StopRulesTest {
    @Test fun treeBlindNoProgressSaysAppUnresponsive() {
        val v = GuardVerdict("no_progress", Severity.Stop, buildJsonObject { put("treeBlind", true) })
        assertTrue(StopRules.guard(v).reason.contains("不响应"))
    }

    @Test fun plainNoProgressKeepsGenericMessage() {
        val v = GuardVerdict("no_progress", Severity.Stop, buildJsonObject { put("unchanged", 3) })
        assertTrue(StopRules.guard(v).reason.contains("画面一直没有变化"))
    }
}
