package com.anztdree.anztdroid.office.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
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
import com.anztdree.anztdroid.core.learn.memory.MemoryStore
import com.anztdree.anztdroid.memory.MemoryRuntime
import com.anztdree.anztdroid.office.HabitBook
import com.anztdree.anztdroid.office.OfficeScene
import com.anztdree.anztdroid.office.OfficeSlots
import com.anztdree.anztdroid.office.OfficeStyle
import com.anztdree.anztdroid.office.OfficeStyleStore
import com.anztdree.anztdroid.settings.rememberChatIdentity
import com.anztdree.anztdroid.task.TaskRun
import com.anztdree.anztdroid.ui.components.AnztdroidButton
import com.anztdree.anztdroid.ui.components.ButtonKind
import com.anztdree.anztdroid.ui.components.ButtonSize
import com.anztdree.anztdroid.ui.components.IdentityAvatar
import com.anztdree.anztdroid.ui.components.PlainListTheme
import com.anztdree.anztdroid.ui.components.TopBar
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidShapes
import com.anztdree.anztdroid.ui.theme.AnztdroidSize
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import com.anztdree.anztdroid.ui.theme.liveBackdrop
import com.anztdree.anztdroid.voice.SpeechEngineSpec
import com.anztdree.anztdroid.voice.SpeechEvent
import com.anztdree.anztdroid.voice.SpeechFailure
import com.anztdree.anztdroid.voice.SpeechSession
import com.anztdree.anztdroid.voice.VoiceInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Kondisi kerja asisten yang tercermin di adegan kantor. */
private enum class OfficeMood { Working, Waiting, Idle }

private fun waitingOnYou(s: TaskState): Boolean =
    s is TaskState.Held || s is TaskState.WaitingTakeover || s is TaskState.WaitingConfirmation || s is TaskState.WaitingInput

/**
 * Layar Kantor: ruang kerja asisten yang terlihat hidup (adesan 3D bergaya gim),
 * menampilkan apa yang sedang dia kerjakan saat ini, pekerjaan yang pernah diajari
 * (hasil tombol Ajari anztdroid) lengkap dengan pemicu untuk mengulangnya, dan tempat
 * menghafal kebiasaan pemilik (ketik manual atau rekam suara — langsung masuk memori asisten).
 */
