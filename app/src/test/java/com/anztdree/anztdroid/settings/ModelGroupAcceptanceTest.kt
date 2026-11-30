package com.anztdree.anztdroid.settings

import com.anztdree.anztdroid.core.agent.GroupPool
import com.anztdree.anztdroid.core.model.Capabilities
import com.anztdree.anztdroid.core.model.ChatModel
import com.anztdree.anztdroid.core.model.GroupMember
import com.anztdree.anztdroid.core.model.ListedModel
import com.anztdree.anztdroid.core.model.Message
import com.anztdree.anztdroid.core.model.ModelError
import com.anztdree.anztdroid.core.model.ModelGroup
import com.anztdree.anztdroid.core.model.ModelReply
import com.anztdree.anztdroid.core.model.ModelRole
import com.anztdree.anztdroid.core.model.ModelSession
import com.anztdree.anztdroid.core.model.Part
import com.anztdree.anztdroid.core.model.StopReason
import com.anztdree.anztdroid.core.model.ToolSpec
import com.anztdree.anztdroid.core.model.Usage
import com.anztdree.anztdroid.core.model.usage.UsagePurpose
import com.anztdree.anztdroid.core.model.usage.UsageSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import javax.crypto.KeyGenerator

/**
 */
class ModelGroupAcceptanceTest {
    @get:Rule val tmp = TemporaryFolder()
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private val seen = mutableListOf<Pair<UsageSource, Usage?>>()
    private val calls = mutableMapOf<String, Int>()

    private fun store() = ProviderStore(tmp.root, AesGcmKeyCipher { key }, usage = { src, u -> seen += src to u }, userAgent = "anztdroid/test") { cfg, _, _, _ ->
        ScriptedModel(cfg.model, cfg.capabilities) {
            val n = (calls[cfg.model] ?: 0) + 1
            calls[cfg.model] = n
            if (cfg.model == "m1") throw ModelError.Auth()
            ModelReply(listOf(Part.Text("from $n")), StopReason.EndTurn, Usage(10, 5))
        }
    }

    private fun caps() = Capabilities(toolCalls = true, vision = false, contextTokens = 100_000, reasoning = false)

    private fun ProviderStore.twoProviderGroup(): Pair<Provider, Provider> {
        val a = connect("A", ProviderConfig.Kind.OpenAiCompat, "https://a.test/v1", "ka", listOf(ListedModel("m1")))
        val b = connect("B", ProviderConfig.Kind.OpenAiCompat, "https://b.test/v1", "kb", listOf(ListedModel("m2")))
        val a1 = ensureConfig(a.id, "m1", caps())!!
        val b1 = ensureConfig(b.id, "m2", caps())!!
        assertTrue(saveGroup(ModelGroup("g", "主力兜底", members = listOf(GroupMember(a1, 0), GroupMember(b1, 1)))))
        assertTrue(choose(ModelRole.Main, RoleChoice.Group("g")))
        return a to b
    }

    @Test
    fun failedPrimaryFailsOverThenSticksAndCoolsDown() = runTest {
        val s = store()
        val (a, b) = s.twoProviderGroup()

        val pool = s.modelFor(ModelRole.Main, ModelSession.of("conv")) as GroupPool
        val first = pool.complete("s", listOf(userMessage("hi")), emptyList())
        assertEquals(listOf(Part.Text("from 1")), first.parts)

        assertEquals(
            listOf(
                UsageSource(a.id, "A", "m1", UsagePurpose.Main) to null,
                UsageSource(b.id, "B", "m2", UsagePurpose.Main) to Usage(10, 5),
            ),
            seen,
        )
        assertEquals(1, calls["m1"])
        assertEquals(1, calls["m2"])

        val second = pool.complete("s", listOf(userMessage("again")), emptyList())
        assertEquals(listOf(Part.Text("from 2")), second.parts)
        assertEquals(1, calls["m1"])
        assertEquals(2, calls["m2"])

        val fresh = s.modelFor(ModelRole.Main, ModelSession.of("conv")) as GroupPool
        fresh.complete("s", listOf(userMessage("third")), emptyList())
        assertEquals(1, calls["m1"])
        assertEquals(3, calls["m2"])
        assertEquals("B · m2", fresh.ordered(com.anztdree.anztdroid.core.model.ModelNeed()).first().label)
    }

    private class ScriptedModel(
        override val name: String,
        override val capabilities: Capabilities,
        private val reply: () -> ModelReply,
    ) : ChatModel {
        override suspend fun complete(system: String, messages: List<Message>, tools: List<ToolSpec>): ModelReply = reply()
    }
}

private fun userMessage(text: String): Message =
    Message(com.anztdree.anztdroid.core.model.Role.User, listOf(Part.Text(text)), com.anztdree.anztdroid.core.model.Author.User)
