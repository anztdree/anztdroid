package com.anztdree.anztdroid.core.action

import com.anztdree.anztdroid.core.safety.gate.ConfirmationRequest
import com.anztdree.anztdroid.core.run.Attendance
import com.anztdree.anztdroid.core.run.RunOrigin
import com.anztdree.anztdroid.core.run.RunProvenance

/**
 */
enum class ActionRisk { Read, Change, External, Irreversible, Unknown;

    val outward: Boolean get() = this == External || this == Irreversible || this == Unknown
}

/**
 */
data class Risk(val level: ActionRisk, val payment: Boolean = false, val ask: ConfirmationRequest? = null)

enum class ConfirmChoice { Once, Deny;

    val approved: Boolean get() = this != Deny
}

fun interface ApprovalSettings {
    fun autonomous(): Boolean

    companion object {
        val ASK = ApprovalSettings { false }
    }
}

sealed interface Approval {
    data object Allow : Approval
    data object Ask : Approval
    data object Deny : Approval
}

/**
 */
object ApprovalPolicy {
    fun decide(risk: Risk, run: RunProvenance = RunProvenance()): Approval = when {
        (run.attendance == Attendance.Unattended || run.origin != RunOrigin.Ui) &&
            (risk.payment || risk.ask != null || risk.level == ActionRisk.Irreversible) -> Approval.Deny
        !risk.payment && risk.ask == null -> Approval.Allow
        else -> Approval.Ask
    }
}