@Composable
fun OfficeScreen(
    runs: StateFlow<List<TaskRun>>,
    voice: VoiceInput,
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
                    SceneCard(style, runList, identity.assistantDisplayName, identity.assistantAvatar, identity.assistantAvatarFile)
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
                item("habit-header") {
                    Column(Modifier.padding(top = 6.dp)) {
                        SectionHeader(stringResource(R.string.office_section_habit))
                        Text(
                            stringResource(R.string.office_habit_hint),
                            Modifier.padding(horizontal = 2.dp, vertical = 3.dp),
                            style = AnztdroidType.Hint, color = AnztdroidTheme.colors.ink3,
                        )
                    }
                }
                item("habit-panel") { HabitPanel(memory, voice) }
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
private fun SceneCard(style: OfficeStyle, runList: List<TaskRun>, name: String, avatarPreset: String, avatarFile: String?) {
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
    BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(1.6f).clip(AnztdroidShapes.Card).testTag("office-scene"),
    ) {
        OfficeScene(style, mood == OfficeMood.Working, mood == OfficeMood.Waiting, AnztdroidTheme.reduceMotion, Modifier.fillMaxSize())
        // Foto asisten terpasang di bingkai dinding (posisi sama dengan bingkai yang digambar adegan)
        val frameSize = maxWidth * OfficeSlots.AVATAR_SIZE_FRACTION
        IdentityAvatar(
            avatarPreset, avatarFile, name, frameSize,
            Modifier.offset(x = maxWidth * OfficeSlots.AVATAR_LEFT, y = maxHeight * OfficeSlots.AVATAR_TOP),
        )
        // Papan nama + status kerja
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
            if (state is TaskState.Running) {
                (state as TaskState.Running).let { running ->
                    Text(
                        stringResource(R.string.office_work_step, running.step),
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

@Composable
private fun HabitPanel(memory: MemoryRuntime, voice: VoiceInput) {
    val context = LocalContext.current
    val c = AnztdroidTheme.colors
    val scope = rememberCoroutineScope()
    val store by produceState<MemoryStore?>(null, memory) {
        value = withContext(Dispatchers.IO) { runCatching { memory.store() }.getOrNull() }
    }
    val habits = store?.let { s -> remember(s) { HabitBook.items(s) }.collectAsState(emptyList()) }?.value ?: emptyList()

    var input by remember { mutableStateOf("") }
    var session by remember { mutableStateOf<SpeechSession?>(null) }
    var partial by remember { mutableStateOf("") }
    var voiceHint by remember { mutableStateOf<String?>(null) }
    var pendingStart by remember { mutableStateOf(false) }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun friendly(code: String?): String = when (code) {
        "memory_full" -> "memori penuh"
        "unavailable" -> "memori belum siap"
        null, "" -> context.getString(R.string.office_mic_failed)
        else -> code
    }

    val addHabit: (String) -> Unit = { raw ->
        val s = store
        val text = raw.trim()
        if (text.isEmpty()) toast(context.getString(R.string.office_habit_empty_input))
        else if (s == null) toast(context.getString(R.string.office_habit_rejected, "memori belum siap"))
        else scope.launch {
            HabitBook.add(s, text).fold(
                onSuccess = {
                    input = ""
                    partial = ""
                    toast(context.getString(R.string.office_habit_added))
                },
                onFailure = { toast(context.getString(R.string.office_habit_rejected, friendly(it.message))) },
            )
        }
    }

    val startVoice: () -> Unit = {
        voiceHint = null
        partial = ""
        session = voice.start()
    }
    val micRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && pendingStart) startVoice()
        if (!granted) voiceHint = context.getString(R.string.office_mic_need_permission)
        pendingStart = false
    }
    fun toggleVoice() {
        val current = session
        if (current != null) {
            current.cancel()
            current.release()
            session = null
            partial = ""
            return
        }
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) startVoice() else {
            pendingStart = true
            micRequest.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(session) {
        val s = session ?: return@LaunchedEffect
        s.events.collect { event ->
            when (event) {
                is SpeechEvent.Partial -> partial = listOf(event.stable, event.tail).filter { it.isNotBlank() }.joinToString(" ")
                is SpeechEvent.Final -> {
                    val text = event.text
                    s.release()
                    session = null
                    partial = ""
                    if (text.isNotBlank()) addHabit(text)
                }
                is SpeechEvent.Failed -> {
                    s.release()
                    session = null
                    partial = ""
                    voiceHint = when (event.why) {
                        SpeechFailure.NoPermission -> context.getString(R.string.office_mic_need_permission)
                        SpeechFailure.Busy -> context.getString(R.string.office_mic_busy)
                        is SpeechFailure.Unavailable ->
                            if (event.why.why == SpeechEngineSpec.Why.Off) context.getString(R.string.office_mic_off)
                            else context.getString(R.string.office_mic_unavailable)
                        else -> context.getString(R.string.office_mic_failed)
                    }
                }
                else -> Unit
            }
        }
    }
    DisposableEffect(Unit) { onDispose { session?.release() } }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Baris input: ketik manual / tombol rekam
        Row(
            Modifier.fillMaxWidth().clip(AnztdroidShapes.Chip).background(c.fill).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicTextField(
                value = input, onValueChange = { input = it },
                Modifier.weight(1f).testTag("office-habit-input"),
                textStyle = AnztdroidType.Body.copy(color = c.ink),
                cursorBrush = SolidColor(c.accent),
                maxLines = 3,
                decorationBox = { inner ->
                    Box(Modifier.padding(vertical = 10.dp)) {
                        if (input.isEmpty()) {
                            Text(
                                stringResource(R.string.office_habit_field_hint),
                                style = AnztdroidType.Body, color = c.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(if (input.isNotEmpty()) c.accent else c.neutralSoft)
                    .clickable(enabled = input.isNotBlank(), role = Role.Button) { addHabit(input) }
                    .testTag("office-habit-add"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AnztdroidIcons.Plus, stringResource(R.string.office_habit_add), Modifier.size(18.dp),
                    tint = if (input.isNotEmpty()) c.onAccent else c.ink3)
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(if (session != null) c.bad else c.neutralSoft)
                    .clickable(role = Role.Button) { toggleVoice() }
                    .testTag("office-habit-mic"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AnztdroidIcons.Mic, stringResource(R.string.office_habit_record), Modifier.size(18.dp),
                    tint = if (session != null) c.onAccent else c.ink)
            }
        }

        if (session != null) {
            val pulse by rememberInfiniteTransition(label = "office-mic").animateFloat(
                initialValue = 0.35f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
                label = "office-mic-pulse",
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(9.dp).background(c.bad.copy(alpha = pulse), CircleShape))
                Text(stringResource(R.string.office_habit_recording), style = AnztdroidType.Label, color = c.ink)
            }
            if (partial.isNotBlank()) {
                Text(partial, Modifier.clip(AnztdroidShapes.Card).background(c.fill).padding(10.dp), style = AnztdroidType.Body, color = c.ink2)
            }
        }
        voiceHint?.let { Text(it, style = AnztdroidType.Hint, color = c.warn) }

        if (habits.isEmpty()) {
            Text(stringResource(R.string.office_habit_empty), style = AnztdroidType.Hint, color = c.ink3)
        } else {
            store?.let { s -> habits.forEach { item -> HabitRow(item) { id -> scope.launch { HabitBook.forget(s, id) } } } }
        }
    }
}

@Composable
private fun HabitRow(item: com.anztdree.anztdroid.core.learn.memory.MemoryItem, onForget: (String) -> Unit) {
    val c = AnztdroidTheme.colors
    val date = remember(item.createdAt) {
        SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()).format(Date(item.createdAt))
    }
    Row(
        Modifier.fillMaxWidth().clip(AnztdroidShapes.Card).background(c.fill).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.content, style = AnztdroidType.Body, color = c.ink)
            Text(date, style = AnztdroidType.Micro, color = c.ink3)
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(c.badSoft)
                .clickable(role = Role.Button) { onForget(item.id) }
                .testTag("office-habit-forget"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AnztdroidIcons.Trash, stringResource(R.string.office_habit_delete), Modifier.size(16.dp), tint = c.bad)
        }
    }
}
