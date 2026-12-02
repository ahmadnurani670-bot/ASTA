package id.asta.keuangan

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Satu rentang waktu laporan. [akhir] termasuk. [jenis]: hari, minggu (Senin-Minggu), bulan, atau rentang. */
class Periode(val jenis: String, val awal: LocalDate, val akhir: LocalDate, val judul: String, val kunci: String)

class Ringkas(
    val total: Long,
    val jumlah: Int,
    val perKategori: List<Pair<String, Long>>,
    val perHari: Map<LocalDate, Long>,
    val terbesar: Transaksi?,
)

object Laporan {
    fun buat(jenis: String, titik: LocalDate): Periode = when (jenis) {
        "minggu" -> {
            val a = titik.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val z = a.plusDays(6)
            Periode("minggu", a, z, "minggu " + Tgl.pendek(a) + " - " + Tgl.penuh(z), "M-$a")
        }
        "bulan" -> {
            val a = titik.withDayOfMonth(1)
            val z = a.with(TemporalAdjusters.lastDayOfMonth())
            Periode("bulan", a, z, Tgl.bulanTahun(a), "B-" + a.toString().take(7))
        }
        else -> Periode("hari", titik, titik, Tgl.hari(titik) + " " + titik.year, "H-$titik")
    }

    fun rentang(a: LocalDate, z: LocalDate): Periode {
        val awal = if (a.isAfter(z)) z else a
        val akhir = if (a.isAfter(z)) a else z
        return Periode("rentang", awal, akhir, Tgl.penuh(awal) + " - " + Tgl.penuh(akhir), "R-$awal-$akhir")
    }

    /** Menggeser [n] periode (negatif = ke belakang). */
    fun geser(p: Periode, n: Int): Periode = buat(
        p.jenis,
        when (p.jenis) {
            "minggu" -> p.awal.plusWeeks(n.toLong())
            "bulan" -> p.awal.plusMonths(n.toLong())
            else -> p.awal.plusDays(n.toLong())
        },
    )

    /** Nama periode yang dipakai Asta. Null kalau tidak dikenali; kosong berarti bulan ini. */
    fun dariNama(nama: String?, hariIni: LocalDate = LocalDate.now()): Periode? =
        when (nama?.trim()?.lowercase(Locale.ROOT)?.replace(' ', '_')) {
            null, "", "bulan_ini" -> buat("bulan", hariIni)
            "hari_ini" -> buat("hari", hariIni)
            "kemarin" -> buat("hari", hariIni.minusDays(1))
            "minggu_ini" -> buat("minggu", hariIni)
            "minggu_lalu" -> geser(buat("minggu", hariIni), -1)
            "bulan_lalu" -> geser(buat("bulan", hariIni), -1)
            else -> null
        }

    fun hitung(daftar: List<Transaksi>): Ringkas {
        val kat = LinkedHashMap<String, Long>()
        val hari = HashMap<LocalDate, Long>()
        var total = 0L
        var terbesar: Transaksi? = null
        for (t in daftar) {
            total += t.jumlah
            kat[t.kategori] = (kat[t.kategori] ?: 0L) + t.jumlah
            val d = LocalDate.parse(t.tanggal)
            hari[d] = (hari[d] ?: 0L) + t.jumlah
            if (terbesar == null || t.jumlah > terbesar.jumlah) terbesar = t
        }
        return Ringkas(total, daftar.size, kat.entries.sortedByDescending { it.value }.map { it.key to it.value }, hari, terbesar)
    }

    /** Total per hari untuk grafik, satu entri untuk setiap tanggal di dalam periode. */
    fun perHariUrut(p: Periode, r: Ringkas): List<Pair<LocalDate, Long>> {
        val hasil = ArrayList<Pair<LocalDate, Long>>()
        var d = p.awal
        while (!d.isAfter(p.akhir)) {
            hasil.add(d to (r.perHari[d] ?: 0L))
            d = d.plusDays(1)
        }
        return hasil
    }

