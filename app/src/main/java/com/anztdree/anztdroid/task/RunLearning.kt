package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.core.general.NOTICES_READ
import com.anztdree.anztdroid.core.proactive.ObservedContext
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.core.agent.LearnGate
import com.anztdree.anztdroid.core.agent.RunOutcome
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.core.learn.knowledge.FrontMatter
import com.anztdree.anztdroid.core.learn.knowledge.GuideCatalog
import com.anztdree.anztdroid.core.learn.knowledge.KnowledgeStore
import com.anztdree.anztdroid.core.learn.knowledge.AppKnowledgeDrafter
import com.anztdree.anztdroid.core.learn.knowledge.AppKnowledgeDraftStore
import com.anztdree.anztdroid.core.learn.knowledge.AppKnowledgeStage
import com.anztdree.anztdroid.core.learn.knowledge.AppRunInput
import com.anztdree.anztdroid.core.learn.memory.Change
import com.anztdree.anztdroid.core.learn.memory.MemoryExtractor
import com.anztdree.anztdroid.core.learn.memory.MemorySource
import com.anztdree.anztdroid.core.learn.memory.MemoryStore
import com.anztdree.anztdroid.core.run.record.RunEvent
import com.anztdree.anztdroid.core.screen.observation.PlaceKind
import com.anztdree.anztdroid.core.run.RunOrigin
import com.anztdree.anztdroid.core.learn.skills.DraftInput
import com.anztdree.anztdroid.core.learn.skills.DraftResult
import com.anztdree.anztdroid.core.learn.skills.Eligibility
import com.anztdree.anztdroid.core.learn.skills.PersonalSkills
import com.anztdree.anztdroid.core.learn.skills.SkillDrafter
import com.anztdree.anztdroid.core.learn.skills.SkillFollow
import com.anztdree.anztdroid.core.learn.skills.SkillNote
import com.anztdree.anztdroid.core.learn.skills.SkillOutcomes
import com.anztdree.anztdroid.core.learn.skills.SkillResult
import com.anztdree.anztdroid.core.learn.skills.SkillStatus
import com.anztdree.anztdroid.core.screen.map.ScreenMapBuilder
import com.anztdree.anztdroid.core.screen.map.ScreenMapGrower
import com.anztdree.anztdroid.core.screen.map.ScreenMapStore
import com.anztdree.anztdroid.memory.RunNotes
import com.anztdree.anztdroid.settings.MemorySwitches
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.anztdree.anztdroid.core.tool.ToolIndex

data class RunAftermath(
    val conversationId: String,
    val runId: String?,
    val goal: String,
    val end: TaskState,
    val utterances: List<String>,
    val saved: List<Change>,
    val usedMemory: List<String>,
    val toolNames: Set<String>,
    val tools: ToolIndex,
    val events: suspend () -> List<RunEvent>,
    val origin: RunOrigin = RunOrigin.Ui,
    val knowledge: KnowledgeStore? = null,
    val outcome: RunOutcome = RunOutcome.Unknown,
    /**
     */
    val noticeTainted: Boolean = false,
)

/**
 *
 */
