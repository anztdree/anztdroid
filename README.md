# anztdroid

Asisten pribadi Android buatan anztdree — dibangun dengan **base penuh Mika** yang dimodif:
seluruh mesin & fitur Mika dipertahankan, lalu disesuaikan identitas, tampilan, dan perilakunya
untuk anztdroid (istilahnya: **merging**).

## Yang ada di dalamnya (base Mika, tidak dikurangi)
- Mesin agent: alur kerja multi-langkah, tugas terjadwal, memori & pembelajaran, skills, knowledge
- Suara: STT/TTS daring + suara luring (sherpa-onnx), voice call, voice interaction
- Browser internal, terminal, sandbox Linux (rootfs), MCP, workflow, takeover
- Kendali ponsel: telepon, SMS (baca), kontak, kalender, foto/berkas, lokasi, pengaturan, aksesibilitas

## Modif anztdroid di atas base
- **Merging pesan**: kirim pesan = tulis pesan + kirim lewat WhatsApp (bukan SMS langsung)
- **Visual**: tema gelap HUD navy + aksen hijau neon/sian sesuai logo, tipografi bundel, default dark
- **Bahasa**: Indonesia otomatis (i18n 14 bahasa)
- **Identitas**: `com.anztdree.anztdroid`, ikon dari logo repo ini

## Build
```
./gradlew :app:assembleRelease
```
APK jadi tersedia di [Releases](https://github.com/anztdree/anztdroid/releases) (universal + arm64).

## Dokumen proyek
- `docs/MERGING-PLAN.md` — keputusan merging & status
- `docs/MIKA-CAPABILITY-MAP.md` — peta kemampuan Mika (basis merging)
