package com.anztdree.anztdroid.core.agent

import com.anztdree.anztdroid.core.model.Capabilities
import com.anztdree.anztdroid.core.model.ChatModel
import com.anztdree.anztdroid.core.model.Message
import com.anztdree.anztdroid.core.model.ModelError
import com.anztdree.anztdroid.core.model.ModelReply
import com.anztdree.anztdroid.core.model.Part
import com.anztdree.anztdroid.core.model.StreamingChatModel
import com.anztdree.anztdroid.core.model.ToolSpec
import kotlinx.coroutines.CancellationException

/**
 *
 */
class FallbackChatModel(
    private val models: List<ChatModel>,
) : StreamingChatModel {
    init {
        require(models.isNotEmpty()) { "FallbackChatModel requires at least one model" }
    }

    override val capabilities: Capabilities
        get() = models.first().capabilities

    override val name: String
        get() = models.first().name

    override suspend fun complete(system: String, messages: List<Message>, tools: List<ToolSpec>): ModelReply =
        attempt(system, messages, tools, onText = null)

    override suspend fun completeStreaming(
        system: String,
        messages: List<Message>,
        tools: List<ToolSpec>,
        onText: (String) -> Unit,
    ): ModelReply = attempt(system, messages, tools, onText)

    private suspend fun attempt(system: String, messages: List<Message>, tools: List<ToolSpec>, onText: ((String) -> Unit)?): ModelReply {
        var last: Throwable? = null
        for ((index, model) in models.withIndex()) {
            val view = if (index == 0) messages else stripForeignPrivate(messages)
            try {
                return if (onText != null && model is StreamingChatModel) {
                    model.completeStreaming(system, view, tools, onText)
                } else {
                    model.complete(system, view, tools).also { r ->
                        if (onText != null) {
                            r.parts.filterIsInstance<Part.Text>().joinToString("") { it.text }
                                .takeIf { it.isNotEmpty() }?.let(onText)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
                onText?.invoke("")
                if (index == models.lastIndex || !canFailover(e)) throw e
            }
        }
        throw last ?: IllegalStateException("FallbackChatModel has no models")
    }

    private fun canFailover(e: Throwable): Boolean =
        FailoverPolicy.canFailover(e) ||
            e is ModelError.GroupExhausted ||
            e is ModelError.GroupUnavailable
}
