plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    // Plugin manifest/registry untuk kotlinx.serialization (dependensi sudah ada di libs, core juga menggunakannya)
    alias(libs.plugins.kotlin.serialization)
}

// Nomor build di halaman Tentang: hash pendek commit saat ini; tanpa git (saat dikompilasi dari paket sumber) tulis dev
val gitHash: String = runCatching {
    providers.exec { commandLine("git", "rev-parse", "--short=7", "HEAD") }.standardOutput.asText.get().trim()
}.getOrNull()?.takeIf { it.isNotEmpty() } ?: "dev"

android {
    namespace = "com.anztdree.anztdroid"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.anztdree.anztdroid"
        minSdk = 29
        targetSdk = 35
        versionCode = 12
        versionName = "1.1.6"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GIT_HASH", "\"$gitHash\"")
        // Tanda Beta di nomor versi di halaman Tentang; ubah menjadi false saat rilis resmi
        buildConfigField("boolean", "BETA", "false")
        buildConfigField("boolean", "ADB_LOGS", "false")
    }

    // Program sandbox hanya versi arm64 (jniLibs/arm64-v8a); APK tidak terbatas pada ABI, perangkat lain tetap terinstal dan menampilkan "Perangkat ini tidak mendukung sandbox".
    // Program sandbox harus dieksekusi langsung dari nativeLibraryDir, saat instalasi harus diekstrak ke disk
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // Pengenalan offline (sherpa-onnx AAR) hanya menggunakan arm64-v8a; library untuk arsitektur lain di dalam AAR tidak dimasukkan ke APK, perangkat lain menampilkan "Perangkat ini tidak mendukung pengenalan offline".
            // Dikecualikan berdasarkan awal nama file (library sherpa/onnxruntime yang ditambahkan di versi berikutnya juga dikecualikan); tidak mengecualikan seluruh direktori, library lain seperti ML Kit tetap membawa arsitektur ini
            excludes += listOf("armeabi-v7a", "x86", "x86_64").flatMap { abi -> listOf("lib/$abi/libsherpa-onnx*.so", "lib/$abi/libonnxruntime*.so") }
        }
    }

    // Satu APK untuk semua perangkat (rilis pribadi): tidak ada pemisahan ABI, hasilnya tunggal app-release.apk.
    // Runtime yang dibawa (assets/runtime/rootfs.tar.xz, dihasilkan oleh tools/sandbox/build-runtime.py) sudah dalam format xz, tidak dikompresi lagi
    androidResources { noCompress += "xz" }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Set tugas evaluasi (di direktori root repositori eval/tasks) dimasukkan ke assets paket uji, pengujian di perangkat nyata membaca soal dari sana
    sourceSets.getByName("androidTest").assets.srcDir(rootProject.file("eval/tasks"))

    buildTypes {
        // anztdroid: rilis CI pakai tanda tangan debug agar APK langsung bisa dipasang
        // (rantai rilis anztdroid sejak awal memakai skema ini, data pemilik tetap aman).
        getByName("release") {
            signingConfig = signingConfigs.getByName("debug")
        }
        // Saat verifikasi di perangkat nyata, dipasang berdampingan, versi rilis dan data pengguna dipertahankan; build identifier default tidak berubah.
        if (providers.gradleProperty("devInstall").isPresent) getByName("debug") {
            applicationIdSuffix = ".dev"
            resValue("string", "app_name", "anztdroid Dev")
        }
        // Paket untuk melihat kelancaran: tidak bisa di-debug seperti versi rilis (build debug tidak melakukan pra-kompilasi, antarmuka lebih lambat beberapa kali lipat, perasaan tidak valid),
        // menggunakan tanda tangan debug lokal, bisa menimpa build debug dan mempertahankan datanya; bisa diambil sampel oleh alat performa. ./gradlew :app:assemblePerf
        create("perf") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isProfileable = true
            matchingFallbacks += "release"
            // Perbandingan gesekan di perangkat nyata juga menggunakan paket yang dioptimalkan, masih menimpa versi .dev uji dan mempertahankan datanya.
            if (providers.gradleProperty("devInstall").isPresent) {
                applicationIdSuffix = ".dev"
                resValue("string", "app_name", "anztdroid Dev")
            }
        }
        // Paket pemeriksaan log lokal: dipasang berdampingan, memungkinkan adb run-as, saat startup pertama langsung merekam Trace detail.
        create("logs") {
            initWith(getByName("perf"))
            applicationIdSuffix = ".logs"
            versionNameSuffix = "-logs"
            isDebuggable = true
            isProfileable = false
            resValue("string", "app_name", "anztdroid Logs")
            buildConfigField("boolean", "ADB_LOGS", "true")
            matchingFallbacks += "release"
        }
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core"))
    implementation(libs.protobuf.lite)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.window)
    implementation(libs.androidx.webkit)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.xz)
    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    // Keduanya model pengenalan diinstal bersama APK; penggunaan pertama tidak bergantung pada Play Service untuk mengunduh.
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.recognition.chinese)
    // Kode QR binding WeChat hanya dikodekan secara lokal, tidak memanggil layanan gambar online.
    implementation(libs.zxing.core)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    // Pengenalan suara offline: sherpa-onnx 2.0.3 (static link onnxruntime), tidak di Maven, ditempatkan di app/libs, nilai verifikasi lihat di app/libs/README.md
    implementation(files("libs/sherpa-onnx-2.0.3-static.aar"))
    // Adegan Kantor 3D penuh (GPU): Filament + pemuat glTF untuk model kantor/orang (versi pasangan harus sama).
    // 1.75.1 = versi terbaru yang masih bisa dikompilasi dengan compileSdk 36; mulai 1.76.0 AAR menuntut
    // minCompileSdk 37 sehingga checkReleaseAarMetadata gagal (penyebab CI merah di P73/P73b).
    implementation("com.google.android.filament:filament-android:1.75.1")
    implementation("com.google.android.filament:gltfio-android:1.75.1")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    // Kontrak path sandbox (testFixtures dari core): AndroidSandbox dijalankan dengan set yang sama di JVM dan perangkat nyata
    testImplementation(testFixtures(project(":core")))
    androidTestImplementation(testFixtures(project(":core")))

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    // Versi transmisi lama BOM Compose di Android 17 memanggil InputManager.getInstance yang sudah dihapus.
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.junit)
}

// Test JVM hanya dijalankan di debug: kode di release/perf/logs sama dengan debug, dikompilasi dan dijalankan sekali saja hanya berulang (hanya :app:test saja sudah kehabisan memori)
androidComponents {
    beforeVariants { variant -> if (variant.buildType != "debug") variant.enableUnitTest = false }
}

// LicensesTest membaca THIRD_PARTY_NOTICES.md di repositori: agar menjadi bagian dari penentuan kenaikan uji
tasks.withType<Test>().configureEach {
    inputs.file(rootProject.file("licenses/THIRD_PARTY_NOTICES.md")).withPropertyName("thirdPartyNotices")
}
