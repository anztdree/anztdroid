package com.anztdree.anztdroid.teach

import com.anztdree.anztdroid.core.learn.knowledge.GuideCatalog
import com.anztdree.anztdroid.core.learn.knowledge.GuideView
import com.anztdree.anztdroid.core.learn.skills.SkillStatus
import com.anztdree.anztdroid.core.learn.teach.TeachDraft
import com.anztdree.anztdroid.core.learn.teach.TeachEventKind
import com.anztdree.anztdroid.core.learn.teach.TeachObservation
import com.anztdree.anztdroid.core.learn.teach.TeachPhase
import com.anztdree.anztdroid.core.learn.teach.TeachPublish
import com.anztdree.anztdroid.core.learn.teach.TeachRoute
import com.anztdree.anztdroid.core.learn.teach.TeachSession
import com.anztdree.anztdroid.core.learn.teach.TeachSkill
import com.anztdree.anztdroid.core.learn.teach.TeachTrace
import com.anztdree.anztdroid.i18n.ResFileTexts
import com.anztdree.anztdroid.skills.PersonalSkillFiles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale

class TeachFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun traceStaysLocalUntilTheDraftIsRejectedOrAccepted() = runBlocking {
        val id = "c".repeat(32)
        val secret = "验证码是 654321"
        val files = TeachFiles(tmp.root)
        var session = TeachSession(id, "找到筛选入口", TeachPhase.Recording)
        session = TeachTrace.reduce(
            session,
            TeachObservation(1_000, TeachEventKind.Text, "com.example.app", null, null, secret, "验证码", "otp", true, 0),
            "com.anztdree.anztdroid",
        )
        session = TeachTrace.reduce(
            session,
            TeachObservation(2_000, TeachEventKind.Click, "com.example.app", "com.example.Filter", "列表", null, "筛选", null, false, 0),
            "com.anztdree.anztdroid",
        )
        files.save(session)
        val raw = File(tmp.root, "teach/session.json").readText()
        assertFalse(raw.contains("654321"))
        assertTrue(raw.contains("筛选"))

        val skills = PersonalSkillFiles(File(tmp.root, "skills-root"))
        val drafted = TeachDraft.draft(session, TeachRoute.fold(session.steps, emptySet(), emptySet()) { it }, null, emptySet(), null, emptySet(), { false }, 5L)
        assertNotNull(drafted)
        val skill = drafted!!.skill
        assertEquals(SkillStatus.pending, skill.status)
        TeachPublish.toPending(skills, "draftc", skill)
        val hidden = GuideCatalog.withPersonal(GuideCatalog.loadBundled(), skills)
        assertTrue(hidden.items.none { it.name == skill.name })

        skills.reject("draftc")
        if (TeachSkill.retiresTrace(skill, id)) files.delete()
        assertNull(files.load())
        assertTrue(skills.pending().isEmpty())

        files.save(session)
        TeachPublish.toPending(skills, "draftd", skill)
        val accepted = skills.approve("draftd")
        assertEquals(SkillStatus.trial, accepted?.status)
        assertEquals(TeachSkill.SOURCE, accepted?.source)
        val shown = GuideCatalog.withPersonal(GuideCatalog.loadBundled(), skills).view(skill.name) as GuideView.Found
        assertTrue(shown.content.contains("not trial-run"))
        assertTrue(shown.content.contains(TeachSkill.NOT_TRIAL_RUN))
        assertFalse(shown.content.contains("trial-run succeeded"))
        if (accepted != null && TeachSkill.retiresTrace(accepted, id)) files.delete()
        assertNull(files.load())
        files.save(session)
        val other = accepted!!.copy(
            source = "user", learnedFrom = "run-1",
            markdown = accepted.markdown.replace("source: demonstrated", "source: user"),
        )
        if (TeachSkill.retiresTrace(other, id)) files.delete()
        assertEquals(id, files.load()?.id)
        if (TeachSkill.retiresTrace(accepted, id)) files.delete()
        assertNull(files.load())
    }

    @Test fun disclosureSaysARedactedSummaryMayBeUploaded() {
        // Satu bahasa tampilan (Indonesia): disclosure wajib tetap menjanjikan tiga hal yang sama
        // dengan rumusan aslinya — ringkasan tersensor boleh dikirim ke model, rahasia tidak ikut,
        // dan tanpa model tidak ada yang diunggah.
        val id = ResFileTexts("values", Locale.ENGLISH).strings.getValue("teach_disclosure")
        assertTrue(id.contains("ringkasan tujuan dan langkah yang sudah disensor"))
        assertTrue(id.contains("ke model itu"))
        assertTrue(id.contains("Kata sandi, kode, dan detail pembayaran tidak ikut"))
        assertTrue(id.contains("tidak ada yang diunggah"))
    }
}
