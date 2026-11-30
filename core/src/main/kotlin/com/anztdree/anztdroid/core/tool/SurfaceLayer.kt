package com.anztdree.anztdroid.core.tool

import kotlinx.serialization.json.JsonObject

/**
 */
internal interface SurfaceLayer {
    val current: String

    fun enter(id: String?)

    fun leave(succeeded: Boolean)

    fun surfaceOf(tool: AgentTool?): String?

    fun misaimed(tool: AgentTool, args: JsonObject, tools: ToolIndex): ToolExecution?

    fun skip()

    /**
     */
    suspend fun around(tool: AgentTool, args: JsonObject, inlineScreen: Boolean, body: suspend (reportsEffect: Boolean) -> ToolExecution): ToolExecution

    var captureTargets: Boolean

    fun portRecord(tool: AgentTool?, args: JsonObject): JsonObject

    fun setVisible(ids: Set<String>)

    suspend fun settle(timeoutMs: Long)

    suspend fun visibleText(): List<String>

    /**
     */
    suspend fun waitUntil(until: Until, clock: () -> Long, interrupted: () -> Boolean): UntilOutcome

    suspend fun imageNow(): Pair<ByteArray, Int>?

    suspend fun viewNow(): ToolDispatcher.Glance?

    suspend fun mode(): String?
}
