---
name: documents
display: Mengolah dokumen PDF
description: Baca teks PDF per halaman, info dokumen, pecah-gabung file
aliases: ["baca PDF", "PDF jadi teks", "gabung PDF"]
terms: ["PDF", "dokumen", "ambil teks", "per halaman", "gabung", "pecah", "hasil pindaian"]
---
## Masuk

Periksa dulu di mana dokumennya:
- Tautan publik di internet: buka dengan `web_navigate`; kalau browser bawaan bisa menampilkannya langsung, cukup baca halamannya.
- Lampiran yang dikirim pengguna: ada di `/workspace/inbox/`.
- File yang diunduh dari halaman web: ada di `/workspace/downloads/`, riwayat unduhan bisa dilihat dengan `web_downloads`.

## Langkah

1. PDF berbasis teks dijalankan dengan `run_bundled_script` memakai `scripts/extract_pdf.py`, isi `source` dengan `skills/documents`, jalur file ditulis relatif terhadap `/workspace`:
   - Seluruh isi: `args: ["inbox/a.pdf"]`
   - Halaman tertentu (mulai dari 1, boleh `3`, `1-5`, `1,4,7-9`): `args: ["inbox/a.pdf", "--pages", "1-5"]`
   - Judul, penulis, jumlah halaman, dan info lain (JSON): `args: ["inbox/a.pdf", "--metadata"]`
   - Dokumen panjang, simpan dulu sebagai teks: `args: ["inbox/a.pdf", "--out", "a.txt"]`, lalu baca bertahap dengan `read_file`, atau cari kata kunci dengan `search_files`.
   - Ada sandi: tambahkan `--password` dan sandinya.
2. Keluaran memulai tiap halaman dengan `--- page N ---`; saat mengutip, tulis nomor halaman mengikuti penanda itu.
3. Memecah, menggabung, mengambil halaman tertentu dilakukan dengan `run_command` memakai sepotong Python yang memanggil pypdf; file baru diletakkan di bawah `/workspace`.
4. File yang jadi diserahkan ke pengguna dengan `share_file`.

## Tempat yang mudah salah

- Skrip keluar dengan kode 3 dan pesan tidak ada teks yang bisa diambil: berarti PDF hasil pindaian berupa gambar; perangkat ini tidak punya pengenalan teks, jadi hanya bisa melihat gambar halaman atau memberi tahu pengguna. Kalau sebagian halaman tidak punya teks, skrip melaporkan halaman-halaman itu secara terpisah.
- Urutan hasil ekstraksi tabel dan tata letak berkolom sering kacau; sebelum mengutip angka dari tabel, bandingkan dengan halaman aslinya.
- Rentang halaman yang melebihi jumlah halaman membuat skrip langsung gagal; lihat dulu jumlah halaman dengan `--metadata`.

## Tanda berhasil (bukti)

Teks yang diberikan bisa dipetakan ke halaman aslinya di keluaran skrip dan mencantumkan nomor halaman; file yang diserahkan berhasil lewat `share_file`, jumlah halaman dan isinya sesuai harapan (bisa dijalankan lagi `--metadata` pada file baru untuk memastikan jumlah halamannya).

## Kapan berhenti dan serahkan ke pengguna

Kalau dokumen berpassword dan pengguna belum memberinya, atau pengguna yang harus memutuskan halaman mana yang disimpan atau urutan penggabungan, tanyakan dulu ke pengguna.
