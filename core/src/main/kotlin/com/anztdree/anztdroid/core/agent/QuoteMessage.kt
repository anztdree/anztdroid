package com.anztdree.anztdroid.core.agent

/**
 * ```
 * > [Quoting your earlier reply]
 *
 * ```
 */
object QuoteMessage {
    enum class From(val header: String) {
        anztdroid("> [Quoting your earlier reply]"),
        You("> [Quoting my earlier message]"),
    }

    const val MAX_CHARS = 1000

    data class Quote(val from: From, val text: String)

    data class Parsed(val quote: Quote?, val words: String)

    fun clip(text: String): String {
        val t = text.trim()
        return if (t.length <= MAX_CHARS) t else t.take(MAX_CHARS).trimEnd() + "…"
    }

    fun compose(quote: Quote?, words: String): String {
        val body = quote?.let { clip(it.text) }?.takeIf { it.isNotEmpty() } ?: return words
        val block = (listOf(quote.from.header) + body.lines().map { if (it.isBlank()) ">" else "> $it" }).joinToString("\n")
        return if (words.isEmpty()) block else "$block\n\n$words"
    }

    fun parse(text: String): Parsed {
        val lines = text.lines()
        val from = From.entries.firstOrNull { it.header == lines.firstOrNull()?.trim() } ?: return Parsed(null, text)
        var i = 1
        val quoted = mutableListOf<String>()
        while (i < lines.size && lines[i].startsWith(">")) {
            quoted += lines[i].removePrefix(">").removePrefix(" ")
            i++
        }
        return Parsed(Quote(from, quoted.joinToString("\n").trim()), lines.drop(i).joinToString("\n").trim())
    }

    fun words(text: String): String = parse(text).words
}
