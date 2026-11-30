package com.anztdree.anztdroid.proactive

import com.anztdree.anztdroid.core.device.access.AppAccessState
import com.anztdree.anztdroid.core.proactive.NoticeDecision
import com.anztdree.anztdroid.core.proactive.NoticeFilter
import com.anztdree.anztdroid.core.proactive.NoticeInbox
import com.anztdree.anztdroid.core.proactive.NoticeRecord

/**
 */
data class AppGate(val known: Boolean, val blocked: Set<String>) {
    companion object {
        fun of(state: AppAccessState) = AppGate(state.available, state.blocked)
    }
}

internal object BlockedApps {
    fun readable(pkg: String, allowed: Set<String>, gate: AppGate): Boolean =
        gate.known && NoticeFilter.decidePackage(pkg, allowed, gate.blocked) == NoticeDecision.Keep

    fun admits(r: NoticeRecord, allowed: Set<String>, gate: AppGate): Boolean =
        gate.known && NoticeFilter.decide(r, allowed, gate.blocked) == NoticeDecision.Keep

    /**
     */
    fun learnEligible(pkg: String, allowed: Set<String>, optOut: Set<String>, blocked: Set<String>): Boolean =
        pkg in allowed && pkg !in optOut && pkg !in blocked && !NoticeFilter.isSelf(pkg)

    /**
     */
    fun purge(blocked: Set<String>, inbox: NoticeInbox, triage: TriageRunner, learn: LearnRunner) {
        inbox.removePackages { it !in blocked }
        triage.dropApps { it !in blocked }
        learn.forgetApps(blocked)
    }

    /**
     */
    fun accessChanged(gate: AppGate, inbox: NoticeInbox, triage: TriageRunner, learn: LearnRunner) {
        if (gate.known) purge(gate.blocked, inbox, triage, learn) else learn.poke()
        triage.poke()
    }
}
