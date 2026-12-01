package com.anztdree.anztdroid.core.learn.teach

import com.anztdree.anztdroid.core.learn.knowledge.FrontMatter
import com.anztdree.anztdroid.core.learn.memory.SensitiveFilter
import com.anztdree.anztdroid.core.model.Author
import com.anztdree.anztdroid.core.model.ChatModel
import com.anztdree.anztdroid.core.model.Message
import com.anztdree.anztdroid.core.model.Part
import com.anztdree.anztdroid.core.model.Role
import com.anztdree.anztdroid.core.prompt.Prompts
import com.anztdree.anztdroid.core.learn.skills.PersonalSkill
import com.anztdree.anztdroid.core.learn.skills.PersonalSkills
import com.anztdree.anztdroid.core.learn.skills.SkillDrafter
import com.anztdree.anztdroid.core.learn.skills.SkillSections
import com.anztdree.anztdroid.core.learn.skills.SkillStatus
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 */
@Serializable
enum class TeachPhase {
    Idle, Ready, Recording, Paused, Reviewing, Drafting, Interrupted, Saved;

    fun blocksTasks(): Boolean = this == Recording || this == Paused

    fun collects(): Boolean = this == Recording
}

enum class TeachEventKind { Click, LongClick, Text, Scroll, Window }

@Serializable
enum class TeachKind { Click, LongClick, Type, Scroll, Window }

/**
 */
data class TeachObservation(
    val atMs: Long,
    val kind: TeachEventKind,
    val packageName: String?,
    val className: String?,
    val title: String?,
    val text: String?,
    val description: String?,
    val viewId: String?,
    val password: Boolean,
    val displayId: Int,
)

@Serializable
data class TeachStep(
    val id: Int,
    val atMs: Long,
    val packageName: String?,
    val window: String?,
    val kind: TeachKind,
    val nodeName: String?,
    val viewId: String?,
    val insufficient: Boolean,
    val sensitiveOmitted: Boolean,
    val needsClarification: Boolean,
    val correction: String? = null,
    val explanation: String? = null,
)

@Serializable
data class TeachSession(
    val id: String,
    val goal: String,
    val phase: TeachPhase,
    val steps: List<TeachStep> = emptyList(),
    val truncated: Boolean = false,
    val draftId: String? = null,
    val updatedAt: Long = 0L,
    val acceptedName: String? = null,
    val byModel: Boolean? = null,
) {
    fun step(id: Int): TeachStep? = steps.find { it.id == id }
}

const val TEACH_MAIN_DISPLAY = 0

private const val MAX_STEPS = 24
private const val CLICK_DEDUP_MS = 400L
private const val SCROLL_MERGE_MS = 1_000L
private const val TYPE_MERGE_MS = 2_000L
private const val WINDOW_MERGE_MS = 800L
private val GENERIC_CLASS = setOf(
    "FrameLayout", "LinearLayout", "RelativeLayout", "View", "ViewGroup", "DecorView", "PopupDecorView",
)

fun teachGoalAccepted(goal: String): Boolean {
    val t = goal.trim()
    return t.isNotEmpty() && t.length <= 200 && SensitiveFilter.hit(t) == null
}

object TeachTrace {
    /**
     */
    fun reduce(session: TeachSession, event: TeachObservation, ownPackage: String): TeachSession {
        if (!session.phase.collects()) return session
        if (event.displayId != TEACH_MAIN_DISPLAY) return session
        val pkg = event.packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return session
        if (pkg == ownPackage) return session
        val safe = if (event.password) {
            event.copy(className = null, title = null, text = null, description = null, viewId = null)
        } else event
        val built = build(session, safe, pkg) ?: return session
        val last = session.steps.lastOrNull()
        if (last != null && merge(last, built, event.atMs)) {
            val merged = last.copy(
                atMs = event.atMs,
                nodeName = last.nodeName ?: built.nodeName,
                viewId = last.viewId ?: built.viewId,
                window = last.window ?: built.window,
                sensitiveOmitted = last.sensitiveOmitted || built.sensitiveOmitted,
                insufficient = if (last.nodeName == null && last.viewId == null) built.insufficient else last.insufficient,
                needsClarification = if (last.nodeName == null && last.viewId == null) built.needsClarification else last.needsClarification,
            )
            return session.copy(steps = session.steps.dropLast(1) + merged, updatedAt = event.atMs)
        }
        if (session.steps.size >= MAX_STEPS) return session.copy(truncated = true, updatedAt = event.atMs)
        return session.copy(steps = session.steps + built, updatedAt = event.atMs)
    }

