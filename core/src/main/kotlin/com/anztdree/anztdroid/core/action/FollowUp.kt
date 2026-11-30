package com.anztdree.anztdroid.core.action

import com.anztdree.anztdroid.core.safety.gate.ConfirmationRequest
import com.anztdree.anztdroid.core.safety.guard.GuardVerdict
import com.anztdree.anztdroid.core.tool.ToolExecution
import kotlinx.serialization.json.JsonObject

interface FollowUp {
    suspend fun resolve(exec: ToolExecution): ToolExecution? = exec

    suspend fun present(exec: ToolExecution, verdicts: List<GuardVerdict>): Presented = Presented(exec, exec.content)

    fun refused(content: JsonObject) {}

    /**
     */
    suspend fun approve(request: ConfirmationRequest): ToolExecution? = null

    companion object {
        val NONE = object : FollowUp {}
    }
}

data class Presented(val exec: ToolExecution, val content: JsonObject)
