package com.anztdree.anztdroid.task

import android.os.IBinder
import android.util.DisplayMetrics
import com.anztdree.anztdroid.browser.PageLoans
import com.anztdree.anztdroid.cap.phone.a11y.LazyPhoneScreen
import com.anztdree.anztdroid.cap.web.WebStack
import com.anztdree.anztdroid.cap.web.WebTab
import com.anztdree.anztdroid.core.device.access.AppAccessDenied
import com.anztdree.anztdroid.core.agent.SpeedFlags
import com.anztdree.anztdroid.core.cap.phone.AppPacePlan
import com.anztdree.anztdroid.core.model.decision.DecisionModel
import com.anztdree.anztdroid.core.learn.knowledge.GuideCatalog
import com.anztdree.anztdroid.core.learn.knowledge.KnowledgeStore
import com.anztdree.anztdroid.core.learn.memory.MemoryStore
import com.anztdree.anztdroid.core.learn.memory.ProfileEntry
import com.anztdree.anztdroid.core.learn.memory.TaskMemoryStore
import com.anztdree.anztdroid.core.learn.memory.UserUtterances
import com.anztdree.anztdroid.core.model.ChatModel
import com.anztdree.anztdroid.core.run.record.RunSink
import com.anztdree.anztdroid.core.run.ResourceScope
import com.anztdree.anztdroid.core.run.trace.RunTrace
import com.anztdree.anztdroid.core.model.usage.RunUsageTally
import com.anztdree.anztdroid.core.model.usage.DeepSeekRunCost
import com.anztdree.anztdroid.core.run.RunSpec
import com.anztdree.anztdroid.core.tool.ToolDispatcher
import com.anztdree.anztdroid.core.screen.user.UserScreenSource
import com.anztdree.anztdroid.record.DetailedTraces
import com.anztdree.anztdroid.record.RunHandle
import com.anztdree.anztdroid.record.RunStore
import com.anztdree.anztdroid.settings.RunApproval
import com.anztdree.anztdroid.settings.MemorySwitches
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/**
 */
internal class RunAssembly(
    val traces: DetailedTraces,
    val tokenBudget: Long?,
    showCost: Boolean,
    val approvalControl: com.anztdree.anztdroid.settings.ApprovalControl,
    val side: CoroutineScope,
) {
    val resources = ResourceScope()
    val traceTicket = traces.ticket()
    val tally = RunUsageTally(tokenBudget, if (showCost) DeepSeekRunCost() else null)
    var connection: com.anztdree.anztdroid.cap.phone.shell.ShellBinding? = null
    var smsLogin: com.anztdree.anztdroid.cap.phone.sms.AndroidSmsLogin? = null
    var watcher: DeviceStateWatcher? = null
    var mute: AudioMute? = null
    var afterTask: com.anztdree.anztdroid.core.screen.uistate.AfterTaskMarks? = null
    var shellDeath: IBinder.DeathRecipient? = null
    var shellBinder: IBinder? = null
    var record: RunHandle? = null
    var runStore: RunStore? = null
    var webStack: WebStack? = null
    var dispatcher: ToolDispatcher? = null
    var mcpEvents: AutoCloseable? = null
    var liveFeed: AutoCloseable? = null
    var approval: RunApproval? = null
    var accessGuard: com.anztdree.anztdroid.core.screen.uistate.AppAccessScreenPort? = null
    var smsPrivacy: com.anztdree.anztdroid.core.cap.phone.sms.SmsPrivateScreen? = null

    suspend fun previewAllowed(): Boolean {
        if (smsPrivacy?.imagesPrivate == true) return false
        val guard = accessGuard ?: return false
        return try {
            guard.checkAppAccess()
            true
        } catch (e: CancellationException) { throw e }
        catch (_: AppAccessDenied) { false }
    }
}

internal class RunModels(
    val model: ChatModel,
    val pageLoan: PageLoans.Loan<WebTab>?,
    val light: ChatModel?,
    val decision: DecisionModel?,
    val routedLight: ChatModel?,
    val vision: ChatModel?,
    val visionFallbacks: List<ChatModel>,
    val lightFallbacks: List<ChatModel>,
    val mainFallbacks: List<ChatModel>,
    val mainProviderIds: List<String?>,
    val knowledge: KnowledgeStore,
    val skills: GuideCatalog,
)

internal class RunPhone(
    val appAccess: com.anztdree.anztdroid.settings.AppAccessStore,
    val metrics: DisplayMetrics,
    val pace: AppPacePlan,
    val shellUp: MutableStateFlow<Boolean>,
    val states: DeviceStateWatcher,
    val phoneScreen: LazyPhoneScreen,
    val accessedPhone: com.anztdree.anztdroid.core.screen.uistate.AppAccessScreenPort,
    val privatePhone: com.anztdree.anztdroid.core.cap.phone.sms.SmsPrivateScreen,
)

internal class RunRecord(val sink: RunSink, val trace: RunTrace?)

internal class RunMemory(
    val apps: List<Pair<String, String>>,
    val speed: SpeedFlags,
    val switches: MemorySwitches,
    val memory: MemoryStore?,
    val taskMemory: TaskMemoryStore?,
    val profileSnapshot: List<ProfileEntry>,
    val utterances: UserUtterances,
    val catalog: GuideCatalog,
)

internal class RunPrompt(val userScreens: UserScreenSource, val basePrompt: String, val personaLabel: String?, val runSpec: RunSpec)

internal class RunTools(val runApproval: RunApproval, val promptHook: com.anztdree.anztdroid.plugin.PluginPromptHook, val tools: ToolDispatcher)
