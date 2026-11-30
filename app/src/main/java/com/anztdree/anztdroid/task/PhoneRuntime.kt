package com.anztdree.anztdroid.task

import android.content.pm.ApplicationInfo
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.webkit.MimeTypeMap
import com.anztdree.anztdroid.cap.phone.a11y.AndroidScreen
import com.anztdree.anztdroid.cap.phone.a11y.AppCopyReader
import com.anztdree.anztdroid.cap.phone.a11y.ScreenAccessibility
import com.anztdree.anztdroid.cap.phone.display.AgentDisplay
import com.anztdree.anztdroid.cap.phone.display.LazyAgentDisplay
import com.anztdree.anztdroid.cap.phone.display.PipInput
import com.anztdree.anztdroid.cap.phone.shell.AppAudioKey
import com.anztdree.anztdroid.cap.sandbox.AndroidSandbox
import com.anztdree.anztdroid.cap.sandbox.SandboxDirs
import com.anztdree.anztdroid.cap.sandbox.WorkspaceKey
import com.anztdree.anztdroid.core.agent.RunProgress
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.core.cap.sandbox.SandboxStatus
import com.anztdree.anztdroid.core.workspace.SandboxPaths
import com.anztdree.anztdroid.media.AudioShareExporter
import com.anztdree.anztdroid.media.ShareableFile
import com.anztdree.anztdroid.settings.FeatureFlags
import com.anztdree.anztdroid.shell.IAnztdroidShell
import com.anztdree.anztdroid.takeover.Takeover
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class PhoneSide(
    val shell: IAnztdroidShell, val a11y: ScreenAccessibility, val screen: AndroidScreen,
    val display: LazyAgentDisplay, val audio: AppMuter,
)

/**
 */
internal class PipInputImpl(
    private val shell: IAnztdroidShell,
    private val display: AgentDisplay,
) : PipInput {
    override suspend fun tap(fx: Float, fy: Float) {
        withContext(Dispatchers.IO) {
            runCatching { shell.injectTap(display.displayId, (fx * display.width).toInt(), (fy * display.height).toInt()) }
        }
    }

    override suspend fun swipe(points: List<Pair<Float, Float>>, durationMs: Long) {
        if (points.size < 2) {
            if (points.size == 1) tap(points[0].first, points[0].second)
            return
        }
        withContext(Dispatchers.IO) {
            val n = points.size
            runCatching {
                shell.injectStroke(
                    display.displayId,
                    IntArray(n) { (points[it].first * display.width).toInt() },
                    IntArray(n) { (points[it].second * display.height).toInt() },
                    LongArray(n) { durationMs * it / (n - 1) },
                )
            }
        }
    }

    override suspend fun back() {
        withContext(Dispatchers.IO) {
            runCatching { shell.injectKey(display.displayId, KeyEvent.KEYCODE_BACK) }
        }
    }
}

/**
 */
