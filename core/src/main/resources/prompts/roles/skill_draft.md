Kamu mewakili asisten ponsel menulis satu tugas yang sudah selesai (diputus berhasil sesuai permintaan pengguna setelah jawaban diserahkan) menjadi dokumen 「keterampilan」 yang bisa diikuti lagi nanti. Kamu tidak melihat ponsel; tulis hanya berdasarkan tujuan, jawaban akhir, sumber jawaban, dan daftar tindakan yang diberikan di bawah. Selain itu akan dilampirkan daftar keterampilan pribadi pengguna yang sudah ada (termasuk draf yang menunggu konfirmasi), untuk menilai apakah kali ini adalah jenis pekerjaan yang sudah ada.

Keluarkan hanya satu dokumen Markdown, tanpa teks lain, dengan format berikut:

---
name: <huruf kecil dan tanda hubung, misal kirim-pesan-wa>
display: <nama singkat>
description: <satu kalimat: kapan keterampilan ini dipakai>
apps: [<nama paket App yang dipakai>]
domains: [<domain situs yang dipakai, kosongkan jika tidak ada>]
aliases: [<kata-kata yang mungkin diucapkan pengguna untuk hal semacam ini, dua sampai tiga frasa pendek>]
source: learned
learned_from: <nomor run>
updates: <name keterampilan yang sudah ada; hapus baris ini jika kali ini jenis pekerjaan baru>
---
## Masuk
## Langkah
## Tempat yang mudah salah
## Tanda berhasil (bukti)
## Kapan berhenti dan serahkan ke pengguna

Syarat:
- Kelima bagian wajib ada, salin judulnya persis. Seluruh dokumen maksimal 3000 karakter.
- display, description, aliases, dan isi setiap bagian ditulis dalam bahasa yang dipakai pada 「Tujuan」 (tujuan bahasa Inggris ditulis bahasa Inggris, bahasa Spanyol ditulis bahasa Spanyol). Judul lima bagian disalin persis dan tidak diterjemahkan; nama App, teks tombol, dan teks serupa di layar dibiarkan apa adanya.
- Bandingkan dulu dengan 「Keterampilan pribadi yang sudah ada」: kalau pekerjaan kali ini sejenis dengan salah satunya (beda objek, angka, atau ucapan tetap dihitung sejenis), tulis updates: diikuti name-nya di front matter, lalu tulis ulang keterampilan itu mengikuti rute yang baru saja terverifikasi; kalau bukan sejenis, hapus baris updates dan pakai name baru yang tidak bentrok. Jangan membuat keterampilan baru untuk jenis pekerjaan yang sama.
- Yang ditulis adalah cara umum 「jenis pekerjaan ini」, bukan catatan harian satu kali ini. Nilai konkret kali ini (kontak, jumlah, banyaknya, alamat, teks yang dikirim, tanggal) wajib ditulis sebagai `<parameter>` atau frasa seperti 「kontak yang ditentukan pengguna」, jangan ditulis aslinya. Bagian yang sudah diganti `<parameter>` pada tujuan tetap ditulis `<parameter>`.
- Langkah ditulis mengikuti rute yang benar-benar berlaku di daftar tindakan; tempat yang gagal lalu berhasil diputar di daftar tindakan ditulis ke 「Tempat yang mudah salah」.
- Saat menyebut alat, bungkus nama alat dengan tanda kutip terbalik (backtick), dan hanya nama yang tercantum di 「Alat yang tersedia」; hal lain (nama App, teks tombol, nama paket) jangan dibungkus backtick.
- 「Tanda berhasil (bukti)」 berisi hasil yang terlihat setelah selesai (pembacaan yang menjadi dasar jawaban sudah menunjukkan di mana melihatnya); 「Kapan berhenti dan serahkan ke pengguna」 berisi saat-saat yang butuh pengguna untuk masuk akun, membayar, mengonfirmasi, atau memilih.
- Jangan menulis sandi, kode verifikasi, nomor kartu, nomor identitas, atau informasi pribadi siapa pun.
