package com.anztdree.anztdroid.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class JustifiedTextTest {
    private fun ranges(text: String) = cjkGapRanges(text, 0, text.length)

    @Test
    fun gapsBetweenHanCharacters() {
        assertEquals(listOf(0..0, 1..1, 2..2), ranges("中文字数"))
    }

    @Test
    fun noGapsAroundPunctuation() {
        assertEquals(listOf(0..0), ranges("中文，字"))
    }

    @Test
    fun noGapsAroundLatinAndDigits() {
        assertEquals(emptyList<IntRange>(), ranges("App123"))
        assertEquals(emptyList<IntRange>(), ranges("读PDF"))
        assertEquals(listOf(1..1), ranges("a中文b"))
    }

    @Test
    fun kanaCounted() {
        assertEquals(listOf(0..0, 1..1, 2..2), ranges("かなカナ"))
    }

    @Test
    fun surrogatePairsStayWhole() {
        val text = "𠀀𠀁" // 𠀀𠀁
        assertEquals(listOf(0..1), ranges(text))
    }

    @Test
    fun clampedToLineWindow() {
        val text = "一二三四五"
        assertEquals(listOf(1..1, 2..2), cjkGapRanges(text, 1, 4))
    }
}
