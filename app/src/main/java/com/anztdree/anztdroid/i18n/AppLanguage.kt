package com.anztdree.anztdroid.i18n

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.icu.util.ULocale
import java.util.Locale

/**
 * Bahasa antarmuka anztdroid: terkunci ke Bahasa Indonesia.
 *
 * Seluruh teks antarmuka hanya tersedia dalam Bahasa Indonesia (folder `values/`), jadi
 * pilihan bahasa lain sudah dihapus: bahasa sistem apapun, app selalu tampil Indonesia.
 * Enum tetap memuat daftar bahasa lama supaya kode yang menyebut entri tertentu
 * (suara, panggilan, pemulihan backup) tetap ter-compile; semuanya dinormalkan ke [Indonesian].
 */
enum class AppLanguage(val tag: String?, val speechTag: String?) {
    System(null, null),
    SimplifiedChinese("zh-Hans", "zh-CN"),
    TraditionalChinese("zh-Hant", "zh-TW"),
    Arabic("ar", "ar-MA"),
    Persian("fa", "fa-IR"),
    English("en", "en-US"),
    Japanese("ja", "ja-JP"),
    Korean("ko", "ko-KR"),
    Spanish("es", "es-ES"),
    Portuguese("pt", "pt-BR"),
    Russian("ru", "ru-RU"),
    Indonesian("id", "id-ID"),
    Turkish("tr", "tr-TR"),
    Vietnamese("vi", "vi-VN");

    /** Kode bahasa (tanpa aksara dan wilayah). */
    val language: String? get() = tag?.let { Locale.forLanguageTag(it).language.let(::modernCode) }

    companion object {
        private const val PREFS = "app_language"
        private const val KEY_PROMPTED = "language_prompted"

        fun hasPrompted(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PROMPTED, false)

        fun markPrompted(context: Context) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_PROMPTED, true).apply()
        }

        /** Bahasa yang berlaku saat ini: selalu Bahasa Indonesia (satu-satunya bahasa app). */
        fun current(context: Context): AppLanguage = Indonesian

        /** Bahasa efektif untuk suara, notifikasi, dan pesan: selalu Bahasa Indonesia. */
        fun resolved(context: Context): AppLanguage = Indonesian

        fun fromTag(tag: String?): AppLanguage = fromTag(tag) { ULocale.addLikelySubtags(ULocale.forLanguageTag(it)).script }

        internal fun fromTag(tag: String?, likelyScript: (String) -> String): AppLanguage {
            if (tag.isNullOrEmpty()) return Indonesian
            val l = Locale.forLanguageTag(tag)
            val code = modernCode(l.language)
            if (code == "zh") return if (l.script.ifEmpty { likelyScript(tag) } == "Hant") TraditionalChinese else SimplifiedChinese
            return entries.firstOrNull { it.tag != null && it.language == code } ?: Indonesian
        }

        /** Android memakai kode lama untuk beberapa bahasa (Indonesia = in, Ibrani = iw…); samakan ke kode kini. */
        internal fun modernCode(language: String): String = when (language) {
            "in" -> "id"
            "iw" -> "he"
            "ji" -> "yi"
            else -> language
        }

        /** Mengubah bahasa: tidak ada lagi pilihan lain, selalu Indonesia; bangun ulang antarmuka. */
        fun set(context: Context, language: AppLanguage) {
            markPrompted(context)
            applyDefaultLocale(context)
            context.activity()?.recreate()
        }

        /** Pemulihan backup: bahasa tidak diubah lagi (app selalu Indonesia). */
        fun restoreTag(context: Context, tag: String?) = Unit

        /** Saat app dimulai: Locale default proses diarahkan ke Indonesia (format tanggal, angka). */
        fun applyDefaultLocale(context: Context) {
            Locale.setDefault(Locale.forLanguageTag("id-ID"))
        }

        /** Context pembangun antarmuka: tidak perlu dibungkus lagi, langsung pakai base. */
        fun wrap(base: Context): Context = base

        /** Resource untuk mengambil teks di luar antarmuka: resource default app sudah Indonesia. */
        fun resources(app: Context): Resources = app.resources

        private fun Context.activity(): Activity? {
            var c: Context? = this
            while (c is ContextWrapper) {
                if (c is Activity) return c
                c = c.baseContext
            }
            return null
        }
    }
}
