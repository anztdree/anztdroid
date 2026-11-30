package com.anztdree.anztdroid.frontdesk

import com.anztdree.anztdroid.task.SteerNote
import com.anztdree.anztdroid.task.SteerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 */
class DeskSteerTest {
    private class Steers(private val outcome: SteerState) {
        val notes = mutableListOf<SteerNote>()
        fun steer(text: String, id: String) { notes += SteerNote(id, text, outcome) }
    }

    @Test fun receivedByInboxIsAccepted() {
        val run = Steers(SteerState.Received)
        assertTrue(steerLocally("顺便看明天", run::steer) { run.notes })
        assertEquals("顺便看明天", run.notes.single().text)
    }

    @Test fun deferredToNextIsAccepted() {
        val run = Steers(SteerState.Next)
        assertTrue(steerLocally("顺便看明天", run::steer) { run.notes })
    }

    @Test fun cancelledBecauseStoppedIsRefused() {
        val run = Steers(SteerState.Cancelled)
        assertFalse(steerLocally("顺便看明天", run::steer) { run.notes })
    }

    @Test fun missingNoteIsRefused() {
        assertFalse(steerLocally("顺便看明天", { _, _ -> }) { emptyList() })
    }
}
