package com.anztdree.anztdroid.core.assembly

import com.anztdree.anztdroid.core.agent.CoreSections
import com.anztdree.anztdroid.core.agent.DO_STEPS_TOOL
import com.anztdree.anztdroid.core.cap.phone.AppPacing
import com.anztdree.anztdroid.core.cap.phone.AppTempo
import com.anztdree.anztdroid.core.cap.phone.PHONE
import com.anztdree.anztdroid.core.cap.phone.PhoneCapability
import com.anztdree.anztdroid.core.cap.root.RootCapability
import com.anztdree.anztdroid.core.cap.root.RootGroup
import com.anztdree.anztdroid.core.cap.root.RootPort
import com.anztdree.anztdroid.core.cap.sandbox.SandboxCapability
import com.anztdree.anztdroid.core.cap.sandbox.SANDBOX
import com.anztdree.anztdroid.core.cap.sandbox.SANDBOX_BUDGET_MS
import com.anztdree.anztdroid.core.cap.sandbox.SandboxGroup
import com.anztdree.anztdroid.core.cap.sandbox.SandboxPort
import com.anztdree.anztdroid.core.cap.sandbox.FolderFileImporter
import com.anztdree.anztdroid.core.cap.devicefiles.DEVICE_FILES
import com.anztdree.anztdroid.core.cap.devicefiles.DeviceFilesCapability
import com.anztdree.anztdroid.core.cap.devicefiles.DeviceFilesGroup
import com.anztdree.anztdroid.core.cap.web.WEB
import com.anztdree.anztdroid.core.cap.web.WebCapability
import com.anztdree.anztdroid.core.cap.web.WebGroup
import com.anztdree.anztdroid.core.cap.web.WebPort
import com.anztdree.anztdroid.core.screen.uistate.IdleScroll
import com.anztdree.anztdroid.core.cap.web.PagePacing
import com.anztdree.anztdroid.core.screen.uistate.PlacePace
import com.anztdree.anztdroid.core.cap.mcp.McpConnection
import com.anztdree.anztdroid.core.tool.PluginCapability
import com.anztdree.anztdroid.core.tool.PluginScriptTool
import com.anztdree.anztdroid.core.tool.PluginToolSpec
import com.anztdree.anztdroid.core.tool.ScriptRunner
import com.anztdree.anztdroid.core.general.GeneralGroup
import com.anztdree.anztdroid.core.learn.knowledge.GuideCatalog
import com.anztdree.anztdroid.core.learn.memory.MemoryStore
import com.anztdree.anztdroid.core.run.record.RunRecords
import com.anztdree.anztdroid.core.learn.memory.ProfileStore
import com.anztdree.anztdroid.core.learn.memory.UserUtterances
import com.anztdree.anztdroid.core.learn.skills.PersonalSkills
import com.anztdree.anztdroid.core.screen.uistate.ScreenPort
import com.anztdree.anztdroid.core.tool.AgentTool
import com.anztdree.anztdroid.core.tool.LegacyNames
import com.anztdree.anztdroid.core.tool.ToolConfig
import com.anztdree.anztdroid.core.tool.ToolDispatcher
import com.anztdree.anztdroid.core.tool.ToolIndex
import com.anztdree.anztdroid.core.screen.vision.ImageOps
import com.anztdree.anztdroid.core.screen.vision.VisionService
import com.anztdree.anztdroid.core.workspace.WorkspacePathCheck
import com.anztdree.anztdroid.core.run.RunId
import com.anztdree.anztdroid.core.run.RunSpec
import com.anztdree.anztdroid.core.run.Attendance
import com.anztdree.anztdroid.core.run.RunOrigin
import com.anztdree.anztdroid.core.trigger.Scheduled
import com.anztdree.anztdroid.core.trigger.TriggerDefinition
import com.anztdree.anztdroid.core.trigger.ScheduleAdmin
import com.anztdree.anztdroid.core.run.ChildRunHost
import com.anztdree.anztdroid.core.screen.user.UserScreenSource
import java.io.File

private val helperFileTools = DeviceFilesGroup.withSearchAndCopy(searchAndCopyTools(DEVICE_FILES))

/**
 */
