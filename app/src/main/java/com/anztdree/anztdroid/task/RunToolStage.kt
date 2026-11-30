package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.core.screen.uistate.IdleScroll
import com.anztdree.anztdroid.core.cap.web.PagePacing
import com.anztdree.anztdroid.core.screen.uistate.PlacePace
import kotlin.random.Random
import com.anztdree.anztdroid.core.action.OutwardPacing
import com.anztdree.anztdroid.settings.ui.StatusCopy
import com.anztdree.anztdroid.cap.sandbox.GrantedFolderFiles
import com.anztdree.anztdroid.cap.sandbox.SandboxDirs
import com.anztdree.anztdroid.cap.phone.setup.RootShell
import com.anztdree.anztdroid.cap.root.RootCommands
import com.anztdree.anztdroid.AnztdroidApp
import com.anztdree.anztdroid.core.agent.AgentLoop
import com.anztdree.anztdroid.core.run.record.RunEvent
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.core.run.RunOrigin
import com.anztdree.anztdroid.core.run.Attendance
import com.anztdree.anztdroid.core.cap.sandbox.FolderFileImporter
import com.anztdree.anztdroid.core.cap.wechat.explicitWechatOwnerRequest
import com.anztdree.anztdroid.wechat.AndroidWechatOwnerPort
import com.anztdree.anztdroid.core.run.ChildAgentRunner
import com.anztdree.anztdroid.core.screen.vision.VisionService
import com.anztdree.anztdroid.record.RunStore
import com.anztdree.anztdroid.settings.FeatureFlags
import com.anztdree.anztdroid.media.BitmapImageOps
import com.anztdree.anztdroid.cap.web.LazyWebPort
import com.anztdree.anztdroid.cap.web.WebStack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import com.anztdree.anztdroid.core.assembly.toolDispatcher
import com.anztdree.anztdroid.core.cap.web.WEB

