package com.anztdree.anztdroid.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 */
class ModelSetupTranslationTest {
    private val files = listOf("strings_setup.xml", "strings_device_access.xml")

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

    private val sameSpelling = mapOf(
        "device_access_pin" to emptySet(),
        "model_key_number" to setOf("values-zh", "values-b+zh+Hant"),
    )

    private val en = ResFileTexts.english

    @Test
    fun setupAndCredentialTextsAreTranslatedEverywhere() {
        val names = files.flatMap(::englishNames)
        assertTrue(names.size > 100)
        val leftInEnglish = others.flatMap { (folder, locale) ->
            val texts = ResFileTexts(folder, locale)
            names.filter { name -> !mayMatchEnglish(folder, name) && texts.strings[name] == en.strings[name] }
                .map { name -> "$folder/$name" }
        }
        assertEquals(emptyList<String>(), leftInEnglish)
    }

    private fun mayMatchEnglish(folder: String, name: String): Boolean {
        val folders = sameSpelling[name] ?: return false
        return folders.isEmpty() || folder in folders
    }

    private fun englishNames(file: String): List<String> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/$file")).getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .filter { it.getAttribute("translatable") != "false" }
            .map { it.getAttribute("name") }
    }
}
