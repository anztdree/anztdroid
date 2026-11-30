package com.anztdree.anztdroid.chat

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.anztdree.anztdroid.AnztdroidApp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.core.screen.user.CapturedScreen
import com.anztdree.anztdroid.core.screen.user.UserScreenMessage
import com.anztdree.anztdroid.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 */
object UserScreenSend {
    private const val TAG = "AnztdroidUserScreenSend"

    fun send(
        context: Context,
        scope: CoroutineScope,
        shot: CapturedScreen,
        words: String,
        conversationId: () -> String,
        onExpired: () -> Unit,
        submit: (text: String, conversationId: String) -> Unit,
    ) {
        val app = context.applicationContext as AnztdroidApp
        val access = app.appAccess.current()
        if (shot.sourcePackages.isEmpty() || shot.sourcePackages.any { !access.canShare(it) }) {
            expired(context, onExpired)
            return
        }
        val id = conversationId()
        scope.launch {
            val saved = runCatching { app.userScreens.save(id, shot) }
                .onFailure { Log.w(TAG, "could not save the screen", it) }.getOrNull() ?: return@launch
            val latest = app.appAccess.current()
            if (shot.sourcePackages.any { !latest.canShare(it) }) {
                expired(context, onExpired)
                return@launch
            }
            submit(UserScreenMessage.compose(saved.id, words), id)
        }
    }

    private fun expired(context: Context, onExpired: () -> Unit) {
        onExpired()
        Toast.makeText(context, tr(R.string.appaccess_share_expired), Toast.LENGTH_SHORT).show()
    }
}