fun toolDispatcher(
    screen: ScreenPort,
    visionEnabled: Boolean = false,
    skills: GuideCatalog? = null,
    recordFrames: Boolean = false,
    vision: VisionService? = null,
    web: WebPort? = null,
    workspacePath: ((String) -> WorkspacePathCheck)? = null,
    webPacing: () -> PagePacing = { PagePacing.Off },
    webPlacePace: (String) -> PlacePace = { host -> PlacePace.of(skills?.sitePace(host)) },
    webIdleScroll: () -> IdleScroll? = { null },
    appPacing: () -> AppPacing = { AppPacing.Off },
    appTempo: (String) -> AppTempo = { pkg -> AppTempo.of(skills?.appPace(pkg)) },
    appCapped: (String) -> Boolean = { pkg -> PlacePace.of(skills?.appPace(pkg)) == PlacePace.CAREFUL },
    appIdleScroll: () -> IdleScroll? = { null },
    stableRefs: Boolean = false,
    inlineScreen: Boolean = false,
    adaptiveVision: Boolean = false,
    deepLinks: Boolean = false,
    memory: MemoryStore? = null,
    profile: ProfileStore? = null,
    utterances: UserUtterances? = null,
    conversationId: String? = null,
    sandbox: SandboxPort? = null,
    workspace: () -> String = { "default" },
    onSandboxCommand: (String) -> Unit = {},
    onSandboxProgress: (String) -> Unit = {},
    onSandboxPreparing: () -> Unit = {},
    onSandboxScript: ((String) -> Unit)? = null,
    sandboxBudgetMs: Long = SANDBOX_BUDGET_MS,
    imageOps: ImageOps? = vision?.ops,
    runSpec: RunSpec = RunSpec(RunId("legacy"), "legacy", "legacy"),
    mcpServers: List<McpConnection> = emptyList(),
    scheduleTrigger: ((TriggerDefinition) -> Scheduled)? = null,
    scheduleAdmin: ScheduleAdmin? = null,
    childHost: ChildRunHost? = null,
    userScreens: UserScreenSource? = null,
    personalSkills: PersonalSkills? = null,
    selfConfig: com.anztdree.anztdroid.core.self.SelfConfig? = null,
    runRecords: RunRecords? = null,
    audio: com.anztdree.anztdroid.core.cap.audio.AudioPort? = null,
    audioSaveEnabled: Boolean = false,
    audioAskBeforeSave: Boolean = true,
    audioSpeakTool: Boolean = false,
    video: com.anztdree.anztdroid.core.cap.video.VideoPort? = null,
    videoGeneration: com.anztdree.anztdroid.core.cap.video.VideoGenerationPort? = null,
    videoMaxPerTask: Int = 1,
    videoDurationSec: Int = 5,
    videoAspect: String = "16:9",
    videoResolution: String = "720p",
    transcribe: com.anztdree.anztdroid.core.cap.transcribe.TranscribePort? = null,
    transcribeProvider: (() -> com.anztdree.anztdroid.core.cap.transcribe.TranscribePort?)? = null,
    image: com.anztdree.anztdroid.core.cap.image.ImagePort? = null,
    imageSaveEnabled: Boolean = false,
    imageAskBeforeSave: Boolean = true,
    imageMaxPerTask: Int = 8,
    root: RootPort? = null,
    webSearch: com.anztdree.anztdroid.core.search.WebSearch? = null,
    self: com.anztdree.anztdroid.core.self.SelfPort? = null,
    selfOperate: com.anztdree.anztdroid.core.self.SelfPort? = null,
    phoneCalls: com.anztdree.anztdroid.core.calls.PhoneCallPort? = null,
    phoneData: com.anztdree.anztdroid.core.cap.phonedata.PhoneDataPort? = null,
    smsLogin: com.anztdree.anztdroid.core.cap.phone.sms.SmsLoginPort? = null,
    taskMemory: com.anztdree.anztdroid.core.learn.memory.TaskMemoryStore? = null,
    notices: com.anztdree.anztdroid.core.proactive.NoticeSource? = null,
    deviceFiles: com.anztdree.anztdroid.core.cap.devicefiles.DeviceFilesPort? = null,
    wechatOwner: com.anztdree.anztdroid.core.cap.wechat.WechatOwnerPort? = null,
    pluginTools: List<PluginToolSpec> = emptyList(),
    pluginScriptRunner: ScriptRunner? = null,
    pluginArgsDir: File = File(System.getProperty("java.io.tmpdir"), "mika-plugin-args"),
    /** Streams a document from a system-granted folder to this task's workspace. */
    folderFileImporter: FolderFileImporter? = null,
): ToolDispatcher {
    val attendedUi = runSpec.provenance.origin == RunOrigin.Ui && runSpec.provenance.attendance != Attendance.Unattended
    val helper = deviceFiles?.takeIf { attendedUi && (runSpec.capabilities == null || DEVICE_FILES in runSpec.capabilities) }
    val screenshotStore = sandbox?.takeIf {
        it.status() !is com.anztdree.anztdroid.core.cap.sandbox.SandboxStatus.Unsupported &&
            !runSpec.readOnly && runSpec.provenance.origin != com.anztdree.anztdroid.core.run.RunOrigin.Child &&
            (runSpec.capabilities == null || "sandbox" in runSpec.capabilities)
    }?.let { com.anztdree.anztdroid.core.cap.sandbox.WorkspaceScreenshots(it, workspace) }
    val config = ToolConfig(visionEnabled, skills, recordFrames, vision, inlineScreen, adaptiveVision, memory, profile, utterances, conversationId,
        imageOps, scheduleTrigger, scheduleAdmin, runSpec, childHost, userScreens, personalSkills, selfConfig, runRecords, webSearch, self, selfOperate,
        screenshotStore?.let { store -> { path, png -> store.save(path, png) } }, taskMemory = taskMemory, notices = notices)
    val providers: List<CapabilityProvider> = listOf(
        object : CapabilityProvider {
            override val id = PHONE
            override fun open(spec: RunSpec) = PhoneCapability(screen, deepLinks, appPacing(), appTempo, appCapped, appIdleScroll(), smsLogin)
        },
        object : CapabilityProvider {
            override val id = WEB
            override fun open(spec: RunSpec) = WebCapability(web, workspacePath, webPacing(), webPlacePace, webIdleScroll())
        },
        object : CapabilityProvider {
            override val id = SANDBOX
            override fun open(spec: RunSpec) = SandboxCapability(sandbox, workspace, visionEnabled,
                onSandboxCommand, onSandboxProgress, onSandboxPreparing, onSandboxScript,
                folderAccess = attendedUi && !spec.readOnly,
                folderFileImporter = folderFileImporter,
                // When both sources are available, the helper group already registers the shared tools.
                folderTools = if (helper == null) searchAndCopyTools(SANDBOX) else emptyList(),
                budgetMs = sandboxBudgetMs)
        },
        object : CapabilityProvider {
            override val id = com.anztdree.anztdroid.core.cap.wechat.WechatOwnerCapability.WECHAT_OWNER
            override fun open(spec: RunSpec) =
                wechatOwner?.let { com.anztdree.anztdroid.core.cap.wechat.WechatOwnerCapability(it) }
        },
    ) + listOfNotNull(video?.let { port ->
        object : CapabilityProvider {
            override val id = com.anztdree.anztdroid.core.cap.video.VIDEO
            override fun open(spec: RunSpec) = com.anztdree.anztdroid.core.cap.video.VideoCapability(port, videoGeneration, videoMaxPerTask, videoDurationSec, videoAspect, videoResolution)
        }
    }) + listOfNotNull(if (transcribe != null || transcribeProvider != null) {
        object : CapabilityProvider {
            override val id = com.anztdree.anztdroid.core.cap.transcribe.TRANSCRIBE
            override fun open(spec: RunSpec) = com.anztdree.anztdroid.core.cap.transcribe.TranscribeCapability(transcribe, transcribeProvider)
        }
    } else null) + listOfNotNull(audio?.let { port ->
        object : CapabilityProvider {
            override val id = com.anztdree.anztdroid.core.cap.audio.AUDIO
            override fun open(spec: RunSpec) = com.anztdree.anztdroid.core.cap.audio.AudioCapability(port, audioSaveEnabled, audioAskBeforeSave, audioSpeakTool)
        }
    }) + listOfNotNull(image?.let { port ->
        object : CapabilityProvider {
            override val id = com.anztdree.anztdroid.core.cap.image.IMAGE
            override fun open(spec: RunSpec) = com.anztdree.anztdroid.core.cap.image.ImageCapability(
                port, imageSaveEnabled, imageAskBeforeSave, imageMaxPerTask,
            )
        }
    }) + listOfNotNull(root?.let { port ->
        object : CapabilityProvider {
            override val id = RootCapability.KEY.name
            override fun open(spec: RunSpec) = RootCapability(port)
        }
    }, phoneCalls?.let { port ->
        object : CapabilityProvider {
            override val id = "calls"
            override fun open(spec: RunSpec) = com.anztdree.anztdroid.core.calls.PhoneCallsCapability(port, spec.threadId, spec.preauthorizedCallNumber)
        }
    }, phoneData?.let { port ->
        object : CapabilityProvider {
            override val id = com.anztdree.anztdroid.core.cap.phonedata.PHONE_DATA
            override fun open(spec: RunSpec) = com.anztdree.anztdroid.core.cap.phonedata.PhoneDataCapability(port)
        }
    }, helper?.let { port ->
        object : CapabilityProvider {
            override val id = DEVICE_FILES
            override fun open(spec: RunSpec) = DeviceFilesCapability(port, workspace, helperFileTools)
        }
    }, pluginScriptRunner?.takeIf { pluginTools.isNotEmpty() }?.let { runner ->
        object : CapabilityProvider {
            override val id = "plugin"
            override fun open(spec: RunSpec) = PluginCapability(pluginTools.map { PluginScriptTool(it, runner, pluginArgsDir) })
        }
    }) + mcpServers.map(::McpClientProvider)
    return RunAssembler(providers).assemble(runSpec, config, stableRefs, FORMER_PREFIX, RENAMED, RETIRED, MOVED)
}

