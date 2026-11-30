package com.anztdree.anztdroid.about.ui

import com.anztdree.anztdroid.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.anztdree.anztdroid.ui.components.FooterNote
import com.anztdree.anztdroid.ui.components.GroupCard
import com.anztdree.anztdroid.ui.components.GroupLabel
import com.anztdree.anztdroid.ui.components.ListRow
import com.anztdree.anztdroid.ui.components.AnztdroidCard
import com.anztdree.anztdroid.ui.components.SubPage
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import com.anztdree.anztdroid.settings.ui.models.use

object Licenses {
    data class Entry(val name: String, val license: String, val note: String)

    const val GPL_SOURCE_OFFER =
        "PRoot (GPL-2.0-or-later) dan talloc (LGPL-3.0-or-later) disertakan sebagai program terpisah di dalam paket instalasi anztdroid; anztdroid tidak menautkannya." +
            "Kode sumber lengkapnya, patch anztdroid, dan skrip kompilasinya tersedia di halaman rilis proyek upstream (Mika), dengan nama berkas mika-<versi>-gpl-sources.tar.gz;" +
            "alamat sumber, nilai checksum, patch, dan skrip kompilasi juga ada di folder tools/sandbox/ pada repositori sumber, sehingga bisa dikompilasi ulang sendiri."

    const val RUNTIME_NOTE =
        "Sistem untuk menjalankan Python, Node, dan program lain disertakan di dalam paket instalasi anztdroid, berasal dari Alpine Linux 3.22; daftar paket dan lisensinya ada di bawah." +
            "Kode sumber paket berlisensi GPL, LGPL, dan MPL (resep build Alpine dan sumber upstreamnya) juga tersedia di berkas mika-<versi>-gpl-sources.tar.gz pada rilis upstream."

    fun runtimePackages(json: String): List<Entry> =
        Json.parseToJsonElement(json).jsonObject.getValue("packages").jsonArray.map { e ->
            val o = e.jsonObject
            fun f(k: String) = o[k]?.jsonPrimitive?.content.orEmpty()
            Entry(f("name"), f("license"), "Versi ${f("version")}. ${f("url")}")
        }

