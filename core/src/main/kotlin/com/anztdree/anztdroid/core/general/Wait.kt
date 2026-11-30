package com.anztdree.anztdroid.core.general

import com.anztdree.anztdroid.core.prompt.Prompts
import com.anztdree.anztdroid.core.tool.AgentTool
import com.anztdree.anztdroid.core.tool.ArgError
import com.anztdree.anztdroid.core.tool.Args
import com.anztdree.anztdroid.core.tool.Risk
import com.anztdree.anztdroid.core.tool.ToolContext
import com.anztdree.anztdroid.core.tool.ToolDef
import com.anztdree.anztdroid.core.tool.ToolExecution
import com.anztdree.anztdroid.core.tool.Verb
import com.anztdree.anztdroid.core.tool.ok
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object Wait : AgentTool {
    override val verb = Verb.Wait
    override val batchable = true
    override val label = "Tunggu"
    override val risk = Risk.Read
    override val logged = true
    override val yieldsToSteer = true
    override val def = ToolDef("wait", Prompts.tool("wait"),
        mapOf("seconds" to buildJsonObject { put("type", "number"); put("description", "0.2-10 seconds."); put("minimum", 0.2); put("maximum", 10) }),
        listOf("seconds"))

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val s = a.number("seconds")!!
        if (s < 0.2 || s > 10) throw ArgError("seconds", "must be between 0.2 and 10")
        delay((s * 1000).toLong())
        return ok { put("waitedSeconds", s) }
    }
}
