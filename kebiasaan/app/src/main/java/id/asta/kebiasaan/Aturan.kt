package id.asta.kebiasaan

import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

enum class Jenis { HARIAN, HARI, KUOTA }

/**
 * Satu kebiasaan. [hariMask]: bit 0 = Senin sampai bit 6 = Minggu (dipakai jenis HARI). [kuota]: berapa kali seminggu (jenis KUOTA).
 * [jamMenit]: jam pengingat dalam menit sejak tengah malam, -1 bila tanpa pengingat. [berhenti]: hari pertama kebiasaan tidak berlaku lagi
 * (diarsipkan), tanggal itu sendiri sudah tidak dihitung; riwayat sebelumnya tetap ada.
 */
class Kebiasaan(
    val id: Int,
    val nama: String,
    val kategori: String,
    val jenis: Jenis,
    val hariMask: Int,
    val kuota: Int,
    val jamMenit: Int,
    val mulai: LocalDate,
    val berhenti: LocalDate?,
)

class Streak(val sekarang: Int, val terpanjang: Int, val satuan: String)

class Hari(val jadwal: Int, val selesai: Int) {
    val persen: Int? get() = if (jadwal == 0) null else Math.round(selesai * 100.0 / jadwal).toInt()
}

class Titik(val label: String, val persen: Int, val ada: Boolean)

/** Aturan pelacak kebiasaan yang tidak bergantung pada Android, supaya bisa diuji di JVM. */
object Aturan {
    const val SEMUA_HARI = 127
    const val MAKS_NAMA = 60
    const val MAKS_KATEGORI = 30
    const val MAKS_CATATAN = 2000
    val KATEGORI_BAWAAN = listOf("Kesehatan", "Produktivitas", "Pengembangan diri")

    private val lokal = Locale("id", "ID")
    private val NAMA_HARI = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
    val NAMA_HARI_PENDEK = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    private val HARI_SINGKAT = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

    fun namaHari(d: LocalDate): String = NAMA_HARI[d.dayOfWeek.value - 1]

    fun bitHari(d: LocalDate): Int = 1 shl (d.dayOfWeek.value - 1)