internal suspend fun TaskRun.assembleTools(a: RunAssembly, m: RunModels, ph: RunPhone, mem: RunMemory, rec: RunRecord, pr: RunPrompt, web: LazyWebPort?): RunTools {
    var smsLogin by a::smsLogin
    var webStack by a::webStack
    var dispatcher by a::dispatcher
    var approval by a::approval
    val resources = a.resources
    val approvalControl = a.approvalControl
    val side = a.side
    val model = m.model
    val vision = m.vision
    val visionFallbacks = m.visionFallbacks
    val appAccess = ph.appAccess
    val metrics = ph.metrics
    val pace = ph.pace
    val accessedPhone = ph.accessedPhone
    val privatePhone = ph.privatePhone
    val speed = mem.speed
    val memory = mem.memory
    val taskMemory = mem.taskMemory
    val utterances = mem.utterances
    val catalog = mem.catalog
    val sink = rec.sink
    val userScreens = pr.userScreens
    val basePrompt = pr.basePrompt
    val personaLabel = pr.personaLabel
    val runSpec = pr.runSpec
    if (!conditionCheck) {
        mcpConnections = (service.application as AnztdroidApp).mcpServers.connectionsFor(
            resources,
            com.anztdree.anztdroid.mcp.ConversationMcpResultStore(SandboxDirs(service), workspaceKey),
            workspaceKey.wire,
        )
        mcpConnections?.failures?.takeIf { it.isNotEmpty() }?.let { failures ->
            val store = (service.application as AnztdroidApp).mcpServers
            val names = store.servers.value.associate { it.id to it.name }
            (runState._state.value as? TaskState.Running)?.let {
                publish(it.copy(note = tr(R.string.mcp_servers_run_failed, failures.joinToString(", ") { f -> names[f.first] ?: f.first })))
            }
        }
    }
    val runApproval = approvalControl.start(alwaysAsk = provenance.origin == RunOrigin.Mcp || noticeTainted).also { approval = it }
    val pluginRunner = com.anztdree.anztdroid.plugin.PluginScriptRunner(
        envProvider = { com.anztdree.anztdroid.settings.EnvVarStore.get(service).all() })
    val pluginTools = (service.application as AnztdroidApp).plugins.toolSpecs()
    val promptHook = com.anztdree.anztdroid.plugin.PluginPromptHook(
        (service.application as AnztdroidApp).plugins, pluginRunner, { model.name },
        { com.anztdree.anztdroid.settings.EnvVarStore.get(service).all() })
    val sandboxBudgetMs = FeatureFlags.get(service).sandboxBudgetMinutes() * 60_000L
    val childRunner = if (provenance.origin == RunOrigin.Ui && web != null) ChildAgentRunner(
        create = { childSpec, childResources ->
            val childWeb = if (childSpec.parallelChild) {
                WebStack.childPort(service, childSpec.id.value, metrics.widthPixels, metrics.heightPixels,
                    metrics.densityDpi, childResources)
            } else web
            val childTools = toolDispatcher(privatePhone, model.capabilities.vision,
                web = childWeb, webPacing = { PagePacing.human() }, webPlacePace = { PlacePace.of(catalog.sitePace(it)) },
                webIdleScroll = { IdleScroll(Random.Default) },
                appPacing = { pace.appPacing() }, appTempo = { pace.of(it).tempo }, appCapped = { pace.capped(it) }, appIdleScroll = { IdleScroll(Random.Default) },
                sandbox = sandbox, workspace = { workspaceKey.wire }, runSpec = childSpec,
                conversationId = conversationId, inlineScreen = speed.inlineScreen,
                sandboxBudgetMs = sandboxBudgetMs,
                adaptiveVision = speed.adaptiveVision)
            childTools.manualControl = manualControl
            AgentLoop(model, childTools, basePrompt, maxSteps = childSpec.stepBudget ?: AgentLoop.UNLIMITED_STEPS,
                confirmations = runApproval.gate(), approvals = runApproval, autonomous = runApproval.startedAutonomous,
                promptTransform = { promptHook.transform(it) },
                reviewFinalAnswer = false, flags = speed, outwardPacing = OutwardPacing.human(), personaLabel = personaLabel)
        },
        store = (service.application as AnztdroidApp).childRuns,
        ownerAlive = { job?.isActive == true },
    ).also { children = it } else null
    val selfPort = if (provenance.origin == RunOrigin.Ui && !conditionCheck) {
        (service.application as? AnztdroidApp)?.let { app -> com.anztdree.anztdroid.self.AndroidSelfPort(app, conversationId, key) }
    } else null
    val deviceImports = if (provenance.origin == RunOrigin.Ui &&
        provenance.attendance != Attendance.Unattended && !runSpec.readOnly) {
        DeviceWorkspaceImports(SandboxDirs(service), sandbox::freeBytes, DeviceImportStore.get(service),
            resolveWorkspace = { workspaceKey }, conversationIdFor = { conversationId },
            limits = { FeatureFlags.get(service).attachmentLimits() }) // Ambil setiap saat saat mengimpor, gunakan sistem yang sama dengan lampiran obrolan
    } else null
    val folders = sandbox.folderFiles as? GrantedFolderFiles
    val tools = toolDispatcher(privatePhone, model.capabilities.vision, catalog, recordFrames = true,
        vision = vision?.let {
            VisionService(it, BitmapImageOps, fallbacks = visionFallbacks, onModelSwitch = { from, to, _ ->
                sink.event(RunEvent.State(System.currentTimeMillis(), "vision_fallback", "${from.name} -> ${to.name}"))
            })
        },
        smsLogin = if (provenance.origin == RunOrigin.Ui && !conditionCheck && !runSpec.readOnly) {
            com.anztdree.anztdroid.cap.phone.sms.AndroidSmsLogin(service, phoneServices.smsLogin, appAccess,
                accessedPhone, privatePhone) { phone?.screen }.also { smsLogin = it }
        } else null,
        phoneData = (service.application as AnztdroidApp).phoneData.takeIf { !conditionCheck },
        phoneCalls = (service.application as AnztdroidApp).callPort.takeIf {
            !conditionCheck && (service.application as AnztdroidApp).calls.settings.state.value.enabled
        },
        selfConfig = if (FeatureFlags.get(service).selfConfig()) {
            com.anztdree.anztdroid.settings.SelfConfigImpl(FeatureFlags.get(service))
        } else null,
        stableRefs = speed.inlineScreen, inlineScreen = speed.inlineScreen,
        adaptiveVision = speed.adaptiveVision,
        deepLinks = speed.deepLinks, memory = memory, profile = if (memory != null) memoryRuntime.profile() else null,
        taskMemory = taskMemory,
        utterances = utterances, conversationId = conversationId,
        web = web,
        webPacing = { PagePacing.human() },
        webIdleScroll = { IdleScroll(Random.Default) },
        appPacing = { pace.appPacing() },
        appTempo = { pace.of(it).tempo },
        appCapped = { pace.capped(it) },
        appIdleScroll = { IdleScroll(Random.Default) },
        workspacePath = web?.let { { p: String -> sandbox.uploadCheck(workspaceKey, p) } },
        sandbox = sandbox, workspace = { workspaceKey.wire },
        sandboxBudgetMs = sandboxBudgetMs,
        deviceFiles = if (deviceImports != null && FeatureFlags.get(service).deviceFiles()) {
            AndroidDeviceFiles(phoneServices.hub, com.anztdree.anztdroid.settings.DeviceDirectoryStore.get(service), deviceImports)
        } else null,
        folderFileImporter = if (deviceImports != null && folders != null) {
            FolderFileImporter { path, workspace -> deviceImports.fromFolder(path, workspace, folders::openForImport) }
        } else null,
        audio = audioPort,
        image = imagePort,
        imageSaveEnabled = imageSettings.state.value.saveEnabled,
        imageAskBeforeSave = imageSettings.state.value.askBeforeSave,
        imageMaxPerTask = imageSettings.state.value.maxPerTask,
        video = videoPort,
        videoGeneration = videoGenerationPort,
        videoMaxPerTask = videoSettings.state.value.maxPerTask,
        videoDurationSec = videoSettings.state.value.durationSec,
        videoAspect = videoSettings.state.value.aspect,
        videoResolution = videoSettings.state.value.resolution,
        transcribeProvider = ::transcribePort,
        audioSaveEnabled = audioSettings.state.value.saveEnabled,
        audioAskBeforeSave = audioSettings.state.value.askBeforeSave,
        audioSpeakTool = audioSettings.state.value.speakTool,
        onSandboxCommand = { phoneRuntime.sandboxNote(StatusCopy.sandboxCommand(it, phoneRuntime.sandboxOnline())) },
        onSandboxProgress = { phoneRuntime.sandboxNote(StatusCopy.sandboxProgress(it, phoneRuntime.sandboxOnline())) },
        onSandboxPreparing = { phoneRuntime.sandboxNote(StatusCopy.RUNTIME_PREPARING) },
        onSandboxScript = { phoneRuntime.sandboxNote(StatusCopy.sandboxScript(phoneRuntime.sandboxOnline())) },
        imageOps = BitmapImageOps, runSpec = runSpec,
        userScreens = userScreens,
        scheduleTrigger = if (provenance.origin == RunOrigin.Ui) { trigger -> TriggerRuntime.schedule(service, trigger) } else null,
        scheduleAdmin = if (provenance.origin == RunOrigin.Ui) LocalScheduleAdmin(service) else null,
        childHost = childRunner,
        personalSkills = memoryRuntime.skills(),
        runRecords = RunStore(service).reader(),
        notices = if (provenance.origin == RunOrigin.Ui && !conditionCheck && FeatureFlags.get(service).proactive()) {
            (service.application as AnztdroidApp).proactive.noticeSource()
        } else null,
        wechatOwner = if (provenance.origin == RunOrigin.Ui && !conditionCheck && explicitWechatOwnerRequest(goal)) {
            AndroidWechatOwnerPort(service.application as AnztdroidApp, key)
        } else null,
        mcpServers = mcpEndpoints(),
        webSearch = com.anztdree.anztdroid.settings.WebSearchSettings.get(service).service(),
        root = phoneServices.shellManager.root.takeIf { !conditionCheck && it.commandsAllowed() }
            ?.let { r -> RootCommands(RootShell::su, r::commandsAllowed) { a -> if (a == null) r.suGone() else r.commandsDenied(a) } },
        self = selfPort,
        selfOperate = selfPort?.takeIf { FeatureFlags.get(service).selfOperate() },
        pluginTools = pluginTools, pluginScriptRunner = pluginRunner,
        pluginArgsDir = java.io.File(service.cacheDir, "plugin-args"))
    dispatcher = tools
    tools.manualControl = manualControl
    manualTargetNow = target@{
        if (stopPressed || job?.isActive != true || takeover?.handedOver == true) return@target null
        val frame = runState._frames.value ?: return@target null
        if (dispatcher?.surface == WEB) {
            val stack = webStack ?: return@target null
            val tab = stack.pool.current(key) ?: return@target null
            if (!runState._webOpen.value || stack.handedOver || stack.onBorrowedTab) return@target null
            TaskRun.ManualTarget(stack.screen, "web:${tab.id}", frame.width, frame.height, stack.host.width, stack.host.height)
        } else {
            val p = phone ?: return@target null
            val display = p.display.current ?: return@target null
            if (runState._webOpen.value || !a.previewAllowed()) return@target null
            TaskRun.ManualTarget(accessedPhone, "phone:${display.displayId}", frame.width, frame.height, display.width, display.height)
        }
    }
    side.launch { manualControl.state.collect { loop?.state?.value?.let(::publish) } }
    return RunTools(runApproval, promptHook, tools)
}
