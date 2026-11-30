package com.anztdree.anztdroid.core.safety.guard

import com.anztdree.anztdroid.core.model.Part
import kotlinx.serialization.json.JsonObject

interface OffScreenGuard {
    val stop: GuardVerdict?

    fun exhausted(tool: String): JsonObject?

    fun capTimeout(call: Part.ToolCall, args: JsonObject): Part.ToolCall

    fun result(tool: String, args: JsonObject, content: JsonObject): List<GuardVerdict>
}