private val FORMER_PREFIX = mapOf(PHONE to "", WEB to "browser_")
private val SCREEN_VERBS_MOVED = mapOf(
    "dump_elements" to "list_elements", "locate_on_screen" to "find_visually",
    "screen_description" to "describe", "check_screen" to "diagnose",
)

private val RENAMED = mapOf("web_wait_for" to "browser_wait") +
    SCREEN_VERBS_MOVED.flatMap { (old, now) -> listOf(PHONE, WEB).map { "${it}_$now" to old } }

/**
 */
private val MOVED: Map<String, List<String>> = mapOf(
    "find_skills" to listOf("knowledge_search", "skill_search"),
    "skill_view" to listOf("knowledge_read", "skill_read"),
    "run_script" to listOf("run_bundled_script"),
    "report_barrier" to listOf("handle_obstacle"),
    "report_failure" to listOf("end_not_done"),
    "request_input" to listOf("ask_user"),
    "user_takeover" to listOf("hand_to_user"),
    "recall_screenshot" to listOf("view_past_screens"),
) + SCREEN_VERBS_MOVED.flatMap { (old, now) -> listOf(PHONE, WEB).map { "${it}_$old" to listOf("${it}_$now") } }

private val RETIRED = mapOf(
    "finish" to "reply to the user with your answer as text, without calling any tool",
    "phone_ask_app_ai" to "read the app's own screens yourself (asking an app's built-in AI assistant is no longer available)",
)

fun legacyNames(): LegacyNames =
    LegacyNames(knownTools(), FORMER_PREFIX, RENAMED, retired = RETIRED, moved = MOVED)

fun recordedTools(): ToolIndex = legacyNames().let { legacy -> ToolIndex(allTools()) { legacy.resolve(it) } }

internal fun allTools(): List<AgentTool> =
    GeneralGroup.tools + PhoneCapability.tools() + WebGroup.tools + SandboxGroup.tools + com.anztdree.anztdroid.core.cap.audio.AudioGroup.tools + com.anztdree.anztdroid.core.cap.transcribe.TranscribeGroup.tools + com.anztdree.anztdroid.core.cap.image.ImageGroup.tools + com.anztdree.anztdroid.core.cap.video.VideoGroup.tools + RootGroup.tools + com.anztdree.anztdroid.core.calls.callAgentTools + com.anztdree.anztdroid.core.cap.phonedata.PhoneDataGroup.tools + helperFileTools + com.anztdree.anztdroid.core.cap.wechat.wechatOwnerAgentTools

fun knownTools(): ToolIndex = ToolIndex(allTools())

fun knownToolNames(): Set<String> = knownTools().names + DO_STEPS_TOOL
