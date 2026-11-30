package com.anztdree.anztdroid.core.tool

import com.anztdree.anztdroid.core.model.Part

/**
 */
fun interface SubActions {
    suspend fun run(call: Part.ToolCall): ToolExecution
}
