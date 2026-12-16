package id.asta.app

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Satu panggilan alat hasil terjemahan perintah (dari jalur cepat atau dari model lokal). */
class Panggilan(val nama: String, val args: Map<String, String>)

/** Hasil membaca keluaran model: alat untuk dijalankan, jawaban biasa, atau kegagalan dengan pesan ramah. */
sealed class Urai {
    class Alat(val panggilan: Panggilan) : Urai()
    class Teks(val isi: String) : Urai()
    class Gagal(val pesan: String) : Urai()
}

/**
 * Otak mode offline yang tidak bergantung pada Android: daftar alat yang boleh dipakai tanpa internet, penyusun prompt untuk
 * model kecil, pembaca keluaran model, pengaman, dan jalur cepat berbasis aturan yang jalan tanpa model sama sekali.
 *
 * Model kecil (1-2 miliar parameter) tidak andal memakai function calling bawaan, jadi di sini formatnya dibuat sesederhana
 * mungkin: model cukup menulis "ALAT: nama" lalu baris "kunci: nilai". Apa pun yang tidak cocok daftar ditolak.
 */
object LokalAturan {
    class Def(val nama: String, val ket: String, val wajib: List<String>, val opsional: List<String> = emptyList())

    /** Hanya alat yang aman dan berguna tanpa internet. Tidak ada penghapusan, kirim pesan, telepon, atau berkas. */
    val ALAT: List<Def> = listOf(
        Def("waktu_sekarang", "jam, tanggal, atau hari ini", emptyList()),
        Def("catat", "menyimpan catatan", listOf("teks")),
        Def("atur_alarm", "alarm pada jam tertentu", listOf("jam"), listOf("pesan", "ulang")),
        Def("atur_timer", "timer hitung mundur", listOf("detik"), listOf("label")),
        Def("atur_pengingat", "pengingat pada waktu tertentu", listOf("pesan", "waktu")),
        Def("daftar_pengingat", "melihat alarm, timer, pengingat aktif", emptyList()),
        Def("batalkan_terakhir", "membatalkan tindakan terakhir", emptyList()),
        Def("lihat_jadwal", "melihat acara kalender", emptyList(), listOf("dari", "sampai")),
        Def("tambah_acara", "menambah acara kalender", listOf("judul", "mulai"), listOf("lokasi")),
        Def("tambah_tugas", "mencatat tugas atau PR", listOf("judul"), listOf("tenggat", "kategori")),
        Def("lihat_tugas", "melihat daftar tugas", emptyList()),
        Def("selesaikan_tugas", "menandai tugas selesai", listOf("id")),
        Def("ringkasan_hari", "ringkasan acara dan tugas hari ini", emptyList()),
        Def("simpan_memori", "mengingat satu hal tentang pengguna", listOf("isi")),
        Def("cari_memori", "mencari hal yang diingat", emptyList(), listOf("kata")),
        Def("buka_aplikasi", "membuka aplikasi", listOf("nama")),
        Def("keuangan_catat", "mencatat pengeluaran atau pemasukan", listOf("jumlah", "kategori"), listOf("catatan", "jenis")),
        Def("keuangan_laporan", "total pengeluaran", emptyList(), listOf("periode")),
        Def("keuangan_arus", "saldo dan arus kas", emptyList()),
        Def("kebiasaan_hari_ini", "kebiasaan hari ini", emptyList()),
        Def("kebiasaan_centang", "mencentang kebiasaan selesai", listOf("kebiasaan")),
    )

    private val peta = ALAT.associateBy { it.nama }
    private val fmtJam = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, 'pukul' HH:mm", Locale("id", "ID"))
    private val fmtIso = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    private val namaHari = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

