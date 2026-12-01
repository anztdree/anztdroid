package com.anztdree.anztdroid.core.learn.skills

import com.anztdree.anztdroid.core.learn.teach.RouteApp
import com.anztdree.anztdroid.core.learn.teach.RouteStep
import com.anztdree.anztdroid.core.learn.teach.TeachDraft
import com.anztdree.anztdroid.core.learn.teach.TeachKind
import com.anztdree.anztdroid.core.learn.teach.TeachPhase
import com.anztdree.anztdroid.core.learn.teach.TeachRoute
import com.anztdree.anztdroid.core.learn.teach.TeachSession
import com.anztdree.anztdroid.core.learn.teach.TeachSkill
import com.anztdree.anztdroid.core.learn.teach.TeachStep
import com.anztdree.anztdroid.core.testing.TOOLS
import com.anztdree.anztdroid.core.tool.Verb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guard rails for the five skill sections: canonical Indonesian titles are what
 * new documents carry (and what the UI shows), while every legacy Chinese
 * heading written by older versions must keep validating forever. Both languages
 * are pinned so a later rename can never silently break learned skills.
 */
class SkillSectionsTest {

    private val id = "---\nname: a-b\ndisplay: d\ndescription: deskripsi\n---\n"
    private val tools = setOf("phone_tap")
    private val scriptTool = TOOLS.nameOf(Verb.RunBundledScript)

    private fun blocks(lang: String): Map<SkillSections.Section, String> = when (lang) {
        "id" -> mapOf(
            SkillSections.MASUK to "## ${SkillSections.MASUK.title}\nBuka App.\n",
            SkillSections.LANGKAH to "## ${SkillSections.LANGKAH.title}\n1. Tekan tombol dengan `phone_tap`.\n",
            SkillSections.RAWAN to "## ${SkillSections.RAWAN.title}\nSalah pilih tombol.\n",
            SkillSections.BUKTI to "## ${SkillSections.BUKTI.title}\nPesan muncul di obrolan.\n",
            SkillSections.BERHENTI to "## ${SkillSections.BERHENTI.title}\nPerlu masuk akun.\n",
        )
        else -> mapOf(
            SkillSections.MASUK to "## 入口\n打开 App。\n",
            SkillSections.LANGKAH to "## 步骤\n1. 用 `phone_tap` 点按钮。\n",
            SkillSections.RAWAN to "## 容易出错的地方\n可能点错按钮。\n",
            SkillSections.BUKTI to "## 怎样算办成(核实证据)\n消息出现在聊天里。\n",
            SkillSections.BERHENTI to "## 什么时候停下交给用户\n需要登录时。\n",
        )
    }

    private fun doc(lang: String, drop: SkillSections.Section? = null): String =
        id + blocks(lang).filterKeys { it != drop }.values.joinToString("")

    @Test fun canonicalIndonesianTitlesValidate() =
        assertNull(SkillDrafter.validate(doc("id"), tools, scriptTool))

    @Test fun legacyChineseTitlesKeepValidating() =
        assertNull(SkillDrafter.validate(doc("zh"), tools, scriptTool))

    @Test fun legacyShortChineseVariantValidates() {
        val md = id + "## 入口\nx\n## 步骤\nx\n## 容易出错的地方\nx\n## 怎样算办成\nx\n## 什么时候停下交给用户\nx"
        assertNull(SkillDrafter.validate(md, tools, scriptTool))
    }

    @Test fun everySectionIsRequired() {
        for (lang in listOf("id", "zh")) {
            for (section in SkillSections.ALL) {
                val md = doc(lang, drop = section)
                assertEquals("$lang tanpa ${section.id}", listOf(section.id), SkillSections.missing(md).map { it.id })
                assertEquals("$lang tanpa ${section.id}", "missing_section", SkillDrafter.validate(md, tools, scriptTool))
            }
        }
    }

