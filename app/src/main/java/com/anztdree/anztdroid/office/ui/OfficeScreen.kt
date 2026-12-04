package com.anztdree.anztdroid.office.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.anztdree.anztdroid.task.TaskRun
import com.anztdree.anztdroid.ui.components.PlainListTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidSize
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

private fun waitingOnYou(s: TaskState): Boolean =
    s is TaskState.Held || s is TaskState.WaitingTakeover || s is TaskState.WaitingConfirmation || s is TaskState.WaitingInput

/**
 * Layar Kantor: adegan 3D memenuhi SELURUH LAYAR (full page, dari tepi ke tepi —
 * bukan kartu kecil), dengan kaca UI minimal di atasnya. Semua pekerjaan yang
 * muncul di obrolan terlihat sebagai chip kecil di dock bawah, dan pekerjaan yang
 * diajari lewat tombol Ajari anztdroid punya pemicu satu ketukan untuk mengulangnya.
 *
 * PENTING untuk bug layar hitam (P84): adegan 3D memakai TextureView — digambar DI
 * DALAM jendela seperti komponen biasa, sehingga tidak mungkin tersembunyi di balik
 * latar solid manapun. Adegan menjadi lapisan paling dasar mengisi seluruh layar;
 * semua UI di atasnya hanya kaca semi-transparan kecil. Akar masalah sebelumnya
 * (kamera menembus kotak plafon + SurfaceView tertutup latar) dibereskan di
 * OfficeScene3D (plafon dikeluarkan dari adegan, pitch kamera dinaikkan, skybox
 * selalu ada — layar tidak pernah hitam).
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
    var showSheet by remember { mutableStateOf(false) }

    PlainListTheme {
        Box(Modifier.fillMaxSize().testTag("office-screen")) {
            // Adegan 3D: SATU lapisan penuh seluruh layar. Tidak ada latar/klip/gulir
            // di sekitarnya — inilah perbaikan tampilan hitam dan tampilan kecil.
            OfficeScene3D(
                style,
                mood == OfficeMood.Working,
                mood == OfficeMood.Waiting,
                AnztdroidTheme.reduceMotion,
                Modifier.fillMaxSize().testTag("office-scene"),
            )

            // Kaca atas: kembali, status kerja, kustomisasi — tanpa judul/paragraf.
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIcon(AnztdroidIcons.Back, stringResource(R.string.back), onBack, Modifier.testTag("office-back"))
                StatusChip(mood)
                Spacer(Modifier.weight(1f))
                GlassIcon(
                    AnztdroidIcons.Spark, stringResource(R.string.office_customize),
                    { showSheet = true }, Modifier.testTag("office-customize"),
                )
            }

            // Dock bawah: cerminan pekerjaan dari obrolan + pekerjaan diajari —
            // chip kecil satu baris yang bisa digulir samping; hilang saat kosong.
            if (runList.isNotEmpty() || taught.isNotEmpty()) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .navigationBarsPadding().padding(horizontal = 14.dp).padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (runList.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            runList.forEach { run -> WorkChip(run, onOpenConversation) }
                        }
                    }
                    if (taught.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            taught.forEach { skill -> TaughtChip(skill, onRunSkill) }
                        }
                    }
                }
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

/** Lingkaran kaca untuk tombol ikon di atas adegan 3D. */
@Composable
private fun GlassIcon(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = AnztdroidTheme.colors
    Box(
        modifier.size(AnztdroidSize.IconButton).clip(CircleShape).background(c.glass)
            .border(0.5.dp, c.glassEdge, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(AnztdroidSize.Icon), tint = c.ink)
    }
}

/** Kapsul status kerja satu baris: titik warna + label pendek. */
@Composable
private fun StatusChip(mood: OfficeMood) {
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
        Modifier.clip(RoundedCornerShape(50)).background(c.glass)
            .border(0.5.dp, c.glassEdge, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(7.dp).background(dot, CircleShape))
        Text(label, style = AnztdroidType.Label, color = c.ink, maxLines = 1)
    }
}

/** Chip pekerjaan dari obrolan: satu baris, ketuk untuk membuka percakapannya. */
@Composable
private fun WorkChip(run: TaskRun, onOpen: (String) -> Unit) {
    val c = AnztdroidTheme.colors
    val state by run.state.collectAsState()
    val running = state is TaskState.Running
    val waiting = waitingOnYou(state)
    // Titik hidup berdenyut pelan saat pelaksanaan berjalan.
    val pulse by rememberInfiniteTransition(label = "office-live").animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
        label = "office-live-pulse",
    )
    val dot = when {
        running -> c.ok.copy(alpha = pulse)
        waiting -> c.warnSolid
        else -> c.ink3
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(c.glass)
            .border(0.5.dp, c.glassEdge, RoundedCornerShape(50))
            .clickable(role = Role.Button) { onOpen(run.conversationId) }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(7.dp).background(dot, CircleShape))
        Text(
            run.goal, style = AnztdroidType.Label, color = c.ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp),
        )
        if (running) {
            (state as TaskState.Running).let { r ->
                Text(
                    stringResource(R.string.office_work_step, r.step),
                    style = AnztdroidType.Micro, color = c.ink2, maxLines = 1,
                )
            }
        }
    }
}

/** Chip pekerjaan diajari: pemicu ulang satu ketukan (Jalankan). */
@Composable
private fun TaughtChip(skill: PersonalSkill, onRun: (PersonalSkill) -> Unit) {
    val c = AnztdroidTheme.colors
    val display = remember(skill.markdown) {
        val meta = FrontMatter.parse(skill.markdown).first
        (meta["display"] as? String)?.takeIf { it.isNotBlank() } ?: skill.name
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(c.glass)
            .border(0.5.dp, c.glassEdge, RoundedCornerShape(50))
            .clickable(role = Role.Button) { onRun(skill) }
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag("office-taught-run"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(AnztdroidIcons.Play, null, Modifier.size(13.dp), tint = c.accent)
        Text(
            display, style = AnztdroidType.Label, color = c.ink,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp),
        )
    }
}
