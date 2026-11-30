package com.anztdree.anztdroid.core.proactive

import com.anztdree.anztdroid.core.general.NOTICES_READ
import com.anztdree.anztdroid.core.learn.memory.TaskMemory
import com.anztdree.anztdroid.core.learn.memory.TaskMemoryRecorder
import com.anztdree.anztdroid.core.run.record.RunEvent

/**
 *
 */
object NoticeRuns {
    fun readNotices(events: List<RunEvent>, noticeTurnInContext: Boolean): Boolean =
        noticeTurnInContext || events.any { it is RunEvent.Activity && it.label == NOTICES_READ }

    /**
     */
    fun summary(task: TaskMemory, events: List<RunEvent>, noticeTurnInContext: Boolean): TaskMemory =
        if (readNotices(events, noticeTurnInContext)) task.copy(conclusion = TaskMemoryRecorder.outcome(events)) else task
}