    fun remove(session: TeachSession, id: Int): TeachSession =
        session.copy(steps = session.steps.filterNot { it.id == id })

    fun redactStored(session: TeachSession): TeachSession = session.copy(steps = session.steps.map { step ->
        if (!step.sensitiveOmitted) step else {
            val insufficient = step.kind != TeachKind.Scroll
            step.copy(window = null, nodeName = null, viewId = null,
                insufficient = insufficient, needsClarification = insufficient)
        }
    })

    fun annotate(session: TeachSession, id: Int, correction: String?, explanation: String?): TeachEdit {
        val step = session.step(id) ?: return TeachEdit.Missing
        val nextCorrection = cleanNote(correction)
        val nextExplanation = cleanNote(explanation)
        if (nextCorrection is Note.Secret || nextExplanation is Note.Secret) return TeachEdit.Secret
        val updated = step.copy(
            correction = (nextCorrection as? Note.Ok)?.text,
            explanation = (nextExplanation as? Note.Ok)?.text,
        )
        return TeachEdit.Ok(session.copy(steps = session.steps.map { if (it.id == id) updated else it }))
    }

    private fun build(session: TeachSession, event: TeachObservation, pkg: String): TeachStep? {
        val kind = when (event.kind) {
            TeachEventKind.Click -> TeachKind.Click
            TeachEventKind.LongClick -> TeachKind.LongClick
            TeachEventKind.Text -> TeachKind.Type
            TeachEventKind.Scroll -> TeachKind.Scroll
            TeachEventKind.Window -> TeachKind.Window
        }
        val typedSecret = event.text?.takeIf {
            kind == TeachKind.Type && SensitiveFilter.hit(it) != null
        }
        val window = keep(event.title, typedSecret) ?: keep(specificClass(event.className), typedSecret)
        val name = when (kind) {
            TeachKind.Type -> keep(event.description, typedSecret ?: event.text)
            TeachKind.Window -> null
            else -> keep(event.description, typedSecret) ?: keep(event.text, typedSecret)
        }
        val scrub = if (kind == TeachKind.Type) typedSecret ?: event.text else typedSecret
        val viewId = keep(event.viewId?.substringAfterLast('/'), scrub)
        val sensitive = event.password || typedSecret != null ||
            (event.text != null && kind != TeachKind.Type && SensitiveFilter.hit(event.text) != null && name == null)
        val insufficient = when (kind) {
            TeachKind.Click, TeachKind.LongClick, TeachKind.Type -> name == null && viewId == null
            TeachKind.Window -> window == null
            TeachKind.Scroll -> false
        }
        val clarify = insufficient
        return TeachStep(
            id = (session.steps.maxOfOrNull { it.id } ?: 0) + 1,
            atMs = event.atMs,
            packageName = pkg,
            window = window,
            kind = kind,
            nodeName = name,
            viewId = viewId,
            insufficient = insufficient,
            sensitiveOmitted = sensitive,
            needsClarification = clarify,
        )
    }

    private fun merge(last: TeachStep, next: TeachStep, atMs: Long): Boolean {
        if (last.kind != next.kind || last.packageName != next.packageName) return false
        val gap = atMs - last.atMs
        return when (last.kind) {
            TeachKind.Scroll -> gap in 0..SCROLL_MERGE_MS && last.window == next.window
            TeachKind.Type -> gap in 0..TYPE_MERGE_MS && sameField(last, next)
            TeachKind.Click, TeachKind.LongClick -> gap in 0..CLICK_DEDUP_MS && sameField(last, next)
            TeachKind.Window -> gap in 0..WINDOW_MERGE_MS && last.window == next.window
        }
    }

