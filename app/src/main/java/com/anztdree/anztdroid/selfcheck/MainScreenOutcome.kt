package com.anztdree.anztdroid.selfcheck

import com.anztdree.anztdroid.core.selfcheck.Advice
import com.anztdree.anztdroid.core.selfcheck.CheckOutcome

/**
 */
internal object MainScreenOutcome {
    fun of(changed: List<String>, focusShared: Boolean, who: String): CheckOutcome {
        if (changed.isEmpty()) return CheckOutcome.pass("top task unchanged ($who stayed on top)")
        val detail = "top task changed during: ${changed.joinToString()}"
        return if (focusShared) CheckOutcome.partial("$detail (virtual display has no own focus)", Advice.FocusShared)
        else CheckOutcome.fail(detail, Advice.MainScreenChanged)
    }
}
