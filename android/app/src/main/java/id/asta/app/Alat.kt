package id.asta.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Alat yang bisa dipanggil Gemini, plus tumpukan "urungkan" untuk membatalkan tindakan terakhir. */
object Alat {
    class Urung(val keterangan: String, val aksi: () -> Unit)

    private val tumpukan = ArrayList<Urung>()

    @Synchronized
    fun catatUrung(keterangan: String, aksi: () -> Unit) {
        tumpukan.add(Urung(keterangan, aksi))
        while (tumpukan.size > 20) tumpukan.removeAt(0)
    }

    fun batalkanTerakhir(): String {
        val u: Urung = synchronized(this) {
            if (tumpukan.isEmpty()) null else tumpukan.removeAt(tumpukan.size - 1)
        } ?: return "Tidak ada tindakan yang bisa dibatalkan."
        return try {
            u.aksi()
            "Dibatalkan: " + u.keterangan + "."
        } catch (e: Exception) {
            "Gagal membatalkan " + u.keterangan + "."
        }
    }

    private fun fn(nama: String, desk: String, wajib: List<Pair<String, String>> = emptyList(), opsional: List<Pair<String, String>> = emptyList()): JSONObject {
        val o = JSONObject().put("name", nama).put("description", desk)
        if (wajib.isNotEmpty() || opsional.isNotEmpty()) {
            val props = JSONObject()
            val perlu = JSONArray()
            for ((k, d) in wajib) {
                props.put(k, JSONObject().put("type", "STRING").put("description", d))
                perlu.put(k)
            }
            for ((k, d) in opsional) props.put(k, JSONObject().put("type", "STRING").put("description", d))
            val param = JSONObject().put("type", "OBJECT").put("properties", props)
            if (perlu.length() > 0) param.put("required", perlu)
            o.put("parameters", param)
        }
        return o
    }

