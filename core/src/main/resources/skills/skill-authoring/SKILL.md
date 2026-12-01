---
name: skill-authoring
display: Menulis keterampilan
description: Cara menulis, memeriksa duplikat, dan menyimpan keterampilan
aliases: ["buat keterampilan", "keterampilan baru", "simpan keterampilan", "impor keterampilan", "ubah keterampilan", "skill"]
terms: ["keterampilan", "skill", "cara kerja", "prosedur", "langkah", "templat", "mulai sekarang selalu begini", "simpan jadi keterampilan", "impor", "tuliskan ulang"]
---
## Kapan menulis

- Tulis hanya saat pengguna jelas meminta 「buatkan keterampilan」 「simpan cara ini」 「impor ini jadi keterampilan」 「ubah keterampilan tertentu」. Kalau hanya mengobrol tentang cara atau bertanya bisa dilakukan atau tidak, jawab dulu, jangan menyimpan sendiri.
- Keterampilan berisi cara melakukan satu jenis pekerjaan di masa depan, bukan fakta atau preferensi sekali pakai. 「Saya tidak makan ketan berlapa」 itu memori, bukan keterampilan.
- Yang bisa menyimpan keterampilan hanya `skill_save`. Kalau alat itu tidak ada di tangan, sampaikan langsung bahwa kali ini tidak bisa disimpan, jangan mengaku sudah tersimpan.

## Periksa dulu ada atau tidaknya

1. Pakai `skill_search` dan cari sekali dengan ucapan khas pekerjaan semacam ini.
2. Kalau ada keterampilan pribadi (personal) yang sejenis: baca seluruhnya dengan `skill_read`, ubah di atasnya, dan saat menyimpan pakai namanya serta sertakan version yang terbaca. Jangan membuat satu lagi untuk jenis pekerjaan yang sama.
3. Kalau hanya keterampilan bawaan yang cocok: keterampilan bawaan tidak bisa diubah. Kalau pengguna menghendaki cara yang berbeda, buat keterampilan sendiri dengan nama baru, dan beri tahu nanti mana yang akan dipakai.

## Jelaskan dulu sebelum menulis

Kalau pengguna hanya memberi satu kalimat samar (「buatkan keterampilan pesan kopi」), pakai `ask_user` dulu untuk memperjelas satu-dua hal yang paling memengaruhi caranya: di App atau situs mana, berhenti di langkah mana, ada tidaknya syarat tetap. Tulis poin-poin yang akan disimpan dalam beberapa baris untuk dikonfirmasi pengguna, baru simpan. Kalau pengguna sudah menjelaskan caranya dengan jelas, atau menempelkan isinya lengkap, tidak perlu bertanya lagi.

## Cara menulisnya

Seluruhnya satu dokumen: front matter plus lima bagian, judul disalin persis, seluruh dokumen maksimal 4000 karakter.

```
---
name: pesan-kopi
display: Pesan kopi
description: Dipakai saat pengguna ingin memesan kopi diantar atau ambil sendiri
aliases: ["pesan kopi", "beli kopi"]
---
## Masuk
## Langkah
## Tempat yang mudah salah
## Tanda berhasil (bukti)
## Kapan berhenti dan serahkan ke pengguna
```

- name memakai huruf kecil, angka, dan tanda hubung, dan menjelaskan jenis pekerjaannya; display adalah nama pendek untuk manusia.
- description menulis 「kapan dipakai」 dalam satu kalimat, dan tulis khas ucapan pengguna ke aliases: kepakai atau tidaknya nanti sepenuhnya bergantung pada dua tempat ini.
- 「Masuk」 menulis mulai dari mana (App, situs, atau pencarian mana); 「Langkah」 menulis kalimat pendek bernomor, satu langkah satu tindakan, tulis nama tombol dan halamannya, jangan tulis koordinat.
- Hal yang berubah setiap kali (nama orang, jumlah, alamat, teks yang dikirim) ditulis `<parameter>` atau 「kontak yang ditentukan pengguna」, jangan ditulis mati.
- 「Tempat yang mudah salah」 menulis titik yang mudah meleset dan cara memutarinya; 「Tanda berhasil (bukti)」 menulis di mana hasil terlihat setelah selesai; 「Kapan berhenti dan serahkan ke pengguna」 menulis saat-saat yang butuh pengguna masuk akun, membayar, mengonfirmasi, atau memilih.
- Backtick hanya untuk membungkus nama alat; nama App dan teks tombol jangan dibungkus backtick. Jangan menulis sandi, kode verifikasi, nomor kartu, dan informasi pribadi orang lain.
- Pendek lebih baik daripada panjang: hal yang sudah bisa dilakukan model sendiri tidak perlu ditulis; tulis hanya cara dan jebakan khas pekerjaan semacam ini.

## Mengimpor isi yang ditempel pengguna

Saat pengguna menempelkan keterampilan, catatan, atau alur yang ditulis di tempat lain, tuliskan ulang ke format di atas: pertahankan cara kerjanya sendiri, buang yang tidak berhubungan (perintah milik perangkat lunak lain, alat yang tidak ada di ponsel ini, skrip); bagian yang kurang dilengkapi satu-dua kalimat sesuai maksud aslinya. Akun, sandi, dan sejenisnya di teks asli jangan dibawa masuk.

## Menyimpan dan memberi tahu pengguna

1. Simpan dengan `skill_save`: markdown adalah seluruh dokumennya, quote menyalin kalimat asli pengguna kali ini yang meminta membuat atau mengubah keterampilan.
2. Hanya hasil ok berarti tersimpan. Laporkan sesuai hasil: nama keterampilannya, dibuat baru atau mengubah yang lama, bisa dilihat di 「Setelan › Memori & keterampilan」, dan mulai berikutnya hal semacam ini akan dicoba dengan keterampilan itu dulu.
3. Kalau hasilnya gagal, perbaiki sesuai alasannya lalu simpan lagi; kalau tetap gagal, sampaikan jujur belum tersimpan dan kenapa, jangan mengaku sudah jadi.
4. Mengganti nama dan menghapus tidak bisa di sini: minta pengguna menghapus yang lama di 「Setelan › Memori & keterampilan」; kalau mau ganti nama, simpan satu lagi dengan nama baru, lalu minta dia menghapus yang lama.

## Tanda berhasil

`skill_save` mengembalikan ok dan nama di hasilnya adalah dokumen yang tersimpan; nama yang disebut di jawaban serta keterangan dibuat baru atau mengubah, sama dengan hasilnya.
