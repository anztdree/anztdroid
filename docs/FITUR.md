# Peta Fitur anztdroid

Daftar lengkap kemampuan yang ada di dalam aplikasi. Semua fitur ini aktif di APK rilis.

## Mesin & otak
- **Agent loop**: rencana → eksekusi → cek hasil → lapor; bisa bertanya kalau ada keputusan penting
- **Tugas terjadwal** (sekali, harian, mingguan) dan **mode proaktif** (pengingat, digest, briefing pagi)
- **Memori pribadi terenkripsi**: fakta tentang pengguna, preferensi, riwayat tugas
- **Pembelajaran**: asisten mengekstrak pelajaran dari percakapan (teach mode)
- **Skills**: prosedur yang disimpan & bisa dijalankan ulang, termasuk skrip di sandbox
- **Knowledge**: pengetahuan per-aplikasi/situs (langkah, elemen, trik) yang tumbuh dari penggunaan
- **KeyPool**: multi-kunci multi-penyedia, rotasi otomatis (429 = jeda, 401/403 = kunci dimatikan)

## Suara
- STT/TTS daring (penyedia bisa dipilih) + **luring** sherpa-onnx (SenseVoice/Dolphin/Whisper)
- **Voice call**: panggilan telepon dijawab AI (jembatan audio PCM, realtime)
- **Voice interaction**: interaksi cepat dari kapsul/layar kunci
- Wake/gating: bicara saat tugas berjalan tanpa menabrak narasi

## Pesan & komunikasi
- **Kirim pesan via WhatsApp**: `sms_send` menulis pesan lalu membuka wa.me dengan nomor
  ternormalisasi (0 → 62), fallback com.whatsapp → com.whatsapp.w4b → intent generik
- **Baca SMS utuh**: inbox, OTP login terkontrol (login kode verifikasi lewat SMS)
- Kontak, kalender, telepon (state, dial, answer, hangup, takeover)

## Kendali ponsel
- Shell perangkat + **aksesibilitas**: snapshot UI, ketuk/geser/ketik, dialog, gestur multi-sentuh
- **Takeover layar**: layar virtual untuk tugas, ponsel tetap bisa dipakai
- Foto/berkas/clipboard/lokasi/penggunaan aplikasi/pengaturan/notifikasi
- Root ops (opsional) dan Shizuku (opsional)

## Lingkungan kerja
- **Sandbox Linux** (Alpine 3.22, Python 3, Node): rootfs dibongkar saat pertama pakai,
  jaringan bisa on/off, `/workspace` untuk berkas, `anztdroid phone/share/progress` untuk bridging
- **Browser internal**: Chromium, bisa login situs, dijalankan/dibaca asisten, situs favorit
- **Terminal**: xterm.js penuh di aplikasi
- **MCP**: server Streamable HTTP + klien ke server lain, katalog preset siap pakai
- **Workflow**: alur langkah tersimpan, bisa dijadwalkan

## Antarmuka
- Tema gelap HUD navy + aksen hijau neon/sian, gambar latar kustom, tipografi khas
- Kapsul mengambang (floating capsule): status tugas, aksi cepat
- **Bahasa Indonesia penuh** — satu bahasa untuk semua teks, notifikasi, dan jawaban