    fun deklarasi(): JSONArray {
        val a = JSONArray()
        a.put(fn("waktu_sekarang", "Mengembalikan hari, tanggal, dan jam saat ini."))
        a.put(fn("catat", "Menambahkan teks ke daftar catatan pengguna.", listOf("teks" to "Isi catatan.")))
        a.put(fn("buka_catatan", "Membuka daftar catatan di layar pengguna."))
        a.put(fn("atur_pengingat", "Mengatur pengingat pada satu waktu tertentu.",
            listOf("pesan" to "Isi pengingat.", "waktu" to "Waktu setempat, format yyyy-MM-ddTHH:mm.")))
        a.put(fn("atur_alarm", "Mengatur alarm pada jam tertentu, bisa berulang.",
            listOf("jam" to "Format HH:mm, 24 jam."),
            listOf("pesan" to "Label alarm.", "ulang" to "sekali, harian, hari kerja, akhir pekan, atau nama hari.")))
        a.put(fn("atur_timer", "Memulai timer hitung mundur.",
            listOf("detik" to "Durasi dalam detik."), listOf("label" to "Label timer.")))
        a.put(fn("daftar_pengingat", "Menampilkan semua pengingat, alarm, dan timer yang aktif."))
        a.put(fn("hapus_pengingat", "Menghapus pengingat, alarm, atau timer.", listOf("id" to "Nomornya, atau kata semua.")))
        a.put(fn("batalkan_terakhir", "Membatalkan tindakan terakhir Asta (misalnya alarm yang baru dibuat atau catatan yang baru ditambah)."))
        a.put(fn("cari_web", "Mencari informasi terbaru di internet lewat Google Search dan merangkumnya.",
            listOf("pertanyaan" to "Pertanyaan atau kata kunci pencarian.")))
        a.put(fn("baca_halaman", "Membuka sebuah halaman web dan mengembalikan teks isinya (untuk dibaca atau dirangkum).",
            listOf("url" to "Alamat halaman, diawali https://")))
        a.put(fn("buka_situs", "Membuka sebuah situs di browser pengguna.", listOf("url" to "Alamat situs, diawali https://")))
        a.put(fn("cari_youtube", "Membuka hasil pencarian YouTube untuk lagu atau video.", listOf("judul" to "Judul lagu atau video.")))
        a.put(fn("daftar_aplikasi", "Daftar aplikasi yang diizinkan pengguna untuk Asta, beserta tingkat izinnya."))
        a.put(fn("buka_aplikasi", "Membuka aplikasi lewat namanya. Hanya untuk aplikasi yang diizinkan.", listOf("nama" to "Nama aplikasi, misalnya WhatsApp.")))
        a.put(fn("kirim_teks_ke_aplikasi", "Menyiapkan teks di aplikasi lain lewat menu bagikan. Pengguna diminta menyetujui dan menekan kirim sendiri. Hanya untuk aplikasi tingkat 2 ke atas.",
            listOf("nama" to "Nama aplikasi tujuan.", "teks" to "Teks yang akan dikirim.")))
        a.put(fn("lihat_jadwal", "Melihat acara di Kalender Asta pengguna (acara Google Kalender ikut tampil tetapi hanya dibaca). Tanpa parameter, menampilkan 7 hari ke depan. Setiap acara punya nomor.", emptyList(),
            listOf("dari" to "Awal rentang, yyyy-MM-ddTHH:mm atau yyyy-MM-dd.", "sampai" to "Akhir rentang; kalau hanya tanggal, sampai akhir hari itu.")))
        a.put(fn("tambah_acara", "Menambah acara ke Kalender Asta, lengkap dengan pengingat yang berbunyi seperti alarm. Periksa jadwal dulu dengan lihat_jadwal bila perlu.",
            listOf("judul" to "Judul acara.", "mulai" to "Waktu mulai setempat, yyyy-MM-ddTHH:mm. Untuk acara seharian cukup yyyy-MM-dd."),
            listOf("selesai" to "Waktu selesai, yyyy-MM-ddTHH:mm (bawaan: satu jam). Untuk acara seharian: tanggal terakhir.", "lokasi" to "Lokasi acara.",
                "ingatkan_menit" to "Pengingat sekian menit sebelum acara (bawaan 10). Boleh beberapa, dipisah koma, misalnya 60,10. Isi tidak untuk tanpa pengingat.",
                "catatan" to "Keterangan singkat pada acara.", "seharian" to "ya bila acara seharian.")))
        a.put(fn("ubah_acara", "Mengubah acara di Kalender Asta, termasuk menjadwal ulang. Isi hanya bagian yang berubah; lama acara dijaga bila hanya mulai yang diganti. Tidak bisa untuk acara Google.",
            listOf("id" to "Nomor acara dari lihat_jadwal."),
            listOf("judul" to "Judul baru.", "mulai" to "Waktu mulai baru, yyyy-MM-ddTHH:mm. Tanggal saja berarti pindah hari dengan jam tetap.", "selesai" to "Waktu selesai baru.",
                "lokasi" to "Lokasi baru.", "ingatkan_menit" to "Pengingat baru, menit sebelum acara, boleh beberapa dipisah koma.", "catatan" to "Keterangan baru.")))
        a.put(fn("hapus_acara", "Menghapus acara Kalender Asta. Pengguna diminta menyetujui dulu. Bisa dibatalkan dengan batalkan_terakhir.", listOf("id" to "Nomor acara dari lihat_jadwal.")))
        a.put(fn("lampir_catatan_acara", "Menyematkan catatan teks pada acara di Kalender Asta, misalnya bahan rapat atau hal yang perlu dibawa.",
            listOf("id" to "Nomor acara dari lihat_jadwal.", "isi" to "Isi catatan."), listOf("judul" to "Judul catatan.")))
        a.put(fn("buka_kalender", "Membuka layar Kalender Asta (tampilan kotak), pada tanggal tertentu bila disebut.", emptyList(), listOf("tanggal" to "yyyy-MM-dd.")))
        a.put(fn("simpan_memori", "Menyimpan satu hal penting tentang pengguna ke memori jangka panjang: preferensi, tugas yang berlangsung, atau fakta yang berguna di percakapan mendatang. Satu hal per memori, kalimat ringkas. Jangan simpan kata sandi, PIN, atau nomor kartu.",
            listOf("isi" to "Isi memori, satu kalimat ringkas."), listOf("kategori" to "Preferensi, Tugas, atau Catatan (bawaan). Boleh kategori lain yang pendek.")))
        a.put(fn("cari_memori", "Mencari di memori jangka panjang pengguna. Tanpa kata kunci, menampilkan yang terbaru.", emptyList(),
            listOf("kata" to "Kata kunci topik.", "kategori" to "Batasi pada satu kategori.")))
        a.put(fn("ubah_memori", "Memperbarui memori yang sudah ada, misalnya saat informasinya berubah. Isi hanya bagian yang berubah.", listOf("id" to "Nomor memori dari cari_memori."),
            listOf("isi" to "Isi baru.", "kategori" to "Kategori baru.")))
        a.put(fn("hapus_memori", "Menghapus satu memori. Pengguna diminta menyetujui dulu. Bisa dibatalkan dengan batalkan_terakhir.", listOf("id" to "Nomor memori dari cari_memori.")))
        a.put(fn("ekspor_memori", "Membuat berkas teks arsip memori di Unduhan/Asta Memori. Tanpa bulan berarti semua memori; arsip bulan yang sudah berakhir juga dibuat otomatis.", emptyList(), listOf("bulan" to "yyyy-MM, misalnya 2026-11.")))
        a.put(fn("buka_memori", "Membuka layar Memori Asta untuk melihat, menambah, atau mengubah memori."))
        a.put(fn("tanya_grup_ai", "Menanyakan sesuatu ke Grup AI, yaitu beberapa model AI lain dengan bidang berbeda (pemrograman, terjemahan, rangkuman, tulisan, penalaran). Tanpa anggota, yang bidangnya paling cocok dipilih otomatis. Pakai bila pengguna meminta pendapat atau bantuan model lain.",
            listOf("pertanyaan" to "Pertanyaan atau tugas lengkap."), listOf("anggota" to "Nama anggota, atau semua untuk memanggil semua. Kosong untuk dipilih otomatis.")))
        a.put(fn("buka_grup_ai", "Membuka layar Grup AI."))
        a.put(fn("tambah_tugas", "Mencatat tugas (PR, tugas sekolah atau kuliah, pekerjaan) ke daftar Tugas. Prioritas diatur otomatis dari tenggat, dan pengingat bertahap dipasang: sehari setelah diberikan, sehari sebelum tenggat, dan sehari sebelum hari membawa bahan.",
            listOf("judul" to "Nama tugas."),
            listOf("kategori" to "Mata pelajaran atau kategori, misalnya Matematika.", "tenggat" to "Tenggat pengumpulan, yyyy-MM-dd atau hari ini, besok, lusa.",
                "estimasi" to "Perkiraan waktu pengerjaan, misalnya 90 menit atau 2 jam.", "bahan" to "Alat atau bahan yang perlu dibawa.",
                "hari_bawa" to "Tanggal alat atau bahan itu dibawa, yyyy-MM-dd.", "catatan" to "Catatan kecil.")))
        a.put(fn("lihat_tugas", "Melihat daftar tugas menurut prioritas otomatis, lengkap dengan nomor, tenggat, dan perkiraan waktu. Tanpa parameter, hanya yang belum selesai.", emptyList(),
            listOf("kategori" to "Batasi pada satu kategori.", "termasuk_selesai" to "ya untuk menyertakan tugas yang sudah selesai.")))
        a.put(fn("selesaikan_tugas", "Menandai tugas selesai (dicentang), atau membukanya lagi. Pengingat tugas selesai dibatalkan.", listOf("id" to "Nomor tugas dari lihat_tugas, atau sebagian judulnya."),
            listOf("belum" to "ya untuk membuka lagi tugas yang sudah selesai.")))
        a.put(fn("ubah_tugas", "Mengubah tugas, termasuk memindah tenggat. Isi hanya bagian yang berubah.", listOf("id" to "Nomor tugas dari lihat_tugas."),
            listOf("judul" to "Nama baru.", "kategori" to "Kategori baru.", "tenggat" to "Tenggat baru.", "estimasi" to "Perkiraan waktu baru.",
                "bahan" to "Alat atau bahan baru.", "hari_bawa" to "Tanggal membawa baru.", "catatan" to "Catatan baru.")))
        a.put(fn("hapus_tugas", "Menghapus tugas. Pengguna diminta menyetujui dulu. Bisa dibatalkan dengan batalkan_terakhir.", listOf("id" to "Nomor tugas dari lihat_tugas.")))
        a.put(fn("buka_tugas", "Membuka layar daftar Tugas."))
        a.put(fn("statistik_produktivitas", "Statistik produktivitas dari tugas yang diselesaikan: jumlah selesai, ketepatan waktu, kecepatan pengerjaan rata-rata, jam dan hari paling aktif, dan perbandingan dengan periode sebelumnya.", emptyList(),
            listOf("periode" to "minggu (bawaan), bulan, atau tahun.", "lalu" to "ya untuk periode sebelumnya.")))
        a.put(fn("ringkasan_hari", "Ringkasan hari ini yang menyatukan acara kalender, tugas menurut prioritas, tenggat hari ini, statistik minggu ini, dan Mode Mentor. Pakai untuk 'ada apa hari ini' atau 'apa yang harus kukerjakan'."))
        a.put(fn("atur_mentor", "Mengatur Mode Mentor yang mengingatkan lebih sering saat tenggat tugas tinggal hari ini dan belum selesai. Tanpa parameter, menampilkan pengaturan sekarang.", emptyList(),
            listOf("jam" to "1 (tiap satu jam), 2 (tiap dua jam), atau mati.")))
        a.put(fn("buka_statistik", "Membuka layar Statistik produktivitas."))
        val periodeKet = "hari_ini, kemarin, minggu_ini, minggu_lalu, bulan_ini (bawaan), atau bulan_lalu."
        val lembarKet = "Nama lembar di Asta Keuangan; kosong berarti semua lembar."
        a.put(fn("keuangan_laporan", "Membaca laporan pengeluaran dari aplikasi Asta Keuangan: total, rata-rata per hari, perbandingan dengan periode sebelumnya, rincian per kategori, hari paling boros, dan pengeluaran terbesar. Satu-satunya sumber angka keuangan pengguna.",
            emptyList(), listOf("periode" to periodeKet, "dari" to "Awal rentang kustom, yyyy-MM-dd (menggantikan periode).",
                "sampai" to "Akhir rentang kustom, yyyy-MM-dd.", "lembar" to lembarKet)))
        a.put(fn("keuangan_daftar", "Daftar pengeluaran satu per satu (maksimal 30 terbaru) dari Asta Keuangan, lengkap dengan nomornya.",
            emptyList(), listOf("periode" to periodeKet, "dari" to "Awal rentang kustom, yyyy-MM-dd.", "sampai" to "Akhir rentang kustom, yyyy-MM-dd.", "lembar" to lembarKet)))
        a.put(fn("keuangan_lembar", "Daftar lembar dan kategori yang ada di Asta Keuangan."))
        a.put(fn("keuangan_catat", "Mencatat satu pengeluaran ke Asta Keuangan. Hanya atas permintaan langsung pengguna. Bisa dibatalkan dengan batalkan_terakhir.",
            listOf("jumlah" to "Jumlah rupiah sebagai angka, misalnya 25000 untuk 25 ribu.", "kategori" to "Kategori, misalnya Makan, Transportasi, Belanja, Tagihan, Hiburan, Kesehatan, atau Lainnya."),
            listOf("catatan" to "Keterangan singkat, misalnya nasi goreng.", "tanggal" to "yyyy-MM-dd; kosong berarti hari ini.",
                "lembar" to "Nama lembar; kosong berarti lembar pertama.", "jenis" to "keluar (bawaan, pengeluaran) atau masuk bila ini pemasukan seperti gaji, bonus, atau hadiah.")))
        a.put(fn("keuangan_arus", "Saldo dan arus kas dari Asta Keuangan: pemasukan, pengeluaran, surplus atau defisit bulan ini dan bulan-bulan sebelumnya.",
            emptyList(), listOf("lembar" to lembarKet)))
        a.put(fn("keuangan_target", "Daftar target tabungan di Asta Keuangan dengan progres dan perkiraan kapan tercapai."))
        a.put(fn("keuangan_setor", "Menyetor (atau menarik) uang ke satu target tabungan. Hanya atas permintaan langsung pengguna. Bisa dibatalkan dengan batalkan_terakhir.",
            listOf("target" to "Nama atau nomor target.", "jumlah" to "Jumlah rupiah sebagai angka."), listOf("arah" to "setor (bawaan) atau tarik.")))
        a.put(fn("keuangan_ekspor", "Membuat berkas Excel dari seluruh data Asta Keuangan, satu sheet per lembar, disimpan di Unduhan/Asta Keuangan."))
        a.put(fn("keuangan_buka", "Membuka aplikasi Asta Keuangan di layar pengguna."))
        a.put(fn("kebiasaan_hari_ini", "Membaca kebiasaan di Asta Kebiasaan untuk satu hari: mana yang sudah dan belum dicentang, beserta streak. Satu-satunya sumber data kebiasaan pengguna.",
            emptyList(), listOf("tanggal" to "yyyy-MM-dd, atau kemarin; kosong berarti hari ini.")))
        a.put(fn("kebiasaan_centang", "Mencentang (atau membatalkan centang) satu kebiasaan sebagai selesai. Hanya atas permintaan langsung pengguna. Bisa dibatalkan dengan batalkan_terakhir.",
            listOf("kebiasaan" to "Nama kebiasaan atau nomornya, misalnya olahraga."),
            listOf("tanggal" to "yyyy-MM-dd, atau kemarin; kosong berarti hari ini.", "selesai" to "ya (bawaan) atau tidak untuk membatalkan centang.")))
        a.put(fn("kebiasaan_tambah", "Menambah kebiasaan baru ke Asta Kebiasaan, hanya atas permintaan langsung pengguna.",
            listOf("nama" to "Nama kebiasaan, misalnya Minum air 8 gelas."),
            listOf("kategori" to "Kesehatan, Produktivitas, Pengembangan diri, atau lainnya.", "hari" to "Hari tertentu, misalnya senin rabu jumat, hari kerja, atau akhir pekan; kosong berarti setiap hari.",
                "kuota" to "Berapa kali seminggu (1 sampai 7), bila harinya bebas; menggantikan hari.", "jam" to "Jam pengingat harian, misalnya 07.30; kosong berarti tanpa pengingat.")))
        a.put(fn("kebiasaan_streak", "Streak (beruntun) satu kebiasaan atau semua kebiasaan di Asta Kebiasaan.",
            emptyList(), listOf("kebiasaan" to "Nama kebiasaan; kosong berarti semua.")))
        a.put(fn("kebiasaan_statistik", "Statistik keberhasilan kebiasaan: rata-rata, hari sempurna, kebiasaan terbaik dan yang perlu perhatian.",
            emptyList(), listOf("periode" to "minggu (bawaan) atau bulan.")))
        a.put(fn("kebiasaan_catatan", "Membaca atau menambah catatan harian di Asta Kebiasaan. Tanpa teks berarti membaca.",
            emptyList(), listOf("tanggal" to "yyyy-MM-dd; kosong berarti hari ini.", "teks" to "Isi catatan yang ditambahkan.")))
        a.put(fn("kebiasaan_buka", "Membuka aplikasi Asta Kebiasaan di layar pengguna."))
        a.put(fn("daftar_kontak", "Daftar nama kontak di Kontak Asta yang boleh ditelepon lewat WhatsApp."))
        a.put(fn("telepon_whatsapp", "Memulai panggilan WhatsApp ke kontak di Kontak Asta. Pengguna diminta menyetujui dulu. Tidak bisa mengakhiri panggilan.",
            listOf("nama" to "Nama kontak."), listOf("jenis" to "suara (bawaan) atau video.")))
        a.put(fn("buat_file", "Membuat berkas dari teks lengkap dan menyimpannya di Unduhan/Asta. Untuk laporan, ringkasan, surat, tabel. Format: txt, md, csv, html, pdf, docx, xlsx. Untuk docx, pdf, dan html, awali judul dengan # atau ##. Untuk xlsx dan csv, isi berupa baris dipisah koma.",
            listOf("nama" to "Nama berkas tanpa ekstensi.", "format" to "txt, md, csv, html, pdf, docx, atau xlsx.", "isi" to "Isi lengkap berkas.")))
        a.put(fn("salin_teks", "Menyalin teks ke papan klip pengguna.", listOf("teks" to "Teks yang disalin.")))
        a.put(fn("buka_izin_asta", "Membuka layar Izin Asta untuk mengatur izin tiap aplikasi, menghentikan Asta, dan membaca log."))
        return a
    }

