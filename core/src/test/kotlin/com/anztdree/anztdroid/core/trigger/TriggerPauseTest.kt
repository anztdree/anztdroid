package com.anztdree.anztdroid.core.trigger

import com.anztdree.anztdroid.core.run.PauseFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggerPauseTest {
    @Test fun dueWindowWhilePausedIsSkippedAndNotReplayedAfterResume() {
        val store = MemoryTriggerStore()
        store.upsert(TriggerDefinition("daily", "t", "do", 1_000, intervalMs = 10_000))
        store.upsert(TriggerDefinition("once", "t", "do", 1_000))
        var paused = true
        val sent = mutableListOf<Pair<String, Long>>()
        val engine = TriggerEngine(store, {}, paused = PauseFlag { paused }) { t, w -> sent += t.id to w.dueAtMs }

        engine.fire(1_000)
        assertTrue(sent.isEmpty())
        val skipped = store.windows()
        assertEquals(2, skipped.size)
        assertTrue(skipped.all { it.state == TriggerWindowState.Skipped && it.reason == PauseFlag.REASON })

        paused = false
        engine.fire(1_000)
        engine.fire(5_000)
        assertTrue(sent.isEmpty())
        assertEquals(false, store.get("once")!!.enabled)

        engine.fire(11_000)
        assertEquals(listOf("daily" to 11_000L), sent)
    }

    @Test fun idleOnlyPlanIsSkippedWhilePausedInsteadOfWaitingForResume() {
        val store = MemoryTriggerStore()
        store.upsert(TriggerDefinition("idle", "t", "do", 1_000, idleOnly = true))
        var paused = true
        val sent = mutableListOf<String>()
        val engine = TriggerEngine(store, {}, isIdle = { false }, paused = PauseFlag { paused }) { t, _ -> sent += t.id }

        engine.fire(1_000)
        assertEquals(TriggerWindowState.Skipped, store.windows().single().state)
        paused = false
        engine.fire(2_000)
        assertTrue(sent.isEmpty())
    }
}
