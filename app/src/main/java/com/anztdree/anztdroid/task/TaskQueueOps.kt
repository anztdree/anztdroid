package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.AnztdroidApp
import com.anztdree.anztdroid.i18n.tr
import android.os.Build
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.chat.ConversationStore
import com.anztdree.anztdroid.core.agent.Conversation
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.core.run.ChannelPeer
import com.anztdree.anztdroid.core.run.Channel
import com.anztdree.anztdroid.core.run.Delivery
import com.anztdree.anztdroid.core.run.SendOutcome
import com.anztdree.anztdroid.settings.FeatureFlags
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import com.anztdree.anztdroid.task.TaskService.Companion.nextResultId
import com.anztdree.anztdroid.task.TaskService.Companion.notifyDelivery
import com.anztdree.anztdroid.task.TaskService.Companion.start

internal fun TaskService.localDeliveryChannel(scheduled: Boolean) = LocalChannel { _, delivery ->
    if (delivery is Delivery.Ask) {
        center.byConversation(delivery.threadId)?.let(::refreshNotifications)
        SendOutcome.Delivered
    } else {
        val run = center.byConversation(delivery.threadId)
        val resultId = nextResultId()
        val own = delivery !is Delivery.Result ||
            ownResultNotice(delivery, run?.key, run?.state?.value ?: TaskState.Idle, (application as AnztdroidApp).deskReportsEnding)
        notifyDelivery(this, delivery, resultId, scheduled, ownResult = own)
    }
}

/**
 */
internal fun ownResultNotice(
    delivery: Delivery.Result,
    runKey: String?,
    end: TaskState,
    deskReportsEnding: (runKey: String, end: TaskState) -> Boolean,
): Boolean = delivery.restored || runKey == null || !deskReportsEnding(runKey, end)

/**
 */
internal fun TaskService.limit(): ParallelLimit =
    ParallelLimit(TaskCapacity.max(lowRam), null).also { taskState._parallelLimit.value = it }

/**
 */
internal fun TaskService.seatLimit(): ParallelLimit =
    ParallelCapability.detect(Build.VERSION.SDK_INT, lowRam, FeatureFlags.get(this).parallelMax())

internal fun TaskService.freeSlot(): Int {
    val used = center.runs().map { it.slot }.toSet()
    return generateSequence(0) { it + 1 }.first { it !in used }
}

internal fun TaskService.deferMessage(threadId: String, text: String, messageId: String) {
    if (pausedBlocks()) return
    val item = QueuedFollowUp(messageId, threadId, text, System.currentTimeMillis(), QueuedSource.Fallback)
    if (center.deferOrStart(threadId, text, messageId, QueuedSource.Fallback)) startFollowUp(item)
    else keepForeground()
}

internal fun TaskService.queueFollowUp(threadId: String, text: String, messageId: String, source: QueuedSource) {
    if (pausedBlocks()) {
        center.followUps.remove(messageId)
        finishPausedStart(com.anztdree.anztdroid.core.run.RunProvenance(), null, null, null, null, null, followUp = null)
        return
    }
    val item = QueuedFollowUp(messageId, threadId, text, System.currentTimeMillis(), source)
    if (center.deferOrStart(threadId, text, messageId, source)) {
        startFollowUp(item)
    } else {
        keepForeground()
    }
}

internal fun TaskService.drainReady(conversationId: String?) {
    if (pausedBlocks() || teachingBlocks()) return
    center.takeReady(conversationId).forEach(::startFollowUp)
}

internal fun TaskService.startFollowUp(item: QueuedFollowUp) {
    if (!center.persistFollowUp(item)) return
    runCatching {
        startNew(item.text, item.conversationId, provenance = item.provenance, followUp = item,
            channelPeer = item.channelPeer, channelMessageId = item.channelMessageId)
    }.onFailure { center.followUps.add(item) }
}

internal fun TaskService.channelFor(peer: ChannelPeer, scheduled: Boolean = false): Channel = when (peer.channelId) {
    LocalChannel.ID -> if (scheduled) scheduledLocalChannel else localChannel
    else -> checkNotNull((application as com.anztdree.anztdroid.AnztdroidApp).wechat.channelFor(peer.channelId)) {
        "unknown channel ${peer.channelId}"
    }
}

internal fun TaskService.acknowledgeChannel(peer: ChannelPeer?, messageId: String?) {
    if (peer != null && messageId != null) channelFor(peer).acknowledge(messageId)
}

/**
 */
internal fun TaskService.acceptChannel(run: TaskRun) {
    val peer = run.channelPeer ?: return
    scope.launch(start = CoroutineStart.UNDISPATCHED) {
        outbox.deliver(channelFor(peer), peer,
            Delivery.Notice("accepted:${run.key}", peer.threadId, tr(R.string.channel_task_accepted)))
    }
}

internal fun TaskService.cancelQueued(run: TaskRun) {
    run.handoffUnconsumed(cancelled = true)
    run.mcpExternalId?.let { (application as com.anztdree.anztdroid.AnztdroidApp).remoteTasks.ended(it, TaskState.Cancelled, run.steers.value, run.runId.value, run.sharedFiles.value) }
    run.workflowAttemptId?.let { attempt ->
        (application as com.anztdree.anztdroid.AnztdroidApp).workflowInterrupted(attempt)
    }
    run.triggerWindowKey?.let { key ->
        TriggerRuntime.actionFailed(this, key, Conversation.CANCELLED_OUTCOME)
    }
    run.end(TaskState.Cancelled)
    recordTurn(ConversationStore.shared(this), run, TaskState.Cancelled, null, audios = run.audios.value, videos = run.videos.value)
    run.mcpExternalId = null
    publishRuns()
    center.queued().forEachIndexed { i, q -> q.queue(i + 1) }
    drainReady(run.conversationId)
}
