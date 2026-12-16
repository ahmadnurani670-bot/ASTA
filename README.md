# ASTA
Automated Support Test Assistance

## Aplikasi

- `android/` : Asta, asisten pribadi (suara, alarm, kalender, dan seterusnya).
- `kebiasaan/` : Asta Kebiasaan, pelacak kebiasaan yang berdiri sendiri. Asta bisa membaca, mencentang, dan menambah kebiasaan lewat suara.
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

## Grup AI

Ruang obrolan di dalam Asta (menu utama, "Grup AI") berisi beberapa model sesuai bidangnya, tanpa Telegram:

- **Anggota bawaan:** Asta (umum, memakai Gemini dan kunci yang sudah ada), Llama (pemrograman), Qwen (bahasa dan terjemahan), Mistral (rangkuman cepat), Gemma (menulis dan menyunting), DeepSeek (hitungan dan penalaran).
- **Memanggil:** tulis `@Nama` (boleh beberapa), `@semua` untuk semua anggota, atau ketuk nama anggota di atas layar. Tanpa sebutan, anggota dengan bidang paling cocok dipilih otomatis. Saat semua dipanggil, anggota berikutnya membaca jawaban sebelumnya.
- **Atur:** tambah, ubah, nonaktifkan, atau hapus anggota (nama, bidang, penyedia, model, peran), dan tombol Uji untuk mencoba satu anggota.
- **Penyedia:** Llama, Qwen, Mistral, Gemma, dan DeepSeek lewat OpenRouter dengan satu kunci (Atur, Kunci OpenRouter). Nama model bisa diubah kapan saja; cek nama terbaru di openrouter.ai/models. Saat ini hanya Gemma yang bertanda gratis (`:free`); model lain berbayar per pemakaian.
- **Perintah suara:** tanya_grup_ai, buka_grup_ai.
- **Lokal:** anggota, percakapan, dan kunci OpenRouter hanya ada di HP ini dan tidak ikut sinkronisasi. Isi pesan grup dikirim ke OpenRouter dan penyedia modelnya. Anggota lain tidak punya alat Asta (alarm, kalender, dan sebagainya).

## Tugas

Daftar tugas seperti To-Do list (menu utama, "Tugas"), mengikuti dokumen rancangan:

- **Pencatatan:** centang untuk tugas selesai, kategori atau mata pelajaran (bisa disaring), dan catatan kecil. Tiap tugas bisa punya catatan alat atau bahan yang perlu dibawa beserta hari membawanya.
- **Prioritas otomatis dari tenggat:** terlambat, mendesak (hari ini atau besok), tinggi (2-3 hari), sedang (4-7 hari), rendah (lebih jauh), atau tanpa tenggat. Tugas yang perkiraannya 3 jam atau lebih dan tenggatnya dalam seminggu naik satu tingkat.
- **Pengingat bertahap:** sehari setelah tugas diberikan (08.00), sehari sebelum tenggat (08.00), dan sehari sebelum hari membawa bahan (17.00). Pengingat berbunyi dengan layar alarm Asta yang sama dan dibatalkan otomatis bila tugas dicentang atau dihapus.
- **Estimasi pengerjaan:** perkiraan waktu per tugas (misalnya 90, 2 jam, 1,5 jam), ikut tampil di daftar dan pengingat.
- **Lokal:** tugas hanya ada di HP ini dan belum ikut sinkronisasi antar HP.

Perintah suara: tambah_tugas, lihat_tugas, selesaikan_tugas, ubah_tugas, hapus_tugas, buka_tugas.

### Statistik produktivitas dan Mode Mentor

- **Statistik** (layar Tugas, tombol "Statistik"): rekap per minggu, bulan, dan tahun dengan grafik batang tugas selesai, persen tepat waktu, kecepatan pengerjaan rata-rata (dari tugas diberikan sampai dicentang), jam dan hari paling aktif, kategori terbanyak, dan perbandingan dengan periode sebelumnya. Catatan penyelesaian disimpan terpisah, jadi statistik tidak hilang saat tugas selesai dibersihkan dari daftar. "Waktu aktif" dihitung dari kapan tugas dicentang, bukan dari lamanya aplikasi dibuka.
- **Mode Mentor Proaktif:** saat tenggat tugas tinggal hari ini (sisa waktu kurang dari sehari) dan belum selesai, Asta mengirim notifikasi tiap 1 jam (atau 2 jam, atau mati; tombol "Mentor" di layar Tugas). Dikendalikan: hanya pukul 08.00 sampai 21.00, satu notifikasi gabungan, nadanya makin tegas saat waktu menipis, memuat perkiraan total pengerjaan dan sisa jadwal kalender hari itu, dan ada tombol "Sudah selesai". Berhenti sendiri begitu semua tugas hari itu dicentang. Berupa notifikasi biasa, bukan alarm berbunyi.
- **Integrasi:** tenggat tugas tampil di Kalender sebagai acara seharian berwarna kuning; mentor membaca kalender; centang tugas memperbarui statistik, pengingat, dan mentor sekaligus.
- Perintah suara: statistik_produktivitas, ringkasan_hari (acara, tugas, tenggat, statistik, dan mentor sekaligus), atur_mentor, buka_statistik.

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


## Asta Kebiasaan

Aplikasi terpisah (`kebiasaan/`, paket `id.asta.kebiasaan`) dengan pola yang sama seperti Asta Keuangan.

