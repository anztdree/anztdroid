# Bangun & Rilis anztdroid

## Bangun lokal

```bash
./gradlew :app:assembleRelease        # satu APK universal
./gradlew :app:assembleDebug          # APK debug
./gradlew :core:test                  # unit test mesin (JVM)
```

- Wajib JDK 17; compileSdk 36, minSdk 29, targetSdk 35.
- Hasil release: satu APK untuk semua perangkat, dihasilkan GitHub Actions dan diunggah sebagai asset rilis (nama file memuat versi, nomor build, dan hash commit).
- Rilis ditandatangani dengan tanda tangan debug agar bisa langsung dipasang.

## Rantai rilis (GitHub Actions)

1. Ubah `versionCode` (+1) dan `versionName` di `app/build.gradle.kts`.
2. Commit & push ke `main`.
3. Workflow `.github/workflows/build-android.yml` berjalan otomatis:
   - bangun `:app:assembleRelease`,
   - geser tag `v2.1.0` ke commit terbaru yang lulus,
   - hapus APK lama di release, unggah APK baru dengan nama unik:
     `anztdroid-v<versionName>-<versionCode>-<sha7>.apk`,
   - perbarui catatan rilis (cap waktu WIB, versi, commit, ukuran).
4. APK siap diunduh dari halaman [Releases](https://github.com/anztdree/anztdroid/releases).

Aturan penting: **selalu hanya satu APK** di release — build terbaru menggantikan yang lama
(nama file berubah tiap build, jadi gampang cek ada versi baru atau tidak).

## Catatan versi

- versionCode harus naik terus agar pemasangan menimpa versi lama tanpa kehilangan data.
- `applicationId` = `com.anztdree.anztdroid` — jangan diubah, supaya update pasang-menimpa.
