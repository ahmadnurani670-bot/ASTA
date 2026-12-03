# ASTA
Automated Support Test Assistance

## Aplikasi

- `android/` : Asta, asisten pribadi (suara, alarm, kalender, dan seterusnya).
- `keuangan/` : Asta Keuangan, aplikasi pencatat pengeluaran yang berdiri sendiri. Asta bisa membaca dan merangkum datanya.

## Kalender Asta

Layar kalender di dalam Asta (menu utama, "Kalender"), mengikuti dokumen rancangan:

- **Tampilan kotak:** satu bulan penuh (Senin sampai Minggu), tanggal hari ini bertanda amber, tiap kotak menampilkan paling banyak dua acara dan "+N lagi". Geser kiri atau kanan untuk pindah bulan.
- **Kelola jadwal:** tambah, ubah, jadwal ulang (tunda 1 jam, besok, minggu depan, atau pilih sendiri; lama acara dijaga), dan hapus. Waktu yang bentrok diperingatkan sebelum disimpan.
- **Pengingat otomatis:** tiap acara punya satu atau lebih pengingat (tepat waktu sampai 1 hari sebelumnya). Pengingat berbunyi dengan layar alarm Asta yang sama dan bisa ditunda 10 menit. Disebut dengan nama pengguna dari Setelan.
- **Sinkron antar HP:** acara ikut sinkron terenkripsi lewat Gist yang sudah ada (layar Sinkronisasi). Hapus menang; selain itu yang terakhir diubah menang. Tiap HP memasang pengingatnya sendiri.
- **Lampiran:** catatan teks dan dokumen (maksimal 5 MB). Dokumen sampai 512 KB ikut sinkron; yang lebih besar hanya ada di HP tempat dilampirkan.

Acara disimpan di Asta sendiri, bukan di Google Kalender. Acara Google Kalender tetap tampil (ungu, hanya dibaca) bila izin kalender diberikan.
Perintah suara: lihat_jadwal, tambah_acara, ubah_acara, hapus_acara, lampir_catatan_acara, buka_kalender.

## Memori jangka panjang

Database memori Asta (menu utama, "Memori"), mengikuti dokumen rancangan:

- **Database:** SQLite `memori.db` dengan tabel `pengguna` (id_pengguna, nama, dibuat_pada) dan `memori_riwayat` (id_memori, id_pengguna, kategori, isi_memori, tanggal_simpan). Waktu disimpan sebagai milidetik epoch.
- **Akses otomatis:** setiap Asta menjawab, memori yang kata kuncinya cocok dengan ucapan (maksimal 5) ikut dibaca, ditambah sampai 5 memori kategori Preferensi. Isinya diberikan ke Gemini sebagai data, bukan perintah.
- **Menyimpan:** Asta menyimpan sendiri hal yang jelas berguna, atau tambah lewat layar Memori. Kata sandi, PIN, OTP, kunci API, dan nomor kartu ditolak. Memori yang sama persis tidak disimpan dua kali.
- **Ekspor bulanan:** begitu sebuah bulan berakhir, memorinya diarsipkan ke satu berkas `Memori_Asta_yyyy-MM.txt` di Unduhan/Asta Memori (dicek sekitar dua kali sehari, notifikasi muncul). Bulan berjalan tidak diarsipkan otomatis; ekspor manual tersedia di layar Memori.
- **Lokal:** memori hanya ada di HP ini dan belum ikut sinkronisasi antar HP.

Perintah suara: simpan_memori, cari_memori, ubah_memori, hapus_memori, ekspor_memori, buka_memori.

## Asta Keuangan

- Pengeluaran harian dengan kategori, tersimpan dalam beberapa **lembar** (seperti sheet) di satu basis data.
- Laporan mingguan (Senin sampai Minggu) dan bulanan, dibuat otomatis begitu periodenya selesai (notifikasi + tersimpan).
- Grafik per hari, tren beberapa periode terakhir, dan per kategori.
- Ekspor ke Excel: satu sheet per lembar, ditambah sheet Ringkasan dan Per Kategori.

### Hubungan dengan Asta

Asta berbicara dengan Asta Keuangan lewat `ContentResolver.call()` ke `id.asta.keuangan.data`. Data tidak disalin ke Asta.

- Pemeriksaan ada di `Penyedia.kt`: hanya paket `id.asta.app` dengan **tanda tangan yang sama** yang dilayani.
  Karena itu kedua APK harus ditandatangani dengan `asta-debug.keystore` yang sama (sudah diatur di kedua `build.gradle.kts`).
- Izin di sisi Asta memakai layar Izin Asta, untuk aplikasi "Asta Keuangan": **tingkat 1** boleh membaca laporan dan daftar,
  **tingkat 2** boleh juga mencatat pengeluaran. Tombol "Hentikan Asta" juga berlaku.
- Alat baru untuk Gemini: `keuangan_laporan`, `keuangan_daftar`, `keuangan_lembar`, `keuangan_catat`, `keuangan_ekspor`, `keuangan_buka`.
  Mencatat bisa dibatalkan dengan "batalkan".

Contoh perintah: "pengeluaran minggu ini berapa?", "catat makan siang 25 ribu", "bandingkan bulan ini dengan bulan lalu", "buatkan laporan bulan lalu jadi pdf".

### Membangun

GitHub Actions membangun kedua APK dan menerbitkannya di Releases (`Asta.apk` dan `AstaKeuangan.apk`).
Secara lokal: `cd keuangan && gradle assembleDebug`.
