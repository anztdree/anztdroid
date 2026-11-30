package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.i18n.tr

internal fun seatWaitCopy(title: String?): String =
    if (title.isNullOrBlank()) tr(R.string.task_waiting_seat_other) else tr(R.string.task_waiting_seat, title)

internal fun TaskState.jumpTarget(own: String): String = (this as? TaskState.Held)?.reason?.ref ?: own
