---
name: content-transcribe
display: Menata isi menjadi teks
description: Video, podcast, artikel jadi teks: ringkasan, bab, kutipan
aliases: ["rangkum video", "rapikan podcast", "ringkasan artikel", "ambil subtitle"]
apps: ["bilibili", "xiaohongshu"]
sites: ["youtube.com", "xiaoyuzhoufm.com"]
terms: ["ringkasan", "rangkum", "transkrip", "subtitle", "podcast", "bab", "poin penting", "kutipan", "naskah"]
---
## Masuk

Pastikan dulu bentuk hasil yang diinginkan: naskah lengkap, ringkasan, per bab, kutipan, atau ditulis ulang menjadi artikel. Kalau pengguna tidak menyebut, buat ringkasan lima sampai sepuluh kalimat.

Teksnya diambil dari tempat isinya berada: artikel dibaca dari isi halaman web; video diambil dari subtitle atau naskah di deskripsi; podcast dilihat apakah halaman episodenya punya naskah atau catatan episode. Kalau hanya ada audio, transkripsikan dulu dengan `audio_transcribe` (file di `/workspace/inbox/` atau hasil unduhan); kalau alat itu tidak tersedia, berarti pengguna belum mengonfigurasi penyedia model transkripsi, dan mintalah pengguna memberi file naskah atau subtitle.

## Langkah

1. **Ambil seluruh teks**: baca isi halaman dengan `web_read_page`; file subtitle atau naskah yang dikirim pengguna ada di `/workspace/inbox/`, baca dengan `read_file`; kalau hanya ada audio, transkripsikan dengan `audio_transcribe`.
2. **Baca bertahap**: kalau isinya panjang, baca beberapa bagian dengan sedikit tumpang-tindih antar bagian, buang duplikatnya setelah selesai, dan pastikan tidak ada bagian yang terlewat dari awal sampai akhir.
3. **Tulis sesuai bentuk yang diminta**: cara dan contoh tiap bentuk ada di `references/transcript-output-formats.md`, baca dulu sebelum menulis. Kerangka ringkasannya: satu-dua kalimat pengantar; daftar tiga sampai delapan tema sesuai urutan kemunculan, masing-masing dengan perkiraan waktu mulai dan dua-tiga kalimat isi; di akhir, daftar pandangan, angka, serta buku/karya yang disebut dan layak dicatat.
4. **Tulis dalam bahasa isi aslinya**, kecuali pengguna meminta lain.
5. **Baca ulang**: setelah selesai, bandingkan dengan teks aslinya: urutannya benar atau tidak, ada tema yang terlewat atau tidak, apakah waktu dan kutipannya ketemu di teks asli.

## Tempat yang mudah salah

- Subtitle hanya berisi teks; grafik, demonstrasi, dan tulisan di layar tidak bisa dibaca, jadi jangan mengaku sudah melihat gambar layar saat menulis.
- Subtitle otomatis sering salah ketik dan salah potong kalimat; nama khusus, nama orang, dan angka harus diperiksa dengan konteks atau deskripsinya.
- Waktu adalah perkiraan dari posisi subtitle, tulis 「sekitar menit ke-23」, jangan sampai presisi detik.
- Bagian yang tidak terdengar jelas atau subtitle-nya hilang ditandai apa adanya, jangan ditulis ulang sendiri.

## Tanda berhasil (bukti)

Hasilnya menutupi semua bagian isi aslinya; setiap kutipan dan waktunya bisa ditemukan di subtitle atau isi halaman yang diambil.

## Kapan berhenti dan serahkan ke pengguna

Kalau isinya baru bisa dibuka setelah masuk akun atau berbayar, atau hanya ada audio sementara `audio_transcribe` tidak tersedia/gagal, beri tahu pengguna apa yang kurang dan minta dia memberi naskahnya.
