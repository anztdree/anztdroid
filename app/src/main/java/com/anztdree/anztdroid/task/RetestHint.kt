package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.core.agent.FailKind
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.settings.Provider

/**
 */
internal object RetestHint {
    fun apply(end: TaskState, untested: Provider?, hint: (String) -> String): TaskState =
        if (end is TaskState.Failed && end.kind == FailKind.Model && untested != null) {
            end.copy(reason = end.reason + "\n" + hint(untested.name))
        } else end
}