    /** Prompt satu putaran untuk model kecil. Sengaja pendek: setiap token menambah waktu tunggu di ponsel. */
    fun prompt(perintah: String, sekarang: LocalDateTime): String {
        val sb = StringBuilder()
        sb.append("Kamu Asta, asisten suara di ponsel. Ponsel sedang tanpa internet. Tugasmu: ubah perintah pengguna menjadi SATU alat dari daftar, atau jawab singkat dalam bahasa Indonesia.\n\n")
        sb.append("Sekarang: ").append(sekarang.format(fmtJam)).append(" (").append(sekarang.toLocalDate()).append(").\n")
        sb.append("Besok = ").append(sekarang.toLocalDate().plusDays(1)).append(", lusa = ").append(sekarang.toLocalDate().plusDays(2)).append(".\n\n")
        sb.append("Alat:\n")
        for (d in ALAT) {
            sb.append("- ").append(d.nama).append(": ").append(d.ket)
            val a = d.wajib.map { it } + d.opsional.map { "$it?" }
            if (a.isNotEmpty()) sb.append(" (").append(a.joinToString(", ")).append(")")
            sb.append("\n")
        }
        sb.append("\nFormat jawaban untuk alat (tanpa kata lain):\nALAT: nama_alat\nkunci: nilai\n\n")
        sb.append("Jam ditulis HH:mm. Waktu ditulis yyyy-MM-ddTHH:mm. Jumlah uang ditulis angka saja.\n")
        sb.append("Bila bukan perintah untuk alat, tulis: JAWAB: lalu jawaban singkat. Jangan mengarang info terkini; bila tidak tahu, katakan perlu internet.\n\n")
        sb.append("Contoh:\nPerintah: bangunkan aku jam setengah tujuh\nALAT: atur_alarm\njam: 06:30\npesan: bangun\n\n")
        sb.append("Perintah: tadi makan siang 25 ribu\nALAT: keuangan_catat\njumlah: 25000\nkategori: Makan\ncatatan: makan siang\n\n")
        sb.append("Perintah: ingatkan aku besok jam 8 telepon ibu\nALAT: atur_pengingat\npesan: telepon ibu\nwaktu: ").append(sekarang.toLocalDate().plusDays(1)).append("T08:00\n\n")
        sb.append("Perintah: ada tugas apa saja\nALAT: lihat_tugas\n\n")
        sb.append("Perintah: ").append(perintah.trim().take(300)).append("\n")
        return sb.toString()
    }

    /** Membaca keluaran model. Toleran terhadap pagar kode, huruf besar-kecil, dan teks pembuka yang tidak diminta. */
    fun urai(keluaran: String, sekarang: LocalDateTime): Urai {
        val baris = keluaran.replace("```", "").lines().map { it.trim() }
        val i = baris.indexOfFirst { it.uppercase(Locale.ROOT).startsWith("ALAT:") }
        if (i < 0) {
            val j = baris.indexOfFirst { it.uppercase(Locale.ROOT).startsWith("JAWAB:") }
            val teks = if (j >= 0) (baris[j].substringAfter(':') + "\n" + baris.drop(j + 1).joinToString("\n")).trim()
            else keluaran.replace("```", "").trim()
            return if (teks.isEmpty()) Urai.Gagal("Model tidak memberi jawaban.") else Urai.Teks(teks.take(500))
        }
        val nama = baris[i].substringAfter(':').trim().lowercase(Locale.ROOT).removeSurrounding("`").trim()
        val def = peta[nama] ?: return Urai.Gagal("Perintah itu belum bisa saya lakukan saat offline.")
        val args = LinkedHashMap<String, String>()
        for (b in baris.drop(i + 1)) {
            if (b.isEmpty()) { if (args.isNotEmpty()) break else continue }
            if (b.uppercase(Locale.ROOT).startsWith("ALAT:") || b.uppercase(Locale.ROOT).startsWith("PERINTAH:")) break
            val k = b.substringBefore(':', "").trim().lowercase(Locale.ROOT)
            if (k.isEmpty() || k == b) continue
            val v = b.substringAfter(':').trim().trim('"')
            if ((k in def.wajib || k in def.opsional) && v.isNotEmpty()) args[k] = v
        }
        return periksa(Panggilan(def.nama, args), sekarang)
    }

