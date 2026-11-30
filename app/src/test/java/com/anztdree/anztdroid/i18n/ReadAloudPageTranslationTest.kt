package com.anztdree.anztdroid.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 */
class ReadAloudPageTranslationTest {
    private val names = setOf(
        "role_voice_what", "voice_enable", "voice_enable_note", "voice_name", "voice_speed", "voice_auto_read",
        "voice_speak_tool", "voice_max_chars", "voice_test", "voice_testing", "voice_test_ok", "voice_test_failed",
        "voice_footer", "voice_playing", "voice_loading", "voice_play_failed", "voice_save_enabled", "voice_save_note",
        "voice_ask_before_save", "tool_speak", "tool_audio_generate", "tool_audio_save", "tool_share_audio",
        "tool_audio_transcribe",
    )

    private val others = listOf(
        "values-zh" to Locale.SIMPLIFIED_CHINESE,
        "values-b+zh+Hant" to Locale.TRADITIONAL_CHINESE,
        "values-ja" to Locale.JAPANESE,
        "values-ko" to Locale.KOREAN,
        "values-es" to Locale.forLanguageTag("es"),
        "values-pt" to Locale.forLanguageTag("pt"),
        "values-ru" to Locale.forLanguageTag("ru"),
        "values-tr" to Locale.forLanguageTag("tr"),
        "values-ar" to Locale.forLanguageTag("ar"),
        "values-fa" to Locale.forLanguageTag("fa"),
        "values-in" to Locale.forLanguageTag("id"),
        "values-vi" to Locale.forLanguageTag("vi"),
    )

    private val en = ResFileTexts.english

    @Test
    fun readAloudPageTextsAreTranslatedEverywhere() {
        assertTrue(names.all { it in en.strings })
        val leftInEnglish = others.flatMap { (folder, locale) ->
            val texts = ResFileTexts(folder, locale)
            names.filter { name -> texts.strings[name] == en.strings[name] }.map { name -> "$folder/$name" }
        }
        assertEquals(emptyList<String>(), leftInEnglish)
    }
}
