package com.anztdree.anztdroid.core.learn.memory

import com.anztdree.anztdroid.core.run.record.Redactor
import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDate

/**
 */
object SensitiveFilter {
    private const val KEYWORDS =
        "支付密码|密码|口令|验证码|校验码|动态码|安全码|安全问题|" +
            "(?<![A-Za-z])(?:password|passcode|passwd|cvv|cvc|verification code|security code|security question|one-time code|kata sandi|sandi|kode verifikasi|kode keamanan|kode akses|kode rahasia)(?![A-Za-z])"
    private const val DIGIT_KEYWORDS = "(?<![A-Za-z])(?:pin|otp)(?![A-Za-z])"
    private const val GAP = "[\\s:：=,，是为叫]{0,4}(?:(?:is|was|are|adalah|yaitu|ialah)\\s+)?"
    private const val OWNER = "\\s*(?:就是|是|为|adalah)(?:\\s*(?:my|milik\\s*(?:saya|ku)))?\\s*(?:我的|我|用户的|saya|ku)?\\s*"

    private val KEYWORD_RULES = listOf(
        Regex("(?:$KEYWORDS)$GAP[A-Za-z0-9]{4,}", RegexOption.IGNORE_CASE),
        Regex("(?<![A-Za-z0-9])[A-Za-z0-9]{4,}$OWNER(?:$KEYWORDS)", RegexOption.IGNORE_CASE),
        Regex("$DIGIT_KEYWORDS$GAP[0-9]{4,}", RegexOption.IGNORE_CASE),
        Regex("(?<![A-Za-z0-9])[0-9]{4,}$OWNER$DIGIT_KEYWORDS", RegexOption.IGNORE_CASE),
    )
    private val ID_NUMBER = Regex("(?<![0-9])[1-9][0-9]{16}[0-9Xx](?![0-9A-Za-z])")
    private val CARD_LIKE = Regex("(?<![0-9])[0-9](?:[ -]?[0-9]){12,18}(?![0-9])")
    private val SPACES = Regex("\\s+")
    private val ID_WEIGHTS = intArrayOf(7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2)
    private const val ID_CHECK = "10X98765432"

    fun hit(text: String): String? {
        val t = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val compact = SPACES.replace(t, "")
        return when {
            Redactor.text(t) != t -> "api_key"
            ID_NUMBER.findAll(t).any { validId(it.value) } -> "id_number"
            CARD_LIKE.findAll(t).any { luhn(it.value.filter(Char::isDigit)) } -> "card_number"
            KEYWORD_RULES.any { it.containsMatchIn(t) || it.containsMatchIn(compact) } -> "password"
            else -> null
        }
    }

    private fun validId(id: String): Boolean {
        val birth = try {
            LocalDate.of(id.substring(6, 10).toInt(), id.substring(10, 12).toInt(), id.substring(12, 14).toInt())
        } catch (e: DateTimeException) {
            return false
        }
        if (birth.year < 1900) return false
        val sum = (0 until 17).sumOf { (id[it] - '0') * ID_WEIGHTS[it] }
        return ID_CHECK[sum % 11] == id[17].uppercaseChar()
    }

    private fun luhn(digits: String): Boolean {
        if (digits.length !in 13..19) return false
        var sum = 0
        digits.reversed().forEachIndexed { i, c ->
            var d = c - '0'
            if (i % 2 == 1) { d *= 2; if (d > 9) d -= 9 }
            sum += d
        }
        return sum % 10 == 0
    }
}
