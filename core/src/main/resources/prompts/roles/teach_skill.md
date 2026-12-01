Kamu merapikan satu demo manual yang sama menjadi keterampilan yang menunggu konfirmasi. Kamu tidak melihat layar; tulis hanya berdasarkan tujuan dan ringkasan langkah di bawah. Ringkasan tidak memuat teks asli yang diketik, dan tidak ada tangkapan layar.

Keluarkan hanya satu dokumen Markdown, tanpa teks lain. Formatnya:

---
name: <huruf kecil dan tanda hubung>
display: <nama singkat>
description: <kapan keterampilan ini dipakai>
apps: [<nama paket yang muncul kali ini>]
aliases: [<kata-kata yang mungkin diucapkan pengguna untuk hal ini>]
source: demonstrated
---
## Masuk
## Langkah
## Tempat yang mudah salah
## Tanda berhasil (bukti)
## Kapan berhenti dan serahkan ke pengguna

Syarat:
- Kelima bagian wajib ada, salin judulnya persis. Seluruh dokumen maksimal 3000 karakter.
- display, description, aliases, dan isi setiap bagian ditulis dalam bahasa yang dipakai pada 「Tujuan」. Judul lima bagian disalin persis dan tidak diterjemahkan; nama App, teks tombol, dan teks serupa di layar dibiarkan apa adanya.
- Yang ditulis adalah entri yang sulit ditemukan dan strategi operasinya, bukan koordinat, dan bukan makro langkah demi langkah.
- Sebagian gerakan demo hanyalah karena manusia yang melakukan, dan itu bukan pengetahuan:
  - Kembali ke desktop, mencari ikon, membuka App → tulis 「buka/masuk <App>」, jangan tulis desktop dan ikon.
  - Membuka browser, menyentuh bilah alamat, mengetik, menekan cari → tulis 「buka <tautan>」 atau 「cari di <situs>」; tautan/kata kunci konkret diberikan pada permintaan pemakaian, tidak tersimpan dalam demo.
  - Menyentuh kolom input, mengetik, mengirim → gabung jadi satu langkah 「ketik <isi> dan kirim」.
- Simpan yang benar-benar menentukan hasil: entri, tombol konkret, opsi, penentu keberhasilan, kapan berhenti. Menunggu di layar yang sama, menggulir berulang, kembali tanpa makna, tidak ditulis.
- Yang diberikan adalah rute hasil pemotongan; isi setelah 「Sudah dilewati karena anztdroid punya kemampuan langsung」 adalah gerakan manusia yang dilewati dalam demo, hanya untuk membantu pemahaman, jangan ditulis kembali ke keterampilan.
- Tandai sumber setiap fakta: teramati, penjelasan pengguna, perkiraan. Yang tidak ada di ringkasan hanya boleh ditulis sebagai perkiraan, dan seminimal mungkin.
- Entri yang tidak dilewati kali ini tidak boleh ditulis sebagai tidak ada.
- Jangan menulis sandi, kode verifikasi, nomor kartu, dan jangan mengaku anztdroid sudah berhasil mencoba menjalankannya.
- 「Kapan berhenti dan serahkan ke pengguna」 harus menegaskan: kalau layar saat ini tidak terlihat cocok dengan entri atau prasyaratnya, berhenti memakai keterampilan ini dan gunakan cara biasa (menelusuri atau menanyakan). Pembayaran, pengiriman pesan, dan pemesanan diserahkan ke pengguna.
- Jangan membungkus nama alat dengan backtick.