- **Hari ini**: daftar kebiasaan per hari dengan centang, dikelompokkan per kategori (Kesehatan, Produktivitas, Pengembangan diri, atau kategori sendiri).
- **Kalender**: riwayat centang per bulan, bisa disaring per kebiasaan; ketuk tanggal untuk rincian dan catatan.
- **Statistik**: grafik keberhasilan 14 hari atau 8 minggu, persen 30 hari dan streak tiap kebiasaan.
- **Streak**: hanya hari berjadwal yang dihitung; hari yang memang tidak dijadwalkan tidak memutus streak. Kebiasaan "N kali seminggu" dihitung per minggu.
- **Jadwal fleksibel**: setiap hari, hari tertentu (misalnya Sen-Rab-Jum), atau N kali seminggu.
- **Pengingat harian**: satu notifikasi per jam pengingat, hanya untuk kebiasaan yang jatuh tempo dan belum dicentang, dengan tombol "Sudah". Memakai alarm tidak presisi, jadi bisa terlambat beberapa menit.
- **Catatan harian**: per tanggal, dengan masukan suara lewat layanan pengenal suara bawaan ponsel (bahasa Indonesia).
- Data hanya ada di ponsel (SQLite lokal), tidak disinkronkan.

Asta memakai `ContentResolver.call()` ke `id.asta.kebiasaan.data`; Penyedia memeriksa nama paket dan tanda tangan pemanggil.
Izin di layar Izin Asta untuk "Asta Kebiasaan": **tingkat 1** membaca, **tingkat 2** mencentang, menambah kebiasaan, dan menulis catatan.
Alat Gemini: `kebiasaan_hari_ini`, `kebiasaan_centang`, `kebiasaan_tambah`, `kebiasaan_streak`, `kebiasaan_statistik`, `kebiasaan_catatan`, `kebiasaan_buka`.
Build lokal: `cd kebiasaan && gradle assembleDebug`. Kedua aplikasi harus dipasang dari build yang sama (kunci tanda tangan sama).

## Asta Keuangan: pemasukan, arus kas, berulang, dan tabungan (v1.1)

- **Pemasukan**: tombol "+ Pemasukan" (gaji, bonus, hadiah, dll.). Disimpan di daftar yang sama dengan penanda masuk/keluar. Laporan dan daftar pengeluaran lama tidak berubah dan tetap hanya menghitung pengeluaran; data lama otomatis dianggap pengeluaran.
- **Arus kas**: saldo (pemasukan dikurangi pengeluaran tercatat, tanpa saldo awal), 6 bulan terakhir, surplus atau defisit.
- **Berulang otomatis**: tiap bulan (tanggal 31 berarti akhir bulan) atau tiap minggu; dicatat sendiri saat aplikasi dibuka dan oleh pekerjaan latar tiap beberapa jam, termasuk yang terlewat.
- **Target tabungan**: setor atau tarik manual, progres, perkiraan tercapai dari laju menabung, dan kebutuhan per bulan bila ada tenggat. Setoran tidak otomatis memotong saldo.
- Ekspor Excel masih hanya memuat pengeluaran.
- Alat Asta baru: `keuangan_arus`, `keuangan_target`, `keuangan_setor`; `keuangan_catat` menerima `jenis` masuk.

## Mode offline (v1.11)

Saat tidak ada internet, Asta tetap bisa mengerjakan perintah ponsel dan data lokal. Tiga lapis, berurutan:

1. **Jalur cepat berbasis aturan** (`LokalAturan.cepat`), tanpa model dan tanpa internet: "jam berapa", "pasang alarm jam 7 pagi untuk olahraga", "timer 5 menit untuk teh", "catat beli telur".
2. **Model lokal** (LiteRT-LM, berkas `.litertlm`): menerjemahkan perintah bebas menjadi SATU alat dari daftar aman (alarm, timer, pengingat, catatan, kalender, tugas, memori, keuangan, kebiasaan, buka aplikasi). Format keluaran sengaja sederhana (`ALAT: nama` + baris `kunci: nilai`) karena model kecil tidak andal memakai function calling. Alat di luar daftar, argumen wajib yang kurang, dan jam/waktu yang tidak masuk akal ditolak dengan pesan ramah. Tidak ada penghapusan, kirim pesan, telepon, atau pembuatan berkas saat offline.
3. **Pesan jujur** bila perintah butuh internet (pencarian web, info terkini, lampiran).

Pemilihan mode di Setelan: **otomatis** (online pakai Gemini, offline pakai model lokal; juga beralih bila koneksi putus di tengah permintaan), **selalu** model lokal, atau **mati**. Lampiran selalu memakai Gemini.

Model tidak ikut di APK. Unduh sendiri berkas `.litertlm` (misalnya Gemma 3 1B atau Qwen2.5 1.5B dari organisasi `litert-community` di Hugging Face; sebagian model Gemma meminta login dan persetujuan lisensi di sana), lalu pilih lewat Setelan > "Pilih berkas model". Berkas disalin ke penyimpanan Asta, dimuat saat dibutuhkan, dan dilepas dari RAM setelah 3 menit menganggur. Ponsel 8 GB RAM fisik cocok untuk model sekitar 1-2 miliar parameter. RAM tambahan (virtual) tidak membantu.

Suara: pengenalan suara offline bergantung pada paket bahasa Indonesia yang diunduh di aplikasi Google/Layanan suara ponsel; Asta meminta mode offline bila tidak ada internet. Suara Asta memakai TTS bawaan, yang butuh paket suara Indonesia terunduh.

Build: pustaka model dipasang bila gradle tidak diberi `-Pasta.offline=false`. Workflow GitHub otomatis membangun ulang tanpa model lokal kalau pustakanya membuat build gagal (muncul peringatan di run). Mesin model memakai CPU (backend GPU/NPU belum dipakai).
