package com.anztdree.anztdroid.voice.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCopyFitTest {
    private fun fits(max: Int): (String, String) -> Boolean = { s, t -> (s + t).length <= max }

    @Test fun shortTextIsUntouched() {
        assertEquals("你好。" to "打开", VoiceCopy.fitHeard("你好。", "打开", fits(20)))
        assertEquals("" to "", VoiceCopy.fitHeard("", "", fits(0)))
    }

    @Test fun finishedSentencesAreDroppedFromTheFrontOneByOne() {
        val stable = "第一句话。第二句话！第三句话？"
        assertEquals("…第二句话！第三句话？" to "第四", VoiceCopy.fitHeard(stable, "第四", fits(13)))
        assertEquals("…第三句话？" to "第四", VoiceCopy.fitHeard(stable, "第四", fits(9)))
        assertEquals("…" to "第四句话", VoiceCopy.fitHeard(stable, "第四句话", fits(6)))
    }

    @Test fun aLongCurrentSentenceKeepsItsEnd() {
        assertEquals("…" to "五六七八", VoiceCopy.fitHeard("说完了。", "一二三四五六七八", fits(5)))
        assertEquals("…" to "", VoiceCopy.fitHeard("说完了。", "一二三", fits(1)))
    }

    @Test fun noSentenceBreakFallsBackToTheEnd() {
        assertEquals("…" to "丁戊", VoiceCopy.fitHeard("甲乙丙，", "丁戊", fits(3)))
    }

    @Test fun latinSentencesBreakAfterPeriods() {
        assertEquals("…Second one." to " third", VoiceCopy.fitHeard("First one. Second one.", " third", fits(20)))
    }
}
