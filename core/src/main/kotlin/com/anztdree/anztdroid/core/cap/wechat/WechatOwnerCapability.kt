package com.anztdree.anztdroid.core.cap.wechat

import com.anztdree.anztdroid.core.capability.Capability
import com.anztdree.anztdroid.core.capability.CapabilityKey
import com.anztdree.anztdroid.core.capability.CapabilityStatus
import com.anztdree.anztdroid.core.capability.PromptEnv
import com.anztdree.anztdroid.core.prompt.Prompts
import com.anztdree.anztdroid.core.tool.AgentTool
import com.anztdree.anztdroid.core.tool.Args
import com.anztdree.anztdroid.core.tool.Risk
import com.anztdree.anztdroid.core.tool.ToolContext
import com.anztdree.anztdroid.core.tool.ToolDef
import com.anztdree.anztdroid.core.tool.ToolExecution
import com.anztdree.anztdroid.core.tool.Verb
import com.anztdree.anztdroid.core.tool.str
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

fun interface WechatOwnerPort {
    suspend fun send(text: String): WechatOwnerResult
}

/**
 */
data class WechatOwnerResult(val status: Status, val message: String? = null) {
    enum class Status { Delivered, Uncertain, Failed, Unavailable }
}

private class GatePattern(val verb: Regex, val target: Regex, val negation: Regex)

private val GATE_PATTERNS = listOf(
    GatePattern(
        verb = Regex("发送|发到|发给|推送|推给|推到|转发|传给|发"),
        target = Regex("我的?微信"),
        negation = Regex("不|别|无需"),
    ),
    GatePattern(
        verb = Regex("\\b(?:kirim|kirimkan|teruskan|push)\\b", RegexOption.IGNORE_CASE),
        target = Regex("\\bwechat (saya|ku)\\b|\\bwechatku\\b", RegexOption.IGNORE_CASE),
        negation = Regex("\\b(?:jangan|tidak usah|tidak perlu|tanpa)\\b", RegexOption.IGNORE_CASE),
    ),
    GatePattern(
        verb = Regex("\\b(?:send|deliver|forward|push)\\b", RegexOption.IGNORE_CASE),
        target = Regex("\\bmy wechat\\b", RegexOption.IGNORE_CASE),
        negation = Regex("\\b(?:don't|do not|never)\\b", RegexOption.IGNORE_CASE),
    ),
)

/**
 */
fun explicitWechatOwnerRequest(goal: String): Boolean = GATE_PATTERNS.any { p ->
    val verb = p.verb.find(goal) ?: return@any false
    if (!p.target.containsMatchIn(goal)) return@any false
    p.negation.find(goal)?.let { it.range.first < verb.range.first } != true
}

/**
 */
internal class WechatOwnerCapability(private val port: WechatOwnerPort?) : Capability {
    override val id: String = WECHAT_OWNER

    override fun status(): CapabilityStatus =
        if (port != null) CapabilityStatus.Available else CapabilityStatus.Unavailable("owner push channel not bound")

    override fun tools(): List<AgentTool> = if (port == null) emptyList() else wechatOwnerAgentTools

    override fun sections(env: PromptEnv): List<String> =
        if (port != null && env.isOpen(id) && SEND_OWNER in env.offered) listOf(SECTION) else emptyList()

    override fun onTaskStart(ctx: ToolContext) {
        port?.let { ctx[KEY] = it }
    }

    companion object {
        const val WECHAT_OWNER = "wechat_owner"
        const val SEND_OWNER = "wechat_send_owner"
        const val TEXT_MAX = 4000
        val KEY = CapabilityKey<WechatOwnerPort>(WECHAT_OWNER)

        private const val SECTION = "WeChat owner push: the user explicitly asked for this task's result to be sent to their bound WeChat chat. " +
            "Call wechat_send_owner once, when the task is done, with only the final result and any honest uncertainty. " +
            "A delivered status means the channel accepted the text, not that the owner has read it. " +
            "If delivery fails or is uncertain, report exactly that and never resend on your own. " +
            "Never use the WeChat app or a browser chat as a substitute for this tool."
    }
}

internal val wechatOwnerAgentTools: List<AgentTool> = listOf(WechatSendOwner())

private class WechatSendOwner : AgentTool {
    override val capability = WechatOwnerCapability.WECHAT_OWNER
    override val verb = Verb.WechatSendOwner
    override val risk = Risk.Write
    override val offScreen = true
    override val logged = true
    override val def = ToolDef(
        WechatOwnerCapability.SEND_OWNER,
        Prompts.tool(WechatOwnerCapability.SEND_OWNER),
        mapOf("text" to str("Final result text to deliver to the owner's bound WeChat chat.")),
        listOf("text"),
    )

    override fun available(ctx: ToolContext) = ctx[WechatOwnerCapability.KEY] != null

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val port = ctx[WechatOwnerCapability.KEY]
            ?: return ToolExecution(buildJsonObject {
                put("ok", false)
                put("error", "wechat_owner_unavailable")
                put("status", WechatOwnerResult.Status.Unavailable.name.lowercase())
            })
        val text = a.str("text", min = 1, max = WechatOwnerCapability.TEXT_MAX)!!
        val result = port.send(text)
        return ToolExecution(buildJsonObject {
            put("ok", result.status == WechatOwnerResult.Status.Delivered)
            put("status", result.status.name.lowercase())
            result.message?.let { put("text", it) }
        })
    }
}
