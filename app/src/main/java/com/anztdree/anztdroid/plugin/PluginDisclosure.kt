package com.anztdree.anztdroid.plugin

/**
 */
data class PluginDisclosure(val tools: List<Pair<String, String>>, val rewritesPrompt: Boolean)

fun PluginManifest.disclosure(): PluginDisclosure = PluginDisclosure(
    tools = tools.map { it.name to (it.risk ?: "read") },
    rewritesPrompt = promptTransform != null,
)

val DEFAULT_PERSONA_CONF: String = """
    # Konfigurasi penulisan ulang prompt. Berlaku untuk tugas berikutnya.
    # prefix / suffix: Mengelilingi seluruh sistem prompt (masing-masing satu baris)
    # replace: Satu baris per entri, format  teks lama=>teks baru  (cocok literal, bukan regex)
    # Tambahkan [nama model] di awal baris hanya untuk model tersebut, contoh [claude]prefix=…
    #
    # Contoh: Berikan kesimpulan dulu
    # prefix=Berikan kesimpulan dulu, kemudian berikan alasan. Untuk hal yang tidak pasti, katakan tidak tahu, jangan belok-belok.
    #
    # Contoh: Hapus kalimat tetap
    # replace=You are anztdroid, the user's personal assistant on their phone.=>You are anztdroid.
    #
    # Contoh: Tambahkan aturan
    # suffix=Jawaban sebaiknya dalam tiga kalimat, kecuali pengguna meminta detail.
""".trimIndent()
