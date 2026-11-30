package com.anztdree.anztdroid.frontdesk

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.chat.ConversationStore
import com.anztdree.anztdroid.core.agent.DeskTurn
import com.anztdree.anztdroid.core.agent.Turn
import com.anztdree.anztdroid.core.frontdesk.ActionKind
import com.anztdree.anztdroid.core.frontdesk.DeskEvent
import com.anztdree.anztdroid.core.frontdesk.DeskReport
import com.anztdree.anztdroid.core.frontdesk.DeskSink
import com.anztdree.anztdroid.core.frontdesk.ReportPolicy
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.i18n.trPlural
import com.anztdree.anztdroid.task.TaskService
import com.anztdree.anztdroid.ui.MarkdownModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

data class DeskNotice(val conversationId: String, val title: String, val text: String, val needsYou: Boolean)

/**
 */
class DeskNotifier(
    private val conversations: ConversationStore,
    private val notify: (DeskNotice) -> Unit,
) : DeskSink {
    override suspend fun record(conversationId: String, report: DeskReport) {
        val event = report.event
        if (event is DeskEvent.Queued) return
        val line = line(event)
        val outcome = rowText(report)
        if (outcome != null) withContext(Dispatchers.IO) {
            conversations.append(conversationId, Turn(userText = "", outcome = outcome, status = STATUS,
                runId = DeskTurn.RUN_PREFIX + UUID.randomUUID(), deskTasks = listOf(event.taskId)))
        }
        if (!ReportPolicy.notifies(event)) return
        val needsYou = event is DeskEvent.NeedsAnswer || event is DeskEvent.NeedsAction
        val text = MarkdownModel.toPlainText(line).ifBlank { line }
        notify(DeskNotice(conversationId, report.title, text, needsYou))
    }

    companion object {
        const val STATUS = DeskTurn.REPORT_STATUS
        private const val TAG = "AnztdroidDesk"

        /**
         */
        fun rowText(report: DeskReport): String? = when (val event = report.event) {
            is DeskEvent.Succeeded -> event.answer.trim().ifBlank { tr(R.string.desk_report_line, report.title, line(event)) }
            is DeskEvent.Failed, is DeskEvent.Cancelled -> tr(R.string.desk_report_line, report.title, line(event))
            else -> null
        }

        fun line(event: DeskEvent): String = when (event) {
            is DeskEvent.Started -> tr(R.string.desk_report_started)
            is DeskEvent.Queued -> trPlural(R.plurals.queue_ahead, event.position)
            is DeskEvent.Progress -> event.line
            is DeskEvent.NeedsAnswer -> tr(R.string.desk_report_needs_answer, event.prompt)
            is DeskEvent.NeedsAction -> tr(when (event.kind) {
                ActionKind.Confirm -> R.string.desk_report_needs_confirm
                ActionKind.Takeover -> R.string.desk_report_needs_takeover
                ActionKind.Prerequisite -> R.string.desk_report_needs_prerequisite
            })
            is DeskEvent.Succeeded -> tr(R.string.desk_report_succeeded, event.answer)
            is DeskEvent.Failed -> tr(R.string.desk_report_failed, event.reason)
            is DeskEvent.Cancelled -> tr(R.string.desk_report_cancelled)
        }

        fun post(context: Context, notice: DeskNotice) {
            try {
                TaskService.ensureChannels(context)
                val channel = if (notice.needsYou) TaskService.CHANNEL_ATTENTION else TaskService.CHANNEL_RESULT
                context.getSystemService(NotificationManager::class.java).notify(TaskService.nextResultId(),
                    Notification.Builder(context, channel)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle(notice.title)
                        .setContentText(notice.text)
                        .setStyle(Notification.BigTextStyle().bigText(notice.text))
                        .setContentIntent(TaskService.openApp(context, notice.conversationId))
                        .setAutoCancel(true)
                        .build())
            } catch (e: Exception) {
                Log.w(TAG, "could not post desk notice", e)
            }
        }
    }
}
