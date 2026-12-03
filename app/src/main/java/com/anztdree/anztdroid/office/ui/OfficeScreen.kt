package com.anztdree.anztdroid.office.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.core.agent.TaskState
import com.anztdree.anztdroid.core.learn.knowledge.FrontMatter
import com.anztdree.anztdroid.core.learn.skills.PersonalSkill
import com.anztdree.anztdroid.core.learn.skills.SkillStatus
import com.anztdree.anztdroid.memory.MemoryRuntime
import com.anztdree.anztdroid.office.OfficeMood
import com.anztdree.anztdroid.office.OfficeScene3D
import com.anztdree.anztdroid.office.OfficeStyleStore
import com.anztdree.anztdroid.settings.rememberChatIdentity
import com.anztdree.anztdroid.task.TaskRun
import com.anztdree.anztdroid.ui.components.AnztdroidButton
import com.anztdree.anztdroid.ui.components.ButtonKind
import com.anztdree.anztdroid.ui.components.ButtonSize
import com.anztdree.anztdroid.ui.components.PlainListTheme
import com.anztdree.anztdroid.ui.components.TopBar
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidShapes
import com.anztdree.anztdroid.ui.theme.AnztdroidSize
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import com.anztdree.anztdroid.ui.theme.liveBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

private fun waitingOnYou(s: TaskState): Boolean =
    s is TaskState.Held || s is TaskState.WaitingTakeover || s is TaskState.WaitingConfirmation || s is TaskState.WaitingInput

/**
 * Layar Kantor: adegan 3D penuh berisi karakter asisten yang benar-benar bergerak,
 * ditambah cerminan langsung pekerjaannya — semua pekerjaan yang muncul di obrolan
 * terlihat di sini, dan pekerjaan yang diajari lewat tombol Ajari anztdroid punya
 * pemicu satu ketukan untuk mengulangnya; saat diulang, pelaksanaannya ikut tampil.
 */