class RunLearning(
    private val switches: MemorySwitches,
    private val store: MemoryStore?,
    private val skills: PersonalSkills,
    private val catalog: GuideCatalog,
    private val extractor: MemoryExtractor?,
    private val drafter: SkillDrafter?,
    private val ids: () -> String,
    private val autoApprove: Boolean = false,
    private val yieldToForeground: suspend () -> Unit = {},
    private val appDrafter: AppKnowledgeDrafter? = null,
    private val appDrafts: AppKnowledgeDraftStore? = null,
    private val screenMaps: ScreenMapStore? = null,
) {
    suspend fun learn(a: RunAftermath): RunNotes {
        yieldToForeground()
        val events = guarded(emptyList()) { a.events() }
        growGraphs(a, events)
        val used = events.filterIsInstance<RunEvent.SkillUsed>()
        val followed = SkillFollow.followed(events, used, a.tools, catalog::skillPlaces)
        val skillNotes = recordOutcomes(followed, used, a.end, a.outcome).toMutableList()
        val trial = SkillOutcomes.resultOf(a.end, a.outcome)?.takeIf { it != SkillResult.unreviewed }
        val trialNames = events.filterIsInstance<RunEvent.State>().filter { it.name == "knowledge_trial_used" }.map { it.detail }.distinct()
        if (trial != null) trialNames.forEach { name -> guarded(null) { appDrafts?.recordTrial(name, trial == SkillResult.verified) } }

        val changes = a.saved.toMutableList()
        val store = store
        val extractor = extractor
        val learnable = a.origin == RunOrigin.Ui && a.end is TaskState.Succeeded
        val readWeb = events.filterIsInstance<RunEvent.Observed>().any { it.place?.kind in setOf(PlaceKind.Site, PlaceKind.Page) }
        val readNotices = events.filterIsInstance<RunEvent.Activity>().any { it.label == NOTICES_READ }
            || events.filterIsInstance<RunEvent.State>().any { it.name == ObservedContext.RUN_STATE }
        if (learnable && !readWeb && !readNotices && !a.noticeTainted && a.runId != null && store != null && extractor != null && switches.autoRemember && a.utterances.isNotEmpty()) {
            val now = store.clock()
            changes += guarded(emptyList()) {
                yieldToForeground()
                extractor.extract(a.utterances, MemoryExtractor.related(a.utterances, store.items.value), store) { q, habit ->
                    MemorySource(if (habit) "kebiasaan" else "user_said", q, a.conversationId, now, a.origin.name)
                }
            }
        }

        val done = learnable && LearnGate.done(a.end, a.outcome)
        if (done) draft(a, events, followed.toList())?.let(skillNotes::add)
        if (a.origin == RunOrigin.Ui) skillNotes += draftApps(a, events)
        return RunNotes(a.conversationId, a.runId.orEmpty(), MemoryExtractor.notes(changes), a.usedMemory, skillNotes)
    }

    /**
     */
    private suspend fun recordOutcomes(followed: Set<String>, used: List<RunEvent.SkillUsed>, end: TaskState, outcome: RunOutcome): List<SkillNote> {
        val result = SkillOutcomes.resultOf(end, outcome) ?: return emptyList()
        if (followed.size != 1) return emptyList()
        return used.filter { it.name in followed }.groupBy { it.name }.mapNotNull { (name, uses) ->
            val next = guarded(null) {
                skills.update(name) { s -> if (s.status == SkillStatus.active || s.status == SkillStatus.trial) SkillOutcomes.record(s, result, followed = true) else null }
            } ?: return@mapNotNull null
            when (next.status) {
                SkillStatus.suspended -> SkillNote(tr(R.string.skill_suspended, name), suspended = name)
                SkillStatus.active -> if (uses.isNotEmpty() && result == SkillResult.verified) SkillNote(tr(R.string.skill_verified, name)) else null
                else -> null
            }
        }
    }

    private suspend fun draft(a: RunAftermath, events: List<RunEvent>, used: List<String>): SkillNote? {
        val d = drafter ?: return null
        val runId = a.runId ?: return null
        if (!switches.learnSkills) return null
        if (events.any { it is RunEvent.Replay && it.matched }) return null
        val followed = used.firstOrNull().takeIf { SkillOutcomes.resultOf(a.end, a.outcome) == SkillResult.verified }
        val done = a.end as? TaskState.Succeeded
        if (Eligibility.check(events, followed, a.tools, done = LearnGate.done(a.end, a.outcome)) != null) return null
        val r = guarded(null) {
            yieldToForeground()
            d.draft(DraftInput(runId, a.goal, done?.answer.orEmpty(), done?.sources.orEmpty(), events, a.toolNames, a.tools), skills, catalog)
        }
        val draft = r as? DraftResult.Draft ?: return null
        val id = draft.replacesPending ?: ids()
        guarded(Unit) { skills.putPending(id, draft.skill) }
        if (autoApprove) {
            guarded(null) { skills.approve(id) }
            return null
        }
        val description = FrontMatter.parse(draft.skill.markdown).first["description"] as? String ?: draft.skill.name
        return SkillNote(tr(R.string.skill_learned, description), draftId = id)
    }

    private suspend fun draftApps(a: RunAftermath, events: List<RunEvent>): List<SkillNote> {
        val drafter = appDrafter ?: return emptyList()
        val drafts = appDrafts ?: return emptyList()
        val knowledge = a.knowledge ?: return emptyList()
        val runId = a.runId ?: return emptyList()
        if (!switches.learnSkills) return emptyList()
        val run = AppRunInput(runId, a.goal, a.end, a.outcome, events, a.tools)
        return AppKnowledgeDrafter.touched(events, a.tools, knowledge).mapNotNull { app ->
            if (guarded(true) { drafts.all().any { it.appName == app.name && it.stage == AppKnowledgeStage.Draft } }) return@mapNotNull null
            val current = guarded(null) { drafts.inUse(app.name) }
            val draft = guarded(null) {
                yieldToForeground()
                drafter.draft(run, app, knowledge.builtIn(app.name), current, ids(), events.lastOrNull()?.atMs ?: 0L)
            } ?: return@mapNotNull null
            if (!guarded(false) { drafts.putPending(draft) }) return@mapNotNull null
            SkillNote(tr(if (draft.revises != null) R.string.skill_app_revised else R.string.skill_app_draft, app.display))
        }
    }

    private suspend fun <T> guarded(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        fallback
    }

    private suspend fun growGraphs(a: RunAftermath, events: List<RunEvent>) {
        val store = screenMaps ?: return
        if (a.origin != RunOrigin.Ui) return
        val fragments = ScreenMapBuilder().apply(a.runId ?: "", events)
        if (fragments.isEmpty()) return
        guarded(Unit) {
            withContext(Dispatchers.IO) { ScreenMapGrower.grow(store, fragments) }
        }
    }

    companion object {
        suspend fun launchAfter(scope: CoroutineScope, notify: suspend () -> Unit, learn: suspend () -> Unit): Job {
            notify()
            return scope.launch { learn() }
        }
    }
}
