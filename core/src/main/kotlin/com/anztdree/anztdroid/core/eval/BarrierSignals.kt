package com.anztdree.anztdroid.core.eval

/**
 */
object BarrierSignals {
    private val SIGNALS = mapOf(
        "login" to listOf(
            "Dapatkan kode verifikasi", "Kirim kode verifikasi", "Kode verifikasi SMS", "Silakan masukkan kata sandi", "Login dengan kata sandi", "Login dengan kode verifikasi", "Login dengan nomor telepon", "Login dengan QR",
            "Login ulang", "Selamat datang", "Lihat setelah login", "sign in", "log in",
        ),
        "captcha" to listOf("Verifikasi manusia-mesin", "Verifikasi keamanan", "Verifikasi slider", "Geser slider", "Silakan selesaikan verifikasi", "Verifikasi Anda adalah manusia", "captcha", "verifikasi Anda adalah manusia", "bukan robot"),
    )

    fun shows(kind: String, texts: List<String>): Boolean {
        val words = SIGNALS[kind] ?: return false
        val text = texts.joinToString("\n").lowercase()
        return words.any { it in text }
    }
}
