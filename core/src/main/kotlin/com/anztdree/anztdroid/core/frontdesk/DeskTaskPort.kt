package com.anztdree.anztdroid.core.frontdesk

import com.anztdree.anztdroid.core.agent.TaskState
import kotlinx.coroutines.flow.StateFlow

interface DeskTaskPort {
    fun dispatch(words: String, note: String, parentConversation: String): DispatchOutcome

    /**
     */
    suspend fun dispatchWithFiles(parentConversation: String, prepare: suspend (child: String) -> String?): DispatchOutcome =
        DispatchOutcome.Failed("files_unsupported")

    fun state(taskId: String): StateFlow<TaskState>?

    /**
     */
    fun followedTaskOf(runKey: String): String? = null

    fun queuePosition(taskId: String): Int?

    fun steer(taskId: String, words: String): Boolean

    fun answer(taskId: String, words: String): Boolean

    fun cancel(taskId: String): Boolean
}

sealed interface DispatchOutcome {
    data class Started(val taskId: String) : DispatchOutcome
    data class Queued(val taskId: String, val position: Int) : DispatchOutcome
    data class Failed(val reason: String) : DispatchOutcome
}