    /** Melengkapi dan memeriksa argumen. Nilai waktu diseragamkan karena model kecil sering salah format. */
    fun periksa(p: Panggilan, sekarang: LocalDateTime): Urai {
        val def = peta[p.nama] ?: return Urai.Gagal("Perintah itu belum bisa saya lakukan saat offline.")
        val a = LinkedHashMap(p.args)
        for (w in def.wajib) if (a[w].isNullOrBlank()) return Urai.Gagal("Saya kurang menangkap " + bagian(w) + ". Bisa diulang lebih lengkap?")
        a["jam"]?.let { j -> a["jam"] = jam(j) ?: return Urai.Gagal("Jam \"$j\" tidak saya kenali. Coba sebut dengan angka, misalnya jam 7 atau 07.30.") }
        a["waktu"]?.let { w -> a["waktu"] = waktu(w, sekarang) ?: return Urai.Gagal("Waktu \"$w\" tidak saya kenali. Coba sebut, misalnya besok jam 8.") }
        a["mulai"]?.let { w -> a["mulai"] = waktu(w, sekarang) ?: return Urai.Gagal("Waktu mulai \"$w\" tidak saya kenali.") }
        a["detik"]?.let { d -> a["detik"] = (d.filter { it.isDigit() }.toLongOrNull()?.takeIf { it in 1..86400 } ?: return Urai.Gagal("Durasi timer tidak saya kenali.")).toString() }
        a["jumlah"]?.let { j -> a["jumlah"] = j.filter { it.isDigit() }.takeIf { it.isNotEmpty() } ?: return Urai.Gagal("Jumlah uangnya tidak saya kenali.") }
        return Urai.Alat(Panggilan(p.nama, a))
    }

    private fun bagian(k: String) = when (k) {
        "teks" -> "isi catatannya"; "jam" -> "jamnya"; "detik" -> "durasinya"; "pesan" -> "pesannya"; "waktu" -> "waktunya"
        "judul" -> "judulnya"; "mulai" -> "waktu mulainya"; "id" -> "nomornya"; "isi" -> "isinya"; "nama" -> "namanya"
        "jumlah" -> "jumlahnya"; "kategori" -> "kategorinya"; else -> k
    }

    /** "7", "07.30", "7:5", "19:00" -> "HH:mm"; selain itu null. */
    fun jam(s: String): String? {
        val m = Regex("^\\s*(\\d{1,2})(?:[.:](\\d{1,2}))?\\s*$").find(s) ?: return null
        val h = m.groupValues[1].toInt()
        val mn = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (h !in 0..23 || mn !in 0..59) return null
        return String.format(Locale.ROOT, "%02d:%02d", h, mn)
    }