    /** Teks laporan lengkap. Dipakai layar laporan, laporan otomatis, dan jawaban untuk Asta. */
    fun teks(s: Sumber, p: Periode, lembarId: Long?, namaLembar: String?, hariIni: LocalDate = LocalDate.now()): String {
        val r = hitung(s.cari(lembarId, p.awal, p.akhir))
        val sb = StringBuilder()
        sb.append("Laporan pengeluaran ").append(p.judul).append(" (").append(namaLembar ?: "semua lembar").append(")\n")
        if (r.jumlah == 0) {
            sb.append("Belum ada pengeluaran tercatat pada periode ini.")
            return sb.toString()
        }
        sb.append("Total: ").append(Uang.rp(r.total)).append(" dalam ").append(r.jumlah).append(" transaksi.\n")

        val akhirHitung = if (hariIni.isBefore(p.akhir)) hariIni else p.akhir
        val hariBerjalan = maxOf(1L, ChronoUnit.DAYS.between(p.awal, akhirHitung) + 1)
        if (p.jenis != "hari") {
            sb.append("Rata-rata per hari: ").append(Uang.rp(r.total / hariBerjalan)).append(".\n")
        }

        if (p.jenis == "minggu" || p.jenis == "bulan") {
            val lalu = geser(p, -1)
            // Periode yang masih berjalan dibandingkan dengan jumlah hari yang sama di periode sebelumnya,
            // supaya tidak tampak "turun" hanya karena belum selesai. Periode yang sudah selesai dibandingkan utuh.
            val berjalan = hariIni.isBefore(p.akhir)
            val sampai = if (berjalan) minOf(lalu.akhir, lalu.awal.plusDays(hariBerjalan - 1)) else lalu.akhir
            val totalLalu = s.total(lembarId, lalu.awal, sampai)
            if (totalLalu == 0L) {
                sb.append("Periode sebelumnya tidak ada catatan untuk dibandingkan.\n")
            } else {
                val selisih = r.total - totalLalu
                val persen = Math.abs(selisih) * 100 / totalLalu
                val arah = when {
                    selisih > 0 -> "naik $persen%"
                    selisih < 0 -> "turun $persen%"
                    else -> "sama"
                }
                sb.append("Dibanding periode sebelumnya").append(if (berjalan) " pada hari yang sama" else "")
                    .append(" (").append(Uang.rp(totalLalu)).append("): ").append(arah).append(".\n")
            }
        }

        sb.append("Per kategori:\n")
        for ((k, v) in r.perKategori) {
            sb.append("- ").append(k).append(": ").append(Uang.rp(v)).append(" (").append(v * 100 / r.total).append("%)\n")
        }

        if (p.jenis != "hari") {
            val boros = r.perHari.entries.maxByOrNull { it.value }
            if (boros != null) {
                sb.append("Hari paling boros: ").append(Tgl.hari(boros.key)).append(" (").append(Uang.rp(boros.value)).append(").\n")
            }
        }
        val b = r.terbesar
        if (b != null) {
            sb.append("Pengeluaran terbesar: ").append(Uang.rp(b.jumlah)).append(" untuk ")
                .append(if (b.catatan.isBlank()) b.kategori else b.catatan + " (" + b.kategori + ")")
                .append(", ").append(Tgl.pendek(LocalDate.parse(b.tanggal))).append(".")
        }
        return sb.toString().trimEnd()
    }

    /** Daftar transaksi apa adanya, lengkap dengan nomor supaya bisa dirujuk. */
    fun daftarTeks(s: Sumber, p: Periode, lembarId: Long?, batas: Int): String {
        val data = s.cari(lembarId, p.awal, p.akhir)
        if (data.isEmpty()) return "Tidak ada pengeluaran pada " + p.judul + "."
        val sb = StringBuilder("Pengeluaran ").append(p.judul).append(" (").append(data.size).append(" transaksi")
        if (data.size > batas) sb.append(", ditampilkan ").append(batas).append(" terbaru")
        sb.append("):\n")
        for (t in data.take(batas)) {
            sb.append("#").append(t.id).append(" ").append(Tgl.pendek(LocalDate.parse(t.tanggal))).append(" ")
                .append(t.kategori).append(if (t.catatan.isBlank()) "" else " - " + t.catatan)
                .append(": ").append(Uang.rp(t.jumlah)).append("\n")
        }
        return sb.toString().trimEnd()
    }
}
