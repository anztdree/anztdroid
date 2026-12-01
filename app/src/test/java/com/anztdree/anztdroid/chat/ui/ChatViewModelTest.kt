package com.anztdree.anztdroid.chat.ui

import com.anztdree.anztdroid.i18n.ChineseTexts
import com.anztdree.anztdroid.task.TaskGate

import com.anztdree.anztdroid.cap.sandbox.ImportResult
import com.anztdree.anztdroid.chat.BranchCopyResult
import com.anztdree.anztdroid.chat.BranchOrigin
import com.anztdree.anztdroid.chat.BranchWorkspace
import com.anztdree.anztdroid.chat.RetryAttachmentResult
import com.anztdree.anztdroid.chat.RetryAttachmentStatus
import com.anztdree.anztdroid.chat.ConversationStore
import com.anztdree.anztdroid.chat.CurrentChat
import com.anztdree.anztdroid.chat.DeleteBatch
import com.anztdree.anztdroid.chat.SharedDraft
import com.anztdree.anztdroid.chat.SharedDraftAttachment
import com.anztdree.anztdroid.chat.SharedDraftStore
import com.anztdree.anztdroid.task.ConfirmationNotifier
import com.anztdree.anztdroid.core.agent.FailKind
import com.anztdree.anztdroid.core.agent.GateReason
import com.anztdree.anztdroid.core.agent.QuoteMessage
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.core.safety.gate.ConfirmationRequest
import com.anztdree.anztdroid.core.safety.gate.IrrevAction
import com.anztdree.anztdroid.core.agent.Turn
import com.anztdree.anztdroid.core.run.record.RunEvent
import com.anztdree.anztdroid.settings.AccessibilityState
import com.anztdree.anztdroid.settings.ModelChoice
import com.anztdree.anztdroid.settings.Prerequisites
import com.anztdree.anztdroid.settings.Problem
import com.anztdree.anztdroid.core.device.shell.BuiltinShellStatus
import com.anztdree.anztdroid.settings.SystemStatus
import com.anztdree.anztdroid.takeover.Takeover
import com.anztdree.anztdroid.task.SteerNote
import com.anztdree.anztdroid.task.SteerState
import com.anztdree.anztdroid.task.QueuedFollowUp
import com.anztdree.anztdroid.task.QueuedSource
import com.anztdree.anztdroid.chat.ui.PipPhysics.Corner
import com.anztdree.anztdroid.core.agent.AttachedPage
import com.anztdree.anztdroid.core.screen.user.UserScreenMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import com.anztdree.anztdroid.files.ui.LibraryAttachmentResult
import com.anztdree.anztdroid.files.ui.LibraryFileHandle
import com.anztdree.anztdroid.files.ui.LibraryStaged
import com.anztdree.anztdroid.settings.ui.models.Page
import com.anztdree.anztdroid.settings.ui.models.refresh

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @get:Rule val texts = ChineseTexts()

    @get:Rule val tmp = TemporaryFolder()

    @Test fun readAloudReportsFailureAndAllowsRetry() = runTest {
        val errors = mutableListOf<String>()
        var attempts = 0
        val app = com.anztdree.anztdroid.AnztdroidApp()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            speakText = { text -> app.speak(text) { if (++attempts == 1) throw java.io.IOException("offline") } },
            voiceFailed = errors::add, shownTask = shown, activeConversations = active)
        vm.speak("你好")
        runCurrent()
        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("offline"))
        vm.speak("再试一次")
        runCurrent()
        assertEquals(2, attempts)
        assertEquals(1, errors.size)
    }

    @Test fun readAloudCancellationDoesNotBecomeAPlaybackError() = runTest {
        val errors = mutableListOf<String>()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            speakText = { throw kotlinx.coroutines.CancellationException("stopped") },
            voiceFailed = errors::add, shownTask = shown, activeConversations = active)
        vm.speak("你好")
        runCurrent()
        assertTrue(errors.isEmpty())
    }

    private val state = MutableStateFlow<TaskState>(TaskState.Idle)
    private val stage = MutableStateFlow(Takeover.Stage.None)
    private val calls = mutableListOf<String>()
    private val acts = MutableStateFlow<List<RunEvent.Activity>>(emptyList())
    private val steerFlow = MutableStateFlow<List<SteerNote>>(emptyList())
    private val followUpFlow = MutableStateFlow<List<QueuedFollowUp>>(emptyList())
    private val steerIds = mutableListOf<String>()
    private var canWithdraw = true
    private var queueSaveSucceeds = true
    private val queueStartIfIdle = mutableListOf<Boolean>()
    private val actions = object : TaskActions {
        override fun start(goal: String, conversationId: String) { calls += "start:$goal"; startedIn = conversationId }
        override fun steer(conversationId: String, messageId: String, text: String) { calls += "steer:$text"; steerIds += messageId }
        override fun enqueueFollowUp(conversationId: String, messageId: String, text: String, startIfIdle: Boolean): Boolean {
            calls += "queue:$text"; steerIds += messageId; queueStartIfIdle += startIfIdle
            if (!queueSaveSucceeds) return false
            followUpFlow.value = followUpFlow.value + QueuedFollowUp(messageId, conversationId, text)
            return true
        }
        override fun cancelFollowUp(conversationId: String, messageId: String): Boolean {
            calls += "cancelQueued:$messageId"
            followUpFlow.value = followUpFlow.value.filterNot { it.id == messageId }
            return true
        }
        override fun drainFollowUps(conversationId: String) { calls += "drain:$conversationId" }
        override fun withdrawSteer(conversationId: String, messageId: String): Boolean {
            calls += "withdraw:$messageId"
            return canWithdraw
        }
        override fun cancel() { calls += "cancel" }
        override fun resume() { calls += "resume" }
        override fun takeOver() { calls += "takeOver" }
        override fun handBack() { calls += "handBack" }
        override fun finishedMyself() { calls += "finishedMyself" }
        override fun skip() { calls += "skip" }
        override fun answer(text: String) { calls += "answer:$text" }
        override fun approve(key: Int) { calls += "approve:$key" }
        override fun decline(key: Int) { calls += "decline:$key" }
        override fun show(conversationId: String) { calls += "show:$conversationId" }
        override fun cancelIn(conversationId: String) { calls += "cancel@$conversationId" }
        override fun resumeIn(conversationId: String) { calls += "resume@$conversationId" }
        override fun answerIn(conversationId: String, text: String) { calls += "answer@$conversationId:$text" }
        override fun approveIn(conversationId: String, key: Int) { calls += "approve@$conversationId:$key" }
        override fun declineIn(conversationId: String, key: Int) { calls += "decline@$conversationId:$key" }
        override fun togglePipSoundIn(conversationId: String) { calls += "toggle-sound@$conversationId" }
    }

    private val ready = SystemStatus(34, BuiltinShellStatus.Running, AccessibilityState.On, notificationsAllowed = true)
    private val ok = Prerequisites.check(ready, hasMainModel = true)

    private fun TestScope.vm(store: ConversationStore = ConversationStore(tmp.newFolder())) =
        ChatViewModel(backgroundScope, state, stage, actions, store, appLabel = { if (it == "com.chat") "聊天" else it },
            activities = acts, steers = steerFlow, followUps = followUpFlow, io = testIo(), shownTask = shown, activeConversations = active).also { runCurrent() }

    private fun TestScope.testIo() = UnconfinedTestDispatcher(testScheduler)

    private fun TestScope.vmWithScreen(open: MutableStateFlow<Boolean>) =
        ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            appLabel = { if (it == "com.chat") "聊天" else it }, activities = acts, steers = steerFlow,
            screenOpen = open, followUps = followUpFlow, shownTask = shown, activeConversations = active).also { runCurrent() }

    private var startedIn: String? = null

    /**
     */
    private fun TestScope.emit(s: TaskState) {
        val id = startedIn ?: shown.value?.first ?: "elsewhere"
        val running = s !is TaskState.Succeeded && s !is TaskState.Failed && s != TaskState.Cancelled && s != TaskState.Idle
        if (running && id !in active.value) active.value = active.value + id
        state.value = s
        shown.value = id to s
        if (!running) active.value = active.value - id
        runCurrent()
    }

    private fun TestScope.did(step: Int, kind: String, tool: String, target: String?, effect: String = "completed", title: String? = null, failed: Boolean = false) {
        acts.value = acts.value + RunEvent.Activity(0, step, kind, tool, target, effect, title = title, failed = failed)
        runCurrent()
    }

    @Test fun noticeTurnsHaveNoUserBubbleAndNoRunToOpen() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("talk", Turn("", "我从通知里挑出 1 条", "succeeded", runId = "notice:n1"))
        store.append("talk", Turn("帮我回一下", "已回复", "succeeded", runId = "run-1"))
        val vm = ChatViewModel(backgroundScope, MutableStateFlow(TaskState.Idle), stage, actions, store, sandboxReady = MutableStateFlow(true), io = testIo(), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("talk")
        runCurrent()
        val (notice, reply) = vm.ui.value.exchanges
        assertEquals("", notice.goal)
        assertEquals("notice:n1", notice.runId)
        assertNull(notice.recordedRun)
        assertEquals("我从通知里挑出 1 条", (notice.status as ExchangeStatus.Done).answer)
        assertEquals("run-1", reply.recordedRun)
        assertEquals(1 + 1 + 2, chatItemCount(vm.ui.value.exchanges, kept = null, phoneSetupRow = null, hasBlocked = false))
        store.append("talk", Turn("", "我从通知里挑出 2 条", "succeeded", runId = "notice:n2"))
        runCurrent()
        assertEquals(listOf("notice:n1", "run-1", "notice:n2"), vm.ui.value.exchanges.map { it.runId })
        assertEquals(listOf("我从通知里挑出 1 条", "已回复", "我从通知里挑出 2 条"), vm.ui.value.exchanges.map { (it.status as ExchangeStatus.Done).answer })
    }

    @Test fun workflowConversationCanOpenWhileRunningAndPreservesDraft() = runTest {
        val active = MutableStateFlow<List<String>>(emptyList())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            activeConversations = active, runGoal = { "workflow step" }, shownTask = shown)
        runCurrent()
        vm.openConversation("original")
        vm.input("draft to keep")
        vm.quote(QuoteMessage.From.anztdroid, "quoted result")
        active.value = listOf("step")
        emit(TaskState.Running(1, "working"))
        vm.openWorkflowConversation("step")
        assertEquals("step", vm.ui.value.conversationId)
        assertTrue(calls.contains("show:step"))
        assertFalse(calls.any { it.startsWith("start:") })
        active.value = emptyList()
        emit(TaskState.Idle)
        vm.openWorkflowConversation("original")
        assertEquals("draft to keep", vm.ui.value.input)
        assertEquals("quoted result", vm.ui.value.quote?.text)
    }

    @Test fun draftsStayWithTheirConversation() = runTest {
        val vm = ChatViewModel(backgroundScope, MutableStateFlow(TaskState.Idle), stage, actions,
            ConversationStore(tmp.newFolder()), sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.input("draft A")
        vm.quote(QuoteMessage.From.anztdroid, "answer A")
        vm.attach(listOf("content://files/a.pdf"))
        runCurrent()
        vm.openConversation("b")
        assertEquals("", vm.ui.value.input)
        assertTrue(vm.ui.value.attachments.isEmpty())
        assertNull(vm.ui.value.quote)
        assertTrue(vm.ui.value.attachEnabled)
        vm.input("draft B")
        vm.openConversation("a")
        assertEquals("draft A", vm.ui.value.input)
        assertEquals("answer A", vm.ui.value.quote?.text)
        assertEquals(listOf("content://files/a.pdf"), vm.ui.value.attachments.map { it.uri })
        vm.openConversation("a")
        assertEquals("draft A", vm.ui.value.input)
        vm.openConversation("b")
        assertEquals("draft B", vm.ui.value.input)
    }

    @Test fun unsentNewConversationCanBeReopenedAndDeleted() = runTest {
        val vm = vm()
        vm.input("\nnot sent yet")
        val first = vm.ui.value.conversationId!!
        vm.newConversation()
        vm.input("another draft")
        val second = vm.ui.value.conversationId!!
        runCurrent()
        assertEquals(setOf(first, second), vm.draftConversations.value.map { it.id }.toSet())
        assertEquals("not sent yet", vm.draftConversations.value.first { it.id == first }.title)
        vm.openConversation(first)
        assertEquals("\nnot sent yet", vm.ui.value.input)
        vm.deleteConversation(first)
        runCurrent()
        assertEquals(listOf(second), vm.draftConversations.value.map { it.id })
        vm.openConversation(second)
        assertEquals("another draft", vm.ui.value.input)
    }

    @Test fun openingAtAMessageKeepsTheTargetForTheChatPage() = runTest {
        val vm = vm()
        vm.openConversation("a")
        vm.openConversationAt("b", ChatTarget.Message(1, null))
        assertEquals("b", vm.ui.value.conversationId)
        assertEquals(ChatTarget.Message(1, null), vm.jump.value?.target)

        val first = vm.jump.value!!
        vm.consumeJump(first)
        assertNull(vm.jump.value)

        vm.openConversationAt("b", ChatTarget.Status(2))
        assertEquals("b", vm.ui.value.conversationId)
        assertEquals(ChatTarget.Status(2), vm.jump.value?.target)
        assertTrue(vm.jump.value!!.serial > first.serial)
    }

    @Test fun parallelRunningTasksKeepTheirDrafts() = runTest {
        val running = MutableStateFlow<TaskState>(TaskState.Running(1, "working"))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            activeConversations = MutableStateFlow(listOf("a", "b")),
            runGoal = { "task $it" }, runState = { running }, sandboxReady = MutableStateFlow(true), shownTask = shown)
        runCurrent()
        vm.switchTo("a")
        vm.input("A next task")
        runCurrent()
        vm.switchTo("b")
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)
        assertEquals("", vm.ui.value.input)
        vm.input("B correction")
        vm.switchTo("a")
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)
        assertEquals("A next task", vm.ui.value.input)
        vm.switchTo("b")
        assertEquals("B correction", vm.ui.value.input)
        assertTrue(calls.none { it.startsWith("start:") || it.startsWith("steer:") || it.startsWith("queue:") })
    }

    @Test fun aPendingCallQuestionTakesTheNextMessageInItsConversation() = runTest {
        val answered = mutableListOf<Pair<String, String>>()
        var waiting = true
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            ownerAnswer = { id, text -> if (waiting && id == "a") { waiting = false; answered += id to text; true } else false },
            activities = acts, steers = steerFlow, followUps = followUpFlow, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation("a")
        vm.input("周日也行")
        assertTrue(vm.send(vm.ui.value.input, ok))
        assertEquals(listOf("a" to "周日也行"), answered)
        assertTrue(calls.none { it.startsWith("start:") })
        assertEquals("", vm.ui.value.input)
        assertTrue(vm.send("帮我订个闹钟", ok))
        assertTrue("start:帮我订个闹钟" in calls)
    }

    @Test fun failedSendKeepsDraftAndSuccessfulSendOnlyClearsItsConversation() = runTest {
        val vm = vm()
        vm.openConversation("a")
        vm.input("draft A")
        vm.openConversation("b")
        vm.input("draft B")
        assertFalse(vm.send(vm.ui.value.input, Prerequisites.check(ready, hasMainModel = false)))
        assertEquals("draft B", vm.ui.value.input)
        assertTrue(vm.send(vm.ui.value.input, ok))
        assertEquals("", vm.ui.value.input)
        emit(TaskState.Succeeded("done"))
        vm.openConversation("a")
        assertEquals("draft A", vm.ui.value.input)
    }

    @Test fun unsentDraftsKeepTheirSidebarActionsAndStayAheadOfOldHistory() = runTest {
        val store = ConversationStore(tmp.newFolder())
        repeat(55) { store.append("old-$it", Turn("old $it", "done", "succeeded")) }
        val vm = vm(store)
        vm.input("unsent")
        val id = vm.ui.value.conversationId!!
        vm.renameConversation(id, "renamed draft")
        vm.setPinned(id, true)
        runCurrent()
        val all = vm.withDrafts(store.list())
        assertEquals(id, all.first().id)
        assertEquals("renamed draft", all.first().title)
        assertTrue(all.first().pinnedAt != null)
        val rows = drawerSections(all, CurrentConversation(id, false, "", ""), emptyList(), { null }, 1L)
        assertEquals(id, rows.pinned.single().id)
        assertEquals("", rows.pinned.single().time)
        vm.setPinned(id, false)
        assertEquals(id, vm.withDrafts(store.list()).first().id)
    }

    @Test fun delayedAttachmentDescriptionReturnsToItsOriginalDraftAndIgnoresDeletion() = runTest {
        var described = CompletableDeferred<List<PendingAttachment>>()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), describeAttachments = { described.await() }, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.attach(listOf("content://a.pdf"))
        vm.openConversation("b")
        vm.input("B")
        described.complete(listOf(PendingAttachment("content://a.pdf", "a.pdf", 1)))
        runCurrent()
        assertTrue(vm.ui.value.attachments.isEmpty())
        assertEquals("B", vm.ui.value.input)
        vm.openConversation("a")
        assertEquals("a.pdf", vm.ui.value.attachments.single().name)
        vm.attach(listOf("content://stale.pdf"), "b")
        runCurrent()
        assertEquals(1, vm.ui.value.attachments.size)
        described = CompletableDeferred()
        vm.attach(listOf("content://late.pdf"))
        runCurrent()
        vm.deleteConversation("a")
        described.complete(listOf(PendingAttachment("content://late.pdf", "late.pdf", 1)))
        runCurrent()
        assertTrue(vm.draftConversations.value.none { it.id == "a" })
        assertTrue(vm.ui.value.attachments.isEmpty())
        described = CompletableDeferred()
        vm.attach(listOf("content://late.pdf"))
        runCurrent()
        assertTrue(vm.send("already started", ok))
        described.complete(listOf(PendingAttachment("content://late.pdf", "late.pdf", 1)))
        runCurrent()
        assertTrue(vm.ui.value.attachments.isEmpty())
    }

    @Test fun deviceImportKeepsOriginalDraftAndReportsPartialFailure() = runTest {
        val gate = CompletableDeferred<Unit>()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.importDeviceAttachments("a", listOf("/good.pdf", "/bad.pdf")) { path, id ->
            assertEquals("a", id)
            gate.await()
            if (path.contains("bad")) throw IllegalStateException()
            com.anztdree.anztdroid.core.workspace.DeviceFileImport("/workspace/inbox/good.pdf", 12)
        }
        runCurrent()
        assertTrue(vm.ui.value.importing)
        assertFalse(vm.send("hello", ok))
        vm.openConversation("b")
        gate.complete(Unit)
        runCurrent()
        assertTrue(vm.ui.value.attachments.isEmpty())
        vm.openConversation("a")
        assertFalse(vm.ui.value.importing)
        assertEquals("a", vm.ui.value.attachments.single().workspaceConversationId)
        assertEquals("bad.pdf", vm.ui.value.rejectedAttachments.single().name)
    }

    @Test fun deviceImportOnlyCopiesAvailableAttachmentSlots() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        repeat(8) { vm.addLibraryAttachment("a", PendingAttachment("content://$it", "$it.pdf", 1)) }
        val copied = mutableListOf<String>()
        vm.importDeviceAttachments("a", listOf("/one", "/two")) { path, _ ->
            copied += path
            com.anztdree.anztdroid.core.workspace.DeviceFileImport("/workspace/inbox/one", 1)
        }
        runCurrent()
        assertEquals(listOf("/one"), copied)
        assertEquals(9, vm.ui.value.attachments.size)
        assertEquals(1, vm.ui.value.overLimit)
    }

    @Test fun deviceImportFinishesBeforeConversationDeletion() = runTest {
        val gate = CompletableDeferred<Unit>()
        var deleted = false
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), removeConversation = { deleted = true }, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.importDeviceAttachments("a", listOf("/file")) { _, _ ->
            gate.await()
            com.anztdree.anztdroid.core.workspace.DeviceFileImport("/workspace/inbox/file", 1)
        }
        runCurrent()
        vm.deleteConversation("a")
        runCurrent()
        assertFalse(deleted)
        gate.complete(Unit)
        runCurrent()
        assertTrue(deleted)
        assertTrue(vm.draftConversations.value.none { it.id == "a" })
    }

    @Test fun libraryAttachmentMergesIntoTargetDraftWithoutSwitchingOrOverwriting() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.input("draft A")
        vm.openConversation("b")
        vm.input("draft B")
        val attachment = PendingAttachment("content://library/a", "a.pdf", 1)
        assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("a", attachment))
        assertEquals("draft B", vm.ui.value.input)
        assertTrue(vm.ui.value.attachments.isEmpty())
        vm.openConversation("a")
        assertEquals("draft A", vm.ui.value.input)
        assertEquals(listOf(attachment), vm.ui.value.attachments)
        repeat(8) { assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("a", PendingAttachment("content://library/$it", "$it.pdf", 1))) }
        assertEquals(LibraryAttachmentResult.Full, vm.addLibraryAttachment("a", PendingAttachment("content://library/overflow", "overflow.pdf", 1)))
        assertEquals(9, vm.ui.value.attachments.size)
        vm.deleteConversation("a")
        assertEquals(LibraryAttachmentResult.Unavailable, vm.addLibraryAttachment("a", attachment))
    }

    @Test fun librarySourceIsAddedOncePerDraftAndDuplicateCopyIsReleased() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.input("existing draft")
        val source = LibraryFileHandle.Workspace("origin", "/workspace/inbox/a.pdf")
        val first = PendingAttachment("content://library/first", "a.pdf", 1)
        val duplicate = PendingAttachment("content://library/second", "a.pdf", 1)
        var firstReleased = 0
        var duplicateReleased = 0
        val existing = PendingAttachment("content://other/file", "other.txt", 1)
        assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("a", existing))
        assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("a", first, source) { firstReleased++ })
        vm.openConversation("b")
        assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("a", duplicate, source) { duplicateReleased++ })
        assertEquals(1, duplicateReleased)
        assertEquals(0, firstReleased)
        vm.openConversation("a")
        assertEquals("existing draft", vm.ui.value.input)
        assertEquals(listOf(existing, first), vm.ui.value.attachments)
        vm.removeAttachment(first.uri)
        assertEquals(1, firstReleased)
        assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("a", duplicate, source))
        assertEquals(listOf(existing, duplicate), vm.ui.value.attachments)
    }

    @Test fun libraryCopiesRemainWhileReferencedOrImportingAndReleaseAfterward() = runTest {
        val imported = CompletableDeferred<ImportResult>()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), importAttachments = { _, _ -> imported.await() }, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        var released = 0
        val item = PendingAttachment("content://library/copy", "copy.pdf", 1)
        assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("a", item) { released++ })
        assertEquals(LibraryAttachmentResult.Added, vm.addLibraryAttachment("b", item))
        vm.removeAttachment(item.uri)
        assertEquals(0, released)
        vm.openConversation("b")
        assertTrue(vm.send("send", ok))
        runCurrent()
        vm.deleteConversation("b")
        assertEquals(0, released)
        imported.complete(ImportResult(listOf("/workspace/inbox/copy.pdf" to 1L), emptyList()))
        runCurrent()
        assertEquals(1, released)
    }

    @Test fun replacingSharedDraftReleasesLibraryCopies() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), sharedDrafts = SharedDraftStore(tmp.newFolder()), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        var replacedReleased = 0
        val first = PendingAttachment("content://library/first", "first.pdf", 1)
        vm.addLibraryAttachment("a", first) { replacedReleased++ }
        assertTrue(vm.openSharedDraft(SharedDraft("", "replacement"), inCurrentConversation = true))
        assertEquals(0, replacedReleased)
        assertTrue(vm.confirmPendingSharedDraft())
        assertEquals(1, replacedReleased)
        assertEquals("replacement", vm.ui.value.input)
    }

    @Test fun libraryCopyIsReleasedAfterSuccessfulSend() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true),
            importAttachments = { _, _ -> ImportResult(listOf("/workspace/inbox/a.pdf" to 1L), emptyList()) }, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        var released = 0
        vm.addLibraryAttachment("a", PendingAttachment("content://library/a", "a.pdf", 1)) { released++ }
        assertTrue(vm.send("send", ok))
        runCurrent()
        assertEquals(1, released)
    }

    @Test fun libraryBatchAddsFilesInOrderWithoutSwitchingDrafts() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.input("draft A")
        vm.openConversation("b")
        vm.input("draft B")
        val handles = (1..3).map { LibraryFileHandle.Workspace("origin", "/workspace/inbox/$it.pdf") }
        val plan = vm.planLibraryAttachments("a", handles)
        assertNotNull(plan)
        assertEquals(handles, plan!!.accepted)
        var released = 0
        val staged = handles.mapIndexed { index, source ->
            LibraryStaged(PendingAttachment("content://library/$index", "${index + 1}.pdf", 1), source) { released++ }
        }
        val result = vm.addLibraryAttachments("a", staged, plan.overLimit)
        assertEquals(3, result.added)
        assertEquals(0, result.duplicates)
        assertEquals(0, result.full)
        assertFalse(result.unavailable)
        assertEquals(0, released)
        assertEquals("draft B", vm.ui.value.input)
        assertTrue(vm.ui.value.attachments.isEmpty())
        vm.openConversation("a")
        assertEquals("draft A", vm.ui.value.input)
        assertEquals(listOf("1.pdf", "2.pdf", "3.pdf"), vm.ui.value.attachments.map { it.name })
    }

    @Test fun libraryBatchPlanSkipsDuplicateSourcesAndStopsAtCapacity() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        val existing = LibraryFileHandle.Workspace("origin", "/workspace/inbox/existing.pdf")
        assertEquals(LibraryAttachmentResult.Added,
            vm.addLibraryAttachment("a", PendingAttachment("content://library/existing", "existing.pdf", 1), existing))
        repeat(7) { index ->
            assertEquals(LibraryAttachmentResult.Added,
                vm.addLibraryAttachment("a", PendingAttachment("content://library/fill-$index", "fill-$index.pdf", 1)))
        }
        val more = listOf(existing) + (1..2).map { LibraryFileHandle.Workspace("origin", "/workspace/inbox/new-$it.pdf") }
        val plan = vm.planLibraryAttachments("a", more)!!
        assertEquals(1, plan.duplicates)
        assertEquals(listOf(more[1]), plan.accepted)
        assertEquals(1, plan.overLimit)
    }

    @Test fun libraryBatchCommitRechecksCapacityAndReleasesRejectedCopies() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        repeat(8) { index ->
            vm.addLibraryAttachment("a", PendingAttachment("content://library/fill-$index", "fill-$index.pdf", 1))
        }
        val first = LibraryFileHandle.Workspace("origin", "/workspace/inbox/first.pdf")
        val second = LibraryFileHandle.Workspace("origin", "/workspace/inbox/second.pdf")
        val plan = vm.planLibraryAttachments("a", listOf(first, second))!!
        assertEquals(1, plan.accepted.size)
        vm.addLibraryAttachment("a", PendingAttachment("content://other/last", "last.pdf", 1))
        val released = mutableListOf<String>()
        val staged = listOf(first, second).mapIndexed { index, source ->
            LibraryStaged(PendingAttachment("content://library/$index", "$index.pdf", 1), source) { released += "$index" }
        }
        val result = vm.addLibraryAttachments("a", staged, plan.overLimit)
        assertEquals(0, result.added)
        assertEquals(2, result.full)
        assertEquals(setOf("0", "1"), released.toSet())
        assertEquals(9, vm.ui.value.attachments.size)
    }

    @Test fun libraryBatchCommitSkipsDuplicatesAndReleasesTheirCopies() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        val source = LibraryFileHandle.Workspace("origin", "/workspace/inbox/a.pdf")
        vm.addLibraryAttachment("a", PendingAttachment("content://library/existing", "a.pdf", 1), source)
        var released = 0
        val result = vm.addLibraryAttachments("a",
            listOf(LibraryStaged(PendingAttachment("content://library/copy", "a.pdf", 1), source) { released++ }))
        assertEquals(0, result.added)
        assertEquals(1, result.duplicates)
        assertEquals(1, released)
    }

    @Test fun libraryBatchReleasesEverythingWhenTargetIsGone() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        val source = LibraryFileHandle.Workspace("origin", "/workspace/inbox/a.pdf")
        assertNotNull(vm.planLibraryAttachments("a", listOf(source)))
        vm.deleteConversation("a")
        var released = 0
        val result = vm.addLibraryAttachments("a",
            listOf(LibraryStaged(PendingAttachment("content://library/a", "a.pdf", 1), source) { released++ }), 0)
        assertTrue(result.unavailable)
        assertEquals(1, released)
    }

    @Test fun libraryBatchCopiesAreReleasedWhenRemoved() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        val source = LibraryFileHandle.Workspace("origin", "/workspace/inbox/a.pdf")
        var released = 0
        val item = PendingAttachment("content://library/a", "a.pdf", 1)
        val result = vm.addLibraryAttachments("a", listOf(LibraryStaged(item, source) { released++ }))
        assertEquals(1, result.added)
        assertEquals(0, released)
        vm.removeAttachment(item.uri)
        assertEquals(1, released)
    }

    @Test fun failedAttachmentImportKeepsTheComposerDraft() = runTest {
        var result = ImportResult(emptyList(), listOf("a.pdf"))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), importAttachments = { _, _ -> result }, followUps = followUpFlow, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.attach(listOf("content://a.pdf"))
        runCurrent()
        assertTrue(vm.send("", ok))
        runCurrent()
        assertEquals(1, vm.ui.value.attachments.size)
        assertTrue(calls.isEmpty())
        vm.removeAttachment("content://a.pdf")
        assertTrue(vm.send("first task", ok))
        assertEquals(listOf("start:first task"), calls)
    }

    @Test fun attachmentSendInterruptedBySwitchRetainsTheOriginalDraftWithoutSendingInAnotherChat() = runTest {
        val imported = CompletableDeferred<ImportResult>()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true), importAttachments = { _, _ -> imported.await() }, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation("a")
        vm.input("A with file")
        vm.attach(listOf("content://a.pdf"))
        runCurrent()
        assertTrue(vm.send(vm.ui.value.input, ok))
        vm.openConversation("b")
        vm.input("B untouched")
        imported.complete(ImportResult(emptyList(), listOf("a.pdf")))
        runCurrent()
        assertEquals("B untouched", vm.ui.value.input)
        assertTrue(calls.none { it.startsWith("start:") })
        vm.openConversation("a")
        assertEquals("A with file", vm.ui.value.input)
        assertFalse(vm.ui.value.importing)
        assertEquals(1, vm.ui.value.attachments.size)
    }

    @Test fun androidSavedStateRestoresTextsButDoesNotOverwriteLiveDrafts() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val vm = vm(store)
        vm.openConversation("a")
        vm.input("A")
        vm.openConversation("b")
        vm.input("B")
        val saved = vm.saveDraftTexts()
        vm.input("newer B")
        vm.restoreDraftTexts(saved)
        assertEquals("newer B", vm.ui.value.input)
        val restored = vm(store)
        restored.restoreDraftTexts(saved)
        assertEquals("b", restored.ui.value.conversationId)
        assertEquals("B", restored.ui.value.input)
        restored.openConversation("a")
        assertEquals("A", restored.ui.value.input)
    }

    @Test fun consecutiveSharesRetainEditedTextAndPrivateImagesInTheirOwnConversations() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val shared = SharedDraftStore(tmp.newFolder())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, sharedDrafts = shared, shownTask = shown, activeConversations = active)
        runCurrent()
        shared.attachmentFile("one.jpg")!!.writeBytes(byteArrayOf(1))
        val image = SharedDraftAttachment("one.jpg", "one.jpg", 1)
        vm.openSharedDraft(SharedDraft("", "first share", image))
        val first = vm.ui.value.conversationId!!
        vm.input("edited share")
        vm.openSharedDraft(SharedDraft("", "second share"))
        val second = vm.ui.value.conversationId!!
        vm.openConversation(first)
        assertEquals("edited share", vm.ui.value.input)
        assertEquals("one.jpg", vm.ui.value.attachments.single().name)
        assertTrue(shared.attachmentFile("one.jpg")!!.exists())
        vm.openConversation(second)
        assertEquals("second share", vm.ui.value.input)
        vm.deleteConversation(first)
        assertFalse(shared.attachmentFile("one.jpg")!!.exists())
        assertEquals("second share", vm.ui.value.input)
    }

    @Test fun clearingSharedTextBeforeSwitchDoesNotRestoreTheOldShareOnRestart() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val shared = SharedDraftStore(tmp.newFolder())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, sharedDrafts = shared, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openSharedDraft(SharedDraft("", "clear me"))
        val id = vm.ui.value.conversationId!!
        vm.input("")
        vm.newConversation()
        assertTrue(shared.readAll().isEmpty())
        val restored = ChatViewModel(backgroundScope, state, stage, actions, store, sharedDrafts = shared, shownTask = shown, activeConversations = active)
        runCurrent()
        restored.openConversation(id)
        assertEquals("", restored.ui.value.input)
        assertNull(restored.ui.value.sharedDraft)
    }

    @Test fun blocksWhenPrerequisiteMissing() = runTest {
        val vm = vm()
        val check = Prerequisites.check(ready.copy(accessibility = AccessibilityState.Off), hasMainModel = false)
        assertFalse(vm.send("查天气", check))
        assertTrue(calls.isEmpty())
        assertEquals(listOf(Problem.NoModel), vm.ui.value.blocked)
        assertTrue(vm.ui.value.exchanges.isEmpty())

        assertTrue(vm.send("查天气", Prerequisites.check(ready.copy(notificationsAllowed = false), hasMainModel = true)))
        assertNull(vm.ui.value.blocked)
        assertEquals(listOf("start:查天气"), calls)
    }

    @Test fun showsStepsFromState() = runTest {
        val vm = vm()
        vm.send("打开设置看电量", ok)
        emit(TaskState.Running(0, "正在准备"))
        assertTrue(vm.ui.value.exchanges.single().steps.isEmpty())

        emit(TaskState.Running(1, ""))
        var steps = vm.ui.value.exchanges.single().steps
        assertTrue(steps.isEmpty())
        assertEquals("正在处理", liveLine(vm.ui.value.exchanges.single()))

        emit(TaskState.Running(1, "我先打开设置", "phone_launch_app"))
        assertTrue(vm.ui.value.exchanges.single().steps.isEmpty())
        did(1, "act", "phone_launch_app", "com.chat", "place_changed")
        steps = vm.ui.value.exchanges.single().steps
        assertEquals(StepRow(1, "打开 App · 聊天", "", StepState.Run), steps.single())
        assertEquals("打开 App · 聊天", liveLine(vm.ui.value.exchanges.single()))

        emit(TaskState.Running(2, "我先打开设置"))
        emit(TaskState.Running(2, "phone_observe", "phone_observe"))
        did(2, "observe", "phone_observe", "com.chat", title = "会话列表")
        did(2, "observe", "phone_diagnose", "com.chat", title = "会话列表")
        did(2, "observe", "phone_observe", null)
        steps = vm.ui.value.exchanges.single().steps
        assertEquals(listOf("打开 App · 聊天", "看了聊天的会话列表"), steps.map { it.text })
        assertEquals(listOf(StepState.Ok, StepState.Run), steps.map { it.state })

        emit(TaskState.WaitingTakeover("captcha", "出现滑块验证码"))
        val ex = vm.ui.value.exchanges.single()
        assertEquals(StepState.Wait, ex.steps.last().state)
        assertEquals("需要你处理", liveLine(ex))
        assertEquals(ExchangeStatus.NeedsTakeover("captcha", "出现滑块验证码"), ex.status)
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)

        vm.takeOver()
        assertEquals("takeOver", calls.last())
    }

    @Test fun mcpConnectorNamedOnLiveLineAndSteps() = runTest {
        val vm = vm()
        vm.send("查一下团队笔记", ok)
        emit(TaskState.Running(1, "我去笔记里找找", mcpConnector = "Team notes"))
        assertEquals("正在调用 Team notes MCP…", liveLine(vm.ui.value.exchanges.single()))

        acts.value = acts.value + RunEvent.Activity(0, 1, "act", "mcp_demo__search", null, "completed", mcpConnector = "Team notes")
        runCurrent()
        acts.value = acts.value + RunEvent.Activity(0, 2, "act", "mcp_demo__search", null, "some_error", failed = true, mcpConnector = "Team notes")
        runCurrent()
        emit(TaskState.Succeeded("找到了"))
        val steps = vm.ui.value.exchanges.single().steps
        assertEquals(StepRow(1, "已调用 Team notes MCP", "", StepState.Ok), steps[0])
        assertEquals(StepRow(2, "已调用 Team notes MCP", tr(R.string.step_failed), StepState.Ok), steps[1])
        assertFalse(steps.joinToString().contains("some_error") || steps.joinToString().contains("mcp_demo"))
    }

    @Test fun paymentTakeoverCarriesDetailsAndCanBeSkipped() = runTest {
        val vm = vm()
        vm.send("买一杯咖啡", ok)
        emit(TaskState.WaitingTakeover("payment", "请付款", item = "拿铁 大杯", amount = "¥18", address = "公司前台"))
        assertEquals(
            ExchangeStatus.NeedsTakeover("payment", "请付款", "拿铁 大杯", "¥18", "公司前台"),
            vm.ui.value.exchanges.single().status,
        )
        vm.skip()
        assertEquals("skip", calls.last())
    }

    @Test fun finalAnswerShownAsIs() = runTest {
        val vm = vm()
        vm.send("电量多少", ok)
        emit(TaskState.Running(1, "phone_observe", "phone_observe"))
        did(1, "observe", "phone_observe", "com.chat")
        emit(TaskState.Running(2, "phone_observe")) // 下一步还在等模型就结束了:这一行不留
        emit(TaskState.Succeeded("电量 86%,正在充电。来源:设置 › 电池"))
        val ex = vm.ui.value.exchanges.single()
        assertEquals(ExchangeStatus.Done("电量 86%,正在充电。来源:设置 › 电池", null), ex.status)
        assertEquals(listOf(StepRow(1, "看了聊天", "", StepState.Ok)), ex.steps)
        assertEquals(ComposerMode.Idle, vm.ui.value.composer)

        assertEquals("没有依据段落" to null, splitEvidence("没有依据段落"))
        assertEquals("已把亮度调到 50%。\n自动亮度已关闭。" to "设置 › 显示 页面的亮度滑块显示 50%,自动亮度开关为关",
            splitEvidence("已把亮度调到 50%。\n自动亮度已关闭。\n依据: 设置 › 显示 页面的亮度滑块显示 50%,自动亮度开关为关"))
        assertEquals("结论。" to "来自搜索结果第一条", splitEvidence("结论。证据：来自搜索结果第一条"))
    }

    @Test fun eachStepCarriesWhatItActuallyDid() = runTest {
        val vm = vm()
        vm.send("打开设置看电量", ok)
        emit(TaskState.Running(0, "正在准备"))
        did(1, "act", "phone_tap", "com.chat", "changed")
        did(1, "act", "phone_type_text", "com.other", "unknown_code", failed = true)
        val ex = vm.ui.value.exchanges.single()
        assertEquals(
            listOf(
                StepAction("点击", "聊天", "changed", false),
                StepAction("输入文字", "com.other", "unknown_code", true),
            ),
            ex.stepActions.getValue(1),
        )
        assertEquals(setOf(1), ex.stepActions.keys)
        val lines = ex.stepActions.getValue(1).map(ChatCopy::actionLine)
        assertEquals("点击 · 聊天 · ${tr(R.string.result_effective)}", lines[0])
        assertEquals("输入文字 · com.other · ${tr(R.string.step_failed)}", lines[1])
        lines.forEach { assertFalse(it, it.contains("phone_") || it.contains("unknown_code")) }
    }

    @Test fun unverifiedIsMarkedOnTheResult() = runTest {
        val vm = vm()
        vm.send("查余额", ok)
        emit(TaskState.Running(1, "phone_observe", "phone_observe"))
        emit(TaskState.Succeeded("余额 10 元", verified = false, note = "结果页受系统防截屏保护"))
        val ex = vm.ui.value.exchanges.single()
        assertEquals(ExchangeStatus.Done("余额 10 元", null, verified = false, note = "结果页受系统防截屏保护"), ex.status)
        assertEquals("办完了,但没能核实:结果页受系统防截屏保护", (ex.status as ExchangeStatus.Done).unverifiedLine)
        assertEquals(PipMode.Done, vm.ui.value.pip.mode)

        vm.send("再查", ok)
        emit(TaskState.Running(1, "phone_observe", "phone_observe"))
        emit(TaskState.Succeeded("余额 10 元"))
        assertNull((vm.ui.value.exchanges.last().status as ExchangeStatus.Done).unverifiedLine)
    }

    @Test fun liveLineUsesTheModelsReason() = runTest {
        var now = 1_000L
        val screen = MutableStateFlow(false)
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), screenOpen = screen, clock = { now },
            activities = acts, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("查上海到杭州的车次", ok)
        emit(TaskState.Running(1, "", "phone_launch_app", reason = "打开 12306"))
        did(1, "act", "phone_launch_app", "cn.railway")
        screen.value = true
        runCurrent()
        var ex = vm.ui.value.exchanges.single()
        assertEquals(StepRow(1, "打开 App · cn.railway", "", StepState.Run, "打开 12306"), ex.steps.single())
        assertEquals("打开 12306", liveLine(ex))
        assertTrue(vm.ui.value.operatingPhone)

        emit(TaskState.Running(2, ""))
        ex = vm.ui.value.exchanges.single()
        assertEquals(1, ex.steps.size)
        assertEquals("正在处理", liveLine(ex))

        emit(TaskState.Running(2, "", "phone_tap", reason = "正在 12306 搜索上海到杭州的车次"))
        assertEquals("正在 12306 搜索上海到杭州的车次", liveLine(vm.ui.value.exchanges.single()))
        did(2, "act", "phone_tap", "cn.railway", "changed")

        emit(TaskState.Held(TaskGate.LOCKED))
        assertFalse(vm.ui.value.operatingPhone)

        emit(TaskState.Running(3, "正在核实结果", reason = "正在核实结果"))
        did(3, "observe", "phone_observe", "cn.railway", title = "查询结果")
        now = 81_000L
        emit(TaskState.Succeeded("有 3 趟\n依据:12306 查询结果页"))
        ex = vm.ui.value.exchanges.single()
        assertEquals(80_000L, ex.elapsedMs)
        assertFalse(vm.ui.value.operatingPhone)
    }

    @Test fun livePlaceIsTheLatestTargetedApp() = runTest {
        val vm = vm()
        vm.send("看聊天", ok)
        emit(TaskState.Running(1, "", "phone_launch_app"))
        assertNull(vm.livePlace(vm.ui.value.exchanges.single()))
        did(1, "act", "phone_launch_app", "com.chat")
        did(2, "act", "phone_wait", null)
        val ex = vm.ui.value.exchanges.single()
        assertEquals("聊天", vm.livePlace(ex))
        assertEquals("正在操作聊天" to ChatCopy.Tone.Accent, ChatCopy.subtitle(ex, vm.livePlace(ex)))
    }

    @Test fun liveLinePrefersNarration() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("查车次", ok)
        emit(TaskState.Running(1, "先打开 12306 看看", "phone_launch_app", reason = "打开 12306", narration = "先打开 12306 看看"))
        assertEquals("先打开 12306 看看", liveLine(vm.ui.value.exchanges.single()))
        emit(TaskState.Running(2, "", "phone_tap", reason = "点搜索"))
        assertEquals("点搜索", liveLine(vm.ui.value.exchanges.single()))
    }

    @Test fun streamedTextIsVisibleDuringRequestAndClearedAtCompletion() = runTest {
        val vm = vm()
        vm.send("解释这个概念", ok)
        emit(TaskState.Running(1, "", preview = "第一段"))
        var ex = vm.ui.value.exchanges.single()
        assertEquals("第一段", ex.draft)
        assertTrue(ex.steps.isEmpty())
        assertEquals("正在处理", liveLine(ex))

        emit(TaskState.Running(1, "", preview = "第一段和第二段"))
        assertEquals("第一段和第二段", vm.ui.value.exchanges.single().draft)

        emit(TaskState.Succeeded("完整答复"))
        ex = vm.ui.value.exchanges.single()
        assertNull(ex.draft)
        assertEquals(ExchangeStatus.Done("完整答复", null), ex.status)
    }

    @Test fun unconfirmedItemsAreListedOnTheCard() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("看价格", ok)
        emit(TaskState.Running(1, "", "phone_observe"))
        emit(TaskState.Succeeded("咖啡豆 ¥79", verified = false, note = "未确认:79", unconfirmed = listOf("79")))
        val done = vm.ui.value.exchanges.single().status as ExchangeStatus.Done
        assertEquals("咖啡豆 ¥79", done.answer)
        assertNull(done.evidence)
        assertEquals("这几处没能确认:79", done.unverifiedLine)
    }

    @Test fun phoneHintOnlyWhileTheScreenIsOpen() = runTest {
        val screen = MutableStateFlow(false)
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), screenOpen = screen, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("算一下 1+1", ok)
        emit(TaskState.Running(1, "", "run_command"))
        assertFalse(vm.ui.value.operatingPhone)
        screen.value = true
        runCurrent()
        assertTrue(vm.ui.value.operatingPhone)
        emit(TaskState.Succeeded("2"))
        assertFalse(vm.ui.value.operatingPhone)
    }

    @Test fun answerPartsPrefersAStructuredEvidence() {
        assertEquals("电量 86%" to "设置 › 电池", answerParts("电量 86%\n依据:设置 › 电池"))
        assertEquals("电量 86%" to "电池页", answerParts("电量 86% ", evidence = " 电池页 "))
        assertEquals("电量 86%\n依据:设置 › 电池" to "电池页", answerParts("电量 86%\n依据:设置 › 电池", evidence = "电池页"))
        assertEquals("电量 86%" to "设置 › 电池", answerParts("电量 86%\n依据:设置 › 电池", evidence = " "))
        assertEquals("没有依据" to null, answerParts("没有依据"))
    }

    @Test fun evidenceSourceUsesRecordedSources() {
        val events = listOf(
            RunEvent.Media(1, 1, 1, "com.chat"),
            RunEvent.Media(2, 2, 3, "网站 www.12306.cn"),
            RunEvent.Sources(3, listOf(
                com.anztdree.anztdroid.core.safety.verify.AnswerSource(1, "screen", "com.chat", null, 1, listOf(1)),
                com.anztdree.anztdroid.core.safety.verify.AnswerSource(4, "web", "https://www.12306.cn/index", "车次查询", 3, emptyList()),
            )),
        )
        val source = evidenceSource(events) { if (it == "com.chat") "聊天" else it }
        assertEquals(EvidenceSource("www.12306.cn", listOf(1), listOf("第 1 步 · 聊天", "第 3 步 · www.12306.cn · 车次查询")), source)
        assertEquals("来源 · www.12306.cn · 1 张截图", sourceLabel(source))
    }

    @Test fun evidenceSourceIsTheLastSavedScreen() {
        val events = listOf(
            RunEvent.Media(1, 1, 1, "com.chat"),
            RunEvent.Media(2, 2, 3, "网站 www.12306.cn"),
            RunEvent.Media(3, 3, 3, null),
        )
        val source = evidenceSource(events) { if (it == "com.chat") "聊天" else it }
        assertEquals(EvidenceSource("www.12306.cn", listOf(2, 3)), source)
        assertEquals("来源 · www.12306.cn · 2 张截图", sourceLabel(source))
        assertEquals(EvidenceSource("聊天", listOf(1)), evidenceSource(events.take(1)) { if (it == "com.chat") "聊天" else it })
        assertEquals(EvidenceSource(null, emptyList()), evidenceSource(emptyList()))
        assertEquals("来源", sourceLabel(EvidenceSource(null, emptyList())))
        assertEquals("来源", sourceLabel(null))
    }

    @Test fun livePreviewVisibleOnlyWhileRunning() = runTest {
        val screen = MutableStateFlow(false)
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), screenOpen = screen, shownTask = shown, activeConversations = active).also { runCurrent() }
        assertFalse(vm.ui.value.pip.visible)
        vm.send("任务", ok)
        emit(TaskState.Running(1, "", null))
        screen.value = true
        runCurrent()
        assertTrue(vm.ui.value.pip.visible)
        assertEquals(PipMode.Running, vm.ui.value.pip.mode)

        emit(TaskState.Succeeded("好了"))
        assertTrue(vm.ui.value.pip.visible)
        assertEquals(PipMode.Done, vm.ui.value.pip.mode)
        advanceTimeBy(ChatViewModel.DONE_LINGER_MS + 1)
        runCurrent()
        assertFalse(vm.ui.value.pip.visible)

        screen.value = false
        runCurrent()
        vm.send("再来", ok)
        emit(TaskState.Running(1, "", null))
        screen.value = true
        runCurrent()
        assertTrue(vm.ui.value.pip.visible)
        emit(TaskState.Failed("出错了", FailKind.GaveUp))
        assertFalse(vm.ui.value.pip.visible)
    }

    @Test fun pipOnlyOnceTheTaskHasAScreen() = runTest {
        val screen = MutableStateFlow(false)
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), screenOpen = screen, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("打开设置看安卓版本", ok)
        assertFalse(vm.ui.value.pip.visible)
        emit(TaskState.Running(1, "phone_observe", "phone_observe"))
        assertFalse(vm.ui.value.pip.visible)
        vm.expandPip()
        assertFalse(vm.ui.value.pip.expanded)
        emit(TaskState.WaitingInput("哪个?", null))
        assertFalse(vm.ui.value.pip.visible)
        emit(TaskState.Running(2, "phone_launch_app", "phone_launch_app"))

        screen.value = true // 第一次 phone_launch_app 建了屏
        runCurrent()
        assertTrue(vm.ui.value.pip.visible)
        assertEquals(PipMode.Running, vm.ui.value.pip.mode)
        emit(TaskState.WaitingTakeover("login", "需要登录"))
        assertTrue(vm.ui.value.pip.visible)
        assertEquals(PipMode.NeedsYou, vm.ui.value.pip.mode)

        screen.value = false
        runCurrent()
        emit(TaskState.Succeeded("安卓 14\n依据:关于手机页"))
        assertTrue(vm.ui.value.pip.visible)
        assertEquals(PipMode.Done, vm.ui.value.pip.mode)
    }

    @Test fun chatOnlyTaskNeverShowsPip() = runTest {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), screenOpen = MutableStateFlow(false), shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("你好", ok)
        emit(TaskState.Running(1, "phone_observe", "phone_observe"))
        emit(TaskState.Running(2, ""))
        emit(TaskState.Succeeded("你好!", verified = false, reviewed = false))
        assertFalse(vm.ui.value.pip.visible)
        val done = vm.ui.value.exchanges.single().status as ExchangeStatus.Done
        assertEquals(ExchangeStatus.Done("你好!", null, verified = false, reviewed = false), done)
        assertNull(done.unverifiedLine)
    }

    @Test fun pipSnapsToNearestCorner() {
        val b = PipPhysics.Bounds(1080f, 2400f, 200f, 420f, margin = 30f, top = 300f, bottom = 250f)
        assertEquals(850f to 330f, b.position(Corner.TopEnd))
        assertEquals(30f to 1700f, b.position(Corner.BottomStart))
        assertEquals(Corner.TopEnd, PipPhysics.snapCorner(700f, 500f, 0f, 0f, b))
        assertEquals(Corner.BottomEnd, PipPhysics.snapCorner(700f, 500f, 0f, 2500f, b))
        assertEquals(Corner.BottomStart, PipPhysics.snapCorner(700f, 500f, -2000f, 2500f, b))
        assertEquals(499f, PipPhysics.project(1000f), 0.01f)
        val short = b.copy(height = 900f)
        assertEquals(30f to 330f, short.position(Corner.BottomStart))

        val spring = PipPhysics.Spring()
        var m = PipPhysics.Motion(0f, 0f)
        var max = 0f
        repeat(120) {
            m = spring.step(m, 100f, 1f / 60)
            max = maxOf(max, m.position)
        }
        assertTrue(spring.settled(m, 100f))
        assertTrue("overshoot $max", max <= 100.5f)
    }

    @Test fun pipAutoExpandsWhenNeedsUser() = runTest {
        val screen = MutableStateFlow(false)
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), screenOpen = screen, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("任务", ok)
        emit(TaskState.Running(1, "", null))
        screen.value = true
        runCurrent()
        assertFalse(vm.ui.value.pip.expanded)

        emit(TaskState.WaitingTakeover("login", "需要登录"))
        assertTrue(vm.ui.value.pip.expanded)
        assertEquals(PipMode.NeedsYou, vm.ui.value.pip.mode)

        vm.collapsePip()
        assertFalse(vm.ui.value.pip.expanded)
        stage.value = Takeover.Stage.HandedOver
        runCurrent()
        assertFalse(vm.ui.value.pip.expanded) // 同一次等待里不反复弹开
        assertEquals(Takeover.Stage.HandedOver, vm.ui.value.takeoverStage)

        emit(TaskState.Running(2, "", null))
        assertFalse(vm.ui.value.pip.expanded)
        emit(TaskState.WaitingInput("选哪个?", listOf("A", "B")))
        assertFalse(vm.ui.value.pip.expanded)
        assertEquals(PipMode.NeedsYou, vm.ui.value.pip.mode)
        assertEquals(ComposerMode.Answer, vm.ui.value.composer)
        assertTrue(vm.send("A", ok))
        assertEquals("answer@${vm.ui.value.conversationId}:A", calls.last())
    }

    @Test fun sharedDraftIsFreshPersistentAndNeverRunsBeforeExplicitSend() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active)
        runCurrent()

        assertTrue(vm.openSharedDraft(SharedDraft("", "https://example.com")))
        val first = vm.ui.value.conversationId!!
        assertEquals("https://example.com", vm.ui.value.sharedDraft?.text)
        assertEquals(CurrentChat.Open(first), conversations.currentChat())
        assertTrue(conversations.list().isEmpty())
        assertTrue(calls.isEmpty())

        assertTrue(vm.openSharedDraft(SharedDraft("", "https://example.com")))
        val second = vm.ui.value.conversationId!!
        assertTrue(first != second)
        assertEquals(second, drafts.read()?.conversationId)
        assertTrue(conversations.list().isEmpty())
        assertTrue(calls.isEmpty())

        val restored = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active)
        runCurrent()
        assertEquals(second, restored.ui.value.conversationId)
        assertEquals("https://example.com", restored.ui.value.sharedDraft?.text)
        assertTrue(calls.isEmpty())

        assertTrue(restored.send("https://example.com", ok))
        assertEquals(listOf("start:https://example.com"), calls)
        assertEquals(listOf(first), drafts.readAll().map { it.conversationId })
    }

    @Test fun restoringSharedDraftKeepsAlreadyReadAttachmentCapability() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        val initial = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active).also { runCurrent() }
        assertTrue(initial.openSharedDraft(SharedDraft("", "分享草稿")))

        val immediate = kotlinx.coroutines.CoroutineScope(
            backgroundScope.coroutineContext + kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler),
        )
        val restored = ChatViewModel(
            immediate, state, stage, actions, conversations,
            sandboxReady = MutableStateFlow(true), sharedDrafts = drafts, shownTask = shown, activeConversations = active,
        )
        assertEquals("分享草稿", restored.ui.value.sharedDraft?.text)
        assertTrue(restored.ui.value.attachEnabled)
    }

    @Test fun sharedDraftImageUsesTheExistingAttachmentImportAndSendPath() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        drafts.attachmentFile("shared.jpg")!!.writeBytes(byteArrayOf(1, 2, 3))
        val imported = mutableListOf<List<String>>()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" },
            importAttachments = { _, uris ->
                imported += uris
                ImportResult(listOf("/workspace/inbox/photo.jpg" to 3L), emptyList())
            }, shownTask = shown, activeConversations = active,
        )
        runCurrent()
        val image = SharedDraftAttachment("shared.jpg", "photo.jpg", 3)
        assertTrue(vm.openSharedDraft(SharedDraft("", "说明这张图", image)))
        assertEquals(PendingAttachment("content://mika.shared/shared.jpg", "photo.jpg", 3, photo = true),
            vm.ui.value.attachments.single())
        assertTrue(imported.isEmpty())
        assertTrue(calls.isEmpty())

        assertTrue(vm.send("说明这张图", ok))
        runCurrent()
        assertEquals(listOf(listOf("content://mika.shared/shared.jpg")), imported)
        assertEquals(listOf("start:说明这张图\n附件:/workspace/inbox/photo.jpg(3 B)"), calls)
        assertNull(drafts.read())
        assertFalse(drafts.attachmentFile("shared.jpg")!!.exists())
    }

    @Test fun sharedDocumentRestoresAsAFileAndSurvivesAFailedSend() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        val document = SharedDraftAttachment("unique.pdf", "周报.pdf", 3, photo = false)
        val file = drafts.attachmentFile(document.fileName)!!
        file.writeBytes(byteArrayOf(1, 2, 3))
        val initial = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active)
        runCurrent()
        assertTrue(initial.openSharedDraft(SharedDraft("", "", document)))

        val pending = PendingAttachment("content://mika.shared/unique.pdf", "周报.pdf", 3, photo = false)
        var attempts = 0
        val restored = ChatViewModel(
            backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" },
            importAttachments = { _, uris ->
                assertEquals(listOf(pending.uri), uris)
                if (++attempts == 1) ImportResult(emptyList(), listOf(document.name))
                else ImportResult(listOf("/workspace/inbox/周报.pdf" to document.size), emptyList())
            }, shownTask = shown, activeConversations = active,
        )
        runCurrent()
        assertEquals(listOf(pending), restored.ui.value.attachments)
        assertEquals(0, attempts)
        assertTrue(calls.isEmpty())

        assertTrue(restored.send("", ok))
        runCurrent()
        assertTrue(calls.isEmpty())
        assertEquals(document, drafts.read()?.attachment)
        assertEquals(listOf(pending), restored.ui.value.attachments)

        assertTrue(restored.send("", ok))
        runCurrent()
        assertEquals(listOf("start:附件:/workspace/inbox/周报.pdf(3 B)"), calls)
        assertNull(drafts.read())
        assertFalse(file.exists())
    }

    @Test fun olderAttachmentImportCannotClearANewerSharedDraft() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        drafts.attachmentFile("first.jpg")!!.writeBytes(byteArrayOf(1))
        drafts.attachmentFile("second.jpg")!!.writeBytes(byteArrayOf(2))
        val releaseImport = CompletableDeferred<Unit>()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" },
            importAttachments = { _, _ ->
                releaseImport.await()
                com.anztdree.anztdroid.cap.sandbox.ImportResult(listOf("/workspace/inbox/first.jpg" to 1L), emptyList())
            }, shownTask = shown, activeConversations = active,
        )
        runCurrent()
        val first = SharedDraftAttachment("first.jpg", "first.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "第一份", first)))
        val firstId = vm.ui.value.conversationId
        assertTrue(vm.send("第一份", ok))
        assertTrue(vm.ui.value.importing)

        val second = SharedDraftAttachment("second.jpg", "second.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "", second)))
        val secondId = vm.ui.value.conversationId
        releaseImport.complete(Unit)
        runCurrent()
        assertEquals(secondId, vm.ui.value.conversationId)
        assertEquals(second, vm.ui.value.sharedDraft?.attachment)
        assertEquals(listOf("content://mika.shared/second.jpg"), vm.ui.value.attachments.map { it.uri })
        assertTrue(calls.isEmpty())

        vm.removeAttachment("content://mika.shared/second.jpg")
        assertNull(vm.ui.value.sharedDraft)
        assertTrue(vm.ui.value.attachments.isEmpty())
        assertEquals(listOf(firstId), drafts.readAll().map { it.conversationId })
        assertTrue(drafts.attachmentFile("first.jpg")!!.exists())
        assertFalse(drafts.attachmentFile("second.jpg")!!.exists())
    }

    @Test fun inactiveSharedDraftDoesNotReplaceAnotherCurrentConversation() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active)
        runCurrent()
        assertTrue(vm.openSharedDraft(SharedDraft("", "draft")))
        assertFalse(vm.openSharedDraft(SharedDraft("", " ")))
        assertEquals("draft", vm.ui.value.sharedDraft?.text)

        conversations.setCurrent(CurrentChat.Fresh)
        val recreated = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active)
        runCurrent()
        assertNull(recreated.ui.value.conversationId)
        assertNull(recreated.ui.value.sharedDraft)
        assertEquals("draft", drafts.read()?.text)
        assertTrue(calls.isEmpty())
    }

    @Test fun shareInCurrentConversationPrefillsDirectlyAndPreservesHistoryOnRestart() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val existing = conversations.newConversation()
        conversations.append(existing, Turn("上一轮问题", "上一轮回答", "succeeded"))
        val drafts = SharedDraftStore(tmp.newFolder())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active)
        runCurrent()

        vm.openConversation(existing)
        assertEquals(existing, vm.ui.value.conversationId)
        assertEquals(1, vm.ui.value.exchanges.size)
        assertTrue(vm.openSharedDraft(SharedDraft("", "后台分享文字"), inCurrentConversation = true))
        assertEquals(existing, vm.ui.value.conversationId)
        assertNull(vm.ui.value.pendingSharedDraft)
        assertEquals("后台分享文字", vm.ui.value.input)
        assertEquals("后台分享文字", vm.ui.value.sharedDraft?.text)
        assertEquals(1, vm.ui.value.exchanges.size)
        assertEquals("上一轮问题", vm.ui.value.exchanges.single().goal)

        vm.input("修改后的分享文字")
        val restored = ChatViewModel(backgroundScope, state, stage, actions, conversations, sharedDrafts = drafts, shownTask = shown, activeConversations = active)
        runCurrent()
        assertEquals(existing, restored.ui.value.conversationId)
        assertEquals("修改后的分享文字", restored.ui.value.input)
        assertEquals(listOf("上一轮问题"), restored.ui.value.exchanges.map { it.goal })
    }

    @Test fun shareInCurrentConversationPromptsWhenDraftExistsAndSupportsReplaceOrCancel() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        drafts.attachmentFile("old.jpg")!!.writeBytes(byteArrayOf(1))
        drafts.attachmentFile("cancelled.jpg")!!.writeBytes(byteArrayOf(2))
        drafts.attachmentFile("replaced.jpg")!!.writeBytes(byteArrayOf(3))
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" }, shownTask = shown, activeConversations = active,
        )
        runCurrent()

        val oldImage = SharedDraftAttachment("old.jpg", "old.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "原有草稿", oldImage), inCurrentConversation = true))
        val currentId = vm.ui.value.conversationId!!
        vm.quote(QuoteMessage.From.anztdroid, "被引用的回复")

        val cancelledImage = SharedDraftAttachment("cancelled.jpg", "cancelled.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "将被取消的分享", cancelledImage), inCurrentConversation = true))
        assertEquals("将被取消的分享", vm.ui.value.pendingSharedDraft?.text)
        assertEquals("原有草稿", vm.ui.value.input)
        assertNotNull(vm.ui.value.quote)

        val missingImage = cancelledImage.copy(fileName = "missing.jpg")
        assertFalse(vm.openSharedDraft(SharedDraft("", "无效的替换", missingImage), inCurrentConversation = true))
        assertEquals("将被取消的分享", vm.ui.value.pendingSharedDraft?.text)
        assertEquals(vm.ui.value.pendingSharedDraft, drafts.readPending())
        assertTrue(drafts.attachmentFile("cancelled.jpg")!!.isFile)

        vm.cancelPendingSharedDraft()
        assertNull(vm.ui.value.pendingSharedDraft)
        assertEquals("原有草稿", vm.ui.value.input)
        assertNotNull(vm.ui.value.quote)
        assertTrue(drafts.attachmentFile("old.jpg")!!.exists())
        assertFalse(drafts.attachmentFile("cancelled.jpg")!!.exists())

        val replacedImage = SharedDraftAttachment("replaced.jpg", "replaced.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "确认替换的分享", replacedImage), inCurrentConversation = true))
        drafts.cleanup()
        assertTrue(drafts.attachmentFile("replaced.jpg")!!.exists())
        val restored = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" }, shownTask = shown, activeConversations = active,
        )
        runCurrent()
        assertEquals("确认替换的分享", restored.ui.value.pendingSharedDraft?.text)
        assertTrue(restored.confirmPendingSharedDraft())
        assertNull(restored.ui.value.pendingSharedDraft)
        assertEquals(currentId, restored.ui.value.conversationId)
        assertEquals("确认替换的分享", restored.ui.value.input)
        assertNull(restored.ui.value.quote)
        assertEquals(listOf("content://mika.shared/replaced.jpg"), restored.ui.value.attachments.map { it.uri })
        assertFalse(drafts.attachmentFile("old.jpg")!!.exists())
        assertTrue(drafts.attachmentFile("replaced.jpg")!!.exists())
    }

    @Test fun shareIntoCurrentConversationDuringAttachmentImportDoesNotPromptOrDeleteImportingFile() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        drafts.attachmentFile("first.jpg")!!.writeBytes(byteArrayOf(1))
        drafts.attachmentFile("second.jpg")!!.writeBytes(byteArrayOf(2))
        val releaseImport = CompletableDeferred<Unit>()
        var firstFileExistedDuringImport = false
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" },
            importAttachments = { _, _ ->
                releaseImport.await()
                firstFileExistedDuringImport = drafts.attachmentFile("first.jpg")!!.exists()
                ImportResult(listOf("/workspace/inbox/first.jpg" to 1L), emptyList())
            }, shownTask = shown, activeConversations = active,
        )
        runCurrent()

        val first = SharedDraftAttachment("first.jpg", "first.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "看图", first), inCurrentConversation = true))
        assertTrue(vm.send("看图", ok))
        assertTrue(vm.ui.value.importing)

        val second = SharedDraftAttachment("second.jpg", "second.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "看图", second), inCurrentConversation = true))
        assertNull(vm.ui.value.pendingSharedDraft)
        assertTrue(drafts.attachmentFile("first.jpg")!!.exists())

        releaseImport.complete(Unit)
        runCurrent()
        assertTrue(firstFileExistedDuringImport)
        assertFalse(drafts.attachmentFile("first.jpg")!!.exists())
        assertTrue(drafts.attachmentFile("second.jpg")!!.exists())
        assertEquals("看图", vm.ui.value.input)
        assertEquals(listOf("content://mika.shared/second.jpg"), vm.ui.value.attachments.map { it.uri })
    }

    @Test fun editingSharedTextDuringImportStillClearsSentAttachmentsAndSharedDraft() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        drafts.attachmentFile("shot.jpg")!!.writeBytes(byteArrayOf(1))
        val releaseImport = CompletableDeferred<Unit>()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" },
            importAttachments = { _, _ ->
                releaseImport.await()
                ImportResult(listOf("/workspace/inbox/shot.jpg" to 1L), emptyList())
            }, shownTask = shown, activeConversations = active,
        )
        runCurrent()

        val shot = SharedDraftAttachment("shot.jpg", "shot.jpg", 1)
        assertTrue(vm.openSharedDraft(SharedDraft("", "看图", shot), inCurrentConversation = true))
        assertTrue(vm.send("看图", ok))
        assertTrue(vm.ui.value.importing)

        vm.input("看图改")
        releaseImport.complete(Unit)
        runCurrent()
        assertTrue(vm.ui.value.attachments.isEmpty())
        assertNull(vm.ui.value.sharedDraft)
        assertNull(drafts.read())
        assertFalse(drafts.attachmentFile("shot.jpg")!!.exists())
    }

    @Test fun multiFileSharedDraftSupportsPartialRemovalOverLimitAndSendingAll() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        drafts.attachmentFile("a.jpg")!!.writeBytes(byteArrayOf(1, 2))
        drafts.attachmentFile("b.pdf")!!.writeBytes(byteArrayOf(3, 4, 5))
        drafts.attachmentFile("c.png")!!.writeBytes(byteArrayOf(6))
        val imported = mutableListOf<List<String>>()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" },
            importAttachments = { _, uris ->
                imported += uris
                ImportResult(listOf("/workspace/inbox/a.jpg" to 2L, "/workspace/inbox/c.png" to 1L), emptyList())
            }, shownTask = shown, activeConversations = active,
        )
        runCurrent()
        val a = SharedDraftAttachment("a.jpg", "a.jpg", 2, photo = true)
        val b = SharedDraftAttachment("b.pdf", "b.pdf", 3, photo = false)
        val c = SharedDraftAttachment("c.png", "c.png", 1, photo = true)
        val failure = com.anztdree.anztdroid.cap.sandbox.AttachmentFailure(
            "huge.zip", com.anztdree.anztdroid.cap.sandbox.AttachmentFailureReason.TOO_LARGE,
        )
        assertTrue(vm.openSharedDraft(SharedDraft("", "一起看", listOf(a, b, c)), rejected = listOf(failure), overLimit = 2))
        assertEquals(listOf("a.jpg", "b.pdf", "c.png"), vm.ui.value.attachments.map { it.name })
        assertEquals(listOf(failure), vm.ui.value.rejectedAttachments)
        assertEquals(2, vm.ui.value.overLimit)

        vm.removeAttachment("content://mika.shared/b.pdf")
        assertEquals(listOf("a.jpg", "c.png"), vm.ui.value.attachments.map { it.name })
        assertEquals(listOf(a, c), vm.ui.value.sharedDraft?.attachments)
        assertFalse(drafts.attachmentFile("b.pdf")!!.exists())
        assertTrue(drafts.attachmentFile("a.jpg")!!.exists())
        assertTrue(drafts.attachmentFile("c.png")!!.exists())
        assertEquals(listOf(a, c), SharedDraftStore(drafts.attachmentFile("a.jpg")!!.parentFile!!).read()?.attachments)

        assertTrue(vm.send("一起看", ok))
        runCurrent()
        assertEquals(listOf(listOf("content://mika.shared/a.jpg", "content://mika.shared/c.png")), imported)
        assertEquals(listOf("start:一起看\n附件:/workspace/inbox/a.jpg(2 B)\n附件:/workspace/inbox/c.png(1 B)"), calls)
        assertNull(drafts.read())
        assertFalse(drafts.attachmentFile("a.jpg")!!.exists())
        assertFalse(drafts.attachmentFile("c.png")!!.exists())
    }

    @Test fun multiFilePendingSharePreservesWarningsOnConfirmAndProtectsAllDuringImport() = runTest {
        val conversations = ConversationStore(tmp.newFolder())
        val drafts = SharedDraftStore(tmp.newFolder())
        drafts.attachmentFile("p1.jpg")!!.writeBytes(byteArrayOf(1))
        drafts.attachmentFile("p2.pdf")!!.writeBytes(byteArrayOf(2))
        drafts.attachmentFile("n1.jpg")!!.writeBytes(byteArrayOf(3))
        val releaseImport = CompletableDeferred<Unit>()
        var bothExisted = false
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            sharedDrafts = drafts,
            sharedDraftUri = { "content://mika.shared/${it.fileName}" },
            importAttachments = { _, _ ->
                releaseImport.await()
                bothExisted = drafts.attachmentFile("p1.jpg")!!.exists() && drafts.attachmentFile("p2.pdf")!!.exists()
                ImportResult(listOf("/workspace/inbox/p1.jpg" to 1L, "/workspace/inbox/p2.pdf" to 1L), emptyList())
            }, shownTask = shown, activeConversations = active,
        )
        runCurrent()
        vm.input("已有输入")

        val p1 = SharedDraftAttachment("p1.jpg", "p1.jpg", 1, photo = true)
        val p2 = SharedDraftAttachment("p2.pdf", "p2.pdf", 1, photo = false)
        val failure = com.anztdree.anztdroid.cap.sandbox.AttachmentFailure(
            "bad.bin", com.anztdree.anztdroid.cap.sandbox.AttachmentFailureReason.IO_ERROR,
        )
        assertTrue(vm.openSharedDraft(SharedDraft("", "新多图", listOf(p1, p2)), inCurrentConversation = true, rejected = listOf(failure), overLimit = 1))
        assertNotNull(vm.ui.value.pendingSharedDraft)
        assertTrue(vm.confirmPendingSharedDraft())
        assertEquals(listOf("p1.jpg", "p2.pdf"), vm.ui.value.attachments.map { it.name })
        assertEquals(listOf(failure), vm.ui.value.rejectedAttachments)
        assertEquals(1, vm.ui.value.overLimit)

        assertTrue(vm.send("新多图", ok))
        assertTrue(vm.ui.value.importing)
        val n1 = SharedDraftAttachment("n1.jpg", "n1.jpg", 1, photo = true)
        assertTrue(vm.openSharedDraft(SharedDraft("", "覆盖", listOf(n1)), inCurrentConversation = true))
        assertTrue(drafts.attachmentFile("p1.jpg")!!.exists())
        assertTrue(drafts.attachmentFile("p2.pdf")!!.exists())

        releaseImport.complete(Unit)
        runCurrent()
        assertTrue(bothExisted)
        assertFalse(drafts.attachmentFile("p1.jpg")!!.exists())
        assertFalse(drafts.attachmentFile("p2.pdf")!!.exists())
        assertTrue(drafts.attachmentFile("n1.jpg")!!.exists())
    }

    private fun TestScope.raceVm(): ChatViewModel {
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            shownTask = shown, activeConversations = active).also { runCurrent() }
        assertTrue(vm.send("订会议室", ok))
        assertEquals(listOf("start:订会议室"), calls)
        val mine = vm.ui.value.conversationId!!
        active.value = listOf("remote")
        shown.value = "remote" to TaskState.Running(3, "查快递")
        emit(TaskState.Running(3, "查快递"))
        assertEquals("订会议室", vm.ui.value.exchanges.single().goal)
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.single().status)
        val queued = TaskState.Held(GateReason.queued("排队中:前面还有 1 个任务"))
        active.value = listOf("remote", mine)
        shown.value = mine to queued
        emit(queued)
        return vm
    }

    @Test fun messageQueuedBehindATaskStartedElsewhereStartsAfterIt() = runTest {
        val vm = raceVm()
        val mine = vm.ui.value.conversationId!!
        assertEquals(ExchangeStatus.Queued("排队中:前面还有 1 个任务"), vm.ui.value.exchanges.single().status)
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)
        active.value = listOf(mine)
        shown.value = mine to TaskState.Running(1, "打开日历", reason = "打开日历")
        emit(TaskState.Running(1, "打开日历", reason = "打开日历"))
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.single().status)
        shown.value = mine to TaskState.Succeeded("订好了")
        emit(TaskState.Succeeded("订好了"))
        assertEquals("订好了", (vm.ui.value.exchanges.single().status as ExchangeStatus.Done).answer)
    }

    @Test fun stopWhileQueuedInServiceCancelsOnlyThisMessage() = runTest {
        val vm = raceVm()
        val mine = vm.ui.value.conversationId!!
        vm.cancel()
        assertEquals("cancel@$mine", calls.last())
        assertFalse("cancel" in calls)
    }

    @Test fun historyLoadsWhenOpeningConversation() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        store.append(id, Turn("查天气", "晴\n依据:天气 App", "succeeded"))
        store.append(id, Turn("订票", "验证码过不去", "failed"))
        store.append(id, Turn("查余额", "余额 10 元\n依据:钱包页", "unverified", note = "防截屏"))
        val vm = vm(store)
        vm.openConversation(id)
        val ex = vm.ui.value.exchanges
        assertEquals(listOf("查天气", "订票", "查余额"), ex.map { it.goal })
        assertEquals(ExchangeStatus.Done("余额 10 元", "钱包页", verified = false, note = "防截屏"), ex[2].status)
        assertEquals(ExchangeStatus.Done("晴", "天气 App"), ex[0].status)
        assertEquals(ExchangeStatus.Failed("验证码过不去"), ex[1].status)

        vm.send("再查一次", ok)
        assertEquals("start:再查一次", calls.last())
        assertEquals(id, vm.ui.value.conversationId)
    }

    @Test fun confirmationCardShowsButtons() = runTest {
        val vm = vm()
        assertTrue(vm.send("给张三发明天见", ok))
        emit(TaskState.Running(3, "打字", "phone_type_text"))
        did(3, "act", "phone_type_text", "com.chat", "changed")
        val waiting = TaskState.WaitingConfirmation(ConfirmationRequest(IrrevAction.send, "张三", "明天见", null, "com.chat"))
        emit(waiting)
        val ex = vm.ui.value.exchanges.last()
        assertEquals(ExchangeStatus.NeedsConfirmation("要你同意:发送", "在 聊天\n对象:张三\n内容:明天见", ConfirmationNotifier.requestKey(waiting)), ex.status)
        assertEquals(StepState.Wait, ex.steps.last().state)
        assertEquals(PipMode.NeedsYou, vm.ui.value.pip.mode)
        assertEquals("等你同意", liveLine(ex))
        assertFalse(vm.ui.value.operatingPhone)
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)
        emit(TaskState.Running(4, "", null))
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.last().status)
    }

    @Test fun approveCallsAction() = runTest {
        val vm = vm()
        vm.send("删掉旧照片", ok)
        emit(TaskState.Running(1, "处理中"))
        val id = vm.ui.value.conversationId
        vm.approve(7)
        vm.decline(8)
        assertEquals(listOf("approve@$id:7", "decline@$id:8"), calls.drop(1))
    }

    @Test fun endedTaskCarriesItsRunId() = runTest {
        val endedRunId = MutableStateFlow<String?>("r-before")
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        store.append(id, Turn("查天气", "晴", "succeeded", runId = "r-old"))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, endedRunId = endedRunId, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation(id)
        assertEquals("r-old", vm.ui.value.exchanges.single().runId)

        vm.send("查电量", ok)
        emit(TaskState.Running(1, "看看", "phone_observe"))
        assertNull(vm.ui.value.exchanges.last().runId) // 还在跑时不给入口
        endedRunId.value = "r-new"
        emit(TaskState.Succeeded("85%"))
        assertEquals("r-new", vm.ui.value.exchanges.last().runId)

        vm.send("再查", ok)
        emit(TaskState.Running(1, "看看", "phone_observe"))
        endedRunId.value = "r-next"
        runCurrent()
        assertEquals("r-new", vm.ui.value.exchanges[1].runId)
        emit(TaskState.Failed("没找到", FailKind.GaveUp))
        assertEquals("r-next", vm.ui.value.exchanges[2].runId)
        assertEquals("r-new", vm.ui.value.exchanges[1].runId)
    }

    @Test fun stoppedTurnShowsSummaryWhenItArrives() = runTest {
        val endedRunId = MutableStateFlow<String?>(null)
        val summarizing = MutableStateFlow<Set<String>>(emptySet())
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, endedRunId = endedRunId, summarizing = summarizing, io = testIo(), shownTask = shown, activeConversations = active)
        runCurrent()
        vm.openConversation(id)
        vm.send("看四个设置页", ok)
        emit(TaskState.Running(1, "看看", "phone_launch_app"))
        vm.cancel()
        assertEquals("cancel@$id", calls.last())
        summarizing.value = setOf("r1")
        endedRunId.value = "r1"
        emit(TaskState.Cancelled)
        store.append(id, Turn("看四个设置页", "已取消", "cancelled", runId = "r1"))
        runCurrent()
        assertEquals(ExchangeStatus.Cancelled(summarizing = true), vm.ui.value.exchanges.single().status)
        assertEquals(ComposerMode.Idle, vm.ui.value.composer)

        store.updateTurn(id, "r1") { it.copy(outcome = "停止前看完了网络、蓝牙;显示、声音还没看。") }
        runCurrent()
        summarizing.value = emptySet()
        runCurrent()
        val ex = vm.ui.value.exchanges.single()
        assertEquals(ExchangeStatus.Cancelled("停止前看完了网络、蓝牙;显示、声音还没看。"), ex.status)
        assertEquals("r1", ex.runId)
        vm.newConversation()
        vm.openConversation(id)
        assertEquals(ExchangeStatus.Cancelled("停止前看完了网络、蓝牙;显示、声音还没看。"), vm.ui.value.exchanges.single().status)
    }

    @Test fun stoppedTurnWithoutSummaryDropsTheHint() = runTest {
        val endedRunId = MutableStateFlow<String?>(null)
        val summarizing = MutableStateFlow<Set<String>>(emptySet())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), endedRunId = endedRunId, summarizing = summarizing, shownTask = shown, activeConversations = active)
        runCurrent()
        vm.send("看设置", ok)
        emit(TaskState.Running(1, "看看", "phone_launch_app"))
        summarizing.value = setOf("r2")
        endedRunId.value = "r2"
        emit(TaskState.Cancelled)
        assertEquals(ExchangeStatus.Cancelled(summarizing = true), vm.ui.value.exchanges.single().status)
        summarizing.value = emptySet()
        runCurrent()
        assertEquals(ExchangeStatus.Cancelled(), vm.ui.value.exchanges.single().status)
    }

    @Test fun conversationSwitchesKeepOwnAttachmentsAndCapability() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("第一件事", "好了", "succeeded"))
        store.append("b", Turn("第二件事", "好了", "succeeded"))
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, store,
            sandboxReady = MutableStateFlow(true),
            shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.openConversation("a")
        vm.attach(listOf("content://draft/a"))
        runCurrent()
        val pending = vm.ui.value.attachments
        assertEquals(listOf("content://draft/a"), pending.map { it.uri })

        vm.openConversation("b")
        assertTrue(vm.ui.value.attachEnabled)
        assertTrue(vm.ui.value.attachments.isEmpty())
        vm.openConversation("a")
        assertTrue(vm.ui.value.attachEnabled)
        assertEquals(pending, vm.ui.value.attachments)

        vm.newConversation()
        assertTrue(vm.ui.value.attachEnabled)
        assertTrue(vm.ui.value.attachments.isEmpty())
        vm.openConversation("a")
        assertTrue(vm.ui.value.attachEnabled)
        assertEquals(pending, vm.ui.value.attachments)
    }

    @Test fun partialAttachmentFailureKeepsDraftUntilFailedFileIsRemoved() = runTest {
        val sandbox = MutableStateFlow(false)
        val imported = mutableListOf<Pair<String, List<String>>>()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = sandbox,
            importAttachments = { id, uris ->
                imported += id to uris
                ImportResult(
                    listOf("/workspace/inbox/报表 (1).csv" to 2048L),
                    if (uris.size > 1) listOf("big.iso") else emptyList(),
                    if (uris.size > 1) listOf(com.anztdree.anztdroid.cap.sandbox.AttachmentFailure("big.iso", com.anztdree.anztdroid.cap.sandbox.AttachmentFailureReason.TOO_LARGE)) else emptyList(),
                )
            },
            describeAttachments = { uris -> uris.map { PendingAttachment(it, if (it.endsWith("1")) "报表.csv" else "big.iso", 10L) } }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        assertFalse(vm.ui.value.attachEnabled)
        vm.attach(listOf("content://x/1"))
        runCurrent()
        assertTrue(vm.ui.value.attachments.isEmpty())

        sandbox.value = true
        runCurrent()
        assertTrue(vm.ui.value.attachEnabled)
        vm.attach(listOf("content://x/1", "content://x/2"))
        runCurrent()
        assertEquals(listOf("content://x/1", "content://x/2"), vm.ui.value.attachments.map { it.uri })
        assertTrue(imported.isEmpty())

        vm.input("汇总一下")
        assertTrue(vm.send(vm.ui.value.input, ok))
        runCurrent()
        val id = vm.ui.value.conversationId!!
        assertEquals(listOf(id to listOf("content://x/1", "content://x/2")), imported)
        assertTrue(calls.isEmpty())
        assertEquals("汇总一下", vm.ui.value.input)
        assertEquals(listOf("content://x/1", "content://x/2"), vm.ui.value.attachments.map { it.uri })
        assertEquals(listOf("big.iso"), vm.ui.value.rejectedAttachments.map { it.name })
        assertEquals(com.anztdree.anztdroid.cap.sandbox.AttachmentFailureReason.TOO_LARGE, vm.ui.value.rejectedAttachments.single().reason)
        assertFalse(vm.ui.value.importing)

        vm.removeAttachment("content://x/2")
        assertTrue(vm.send(vm.ui.value.input, ok))
        runCurrent()
        assertEquals(id to listOf("content://x/1"), imported.last())
        assertEquals(listOf("start:汇总一下\n附件:/workspace/inbox/报表 (1).csv(2 KB)"), calls)
        assertTrue(vm.ui.value.attachments.isEmpty())
        assertTrue(vm.ui.value.input.isEmpty())
        emit(TaskState.Running(1, "在做"))
        vm.attach(listOf("content://x/3"))
        runCurrent()
        assertTrue(vm.ui.value.attachments.isEmpty())
    }

    @Test fun attachmentsAloneCanBeSent() = runTest {
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true),
            importAttachments = { _, _ -> com.anztdree.anztdroid.cap.sandbox.ImportResult(listOf("/workspace/inbox/a.jpg" to 3L * 1024 * 1024), emptyList()) }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        assertTrue(vm.toggleAttachment(PendingAttachment("content://m/1", "a.jpg", 1L)))
        assertTrue(vm.send("", ok))
        runCurrent()
        assertEquals(listOf("start:附件:/workspace/inbox/a.jpg(3.0 MB)"), calls)
    }

    @Test fun failedImportWithTextKeepsDraftAndCanBeRetried() = runTest {
        var fails = true
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true),
            importAttachments = { _, _ ->
                if (fails) throw java.io.IOException("read failed")
                ImportResult(listOf("/workspace/inbox/a.pdf" to 1L), emptyList())
            }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.input("分析这个文件")
        vm.toggleAttachment(PendingAttachment("content://a", "a.pdf", 1L))
        assertTrue(vm.send(vm.ui.value.input, ok))
        runCurrent()
        assertTrue(calls.isEmpty())
        assertEquals("分析这个文件", vm.ui.value.input)
        assertEquals(listOf("a.pdf"), vm.ui.value.attachments.map { it.name })
        assertEquals(listOf("a.pdf"), vm.ui.value.rejectedAttachments.map { it.name })
        fails = false
        assertTrue(vm.send(vm.ui.value.input, ok))
        runCurrent()
        assertEquals(listOf("start:分析这个文件\n附件:/workspace/inbox/a.pdf(1 B)"), calls)
        assertTrue(vm.ui.value.attachments.isEmpty())
    }

    @Test fun nothingIsSentWhenEveryAttachmentFailsAndThereAreNoWords() = runTest {
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true),
            importAttachments = { _, _ -> com.anztdree.anztdroid.cap.sandbox.ImportResult(emptyList(), listOf("huge.mov")) }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.toggleAttachment(PendingAttachment("content://m/1", "huge.mov", 1L))
        vm.send("", ok)
        runCurrent()
        assertTrue(calls.isEmpty())
        assertTrue(vm.ui.value.exchanges.isEmpty())
        assertEquals(listOf("huge.mov"), vm.ui.value.rejectedAttachments.map { it.name })
    }

    @Test fun pickingPhotosStopsAtTheLimit() = runTest {
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            sandboxReady = MutableStateFlow(true),
            describeAttachments = { uris -> uris.map { PendingAttachment(it, "p.jpg", 1L) } }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        repeat(AttachTray.LIMIT) { assertTrue(vm.toggleAttachment(PendingAttachment("content://m/$it", "p.jpg", 1L))) }
        assertFalse(vm.toggleAttachment(PendingAttachment("content://m/x", "p.jpg", 1L)))
        assertTrue(vm.toggleAttachment(PendingAttachment("content://m/0", "p.jpg", 1L)))
        assertEquals(AttachTray.LIMIT - 1, vm.ui.value.attachments.size)
        vm.attach(listOf("content://f/1", "content://f/2"))
        runCurrent()
        assertEquals(AttachTray.LIMIT, vm.ui.value.attachments.size)
        assertEquals(1, vm.ui.value.overLimit)
        vm.dismissRejected()
        assertEquals(0, vm.ui.value.overLimit)
    }

    @Test fun sharedFilesShowOnTheLiveExchangeAndAreRestored() = runTest {
        val files = MutableStateFlow<List<com.anztdree.anztdroid.chat.SharedFile>>(emptyList())
        val store = ConversationStore(tmp.newFolder())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, sharedFiles = files, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.send("导出表格", ok)
        emit(TaskState.Running(1, "整理"))
        val f = com.anztdree.anztdroid.chat.SharedFile("表.xlsx", 5000, "Download/anztdroid/表.xlsx", "content://media/1")
        files.value = listOf(f)
        runCurrent()
        assertEquals(listOf(f), vm.ui.value.exchanges.last().files)
        emit(TaskState.Succeeded("好了\n依据: 已导出"))
        assertEquals(listOf(f), vm.ui.value.exchanges.last().files)

        val id = vm.ui.value.conversationId!!
        store.append(id, Turn("导出表格", "好了", "succeeded"), listOf(f))
        vm.openConversation(id)
        assertEquals(listOf(f), vm.ui.value.exchanges.single().files)
    }

    @Test fun sizeLabels() {
        assertEquals("12 B", ChatViewModel.sizeLabel(12))
        assertEquals("2 KB", ChatViewModel.sizeLabel(2048))
        assertEquals("1.5 MB", ChatViewModel.sizeLabel(1_572_864))
    }

    private val shown = MutableStateFlow<Pair<String, TaskState>?>(null)
    private val active = MutableStateFlow<List<String>>(emptyList())

    private fun TestScope.parallelVm(
        store: ConversationStore,
        files: MutableStateFlow<List<com.anztdree.anztdroid.chat.SharedFile>> = MutableStateFlow(emptyList()),
        sandbox: MutableStateFlow<Boolean> = MutableStateFlow(false),
    ) = ChatViewModel(
        backgroundScope, state, stage, actions, store,
        shownTask = shown, activeConversations = active, runGoal = { if (it == "b") "查快递" else null },
        sharedFiles = files, sandboxReady = sandbox,
    ).also { runCurrent() }

    private fun TestScope.show(conversationId: String, s: TaskState) {
        shown.value = conversationId to s
        runCurrent()
    }

    @Test fun deletingTheOpenConversationShowsAFreshOne() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        store.append("b", Turn("订票", "好了", "succeeded"))
        val removed = mutableListOf<String>()
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, removeConversation = { removed += it; store.delete(it) }, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation("a")
        assertEquals(1, vm.ui.value.exchanges.size)

        vm.deleteConversation("a")
        runCurrent()
        assertEquals(listOf("a"), removed)
        assertEquals(setOf("a"), vm.deleted.value)
        assertTrue(vm.ui.value.conversationId != "a")
        assertTrue(vm.ui.value.exchanges.isEmpty())
        assertEquals(ComposerMode.Idle, vm.ui.value.composer)

        vm.openConversation("b")
        vm.deleteConversation("x")
        runCurrent()
        assertEquals("b", vm.ui.value.conversationId)
        assertEquals(listOf("订票"), vm.ui.value.exchanges.map { it.goal })
    }

    @Test fun deletingABatchReportsProgressAndFailures() = runTest {
        val dir = tmp.newFolder()
        val store = ConversationStore(dir)
        listOf("a", "b", "c").forEach { store.append(it, Turn("问题 $it", "好", "succeeded")) }
        val blocker = java.io.File(dir, "b.json.tmp")
        assertTrue(blocker.mkdir())
        val removed = mutableListOf<String>()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, store,
            removeConversation = { id ->
                store.delete(id)
                removed += id
            }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }

        vm.deleteConversations(listOf("a", "b", "c"))
        assertEquals(setOf("a", "b", "c"), vm.deleted.value)
        assertEquals(DeleteBatch(3, 0, 0), vm.deleteBatch.value)

        runCurrent()
        assertEquals(listOf("a", "c"), removed)
        assertEquals(setOf("a", "c"), vm.deleted.value)
        assertEquals(listOf("b"), store.list().map { it.id })
        assertEquals(DeleteBatch(3, 3, 1), vm.deleteBatch.value)
        assertTrue(vm.deleteBatch.value!!.finished)

        assertTrue(blocker.delete())
        vm.deleteConversations(listOf("b"))
        runCurrent()
        assertEquals(listOf("a", "c", "b"), removed)
        assertTrue(store.list().isEmpty())
        assertEquals(DeleteBatch(1, 1, 0), vm.deleteBatch.value)
        vm.clearDeleteBatch()
        assertNull(vm.deleteBatch.value)
    }

    @Test fun renameAndPinReorderTheDrawer() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        store.append("b", Turn("订票", "好了", "succeeded"))
        store.append("c", Turn("写周报", "好了", "succeeded"))
        var now = 1_000L
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, clock = { now }, removeConversation = { store.delete(it) }, shownTask = shown, activeConversations = active).also { runCurrent() }
        fun sections() = drawerSections(store.list(), CurrentConversation(null, false, "", ""), emptyList(), vm::runningGoal, 0L)

        vm.renameConversation("b", " 回家的票 ")
        vm.setPinned("c", true)
        now = 2_000L
        vm.setPinned("b", true)
        val s = sections()
        assertEquals(listOf("回家的票", "写周报"), s.pinned.map { it.title })
        assertEquals(listOf("a"), s.recent.map { it.id })

        vm.setPinned("b", false)
        assertEquals(listOf("c"), sections().pinned.map { it.id })
        assertEquals(setOf("a", "b"), sections().recent.mapNotNull { it.id }.toSet())

        vm.deleteConversation("c")
        runCurrent()
        vm.renameConversation("c", "不该写进去")
        vm.setPinned("c", true)
        assertNull(store.title("c"))
        assertNull(store.pinnedAt("c"))
    }

    @Test fun aDeletedConversationThatIsWrittenAgainIsListedAgain() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, removeConversation = { store.delete(it) }, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.deleteConversation("a")
        runCurrent()
        assertEquals(setOf("a"), vm.deleted.value)
        store.append("a", Turn("再来", "好", "succeeded"))
        runCurrent()
        assertTrue(vm.deleted.value.isEmpty())
    }

    @Test fun deletingARunningOpenConversationStopsFollowingIt() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val vm = parallelVm(store)
        vm.switchTo("a")
        assertTrue(vm.send("设置版本号", ok))
        active.value = listOf("a")
        show("a", TaskState.Running(1, "打开设置"))
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)

        vm.deleteConversation("a")
        runCurrent()
        val fresh = vm.ui.value.conversationId
        assertTrue(fresh != null && fresh != "a")
        assertEquals(ComposerMode.Idle, vm.ui.value.composer)
        assertFalse(vm.ui.value.pip.visible)
        show("a", TaskState.Running(2, "看屏幕"))
        show("a", TaskState.Cancelled)
        assertTrue(vm.ui.value.exchanges.isEmpty())
        assertEquals(fresh, vm.ui.value.conversationId)
    }

    @Test fun otherRunningExcludesCurrent() = runTest {
        val vm = parallelVm(ConversationStore(tmp.newFolder()))
        vm.switchTo("a")
        active.value = listOf("a", "b", "c")
        runCurrent()
        assertEquals(listOf("b", "c"), vm.otherRunning.value)
        vm.switchTo("b")
        runCurrent()
        assertEquals(listOf("a", "c"), vm.otherRunning.value)
    }

    @Test fun switchToLoadsThatConversation() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("b", Turn("查天气", "晴\n依据:天气 App", "succeeded"))
        val vm = parallelVm(store)
        vm.switchTo("a")
        assertTrue(vm.send("设置版本号", ok))
        show("a", TaskState.Running(1, "打开设置"))
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)

        active.value = listOf("a", "b")
        show("b", TaskState.Running(2, "看屏幕"))
        vm.switchTo("b")
        assertEquals("b", vm.ui.value.conversationId)
        assertTrue("show:b" in calls)
        assertEquals(listOf("查天气", "查快递"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.last().status)
        show("a", TaskState.Succeeded("done"))
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.last().status)

        calls.clear()
        vm.cancel()
        assertEquals(listOf("cancel@b"), calls)

        vm.newConversation()
        assertEquals(ComposerMode.Idle, vm.ui.value.composer)
        assertTrue(vm.send("新建闹钟", ok))
        assertEquals("start:新建闹钟", calls.last())
    }

    @Test fun switchToKeepsAttachmentsEnabled() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("b", Turn("查天气", "晴", "succeeded"))
        val vm = parallelVm(store, sandbox = MutableStateFlow(true))
        assertTrue(vm.ui.value.attachEnabled)

        vm.switchTo("a")
        assertTrue(vm.ui.value.attachEnabled)
        vm.switchTo("b")
        assertTrue(vm.ui.value.attachEnabled)

        vm.switchTo("a")
        assertTrue(vm.send("设置版本号", ok))
        show("a", TaskState.Running(1, "打开设置"))
        vm.switchTo("b")
        assertTrue(vm.ui.value.attachEnabled)
    }

    private val learnCalls = mutableListOf<String>()
    private val savedNotes = mutableListOf<com.anztdree.anztdroid.memory.RunNotes>()
    private val learning = object : LearningActions {
        override suspend fun undo(token: String): Boolean { learnCalls += "undo:$token"; return token != "expired" }
        override suspend fun approve(pendingId: String): Boolean { learnCalls += "approve:$pendingId"; return true }
        override suspend fun forget(memoryId: String): Boolean { learnCalls += "forget:$memoryId"; return true }
        override fun viewSkill(draftId: String) { learnCalls += "view:$draftId" }
        override suspend fun restoreSkill(name: String) { learnCalls += "restore:$name" }
        override suspend fun deleteSkill(name: String) { learnCalls += "delete:$name" }
        override suspend fun save(notes: com.anztdree.anztdroid.memory.RunNotes) { savedNotes += notes }
    }
    private val notesFlow = MutableStateFlow<Map<String, com.anztdree.anztdroid.memory.RunNotes>>(emptyMap())
    private fun item(id: String, content: String) = com.anztdree.anztdroid.core.learn.memory.MemoryItem(
        id, com.anztdree.anztdroid.core.learn.memory.MemoryKind.preference, content, emptyList(),
        com.anztdree.anztdroid.core.learn.memory.MemorySource("manual", atMs = 0), com.anztdree.anztdroid.core.learn.memory.MemoryStatus.active, createdAt = 0, updatedAt = 0,
    )
    private val items = MutableStateFlow(listOf(item("a", "用户点外卖不要香菜"), item("b", "用户喝咖啡不加糖"), item("p1", "点外卖先比价")))

    private fun TestScope.vmWithHistory(): ChatViewModel {
        val store = ConversationStore(tmp.newFolder())
        store.append("c1", Turn("点外卖", "已下单\n依据: 订单页", "succeeded", runId = "r1"))
        return ChatViewModel(backgroundScope, state, stage, actions, store, runNotes = notesFlow, learning = learning, memoryItems = items, shownTask = shown, activeConversations = active).also {
            runCurrent(); it.openConversation("c1"); runCurrent()
        }
    }

    private val remembered = com.anztdree.anztdroid.core.learn.memory.MemoryNote(com.anztdree.anztdroid.core.learn.memory.NoteKind.added, "a", "t1", null)
    private val procedure = com.anztdree.anztdroid.core.learn.memory.MemoryNote(com.anztdree.anztdroid.core.learn.memory.NoteKind.pending, "p1", "t2", "p1")

    @Test fun memoryNotesShownUnderResult() = runTest {
        val vm = vmWithHistory()
        notesFlow.value = mapOf("r1" to com.anztdree.anztdroid.memory.RunNotes("c1", "r1", listOf(remembered)))
        runCurrent()
        val note = vm.ui.value.exchanges.single().memoryNotes.single()
        assertEquals("Diingat: 用户点外卖不要香菜", vm.noteText(note))
        items.value = items.value.filter { it.id != "a" }
        assertEquals("Diingat: Sebuah memori yang sudah dihapus", vm.noteText(note))
        val store = ConversationStore(tmp.newFolder())
        store.append("c2", Turn("点外卖", "ok", "succeeded", runId = "r2", memoryNotes = listOf(remembered), usedMemory = listOf("a")))
        val vm2 = ChatViewModel(backgroundScope, state, stage, actions, store, shownTask = shown, activeConversations = active).also { runCurrent(); it.openConversation("c2"); runCurrent() }
        assertEquals(listOf(remembered), vm2.ui.value.exchanges.single().memoryNotes)
    }

    @Test fun undoRemovesNote() = runTest {
        val vm = vmWithHistory()
        val expired = remembered.copy(undoToken = "expired")
        notesFlow.value = mapOf("r1" to com.anztdree.anztdroid.memory.RunNotes("c1", "r1", listOf(remembered, expired)))
        runCurrent()
        vm.undoNote("r1", remembered); runCurrent()
        assertEquals(listOf("undo:t1"), learnCalls)
        assertEquals(listOf(expired), vm.ui.value.exchanges.single().memoryNotes)
        vm.undoNote("r1", expired); runCurrent()
        assertEquals(listOf(expired.copy(undoToken = null)), vm.ui.value.exchanges.single().memoryNotes)
        assertEquals(listOf(expired.copy(undoToken = null)), savedNotes.last().memoryNotes)
    }

    @Test fun pendingProcedureShowsYesNo() = runTest {
        val vm = vmWithHistory()
        val second = procedure.copy(undoToken = "expired", pendingId = "p2", memoryId = "p2")
        notesFlow.value = mapOf("r1" to com.anztdree.anztdroid.memory.RunNotes("c1", "r1", listOf(procedure, second)))
        runCurrent()
        assertEquals("Terapkan terus mulai sekarang? 点外卖先比价", vm.noteText(procedure))
        vm.approveNote("r1", procedure); runCurrent()
        assertEquals(listOf("approve:p1"), learnCalls)
        vm.rejectNote("r1", vm.ui.value.exchanges.single().memoryNotes.single()); runCurrent()
        assertEquals(listOf("approve:p1", "undo:expired", "forget:p2"), learnCalls)
        assertTrue(vm.ui.value.exchanges.single().memoryNotes.isEmpty())
    }

    @Test fun usedMemoryCountShown() = runTest {
        val vm = vmWithHistory()
        notesFlow.value = mapOf("r1" to com.anztdree.anztdroid.memory.RunNotes("c1", "r1", usedMemory = listOf("a", "b")))
        runCurrent()
        val ex = vm.ui.value.exchanges.single()
        assertEquals(listOf("用户点外卖不要香菜", "用户喝咖啡不加糖"), vm.usedMemoryTexts(ex.usedMemory))
        items.value = emptyList()
        assertTrue(vm.usedMemoryTexts(ex.usedMemory).isEmpty())
    }

    @Test fun suspendedSkillRestoreAndView() = runTest {
        val vm = vmWithHistory()
        val learned = com.anztdree.anztdroid.core.learn.skills.SkillNote("anztdroid 学会了一项技能:发微信", draftId = "d1")
        val suspended = com.anztdree.anztdroid.core.learn.skills.SkillNote("这项技能最近不灵,先停用了", suspended = "wechat-msg")
        notesFlow.value = mapOf("r1" to com.anztdree.anztdroid.memory.RunNotes("c1", "r1", skillNotes = listOf(learned, suspended)))
        runCurrent()
        vm.viewSkill(learned)
        vm.restoreSkill("r1", suspended); runCurrent()
        assertEquals(listOf("view:d1", "restore:wechat-msg"), learnCalls)
        assertEquals(listOf(learned), vm.ui.value.exchanges.single().skillNotes)
    }

    @Test fun buttonsInConversationWithoutRunGoNowhere() = runTest {
        val vm = parallelVm(ConversationStore(tmp.newFolder()))
        active.value = listOf("a")
        show("a", TaskState.WaitingInput("哪个?", null))
        vm.switchTo("b")
        calls.clear()
        vm.cancel(); vm.resume(); vm.answer("第一个"); vm.approve(7)
        assertTrue(calls.isEmpty())

        vm.switchTo("a")
        calls.clear()
        vm.resume()
        vm.switchTo("b")
        assertEquals(listOf("resume@a"), calls.filter { "@" in it })
    }

    @Test fun takeoverStageFollowsScreenConversation() = runTest {
        val vm = parallelVm(ConversationStore(tmp.newFolder()))
        active.value = listOf("a")
        vm.switchTo("a")
        show("a", TaskState.WaitingTakeover("login", "请登录"))
        stage.value = Takeover.Stage.HandedOver
        runCurrent()
        assertEquals(Takeover.Stage.HandedOver, vm.ui.value.takeoverStage)
        vm.switchTo("b")
        assertEquals(Takeover.Stage.None, vm.ui.value.takeoverStage)
        stage.value = Takeover.Stage.Waiting
        runCurrent()
        assertEquals(Takeover.Stage.None, vm.ui.value.takeoverStage)
        vm.newConversation()
        assertEquals(Takeover.Stage.None, vm.ui.value.takeoverStage)
    }

    @Test fun sharedFilesFollowScreenConversation() = runTest {
        val files = MutableStateFlow<List<com.anztdree.anztdroid.chat.SharedFile>>(emptyList())
        val vm = parallelVm(ConversationStore(tmp.newFolder()), files)
        active.value = listOf("a", "b")
        vm.switchTo("a")
        show("a", TaskState.Running(1, "整理"))
        val mine = com.anztdree.anztdroid.chat.SharedFile("a.csv", 1, "Download/anztdroid/a.csv", "content://media/1")
        files.value = listOf(mine)
        runCurrent()
        assertEquals(listOf(mine), vm.ui.value.exchanges.last().files)
        show("b", TaskState.Running(1, "查快递"))
        files.value = listOf(com.anztdree.anztdroid.chat.SharedFile("b.csv", 1, "Download/anztdroid/b.csv", "content://media/2"))
        runCurrent()
        assertEquals(listOf(mine), vm.ui.value.exchanges.last().files)
    }

    @Test fun endedCardUsesItsConversationsRunId() = runTest {
        val ended = MutableStateFlow<Map<String, String?>>(emptyMap())
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            endedRunId = MutableStateFlow("r-shown-other"), endedRunIds = ended,
            shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.switchTo("a")
        assertTrue(vm.send("设置版本号", ok))
        show("a", TaskState.Running(1, "打开设置"))
        ended.value = mapOf("b" to "r-b")
        runCurrent()
        assertNull(vm.ui.value.exchanges.last().runId)
        ended.value = mapOf("b" to "r-b", "a" to "r-a")
        show("a", TaskState.Succeeded("12"))
        assertEquals("r-a", vm.ui.value.exchanges.last().runId)
    }

    @Test fun runningCardUsesItsOwnConversationsLiveRunId() = runTest {
        val live = mutableMapOf<String, String>()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            endedRunIds = MutableStateFlow(mapOf("a" to "r-a")), liveRunId = { live[it] },
            shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.switchTo("a")
        assertTrue(vm.send("设置版本号", ok))
        live["b"] = "r-b"
        show("a", TaskState.Running(0, "正在准备"))
        assertNull("这个对话的任务还没分到编号:不拿别的对话的", vm.ui.value.exchanges.last().runId)
        live["a"] = "r-a"
        show("a", TaskState.Running(1, "打开设置"))
        assertEquals("r-a", vm.ui.value.exchanges.last().runId)
        show("a", TaskState.Succeeded("12"))
        assertEquals("r-a", vm.ui.value.exchanges.last().runId)
    }

    @Test fun newConversationStartsAnotherTaskWhileOneRuns() = runTest {
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        assertTrue(vm.send("设置版本号", ok))
        assertEquals("start:设置版本号", calls.last())
        val first = vm.ui.value.conversationId
        active.value = listOf(first!!)
        runCurrent()
        vm.newConversation()
        assertTrue(vm.ui.value.conversationId != first)
        assertTrue(vm.send("新建闹钟", ok))
        assertEquals("start:新建闹钟", calls.last())
    }

    @Test fun openingARunningConversationShowsItsTask() = runTest {
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()),
            shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        active.value = listOf("b")
        runCurrent()
        vm.openConversation("b")
        assertTrue("show:b" in calls)
    }

    @Test fun otherConversationsScreenStaysOut() = runTest {
        val screen = MutableStateFlow(true)
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, ConversationStore(tmp.newFolder()), screenOpen = screen,
            shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.switchTo("a")
        assertTrue(vm.send("设置版本号", ok))
        assertFalse(vm.ui.value.pip.visible)
        show("b", TaskState.Running(1, "看屏幕"))
        runCurrent()
        show("a", TaskState.Running(1, "打开设置"))
        runCurrent()
    }

    @Test fun switchingBackRestoresTheRunningExchange() = runTest {
        val runStates = mapOf("a" to MutableStateFlow<TaskState>(TaskState.Running(0, "")), "b" to MutableStateFlow<TaskState>(TaskState.Running(0, "")))
        val fileA = com.anztdree.anztdroid.chat.SharedFile("a.csv", 1, "Download/anztdroid/a.csv", "content://media/1")
        val runFiles = mapOf("a" to listOf(fileA), "b" to emptyList())
        val goals = mapOf("a" to "第一个任务", "b" to "第二个任务")
        val files = MutableStateFlow<List<com.anztdree.anztdroid.chat.SharedFile>>(emptyList())
        val immediate = object : TaskActions by actions {
            override fun show(conversationId: String) {
                files.value = runFiles.getValue(conversationId)
                shown.value = conversationId to runStates.getValue(conversationId).value
            }
        }
        fun publish(c: String, s: TaskState) {
            runStates.getValue(c).value = s
            if (shown.value?.first == c) shown.value = c to s
        }
        val ui = kotlinx.coroutines.CoroutineScope(backgroundScope.coroutineContext + kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler))
        val vm = ChatViewModel(
            ui, state, stage, immediate, ConversationStore(tmp.newFolder()),
            shownTask = shown, activeConversations = active, runGoal = goals::get, runState = runStates::get,
            sharedFiles = files,
        )
        vm.switchTo("a")
        assertTrue(vm.send("第一个任务", ok))
        active.value = listOf("a")
        immediate.show("a")
        publish("a", TaskState.Running(1, "打开设置", "phone_launch_app"))

        vm.switchTo("b")
        assertTrue(vm.send("第二个任务", ok))
        active.value = listOf("a", "b")
        immediate.show("b")
        publish("b", TaskState.Running(1, "看屏幕"))
        publish("a", TaskState.Running(2, "点版本号", "phone_tap", reason = "点版本号"))
        assertEquals("第二个任务", vm.ui.value.exchanges.last().goal)

        vm.switchTo("a")
        val ex = vm.ui.value.exchanges.last()
        assertEquals("第一个任务", ex.goal)
        assertEquals(listOf(fileA), ex.files)
        assertEquals("点版本号", ex.line)
        assertEquals(ExchangeStatus.Working, ex.status)
        assertEquals(1, vm.ui.value.exchanges.size)
    }

    @Test fun withdrawRemovesOnlyTheUnprocessedMessage() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        steerFlow.value = listOf(SteerNote("s1", "撤回这句", SteerState.Pending), SteerNote("s2", "留下这句", SteerState.Pending))
        runCurrent()
        assertTrue(vm.withdrawSteer("s1"))
        assertEquals(listOf(SteerState.Withdrawn, SteerState.Pending), vm.ui.value.exchanges.single().steers.map { it.state })
        assertFalse(vm.withdrawSteer("s1"))
        assertEquals(1, calls.count { it == "withdraw:s1" })
        assertEquals("留下这句", vm.ui.value.exchanges.single().steers.last().text)
    }

    @Test fun queuedTrayFollowsStoreAndHidesClaimedAndFallback() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        followUpFlow.value = listOf(QueuedFollowUp("q1", vm.ui.value.conversationId!!, "下一件"))
        runCurrent()
        val item = vm.ui.value.queued.single()
        followUpFlow.value = listOf(item.copy(claimed = true))
        runCurrent()
        assertTrue(vm.ui.value.queued.isEmpty())
        followUpFlow.value = listOf(item.copy(claimed = false, source = QueuedSource.Fallback))
        runCurrent()
        assertTrue(vm.ui.value.queued.isEmpty())
        followUpFlow.value = listOf(item.copy(conversationId = "other"))
        runCurrent()
        assertTrue(vm.ui.value.queued.isEmpty())
    }

    @Test fun cancelAndEditQueuedUseTheServiceAndRestoreText() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        val cid = vm.ui.value.conversationId!!
        followUpFlow.value = listOf(QueuedFollowUp("q1", cid, "取回这句"))
        runCurrent()
        val id = vm.ui.value.queued.single().id
        assertEquals("取回这句", vm.editQueued(id))
        assertTrue(vm.ui.value.queued.isEmpty())
        assertTrue(calls.contains("cancelQueued:$id"))

        followUpFlow.value = listOf(QueuedFollowUp("q2", cid, "取消这句"))
        runCurrent()
        val cancelId = vm.ui.value.queued.single().id
        assertTrue(vm.cancelQueued(cancelId))
        assertTrue(vm.ui.value.queued.isEmpty())
    }

    @Test fun stopKeepsExplicitQueue() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        followUpFlow.value = listOf(QueuedFollowUp("q1", vm.ui.value.conversationId!!, "下一件"))
        runCurrent()
        vm.cancel()
        assertEquals(listOf("下一件"), vm.ui.value.queued.map { it.text })
    }


    @Test fun editingRestoresQuoteAndTextWithoutOverwritingAnotherQuote() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        val quote = QuoteMessage.Quote(QuoteMessage.From.anztdroid, "明天有雨")
        steerFlow.value = listOf(SteerNote("s1", QuoteMessage.compose(quote, "改这句话"), SteerState.Pending))
        runCurrent()
        vm.quote(QuoteMessage.From.You, "正在写的引用")
        assertNull(vm.editSteer("s1"))
        vm.clearQuote()
        assertEquals("改这句话", vm.editSteer("s1"))
        assertEquals(quote, vm.ui.value.quote)
        assertEquals(SteerState.Withdrawn, vm.ui.value.exchanges.single().steers.single().state)
    }

    @Test fun failedWithdrawalDoesNotPretendTheModelMissedTheMessage() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        steerFlow.value = listOf(SteerNote("s1", "模型刚取走", SteerState.Pending))
        runCurrent()
        canWithdraw = false
        assertNull(vm.editSteer("s1"))
        assertEquals(SteerState.Pending, vm.ui.value.exchanges.single().steers.single().state)
        assertNull(vm.ui.value.quote)
        steerFlow.value = listOf(SteerNote("s1", "模型刚取走", SteerState.Joined))
        runCurrent()
        assertFalse(vm.withdrawSteer("s1"))
        assertEquals(SteerState.Joined, vm.ui.value.exchanges.single().steers.single().state)
    }

    @Test fun remoteSteersOfferNoWithdrawOrEdit() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        val local = "s1"
        steerFlow.value = listOf(SteerNote(local, "手机插话", SteerState.Received), SteerNote("r", "电脑追加", SteerState.Received, remote = true))
        runCurrent()
        val exchanges = vm.ui.value.exchanges
        assertEquals(listOf(false, true), exchanges.single().steers.map { it.remote })
        assertNull(withdrawableSteer(exchanges, "m0-r"))
        assertEquals(local, withdrawableSteer(exchanges, "m0-$local")?.id)
        assertFalse(vm.withdrawSteer("r"))
        assertNull(vm.editSteer("r"))
        assertFalse(calls.any { it == "withdraw:r" })
        assertEquals(SteerState.Received, vm.ui.value.exchanges.single().steers.last().state)
    }

    @Test fun steersWithAScreenOrAPageCanOnlyBeWithdrawn() = runTest {
        val vm = vm()
        vm.send("当前任务", ok)
        emit(TaskState.Running(1, "在做"))
        val screen = UserScreenMessage.compose("s1", "这个按钮是干什么的")
        val page = AttachedPage.compose(AttachedPage.Page("https://example.com/a", "标题", "选中的一段"), "这段什么意思")
        steerFlow.value = listOf(SteerNote("s", screen, SteerState.Received), SteerNote("p", page, SteerState.Received))
        runCurrent()
        assertEquals("s", withdrawableSteer(vm.ui.value.exchanges, "m0-s")?.id)
        assertFalse(editableSteer(screen))
        assertFalse(editableSteer(page))
        assertNull(vm.editSteer("s"))
        assertNull(vm.editSteer("p"))
        assertFalse(calls.any { it.startsWith("withdraw:") })
        assertTrue(vm.withdrawSteer("p"))
        assertEquals(listOf(SteerState.Received, SteerState.Withdrawn), vm.ui.value.exchanges.single().steers.map { it.state })
        assertTrue(editableSteer("改这句话"))
        assertTrue(editableSteer(QuoteMessage.compose(QuoteMessage.Quote(QuoteMessage.From.anztdroid, "明天有雨"), "改这句话")))
    }

    @Test fun steerFromElsewhereShowsWhereItWent() = runTest {
        val vm = vm()
        vm.send("订明天的会议室", ok)
        emit(TaskState.Running(1, "", "phone_launch_app"))
        steerFlow.value = listOf(SteerNote("s1", "改成后天", SteerState.Pending))
        runCurrent()
        var ex = vm.ui.value.exchanges.single()
        assertEquals(listOf("改成后天"), ex.steers.map { it.text })
        assertNull(steerLabel(ex.steers.single().state))

        steerFlow.value = listOf(SteerNote("s1", "改成后天", SteerState.Joined))
        runCurrent()
        assertEquals("已加入当前任务", steerLabel(vm.ui.value.exchanges.single().steers.single().state))

        steerFlow.value = listOf(SteerNote("s1", "改成后天", SteerState.Joined), SteerNote("s2", "顺便订午饭", SteerState.Pending))
        runCurrent()
        emit(TaskState.Succeeded("订好了"))
        ex = vm.ui.value.exchanges.single()
        assertEquals(listOf(SteerState.Joined, SteerState.Next), ex.steers.map { it.state })
        assertEquals("当前任务已结束，已排到下一件", steerLabel(ex.steers.last().state))
        assertEquals(1, vm.ui.value.exchanges.size)
    }

    @Test fun interruptedReplyStaysWithItsSteer() = runTest {
        val vm = vm()
        vm.send("查今天的天气", ok)
        emit(TaskState.Running(1, "", preview = "今天晴,最高"))
        steerFlow.value = listOf(SteerNote("s1", "改成查明天", SteerState.Pending))
        runCurrent()

        steerFlow.value = listOf(SteerNote("s1", "改成查明天", SteerState.Joined, interrupted = "今天晴,最高"))
        emit(TaskState.Running(2, ""))
        val note = vm.ui.value.exchanges.single().steers.single()
        assertEquals("今天晴,最高", note.interrupted)
        assertEquals(SteerState.Joined, note.state)

        steerFlow.value = listOf(SteerNote("s1", "改成查明天", SteerState.Joined))
        runCurrent()
        assertEquals("今天晴,最高", vm.ui.value.exchanges.single().steers.single().interrupted)
    }

    @Test fun receivedSteerIsShownAtOnceAndBecomesNextIfTheRunEnds() = runTest {
        val vm = vm()
        vm.send("订明天的会议室", ok)
        emit(TaskState.Running(1, "", "phone_launch_app"))
        steerFlow.value = listOf(SteerNote("s1", "改成后天", SteerState.Received))
        runCurrent()
        val note = vm.ui.value.exchanges.single().steers.single()
        assertEquals(SteerState.Received, note.state)
        assertEquals("已收到，下一步调整当前任务", steerLabel(note.state))
        emit(TaskState.Succeeded("订好了"))
        assertEquals(SteerState.Next, vm.ui.value.exchanges.single().steers.single().state)
    }

    @Test fun stopCancelsReceivedSteersToo() = runTest {
        val vm = vm()
        vm.send("订明天的会议室", ok)
        emit(TaskState.Running(1, "", "phone_launch_app"))
        steerFlow.value = listOf(SteerNote("s1", "改成后天", SteerState.Received))
        runCurrent()
        vm.cancel()
        assertEquals(SteerState.Cancelled, vm.ui.value.exchanges.single().steers.single().state)
    }

    @Test fun lateSteerOutcomeStillLandsOnItsExchange() = runTest {
        val vm = vm()
        vm.send("查快递", ok)
        emit(TaskState.Running(1, "", "phone_launch_app"))
        steerFlow.value = listOf(SteerNote("s1", "只看顺丰的", SteerState.Pending))
        runCurrent()
        emit(TaskState.Failed("网络断了", FailKind.Environment))
        steerFlow.value = listOf(SteerNote("s1", "只看顺丰的", SteerState.Next))
        runCurrent()
        assertEquals(SteerState.Next, vm.ui.value.exchanges.single().steers.single().state)
    }

    @Test fun failedActionHidesErrorCode() = runTest {
        val vm = vm()
        vm.send("发消息", ok)
        emit(TaskState.Running(1, "", "phone_tap"))
        did(1, "act", "phone_tap", "com.chat", "ref_expired", failed = true)
        val row = vm.ui.value.exchanges.single().steps.single()
        assertEquals("点击 · 聊天", row.title)
        assertEquals("没成功", row.subtitle)
        assertFalse(row.toString().contains("ref_expired"))
    }

    @Test fun declinedMemoryWriteSaysWhyInsteadOfFailed() = runTest {
        val vm = vm()
        vm.send("总结几条写进记忆", ok)
        emit(TaskState.Running(1, "", "memory_save"))
        did(1, "observe", "memory_save", null, "content_not_from_user", failed = true)
        did(2, "observe", "memory_save", null, "sensitive", failed = true)
        did(3, "observe", "memory_edit", null, "edit_not_requested", failed = true)
        did(4, "observe", "memory_edit", null, "not_found", failed = true)
        val rows = vm.ui.value.exchanges.single().steps
        assertEquals(listOf("写入记忆", "写入记忆", "修改记忆", "修改记忆"), rows.map { it.title })
        assertEquals(listOf("不是你亲口说的,没有写入", "含敏感信息,没有写入", "你没明确要改或删,没有改动", "没成功"), rows.map { it.subtitle })
        assertFalse(rows.toString().contains("content_not_from_user") || rows.toString().contains("memory_save"))
        assertEquals("不是你亲口说的,没有写入", ChatCopy.effectLabel("quote_not_from_user"))
        assertEquals("没成功", ChatCopy.effectLabel("memory_full"))
        assertEquals("这句话没让它记,没有写入", ChatCopy.effectLabel("inference_not_requested"))
    }

    @Test fun stopCancelsPendingSteers() = runTest {
        val vm = vm()
        vm.send("查快递", ok)
        emit(TaskState.Running(1, "", "phone_launch_app"))
        steerFlow.value = listOf(SteerNote("s1", "只看顺丰的", SteerState.Pending))
        runCurrent()
        vm.cancel()
        assertEquals("cancel@${vm.ui.value.conversationId}", calls.last())
        assertEquals(SteerState.Cancelled, vm.ui.value.exchanges.single().steers.single().state)
        assertEquals("已取消", steerLabel(SteerState.Cancelled))
        emit(TaskState.Cancelled)
        assertEquals(SteerState.Cancelled, vm.ui.value.exchanges.single().steers.single().state)
    }

    @Test fun quoteGoesWithTheNextMessage() = runTest {
        val vm = vm()
        vm.quote(QuoteMessage.From.anztdroid, "  明天有小雨 ")
        assertEquals(QuoteMessage.Quote(QuoteMessage.From.anztdroid, "明天有小雨"), vm.ui.value.quote)
        assertFalse(vm.send("  ", ok))
        assertTrue(calls.isEmpty())

        assertTrue(vm.send("那要带伞吗", ok))
        val goal = "> [Quoting your earlier reply]\n> 明天有小雨\n\n那要带伞吗"
        assertEquals(listOf("start:$goal"), calls)
        assertEquals(goal, vm.ui.value.exchanges.single().goal)
        assertNull(vm.ui.value.quote)

        emit(TaskState.Succeeded("要带"))
        vm.quote(QuoteMessage.From.anztdroid, "x")
        vm.clearQuote()
        vm.send("再快一点", ok)
        assertEquals("start:再快一点", calls.last())
    }

    @Test fun quoteIsDroppedWhenTheConversationChanges() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        store.append(id, Turn("查天气", "晴", "succeeded"))
        val vm = vm(store)
        vm.quote(QuoteMessage.From.anztdroid, "晴")
        vm.openConversation(id)
        assertNull(vm.ui.value.quote)
        vm.quote(QuoteMessage.From.anztdroid, "晴")
        vm.newConversation()
        assertNull(vm.ui.value.quote)
    }

    @Test fun quotedTurnsSurviveReopening() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        val quoted = QuoteMessage.compose(QuoteMessage.Quote(QuoteMessage.From.anztdroid, "晴"), "那后天呢")
        store.append(id, Turn("查天气", "晴", "succeeded"))
        store.append(id, Turn(quoted, "多云", "succeeded", steers = listOf(QuoteMessage.compose(QuoteMessage.Quote(QuoteMessage.From.You, "查天气"), "顺便看风"))))
        val vm = vm(store)
        vm.openConversation(id)
        val (old, new) = vm.ui.value.exchanges
        assertNull(QuoteMessage.parse(old.goal).quote)
        assertEquals("查天气", QuoteMessage.parse(old.goal).words)
        assertEquals(QuoteMessage.Quote(QuoteMessage.From.anztdroid, "晴"), QuoteMessage.parse(new.goal).quote)
        assertEquals("那后天呢", QuoteMessage.parse(new.goal).words)
        assertEquals("顺便看风", QuoteMessage.parse(new.steers.single().text).words)
        assertEquals("查天气", ChatCopy.title(vm.ui.value.exchanges))
    }

    @Test fun joinedSteersSurviveReopening() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        store.append(id, Turn("订会议室", "订好了", "succeeded", steers = listOf("要大一点的")))
        val vm = vm(store)
        vm.openConversation(id)
        val ex = vm.ui.value.exchanges.single()
        assertEquals(listOf("要大一点的"), ex.steers.map { it.text })
        assertEquals("已加入当前任务", steerLabel(ex.steers.single().state))
    }

    @Test fun interruptedRepliesSurviveReopening() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        store.append(id, Turn("查天气", "明天多云", "succeeded", steers = listOf("改成查明天", "顺便看看后天"), interruptedReplies = listOf("今天晴", "")))
        val vm = vm(store)
        vm.openConversation(id)
        assertEquals(listOf("今天晴", null), vm.ui.value.exchanges.single().steers.map { it.interrupted })
    }

    @Test fun finishedReplyStaysWithItsSteer() = runTest {
        val vm = vm()
        vm.send("查今天的天气", ok)
        emit(TaskState.Running(1, "", preview = "今天晴,最高 25 度。"))
        steerFlow.value = listOf(SteerNote("s1", "改成查明天", SteerState.Pending))
        runCurrent()
        steerFlow.value = listOf(SteerNote("s1", "改成查明天", SteerState.Joined, finished = "今天晴,最高 25 度。"))
        emit(TaskState.Running(2, ""))
        steerFlow.value = listOf(SteerNote("s1", "改成查明天", SteerState.Joined))
        runCurrent()
        assertEquals("今天晴,最高 25 度。", vm.ui.value.exchanges.single().steers.single().finished)
    }

    @Test fun finishedRepliesSurviveReopening() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        store.append(id, Turn("查天气", "明天多云", "succeeded", steers = listOf("改成查明天", "顺便看看后天"), finishedReplies = listOf("今天晴", "")))
        val vm = vm(store)
        vm.openConversation(id)
        assertEquals(listOf("今天晴", null), vm.ui.value.exchanges.single().steers.map { it.finished })
    }


    private fun TestScope.taggedVm(store: ConversationStore, endedRunId: MutableStateFlow<String?> = MutableStateFlow(null)) = ChatViewModel(
        backgroundScope, state, stage, actions, store, endedRunId = endedRunId,
        shownTask = shown, activeConversations = active, runGoal = { if (it == "a") "胶囊里说的" else null }, steers = steerFlow, activities = acts,
    ).also { runCurrent() }

    private fun TestScope.serve(conversationId: String, s: TaskState) {
        shown.value = conversationId to s
        state.value = s
        runCurrent()
    }

    @Test fun turnSavedElsewhereIsReadOnTheIoDispatcher() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val held = mutableListOf<Runnable>()
        var holding = false
        val base = UnconfinedTestDispatcher(testScheduler)
        val io = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
                if (holding) held += block else base.dispatch(context, block)
            }
        }
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, appLabel = { it },
            activities = acts, steers = steerFlow, followUps = followUpFlow, io = io, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation("a")
        runCurrent()
        holding = true
        store.append("a", Turn("订会议室", "订好了", "succeeded", runId = "r2"))
        runCurrent()
        assertEquals(1, held.size)
        assertEquals(listOf("查天气"), vm.ui.value.exchanges.map { it.goal })
        holding = false
        held.toList().also { held.clear() }.forEach { it.run() }
        runCurrent()
        assertEquals(listOf("查天气", "订会议室"), vm.ui.value.exchanges.map { it.goal })
    }

    @Test fun turnSavedElsewhereAppearsOnce() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val vm = vm(store)
        vm.openConversation("a")
        store.append("a", Turn("订会议室", "订好了", "succeeded", runId = "r2", steers = listOf("要大一点的")))
        runCurrent()
        assertEquals(listOf("查天气", "订会议室"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(listOf("要大一点的"), vm.ui.value.exchanges.last().steers.map { it.text })
        store.updateTurn("a", "r2") { it.copy(outcome = "订好了 3 楼") }
        runCurrent()
        assertEquals(2, vm.ui.value.exchanges.size)
        assertEquals("订好了 3 楼", (vm.ui.value.exchanges.last().status as ExchangeStatus.Done).answer)
    }

    @Test fun turnSavedInAnotherConversationLeavesScreenAlone() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val vm = vm(store)
        vm.openConversation("a")
        val before = vm.ui.value
        store.append("b", Turn("订会议室", "订好了", "succeeded", runId = "r2"))
        runCurrent()
        assertEquals(before, vm.ui.value)
    }

    @Test fun ownRunSavedIsNotDuplicated() = runTest {
        val ended = MutableStateFlow<String?>(null)
        for (savedFirst in listOf(false, true)) {
            val store = ConversationStore(tmp.newFolder())
            val vm = taggedVm(store, ended)
            assertTrue(vm.send("查快递", ok))
            val id = vm.ui.value.conversationId!!
            serve(id, TaskState.Running(1, "", "phone_launch_app"))
            did(1, "act", "phone_launch_app", "com.chat")
            val turn = Turn("查快递", "到了", "succeeded", runId = "r-$savedFirst")
            ended.value = "r-$savedFirst"
            if (savedFirst) { store.append(id, turn); runCurrent() }
            serve(id, TaskState.Succeeded("到了"))
            if (!savedFirst) { store.append(id, turn); runCurrent() }
            val ex = vm.ui.value.exchanges.single()
            assertEquals("r-$savedFirst", ex.runId)
            assertTrue(ex.live)
            assertEquals(1, ex.steps.size)
            assertEquals(ComposerMode.Idle, vm.ui.value.composer)
            acts.value = emptyList()
        }
    }

    @Test fun runStartedElsewhereInThisConversationIsFollowed() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val ended = MutableStateFlow<String?>(null)
        val vm = taggedVm(store, ended)
        vm.openConversation("a")
        active.value = listOf("a")
        serve("a", TaskState.Running(1, "打开设置"))
        assertEquals(listOf("查天气", "胶囊里说的"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.last().status)
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)
        steerFlow.value = listOf(SteerNote("m1", "只看顺丰的", SteerState.Joined))
        runCurrent()
        assertEquals(listOf("只看顺丰的"), vm.ui.value.exchanges.last().steers.map { it.text })
        ended.value = "r2"
        serve("a", TaskState.Succeeded("好了"))
        store.append("a", Turn("胶囊里说的", "好了", "succeeded", runId = "r2", steers = listOf("只看顺丰的")))
        runCurrent()
        assertEquals(listOf("查天气", "胶囊里说的"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(listOf("只看顺丰的"), vm.ui.value.exchanges.last().steers.map { it.text })
    }

    @Test fun openingOrRefreshingAttachesActiveRun() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val vm = taggedVm(store)
        active.value = listOf("a")
        shown.value = "a" to TaskState.Running(2, "看屏幕")
        vm.openConversation("a")
        assertTrue("show:a" in calls)
        assertEquals("胶囊里说的", vm.ui.value.exchanges.single().goal)
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.single().status)

        vm.refresh()
        assertEquals(1, vm.ui.value.exchanges.size)
    }

    @Test fun runInAnotherConversationIsNotAttached() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val vm = taggedVm(store)
        vm.openConversation("a")
        active.value = listOf("b")
        serve("b", TaskState.Running(1, "打开设置"))
        assertEquals(listOf("查天气"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(ComposerMode.Idle, vm.ui.value.composer)
        serve("b", TaskState.Succeeded("好了"))
        assertEquals(1, vm.ui.value.exchanges.size)

        assertTrue(vm.send("查快递", ok))
        active.value = listOf("a")
        serve("a", TaskState.Running(1, "", "phone_launch_app"))
        calls.clear()
        active.value = listOf("a", "b")
        serve("b", TaskState.Held(GateReason.queued("排队中:前面还有 1 个任务")))
        assertEquals(listOf("show:a"), calls)
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.last().status)
    }

    @Test fun adoptingARunLoadsItsConversation() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val vm = taggedVm(store)
        active.value = listOf("a")
        serve("a", TaskState.Running(1, "打开设置"))
        assertEquals("a", vm.ui.value.conversationId)
        assertEquals(listOf("查天气", "胶囊里说的"), vm.ui.value.exchanges.map { it.goal })
    }


    private val goals = mutableMapOf<String, String>()
    private val endedRun = MutableStateFlow<String?>(null)

    private fun TestScope.registryVm(store: ConversationStore) = ChatViewModel(
        backgroundScope, state, stage, actions, store, appLabel = { if (it == "com.chat") "聊天" else it }, endedRunId = endedRun,
        shownTask = shown, activeConversations = active, runGoal = goals::get, steers = steerFlow, activities = acts,
    ).also { runCurrent() }

    private fun TestScope.startedElsewhere(conversationId: String, goal: String) {
        val s = TaskState.Running(0, "正在准备")
        shown.value = conversationId to s
        state.value = s
        runCurrent()
        goals[conversationId] = goal
        active.value = active.value + conversationId
        runCurrent()
    }

    @Test fun runStartedElsewhereShowsMessageWhileRunning() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val vm = registryVm(store)
        vm.openConversation("a")
        startedElsewhere("a", "胶囊里说的")
        assertEquals(listOf("查天气", "胶囊里说的"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)
        shown.value = "a" to TaskState.Running(1, "打开设置", "phone_launch_app")
        state.value = shown.value!!.second
        runCurrent()
        did(1, "act", "phone_launch_app", "com.chat")
        assertEquals(listOf("打开 App · 聊天"), vm.ui.value.exchanges.last().steps.map { it.text })
        vm.refresh()
        assertEquals(2, vm.ui.value.exchanges.size)
        assertEquals("胶囊里说的", vm.ui.value.exchanges.last().goal)
        endedRun.value = "r2"
        serve("a", TaskState.Succeeded("好了"))
        store.append("a", Turn("胶囊里说的", "好了", "succeeded", runId = "r2"))
        runCurrent()
        assertEquals(listOf("查天气", "胶囊里说的"), vm.ui.value.exchanges.map { it.goal })
    }

    @Test fun adoptedRunShowsItsMessage() = runTest {
        val vm = registryVm(ConversationStore(tmp.newFolder()))
        startedElsewhere("a", "胶囊里说的")
        assertEquals("a", vm.ui.value.conversationId)
        assertEquals(listOf("胶囊里说的"), vm.ui.value.exchanges.map { it.goal })
    }

    @Test fun runInNewConversationElsewhereOpensWithMessage() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded", runId = "r1"))
        val vm = registryVm(store)
        vm.openConversation("a")
        startedElsewhere("n", "新对话里说的")
        assertEquals(listOf("查天气"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(listOf("n"), vm.otherRunning.value)
        val sections = drawerSections(store.list(), CurrentConversation("a", false, "查天气", ""), vm.otherRunning.value, vm::runningGoal, 0L)
        assertEquals(listOf("新对话里说的"), sections.running.map { it.title })
        vm.openConversation("n")
        assertEquals("n", vm.ui.value.conversationId)
        assertEquals(listOf("新对话里说的"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.single().status)
        serve("n", TaskState.Succeeded("好了"))
    }

    @Test fun draftSitsBetweenJoinedAndWaitingSteers() {
        val joined = SteerNote("a", "改成明天", SteerState.Joined)
        val received = SteerNote("b", "简短点", SteerState.Received)
        val pending = SteerNote("c", "再简单点", SteerState.Pending)
        assertEquals(listOf(joined) to listOf(received, pending), steersAroundDraft(listOf(joined, received, pending)))
        assertEquals(listOf(joined) to emptyList<SteerNote>(), steersAroundDraft(listOf(joined)))
        assertEquals(emptyList<SteerNote>() to listOf(received), steersAroundDraft(listOf(received)))
    }
    @Test fun waitingForAnotherTasksAppIsStillWorking() = runTest {
        val vm = vm()
        vm.send("给张三发消息", ok)
        emit(TaskState.Running(2, "打开聊天", tool = "phone_launch_app", progress = com.anztdree.anztdroid.core.agent.RunProgress.WaitingForApp("聊天")))
        val ex = vm.ui.value.exchanges.single()
        assertEquals(ExchangeStatus.Working, ex.status)
        assertEquals("等另一个任务用完聊天", ex.line)
        assertEquals(ComposerMode.Busy, vm.ui.value.composer)
    }

    @Test fun smallWindowCanBeClosedForThisTask() = runTest {
        val open = MutableStateFlow(false)
        val vm = vmWithScreen(open)
        vm.send("打开设置看电量", ok)
        emit(TaskState.Running(0, "正在准备"))
        assertFalse("还没开屏时不浮出来", vm.ui.value.pip.visible)
        open.value = true
        runCurrent()
        assertTrue(vm.ui.value.pip.visible)
        assertFalse(vm.ui.value.pip.closed)

        vm.closePip()
        assertTrue("关掉后还有小按钮", vm.ui.value.pip.visible)
        assertTrue(vm.ui.value.pip.closed)
        assertEquals(ExchangeStatus.Working, vm.ui.value.exchanges.single().status)
        emit(TaskState.Running(1, "点了设置"))
        assertTrue(vm.ui.value.pip.closed)

        vm.reopenPip()
        assertFalse("点小按钮再打开", vm.ui.value.pip.closed)
    }

    @Test fun pipSoundButtonAlwaysDispatchesRealActionAndDoesNotInventState() = runTest {
        val vm = vm()
        vm.send("打开视频", ok)
        val id = vm.ui.value.conversationId!!
        calls.clear()
        val before = vm.ui.value.pip
        vm.togglePipSound()
        vm.togglePipSound()
        assertEquals(listOf("toggle-sound@$id", "toggle-sound@$id"), calls)
        assertEquals(before, vm.ui.value.pip)
    }

    @Test fun closedSmallWindowStillSignalsWhenItNeedsYou() = runTest {
        val open = MutableStateFlow(false)
        val vm = vmWithScreen(open)
        vm.send("付款", ok)
        emit(TaskState.Running(0, "正在准备"))
        open.value = true
        runCurrent()
        vm.closePip()
        emit(TaskState.WaitingTakeover("payment", "要你付款"))
        val pip = vm.ui.value.pip
        assertTrue(pip.visible)
        assertTrue(pip.closed)
        assertFalse("关着时接管也不弹开", pip.expanded)
        assertEquals(PipMode.NeedsYou, pip.mode)
        assertTrue(vm.ui.value.exchanges.single().status is ExchangeStatus.NeedsTakeover)
    }

    @Test fun closingTheSmallWindowOnlyLastsForThatTask() = runTest {
        val open = MutableStateFlow(false)
        val vm = vmWithScreen(open)
        vm.send("打开设置看电量", ok)
        emit(TaskState.Running(0, "正在准备"))
        open.value = true
        runCurrent()
        vm.closePip()
        emit(TaskState.Succeeded("电量 80%"))
        open.value = false
        advanceTimeBy(ChatViewModel.DONE_LINGER_MS + 1)
        runCurrent()

        vm.send("再看看存储", ok)
        emit(TaskState.Running(0, "正在准备"))
        open.value = true
        runCurrent()
        assertTrue(vm.ui.value.pip.visible)
        assertFalse(vm.ui.value.pip.closed)
    }


    @Test fun newChatTellsTheCapsuleItIsAFreshOne() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val vm = vm(store)
        assertEquals(null, store.currentChat())
        vm.newConversation()
        assertEquals(CurrentChat.Fresh, store.currentChat())
    }

    @Test fun openingAConversationTellsTheCapsuleWhichOne() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("c-old", Turn("查天气", "晴", "succeeded"))
        val vm = vm(store)
        vm.openConversation("c-old")
        assertEquals(CurrentChat.Open("c-old"), store.currentChat())
    }

    @Test fun theFirstMessageInANewChatTellsTheCapsuleItsId() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val vm = vm(store)
        vm.newConversation()
        assertTrue(vm.send("查天气", ok))
        val id = vm.ui.value.conversationId
        assertTrue(id != null)
        assertEquals(CurrentChat.Open(id!!), store.currentChat())
        emit(TaskState.Succeeded("晴"))
        assertEquals(CurrentChat.Open(id), store.currentChat())
    }

    private class FakeBranchWorkspace(var result: BranchCopyResult? = BranchCopyResult(copied = 1)) : BranchWorkspace {
        val calls = mutableListOf<Pair<String, String>>()
        override suspend fun copyInbox(sourceId: String, targetId: String, maxBytes: Long): BranchCopyResult? {
            calls += sourceId to targetId
            return result
        }
    }

    @Test fun branchFromCopiesThroughTheTurnAndOpensTheBranch() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("一", "甲", "succeeded"))
        store.append(source, Turn("二", "乙", "succeeded"))
        store.append(source, Turn("三", "丙", "succeeded"))
        store.setTitle(source, "原对话")
        val workspace = FakeBranchWorkspace()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, store,
            branchWorkspace = workspace, branchTitle = { it + " · 分支" }, clock = { 123L }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.openConversation(source)

        val target = vm.branchFrom(1)

        assertNotNull(target)
        assertTrue(target != source)
        assertEquals(target, vm.ui.value.conversationId)
        assertEquals(listOf("一", "二"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(listOf("一", "二", "三"), store.turns(source).map { it.userText })
        assertEquals("原对话 · 分支", store.title(target!!))
        assertEquals(BranchOrigin(source, 1, afterTurn = true, at = 123L), store.branchOrigin(target))
        assertEquals(listOf(source to target), workspace.calls)
    }

    @Test fun branchTitleFallsBackToTheFirstWords() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("帮我整理发票", "好了", "succeeded"))
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, store, branchTitle = { it + " · 分支" }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.openConversation(source)
        val target = vm.branchFrom(0)
        assertNotNull(target)
        assertEquals("帮我整理发票 · 分支", store.title(target!!))
    }

    @Test fun branchFromRefusesRunningBusyAndBadTurns() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("一", "甲", "succeeded"))
        val activeNow = MutableStateFlow<List<String>>(emptyList())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, activeConversations = activeNow, shownTask = shown).also { runCurrent() }
        vm.openConversation(source)

        activeNow.value = listOf(source)
        runCurrent()
        assertTrue(vm.currentRunning())
        assertNull(vm.branchFrom(0))

        activeNow.value = emptyList()
        runCurrent()
        assertFalse(vm.currentRunning())
        assertNull(vm.branchFrom(1))
        assertNull(vm.branchFrom(-1))

        assertTrue(vm.send("新一句", ok))
        assertNull(vm.branchFrom(0))
    }

    @Test fun branchFromReportsAttachmentsThatDidNotCopy() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("一", "甲", "succeeded"))
        val workspace = FakeBranchWorkspace(BranchCopyResult(copied = 0, truncated = true))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, branchWorkspace = workspace, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation(source)

        assertNotNull(vm.branchFrom(0))
        assertEquals(BranchCopyResult(copied = 0, truncated = true), vm.branchCopy.value)
        vm.clearBranchCopy()
        assertNull(vm.branchCopy.value)
    }

    @Test fun branchFromFailsWithoutSwitchingWhenTheSourceIsUnreadable() = runTest {
        val dir = tmp.newFolder()
        val store = ConversationStore(dir)
        val source = store.newConversation()
        store.append(source, Turn("一", "甲", "succeeded"))
        val vm = vm(store)
        vm.openConversation(source)
        java.io.File(dir, "$source.json").writeText("{not json")

        assertNull(vm.branchFrom(0))
        assertEquals(source, vm.ui.value.conversationId)
    }

    @Test fun branchBeforeCopiesEarlierTurnsAndReturnsPrefill() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("一", "甲", "succeeded"))
        store.append(source, Turn("二", "乙", "succeeded"))
        store.append(source, Turn("三", "丙", "succeeded"))
        store.setTitle(source, "原对话")
        val workspace = FakeBranchWorkspace()
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, store,
            branchWorkspace = workspace, branchTitle = { it + " · 分支" }, clock = { 7L }, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }
        vm.openConversation(source)

        val result = vm.branchBefore(1)

        assertNotNull(result)
        val branch = result!!.conversationId
        assertEquals("二", result.prefill)
        assertFalse(result.needsReattach)
        assertEquals(listOf("一"), store.turns(branch).map { it.userText })
        assertEquals("原对话 · 分支", store.title(branch))
        assertEquals(BranchOrigin(source, 1, afterTurn = false, at = 7L), store.branchOrigin(branch))
        assertEquals(branch, vm.ui.value.conversationId)
        assertEquals(listOf("一"), vm.ui.value.exchanges.map { it.goal })
        assertEquals(listOf(source to branch), workspace.calls)
    }

    @Test fun retryRestoresAttachmentsInOrderAndSendsEditedTextWithoutImportingThem() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        val paths = listOf("/workspace/inbox/a.pdf", "/workspace/inbox/b.jpg", "/workspace/inbox/c.jpg")
        store.append(source, Turn(paths.joinToString("\n") { "附件:$it(2 B)" }, "好", "succeeded"))
        val workspace = object : BranchWorkspace {
            override suspend fun copyInbox(sourceId: String, targetId: String, maxBytes: Long) = BranchCopyResult(0)
            override suspend fun copyInboxForRetry(sourceId: String, targetId: String, paths: List<String>, maxBytes: Long) =
                paths.map { RetryAttachmentResult(it, RetryAttachmentStatus.COPIED, 2) }
            override suspend fun checkInboxAttachments(targetId: String, paths: List<String>) =
                paths.map { RetryAttachmentResult(it, RetryAttachmentStatus.COPIED, 2) }
        }
        var imports = 0
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, branchWorkspace = workspace,
            importAttachments = { _, _ -> imports++; ImportResult(emptyList(), emptyList()) }, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation(source)
        val result = vm.branchBefore(0)!!
        assertEquals("", vm.ui.value.input)
        assertEquals(paths, vm.ui.value.attachments.map { it.workspacePath })
        assertTrue(calls.none { it.startsWith("start:") })
        vm.removeAttachment(vm.ui.value.attachments[1].uri)
        vm.input("修改后的问题")
        assertTrue(vm.send("修改后的问题", ok))
        runCurrent()
        assertEquals(0, imports)
        assertEquals("start:修改后的问题\n附件:${paths[0]}(2 B)\n附件:${paths[2]}(2 B)", calls.last { it.startsWith("start:") })
        assertFalse(result.needsReattach)
    }

    @Test fun retryReportsMissingItemsAndKeepsDraftsSeparate() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        val first = "/workspace/inbox/a.pdf"
        val missing = "/workspace/inbox/b.jpg"
        store.append(source, Turn("原文\n附件:$first(2 B)\n附件:$missing(2 B)", "好", "succeeded"))
        val workspace = object : BranchWorkspace {
            override suspend fun copyInbox(sourceId: String, targetId: String, maxBytes: Long) = BranchCopyResult(0)
            override suspend fun copyInboxForRetry(sourceId: String, targetId: String, paths: List<String>, maxBytes: Long) =
                listOf(RetryAttachmentResult(first, RetryAttachmentStatus.COPIED, 2), RetryAttachmentResult(missing, RetryAttachmentStatus.MISSING))
        }
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, branchWorkspace = workspace, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation(source)
        vm.input("原会话草稿")
        val result = vm.branchBefore(0)!!
        assertEquals(listOf(missing), result.failures.map { it.path })
        assertEquals(listOf(first), vm.ui.value.attachments.map { it.workspacePath })
        vm.openConversation(source)
        assertEquals("原会话草稿", vm.ui.value.input)
        assertTrue(vm.ui.value.attachments.isEmpty())
        vm.openConversation(result.conversationId)
        assertEquals("原文", vm.ui.value.input)
        assertEquals(listOf(first), vm.ui.value.attachments.map { it.workspacePath })
    }

    @Test fun retryReportsFailuresForAttachmentsInEarlierTurns() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        val previous = "/workspace/inbox/old.pdf"
        val current = "/workspace/inbox/new.jpg"
        store.append(source, Turn("以前\n附件:$previous(2 B)", "好", "succeeded"))
        store.append(source, Turn("现在\n附件:$current(2 B)", "好", "succeeded"))
        val workspace = object : BranchWorkspace {
            override suspend fun copyInbox(sourceId: String, targetId: String, maxBytes: Long) = BranchCopyResult(0)
            override suspend fun copyInboxForRetry(sourceId: String, targetId: String, paths: List<String>, maxBytes: Long): List<RetryAttachmentResult> {
                assertEquals(listOf(current, previous), paths)
                return listOf(RetryAttachmentResult(current, RetryAttachmentStatus.COPIED, 2), RetryAttachmentResult(previous, RetryAttachmentStatus.OVER_LIMIT))
            }
        }
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, branchWorkspace = workspace, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation(source)
        val result = vm.branchBefore(1)!!
        assertEquals(listOf(previous), result.failures.map { it.path })
        assertEquals(listOf(current), vm.ui.value.attachments.map { it.workspacePath })
    }

    @Test fun retryDoesNotSendWhenRestoredFileDisappears() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        val path = "/workspace/inbox/a.pdf"
        store.append(source, Turn("看看\n附件:$path(2 B)", "好", "succeeded"))
        val workspace = object : BranchWorkspace {
            override suspend fun copyInbox(sourceId: String, targetId: String, maxBytes: Long) = BranchCopyResult(0)
            override suspend fun copyInboxForRetry(sourceId: String, targetId: String, paths: List<String>, maxBytes: Long) =
                paths.map { RetryAttachmentResult(it, RetryAttachmentStatus.COPIED, 2) }
            override suspend fun checkInboxAttachments(targetId: String, paths: List<String>) =
                paths.map { RetryAttachmentResult(it, RetryAttachmentStatus.MISSING) }
        }
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, branchWorkspace = workspace, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation(source)
        vm.branchBefore(0)!!
        assertTrue(vm.send("看看", ok))
        runCurrent()
        assertTrue(calls.none { it.startsWith("start:") })
        assertEquals("看看", vm.ui.value.input)
        assertEquals(listOf("a.pdf"), vm.ui.value.rejectedAttachments.map { it.name })
        assertEquals(1, vm.ui.value.attachments.size)
    }

    @Test fun branchBeforeTheFirstTurnIsEmptyAndFlagsAttachments() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("看这个\n附件:/workspace/inbox/a.pdf(1 KB)", "好", "succeeded"))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, branchTitle = { it + " · 分支" }, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.openConversation(source)

        val result = vm.branchBefore(0)

        assertNotNull(result)
        assertEquals("看这个", result!!.prefill)
        assertTrue(result.needsReattach)
        assertTrue(store.turns(result.conversationId).isEmpty())
        assertTrue(store.list().none { it.id == result.conversationId })
        assertEquals(result.conversationId, vm.ui.value.conversationId)
        assertTrue(vm.ui.value.exchanges.isEmpty())
    }

    @Test fun branchMenuMatchesWhatTheActionAllows() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("一", "甲", "succeeded"))
        val activeNow = MutableStateFlow<List<String>>(emptyList())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, activeConversations = activeNow, shownTask = shown).also { runCurrent() }
        assertNull(vm.branchTurn("r0"))
        assertNull(vm.retryTurn("u0"))
        vm.openConversation(source)

        assertEquals(0, vm.branchTurn("r0"))
        assertEquals(0, vm.retryTurn("u0"))
        assertNull(vm.branchTurn("u0"))
        assertNull(vm.retryTurn("r0"))

        activeNow.value = listOf(source)
        runCurrent()
        assertNull(vm.branchTurn("r0"))
        assertNull(vm.retryTurn("u0"))

        activeNow.value = emptyList()
        runCurrent()
        assertTrue(vm.send("新一句", ok))
        assertNull(vm.branchTurn("r1"))
        assertNull(vm.retryTurn("u1"))
        assertNull(vm.retryTurn("u0"))
        assertNull(vm.branchBefore(1))
        assertNull(vm.branchFrom(1))
    }

    @Test fun branchBeforeRefusesRunningBusyAndBadTurns() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val source = store.newConversation()
        store.append(source, Turn("一", "甲", "succeeded"))
        val activeNow = MutableStateFlow<List<String>>(emptyList())
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, activeConversations = activeNow, shownTask = shown).also { runCurrent() }
        vm.openConversation(source)

        activeNow.value = listOf(source)
        runCurrent()
        assertNull(vm.branchBefore(0))

        activeNow.value = emptyList()
        runCurrent()
        assertNull(vm.branchBefore(1))
        assertNull(vm.branchBefore(-1))

        assertTrue(vm.send("新一句", ok))
        assertNull(vm.branchBefore(0))
    }
    @Test fun archiveCurrentConversationStartsNewOneAndKeepsDraft() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        val vm = vm(store)
        vm.openConversation("a")
        vm.input("还没发出去的补充")
        runCurrent()

        assertTrue(vm.archiveConversation("a"))

        assertTrue(vm.ui.value.conversationId != "a")
        assertNotNull(store.archivedAt("a"))
        assertTrue(store.list().none { it.id == "a" })
        vm.openConversation("a")
        assertEquals("还没发出去的补充", vm.ui.value.input)
    }

    @Test fun archiveOtherConversationKeepsCurrentAndHidesIt() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        store.append("b", Turn("订票", "好了", "succeeded"))
        val vm = vm(store)
        vm.openConversation("a")

        assertTrue(vm.archiveConversation("b"))

        assertEquals("a", vm.ui.value.conversationId)
        assertNotNull(store.archivedAt("b"))
        assertEquals(listOf("a"), store.list().map { it.id })
    }

    @Test fun archiveRunningConversationIsRefused() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        val running = MutableStateFlow(listOf("a"))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, activeConversations = running, shownTask = shown).also { runCurrent() }

        assertFalse(vm.archiveConversation("a"))
        assertNull(store.archivedAt("a"))
    }

    @Test fun unarchiveConversationBringsItBack() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        val vm = vm(store)
        vm.setPinned("a", true)
        assertTrue(vm.archiveConversation("a"))

        vm.unarchiveConversation("a")

        assertNull(store.archivedAt("a"))
        assertEquals(listOf("a"), store.list().map { it.id })
        assertNotNull(store.pinnedAt("a"))
    }

    @Test fun unarchiveConversationsRestoresSelectedOnes() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("a", Turn("查天气", "晴", "succeeded"))
        store.append("b", Turn("订票", "好了", "succeeded"))
        store.append("c", Turn("记账", "记好了", "succeeded"))
        val vm = vm(store)
        listOf("a", "b", "c").forEach { assertTrue(store.setArchived(it, true)) }

        vm.unarchiveConversations(listOf("a", "c"))

        assertNull(store.archivedAt("a"))
        assertNull(store.archivedAt("c"))
        assertNotNull(store.archivedAt("b"))
        assertEquals(setOf("a", "c"), store.list().map { it.id }.toSet())
    }

    @Test fun archiveConversationsSkipsRunningAndCurrentOnes() = runTest {
        val store = ConversationStore(tmp.newFolder())
        listOf("a", "b", "c", "d").forEach { store.append(it, Turn("第 $it 个", "好", "succeeded")) }
        val running = MutableStateFlow(listOf("c"))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, activeConversations = running, shownTask = shown).also { runCurrent() }
        vm.openConversation("a")

        assertEquals(2, vm.archiveConversations(listOf("a", "b", "c", "d")))

        assertEquals("a", vm.ui.value.conversationId)
        assertNull(store.archivedAt("a"))
        assertNotNull(store.archivedAt("b"))
        assertNull(store.archivedAt("c"))
        assertNotNull(store.archivedAt("d"))
    }

    @Test fun batchArchiveSkipsUnsentDraftButArchivesSavedConversationWithDraft() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("saved", Turn("已有消息", "回答", "succeeded"))
        val vm = vm(store)
        vm.input("尚未发送")
        val unsent = vm.ui.value.conversationId!!
        vm.openConversation("saved")
        vm.input("已有对话的草稿")
        vm.newConversation()
        runCurrent()

        assertTrue(vm.withDrafts(store.list()).any { it.id == unsent })
        assertEquals(1, vm.archiveConversations(listOf(unsent, "saved")))
        assertNull(store.archivedAt(unsent))
        assertNotNull(store.archivedAt("saved"))
        vm.openConversation(unsent)
        assertEquals("尚未发送", vm.ui.value.input)
        vm.openConversation("saved")
        assertEquals("已有对话的草稿", vm.ui.value.input)
    }

    @Test fun personalTaskCanBeOpenedWhileOrdinaryConversationIsBusyWithoutStartingWork() = runTest {
        val store = ConversationStore(tmp.newFolder())
        store.append("personal-work", Turn("整理资料", "整理完成", "succeeded"))
        val vm = vm(store)
        vm.send("正在做原来的事", ok)
        emit(TaskState.Running(1, "处理中"))
        vm.openPersonalTask("personal-work")
        assertEquals("personal-work", vm.ui.value.conversationId)
        assertEquals("整理资料", vm.ui.value.exchanges.first().goal)
        assertEquals(1, calls.count { it.startsWith("start:") })
    }

    @Test fun projectDraftPersistsOnSendAndDeletesWithProject() = runTest {
        val conversations = ConversationStore(tmp.newFolder("chats"))
        val projects = com.anztdree.anztdroid.chat.ProjectStore(tmp.newFolder("projects"))
        val resolver = com.anztdree.anztdroid.chat.WorkspaceResolver(conversations, projects)
        val p1 = projects.create("科研").getOrThrow()
        var deletedProjectId: String? = null
        val vm = ChatViewModel(
            backgroundScope, state, stage, actions, conversations,
            appLabel = { it }, activities = acts, steers = steerFlow,
            projectStore = projects,
            removeProject = { pid -> deletedProjectId = pid },
            workspaceResolver = resolver, shownTask = shown, activeConversations = active,
        ).also { runCurrent() }

        vm.newConversation(p1.id)
        assertEquals(p1.id, vm.ui.value.projectId)
        vm.input("先建个草稿")
        val draftId = vm.ui.value.conversationId!!
        assertEquals(com.anztdree.anztdroid.cap.sandbox.WorkspaceKey.Project(p1.id), resolver.resolve(draftId))
        assertTrue(vm.send("先建个草稿", ok))
        assertEquals(p1.id, conversations.projectId(draftId))

        vm.deleteProject(p1.id)
        runCurrent()
        assertEquals(p1.id, deletedProjectId)
        assertTrue(vm.ui.value.conversationId != draftId)
        assertNull(vm.ui.value.projectId)
    }

    @Test fun choosingMainModelWaitsForFirstMessageBeforeWritingSidecar() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val choice = ModelChoice.Model("cfg-2")
        val catalog = FakeMainModelCatalog(global = "m1", options = listOf(MainModelOption(choice, "m2")),
            labels = mapOf(choice to "m2"), allowed = setOf(choice))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, mainModels = catalog, shownTask = shown, activeConversations = active).also { runCurrent() }

        vm.chooseMainModel(choice)
        assertNull(vm.ui.value.conversationId)
        assertEquals(choice, vm.ui.value.mainModel.override)
        assertEquals("m2", vm.ui.value.mainModel.label)
        assertFalse(vm.ui.value.mainModel.fallback)
        assertTrue(tmp.root.listFiles().orEmpty().none { it.name.endsWith(".settings.json") })

        assertTrue(vm.send("用新模型", ok))
        val id = vm.ui.value.conversationId!!
        assertEquals(choice, store.settings(id).main)
        vm.chooseMainModel(null)
        assertNull(store.settings(id).main)
        assertNull(vm.ui.value.mainModel.override)
        assertEquals("m1", vm.ui.value.mainModel.label)
    }

    @Test fun thinkingEffortIsKeptWithTheModelChoiceAndFollowGlobalClearsIt() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val choice = ModelChoice.Model("cfg-2")
        val catalog = FakeMainModelCatalog(global = "m1", options = listOf(MainModelOption(choice, "m2")),
            labels = mapOf(choice to "m2"), allowed = setOf(choice))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, mainModels = catalog, shownTask = shown, activeConversations = active).also { runCurrent() }

        vm.chooseReasoningEffort("high")
        vm.chooseMainModel(choice)
        assertEquals("high", vm.ui.value.mainModel.effort)
        assertTrue(vm.send("想深一点", ok))
        val id = vm.ui.value.conversationId!!
        assertEquals(com.anztdree.anztdroid.chat.ConversationSettings(choice, "high"), store.settings(id))
        assertEquals("high", store.runReasoningEffort(id))
        vm.chooseReasoningEffort(null)
        assertEquals(com.anztdree.anztdroid.chat.ConversationSettings(choice), store.settings(id))
        assertNull(vm.ui.value.mainModel.effort)
    }

    @Test fun assignedButUnmaterializedConversationDoesNotGetEarlySidecar() = runTest {
        val dir = tmp.newFolder()
        val store = ConversationStore(dir)
        val choice = ModelChoice.Group("group-2")
        val catalog = FakeMainModelCatalog(global = "m1", options = listOf(MainModelOption(choice, "组", group = true)),
            labels = mapOf(choice to "组"), allowed = setOf(choice))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store,
            mainModels = catalog, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.newConversation()
        val id = vm.ui.value.conversationId!!
        assertFalse(store.exists(id))

        vm.chooseMainModel(choice)
        assertFalse(java.io.File(dir, "$id.settings.json").exists())
        assertTrue(vm.send("第一句话", ok))
        assertEquals(choice, store.settings(id).main)
    }

    @Test fun unavailableChoiceIsRetainedWhileChipShowsGlobalFallback() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val id = store.newConversation()
        store.append(id, Turn("一", "甲", "succeeded"))
        val gone = ModelChoice.Model("gone")
        store.setSettings(id, com.anztdree.anztdroid.chat.ConversationSettings(gone))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store,
            mainModels = FakeMainModelCatalog(global = "m1"), shownTask = shown, activeConversations = active).also { runCurrent() }

        vm.openConversation(id)
        runCurrent()
        assertTrue(vm.ui.value.mainModel.fallback)
        assertEquals("m1", vm.ui.value.mainModel.label)
        assertEquals(gone, vm.ui.value.mainModel.override)
        assertEquals(gone, store.settings(id).main)
    }

    @Test fun catalogChangesRefreshChipWithoutChangingStoredChoice() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val catalog = FakeMainModelCatalog(global = "m1")
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, mainModels = catalog, shownTask = shown, activeConversations = active).also { runCurrent() }
        assertEquals("m1", vm.ui.value.mainModel.label)

        catalog.global = "m3"
        catalog.changes.emit(Unit)
        runCurrent()
        assertEquals("m3", vm.ui.value.mainModel.label)
        assertNull(vm.ui.value.mainModel.override)
    }

    @Test fun switchingConversationsDoesNotCarryPendingChoice() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val choice = ModelChoice.Model("cfg-2")
        val catalog = FakeMainModelCatalog(global = "m1", labels = mapOf(choice to "m2"), allowed = setOf(choice))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, mainModels = catalog, shownTask = shown, activeConversations = active).also { runCurrent() }
        vm.chooseMainModel(choice)
        vm.newConversation()
        assertNull(vm.ui.value.mainModel.override)
        assertEquals("m1", vm.ui.value.mainModel.label)
        assertTrue(vm.send("跟随全局", ok))
        assertNull(store.settings(vm.ui.value.conversationId!!).main)
    }

    @Test fun abandonedUnnumberedChoiceDoesNotReturnAfterOpeningExistingAndStartingNew() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val existing = store.newConversation()
        store.append(existing, Turn("已有", "回答", "succeeded"))
        val choice = ModelChoice.Model("cfg-2")
        val catalog = FakeMainModelCatalog(global = "m1", labels = mapOf(choice to "m2"), allowed = setOf(choice))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store, mainModels = catalog, shownTask = shown, activeConversations = active).also { runCurrent() }

        vm.chooseMainModel(choice)
        vm.openConversation(existing)
        vm.newConversation()

        assertTrue(vm.ui.value.conversationId != existing)
        assertNull(vm.ui.value.mainModel.override)
        assertEquals("m1", vm.ui.value.mainModel.label)
        assertTrue(vm.send("跟随全局", ok))
        assertNull(store.settings(vm.ui.value.conversationId!!).main)
    }

    @Test fun assignedDraftChoiceDoesNotLeakIntoAnotherConversation() = runTest {
        val store = ConversationStore(tmp.newFolder())
        val existing = store.newConversation()
        store.append(existing, Turn("已有", "回答", "succeeded"))
        val choice = ModelChoice.Model("cfg-2")
        val catalog = FakeMainModelCatalog(global = "m1", labels = mapOf(choice to "m2"), allowed = setOf(choice))
        val vm = ChatViewModel(backgroundScope, state, stage, actions, store,
            mainModels = catalog, shownTask = shown, activeConversations = active).also { runCurrent() }

        vm.chooseMainModel(choice)
        val draft = vm.claimConversation()
        vm.openConversation(existing)
        assertTrue(vm.send("不动旧对话", ok))

        assertNull(store.settings(existing).main)
        assertFalse(java.io.File(tmp.root, "$draft.settings.json").exists())
    }
}

private class FakeMainModelCatalog(
    var global: String? = null,
    private val options: List<MainModelOption> = emptyList(),
    private val labels: Map<ModelChoice, String> = emptyMap(),
    private val allowed: Set<ModelChoice> = emptySet(),
) : MainModelCatalog {
    override val changes = MutableSharedFlow<Unit>()
    override fun options(): List<MainModelOption> = options
    override fun usable(choice: ModelChoice?): ModelChoice? = choice?.takeIf { it in allowed }
    override fun label(choice: ModelChoice): String? = labels[choice]
    override fun globalLabel(): String? = global
    override fun isGroup(choice: ModelChoice): Boolean = choice is ModelChoice.Group
}
