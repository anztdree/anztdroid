package com.anztdree.anztdroid.core.testing

import com.anztdree.anztdroid.core.assembly.knownTools
import com.anztdree.anztdroid.core.assembly.recordedTools
import com.anztdree.anztdroid.core.cap.sandbox.SANDBOX
import com.anztdree.anztdroid.core.cap.web.WEB
import com.anztdree.anztdroid.core.tool.ToolIndex
import com.anztdree.anztdroid.core.tool.Verb

internal val TOOLS: ToolIndex get() = knownTools()

internal val RECORDED_TOOLS: ToolIndex get() = recordedTools()

internal fun verb(name: String): Verb? = TOOLS.verb(name)

internal val BATCHABLE: List<String> get() = TOOLS.names.filter { TOOLS[it]!!.batchable }

internal val WEB_TOOLS: Set<String> get() = TOOLS.names.filter { TOOLS[it]!!.capability == WEB }.toSet()
internal val SANDBOX_TOOLS: Set<String> get() = TOOLS.names.filter { TOOLS[it]!!.capability == SANDBOX }.toSet()

internal const val WEB_SCRIPT_TOOL = "web_script"
internal const val INTERACT_TOOL = "web_interact"

internal fun answerReply(text: String) =
    com.anztdree.anztdroid.core.model.ModelReply(listOf(com.anztdree.anztdroid.core.model.Part.Text(text)), com.anztdree.anztdroid.core.model.StopReason.EndTurn, null)

internal fun assertAnswered(answer: String, end: com.anztdree.anztdroid.core.agent.TaskState) {
    val s = end as? com.anztdree.anztdroid.core.agent.TaskState.Succeeded ?: throw AssertionError("not succeeded: $end")
    org.junit.Assert.assertEquals(answer, s.answer)
    org.junit.Assert.assertTrue("$end", !s.doubtful && s.unconfirmed.isEmpty())
}
