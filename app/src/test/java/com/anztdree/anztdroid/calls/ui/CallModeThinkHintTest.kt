package com.anztdree.anztdroid.calls.ui

import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.voice.model.ThinkModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallModeThinkHintTest {
    @Test
    fun choosingTheLightModelSaysItFallsBackToTheMainModel() {
        assertEquals(R.string.call_mode_think_light_note, thinkFallbackHint(ThinkModel.Light))
    }

    @Test
    fun theMainModelNeedsNoHint() {
        assertNull(thinkFallbackHint(ThinkModel.Main))
    }
}
