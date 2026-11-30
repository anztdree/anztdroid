# MERGING — anztdroid dibangun dari BASE MIKA (master plan, status live)

> **MERGING** = istilah resmi proses membuat anztdroid dari Mika (github.com/wangzan101/mika,
> repositori rujukan yang sudah dibedah total di `docs/MIKA-CAPABILITY-MAP.md`).
>
> **KEPUTUSAN FINAL PAK (menggantikan semua pendekatan lama):**
> **BASE = MIKA UTUH.** Bukan port per-fitur, bukan imitasi — kode sumber Mika
> (modul `:app` + `:core`, ~2.800+ file Kotlin, sandbox Linux, suara luring,
> browser, semua) DIJADIKAN dasar proyek anztdroid, lalu **Mika-lah yang dimodif**
> menjadi anztdroid. Fitur Mika **tidak ada yang dikurangi**; yang dilakukan adalah
> menambah dan menyesuaikan, termasuk tampilan.
>
> Dokumen pendamping: `docs/MIKA-CAPABILITY-MAP.md` (kamus hasil bedah Mika).

---

## STATUS SAAT INI — BASE MIKA + VISUAL anztdroid (siklus P58, versionCode 17, repo anztdree/anztdroid)

### Yang menjadi dasar (80%+ mesin Mika, utuh tanpa dikurangi)
- Proyek Gradle Mika lengkap: `settings.gradle.kts` (`:core` + `:app`), wrapper 8.11.1,
  AGP 8.7.3 / Kotlin 2.1.20, version catalog Mika.
- `:core` — mesin JVM Mika: skema pesan netral, adaptor semua provider, agent loop,
  memori & pembelajaran, knowledge/skills, sandbox kontrak, prompt-as-resource, trace, verb.
- `:app` — aplikasi Android Mika lengkap: chat, suara (daring + sherpa-onnx luring),
  voice call, browser internal, terminal, MCP, workflow, task/proactive/teach,
  kendali ponsel (shell helper + aksesibilitas), foto/berkas/kalender/kesehatan,
  backup/ekspor, sandbox Linux (rootfs), dan seluruh sisanya.
- Aset berat Mika: `rootfs.tar.xz` (57 MB, runtime sandbox), `sherpa-onnx AAR` (39 MB,
  suara luring arm64), model ML Kit, i18n 14 bahasa.

### Modif anztdroid di atas base Mika (20% penyesuaian + tambahan)
| # | Modif | Detail |
|---|---|---|
| 1 | Identitas | `applicationId`/`namespace` `com.anztdree.anztdroid`; nama app **anztdroid**; root project "anztdroid"; repo pindah ke github.com/anztdree/anztdroid (repo bersih, TIDAK dicampur next.js/bun) |
| 2 | Paket | `com.wangzan101.mika(.core)` → `com.anztdree.anztdroid(.core)` penuh (kode, AIDL, manifest, baseline-prof, snapshot); kelas `Mika*` → `Anztdroid*` (AnztdroidApp, AnztdroidAccessibilityService, dst.); binary `libmikarun.so` → `libanztdroid.so`, script `sandbox/mika` → `sandbox/anztdroid` |
| 3 | Branding UI | string semua bahasa "Mika" → "anztdroid"; ikon launcher dari **logo repo ANZTDROID** (robot hijau; adaptif + monochrome + legacy + round + ikon notifikasi glyph putih); logo penuh tampil di halaman Welcome/Tentang; halaman Tentang menunjuk repo anztdroid, cek pembaruan via Release anztdroid |
| 4 | **VISUAL DALAM (P58)** | tema gelap HUD navy: latar `#0B1119`, kartu `#121B27`, gelembung jawab `#1B2941` — bukan lagi abu-abu gelap; aksen default **hijau neon** (+ opsi sian) sesuai logo, opsi lama tetap ada; **default tampilan = GELAP**; tipografi bundel: Orbitron (judul/angka besar), Rajdhani (judul seksi), Exo 2 (isi), Share Tech Mono (label mikro), JetBrains Mono (data teknis); boot tanpa kilatan putih (window bg navy di mode terang & gelap); chart hijau/sian/oranye |
| 5 | Bahasa | i18n Mika dipertahankan; perangkat Indonesia otomatis tampil Bahasa Indonesia (`values-in` + `AppLanguage.Indonesian`) |
| 6 | **Merging pesan** | `CommsData.send()` dibuat ulang: **tulis pesan + kirim lewat WhatsApp** (wa.me, nomor 0→62 otomatis, isi pesan terisi, fallback WhatsApp Business/lainnya) — keputusan pemilik: bukan SMS langsung. Kembaca SMS tetap jalan (kode verifikasi dkk.) |
| 7 | Rilis | versionCode 17 / versionName 2.0.0, BETA mati; release CI ditandatangani debug agar langsung terpasang; CI keluarkan APK universal + arm64 ke Release **v2.0.0** |
| 8 | Rencana | wireless debugging TIDAK dihapus dari base (fitur Mika tidak boleh dikurangi); perangkat anztdroid memakai jalur setup Mika seperti bawaan |

### Rantai rilis (tetap sama)
bump versionCode → commit+push → CI "Build anztdroid APK" → APK menempel di Release **v2.0.0**
(nama file `anztdroid-v{versi}-{code}-{sha}.apk` + varian `-arm64`).

---

## SEJARAH PENDEKATAN LAMA (sudah DIGANTIKAN di atas; disimpan agar tidak diulang)
- ~~P55/M1: KeyPool versi kecil port ke app anztdroid lama (commit abbdf7d, v15)~~ — tambalan kecil,
  ditolak Pak: "bedanya apa sama yang sebelumnya".
- ~~P56: salin modul mesin Mika ke dalam app anztdroid lama (commit 4764416..4b3060f)~~ — masih
  bentuk "port ke badan lama", ditolak Pak: **"base pakai mika!! mika yg di modif!!"**.
  Kode app anztdroid lama (`android-app/`) sudah dihapus dari repo; satu-satunya badan app
  sekarang adalah base Mika yang dimodif.