    val ENTRIES = listOf(
        Entry("anztdroid", "Apache-2.0", "anztdroid sendiri, termasuk peluncur lingkungan runtime, perintah anztdroid di dalamnya, dan skrip skill. Teks lengkap lisensi ada di bagian atas halaman ini."),
        Entry("PRoot", "GPL-2.0-or-later", "Lingkungan untuk menjalankan Python, Node, dan program lain; versi 5.4.0 dengan satu patch (mengakhiri semua proses anak saat PRoot keluar). $GPL_SOURCE_OFFER"),
        Entry("talloc", "LGPL-3.0-or-later", "Versi 2.4.3, tanpa perubahan, ditautkan statis ke dalam program PRoot. Bisa ditautkan ulang dengan sumber dan skrip dari tools/sandbox/."),
        Entry("Apache Commons Compress", "Apache-2.0", "Membongkar lingkungan runtime bawaan saat pertama kali dijalankan. Copyright 2002-2025 The Apache Software Foundation."),
        Entry("Apache Commons Codec", "Apache-2.0", "Dependensi Apache Commons Compress. Copyright 2002-2025 The Apache Software Foundation."),
        Entry("Apache Commons IO", "Apache-2.0", "Dependensi Apache Commons Compress. Copyright 2002-2025 The Apache Software Foundation."),
        Entry("Apache Commons Lang", "Apache-2.0", "Dependensi Apache Commons Compress. Copyright 2001-2025 The Apache Software Foundation."),
        Entry("Kotlin Standard Library", "Apache-2.0", "kotlin-stdlib 2.1.20 dan lainnya, serta JetBrains annotations 23.0.0. https://kotlinlang.org/"),
        Entry("kotlinx.coroutines", "Apache-2.0", "Versi 1.9.0. https://github.com/Kotlin/kotlinx.coroutines"),
        Entry("kotlinx.serialization", "Apache-2.0", "Versi 1.7.3. https://github.com/Kotlin/kotlinx.serialization"),
        Entry("OpenTelemetry", "Apache-2.0", "Definisi pesan OTLP untuk trace terperinci. https://opentelemetry.io/"),
        Entry("Protocol Buffers", "BSD-3-Clause", "Encoding Protobuf untuk trace terperinci. https://protobuf.dev/"),
        Entry("OkHttp", "Apache-2.0", "Versi 4.12.0, untuk mengakses API model. https://square.github.io/okhttp/"),
        Entry("Okio", "Apache-2.0", "Versi 3.6.0, dependensi OkHttp. https://github.com/square/okio/"),
        Entry("AndroidX (termasuk Jetpack Compose)", "Apache-2.0", "Compose 1.7.6, Material3 1.3.1, Activity 1.9.3, Lifecycle 2.8.3, Core 1.13.1, WebKit 1.12.1, dan pustaka komponen UI serta sistem lainnya. https://developer.android.com/jetpack/androidx"),
        Entry("Guava ListenableFuture (dibawa oleh AndroidX)", "Apache-2.0", "listenablefuture 1.0. https://github.com/google/guava"),
        Entry("scrcpy", "Apache-2.0", "Cara mengambil konteks sistem sebagai shell meniru scrcpy; sumber berkas terkait mencantumkan asalnya di kepala berkas."),
        Entry("Implementasi panggilan (calls/)", "Apache-2.0", "Fitur panggilan (memanggil, menjawab, mengakhiri, AI menjawab, ambil alih manual, jembatan audio PCM, klien suara realtime) digabungkan di bawah lisensi Apache-2.0; suara realtime lewat antarmuka WebSocket Volcengine."),
        Entry("Alpine Linux", "Lisensi masing-masing paket", RUNTIME_NOTE),
        Entry("XZ for Java", "0BSD", "Versi 1.10, mengekstrak lingkungan runtime bawaan saat pertama kali dijalankan. https://tukaani.org/xz/java.html"),
        Entry("ZXing", "Apache-2.0", "Versi 3.5.3, membuat kode QR lokal di perangkat. https://github.com/zxing/zxing"),
        Entry("commonmark-java", "BSD-2-Clause", "Versi 0.30.1 (dengan ekstensi tabel dan strikethrough), mengurai Markdown pada jawaban menjadi struktur untuk ditampilkan. Copyright (c) 2015, Atlassian Pty Ltd. https://github.com/commonmark/commonmark-java"),
        Entry("xterm.js", "MIT", "Versi 5.5.0 (dan @xterm/addon-fit 0.10.0), emulator terminal di halaman terminal. https://github.com/xtermjs/xterm.js"),
        Entry("Shizuku API", "Apache-2.0", "Versi 13.1.5 (api dan provider), hanya mengikat layanan asisten lokal lewat API resmi saat Shizuku terpasang, berjalan, dan sudah diberi izin. https://github.com/RikkaApps/Shizuku-API"),
        Entry("Logo merek layanan MCP (mcp/mcp-logos.json)", "CC0 1.0", "Bentuk ikon garis luar merek di halaman katalog/daftar/kelola layanan berlisensi CC0 1.0; logo masing-masing merek tetap milik pemegang mereknya, hanya dipakai sebagai penanda layanan yang bisa terhubung."),
        Entry("Set pelengkap logo merek layanan MCP (mcp/mcp-logos.json)", "MIT", "Lobe Icons versi 1.106.0, melengkapi logo monokrom layanan AI/pencarian yang belum ada di entri sebelumnya. Copyright (c) 2023 LobeHub. https://github.com/lobehub/lobe-icons"),
        Entry("sherpa-onnx", "Apache-2.0", "Versi 2.0.3 (AAR dengan ONNX Runtime yang ditautkan statis, hanya arm64-v8a), pengenalan suara luring di perangkat. https://github.com/k2-fsa/sherpa-onnx"),
        Entry("ONNX Runtime", "MIT", "Ditautkan statis oleh sherpa-onnx, mesin inferensi untuk pengenalan luring. Copyright (c) Microsoft Corporation. https://github.com/microsoft/onnxruntime"),
        Entry("SenseVoice Small (paket suara pengenalan luring)", "FunASR Model License 1.1", "Tidak disertakan di dalam paket instalasi; tersimpan di ponsel setelah paket suara diunduh. FunAudioLLM (Tongyi Lab, Alibaba Group). https://github.com/FunAudioLLM/SenseVoice"),
        Entry("Dolphin Base (paket suara pengenalan luring)", "Apache-2.0", "Tidak disertakan di dalam paket instalasi; tersimpan di ponsel setelah paket suara diunduh. Copyright 2025 DataoceanAI. https://github.com/DataoceanAI/Dolphin"),
        Entry("Whisper (paket suara pengenalan luring)", "MIT", "Tidak disertakan di dalam paket instalasi; tersimpan di ponsel setelah paket suara diunduh. Copyright (c) 2022 OpenAI. https://github.com/openai/whisper"),
        Entry("models.dev", "MIT", "Data model bawaan (konteks, gambar, pemanggilan alat, berpikir) dibuat dari datanya. Copyright (c) 2025 models.dev. https://models.dev"),
    )
}

/**
 */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val licenseText = remember {
        runCatching { context.assets.open(LICENSE_ASSET).use { it.readBytes().decodeToString() } }.getOrDefault("")
    }
    val runtime = remember {
        runCatching { context.assets.open("runtime/packages.json").use { Licenses.runtimePackages(it.readBytes().decodeToString()) } }
            .getOrDefault(emptyList())
    }
    val thirdParty = Licenses.ENTRIES.filter { it.name != "anztdroid" } + runtime
    SubPage(AboutCopy.LICENSE_TITLE, onBack) {
        if (licenseText.isNotEmpty()) {
            AnztdroidCard(Modifier.padding(bottom = 12.dp).testTag("license-text")) {
                Text(
                    licenseText.trimEnd(), Modifier.padding(16.dp),
                    style = AnztdroidType.Micro.copy(fontFamily = FontFamily.Monospace),
                    color = AnztdroidTheme.colors.ink2,
                )
            }
        }
        GroupLabel(stringResource(R.string.licenses_third_party, thirdParty.size))
        GroupCard {
            thirdParty.forEachIndexed { i, e ->
                Column {
                    ListRow(null, e.name, e.license, first = i == 0)
                    Text(e.note, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), style = AnztdroidType.Hint, color = AnztdroidTheme.colors.ink2)
                }
            }
        }
        FooterNote(stringResource(R.string.licenses_footer))
    }
}

private const val LICENSE_ASSET = "licenses/Apache-2.0.txt"
