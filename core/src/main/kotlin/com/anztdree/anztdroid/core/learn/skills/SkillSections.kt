package com.anztdree.anztdroid.core.learn.skills

import com.anztdree.anztdroid.core.learn.teach.TeachSkill

/**
 * Single source of truth for the five sections of a personal skill document.
 *
 * Canonical titles are Indonesian (they are visible in the Skills reading UI),
 * while legacy aliases keep every document written by older versions valid:
 * older drafts and learned skills on the device carry Chinese headings, and the
 * validator must keep accepting them forever. [normalize] migrates such
 * documents to the canonical Indonesian titles so new writes always produce
 * Indonesian, without ever making old data unreadable.
 */
object SkillSections {
    data class Section(val id: String, val title: String, val legacy: List<String>)

    val MASUK = Section("entrance", "Masuk", listOf("入口"))
    val LANGKAH = Section("langkah", "Langkah", listOf("步骤"))
    val RAWAN = Section("rawan", "Tempat yang mudah salah", listOf("容易出错的地方"))
    val BUKTI = Section("bukti", "Tanda berhasil (bukti)", listOf("怎样算办成", "怎样算办成(核实证据)", "怎样算办成（核实证据）"))
    val BERHENTI = Section("berhenti", "Kapan berhenti dan serahkan ke pengguna", listOf("什么时候停下交给用户"))

    val ALL: List<Section> = listOf(MASUK, LANGKAH, RAWAN, BUKTI, BERHENTI)

    /** True when a markdown heading label (text after "## ") is this section, in any accepted language. */
    fun matches(label: String, section: Section): Boolean {
        val t = label.trim()
        if (t.isEmpty()) return false
        return t.startsWith(section.title) || section.legacy.any { t.startsWith(it) }
    }

    /** Sections not present as H2 headings in the document body. */
    fun missing(markdown: String): List<Section> {
        val labels = markdown.replace("\r\n", "\n").lines()
            .filter { it.trimStart().startsWith("##") }
            .map { it.trimStart().trimStart('#').trim() }
        return ALL.filter { s -> labels.none { matches(it, s) } }
    }

    private val LEGACY_CAVEATS: List<Pair<String, String>> = listOf(
        "anztdroid 还没有试跑成功。" to TeachSkill.NOT_TRIAL_RUN,
        "这次示范没走到的入口，不能据此认为那个入口不存在。" to TeachSkill.NOT_ABSENT,
        "当前界面看不出上面写的入口或前置条件时，停止套用这份技能，改用平常的查看和询问。" to TeachSkill.STOP_IF_UNMATCHED,
    )

    /**
     * Rewrite legacy Chinese section headings to the canonical Indonesian titles
     * and replace legacy Chinese caveat lines with their Indonesian wording.
     * Idempotent: a canonical document comes back unchanged.
     */
    fun normalize(markdown: String): String {
        var text = markdown.replace("\r\n", "\n")
        text = text.lines().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            if (!trimmed.startsWith("##")) return@joinToString line
            val indent = line.substring(0, line.length - trimmed.length)
            val hashes = trimmed.takeWhile { it == '#' }
            val rest = trimmed.drop(hashes.length).trimStart()
            val hit = ALL.firstOrNull { s -> rest.startsWith(s.title) || s.legacy.any { rest.startsWith(it) } }
            if (hit == null || rest.startsWith(hit.title)) line
            else "$indent$hashes ${hit.title}"
        }
        for ((old, new) in LEGACY_CAVEATS) {
            text = text.lines().joinToString("\n") { if (it.trim() == old) new else it }
        }
        return text
    }

    /** Legacy Chinese caveat lines that may still sit in old pending drafts. */
    val LEGACY_CAVEAT_LINES: List<String> = LEGACY_CAVEATS.map { it.first }
}
