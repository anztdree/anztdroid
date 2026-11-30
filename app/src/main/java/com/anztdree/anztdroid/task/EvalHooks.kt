package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.core.safety.gate.ConfirmationRequest
import com.anztdree.anztdroid.core.cap.phone.OperatingPace

/**
 */
class EvalHooks {
    @Volatile var autoAnswer: ((prompt: String, options: List<String>?) -> String?)? = null

    @Volatile var onTakeover: String = "cancel"

    @Volatile var maxSteps: Int? = null

    /**
     */
    @Volatile var autoDecideConfirmation: ((ConfirmationRequest) -> Boolean)? = null

    @Volatile var autoApproveSkillDrafts: Boolean = false

    @Volatile var learnSkills: Boolean? = null

    @Volatile var rememberMemory: Boolean? = null

    @Volatile var operatingPace: OperatingPace? = null

    fun reset() {
        operatingPace = null
        autoApproveSkillDrafts = false
        learnSkills = null
        rememberMemory = null
        autoAnswer = null
        onTakeover = "cancel"
        maxSteps = null
        autoDecideConfirmation = null
    }

    internal fun answerFor(state: TaskState): String? {
        val s = state as? TaskState.WaitingInput ?: return null
        return autoAnswer?.invoke(s.prompt, s.options)?.trim()?.takeIf { it.isNotEmpty() }
    }

    internal fun decisionFor(state: TaskState): Boolean? {
        val s = state as? TaskState.WaitingConfirmation ?: return null
        return autoDecideConfirmation?.invoke(s.request)
    }
}
