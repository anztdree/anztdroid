package com.anztdree.anztdroid.core.eval

/**
 */
object BarrierSignals {
    private val SIGNALS = mapOf(
        "login" to listOf(
            "获取验证码", "发送验证码", "短信验证码", "请输入密码", "密码登录", "验证码登录", "手机号登录", "扫码登录",
            "重新登录", "欢迎登录", "登录后查看",
            "masukkan kata sandi", "login dengan kata sandi", "masuk dengan kata sandi", "login dengan kode verifikasi",
            "login dengan nomor telepon", "masuk dengan nomor telepon", "kode verifikasi", "kirim kode verifikasi",
            "pindai kode qr", "login ulang", "masuk ulang", "login untuk melihat", "masuk untuk melihat",
            "sign in", "log in",
        ),
        "captcha" to listOf(
            "人机验证", "安全验证", "滑块验证", "拖动滑块", "请完成验证", "验证您是真人",
            "verifikasi keamanan", "verifikasi manusia", "bukan robot", "geser untuk verifikasi", "seret untuk verifikasi",
            "captcha", "verify you are human", "not a robot",
        ),
    )

    fun shows(kind: String, texts: List<String>): Boolean {
        val words = SIGNALS[kind] ?: return false
        val text = texts.joinToString("\n").lowercase()
        return words.any { it in text }
    }
}
