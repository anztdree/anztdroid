package com.anztdree.anztdroid.proactive

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.anztdree.anztdroid.AnztdroidApp

/**
 */
class NoticeListenerService : NotificationListenerService() {
    private val runtime get() = (application as AnztdroidApp).proactive

    override fun onListenerConnected() {
        runtime.onConnected(this)
    }

    override fun onListenerDisconnected() {
        runtime.onDisconnected(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        sbn?.let(runtime::onPosted)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        if (sbn != null && reason in SEEN_REASONS) runtime.onSeen(sbn.key, reason)
    }

    fun unbindQuietly(): Boolean = runCatching { requestUnbind() }.isSuccess

    /**
     */
    fun activeOrNull(): Array<StatusBarNotification>? = runCatching { activeNotifications }.getOrNull()

    fun importanceOf(key: String): Int? = runCatching {
        val ranking = Ranking()
        if (currentRanking.getRanking(key, ranking)) ranking.importance else null
    }.getOrNull()

    companion object {
        val SEEN_REASONS = setOf(REASON_CLICK, REASON_CANCEL, REASON_CANCEL_ALL)
    }
}