    /** Menerima yyyy-MM-ddTHH:mm, "HH:mm", "besok 08.00", "lusa 7", "hari ini 20:00". Jam tanpa tanggal yang sudah lewat jatuh ke besok. */
    fun waktu(s: String, sekarang: LocalDateTime): String? {
        val t = s.trim().replace(' ', 'T').let { if (Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{1,2}[.:]\\d{2}.*").matches(it)) it else s.trim().lowercase(Locale.ROOT) }
        Regex("^(\\d{4}-\\d{2}-\\d{2})[T ](\\d{1,2}[.:]?\\d{0,2})").find(s.trim())?.let {
            val tgl = try { LocalDate.parse(it.groupValues[1]) } catch (e: Exception) { return null }
            val j = jam(it.groupValues[2].trimEnd('.', ':').ifEmpty { "0" }) ?: return null
            return tgl.toString() + "T" + j
        }
        val ke = t.lowercase(Locale.ROOT)
        var tgl: LocalDate? = null
        var sisa = ke
        for ((kata, plus) in listOf("hari ini" to 0L, "besok" to 1L, "lusa" to 2L)) {
            if (ke.startsWith(kata)) { tgl = sekarang.toLocalDate().plusDays(plus); sisa = ke.removePrefix(kata).replace("jam", "").trim(); break }
        }
        sisa = sisa.replace("jam", "").trim()
        val j = jam(sisa) ?: return null
        if (tgl == null) {
            val c = LocalDateTime.of(sekarang.toLocalDate(), java.time.LocalTime.parse(j))
            tgl = if (c.isAfter(sekarang)) sekarang.toLocalDate() else sekarang.toLocalDate().plusDays(1)
        }
        return tgl.toString() + "T" + j
    }

    // ---------- jalur cepat tanpa model ----------

    private val reJam = Regex("^(?:asta[, ]+)?(?:jam berapa|pukul berapa|sekarang jam berapa|tanggal berapa|hari apa|hari ini hari apa|tanggal berapa sekarang)\\b.*$", RegexOption.IGNORE_CASE)
    private val reAlarm = Regex("^(?:asta[, ]+)?(?:tolong )?(?:pasang|buat|atur|set|bangunkan)(?: (?:kan|aku))*\\s*(?:alarm\\s*)?(?:aku\\s*)?(?:jam|pukul)\\s+(\\d{1,2}(?:[.:]\\d{2})?)(?:\\s*(pagi|siang|sore|malam))?(?:\\s+(?:untuk|buat|karena)\\s+(.+))?$", RegexOption.IGNORE_CASE)
    private val reTimer = Regex("^(?:asta[, ]+)?(?:tolong )?(?:pasang|buat|atur|mulai|set)?\\s*timer\\s+(?:selama\\s+)?(\\d+)\\s*(detik|menit|jam)(?:\\s+(?:untuk|buat)\\s+(.+))?$", RegexOption.IGNORE_CASE)
    private val reCatat = Regex("^(?:asta[, ]+)?(?:tolong )?(?:catat|catatkan)(?: bahwa| ya)?\\s+(.+)$", RegexOption.IGNORE_CASE)

    /** Perintah yang bisa dipahami dengan aturan sederhana, jadi tetap jalan walau model belum dipasang atau sedang dimuat. */
    fun cepat(perintah: String): Panggilan? {
        val t = perintah.trim().trimEnd('.', '!', '?')
        if (reJam.matches(t)) return Panggilan("waktu_sekarang", emptyMap())
        reAlarm.find(t)?.let { m ->
            var j = m.groupValues[1].replace('.', ':')
            val h0 = j.substringBefore(':').toIntOrNull() ?: return null
            val per = m.groupValues[2].lowercase(Locale.ROOT)
            val h = if ((per == "sore" || per == "malam") && h0 in 1..11) h0 + 12 else if (per == "malam" && h0 == 12) 0 else h0
            j = jam(h.toString() + (if (':' in j) ":" + j.substringAfter(':') else "")) ?: return null
            val a = linkedMapOf("jam" to j)
            m.groupValues[3].trim().takeIf { it.isNotEmpty() }?.let { a["pesan"] = it }
            return Panggilan("atur_alarm", a)
        }
        reTimer.find(t)?.let { m ->
            val n = m.groupValues[1].toLongOrNull() ?: return null
            val detik = when (m.groupValues[2].lowercase(Locale.ROOT)) { "menit" -> n * 60; "jam" -> n * 3600; else -> n }
            val a = linkedMapOf("detik" to detik.toString())
            m.groupValues[3].trim().takeIf { it.isNotEmpty() }?.let { a["label"] = it }
            return Panggilan("atur_timer", a)
        }
        reCatat.find(t)?.let { return Panggilan("catat", mapOf("teks" to it.groupValues[1].trim())) }
        return null
    }

    /** Memendekkan hasil alat untuk dibacakan: potong di batas baris, dan beri tahu bahwa sisanya ada di aplikasi. */
    fun ringkas(hasil: String, batas: Int = 420): String {
        val h = hasil.trim()
        if (h.length <= batas) return h
        val potong = h.take(batas).let { p -> p.lastIndexOf('\n').takeIf { it > batas / 2 }?.let { p.take(it) } ?: p }
        return potong.trimEnd() + "\n(Masih ada lagi; lihat selengkapnya di aplikasinya.)"
    }
}
