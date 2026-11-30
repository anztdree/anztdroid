package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.core.agent.FailureCode
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.i18n.tr

/** Translate structured failures before publishing or saving the result. */
internal fun localizeTaskFailure(state: TaskState): TaskState {
    if (state !is TaskState.Failed) return state
    val reason = when (state.code) {
        FailureCode.ModelRateLimited -> tr(R.string.task_model_rate_limited)
        null -> return state
    }
    return state.copy(reason = reason)
}
