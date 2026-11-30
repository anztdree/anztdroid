package com.anztdree.anztdroid

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.anztdree.anztdroid.AnztdroidApp
import com.anztdree.anztdroid.calls.CallStandbyRecoveryJob
import com.anztdree.anztdroid.cap.sandbox.RuntimePreparer
import com.anztdree.anztdroid.mcp.McpService
import com.anztdree.anztdroid.sandbox.SandboxService
import com.anztdree.anztdroid.settings.ChatGptSignInService
import com.anztdree.anztdroid.settings.FeatureFlags
import com.anztdree.anztdroid.task.TaskService
import com.anztdree.anztdroid.task.TriggerRuntime
import com.anztdree.anztdroid.wechat.WechatService

/**
 */
object AnztdroidQuit {
    private val handler = Handler(Looper.getMainLooper())
    private var exit: Runnable? = null

    /**
     */
    fun quit(context: Context) {
        val app = context.applicationContext as AnztdroidApp
        FeatureFlags.get(app).setQuitRequested(true)
        runCatching { app.capsule.stopNow() }
        runCatching { TriggerRuntime.suspendAlarms(app) }
        CallStandbyRecoveryJob.reconcile(app, authorized = false)
        runCatching { RuntimePreparer.stop(app) }
        runCatching { app.wechat.stop() }
        runCatching { if (FeatureFlags.get(app).proactive()) app.proactive.pause() }
        runCatching { app.mcp.stopServer() }
        runCatching { app.chatGptSignIn.cancel() }
        runCatching { app.stopService(Intent(app, TaskService::class.java)) }
        runCatching { app.stopService(Intent(app, McpService::class.java)) }
        runCatching { app.stopService(Intent(app, WechatService::class.java)) }
        runCatching { app.stopService(Intent(app, SandboxService::class.java)) }
        runCatching { app.stopService(Intent(app, ChatGptSignInService::class.java)) }
        (context as? Activity)?.finishAndRemoveTask()
        runCatching { app.getSystemService(NotificationManager::class.java)?.cancelAll() }
        scheduleExit(app)
    }

    /**
     */
    fun resume(context: Context) {
        exit?.let(handler::removeCallbacks)
        exit = null
        val app = context.applicationContext as AnztdroidApp
        val flags = FeatureFlags.get(app)
        if (!flags.quitRequested()) return
        flags.setQuitRequested(false)
        app.capsule.resume()
        app.resumeAfterQuit()
    }

    private fun scheduleExit(app: AnztdroidApp) {
        exit?.let(handler::removeCallbacks)
        val r = Runnable {
            exit = null
            app.getSystemService(NotificationManager::class.java)?.cancelAll()
            Process.killProcess(Process.myPid())
        }
        exit = r
        handler.postDelayed(r, EXIT_DELAY_MS)
    }

    private const val EXIT_DELAY_MS = 800L
}