@Composable
fun OfficeScreen(
    runs: StateFlow<List<TaskRun>>,
    memory: MemoryRuntime,
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onRunSkill: (PersonalSkill) -> Unit,
) {
    val context = LocalContext.current
    val styleStore = remember(context) { OfficeStyleStore.get(context) }
    val style by styleStore.style.collectAsState()
    val identity = rememberChatIdentity()
    val runList by runs.collectAsState()
    val skillRev by memory.skillRevision.collectAsState()
    val taught by produceState<List<PersonalSkill>>(emptyList(), memory, skillRev) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                memory.skills().list()
                    .filter { it.status == SkillStatus.active || it.status == SkillStatus.trial }
                    .sortedByDescending { it.createdAt }
            }.getOrDefault(emptyList())
        }
    }
    var showSheet by remember { mutableStateOf(false) }

    PlainListTheme {
        Column(Modifier.fillMaxSize().background(AnztdroidTheme.colors.bg).liveBackdrop().testTag("office-screen")) {
            TopBar(
                stringResource(R.string.office_title),
                AnztdroidIcons.Back, onBack, stringResource(R.string.back),
                subtitle = stringResource(R.string.office_subtitle),
                right = {
                    Box(
                        Modifier.size(AnztdroidSize.IconButton).clip(CircleShape)
                            .background(AnztdroidTheme.colors.fill)
                            .clickable(role = Role.Button) { showSheet = true }
                            .testTag("office-customize"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AnztdroidIcons.Spark, stringResource(R.string.office_customize), Modifier.size(AnztdroidSize.Icon), tint = AnztdroidTheme.colors.ink)
                    }
                },
            )
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("scene") {
                    SceneCard3D(style, runList, identity.assistantDisplayName)
                }
                item("work-header") { SectionHeader(stringResource(R.string.office_section_work)) }
                if (runList.isEmpty()) {
                    item("work-empty") { EmptyWork() }
                } else {
                    items(runList, key = { it.conversationId }) { run ->
                        WorkCard(run, onOpenConversation)
                    }
                }
                item("taught-header") {
                    Column(Modifier.padding(top = 6.dp)) {
                        SectionHeader(stringResource(R.string.office_section_taught))
                        Text(
                            stringResource(R.string.office_taught_hint),
                            Modifier.padding(horizontal = 2.dp, vertical = 3.dp),
                            style = AnztdroidType.Hint, color = AnztdroidTheme.colors.ink3,
                        )
                    }
                }
                if (taught.isEmpty()) {
                    item("taught-empty") { TaughtEmpty() }
                } else {
                    items(taught, key = { "taught-" + it.name }) { skill ->
                        TaughtCard(skill, onRunSkill)
                    }
                }
                item("end") { Spacer(Modifier.height(10.dp)) }
            }
        }
    }

    if (showSheet) {
        OfficeCustomizeSheet(
            style,
            onChange = { next -> styleStore.edit { next } },
            onDone = { saved ->
                styleStore.save(saved)
                showSheet = false
            },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(text, Modifier.padding(horizontal = 2.dp, vertical = 2.dp), style = AnztdroidType.Title, color = AnztdroidTheme.colors.ink)
}

@Composable
private fun SceneCard3D(style: com.anztdree.anztdroid.office.OfficeStyle, runList: List<TaskRun>, name: String) {
    val c = AnztdroidTheme.colors
    val mood by produceState(OfficeMood.Idle, runList) {
        if (runList.isEmpty()) {
            value = OfficeMood.Idle
        } else {
            combine(runList.map { it.state }) { states ->
                when {
                    states.any { it is TaskState.Running } -> OfficeMood.Working
                    states.any { waitingOnYou(it) } -> OfficeMood.Waiting
                    else -> OfficeMood.Idle
                }
            }.collect { value = it }
        }
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(1.6f).clip(AnztdroidShapes.Card).testTag("office-scene"),
    ) {
        OfficeScene3D(style, mood == OfficeMood.Working, mood == OfficeMood.Waiting, AnztdroidTheme.reduceMotion, Modifier.fillMaxSize())
        // Papan status kerja di atas adegan 3D
        Column(
            Modifier.align(Alignment.BottomStart).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MoodChip(mood)
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(c.glass).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(AnztdroidIcons.Person, null, Modifier.size(13.dp), tint = c.ink)
                Text(name, style = AnztdroidType.Label, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (mood == OfficeMood.Idle) {
            Text(
                stringResource(R.string.office_status_idle_hint),
                Modifier.align(Alignment.BottomEnd).padding(10.dp).width(120.dp),
                style = AnztdroidType.Micro, color = c.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MoodChip(mood: OfficeMood) {
    val c = AnztdroidTheme.colors
    val label = stringResource(
        when (mood) {
            OfficeMood.Working -> R.string.office_status_working
            OfficeMood.Waiting -> R.string.office_status_waiting
            OfficeMood.Idle -> R.string.office_status_idle
        },
    )
    val dot = when (mood) {
        OfficeMood.Working -> c.ok
        OfficeMood.Waiting -> c.warnSolid
        OfficeMood.Idle -> c.ink3
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(c.glass).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).background(dot, CircleShape))
        Text(label, style = AnztdroidType.Label, color = c.ink, maxLines = 1)
    }
}

@Composable
private fun EmptyWork() {
    val c = AnztdroidTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(AnztdroidShapes.Card).background(c.fill).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.office_work_empty), style = AnztdroidType.Body, color = c.ink)
        Text(stringResource(R.string.office_status_idle_hint), style = AnztdroidType.Hint, color = c.ink3)
    }
}

@Composable
private fun WorkCard(run: TaskRun, onOpenConversation: (String) -> Unit) {
    val c = AnztdroidTheme.colors
    val state by run.state.collectAsState()
    val running = state is TaskState.Running
    val waiting = waitingOnYou(state)
    Column(
        Modifier.fillMaxWidth().clip(AnztdroidShapes.Card).background(c.fill).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                run.goal, Modifier.weight(1f),
                style = AnztdroidType.BodyStrong, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (running) {
                (state as TaskState.Running).let { r ->
                    Text(
                        stringResource(R.string.office_work_step, r.step),
                        Modifier.clip(RoundedCornerShape(50)).background(c.accentSoft).padding(horizontal = 9.dp, vertical = 4.dp),
                        style = AnztdroidType.Micro, color = c.accent,
                    )
                }
            } else if (waiting) {
                Text(
                    stringResource(R.string.office_status_waiting),
                    Modifier.clip(RoundedCornerShape(50)).background(c.warnSoft).padding(horizontal = 9.dp, vertical = 4.dp),
                    style = AnztdroidType.Micro, color = c.warn,
                )
            }
        }
        if (running) {
            // Titik hidup: tanda pelaksanaan sedang berjalan, berdenyut pelan.
            val pulse by rememberInfiniteTransition(label = "office-live").animateFloat(
                initialValue = 0.35f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
                label = "office-live-pulse",
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(8.dp).background(c.ok.copy(alpha = pulse), CircleShape))
                Text(
                    stringResource(R.string.office_status_working),
                    style = AnztdroidType.Label, color = c.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val note = describe(state)
        if (note.isNotBlank()) Text(note, style = AnztdroidType.Body, color = c.ink2, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            AnztdroidButton(
                stringResource(R.string.office_work_open),
                { onOpenConversation(run.conversationId) },
                kind = ButtonKind.Tonal, size = ButtonSize.Medium,
            )
        }
    }
}

/** Kartu pekerjaan hasil tombol Ajari anztdroid: pemicu ulang satu ketukan. */
@Composable
private fun TaughtCard(skill: PersonalSkill, onRun: (PersonalSkill) -> Unit) {
    val c = AnztdroidTheme.colors
    val (display, description) = remember(skill.markdown) {
        val meta = FrontMatter.parse(skill.markdown).first
        val shown = (meta["display"] as? String)?.takeIf { it.isNotBlank() } ?: skill.name
        val described = (meta["description"] as? String)?.takeIf { it.isNotBlank() } ?: ""
        shown to described
    }
    Column(
        Modifier.fillMaxWidth().clip(AnztdroidShapes.Card).background(c.fill).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            display, Modifier.fillMaxWidth(),
            style = AnztdroidType.BodyStrong, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (description.isNotBlank()) {
            Text(description, style = AnztdroidType.Body, color = c.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            AnztdroidButton(
                stringResource(R.string.office_taught_run),
                { onRun(skill) },
                kind = ButtonKind.Primary, size = ButtonSize.Medium,
                modifier = Modifier.testTag("office-taught-run"),
            )
        }
    }
}

@Composable
private fun TaughtEmpty() {
    val c = AnztdroidTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(AnztdroidShapes.Card).background(c.fill).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.office_taught_empty), style = AnztdroidType.Body, color = c.ink)
    }
}

@Composable
private fun describe(state: TaskState): String = when (state) {
    is TaskState.Running -> state.narration?.takeIf { it.isNotBlank() } ?: state.note
    is TaskState.Held -> state.reason.why.ifBlank { state.reason.code }
    is TaskState.WaitingTakeover -> state.message
    is TaskState.WaitingConfirmation -> stringResource(R.string.office_work_waiting_note)
    is TaskState.WaitingInput -> state.prompt
    is TaskState.Succeeded -> state.answer
    is TaskState.Failed -> state.reason
    else -> ""
}