    private fun urlAman(u: String): String? {
        val s = u.trim()
        return if (s.startsWith("https://", true) || s.startsWith("http://", true)) s else null
    }

    fun jalankan(ctx: Context, nama: String, args: JSONObject): String {
        return when (nama) {
            "waktu_sekarang" -> SimpleDateFormat("EEEE, d MMMM yyyy, 'pukul' HH:mm", Locale("id", "ID")).format(Date())
            "catat" -> {
                val t = args.optString("teks").trim()
                if (t.isEmpty()) return "Teks catatan kosong."
                val id = Catatan.tambah(ctx, t)
                catatUrung("catatan \"" + t.take(30) + "\"") { Catatan.hapus(ctx, id) }
                "Sudah dicatat."
            }
            "buka_catatan" -> Pembuka.buka(ctx, Intent(ctx, CatatanActivity::class.java), "Catatan")
            "atur_pengingat" -> Alarm.pengingat(ctx, args.optString("pesan"), args.optString("waktu"))
            "atur_alarm" -> Alarm.alarm(ctx, args.optString("jam"), args.optString("pesan"), args.optString("ulang"))
            "atur_timer" -> Alarm.timer(ctx, args.optString("detik"), args.optString("label"))
            "daftar_pengingat" -> Alarm.daftar(ctx)
            "hapus_pengingat" -> Alarm.hapus(ctx, args.optString("id"))
            "batalkan_terakhir" -> batalkanTerakhir()
            "cari_web" -> {
                val q = args.optString("pertanyaan").trim()
                if (q.isEmpty()) "Pertanyaan pencarian kosong." else Web.cari(ctx, q)
            }
            "baca_halaman" -> Web.bacaHalaman(args.optString("url"))
            "buka_situs" -> {
                val u = urlAman(args.optString("url")) ?: return "Hanya alamat http atau https yang boleh dibuka."
                Pembuka.buka(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(u)), "Situs")
            }
            "cari_youtube" -> {
                val j = args.optString("judul").trim()
                if (j.isEmpty()) return "Judul kosong."
                Pembuka.buka(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + URLEncoder.encode(j, "UTF-8"))), "YouTube")
            }
            "daftar_aplikasi" -> Aksi.daftarDiizinkan(ctx)
            "buka_aplikasi" -> Aksi.buka(ctx, args.optString("nama"))
            "kirim_teks_ke_aplikasi" -> Aksi.kirimTeks(ctx, args.optString("nama"), args.optString("teks"))
            "lihat_jadwal" -> KalenderAsta.lihat(ctx, args.optString("dari"), args.optString("sampai"))
            "tambah_acara" -> KalenderAsta.tambah(ctx, args.optString("judul"), args.optString("mulai"), args.optString("selesai"),
                args.optString("lokasi"), args.optString("ingatkan_menit"), args.optString("catatan"), args.optString("seharian"))
            "ubah_acara" -> KalenderAsta.ubah(ctx, args.optString("id"), args.optString("judul"), args.optString("mulai"), args.optString("selesai"),
                args.optString("lokasi"), args.optString("ingatkan_menit"), args.optString("catatan"))
            "hapus_acara" -> KalenderAsta.hapus(ctx, args.optString("id"))
            "lampir_catatan_acara" -> KalenderAsta.lampirCatatan(ctx, args.optString("id"), args.optString("judul"), args.optString("isi"))
            "buka_kalender" -> KalenderAsta.buka(ctx, args.optString("tanggal"))
            "simpan_memori" -> MemoriAsta.simpan(ctx, args.optString("kategori"), args.optString("isi"))
            "cari_memori" -> MemoriAsta.cari(ctx, args.optString("kata"), args.optString("kategori"))
            "ubah_memori" -> MemoriAsta.ubah(ctx, args.optString("id"), args.optString("kategori"), args.optString("isi"))
            "hapus_memori" -> MemoriAsta.hapus(ctx, args.optString("id"))
            "ekspor_memori" -> MemoriAsta.ekspor(ctx, args.optString("bulan"))
            "buka_memori" -> MemoriAsta.buka(ctx)
            "tanya_grup_ai" -> GrupAsta.tanya(ctx, args.optString("pertanyaan"), args.optString("anggota"))
            "buka_grup_ai" -> GrupAsta.buka(ctx)
            "tambah_tugas" -> TugasAsta.tambah(ctx, args.optString("judul"), args.optString("kategori"), args.optString("tenggat"), args.optString("estimasi"),
                args.optString("bahan"), args.optString("hari_bawa"), args.optString("catatan"))
            "lihat_tugas" -> TugasAsta.lihat(ctx, args.optString("kategori"), args.optString("termasuk_selesai"))
            "selesaikan_tugas" -> TugasAsta.selesai(ctx, args.optString("id"), args.optString("belum"))
            "ubah_tugas" -> TugasAsta.ubah(ctx, args.optString("id"), args.optString("judul"), args.optString("kategori"), args.optString("tenggat"),
                args.optString("estimasi"), args.optString("bahan"), args.optString("hari_bawa"), args.optString("catatan"))
            "hapus_tugas" -> TugasAsta.hapus(ctx, args.optString("id"))
            "buka_tugas" -> TugasAsta.buka(ctx)
            "statistik_produktivitas" -> TugasAsta.statistik(ctx, args.optString("periode"), args.optString("lalu"))
            "ringkasan_hari" -> TugasAsta.ringkasanHari(ctx)
            "atur_mentor" -> TugasAsta.aturMentor(ctx, args.optString("jam"))
            "buka_statistik" -> TugasAsta.bukaStatistik(ctx)
            "keuangan_laporan" -> Keuangan.laporan(ctx, args.optString("periode"), args.optString("dari"), args.optString("sampai"), args.optString("lembar"))
            "keuangan_daftar" -> Keuangan.daftar(ctx, args.optString("periode"), args.optString("dari"), args.optString("sampai"), args.optString("lembar"))
            "keuangan_lembar" -> Keuangan.lembar(ctx)
            "keuangan_catat" -> Keuangan.catat(ctx, args.optString("jumlah"), args.optString("kategori"), args.optString("catatan"),
                args.optString("tanggal"), args.optString("lembar"), args.optString("jenis"))
            "keuangan_arus" -> Keuangan.arus(ctx, args.optString("lembar"))
            "keuangan_target" -> Keuangan.target(ctx)
            "keuangan_setor" -> Keuangan.setor(ctx, args.optString("target"), args.optString("jumlah"), args.optString("arah"))
            "keuangan_ekspor" -> Keuangan.ekspor(ctx)
            "keuangan_buka" -> Keuangan.buka(ctx)
            "kebiasaan_hari_ini" -> Kebiasaan.hariIni(ctx, args.optString("tanggal"))
            "kebiasaan_centang" -> Kebiasaan.centang(ctx, args.optString("kebiasaan"), args.optString("tanggal"), args.optString("selesai"))
            "kebiasaan_tambah" -> Kebiasaan.tambah(ctx, args.optString("nama"), args.optString("kategori"), args.optString("hari"), args.optString("kuota"), args.optString("jam"))
            "kebiasaan_streak" -> Kebiasaan.streak(ctx, args.optString("kebiasaan"))
            "kebiasaan_statistik" -> Kebiasaan.statistik(ctx, args.optString("periode"))
            "kebiasaan_catatan" -> Kebiasaan.catatan(ctx, args.optString("tanggal"), args.optString("teks"))
            "kebiasaan_buka" -> Kebiasaan.buka(ctx)
            "daftar_kontak" -> KontakAsta.daftarTeks(ctx)
            "telepon_whatsapp" -> KontakAsta.teleponWhatsApp(ctx, args.optString("nama"), args.optString("jenis").trim().lowercase(Locale.ROOT) == "video")
            "buat_file" -> Berkas.buat(ctx, args.optString("nama"), args.optString("isi"), args.optString("format"))
            "salin_teks" -> {
                val t = args.optString("teks")
                if (t.isBlank()) return "Teks kosong."
                Handler(Looper.getMainLooper()).post {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("asta", t))
                }
                "Teks disalin ke papan klip."
            }
            "buka_izin_asta" -> Pembuka.buka(ctx, Intent(ctx, IzinActivity::class.java), "Izin Asta")
            else -> "Alat tidak dikenal."
        }
    }
}
