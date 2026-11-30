package com.anztdree.anztdroid.core.self

import com.anztdree.anztdroid.core.prompt.Prompts
import com.anztdree.anztdroid.core.tool.AgentTool
import com.anztdree.anztdroid.core.tool.Args
import com.anztdree.anztdroid.core.tool.Concurrency
import com.anztdree.anztdroid.core.tool.Risk
import com.anztdree.anztdroid.core.tool.ToolContext
import com.anztdree.anztdroid.core.tool.ToolDef
import com.anztdree.anztdroid.core.tool.ToolExecution
import com.anztdree.anztdroid.core.tool.Verb
import com.anztdree.anztdroid.core.tool.fail
import com.anztdree.anztdroid.core.tool.ok
import com.anztdree.anztdroid.core.tool.str
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 *
 *
 */
interface SelfConfig {
    fun options(): List<Option>

    fun set(key: String, value: String): String?

    data class Option(val key: String, val label: String, val value: String, val choices: List<String> = emptyList())
}

const val SETTINGS_LIST = "settings_list"
const val SETTINGS_SET = "settings_set"

private fun port(ctx: ToolContext): SelfConfig =
    ctx.config.selfConfig ?: error("settings tools are only offered when the user allows it")

internal object SettingsList : AgentTool {
    override val verb = Verb.SettingsList
    override val label = "Lihat pengaturan"
    override val risk = Risk.Read
    override val concurrency = Concurrency.ParallelSafe

    override fun available(ctx: ToolContext) = ctx.config.selfConfig != null

    override val def = ToolDef(SETTINGS_LIST, Prompts.tool(SETTINGS_LIST), emptyMap(), emptyList())

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution = ok {
        putJsonArray("settings") {
            port(ctx).options().forEach { o ->
                addJsonObject {
                    put("key", o.key); put("label", o.label); put("value", o.value)
                    if (o.choices.isNotEmpty()) putJsonArray("choices") { o.choices.forEach { add(it) } }
                }
            }
        }
    }
}

internal object SettingsSet : AgentTool {
    override val verb = Verb.SettingsSet
    override val label = "Ubah pengaturan"
    override val risk = Risk.Write
    override val offScreen = true

    override fun available(ctx: ToolContext) = ctx.config.selfConfig != null

    override val def = ToolDef(SETTINGS_SET, Prompts.tool(SETTINGS_SET), mapOf(
        "key" to str("The setting key from settings_list."),
        "value" to str("The new value, one of that setting's choices."),
    ), listOf("key", "value"))

    override suspend fun execute(a: Args, ctx: ToolContext): ToolExecution {
        val key = a.str("key") ?: return fail("missing_key", "Give the setting key from settings_list.")
        val value = a.str("value") ?: return fail("missing_value", "Give the new value.")
        val problem = port(ctx).set(key, value)
        if (problem != null) return fail("bad_value", problem)
        return ok {
            put("key", key)
            put("value", port(ctx).options().firstOrNull { it.key == key }?.value ?: value)
        }
    }
}
