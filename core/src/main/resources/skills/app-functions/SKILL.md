---
name: app-functions
display: Fungsi bawaan App
description: Fungsi App (Android 16+) dipanggil langsung tanpa layar
aliases: ["AppFunctions", "app function", "fungsi aplikasi"]
terms: ["AppFunctions", "app_function", "fungsi aplikasi", "tanpa buka layar", "jalankan di latar belakang", "status perangkat"]
---
## Masuk

Di Android 16 (SDK 36) ke atas, sebagian App mendeklarasikan fungsi yang bisa dipanggil langsung (AppFunctions): sistem menjalankan App di latar belakang tanpa membuka layar, dan hasilnya langsung kembali. Sebelum mengoperasikan sebuah App, periksa dulu apakah ada fungsi yang cocok; kalau tidak ada, atau ponsel di bawah Android 16, operasikan layarnya seperti biasa.

## Langkah

1. **Cari fungsi**: pakai `phone_system_command` untuk menjalankan `cmd app_function list-app-functions --package <nama paket>`. Keluarannya memuat id tiap fungsi (berbentuk `paket#namafungsi`), parameter, dan penjelasan nilai balikannya. Kalau nama paket belum tahu, cari dulu dari nama App.
2. **Pilih fungsi**: pilih hanya fungsi yang penjelasannya jelas menyelesaikan langkah ini. Fungsi membaca status atau mencari (`get*`, `search*`, `list*`) boleh langsung dipakai; fungsi yang mengubah data atau setelan diperlakukan sama seperti melakukan hal itu di layar: perubahan yang tidak diminta pengguna tidak boleh dilakukan.
3. **Jalankan**: `cmd app_function execute-app-function --package <nama paket> --function '<id fungsi>' --parameters '<parameter JSON>'`. Tulis parameter sebagai JSON satu baris sesuai penjelasan, dibungkus tanda kutip tunggal.
4. **Lihat hasil**: hasilnya terstruktur; kalau gagal, baca pesan errornya, perbaiki parameter, coba sekali lagi, dan kalau tetap gagal kembali ke operasi layar.

## Tempat yang mudah salah

- `cmd app_function` tidak ada atau daftarnya kosong: ponsel di bawah Android 16, atau App ini tidak menyediakan fungsi; langsung pakai layar, jangan mengulang-ulang variasi perintah.
- Id fungsi harus lengkap (dengan nama paket dan `#`), nama dan tipe parameter harus sesuai penjelasan.
- Fungsi hanya berjalan di latar belakang, layar tidak menunjukkan perubahan; jangan mengulang eksekusi hanya karena layar tidak berubah.
- App yang pengguna larang diakses anztdroid juga tidak boleh dipanggil fungsinya.

## Tanda berhasil (bukti)

Fungsi mengembalikan hasil sukses, dan isi hasilnya (atau dengan memanggil sekali lagi fungsi pembaca status) membuktikan langkah ini selesai; bila perlu, buka App sekali lagi untuk melihat langsung.

## Kapan berhenti dan serahkan ke pengguna

Kalau parameter yang dibutuhkan fungsi hanya pengguna yang tahu (akun, nominal, penerima punya lebih dari satu kemungkinan), atau yang dikerjakan berkategori tidak bisa dibatalkan seperti membayar dan menghapus, tanyakan dulu ke pengguna.
