package com.anztdree.anztdroid.chat.ui

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import kotlin.random.Random

/**
 */
internal object IdeaLibrary {
    private const val ASSET_PATH = "chat/empty_ideas.json"

    data class Entry(val scene: String, val packages: List<String>, val text: String)

    @Volatile private var cached: JSONObject? = null

    private fun root(context: Context): JSONObject =
        cached ?: JSONObject(context.assets.open(ASSET_PATH).use { it.readBytes().toString(Charsets.UTF_8) }).also { cached = it }

    fun isHero(entry: Entry): Boolean = entry.scene != "perk"

    /**
     */
    fun knownPackages(context: Context): List<String> = runCatching {
        val root = root(context)
        val out = LinkedHashSet<String>()
        listOf("zh", "intl").forEach { set ->
            val list = root.getJSONArray(set)
            for (i in 0 until list.length()) list.getJSONObject(i).getJSONArray("packages").let { a -> for (j in 0 until a.length()) out += a.getString(j) }
        }
        root.optJSONObject("background")?.let { bg ->
            bg.keys().forEach { k -> bg.getJSONArray(k).let { a -> for (j in 0 until a.length()) out += a.getString(j) } }
        }
        out.toList()
    }.getOrDefault(emptyList())

    fun load(context: Context, locale: Locale): List<Entry> = runCatching {
        val root = root(context)
        val (set, key) = setFor(locale)
        val list = root.getJSONArray(set)
        (0 until list.length()).mapNotNull { i ->
            val e = list.getJSONObject(i)
            val texts = e.getJSONObject("text")
            val text = texts.optString(key).ifEmpty { texts.optString(if (set == "zh") "zh-Hans" else "en") }
            val pkgs = e.getJSONArray("packages").let { a -> (0 until a.length()).map(a::getString) }
            text.takeIf { it.isNotEmpty() }?.let { Entry(e.getString("scene"), pkgs, it) }
        }
    }.getOrDefault(emptyList())

    internal fun setFor(locale: Locale): Pair<String, String> {
        val lang = locale.language.let { if (it == "in") "id" else it }
        if (lang == "zh") {
            val hant = locale.script == "Hant" || (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO"))
            return "zh" to (if (hant) "zh-Hant" else "zh-Hans")
        }
        return "intl" to lang
    }

    /**
     */
    internal fun <T> arrange(items: List<T>, scene: (T) -> String, random: Random): List<List<T>> {
        val groups = items.groupBy(scene).values.map { it.shuffled(random).toMutableList() }.shuffled(random)
        val woven = buildList {
            while (groups.any { it.isNotEmpty() }) groups.forEach { g -> if (g.isNotEmpty()) add(g.removeAt(0)) }
        }
        return listOf(woven.filterIndexed { i, _ -> i % 2 == 0 }, woven.filterIndexed { i, _ -> i % 2 == 1 }).filter { it.isNotEmpty() }
    }
}