    private fun sameField(a: TeachStep, b: TeachStep): Boolean =
        a.viewId == b.viewId && a.nodeName == b.nodeName
}

sealed interface TeachEdit {
    data class Ok(val session: TeachSession) : TeachEdit
    data object Secret : TeachEdit
    data object Missing : TeachEdit
}

private sealed interface Note {
    data class Ok(val text: String?) : Note
    data object Secret : Note
}

private fun cleanNote(raw: String?): Note {
    val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return Note.Ok(null)
    if (SensitiveFilter.hit(t) != null) return Note.Secret
    return Note.Ok(t.take(200))
}

private fun keep(value: String?, secret: String?): String? {
    val v = value?.trim()?.replace('\n', ' ')?.take(80)?.takeIf { it.isNotEmpty() } ?: return null
    if (secret != null && secret.length >= 4 && secret in v) return null
    if (SensitiveFilter.hit(v) != null) return null
    return v
}

private fun specificClass(className: String?): String? {
    val simple = className?.substringAfterLast('.')?.takeIf { it.isNotEmpty() } ?: return null
    if (simple in GENERIC_CLASS) return null
    return simple
}

fun teachLine(step: TeachStep): String {
    val where = listOfNotNull(step.window, step.packageName).joinToString(" · ").ifBlank { "layar tidak dikenal" }
    val target = step.nodeName ?: step.viewId
    val observed = when (step.kind) {
        TeachKind.Click -> if (target != null) "menekan 「$target」" else "menekan tanpa node layar yang dapat diandalkan"
        TeachKind.LongClick -> if (target != null) "menekan lama 「$target」" else "menekan lama tanpa node layar yang dapat diandalkan"
        TeachKind.Type -> when {
            step.sensitiveOmitted -> "mengetik di kolom input terlindungi (tidak disimpan)"
            target != null -> "mengetik di 「$target」 (teks tidak disimpan)"
            else -> "mengetik di kolom tanpa nama (teks tidak disimpan)"
        }
        TeachKind.Scroll -> "menggulir"
        TeachKind.Window -> if (step.window != null) "berpindah ke 「${step.window}」" else "berpindah layar tanpa info jendela yang dapat diandalkan"
    }
    val place = if (step.kind == TeachKind.Window) step.packageName.orEmpty() else where
    return buildString {
        append("[Teramati] ").append(observed)
        if (place.isNotBlank() && step.kind != TeachKind.Window) append(" (").append(place).append(")")
        if (step.kind == TeachKind.Window && place.isNotBlank()) append(" (").append(place).append(")")
        if (step.insufficient) append(". Info kurang, tidak bisa ditulis sebagai operasi koordinat")
        step.correction?.let { append(". [Diubah menjadi] ").append(it) }
        step.explanation?.let { append(". [Penjelasan pengguna] ").append(it) }
    }
}

object TeachSkill {
    const val SOURCE = "demonstrated"
    const val PREFIX = "teach:"
    const val NOT_TRIAL_RUN = "anztdroid belum pernah mencoba jalankan langkah-langkah ini dengan sukses."
    const val NOT_ABSENT = "Entri yang tidak dipakai dalam demo ini tidak bisa dianggap tidak ada."
    const val STOP_IF_UNMATCHED =
        "Kalau layar saat ini tidak terlihat cocok dengan entri atau prasyarat yang tertulis di atas, " +
            "berhenti memakai keterampilan ini dan gunakan cara biasa: menelusuri atau menanyakan pengguna."
    const val USE_NOTE =
        "[Demonstrated, not trial-run. anztdroid has not successfully replayed this. " +
            "Apply it only when the current screen matches the entrance and preconditions written below. " +
            "If they do not match, stop using this skill and explore or ask. " +
            "An entrance that was not used in the demonstration is not evidence that it does not exist.]"
    const val INDEX_NOTE = "[demonstrated, not trial-run; stop if the screen does not match] "