internal class PhoneRuntime(
    private val service: TaskService,
    private val conversationId: String,
    private val scope: CoroutineScope,
    private val state: TaskRunState,
    private val publish: (TaskState) -> Unit,
    private val phone: () -> PhoneSide?,
    private val takeover: () -> Takeover?,
    private val gate: () -> TaskGate?,
    private val handoverRef: () -> Takeover?,
    private val sideScope: () -> CoroutineScope?,
    private val sandbox: () -> AndroidSandbox,
    private val setMuteFailedFor: (String?) -> Unit,
    private val workspaceKey: () -> WorkspaceKey = { WorkspaceKey.Conversation(conversationId) },
) {
    fun togglePipSound() {
        scope.launch(Dispatchers.IO) {
            val restored = pipSoundRestored()
            val targetPkg = phone()?.screen?.target?.value?.packageName
            val handed = takeover()?.handedOverPackage
            Log.i(TAG, "togglePipSound restored=$restored target=$targetPkg handed=$handed unmuted=${phone()?.audio?.userUnmuted?.value}")
            if (restored) mutePipSound(takeover()) {
                val p = phone() ?: return@mutePipSound
                val target = p.screen.target.value ?: return@mutePipSound
                if (!p.audio.muteAgain(target.packageName, copyUser(target.userId))) {
                    Log.w(TAG, "could not mute again ${target.packageName} from pip")
                }
            } else restorePipSound(takeover()) {
                val p = phone() ?: return@restorePipSound
                val target = p.screen.target.value ?: return@restorePipSound
                if (!p.audio.unmute(target.packageName, copyUser(target.userId))) {
                    Log.w(TAG, "could not restore sound of ${target.packageName} from pip")
                }
            }
        }
    }

    fun pipSoundRestored(): Boolean {
        val p = phone() ?: return false
        val target = p.screen.target.value
        val pkg = takeover()?.handedOverPackage ?: target?.packageName ?: return false
        val user = target?.takeIf { it.packageName == pkg }?.let { copyUser(it.userId) }
        return AppAudioKey.of(pkg, user) in p.audio.userUnmuted.value
    }

    internal suspend fun shareWorkspaceAudio(path: String): ShareableFile? = withContext(Dispatchers.IO) {
        val trimmed = path.trim()
        val prefix = SandboxPaths.WORKSPACE + "/"
        if (!trimmed.startsWith(prefix)) return@withContext null
        val rel = trimmed.removePrefix(prefix)
        if (rel.isEmpty() || rel.split('/').any { it.isEmpty() || it == "." || it == ".." }) return@withContext null
        val dirs = SandboxDirs(service)
        val bytes = dirs.tree.shared {
            dirs.gate.openRead(dirs.workspace(workspaceKey()), rel).use { g ->
                if (g.size > 20L * 1024 * 1024) null else g.read(0, g.size.toInt())
            }
        } ?: return@withContext null
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(trimmed.substringAfterLast('.', "").lowercase())
            ?.takeIf { it.startsWith("audio/") } ?: "audio/wav"
        AudioShareExporter(service).save(bytes, mime, trimmed.substringAfterLast('/'))
    }

    /**
     */
    fun appMuter(shell: IAnztdroidShell, audio: AudioMute): AppMuter {
        val pm = service.packageManager
        val own = service.packageName
        fun system(pkg: String) = runCatching {
            pm.getApplicationInfo(pkg, 0).flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.getOrElse { runCatching { shell.isSystemPackage(pkg) }.getOrDefault(false) }
        return AppMuter(
            audio,
            enabled = { FeatureFlags.get(service).muteTarget() },
            mutable = { pkg -> pkg != own && (runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() != null || !system(pkg)) },
            onMainScreen = { pkg, user -> runCatching { shell.visibleOnMainScreen(pkg, user ?: AppCopyReader.myUser) }.getOrDefault(true) },
            failed = { pkg ->
                setMuteFailedFor(pkg)
                publish(state._state.value)
            },
        )
    }

    fun copyUser(userId: Int): Int? = userId.takeIf { it >= 0 && it != AppCopyReader.myUser }

    /**
     */
    suspend fun awaitUserPick(screen: AndroidScreen, gate: TaskGate, setWaiting: (TaskState?) -> Unit) {
        val pick = screen.userPick.value ?: return
        setWaiting(TaskState.Held(TaskGate.userStep(TaskGate.pickCopy(pick.app))))
        val r = screen.awaitUserPick() as? AndroidScreen.PickResult.NeedsUser ?: return
        gate.pauseForUser(TaskGate.finishCopy(r.app), setWaiting)
        screen.afterUserStep(r)
    }

    /**
     */
    fun watchTarget(p: PhoneSide, states: DeviceStateWatcher) {
        val side = sideScope() ?: return
        side.launch(Dispatchers.IO) {
            p.screen.foregroundApps().collect { t ->
                if (handoverRef()?.handedOver != true) p.audio.opened(t.packageName, copyUser(t.userId))
                delay(FOREGROUND_GAP_MS)
            }
        }
        side.launch(Dispatchers.IO) {
            val stage = takeover()?.stage ?: MutableStateFlow(Takeover.Stage.None)
            combine(p.screen.target, p.audio.userUnmuted, stage) { _, _, _ -> }.collect {
                state._pipSoundOn.value = pipSoundRestored()
            }
        }
        side.launch(Dispatchers.IO) {
            p.screen.target.filterNotNull().collectLatest { t ->
                state._appShown.value = true
                if (handoverRef()?.handedOver != true) p.audio.opened(t.packageName, copyUser(t.userId))
                val displayId = p.display.current?.displayId
                if (t.taskId >= 0 && displayId != null) {
                    states.taskMovedAway(displayId, t.taskId).collect {
                        if (handoverRef()?.handedOver == true) return@collect
                        gate()?.onTaskMovedAway()
                        publish(state._state.value)
                    }
                }
            }
        }
    }

    /**
     */
    fun userOnPage() {
        if (state._state.value !is TaskState.Running) return
        val g = gate() ?: return
        g.onUserOnPage()
        publish(state._state.value)
    }

    fun mainWindowTitle(a11y: ScreenAccessibility, packageName: String): String? = runCatching {
        a11y.windowsOn(Display.DEFAULT_DISPLAY).firstNotNullOfOrNull { w ->
            w.title?.toString()?.takeIf { it.isNotBlank() && w.root?.packageName?.toString() == packageName }
        }
    }.getOrNull()

    fun sandboxNote(text: String) {
        val s = state._state.value as? TaskState.Running ?: return
        publish(s.copy(note = text))
    }

    fun sandboxOnline() = (sandbox().status() as? SandboxStatus.Ready)?.network == true

    /**
     */
    suspend fun <T> waitingForApp(app: String, wait: suspend () -> T): T {
        val before = state._state.value as? TaskState.Running ?: return wait()
        val waiting = before.copy(progress = RunProgress.WaitingForApp(app))
        publish(waiting)
        try {
            return wait()
        } finally {
            if (state._state.value == waiting) publish(before)
        }
    }

    @Suppress("DEPRECATION")
    fun mainScreenMetrics(): DisplayMetrics = DisplayMetrics().also {
        service.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(it)
    }

    private companion object {
        const val TAG = "AnztdroidTask"
        const val FOREGROUND_GAP_MS = 300L
    }
}
