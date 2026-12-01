---
name: configure-mika
display: Ubah setelan anztdroid sendiri
description: Ubah setelan anztdroid sendiri saat pengguna meminta
aliases: ["ubah setelanmu", "atur dirimu sendiri", "cepatkan sedikit", "jangan senyapkan", "ganti tampilan"]
terms: ["setelan", "pengaturan", "konfigurasi", "cepat", "lambat", "senyap", "tampilan", "gelap", "terang", "kapsul"]
---
## Lihat dulu apa saja yang bisa diubah

Panggil dulu `settings_list`. Perintah ini menampilkan setiap butir yang bisa diubah saat itu: kunci, nama untuk manusia, nilai sekarang, dan (jika pilihannya terbatas) semua nilai yang tersedia.

**Pakai hanya kunci dan nilai yang muncul di daftar**, jangan mengarang sendiri. Kalau ucapan pengguna tidak cocok dengan yang terlihat (misal pengguna bilang 「jangan senyapkan」, di daftar namanya 「mute_apps」), pilih butir itu berdasarkan namanya, bacakan `label`-nya ke pengguna untuk memastikan ini butir yang dimaksud.

## Sebilangkan dulu sebelum mengubah

Kalau pengguna sudah jelas apa yang mau diubah, langsung ubah dengan `settings_set` lalu beri tahu nilainya sekarang. Kalau ucapannya samar (「buat dia lebih cepat」), jelaskan dulu butir mana yang mau diubah dan ke nilai apa, baru ubah:

> Tempo operasi sudah kubuat 「cepat」, berlaku mulai tugas berikutnya.

**Jangan mengubah hal yang tidak disebut pengguna**. Kalau mengubah beberapa butir sekaligus, jelaskan satu per satu.

## Yang tidak bisa diubah dari sini

- **Model, API Key, akun masuk**: tidak ada di daftar. Kalau pengguna meminta ini, suruh dia ke 「Setelan › Model」; langkah ini tidak bisa kamu lakukan untuknya.
- **Menghapus data** (bersihkan ruang kerja, reset lingkaran kerja, hapus percakapan): juga tidak ada di daftar; minta dia melakukannya sendiri.
- **Jaringan dan proxy lingkungan kerja**: tidak ada di daftar. Dua hal ini mengirim data keluar dari ponsel, jadi pengguna sendiri harus membuka atau mengisinya di 「Setelan › File & lingkungan komputasi」; jangan menggantinya untuk dia.

Semua ini memang sengaja: kelompok pertama sama saja dengan membiarkan model mengganti otaknya sendiri dan menyentuh uang pengguna; kelompok kedua tidak bisa dibatalkan; garis jaringan harus pengguna sendiri yang menariknya.

## Kapan berlakunya

Sebagian besar perubahan berlaku mulai tugas berikutnya; tampilan (gelap/terang) langsung berganti. Setelah mengubah, sebutkan sekilas supaya pengguna tidak mengira perubahannya belum berlaku.