    fun awalMinggu(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - 1).toLong())

    fun rapikanNama(s: String): String = s.trim().replace(Regex("\\s+"), " ").take(MAKS_NAMA)

    fun rapikanKategori(k: String): String {
        val t = k.trim().replace(Regex("\\s+"), " ").take(MAKS_KATEGORI)
        if (t.isEmpty()) return ""
        val baku = KATEGORI_BAWAAN.firstOrNull { it.equals(t, ignoreCase = true) }
        return baku ?: (t.substring(0, 1).uppercase(lokal) + t.substring(1))
    }

    // ---------- jadwal ----------

    fun aktif(k: Kebiasaan, tgl: LocalDate): Boolean = !tgl.isBefore(k.mulai) && (k.berhenti == null || tgl.isBefore(k.berhenti))

    /** Hari yang ditentukan jadwalnya (jenis HARIAN dan HARI). Jenis KUOTA tidak terikat hari tertentu. */
    fun terjadwal(k: Kebiasaan, tgl: LocalDate): Boolean = aktif(k, tgl) && when (k.jenis) {
        Jenis.HARIAN -> true
        Jenis.HARI -> k.hariMask and bitHari(tgl) != 0
        Jenis.KUOTA -> false
    }

    fun jadwalTeks(k: Kebiasaan): String = when (k.jenis) {
        Jenis.HARIAN -> "Setiap hari"
        Jenis.KUOTA -> "${k.kuota}x seminggu"
        Jenis.HARI -> when (k.hariMask) {
            SEMUA_HARI -> "Setiap hari"
            31 -> "Hari kerja (Sen-Jum)"
            96 -> "Akhir pekan (Sab-Min)"
            else -> (0..6).filter { k.hariMask and (1 shl it) != 0 }.joinToString(", ") { HARI_SINGKAT[it] }
        }
    }

    fun jamTeks(menit: Int): String = if (menit < 0) "" else String.format(Locale.ROOT, "%02d.%02d", menit / 60, menit % 60)

    /** Membaca "senin rabu jumat", "sen,rab", "hari kerja", "akhir pekan", "setiap hari". Null kalau tidak ada hari yang dikenali. */
    fun bacaHari(teks: String): Int? {
        val t = teks.trim().lowercase(lokal)
        if (t.isEmpty()) return null
        if (t.contains("setiap hari") || t.contains("tiap hari") || t == "harian") return SEMUA_HARI
        if (t.contains("hari kerja")) return 31
        if (t.contains("akhir pekan") || t.contains("weekend")) return 96
        var mask = 0
        val daftar = listOf(
            listOf("senin", "sen"), listOf("selasa", "sel"), listOf("rabu", "rab"), listOf("kamis", "kam"),
            listOf("jumat", "jum'at", "jum"), listOf("sabtu", "sab"), listOf("minggu", "ahad", "min"),
        )
        for (kata in t.split(Regex("[^\\p{L}']+"))) {
            if (kata.isEmpty()) continue
            for ((i, alias) in daftar.withIndex()) if (kata in alias) mask = mask or (1 shl i)
        }
        return if (mask == 0) null else mask
    }

    /** Membaca "07.30", "7:30", "0730", "19". Null kalau tidak dimengerti; kosong atau "tidak" berarti tanpa pengingat (-1). */
    fun bacaJam(teks: String): Int? {
        val t = teks.trim().lowercase(lokal)
        if (t.isEmpty() || t in listOf("tidak", "tanpa", "none", "mati")) return -1
        val m = Regex("^(\\d{1,2})(?:[.:]?(\\d{2}))?$").matchEntire(t) ?: return null
        val j = m.groupValues[1].toInt()
        val mnt = if (m.groupValues[2].isEmpty()) 0 else m.groupValues[2].toInt()
        if (j > 23 || mnt > 59) return null
        return j * 60 + mnt
    }

    // ---------- minggu ----------

    /** Rentang hari kebiasaan ini berlaku dalam minggu yang dimulai [awal], dibatasi sampai [sampai] bila diberikan. Kosong bila tidak ada. */
    private fun rentangAktif(k: Kebiasaan, awal: LocalDate, sampai: LocalDate?): Pair<LocalDate, LocalDate>? {
        var dari = if (awal.isBefore(k.mulai)) k.mulai else awal
        var ke = awal.plusDays(6)
        if (k.berhenti != null && !ke.isBefore(k.berhenti)) ke = k.berhenti.minusDays(1)
        if (sampai != null && ke.isAfter(sampai)) ke = sampai
        return if (ke.isBefore(dari)) null else dari to ke
    }

    /**
     * Target dalam satu minggu: jumlah hari terjadwal (HARIAN dan HARI) atau kuota (KUOTA, paling banyak sebanyak hari yang berlaku
     * di minggu itu, supaya minggu pertama yang dimulai di tengah minggu tidak mustahil). [sampai] membatasi hitungan hari terjadwal
     * (minggu berjalan tidak menghitung hari yang belum tiba); kuota tidak dibatasi karena berupa target mingguan.
     */
    fun targetMinggu(k: Kebiasaan, awal: LocalDate, sampai: LocalDate?): Int {
        if (k.jenis == Jenis.KUOTA) {
            val r = rentangAktif(k, awal, null) ?: return 0
            val panjang = (r.second.toEpochDay() - r.first.toEpochDay() + 1).toInt()
            return minOf(k.kuota, panjang)
        }
        val r = rentangAktif(k, awal, sampai) ?: return 0
        var n = 0
        var d = r.first
        while (!d.isAfter(r.second)) {
            if (terjadwal(k, d)) n++
            d = d.plusDays(1)
        }
        return n
    }

    /** Berapa kali tercapai dalam minggu itu: hari terjadwal yang dicentang, atau semua centang di hari yang berlaku untuk KUOTA. */
    fun capaianMinggu(k: Kebiasaan, centang: Set<LocalDate>, awal: LocalDate, sampai: LocalDate?): Int {
        val r = rentangAktif(k, awal, sampai) ?: return 0
        var n = 0
        var d = r.first
        while (!d.isAfter(r.second)) {
            if (d in centang && (k.jenis == Jenis.KUOTA || terjadwal(k, d))) n++
            d = d.plusDays(1)
        }
        return n
    }

    // ---------- streak ----------

    /**
     * Hari beruntun (HARIAN dan HARI: hari terjadwal yang berturut-turut dicentang; hari tidak terjadwal tidak memutus) atau
     * minggu beruntun (KUOTA: minggu yang kuotanya terpenuhi). Periode yang sedang berjalan dan belum terpenuhi tidak memutus streak.
     */
    fun streak(k: Kebiasaan, centang: Set<LocalDate>, hariIni: LocalDate): Streak {
        val hasil = ArrayList<Boolean>()
        var terakhirBerjalan = false
        val akhir = if (k.berhenti != null && !hariIni.isBefore(k.berhenti)) k.berhenti.minusDays(1) else hariIni
        if (k.jenis == Jenis.KUOTA) {
            var w = awalMinggu(k.mulai)
            val wAkhir = awalMinggu(akhir)
            while (!w.isAfter(wAkhir)) {
                val target = targetMinggu(k, w, null)
                if (target > 0) {
                    hasil.add(capaianMinggu(k, centang, w, null) >= target)
                    terakhirBerjalan = w == awalMinggu(hariIni)
                }
                w = w.plusWeeks(1)
            }
        } else {
            var d = k.mulai
            while (!d.isAfter(akhir)) {
                if (terjadwal(k, d)) {
                    hasil.add(d in centang)
                    terakhirBerjalan = d == hariIni
                }
                d = d.plusDays(1)
            }
        }
        var terpanjang = 0
        var run = 0
        for (b in hasil) {
            if (b) { run++; if (run > terpanjang) terpanjang = run } else run = 0
        }
        var i = hasil.size - 1
        if (i >= 0 && !hasil[i] && terakhirBerjalan) i--
        var sekarang = 0
        while (i >= 0 && hasil[i]) { sekarang++; i-- }
        return Streak(sekarang, terpanjang, if (k.jenis == Jenis.KUOTA) "minggu" else "hari")
    }

    fun streakTeks(s: Streak): String = if (s.sekarang == 0) "belum beruntun" else s.sekarang.toString() + " " + s.satuan + " beruntun"

    // ---------- ringkasan dan persentase ----------

    /** Satu hari: jumlah yang terjadwal atau dicentang, dan jumlah yang dicentang. Centang di hari tidak terjadwal dihitung sebagai bonus. */
    fun hari(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, tgl: LocalDate): Hari {
        var jadwal = 0
        var selesai = 0
        for (k in daftar) {
            if (!aktif(k, tgl)) continue
            val dicentang = tgl in (centang[k.id] ?: emptySet())
            if (terjadwal(k, tgl) || dicentang) {
                jadwal++
                if (dicentang) selesai++
            }
        }
        return Hari(jadwal, selesai)
    }

    /** Capaian satu minggu: jumlah tercapai (dibatasi target tiap kebiasaan) dan total target. */
    fun minggu(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, awal: LocalDate, hariIni: LocalDate): Hari {
        var target = 0
        var capai = 0
        for (k in daftar) {
            val t = targetMinggu(k, awal, hariIni)
            if (t == 0) continue
            target += t
            capai += minOf(t, capaianMinggu(k, centang[k.id] ?: emptySet(), awal, hariIni))
        }
        return Hari(target, capai)
    }

    private fun persenAtauNol(h: Hari) = h.persen ?: 0

    /** Persentase keberhasilan per hari untuk [n] hari terakhir sampai [hariIni]. Hari tanpa jadwal ditandai ada = false. */
    fun harianTitik(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, hariIni: LocalDate, n: Int): List<Titik> =
        (n - 1 downTo 0).map { i ->
            val d = hariIni.minusDays(i.toLong())
            val h = hari(daftar, centang, d)
            val label = if (n <= 7) HARI_SINGKAT[d.dayOfWeek.value - 1] else d.dayOfMonth.toString()
            Titik(label, persenAtauNol(h), h.jadwal > 0)
        }

    /** Persentase keberhasilan per minggu untuk [n] minggu terakhir, berakhir di minggu [hariIni]. */
    fun mingguanTitik(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, hariIni: LocalDate, n: Int): List<Titik> =
        (n - 1 downTo 0).map { i ->
            val awal = awalMinggu(hariIni).minusWeeks(i.toLong())
            val h = minggu(daftar, centang, awal, hariIni)
            Titik(awal.dayOfMonth.toString() + "/" + awal.monthValue, persenAtauNol(h), h.jadwal > 0)
        }

    /** Persentase keberhasilan satu kebiasaan dalam [hari] hari terakhir (HARIAN dan HARI per hari, KUOTA per minggu). Null kalau belum ada target. */
    fun persenKebiasaan(k: Kebiasaan, centang: Set<LocalDate>, hariIni: LocalDate, hari: Int = 30): Int? {
        val dari = hariIni.minusDays((hari - 1).toLong())
        var target = 0
        var capai = 0
        if (k.jenis == Jenis.KUOTA) {
            var w = awalMinggu(dari)
            while (!w.isAfter(hariIni)) {
                val t = targetMinggu(k, w, hariIni)
                if (t > 0) {
                    target += t
                    capai += minOf(t, capaianMinggu(k, centang, w, hariIni))
                }
                w = w.plusWeeks(1)
            }
        } else {
            var d = dari
            while (!d.isAfter(hariIni)) {
                if (terjadwal(k, d)) {
                    target++
                    if (d in centang) capai++
                }
                d = d.plusDays(1)
            }
        }
        return if (target == 0) null else Math.round(capai * 100.0 / target).toInt()
    }

    /** Baris satu kebiasaan untuk daftar teks (jawaban suara). */
    fun baris(k: Kebiasaan, dicentang: Boolean, s: Streak, capaianKuota: Int): String {
        val sb = StringBuilder("#").append(k.id).append(if (dicentang) " [selesai] " else " [belum] ").append(k.nama)
        if (k.kategori.isNotBlank()) sb.append(" (").append(k.kategori).append(')')
        if (k.jenis == Jenis.KUOTA) sb.append(", ").append(capaianKuota).append('/').append(k.kuota).append(" minggu ini")
        sb.append(", ").append(streakTeks(s))
        if (k.jamMenit >= 0) sb.append(", pengingat ").append(jamTeks(k.jamMenit))
        return sb.toString()
    }

    // ---------- pengingat ----------

    /** Perlu diingatkan pada [tgl] bila punya jam, berlaku, dan belum dicentang (KUOTA: kuota minggu itu belum terpenuhi). */
    fun perluDiingatkan(k: Kebiasaan, tgl: LocalDate, centang: Set<LocalDate>): Boolean {
        if (k.jamMenit < 0 || !aktif(k, tgl) || tgl in centang) return false
        return when (k.jenis) {
            Jenis.KUOTA -> {
                val w = awalMinggu(tgl)
                capaianMinggu(k, centang, w, null) < targetMinggu(k, w, null)
            }
            else -> terjadwal(k, tgl)
        }
    }

    /** Waktu pengingat berikutnya (milidetik) yang lebih besar dari [sekarangMs], dalam 14 hari ke depan; null kalau tidak ada. */
    fun slotBerikut(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, sekarangMs: Long, zona: ZoneId): Long? {
        val hariMulai = java.time.Instant.ofEpochMilli(sekarangMs).atZone(zona).toLocalDate()
        var terbaik: Long? = null
        for (offset in 0..14) {
            val d = hariMulai.plusDays(offset.toLong())
            for (k in daftar) {
                if (!perluDiingatkan(k, d, centang[k.id] ?: emptySet())) continue
                val w = d.atTime(k.jamMenit / 60, k.jamMenit % 60).atZone(zona).toInstant().toEpochMilli()
                if (w > sekarangMs && (terbaik == null || w < terbaik)) terbaik = w
            }
            if (terbaik != null) break
        }
        return terbaik
    }

    /** Kebiasaan yang jamnya tepat [menit] dan perlu diingatkan pada [tgl]. */
    fun jatuhTempo(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, tgl: LocalDate, menit: Int): List<Kebiasaan> =
        daftar.filter { it.jamMenit == menit && perluDiingatkan(it, tgl, centang[it.id] ?: emptySet()) }.sortedBy { it.id }

    class Pesan(val judul: String, val isi: String)

    fun pesan(daftar: List<Pair<Kebiasaan, Streak>>, nama: String): Pesan {
        val sapa = if (nama.isBlank()) "" else nama.trim() + ", "
        val judul = if (daftar.size == 1) "Waktunya: " + daftar[0].first.nama else "Waktunya ${daftar.size} kebiasaan"
        val teks = daftar.take(4).joinToString("; ") { (k, s) ->
            k.nama + if (s.sekarang >= 2) " (" + streakTeks(s) + ", jaga jangan putus)" else ""
        } + if (daftar.size > 4) "; dan " + (daftar.size - 4) + " lagi" else ""
        return Pesan(judul, sapa + "saatnya: " + teks + ".")
    }
}
