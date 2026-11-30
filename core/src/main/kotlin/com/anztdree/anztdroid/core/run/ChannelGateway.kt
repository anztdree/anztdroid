package com.anztdree.anztdroid.core.run

import com.anztdree.anztdroid.core.action.ConfirmChoice

/**
 */
class ChannelGateway(
    private val owners: OwnerIdentity,
    private val activeAsk: (String) -> Delivery.Ask?,
    private val route: Route,
    private val paused: PauseFlag = PauseFlag.Never,
) {
    interface Route {
        suspend fun newTask(peer: ChannelPeer, messageId: String, text: String)
        suspend fun paused(peer: ChannelPeer, messageId: String)
        suspend fun answer(threadId: String, askId: String, text: String): Boolean
        suspend fun confirm(threadId: String, askId: String, choice: ConfirmChoice): Boolean
        suspend fun stop(runId: RunId)
        suspend fun cancelAsk(threadId: String)
        /**
         */
        suspend fun stopThread(peer: ChannelPeer, messageId: String, text: String) = newTask(peer, messageId, text)
    }

    fun start(channel: Channel): AutoCloseable = channel.start(ChannelInputSink { input ->
        if (input.peer.channelId != channel.id || !owners.isOwner(input.peer)) return@ChannelInputSink
        when (input) {
            is ChannelInput.Stop -> route.stop(input.runId)
            is ChannelInput.Text -> {
                if (paused.paused()) {
                    channel.acknowledge(input.messageId)
                    try { route.paused(input.peer, input.messageId) }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { }
                    return@ChannelInputSink
                }
                if (input.replyToAskId == null && ChannelCommands.isStop(input.text)) {
                    route.stopThread(input.peer, input.messageId, input.text)
                    channel.acknowledge(input.messageId)
                    return@ChannelInputSink
                }
                val ask = activeAsk(input.peer.threadId)
                if (input.replyToAskId != null && ask?.askId == input.replyToAskId && ask.kind == Delivery.Ask.Kind.Input) {
                    if (route.answer(input.peer.threadId, ask.askId, input.text)) channel.acknowledge(input.messageId)
                } else if (input.replyToAskId != null && input.requireMatchingAsk) {
                    channel.acknowledge(input.messageId)
                } else {
                    if (ask != null) route.cancelAsk(input.peer.threadId)
                    route.newTask(input.peer, input.messageId, input.text)
                }
            }
            is ChannelInput.Confirm -> {
                if (paused.paused()) return@ChannelInputSink
                val ask = activeAsk(input.peer.threadId)
                if (ask?.askId == input.askId && ask.kind == Delivery.Ask.Kind.Confirm && channel.confirms) {
                    route.confirm(input.peer.threadId, ask.askId, input.choice)
                }
            }
        }
    })
}