    fun sessionId(learnedFrom: String?): String? =
        learnedFrom?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.takeIf { ID.matches(it) }

    fun isDemonstrated(skill: PersonalSkill): Boolean {
        if (skill.source == SOURCE) return true
        return FrontMatter.parse(skill.markdown).first["source"] == SOURCE
    }

    fun retiresTrace(skill: PersonalSkill, traceId: String): Boolean =
        isDemonstrated(skill) && sessionId(skill.learnedFrom) == traceId

    val ID = Regex("[a-f0-9]{32}")
}

/**
 */
object TeachWatch {
    fun allowsCollecting(controlVisible: Boolean): Boolean = controlVisible

    fun afterControlLost(phase: TeachPhase): TeachPhase = when (phase) {
        TeachPhase.Recording, TeachPhase.Paused -> TeachPhase.Interrupted
        else -> phase
    }
}

object TeachDraft {
    data class Result(val skill: PersonalSkill, val byModel: Boolean)

    fun request(session: TeachSession, route: TeachRoute): String = buildString {
        appendLine("Tujuan:${plain(session.goal)}")
        appendLine("Berikut rute hasil pemotongan dari satu demo manual yang sama. Tindakan yang hanya ada karena manusia yang melakukan (kembali ke desktop, mencari ikon, membuka browser) sudah dilewati.")
        route.apps.forEach { app ->
            appendLine("App: ${app.label} (${app.packageName})${if (app.browser) ", browser bawaan ponsel ini" else ""}")
        }
        if (route.folded.isNotEmpty()) appendLine("Sudah dilewati karena anztdroid punya kemampuan langsung:${route.folded.joinToString("; ")}")
        appendLine("Aturan penyusunan:")
        appendLine("- Kembali ke desktop, mencari ikon, membuka App hanyalah gerakan manusia: anztdroid langsung membuka App, jangan tulis desktop dan ikon.")
        appendLine("- Membuka browser, menyentuh bilah alamat, mengetik, menekan cari: tulis sebagai 「buka langsung <tautan>」 atau 「cari di <situs>」; tautan dan kata kunci diberikan saat permintaan pemakaian, tidak tersimpan dalam demo.")
        appendLine("- Menyentuh kolom input, mengetik, mengirim: gabung jadi satu langkah 「ketik <isi> dan kirim」.")
        appendLine("- Tulis hanya entri, tombol, opsi, penentu keberhasilan, dan kondisi berhenti yang benar-benar menentukan hasil; menunggu, menggulir berulang, kembali tanpa makna tidak perlu ditulis.")
        appendLine("Teks yang diketik tidak disimpan. Jangan mengarang koordinat, sandi, kode verifikasi, atau isi pembayaran.")
        appendLine("Setiap langkah berasal dari demo yang sama. Sumbernya hanya tiga: teramati, diubah oleh pengguna, penjelasan pengguna. Entri yang tidak disebut tidak boleh disimpulkan sebagai tidak ada.")
        if (session.truncated) appendLine("Langkahnya banyak, hanya ${session.steps.size} langkah pertama yang disimpan.")
        route.steps.forEachIndexed { i, step -> appendLine("${i + 1}. ${step.text}") }
        if (session.steps.none { it.needsClarification }) appendLine("Tidak ada langkah yang butuh penjelasan tambahan dari pengguna.")
    }

