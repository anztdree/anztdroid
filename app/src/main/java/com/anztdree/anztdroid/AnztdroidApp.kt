package com.anztdree.anztdroid

import android.app.Application
import android.content.ComponentCallbacks2
import android.net.Uri
import android.util.Log
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.voice.ondevice.OnDeviceEngines
import com.anztdree.anztdroid.cap.phone.PhoneServices
import com.anztdree.anztdroid.cap.sandbox.AndroidSandbox
import com.anztdree.anztdroid.cap.sandbox.AttachmentLimits
import com.anztdree.anztdroid.cap.sandbox.Attachments
import com.anztdree.anztdroid.cap.sandbox.RuntimePreparer
import com.anztdree.anztdroid.cap.sandbox.SandboxDirs
import com.anztdree.anztdroid.cap.sandbox.SandboxOwner
import com.anztdree.anztdroid.cap.sandbox.SandboxState
import com.anztdree.anztdroid.cap.sandbox.ShareExporter
import com.anztdree.anztdroid.cap.sandbox.SkillsSync
import com.anztdree.anztdroid.cap.sandbox.WorkspaceKey
import com.anztdree.anztdroid.cap.web.SiteRegistry
import com.anztdree.anztdroid.cap.web.WebFiles
import com.anztdree.anztdroid.cap.web.WebOwner
import com.anztdree.anztdroid.cap.web.cdp.WebDevtools
import com.anztdree.anztdroid.capsule.AppForeground
import com.anztdree.anztdroid.capsule.CapsuleController
import com.anztdree.anztdroid.chat.AndroidBranchWorkspace
import com.anztdree.anztdroid.chat.AutoArchive
import com.anztdree.anztdroid.chat.ConversationDeleter
import com.anztdree.anztdroid.chat.ConversationStore
import com.anztdree.anztdroid.chat.CurrentChat
import com.anztdree.anztdroid.chat.ProjectDeleter
import com.anztdree.anztdroid.chat.ProjectStore
import com.anztdree.anztdroid.chat.SharedDraftStore
import com.anztdree.anztdroid.chat.WorkspaceResolver
import com.anztdree.anztdroid.frontdesk.DeskRegistry
import com.anztdree.anztdroid.task.ConfirmationNotifier
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.core.cap.sandbox.SandboxStatus
import com.anztdree.anztdroid.core.run.Outbox
import com.anztdree.anztdroid.core.run.RunStore
import com.anztdree.anztdroid.core.model.usage.UsageLedger
import com.anztdree.anztdroid.core.workspace.SandboxTree
import com.anztdree.anztdroid.i18n.AppLanguage
import com.anztdree.anztdroid.i18n.ResourceTexts
import com.anztdree.anztdroid.i18n.UiText
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.memory.AppLearningActions
import com.anztdree.anztdroid.memory.MemoryRuntime
import com.anztdree.anztdroid.record.DetailedTraces
import com.anztdree.anztdroid.knowledge.FileRouteStore
import com.anztdree.anztdroid.settings.ApprovalControl
import com.anztdree.anztdroid.settings.ApprovalStore
import com.anztdree.anztdroid.settings.FeatureFlags
import com.anztdree.anztdroid.settings.ProviderStore
import com.anztdree.anztdroid.settings.proactiveTarget
import com.anztdree.anztdroid.settings.proactiveTargeted
import com.anztdree.anztdroid.settings.ttsModel
import com.anztdree.anztdroid.task.FileChildRunStore
import com.anztdree.anztdroid.task.FileOutboxStore
import com.anztdree.anztdroid.task.FileRunStateStore
import com.anztdree.anztdroid.task.LocalChannel
import com.anztdree.anztdroid.task.RemoteTaskHub
import com.anztdree.anztdroid.task.ResourceScheduler
import com.anztdree.anztdroid.task.RunRecovery
import com.anztdree.anztdroid.task.TaskCenterState
import com.anztdree.anztdroid.task.TaskEnvironment
import com.anztdree.anztdroid.task.TaskRecovery
import com.anztdree.anztdroid.task.TaskService
import com.anztdree.anztdroid.task.TriggerOutcomes
import com.anztdree.anztdroid.task.TriggerRuntime
import com.anztdree.anztdroid.teach.TeachRuntime
import com.anztdree.anztdroid.chat.ui.AttachFiles
import com.anztdree.anztdroid.chat.ui.ChatCopy
import com.anztdree.anztdroid.chat.ui.ChatViewModel
import com.anztdree.anztdroid.chat.ui.TaskActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 */
class AnztdroidApp : Application(), WebOwner, SandboxOwner, TaskEnvironment.Owner, PhoneServices.Owner,
    MemoryRuntime.Owner, ProviderStore.Owner, FileRouteStore.Owner, TaskRecovery.Owner,
    com.anztdree.anztdroid.settings.VoiceSettings.Owner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val appScope: CoroutineScope get() = scope

    override val phone: PhoneServices by lazy { PhoneServices(this) }

    override val webDevtools: WebDevtools by lazy { WebDevtools(phone.hub::openDevtoolsSocket) }

    val resources = ResourceScheduler()
    val detailedTraces by lazy { DetailedTraces(this) }

    val remoteTasks by lazy { RemoteTaskHub(this) }
    internal fun workflowInterrupted(attemptId: String) {
        scope.launch(Dispatchers.IO) { workflows.complete(attemptId, false, "", "interrupted") }
    }
    internal fun workflowPaused(attemptId: String) {
        scope.launch(Dispatchers.IO) { workflows.complete(attemptId, false, "", com.anztdree.anztdroid.core.run.PauseFlag.REASON) }
    }
    val workflows by lazy {
        com.anztdree.anztdroid.workflow.WorkflowRuntime(
            com.anztdree.anztdroid.workflow.WorkflowStore(
                java.io.File(filesDir, com.anztdree.anztdroid.workflow.WorkflowStore.FILE),
                com.anztdree.anztdroid.settings.KeystoreKeyCipher("mika-workflows"),
            ),
            com.anztdree.anztdroid.settings.AnztdroidPause.get(this),
        ) { dispatch -> TaskService.startWorkflow(this, dispatch.attemptId) }
    }


    private val callRuntime = lazy { com.anztdree.anztdroid.calls.CallRuntime(this) }
    val calls by callRuntime
    internal val runningCalls get() = if (callRuntime.isInitialized()) calls else null
    val callPort by lazy { com.anztdree.anztdroid.calls.AndroidPhoneCallPort(calls) }

    val phoneData by lazy {
        val phone = com.anztdree.anztdroid.cap.phone.PhoneServices.of(this)
        com.anztdree.anztdroid.cap.phonedata.AndroidPhoneData(this, { phone.shellManager.commandRunner }, { phone.hub.shell.value })
    }

    val remoteCompanion by lazy {
        com.anztdree.anztdroid.chat.RemoteConversationReader(conversations) { taskState.runs.value }
    }

    val wechat by lazy {
        com.anztdree.anztdroid.wechat.WechatRuntime(this,
            com.anztdree.anztdroid.wechat.WechatStore(java.io.File(filesDir, "wechat"),
                com.anztdree.anztdroid.settings.KeystoreKeyCipher("mika-wechat-account")))
    }

    val deviceAccess by lazy { com.anztdree.anztdroid.device.AndroidDeviceAccess(this) { phone.hub.shell.value } }

    /**
     */
    val mcp by lazy {
        val settingsDir = java.io.File(filesDir, "settings")
        val settings = com.anztdree.anztdroid.settings.McpSettings(settingsDir, com.anztdree.anztdroid.settings.KeystoreKeyCipher("mika-mcp-token"))
        val history = com.anztdree.anztdroid.task.PhoneHistory(conversations, com.anztdree.anztdroid.record.RunStore(this), detailedTraces.store,
            allowed = { settings.historyEnabled.value }, live = { remoteTasks.list(100) })
        com.anztdree.anztdroid.mcp.McpRuntime(this, settings,
            com.anztdree.anztdroid.settings.McpUsbSettings(settingsDir,
                bootId = { android.provider.Settings.Global.getString(contentResolver, android.provider.Settings.Global.BOOT_COUNT) ?: "null" },
                infoFile = { getExternalFilesDir(null)?.let { java.io.File(it, com.anztdree.anztdroid.core.mcp.McpUsb.INFO_FILE) } },
                migrateTaskOwner = remoteTasks::migrateUsbOwner),
            remoteTasks, deviceAccess,
            com.anztdree.anztdroid.settings.RelaySettings(settingsDir, com.anztdree.anztdroid.settings.KeystoreKeyCipher("mika-remote-relay")),
            history, callPort, remoteCompanion)
    }
    val childRuns by lazy { FileChildRunStore(java.io.File(filesDir, "children-v3.json")) }

    val mcpServers by lazy {
        com.anztdree.anztdroid.settings.McpServerStore(
            java.io.File(filesDir, "settings"),
            com.anztdree.anztdroid.settings.KeystoreKeyCipher("mika-mcp-servers"),
            stdio = com.anztdree.anztdroid.core.cap.mcp.McpStdioLauncher { workspace, argv, environment ->
                val process = AndroidSandbox(this, SandboxState.get(this)).openProcess(workspace, argv, null, environment)
                object : com.anztdree.anztdroid.core.cap.mcp.McpStdioProcess {
                    override val stdin get() = process.stdin
                    override val stdout get() = process.stdout
                    override val stderr get() = process.stderr
                    override fun close() = process.close()
                }
            },
            catalog = com.anztdree.anztdroid.settings.McpCatalogAssets.load(this),
            packageProvisioner = com.anztdree.anztdroid.mcp.McpPackageManager(AndroidSandbox(this, SandboxState.get(this))),
        )
    }
    val plugins by lazy {
        com.anztdree.anztdroid.plugin.PluginRegistry(filesDir, scope,
            log = { msg, e -> Log.w("AnztdroidPlugin", msg, e) })
    }

    val personas by lazy { com.anztdree.anztdroid.settings.PersonaStore(java.io.File(filesDir, "settings")) }
    override val tabBudget get() = resources.tabBudget

    override val pageKeeper: com.anztdree.anztdroid.cap.web.PageKeeper by lazy {
        com.anztdree.anztdroid.cap.web.PageKeeper(this, tabBudget).also { k ->
            k.onClosed = { p, reason ->
                p.runId?.let { runId ->
                    scope.launch(Dispatchers.IO) {
                        runCatching { conversations.updateTurn(p.conversationId, runId) { it.copy(keptPageClosed = reason.wire) } }
                            .onFailure { android.util.Log.w("AnztdroidApp", "could not note the kept page closing", it) }
                    }
                }
            }
        }
    }

    override val memory: MemoryRuntime by lazy { MemoryRuntime(this) }

    val usage: UsageLedger by lazy { UsageLedger(java.io.File(filesDir, "usage-v1.json")) }

    override val providers: ProviderStore by lazy {
        ProviderStore.create(this, usage, "anztdroid/${BuildConfig.VERSION_NAME}", usage::providerTokensToday,
            proactiveUsage = usage::proactiveTokensToday, proactiveLimit = { FeatureFlags.get(this).proactiveDailyTokenBudget() },
            proactiveCalls = usage::proactiveCallsToday,
            externalConfigReferences = {
                conversations.referencedModelConfigIds() +
                    com.anztdree.anztdroid.voice.model.VoiceModelEnvironment.referencedThinkConfigIds(this)
            },
        ).also { store ->
            voiceSettings.reconcileTtsChoice(store)
            scope.launch(Dispatchers.Main.immediate) {
                store.providers.collect { voiceSettings.reconcileTtsChoice(store) }
            }
        }
    }

    val speech: com.anztdree.anztdroid.voice.SpeechSettings by lazy { com.anztdree.anztdroid.voice.SpeechSettings.get(this) }

    val voice: com.anztdree.anztdroid.voice.VoiceInput by lazy { com.anztdree.anztdroid.voice.VoiceInput(this, speech, providers) }

    val chatGptSignIn by lazy {
        com.anztdree.anztdroid.settings.ChatGptSignIns(scope,
            keepAlive = { com.anztdree.anztdroid.settings.ChatGptSignInService.start(this) },
            log = { msg, e -> Log.w("AnztdroidChatGpt", msg, e) })
    }

    override val routes: FileRouteStore by lazy { FileRouteStore.create(this) }

    override val taskRecovery: TaskRecovery by lazy { TaskRecovery(this, phone.sharedShell) }

    val runStore: RunStore by lazy { FileRunStateStore(java.io.File(filesDir, "runs-v3.json")) }
    val outbox: Outbox by lazy { Outbox(FileOutboxStore(java.io.File(filesDir, "outbox-v3.json"))) }

    val followUpQueue: com.anztdree.anztdroid.task.FollowUpQueue by lazy {
        com.anztdree.anztdroid.task.FollowUpQueue(
            com.anztdree.anztdroid.task.FileFollowUpQueueStore(java.io.File(filesDir, "followups-v1.json")),
        )
    }

    val runRecovery: RunRecovery by lazy {
        val app = this
        fun localChannel(scheduled: Boolean) = LocalChannel { _, delivery ->
            TaskService.ensureChannels(app)
            TaskService.notifyDelivery(app, delivery, TaskService.nextResultId(), scheduled)
        }
        val local = localChannel(scheduled = false)
        val labels = com.anztdree.anztdroid.ui.ToolLabels(com.anztdree.anztdroid.core.assembly.knownTools())
        RunRecovery(runStore, outbox, { id -> if (id == LocalChannel.ID) local else wechat.channelFor(id) }, object : TriggerOutcomes {
            override fun interrupted(key: String, reason: String) = TriggerRuntime.interrupted(app, key, reason)
            override fun delivered(key: String) = TriggerRuntime.delivered(app, key)
            override fun actionFailed(key: String, reason: String) = TriggerRuntime.actionFailed(app, key, reason)
        }, conversations, scope, records = com.anztdree.anztdroid.record.RunStore(app).reader(), label = labels::label,
            appLabel = { com.anztdree.anztdroid.task.ConfirmationNotifier.appLabel(app, it) },
            languageTag = { com.anztdree.anztdroid.i18n.AppLanguage.resolved(app).tag },
            scheduledLocalChannel = localChannel(scheduled = true))
    }

    override val webSites: SiteRegistry by lazy { SiteRegistry(java.io.File(filesDir, "web")) }

    override val sandboxTree = SandboxTree()

    override val tasks = TaskEnvironment()

    override val sandboxState: SandboxState by lazy { SandboxState(this) }

    val conversations: ConversationStore by lazy { ConversationStore(this) }

    /**
     */
    val ownerQuestions: com.anztdree.anztdroid.calls.OwnerQuestions by lazy {
        val io = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1)
        com.anztdree.anztdroid.calls.OwnerQuestions(
            write = { id, turn -> scope.launch(io) { runCatching { conversations.append(id, turn) } } },
            askedLine = { question, notified ->
                tr(R.string.calls_owner_ask_line, question) + if (notified) "" else "\n" + tr(R.string.calls_owner_ask_notify_off)
            },
            answeredLine = { tr(R.string.calls_owner_ask_answered) },
            withdrawnLine = { tr(R.string.calls_owner_ask_withdrawn) },
        )
    }

    val projects: ProjectStore by lazy { ProjectStore(this) }

    val workspaceResolver: WorkspaceResolver by lazy { WorkspaceResolver(conversations, projects) }

    val sharedDrafts: SharedDraftStore by lazy { SharedDraftStore(java.io.File(filesDir, "shared-drafts")) }

    val terminals: com.anztdree.anztdroid.terminal.TerminalHub by lazy {
        com.anztdree.anztdroid.terminal.TerminalHub(this, conversations, projects)
    }

    val projectDeleter: ProjectDeleter by lazy {
        val app = this
        ProjectDeleter(
            projects, conversations, taskState.activeConversations,
            cancelTasks = { id -> taskState.runs.value.filter { it.conversationId == id }.forEach { TaskService.cancel(app, it.key) } },
            schedulesOf = { id -> TriggerRuntime.list(app).filter { it.threadId == id }.map { it.id } },
            deleteProjectWorkspace = { pid -> SandboxDirs(app).deleteWorkspace(WorkspaceKey.Project(pid)) },
            forgetRemoteTasks = { id ->
                if (com.anztdree.anztdroid.core.remote.RemoteTaskService.isConversation(id)) remoteTasks.forget(id)
            },
            onDeleted = { pid, ids ->
                val imports = com.anztdree.anztdroid.task.DeviceImportStore.get(app)
                imports.removeWorkspace(WorkspaceKey.Project(pid).wire)
                ids.forEach(imports::removeConversation)
            },
        )
    }

    private val deskRegistry = lazy { DeskRegistry(this) }

    val desks: DeskRegistry by deskRegistry

    /**
     */
    val deskReportsEnding: (runKey: String, end: TaskState) -> Boolean =
        { runKey, end -> deskRegistry.isInitialized() && desks.reportsEnding(runKey, end) }

    val conversationDeleter: ConversationDeleter by lazy {
        val app = this
        ConversationDeleter(
            conversations, taskState.activeConversations,
            forgetRemoteTasks = { id ->
                if (com.anztdree.anztdroid.core.remote.RemoteTaskService.isConversation(id)) remoteTasks.forget(id)
            },
            cancelTasks = { id -> taskState.runs.value.filter { it.conversationId == id }.forEach { TaskService.cancel(app, it.key) } },
            schedulesOf = { id -> TriggerRuntime.list(app).filter { it.threadId == id }.map { it.id } },
            deleteWorkspace = { id ->
                SandboxDirs(app).deleteWorkspace(WorkspaceKey.Conversation(id))
            },
            isSharedWorkspace = { id -> workspaceResolver.isShared(id) },
            onDeleted = { id -> com.anztdree.anztdroid.task.DeviceImportStore.get(app).removeConversation(id) },
        )
    }

    val userScreens: com.anztdree.anztdroid.chat.UserScreenFiles by lazy { com.anztdree.anztdroid.chat.UserScreenFiles(this) }

    val approvals: ApprovalStore by lazy { ApprovalStore(java.io.File(filesDir, "approvals.json")) }

    val appAccess: com.anztdree.anztdroid.settings.AppAccessStore by lazy {
        com.anztdree.anztdroid.settings.AppAccessStore(java.io.File(filesDir, "app-access.json"))
    }

    val proactive by lazy {
        com.anztdree.anztdroid.proactive.ProactiveRuntime.create(this,
            { com.anztdree.anztdroid.proactive.AppGate.of(appAccess.current()) },
            appAccess.state.map { com.anztdree.anztdroid.proactive.AppGate.of(it) }.distinctUntilChanged(),
            com.anztdree.anztdroid.proactive.TriageHooks(
            target = { providers.proactiveTarget() }, model = { call -> providers.proactiveTargeted(call) },
            tokensToday = { usage.proactiveTokensToday() }, callsToday = { usage.proactiveCallsToday() },
            usageVersion = { usage.version }, busy = taskState.busy,
        )) { phone.shellManager.commandRunner }
    }

    val recommendedTasks: com.anztdree.anztdroid.settings.RecommendedTaskStore by lazy {
        com.anztdree.anztdroid.settings.RecommendedTaskStore(java.io.File(filesDir, com.anztdree.anztdroid.settings.RecommendedTaskStore.FILE))
    }

    val savedChecklists by lazy {
        com.anztdree.anztdroid.chat.SavedChecklistStore(
            java.io.File(filesDir, com.anztdree.anztdroid.chat.SavedChecklistStore.FILE),
            com.anztdree.anztdroid.settings.KeystoreKeyCipher("mika-saved-checklists"),
        )
    }

    val approvalControl: ApprovalControl by lazy { ApprovalControl(approvals) }

    val taskState = TaskCenterState()

    val personal by lazy { com.anztdree.anztdroid.personal.PersonalRuntime(this) }

    val foreground = AppForeground()

    val selfUi = com.anztdree.anztdroid.self.SelfUi()

    val updateMirrors: com.anztdree.anztdroid.about.UpdateMirrorStore by lazy {
        com.anztdree.anztdroid.about.UpdateMirrorStore(java.io.File(filesDir, com.anztdree.anztdroid.about.UpdateMirrorStore.FILE))
    }

    val updates: com.anztdree.anztdroid.about.UpdateChecker by lazy {
        com.anztdree.anztdroid.about.UpdateChecker(java.io.File(filesDir, "update-v1.json"), BuildConfig.VERSION_NAME,
            mirrorSettings = updateMirrors::snapshot,
            deviceAbis = android.os.Build.SUPPORTED_ABIS.toList())
    }

    internal val apkUpdater by lazy {
        com.anztdree.anztdroid.about.ApkUpdater(this, mirrorSettings = updateMirrors::snapshot)
    }
    internal val automaticUpdates by lazy { com.anztdree.anztdroid.about.AutomaticUpdates(this, apkUpdater) }

    val capsule: CapsuleController by lazy { CapsuleController(this, taskState, foreground, resources.takeoverQueue) }

    val voicePlayer by lazy { com.anztdree.anztdroid.voice.VoicePlayer(this) }
    override val voiceSettings by lazy {
        com.anztdree.anztdroid.settings.VoiceSettings(getSharedPreferences(FeatureFlags.PREFS, MODE_PRIVATE))
    }

    private suspend fun playWorkspaceAudio(conversationId: String, path: String) {
        val prefix = com.anztdree.anztdroid.core.workspace.SandboxPaths.WORKSPACE + "/"
        if (!path.startsWith(prefix)) return
        val rel = path.removePrefix(prefix)
        if (rel.isEmpty() || rel.split('/').any { it.isEmpty() || it == "." || it == ".." }) return
        val dirs = com.anztdree.anztdroid.cap.sandbox.SandboxDirs(this)
        val key = workspaceResolver.resolve(conversationId)
        val bytes = dirs.tree.shared {
            dirs.gate.openRead(dirs.workspace(key), rel).use { g ->
                if (g.size > 20L * 1024 * 1024) null else g.read(0, g.size.toInt())
            }
        } ?: return
        val mime = android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(path.substringAfterLast('.', "").lowercase())
            ?.takeIf { it.startsWith("audio/") } ?: "audio/wav"
        voicePlayer.play(bytes, mime)
    }

    internal suspend fun speak(
        text: String,
        synthesize: suspend (String) -> Unit = { words ->
            val voiceModels = com.anztdree.anztdroid.voice.model.VoiceModelEnvironment.get(this)
            if (voiceModels.tts.migrated) {
                com.anztdree.anztdroid.media.readAloudMigrated(
                    words,
                    voiceSettings,
                    this,
                    voiceModels.tts,
                    play = { model, requests, streaming -> voicePlayer.playRequests(model, requests, streaming) },
                )
            } else {
                com.anztdree.anztdroid.media.readAloud(
                    words,
                    voiceSettings,
                    model = { choice, caps -> ProviderStore.get(this).ttsModel(choice, caps) },
                    play = { model, requests, streaming -> voicePlayer.playRequests(model, requests, streaming) },
                )
            }
        },
    ) = synthesize(text)

    /**
     */
    private suspend fun playWorkspaceVideo(conversationId: String, path: String) {
        val dirs = com.anztdree.anztdroid.cap.sandbox.SandboxDirs(this)
        val root = java.io.File(cacheDir, VIDEO_PLAY_DIR)
        val staging = com.anztdree.anztdroid.cap.web.UploadStaging(
            root,
            dirs.gate,
            maxFileBytes = com.anztdree.anztdroid.media.AndroidVideoPort.MAX_BYTES,
            maxTotalBytes = com.anztdree.anztdroid.media.AndroidVideoPort.MAX_BYTES,
        )
        val staged = dirs.tree.shared {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                root.listFiles()?.forEach { it.deleteRecursively() }
                staging.stage(dirs.workspace(workspaceResolver.resolve(conversationId)), listOf(path))
            }
        }
        val file = (staged as? com.anztdree.anztdroid.cap.web.UploadStaging.Result.Ok)?.staged?.files?.firstOrNull() ?: return
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.videoplay", file)
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
            .setDataAndType(uri, "video/*")
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
    }

    private suspend fun videoPoster(conversationId: String, path: String): android.graphics.Bitmap? =
        com.anztdree.anztdroid.media.AndroidVideoPort(this, conversationId).poster(path, maxSide = 320)

    lateinit var teach: TeachRuntime
        private set
    val teachReady: Boolean get() = ::teach.isInitialized

    val chat: ChatViewModel by lazy {
        val app = this
        ChatViewModel(
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            taskState.state,
            taskState.takeoverStage,
            object : TaskActions {
                override fun start(goal: String, conversationId: String) = TaskService.start(app, goal, conversationId)
                override fun steer(conversationId: String, messageId: String, text: String) = TaskService.start(app, text, conversationId, messageId)
                override fun enqueueFollowUp(conversationId: String, messageId: String, text: String, startIfIdle: Boolean) =
                    TaskService.enqueueFollowUp(app, conversationId, messageId, text, startIfIdle = startIfIdle)
                override fun cancelFollowUp(conversationId: String, messageId: String): Boolean =
                    app.followUpQueue.cancel(messageId) != null
                override fun drainFollowUps(conversationId: String) = TaskService.drainFollowUps(app, conversationId)
                override fun withdrawSteer(conversationId: String, messageId: String) = taskState.run(conversationId)?.withdrawSteer(messageId) ?: false
                override fun cancel() = TaskService.cancel(app)
                override fun resume() = TaskService.resume(app)
                override fun takeOver() = TaskService.takeOver(app)
                override fun handBack() = TaskService.handBack(app)
                override fun finishedMyself() = TaskService.finishedMyself(app)
                override fun skip() = TaskService.skip(app)
                override fun answer(text: String) = TaskService.answer(app, text)
                override fun approve(key: Int) = TaskService.approve(app, key)
                override fun decline(key: Int) = TaskService.decline(app, key)
                override fun show(conversationId: String) = taskState.show(conversationId)

                private fun key(conversationId: String) = taskState.run(conversationId)?.key
                override fun cancelIn(conversationId: String) { key(conversationId)?.let { TaskService.cancel(app, it) } }
                override fun resumeIn(conversationId: String) { key(conversationId)?.let { TaskService.resume(app, it) } }
                override fun takeOverIn(conversationId: String) { key(conversationId)?.let { TaskService.takeOver(app, runKey = it) } }
                override fun handBackIn(conversationId: String) { key(conversationId)?.let { TaskService.handBack(app, runKey = it) } }
                override fun finishedMyselfIn(conversationId: String) { key(conversationId)?.let { TaskService.finishedMyself(app, runKey = it) } }
                override fun skipIn(conversationId: String) { key(conversationId)?.let { TaskService.skip(app, runKey = it) } }
                override fun answerIn(conversationId: String, text: String) { key(conversationId)?.let { TaskService.answer(app, text, it) } }
                override fun approveIn(conversationId: String, key: Int) { key(conversationId)?.let { TaskService.approve(app, key, it) } }
                override fun declineIn(conversationId: String, key: Int) { key(conversationId)?.let { TaskService.decline(app, key, it) } }
                override fun togglePipSoundIn(conversationId: String) { taskState.run(conversationId)?.togglePipSound() }
            },
            conversations,
            mainModels = com.anztdree.anztdroid.chat.ui.ProviderMainModelCatalog(providers),
            ownerAnswer = { id, text -> ownerQuestions.answerIn(id, text) },
            followUps = followUpQueue.changes,
            appLabel = { ConfirmationNotifier.appLabel(app, it) },
            screenOpen = tasks.previewOpen
                .stateIn(scope, SharingStarted.Eagerly, tasks.agentAppShown.value || tasks.webScreenOpen.value),
            endedRunId = taskState.endedRunId,
            liveRunId = { taskState.run(it)?.runId?.value },
            endedRunIds = taskState.endedRunIds,
            shownTask = taskState.shownTask,
            activeConversations = taskState.activeConversations,
            runGoal = { taskState.run(it)?.goal },
            runState = { taskState.run(it)?.state },
            runStage = { taskState.run(it)?.takeoverStage },
            runNotes = memory.notes,
            learning = AppLearningActions(app, memory),
            memoryItems = memory.items(),
            sandboxReady = SandboxState.get(app).status.map { it !is SandboxStatus.Unsupported }
                .stateIn(scope, SharingStarted.Eagerly, SandboxState.get(app).status.value !is SandboxStatus.Unsupported),
            sharedFiles = taskState.sharedFiles,
            generatedAudios = taskState.audios,
            generatedVideos = taskState.videos,
            playAudio = { id, path -> playWorkspaceAudio(id, path) },
            generatedPhotos = taskState.photos,
            playVideo = { id, path -> playWorkspaceVideo(id, path) },
            videoPosterLoader = { id, path -> videoPoster(id, path) },
            activities = taskState.activities,
            steers = taskState.steers,
            summarizing = taskState.summarizing,
            importAttachments = { id, uris ->
                val sandbox = AndroidSandbox(app, SandboxState.get(app))
                val dirs = SandboxDirs(app)
                val key = workspaceResolver.resolve(id)
                val flags = FeatureFlags.get(app)
                Attachments.importInto(app, uris.map(Uri::parse), dirs.workspace(key), dirs.gate, dirs.tree,
                    freeBytes = sandbox::freeBytes, workspaceBytes = { sandbox.workspaceBytes(key) },
                    limits = AttachmentLimits(flags.attachmentMaxBytes(), flags.workspaceMaxBytes()))
            },
            describeAttachments = { uris -> AttachFiles.describe(app, uris) },
            deletionImpact = conversationDeleter::impact,
            removeConversation = { id -> followUpQueue.dropConversation(id); conversationDeleter.delete(id) },
            keptPage = pageKeeper.page,
            closeKept = { pageKeeper.close(com.anztdree.anztdroid.core.cap.web.KeptPageClose.User) },
            branchWorkspace = AndroidBranchWorkspace(app),
            branchTitle = { base -> ChatCopy.branchTitle(base, tr(R.string.chat_branch_title_suffix)) },
            sharedDrafts = sharedDrafts,
            sharedDraftUri = { attachment ->
                sharedDrafts.attachmentFile(attachment.fileName)?.let { file ->
                    androidx.core.content.FileProvider.getUriForFile(
                        app, com.anztdree.anztdroid.chat.AttachFilesProvider.authority(app.packageName), file, attachment.name,
                    ).toString()
                }.orEmpty()
            },
            paused = com.anztdree.anztdroid.settings.AnztdroidPause.get(app)::paused,
            onPausedBlocked = {
                android.widget.Toast.makeText(app, tr(R.string.pause_blocked_task), android.widget.Toast.LENGTH_LONG).show()
            },
            teaching = { teach.blocksTasks() },
            onTeachingBlocked = {
                android.widget.Toast.makeText(app, tr(R.string.teach_blocked_task), android.widget.Toast.LENGTH_LONG).show()
            },
            voiceReady = voiceSettings.state.map { it.enabled && it.choice != null }
                .stateIn(scope, SharingStarted.Eagerly, voiceSettings.state.value.enabled && voiceSettings.state.value.choice != null),
            autoRead = voiceSettings.state.map { it.enabled && it.autoRead }
                .stateIn(scope, SharingStarted.Eagerly, voiceSettings.state.value.let { it.enabled && it.autoRead }),
            voicePlayback = voicePlayer.state,
            speakText = { text -> speak(text) },
            stopVoice = { voicePlayer.stop() },
            voiceFailed = voicePlayer::fail,
            projectStore = projects,
            projectDeletionImpact = projectDeleter::impact,
            removeProject = { pid ->
                projectDeleter.memberConversationIds(pid).forEach(followUpQueue::dropConversation)
                projectDeleter.delete(pid)
            },
            workspaceResolver = workspaceResolver,
            desk = com.anztdree.anztdroid.chat.ui.DeskChatDeps(
                desk = { id -> desks.desk(id) },
                executor = { id, words -> desks.executor(id, words) },
                brain = { id, mainOverride ->
                    com.anztdree.anztdroid.frontdesk.deskModel(app,
                        com.anztdree.anztdroid.core.model.ModelSession.of(id), mainOverride,
                        conversations.runReasoningEffort(id))?.let { model ->
                        com.anztdree.anztdroid.core.frontdesk.LlmBrain(
                            model,
                            com.anztdree.anztdroid.core.frontdesk.DeskPrompt.user(
                                spoken = false, persona = com.anztdree.anztdroid.frontdesk.deskPersona(app),
                            ),
                            com.anztdree.anztdroid.core.frontdesk.DeskTools.specs(com.anztdree.anztdroid.core.frontdesk.DeskToolSet.User)
                                .map(com.anztdree.anztdroid.core.frontdesk.LlmBrain::toolSpec),
                            background = desks.background(id),
                            log = { Log.w("AnztdroidDesk", it) },
                        )
                    }
                },
                title = { id, first ->
                    kotlinx.coroutines.withContext(conversations.meter(id)) {
                        com.anztdree.anztdroid.chat.ConversationTitler.ensure(conversations, id, first, {
                            val session = com.anztdree.anztdroid.core.model.ModelSession.of(id)
                            val models = tasks.modelSnapshot(session = session, context = this@AnztdroidApp,
                                mainOverride = conversations.settings(id).main)
                            listOfNotNull(models.light, models.main)
                        }, language = AppLanguage.resolved(this@AnztdroidApp).tag)
                    }
                },
            ),
        )
    }

    /**
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            OnDeviceEngines.shared.release()
        }
    }

    override fun onCreate() {
        super.onCreate()
        // One-time legacy voice migration before any migrated consumer is initialized; a failure retains legacy behavior.
        runCatching { migrateLegacyVoice() }
        runCatching { sharedDrafts.cleanup() }
        scope.launch(Dispatchers.IO) {
            runCatching { updateMirrors.ensureLoaded() }
            runCatching { com.anztdree.anztdroid.task.AndroidDeviceFiles.cleanupStaging(SandboxDirs(this@AnztdroidApp)) }
                .onFailure { Log.w("AnztdroidImport", "Could not clean device import staging", it) }
            runCatching {
                val voice = com.anztdree.anztdroid.voice.model.VoiceModelEnvironment.get(this@AnztdroidApp)
                val packs = voice.voicePacks
                if (packs != null) {
                    val catalog = voice.voicePackCatalog!!()
                    packs.cleanup(catalog)
                    com.anztdree.anztdroid.voice.ondevice.VoicePackInstaller.restoreInstalled(catalog, packs, voice.catalog)
                }
            }.onFailure { Log.w("AnztdroidVoice", "Could not clean voice packs", it) }
        }
        AppLanguage.applyDefaultLocale(this)
        UiText.source = ResourceTexts { AppLanguage.resources(this) }
        teach = TeachRuntime(this, taskState)
        teach.recover()
        registerActivityLifecycleCallbacks(foreground)
        val flags = FeatureFlags.get(this)
        val quit = flags.quitRequested()
        com.anztdree.anztdroid.settings.NetProxyStore.get(this)
        com.anztdree.anztdroid.core.net.NetProxy.shared.installSocksAuth()
        scope.launch(Dispatchers.IO) { runCatching { com.anztdree.anztdroid.cap.web.WebProxy.apply(this@AnztdroidApp) } }
        capsule.start()
        phone.shellManager.start()
        phone.recovery.start()
        com.anztdree.anztdroid.cap.phone.setup.RestoreWishSync(
            phone.hub, flags.capsuleModeChanges(), taskState.busy, phone.recoverySettings.consent,
            phone.recovery.accessibility,
            kotlinx.coroutines.flow.combine(flags.quitChanges(), com.anztdree.anztdroid.settings.AnztdroidPause.get(this).state) { q, p -> q || p },
        ).start()
        scope.launch { taskRecovery.recover() }
        if (!quit) runRecovery.recover().let { if (it.isNotEmpty()) Log.w("AnztdroidTask", "${it.size} runs interrupted by process restart") }
        wechat.ensureRunning()
        if (flags.proactive()) proactive.start(paused = quit)
        if (!quit) scope.launch(Dispatchers.IO) { runCatching { TriggerRuntime.syncTimeZone(this@AnztdroidApp); TriggerRuntime.rearm(this@AnztdroidApp) } }
        if (!quit) autoArchiveNow()
        scope.launch(Dispatchers.IO) { runCatching { mcp.writeUsbScript() }.onFailure { Log.w("AnztdroidMcp", "cannot write USB script", it) } }
        scope.launch { runCatching { ShareExporter(this@AnztdroidApp).cleanPending() } }
        scope.launch { runCatching { com.anztdree.anztdroid.cap.audio.AudioExporter(this@AnztdroidApp).cleanPending() } }
        scope.launch { runCatching { com.anztdree.anztdroid.media.AudioShareExporter(this@AnztdroidApp).cleanPending() } }
        scope.launch { runCatching { com.anztdree.anztdroid.cap.image.ImageExporter(this@AnztdroidApp).cleanPending() } }
        scope.launch { runCatching { com.anztdree.anztdroid.media.ShareFileExporter(this@AnztdroidApp).cleanPending() } }
        scope.launch { runCatching { com.anztdree.anztdroid.media.VideoExporter(this@AnztdroidApp).cleanPending() } }
        scope.launch { runCatching { WebFiles.clearStale(this@AnztdroidApp, SandboxDirs(this@AnztdroidApp).gate) } }
        scope.launch(Dispatchers.IO) { runCatching { java.io.File(cacheDir, VIDEO_PLAY_DIR).deleteRecursively() } }
        scope.launch(Dispatchers.IO) { runCatching { java.io.File(cacheDir, com.anztdree.anztdroid.media.AndroidVideoGenerationPort.CACHE_DIR).deleteRecursively() } }
        scope.launch(Dispatchers.IO) { runCatching { apkUpdater.dropInstalled() } }
        if (!quit) RuntimePreparer.ensure(this)
        scope.launch {
            SandboxState.get(this@AnztdroidApp).status.first { it is SandboxStatus.Ready }
            val state = SandboxState.get(this@AnztdroidApp)
            runCatching { SkillsSync.sync(SandboxDirs(this@AnztdroidApp)) { state.status.value is SandboxStatus.Ready } }
        }
    }

    /**
     */
    fun autoArchiveNow() {
        val days = FeatureFlags.get(this).autoArchiveDays()
        if (days <= 0) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                AutoArchive.run(
                    conversations, days,
                    running = taskState.activeConversations.value,
                    currentId = (conversations.currentChat() as? CurrentChat.Open)?.id,
                    isRunning = { it in taskState.activeConversations.value },
                )
            }.onFailure { Log.w("AnztdroidChat", "could not auto archive conversations", it) }
        }
    }

    /** One-time legacy voice migration; builds the read-only snapshot without initializing [calls]. */
    private fun migrateLegacyVoice() {
        val environment = com.anztdree.anztdroid.voice.model.VoiceModelEnvironment.get(this)
        val source = com.anztdree.anztdroid.voice.model.LegacyVoiceSnapshotSource {
            val profileStore = com.anztdree.anztdroid.calls.CallVoiceProfileStore.create(this)
            val activeProfileId = com.anztdree.anztdroid.calls.CallSettings.create(this).state.value.activeVoiceProfileId
            com.anztdree.anztdroid.voice.model.LegacyVoiceSnapshot(
                speech = speech.legacySnapshot(),
                tts = voiceSettings.legacySnapshot(),
                realtime = profileStore.legacySnapshot(activeProfileId),
            )
        }
        environment.migrateLegacy(source)
    }

    fun resumeAfterQuit() {
        runRecovery.recover()
        RuntimePreparer.ensure(this)
        autoArchiveNow()
        mcp.ensureRunning()
        wechat.ensureRunning()
        if (FeatureFlags.get(this).proactive()) proactive.start(paused = false)
        scope.launch(Dispatchers.IO) {
            runCatching {
                TriggerRuntime.syncTimeZone(this@AnztdroidApp)
                TriggerRuntime.rearm(this@AnztdroidApp)
            }.onFailure { Log.w("AnztdroidTrigger", "could not restore schedules after quit", it) }
        }
    }
}

private const val VIDEO_PLAY_DIR = "videoplay"
