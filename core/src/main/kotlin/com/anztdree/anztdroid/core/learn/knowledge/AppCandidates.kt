package com.anztdree.anztdroid.core.learn.knowledge

/**
 */
enum class AppKind(val words: List<String>) {
    CALCULATOR(listOf("计算器", "計算機", "calculator")),
    CALENDAR(listOf("日历", "日曆", "行事曆", "calendar")),
    CAMERA(listOf("相机", "相機", "camera")),
    CLOCK(listOf("闹钟", "鬧鐘", "时钟", "時鐘", "秒表", "alarm clock", "stopwatch")),
    GALLERY(listOf("相册", "相簿", "图库", "圖庫", "gallery")),
    CONTACTS(listOf("通讯录", "通訊錄", "联系人", "聯絡人", "contacts")),
    DIALER(listOf("拨号", "撥號", "打电话", "打電話", "dialer")),
    MESSAGES(listOf("短信", "簡訊", "sms")),
    EMAIL(listOf("邮件", "郵件", "邮箱", "電子郵件", "email")),
    BROWSER(listOf("浏览器", "瀏覽器", "browser")),
    MAPS(listOf("地图", "地圖")),
    MUSIC(listOf("音乐", "音樂", "music")),
    FILES(listOf("文件管理", "檔案管理", "file manager")),
    NOTES(listOf("备忘录", "備忘錄", "记事本", "記事本", "便签", "便簽", "笔记", "筆記", "memo", "notes")),
    WEATHER(listOf("天气", "天氣", "weather")),
    RECORDER(listOf("录音", "錄音", "voice recorder")),
}

fun interface AppKindLookup {
    suspend fun holders(kind: AppKind): List<String>
}

/**
 *
 *
 */
object AppCandidates {
    data class Candidate(val label: String, val pkg: String, val kind: AppKind?)

    internal const val MAX_PER_KIND = 3
    internal const val MAX_TOTAL = 5
    private const val HEADER = "Installed apps the request may refer to (matched from this phone's app names and the system's default apps; " +
        "launch one directly, or list apps if none fits): "

    private data class Span(val start: Int, val end: Int, val label: String?, val pkg: String?, val kind: AppKind?)

    /**
     */
    suspend fun resolve(
        text: String, installed: List<Pair<String, String>>, lookup: AppKindLookup?, covered: Set<String> = emptySet(),
        otherNames: List<String> = emptyList(),
    ): List<Candidate> {
        val t = text.lowercase()
        val labels = installed.filter { it.second.trim().length >= 2 }
        val named = labels.filter { it.second.trim().lowercase() !in GENERIC_LABELS }
        val raw = mutableListOf<Span>()
        named.forEach { (pkg, label) ->
            val term = label.trim().lowercase()
            occurrences(t, term).forEach { raw += Span(it, it + term.length, label.trim(), pkg, null) }
        }
        otherNames.map { it.trim().lowercase() }.filter { it.length >= 2 }.distinct()
            .forEach { n -> occurrences(t, n).forEach { raw += Span(it, it + n.length, null, null, null) } }
        AppKind.entries.forEach { k -> k.words.forEach { w -> w.lowercase().let { term -> occurrences(t, term).forEach { raw += Span(it, it + term.length, null, null, k) } } } }
        val accepted = mutableListOf<Span>()
        for (s in raw.sortedWith(compareBy({ -(it.end - it.start) }, { it.pkg == null }, { it.start }))) {
            if (accepted.any { it.start < s.end && s.start < it.end }) continue
            accepted += s
        }
        val kept = accepted.filter { s ->
            s.kind == null || accepted.none { it.kind == null && it.end <= s.start && t.substring(it.end, s.start).let { gap -> gap.length <= 2 && gap.all { c -> c in INSIDE } } }
        }

        val out = LinkedHashMap<String, Candidate>()
        kept.filter { it.pkg != null }.sortedBy { it.start }
            .forEach { out.putIfAbsent(it.pkg!!, Candidate(it.label!!, it.pkg, null)) }
        val byPkg = installed.toMap()
        for (kind in kept.mapNotNull { it.kind }.distinct()) {
            val system = try {
                lookup?.holders(kind).orEmpty()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }.filter { it in byPkg }
            val byName = labels.filter { (_, l) -> kind.words.any { w -> l.trim().lowercase().contains(w.lowercase()) } }.map { it.first }
            val pkgs = (system + byName).distinct()
            if (pkgs.isEmpty() || pkgs.size > MAX_PER_KIND) continue
            pkgs.forEach { out.putIfAbsent(it, Candidate(byPkg.getValue(it), it, kind)) }
        }
        return out.values.filter { it.pkg !in covered }.take(MAX_TOTAL)
    }

    fun line(candidates: List<Candidate>): String? {
        if (candidates.isEmpty()) return null
        return HEADER + candidates.joinToString(" | ") { c ->
            "${c.label} (${c.pkg}" + (c.kind?.let { ", ${it.name.lowercase().replace('_', ' ')}" } ?: "") + ")"
        }
    }

    private fun occurrences(text: String, term: String): List<Int> {
        if (term.isEmpty()) return emptyList()
        val out = mutableListOf<Int>()
        var from = 0
        while (true) {
            val i = text.indexOf(term, from)
            if (i < 0) return out
            val before = text.getOrNull(i - 1)
            val after = text.getOrNull(i + term.length)
            val leftOk = !term.first().isAsciiAlnum() || before == null || !before.isAsciiAlnum()
            val rightOk = !term.last().isAsciiAlnum() || after == null || !after.isAsciiAlnum()
            if (leftOk && rightOk) out += i
            from = i + 1
        }
    }

    private const val INSIDE = "里的中内上"

    private fun Char.isAsciiAlnum() = this in 'a'..'z' || this in '0'..'9'

    private val GENERIC_LABELS = setOf(
        "设置", "設定", "settings", "相机", "相機", "camera", "电话", "電話", "phone", "信息", "訊息", "messages", "文件", "檔案", "files",
        "手机", "手機", "音乐", "音樂", "music", "视频", "影片", "videos", "主题", "主題", "themes", "工具", "tools", "健康", "health",
        "日历", "日曆", "calendar", "时钟", "時鐘", "clock", "天气", "天氣", "weather", "笔记", "筆記", "notes", "相册", "相簿", "gallery",
        "邮件", "郵件", "email", "地图", "地圖", "maps", "计算器", "計算機", "calculator", "录音机", "浏览器", "瀏覽器", "browser",
        "联系人", "聯絡人", "contacts", "通讯录", "短信", "store", "应用市场", "应用商店", "钱包", "wallet", "搜索", "search",
    )
}
