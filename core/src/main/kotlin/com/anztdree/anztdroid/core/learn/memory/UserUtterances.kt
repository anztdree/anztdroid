package com.anztdree.anztdroid.core.learn.memory

import java.text.Normalizer

/**
 */
class UserUtterances {
    private val texts = mutableListOf<String>()
    private var previousConfirmation: String? = null

    @Synchronized fun add(text: String) {
        if (text.isNotBlank()) texts += text
    }

    val all: List<String> @Synchronized get() = texts.toList()

    /**
     */
    @Synchronized fun addPreviousConfirmation(confirmation: String, proposal: String, proposalStatus: String) {
        previousConfirmation = null
        if (proposalStatus != "succeeded" && proposalStatus != "unverified") return
        if (!proposal.contains('?') && !proposal.contains('？') && !PROPOSAL.containsMatchIn(proposal)) return
        val text = confirmation.trim()
        if (text.isEmpty() || NEGATION.containsMatchIn(text) || !CONFIRMATION.containsMatchIn(text)) return
        previousConfirmation = text
    }

    @Synchronized fun clear() {
        texts.clear()
        previousConfirmation = null
    }

    /**
     *
     */
    @Synchronized fun unsupportedSpecifics(content: String, quote: String): List<String> =
        unsupportedSpecifics(content, quote, texts)

    /**
     */
    @Synchronized fun unsupportedEditSpecifics(content: String, quote: String, known: List<String>): List<String> =
        unsupportedSpecifics(content, quote, texts + known)

    @Synchronized fun unsupportedMemorySpecifics(content: String, quote: String): List<String> {
        val sources = if (matches(quote, texts)) texts else texts + listOfNotNull(previousConfirmation)
        return unsupportedSpecifics(content, quote, sources)
    }

    private fun unsupportedSpecifics(content: String, quote: String, sources: List<String>): List<String> {
        val c = comparable(content)
        val said = (sources + quote).map(::comparable)
        val specifics = QUOTED.findAll(c).map { it.groupValues[1] } + DIGITS.findAll(c).map { it.value } +
            LATIN.findAll(c).map { it.value } + PLACE.findAll(c).filterNot { ordinaryWord(c, it) }.map { it.value }
        return specifics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .filter { v -> said.none { it.contains(v, ignoreCase = true) } }.toList()
    }

    private fun comparable(s: String) = PERSON.replace(NumberText.collapse(s), "")

    /**
     */
    private fun ordinaryWord(text: String, m: MatchResult): Boolean {
        val v = m.value
        if (v.length != 3) return false
        if (v.substring(1) in ORDINARY_ENDINGS || v in ORDINARY_ENDINGS) return true
        val next = text.getOrNull(m.range.last + 1) ?: return false
        return "${v[2]}$next" in ORDINARY_STARTS
    }

    @Synchronized fun contains(quote: String): Boolean = matches(quote, texts)

    @Synchronized internal fun matchingCurrentMessages(quote: String): List<String> =
        matchingMessages(quote, texts).toList()

    /**
     */
    @Synchronized internal fun quotedClauses(quote: String): List<List<String>> {
        val q = norm(quote)
        if (q.length < MIN_QUOTE) return emptyList()
        return texts.map(::norm).mapNotNull { m ->
            val hits = generateSequence(m.indexOf(q)) { at -> m.indexOf(q, at + 1) }.takeWhile { it >= 0 }.toList()
            if (hits.isEmpty()) null
            else clauses(m).filter { c -> hits.any { at -> c.first < at + q.length && at <= c.last } }.map { m.substring(it.first, it.last + 1) }
        }
    }

    private fun clauses(m: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = 0
        for (end in CLAUSE_END.findAll(m)) {
            if (end.range.first > start) out += start until end.range.first
            start = end.range.last + 1
        }
        if (start < m.length) out += start until m.length
        return out
    }

    @Synchronized fun containsMemoryQuote(quote: String): Boolean =
        matches(quote, texts + listOfNotNull(previousConfirmation))

    private fun matches(quote: String, sources: List<String>): Boolean = matchingMessages(quote, sources).any()

    private fun matchingMessages(quote: String, sources: List<String>): Sequence<String> {
        val q = norm(quote)
        if (q.length < MIN_QUOTE) return emptySequence()
        return sources.asSequence().map(::norm).filter { it.contains(q) }
    }

    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).trim()

    private companion object {
        const val MIN_QUOTE = 2
        val CLAUSE_END = Regex("[,،、。;；!！?？؟\\n]|\\.(?=\\s|$)")
        val CONFIRMATION = Regex("""^(?:(?:嗯+|恩+|呃|哦|噢|啊)[\s,，。.!！~～]*)?(?:好的?|好呀|好嘞|行|可以|对的?|是的?|没错|同意|就这样|就这么|ok(?:ay)?|yes|yeah|yep|sure|correct|exactly|agreed|sounds\s+good|go\s+ahead)(?=$|[\s,，。.!！:：;；~～])""", RegexOption.IGNORE_CASE)
        val NEGATION = Regex("""不|别|算了|取消|但是|不过|\b(?:no|not|don't|do\s+not|stop|cancel|wrong|but)\b""", RegexOption.IGNORE_CASE)
        val PROPOSAL = Regex("""建议|推荐|可以叫|叫我|命名为|起名|名字|要不要|不如|我可以|你觉得|怎么样|suggest|recommend|how\s+about|would\s+you\s+like|shall\s+(?:i|we)|you\s+can\s+call|i\s+(?:can|could)|let['’]s""", RegexOption.IGNORE_CASE)
        val QUOTED = Regex("[「『“\"]([^「」『』“”\"\n]+)[」』”\"]")
        val DIGITS = Regex("\\d+")
        val LATIN = Regex("[A-Za-z][A-Za-z0-9._-]{2,}")
        val PLACE = Regex("\\p{IsHan}{2}(?:小区|大厦|广场|公寓|花园|单元|路|街|巷|弄|镇|村|号|楼|栋|室|区|县|市|省|园|苑|城|道|里|湾)")
        val PERSON = Regex("用户的|用户|我的|我")
        val ORDINARY_ENDINGS = setOf(
            "知道", "味道", "频道", "渠道", "通道", "地道", "报道", "难道", "道路", "思路", "套路", "出路", "销路",
            "这里", "那里", "哪里", "家里", "心里", "手里", "夜里", "屋里", "城里", "公里",
            "城市", "超市", "都市", "上市", "门市", "夜市", "公园", "校园", "乐园", "果园",
            "账号", "帐号", "型号", "编号", "信号", "符号", "称号", "问号", "外号", "口号", "手机号", "微信号", "公众号", "订单号",
            "地区", "市区", "郊区", "上楼", "下楼", "节省", "反省",
            "教室", "卧室", "浴室", "办公室", "会议室", "实验室", "休息室", "上街", "逛街", "乡村", "农村", "城镇", "乡镇",
        )
        val ORDINARY_STARTS = setOf(
            "城市", "道理", "道歉", "道具", "道德", "里面", "里边", "里头",
            "号码", "号称", "号召", "楼梯", "室内", "室外", "栋梁",
        )
    }
}
