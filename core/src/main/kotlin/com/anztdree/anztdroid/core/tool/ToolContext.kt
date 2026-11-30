package com.anztdree.anztdroid.core.tool

import com.anztdree.anztdroid.core.safety.gate.ConfirmationRequest
import com.anztdree.anztdroid.core.learn.knowledge.GuideCatalog
import com.anztdree.anztdroid.core.learn.memory.Change
import com.anztdree.anztdroid.core.learn.memory.MemoryStore
import com.anztdree.anztdroid.core.learn.memory.ProfileStore
import com.anztdree.anztdroid.core.learn.memory.UserUtterances
import com.anztdree.anztdroid.core.screen.vision.ImageOps
import com.anztdree.anztdroid.core.screen.vision.VisionService
import com.anztdree.anztdroid.core.screen.visual.Shots
import com.anztdree.anztdroid.core.capability.CapabilityKey
import com.anztdree.anztdroid.core.learn.knowledge.BundledScripts
import com.anztdree.anztdroid.core.trigger.Scheduled
import com.anztdree.anztdroid.core.trigger.TriggerDefinition
import com.anztdree.anztdroid.core.trigger.ScheduleAdmin
import com.anztdree.anztdroid.core.run.ChildRunHost
import com.anztdree.anztdroid.core.run.RunSpec

internal class ToolConfig(
    val visionEnabled: Boolean,
    val skills: GuideCatalog?,
    val recordFrames: Boolean,
    val vision: VisionService?,
    val inlineScreen: Boolean,
    val adaptiveVision: Boolean,
    val memory: MemoryStore?,
    val profile: ProfileStore?,
    val utterances: UserUtterances?,
    val conversationId: String?,
    val imageOps: ImageOps?,
    val scheduleTrigger: ((TriggerDefinition) -> Scheduled)? = null,
    val scheduleAdmin: ScheduleAdmin? = null,
    val runSpec: RunSpec? = null,
    val childHost: ChildRunHost? = null,
    val userScreens: com.anztdree.anztdroid.core.screen.user.UserScreenSource? = null,
    val personalSkills: com.anztdree.anztdroid.core.learn.skills.PersonalSkills? = null,
    val selfConfig: com.anztdree.anztdroid.core.self.SelfConfig? = null,
    val runRecords: com.anztdree.anztdroid.core.run.record.RunRecords? = null,
    val webSearch: com.anztdree.anztdroid.core.search.WebSearch? = null,
    val self: com.anztdree.anztdroid.core.self.SelfPort? = null,
    val selfOperate: com.anztdree.anztdroid.core.self.SelfPort? = null,
    /** Save a captured PNG in this task's workspace; screen tools do not depend on the sandbox capability. */
    val saveScreenshot: (suspend (String, ByteArray) -> String)? = null,
    val taskMemory: com.anztdree.anztdroid.core.learn.memory.TaskMemoryStore? = null,
    val notices: com.anztdree.anztdroid.core.proactive.NoticeSource? = null,
)

internal const val MAX_QUIET_MEMORY_REFUSALS = 12

/**
 */
internal class ToolContext(
    val config: ToolConfig,
    val evidence: EvidenceLog,
    val tools: ToolIndex,
    val scripts: BundledScripts?,
    val shots: Shots,
) {
    private val parts = HashMap<CapabilityKey<*>, Any>()

    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(key: CapabilityKey<T>): T? = parts[key] as T?

    operator fun <T : Any> set(key: CapabilityKey<T>, value: T) { parts[key] = value }

    var refusedPay: ConfirmationRequest? = null
    var appOpened = false
    var callId = ""
    var mcpConnector: String? = null
    var onMcpCallStarted: ((String) -> (() -> Unit))? = null
    var sub: SubActions? = null
    var ask: AskPort? = null
    var selfNotifies = 0
    var selfBrowserOps = 0
    var currentStep: Int
        get() = shots.step
        set(v) { shots.step = v }

    val allowedLinks = mutableSetOf<Pair<String, String?>>()

    val linkSites = mutableSetOf<Pair<String, String>>()

    fun linkListed(uri: String?, pkg: String?): Boolean =
        (uri to pkg) in allowedLinks || LinkPolicy.onSite(uri, pkg, linkSites)

    private val saved = mutableListOf<Change>()
    val savedChanges: List<Change> get() = synchronized(saved) { saved.toList() }
    fun noteSaved(c: Change) = synchronized(saved) { saved += c }

    @Volatile private var memoryCandidates: List<String>? = null
    fun noteMemorySearch(ids: List<String>) { memoryCandidates = ids }
    fun memorySearchCandidates(): List<String>? = memoryCandidates

    private val memoryRefusals = mutableSetOf<String>()
    /**
     */
    fun noteMemoryRefusal(key: String): Boolean =
        synchronized(memoryRefusals) { memoryRefusals.add(key) && memoryRefusals.size <= MAX_QUIET_MEMORY_REFUSALS }

    var reportsEffect = false

    var pacedWaitMs = 0L

    var idleScrolls = 0
}

internal fun capField(s: String): String = s.trim().let { if (it.length <= CONFIRM_FIELD_MAX) it else it.take(CONFIRM_FIELD_MAX - 1) + "…" }