    @Test fun normalizeRewritesChineseHeadingsToIndonesian() {
        val norm = SkillSections.normalize(doc("zh"))
        assertNull(SkillDrafter.validate(norm, tools, scriptTool))
        for (s in SkillSections.ALL) assertTrue(norm, norm.contains("## ${s.title}"))
        assertFalse(norm.contains("## 入口"))
        assertFalse(norm.contains("## 步骤"))
        assertFalse(norm.contains("## 怎样算办成"))
        assertTrue(norm, norm.contains("description: deskripsi"))
        assertTrue(norm, norm.contains("打开 App。"))
        assertEquals(norm, SkillSections.normalize(norm))
    }

    @Test fun normalizeMigratesLegacyTeachCaveats() {
        val md = "---\nname: demo-x\ndisplay: demo\ndescription: d\n---\n" +
            "## 入口\n打开 App。\n" + SkillSections.LEGACY_CAVEAT_LINES[0] + "\n" +
            "## 什么时候停下交给用户\n" + SkillSections.LEGACY_CAVEAT_LINES[2]
        val norm = SkillSections.normalize(md)
        assertTrue(norm, norm.contains("anztdroid belum pernah mencoba"))
        assertFalse(norm.contains("还没有试跑成功"))
        assertFalse(norm.contains("停止套用这份技能"))
        assertEquals(norm, SkillSections.normalize(norm))
    }

    @Test fun ensureCaveatsWorksOnLegacyDraftAndStripsOldChineseLines() {
        val legacy = "---\nname: demo-x\ndisplay: demo\ndescription: d\n---\n" +
            "## 入口\n打开 App。\n" + SkillSections.LEGACY_CAVEAT_LINES[1] + "\n## 步骤\n1. 做 x\n" +
            "## 怎样算办成(核实证据)\n## 什么时候停下交给用户\n" + SkillSections.LEGACY_CAVEAT_LINES[2]
        val fixed = TeachDraft.ensureCaveats(legacy)
        assertFalse(fixed, fixed.contains("这次示范没走到的入口"))
        assertFalse(fixed, fixed.contains("当前界面看不出"))
        assertTrue(fixed, fixed.contains(TeachSkill.NOT_ABSENT))
        assertTrue(fixed, fixed.contains(TeachSkill.STOP_IF_UNMATCHED))
        assertTrue(fixed, fixed.contains(TeachSkill.NOT_TRIAL_RUN))
    }

    @Test fun teachAssembleProducesIndonesianSectionsAndValidates() {
        val session = TeachSession(
            id = "0123456789abcdef0123456789abcdef", goal = "kirim pesan", phase = TeachPhase.Recording,
            steps = listOf(TeachStep(1, 0L, "com.example.app", null, TeachKind.Click, "tombol kirim", null, false, false, false)),
        )
        val route = TeachRoute(
            steps = listOf(RouteStep("com.example.app", "menekan 「tombol kirim」", TeachKind.Click)),
            apps = listOf(RouteApp("com.example.app", "Demo App", browser = false)),
            folded = emptyList(),
        )
        val md = TeachDraft.assemble(session, route, "demo-0123abcd")
        for (s in SkillSections.ALL) assertTrue(md, md.contains("## ${s.title}"))
        assertNull(SkillDrafter.validate(md, setOf(), null))
    }

    @Test fun importNormalizesLegacyHeadings() {
        val r = SkillImport.prepare(doc("zh"), InMemoryPersonalSkills(), emptySet(), tools, null, emptySet(), "imp1", 0L)
        val skill = (r as SkillImport.Result.Ready).skill
        assertTrue(skill.markdown, skill.markdown.contains("## Masuk"))
        assertFalse(skill.markdown.contains("## 入口"))
        assertNull(SkillDrafter.validate(skill.markdown, tools, null))
    }

    @Test fun acceptsModelRejectsTrialRunClaimsInBothLanguages() {
        val claim = id + "## Masuk\nx\n## Langkah\nsudah berhasil dijalankan tanpa gagal.\n" +
            "## Tempat yang mudah salah\nx\n## Tanda berhasil (bukti)\nx\n## Kapan berhenti dan serahkan ke pengguna\nx"
        assertFalse(TeachDraft.acceptsModel(claim))
        assertFalse(TeachDraft.acceptsModel(claim.replace("sudah berhasil dijalankan", "试跑成功")))
        assertTrue(TeachDraft.acceptsModel(doc("id").removePrefix(id)))
    }
}
