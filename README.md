# anztdroid

**Asisten AI pribadi untuk ponsel Android — satu bahasa: Indonesia.**

anztdroid adalah asisten yang tinggal di ponselmu: dia bisa diajak obrolan, dipanggil suaranya,
mengerjakan tugas di aplikasi yang benar-benar kamu pakai, mengendalikan ponsel, sampai menjalankan
program Linux. Seluruh antarmuka, jawaban asisten, dan notifikasinya dalam Bahasa Indonesia.

> Aplikasi pribadi — cukup satu file APK untuk semua HP, tersedia di [Releases](https://github.com/anztdree/anztdroid/releases).

---

## Yang bisa dilakukan

### Obrolan & suara
- Chat bergaya pesan dengan AI (pilih penyedia & model sendiri di Pengaturan)
- **Profil obrolan**: ganti nama & avatar asisten (logo bawaan, 8 preset emoji, atau unggah foto
  sendiri) dan atur nama Anda — avatar & nama kedua pihak tampil di layar obrolan, seperti
  sedang bertukar pesan dengan seseorang. Nama asisten juga mengganti sapaan di layar awal dan
  petunjuk pengetikan
- Suara: bicara langsung, voice call panggilan AI, plus **suara luring** (sherpa-onnx) yang tetap
  bekerja tanpa internet
- Asisten bisa minta konfirmasi sebelum aksi penting, dan menjelaskan kalau ada yang tidak jadi

### Kendali ponsel
- Telepon: panggil, baca status panggilan, panggilan suara AI
- SMS: **dibaca penuh**; kirim pesan lewat **WhatsApp** (tulis pesan → kirim via wa.me, nomor
  otomatis diubah 0 → 62; fallback ke WhatsApp Business/aplikasi lain)
- Kontak, kalender, foto & berkas, clipboard, lokasi, penggunaan aplikasi, pengaturan, notifikasi
- Aksesibilitas: baca layar, ketuk/geser/ketik di layar mana pun, takeover layar saat ditugaskan

### Otomasi & otak asisten
- Tugas multi-langkah: beri tujuan, asisten menyusun langkah, mengerjakan, dan melapor
- Tugas terjadwal & mode proaktif (pengingat, digest, briefing)
- Memori pribadi terenkripsi + pembelajaran dari percakapan
- Skills & knowledge: asisten bisa belajar prosedur baru dan menyimpan pengetahuan
- Workflow & checklist tersimpan, tugas berantai (chain)

### Lingkungan kerja
- **Sandbox Linux** lengkap (Alpine, Python 3, Node) — komputasi, berkas, dan skrip aman terisolasi
- Browser internal (bisa login situs, dibaca/dikendalikan asisten)
- Terminal penuh di dalam aplikasi
- MCP: jadi server MCP untuk klien lain, dan klien ke server MCP lain
- Perintah shell perangkat, dukungan root/Shizuku (opsional)

### Tampilan
- Mode **Ikuti sistem / Terang / Gelap** — bukan sekadar kulit gelap; tema terang dirancang
  setara dengan tema gelapnya
- 8 warna aksen (hijau brand, sian, biru, indigo, ungu, pink, teal, grafit) + aksen otomatis
  dari gambar latar
- Gambar latar (dari foto) dengan redup/buram/fokus
- Wordmark **anztdroid** dua warna (hijau + biru baja) di SEMUA tempat yang menyebut
  namanya — layar sambutan pertama, bar atas obrolan, drawer, panel asisten, panggilan,
  Tentang, sampai kalimat petunjuk — persis seperti di logo, bukan teks polos

---

## Pasang

1. Ambil APK terbaru di [Releases](https://github.com/anztdree/anztdroid/releases) —
   satu file `anztdroid-v<versi>-<build>-<commit>.apk`, pasang langsung (tersimpan di memori HP).
2. Buka **Pengaturan → Model**, isi API key penyedia AI pilihanmu.
3. Beri izin yang diminta (kontak/SMS/aksesibilitas tergantung fitur yang dipakai).
4. Untuk kirim pesan via WhatsApp, pastikan WhatsApp terpasang di HP yang sama.

Persyaratan: **Android 11 (API 29) atau lebih baru**. Suara luring & sandbox hanya jalan di **arm64**
(mayoritas HP sekarang); HP lain tetap bisa memakai fitur lainnya.

## Bangun sendiri

```bash
./gradlew :app:assembleRelease
# hasil: app/build/outputs/apk/release/app-release.apk
```

Butuh JDK 17. Setiap push ke `main` dibangun otomatis oleh GitHub Actions dan APK-nya dipasang di
Release resmi (tag release selalu mengikuti versi APK, satu APK terbaru saja; nama file memuat
versi + nomor build + hash commit).

## Rilis

- Rantai rilis: ubah `versionCode`/`versionName` di `app/build.gradle.kts` → push → CI jalan →
  APK baru menggantikan APK lama di release (selalu tinggal satu).
- Penandatanganan pakai tanda tangan debug agar APK bisa langsung dipasang tanpa konfigurasi tambahan.

## Struktur repo

| Folder | Isi |
|---|---|
| `app/` | Aplikasi Android (UI Compose, layanan, kendali ponsel, suara, browser, terminal) |
| `core/` | Mesin asisten (JVM murni): agent loop, memori, skills, knowledge, sandbox, MCP |
| `eval/` | Set tugas evaluasi |
| `docs/` | Dokumen proyek |
| `licenses/` | Catatan lisensi pihak ketiga |

## Catatan teknis singkat

- Data (memori, riwayat, kunci API) disimpan lokal dan terenkripsi di perangkat.
- Rootfs sandbox (59 MB, xz) dibongkar saat pemakaian pertama; didapat dari lingkungan runtime
  upstream yang tidak diubah — detail lisensinya dicantumkan di halaman **Lisensi** dalam aplikasi.
- Bahasa antarmuka **terkunci ke Bahasa Indonesia** (folder `values/`); pilihan bahasa lain sudah
  dihapus dari aplikasi dan dari per-atribut locale Android.