    fun assemble(session: TeachSession, route: TeachRoute, name: String): String {
        val apps = route.apps.map { it.packageName }.distinct().take(8).joinToString(", ") { "\"$it\"" }
        val explained = session.steps.mapNotNull { it.explanation }
        val body = buildString {
            appendLine("## ${SkillSections.MASUK.title}")
            appendLine("Berlaku untuk:${plain(session.goal)}")
            val first = route.apps.firstOrNull()
            if (first != null) appendLine("anztdroid langsung membuka ${first.label} (${first.packageName}). Jadikan hanya layar yang benar-benar muncul dalam demo ini sebagai prasyarat.")
            else appendLine("Demo ini tidak meninggalkan entri App yang bisa dipakai. Jadikan hanya layar yang benar-benar muncul sebagai prasyarat.")
            explained.forEach { appendLine("[Penjelasan pengguna] $it") }
            appendLine("Sumber hanya tiga macam: teramati, penjelasan pengguna, dan yang ditandai sebagai perkiraan. Dokumen ini disusun perangkat dari rute demo, tanpa perkiraan tambahan.")
            appendLine("## ${SkillSections.LANGKAH.title}")
            if (route.steps.isEmpty()) appendLine("(tidak ada langkah yang terlihat)")
            route.steps.forEachIndexed { i, step -> appendLine("${i + 1}. ${step.text}") }
            appendLine("Ini petunjuk entri dan strategi operasi, bukan makro koordinat.")
            appendLine(TeachSkill.NOT_ABSENT)
            appendLine("## ${SkillSections.RAWAN.title}")
            val thin = session.steps.filter { it.insufficient }
            if (thin.isEmpty()) appendLine("Semua langkah yang tersimpan punya nama node layar atau jendela.")
            else appendLine("Ada ${thin.size} langkah dengan info kurang, tidak bisa ditulis ulang sebagai ketukan pada koordinat.")
            if (session.truncated) appendLine("Langkah setelah ini tidak tersimpan satu per satu.")
            appendLine(TeachSkill.NOT_ABSENT)
            appendLine("## ${SkillSections.BUKTI.title}")
            val last = session.steps.lastOrNull()
            if (last != null) appendLine("[Teramati] Demo berhenti di ${last.packageName.orEmpty()} ${last.window.orEmpty()}.")
            appendLine(TeachSkill.NOT_TRIAL_RUN)
            appendLine("## ${SkillSections.BERHENTI.title}")
            appendLine(TeachSkill.STOP_IF_UNMATCHED)
            appendLine("Berhenti dan serahkan ke pengguna saat menyangkut pembayaran, pengiriman pesan, atau pemesanan.")
        }
        val md = buildString {
            appendLine("---")
            appendLine("name: $name")
            appendLine("display: ${yaml(session.goal.ifBlank { "demo" }.take(24))}")
            appendLine("description: ${yaml(session.goal.ifBlank { "Masuk dan cara kerja dari satu demo manual" }.take(80))}")
            appendLine("apps: [$apps]")
            appendLine("aliases: []")
            appendLine("source: ${TeachSkill.SOURCE}")
            appendLine("learned_from: ${TeachSkill.PREFIX}${session.id}")
            appendLine("---")
            append(body.trim())
        }
        return ensureCaveats(md)
    }

    fun ensureCaveats(md: String): String {
        val cleaned = md.replace("\r\n", "\n").lines()
            .filter { it.trim() !in SkillSections.LEGACY_CAVEAT_LINES }
            .joinToString("\n")
        var text = cleaned
        if (TeachSkill.NOT_ABSENT !in text) text = insertBeforeSection(text, SkillSections.BUKTI, TeachSkill.NOT_ABSENT)
        if (TeachSkill.NOT_TRIAL_RUN !in text) text = insertBeforeSection(text, SkillSections.BERHENTI, TeachSkill.NOT_TRIAL_RUN)
        if (TeachSkill.STOP_IF_UNMATCHED !in text) text = text.trimEnd() + "\n" + TeachSkill.STOP_IF_UNMATCHED
        return text
    }

    fun acceptsModel(md: String): Boolean {
        val claimMarkers = listOf("试跑成功", "berhasil dijalankan", "berhasil diuji", "sudah berhasil")
        if (claimMarkers.any { it in md } && TeachSkill.NOT_TRIAL_RUN !in md) return false
        if (SensitiveFilter.hit(md) != null) return false
        return true
    }

