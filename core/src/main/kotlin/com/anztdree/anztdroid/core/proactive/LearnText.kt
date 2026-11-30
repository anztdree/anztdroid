package com.anztdree.anztdroid.core.proactive

import com.anztdree.anztdroid.core.learn.memory.SensitiveFilter
import java.text.Normalizer

/**
 */
internal object LearnText {
    private const val TLDS =
        "com|cn|net|org|io|co|me|app|top|xyz|info|cc|tv|ly|gl|link|site|shop|vip|ink|ai|" +
            "dev|edu|gov|mil|int|tech|club|online|store|live|pro|mobi|biz|cloud|work|fun|icu|red|asia|wiki|news|email|" +
            "uk|hk|tw|jp|kr|fr|ru|eu|ca|br|mx|sg"
    private val URL_LIKE = Regex(
        "(?:[a-z][a-z0-9+.-]*://|www\\.|[a-z0-9-]+\\.(?:$TLDS)(?![a-z0-9]))",
        RegexOption.IGNORE_CASE,
    )

    fun nfkc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)

    fun urlLike(nfkc: String): Boolean = URL_LIKE.containsMatchIn(nfkc)

    fun longDigits(nfkc: String): Boolean = longestDigitRun(nfkc) > LearnTuning.DIGIT_RUN_MAX || hasGrouped(nfkc)

    private val URL_SPAN = Regex(
        "(?:[a-z][a-z0-9+.-]*://\\S+|www\\.\\S+|[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:$TLDS)(?![a-z0-9])(?:/\\S*)?)",
        RegexOption.IGNORE_CASE,
    )

    /**
     */
    fun maskLinksAndLongNumbers(s: String, maxDigits: Int): String {
        val text = URL_SPAN.replace(nfkc(s), "…")
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (!Character.isDigit(cp)) {
                out.appendCodePoint(cp)
                i += Character.charCount(cp)
                continue
            }
            val date = dateEnd(text, i)
            if (date > 0) {
                out.append(text, i, date)
                i = date
                continue
            }
            val grouped = groupedEnd(text, i, maxDigits)
            if (grouped > 0) {
                out.append('…')
                i = grouped
                continue
            }
            var j = i
            var digits = 0
            while (j < text.length && Character.isDigit(text.codePointAt(j))) {
                j += Character.charCount(text.codePointAt(j))
                digits++
            }
            if (digits > maxDigits) out.append('…') else out.append(text, i, j)
            i = j
        }
        return out.toString()
    }

    /**
     */
    fun sensitive(full: String): Boolean = SensitiveFilter.hit(full) != null || authCode(nfkc(full))

    /**
     */
    fun brief(raw: String): String? {
        val full = NoticeFilter.clean(raw, 1_000)
        if (full.isEmpty() || sensitive(full)) return null
        val masked = maskLinksAndLongNumbers(full, LearnTuning.NOTE_DIGIT_RUN_MAX)
        val max = if (mostlyCjk(masked)) LearnTuning.BRIEF_MAX_CJK else LearnTuning.BRIEF_MAX
        val end = if (masked.codePointCount(0, masked.length) <= max) masked.length else masked.offsetByCodePoints(0, max)
        return masked.substring(0, end).trim().ifEmpty { null }
    }

    private fun mostlyCjk(s: String): Boolean {
        var cjk = 0
        var total = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (!Character.isWhitespace(cp)) {
                total++
                val script = Character.UnicodeScript.of(cp)
                if (script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA ||
                    script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL) cjk++
            }
            i += Character.charCount(cp)
        }
        return total > 0 && cjk * 10 >= total * 3
    }

    private const val CODE = "(?:[a-z]{1,3}-)?\\p{Nd}{4,}|\\p{Nd}{3}[ -]\\p{Nd}{3,4}"
    private const val GAP = "[ \t:：=,，是为為叫(（\\[【「『《“\"]{0,4}(?:(?:is|was|are|es|é)[ \t]*[：:]?[ \t]*)?"
    private const val SECRET = "(?=[a-z0-9]*\\p{Nd})[a-z0-9]{4,}"

    private const val AUTH_WORDS =
        "登录码|登陆码|登入码|确认码|认证码|授权码|短信码|随机码|注册码|绑定码|核验码|交易码|提现码|" +
            "驗證碼|校驗碼|動態碼|安全碼|登錄碼|登入碼|確認碼|認證碼|授權碼|簡訊碼|隨機碼|註冊碼|綁定碼|" +
            "認証コード|確認コード|認証番号|暗証番号|セキュリティコード|" +
            "인증번호|인증 ?코드|보안 ?코드|확인 ?코드|" +
            "c[oó]digo de (?:verificaci[oó]n|verificação|seguridad|segurança|confirmaci[oó]n|confirmação|acceso|acesso)|" +
            "код (?:подтверждения|проверки|доступа|авторизации|для входа)|проверочный код|" +
            "kode (?:verifikasi|otp|keamanan|konfirmasi|login|masuk)|" +
            "رمز التحقق|رمز التأكيد|رمز الدخول|کد تایید|کد تأیید|کد ورود"
    private const val PASSWORD_WORDS =
        "密碼|ワンタイムパスワード|パスワード|パスコード|비밀번호|contraseña|senha|пароль|kata sandi|كلمة المرور|رمز عبور"
    private val AUTH_THEN_CODE = Regex("(?:$AUTH_WORDS)$GAP(?:$CODE)")
    private val PASSWORD_THEN_SECRET = Regex("(?:$PASSWORD_WORDS)$GAP$SECRET")
    private val CODE_THEN_AUTH =
        Regex("(?<!\\p{Nd})\\p{Nd}{4,}[ \t]*(?:就是|是|为|為)(?:你的|您的|我的)?[ \t]*(?:$AUTH_WORDS|$PASSWORD_WORDS)")
    private val SPACES = Regex("[ \t]+")

    private val ENGLISH_CODE = Regex(
        "(?<![a-z])codes?(?![a-z])(?:[ \t]*(?:[：:=]|(?:is|was)(?![a-z])[ \t]*[：:]?)[ \t]*(?:$CODE)" +
            "|[ \t]{1,2}(?:(?:[a-z]{1,3}-)?\\p{Nd}{5,}|\\p{Nd}{3}[ -]\\p{Nd}{3,4}))",
    )
    private val CODE_IS_YOUR = Regex("(?<!\\p{Nd})\\p{Nd}{4,} is (?:your|the) (?:[a-z-]+ ){0,3}?code(?![a-z])")
    private val NOT_AUTH = setOf(
        "zip", "postal", "post", "area", "country", "dial", "error", "status", "exit", "return", "response", "http",
        "promo", "promotion", "coupon", "discount", "voucher", "invite", "invitation", "referral",
        "pickup", "collection", "tracking", "booking", "reservation", "order", "product", "item", "model",
        "qr", "bar", "source", "color", "colour", "dress", "course", "class", "room", "gate", "door",
    )

    /**
     */
    fun authCode(nfkc: String): Boolean {
        val t = nfkc.lowercase()
        if (AUTH_THEN_CODE.containsMatchIn(t) || PASSWORD_THEN_SECRET.containsMatchIn(t) || CODE_THEN_AUTH.containsMatchIn(t)) return true
        val compact = SPACES.replace(t, "")
        if (AUTH_THEN_CODE.containsMatchIn(compact)) return true
        if (ENGLISH_CODE.findAll(t).any { wordBefore(t, it.range.first) !in NOT_AUTH }) return true
        return CODE_IS_YOUR.findAll(t).any { m ->
            val at = m.value.lastIndexOf("code")
            wordBefore(t, m.range.first + at) !in NOT_AUTH
        }
    }

    private fun wordBefore(s: String, index: Int): String {
        var end = index
        while (end > 0 && (s[end - 1] == ' ' || s[end - 1] == '-' || s[end - 1] == '\t')) end--
        var start = end
        while (start > 0 && s[start - 1] in 'a'..'z') start--
        return s.substring(start, end)
    }

    private fun digitsEnd(s: String, i: Int): Int {
        var j = i
        while (j < s.length && Character.isDigit(s.codePointAt(j))) j += Character.charCount(s.codePointAt(j))
        return j
    }

    private fun digitCount(s: String, from: Int, to: Int): Int = s.codePointCount(from, to)

    private fun hyphen(c: Char): Boolean = c == '-' || c == '‐' || c == '‑' || c == '–'

    private fun joiner(c: Char): Boolean = c == ' ' || hyphen(c)

    /**
     */
    private fun dateEnd(s: String, i: Int): Int {
        if (i > 0 && (Character.isDigit(s[i - 1]) || hyphen(s[i - 1]))) return -1
        val a = digitsEnd(s, i)
        if (a >= s.length || !hyphen(s[a])) return -1
        val b = digitsEnd(s, a + 1)
        if (b >= s.length || !hyphen(s[b])) return -1
        val c = digitsEnd(s, b + 1)
        val first = digitCount(s, i, a)
        val mid = digitCount(s, a + 1, b)
        val last = digitCount(s, b + 1, c)
        val shaped = mid in 1..2 && ((first == 4 && last in 1..2) || (first in 1..2 && last == 4))
        if (!shaped) return -1
        if (c + 1 < s.length && hyphen(s[c]) && Character.isDigit(s[c + 1])) return -1
        return c
    }

    /**
     */
    private fun groupedEnd(s: String, i: Int, maxDigits: Int): Int {
        var end = digitsEnd(s, i)
        var total = digitCount(s, i, end)
        var widest = total
        var groups = 1
        while (end + 1 < s.length && joiner(s[end]) && Character.isDigit(s.codePointAt(end + 1)) && dateEnd(s, end + 1) < 0) {
            val next = digitsEnd(s, end + 1)
            val n = digitCount(s, end + 1, next)
            total += n
            if (n > widest) widest = n
            groups++
            end = next
        }
        val shaped = groups >= 3 || (groups == 2 && widest > maxDigits)
        return if (shaped && total >= GROUPED_DIGITS_MIN && widest >= 3) end else -1
    }

    private const val GROUPED_DIGITS_MIN = 10

    private fun hasGrouped(s: String): Boolean {
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (!Character.isDigit(cp)) { i += Character.charCount(cp); continue }
            val date = dateEnd(s, i)
            if (date > 0) { i = date; continue }
            if (groupedEnd(s, i, LearnTuning.DIGIT_RUN_MAX) > 0) return true
            i = digitsEnd(s, i)
        }
        return false
    }

    private fun longestDigitRun(s: String): Int {
        var best = 0
        var run = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            run = if (Character.isDigit(cp)) run + 1 else 0
            if (run > best) best = run
            i += Character.charCount(cp)
        }
        return best
    }
}