    /**
     */
    suspend fun draft(
        session: TeachSession,
        route: TeachRoute,
        model: ChatModel?,
        toolNames: Set<String>,
        scriptTool: String?,
        runnableScripts: Set<String>,
        nameTaken: (String) -> Boolean,
        nowMs: Long,
    ): Result? {
        if (route.steps.none { it.kind != null } || !teachGoalAccepted(session.goal)) return null
        val fromModel = model?.let { ask(it, session, route) }?.let { raw ->
            val body = PersonalSkills.withoutField(SkillDrafter.stripFence(raw), "updates")
            if (!acceptsModel(body)) return@let null
            val caveated = ensureCaveats(body)
            caveated.takeIf { SkillDrafter.validate(caveated, toolNames, scriptTool, runnableScripts) == null }
        }
        val base = fromModel ?: assemble(session, route, "placeholder")
        val useModel = fromModel != null && SkillDrafter.validate(base, toolNames, scriptTool, runnableScripts) == null
        val md0 = if (useModel) base else assemble(session, route, "placeholder")
        if (SkillDrafter.validate(md0, toolNames, scriptTool, runnableScripts) != null) return null
        val name = freshName(session.id, nameTaken)
        val md = PersonalSkills.withField(
            PersonalSkills.withField(PersonalSkills.withName(md0, name), "source", TeachSkill.SOURCE),
            "learned_from", TeachSkill.PREFIX + session.id,
        )
        if (SkillDrafter.validate(md, toolNames, scriptTool, runnableScripts) != null) return null
        return Result(
            skill = PersonalSkill(
                name = name,
                markdown = md,
                status = SkillStatus.pending,
                learnedFrom = TeachSkill.PREFIX + session.id,
                replacesDraftOf = null,
                createdAt = nowMs,
                outcomes = emptyList(),
                source = TeachSkill.SOURCE,
            ),
            byModel = useModel,
        )
    }

    private suspend fun ask(model: ChatModel, session: TeachSession, route: TeachRoute): String? = try {
        val reply = model.complete(
            Prompts.role("teach_skill"),
            listOf(Message(Role.User, listOf(Part.Text(request(session, route))), Author.anztdroid)),
            emptyList(),
        )
        reply.parts.filterIsInstance<Part.Text>().joinToString("") { it.text }.trim().takeIf { it.isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun freshName(id: String, taken: (String) -> Boolean): String {
        val stem = "demo-" + id.take(8)
        if (!taken(stem)) return stem
        var n = 2
        while (taken("$stem-$n") && n < 50) n++
        return "$stem-$n"
    }

    private fun insertBeforeSection(md: String, section: SkillSections.Section, line: String): String {
        val lines = md.replace("\r\n", "\n").split("\n").toMutableList()
        val at = lines.indexOfFirst {
            val t = it.trimStart()
            t.startsWith("##") && SkillSections.matches(t.trimStart('#').trim(), section)
        }
        if (at < 0) return md.trimEnd() + "\n" + line
        lines.add(at, line)
        return lines.joinToString("\n")
    }
}

private fun plain(s: String) = s.replace('`', '\'').replace(Regex("\\s+"), " ").trim()

private fun yaml(s: String) = "\"" + plain(s).replace("\\", "\\\\").replace("\"", "'") + "\""

object TeachCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun encode(session: TeachSession): String = json.encodeToString(TeachSession.serializer(), session)
    fun decode(text: String): TeachSession = json.decodeFromString(TeachSession.serializer(), text)
}

object TeachPublish {
    fun toPending(store: PersonalSkills, id: String, skill: PersonalSkill) {
        require(skill.status == SkillStatus.pending) { "demonstrated skill must stay pending" }
        require(TeachSkill.isDemonstrated(skill)) { "not a demonstrated skill" }
        require(TeachSkill.sessionId(skill.learnedFrom) != null) { "missing teach session" }
        store.putPending(id, skill.copy(status = SkillStatus.pending))
    }
}
