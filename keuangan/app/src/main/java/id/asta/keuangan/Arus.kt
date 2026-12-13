package id.asta.keuangan

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Sumber yang juga tahu pemasukan. [Sumber.total] tetap hanya pengeluaran supaya laporan lama tidak berubah. */
interface SumberMasuk : Sumber {
    fun totalMasuk(lembarId: Long?, dari: LocalDate, sampai: LocalDate): Long
}

class Bulan(val awal: LocalDate, val masuk: Long, val keluar: Long) {
    val selisih: Long get() = masuk - keluar
}

/** Saldo dan arus kas: pemasukan dikurangi pengeluaran. Tidak bergantung pada Android. */
object Arus {
    /** [n] bulan terakhir, yang terlama dulu, bulan berjalan di akhir. */
    fun bulanan(s: SumberMasuk, lembarId: Long?, hariIni: LocalDate, n: Int): List<Bulan> {
        val ini = YearMonth.from(hariIni)
        return (n - 1 downTo 0).map { k ->
            val ym = ini.minusMonths(k.toLong())
            Bulan(ym.atDay(1), s.totalMasuk(lembarId, ym.atDay(1), ym.atEndOfMonth()), s.total(lembarId, ym.atDay(1), ym.atEndOfMonth()))
        }
    }

    fun saldo(s: SumberMasuk, lembarId: Long?, hariIni: LocalDate): Long =
        s.totalMasuk(lembarId, LocalDate.of(2000, 1, 1), hariIni) - s.total(lembarId, LocalDate.of(2000, 1, 1), hariIni)

    fun teks(s: SumberMasuk, lembarId: Long?, namaLembar: String?, hariIni: LocalDate = LocalDate.now()): String {
        val b = bulanan(s, lembarId, hariIni, 4)
        val ini = b.last()
        val sb = StringBuilder("Arus kas ").append(Tgl.bulanTahun(hariIni)).append(" (").append(namaLembar ?: "semua lembar").append(")\n")
        if (ini.masuk == 0L && ini.keluar == 0L) {
            sb.append("Belum ada pemasukan atau pengeluaran bulan ini.\n")
        } else {
            sb.append("Pemasukan: ").append(Uang.rp(ini.masuk)).append(". Pengeluaran: ").append(Uang.rp(ini.keluar)).append(".\n")
            sb.append(if (ini.selisih >= 0) "Surplus " else "Defisit ").append(Uang.rp(Math.abs(ini.selisih)))
            if (ini.masuk > 0 && ini.selisih >= 0) sb.append(", menyisihkan ").append(ini.selisih * 100 / ini.masuk).append("% dari pemasukan")
            if (ini.masuk == 0L) sb.append(" (belum ada pemasukan tercatat bulan ini)")
            sb.append(".\n")
        }
        val lalu = b.dropLast(1).filter { it.masuk != 0L || it.keluar != 0L }
        if (lalu.isNotEmpty()) {
            sb.append("Bulan sebelumnya:\n")
            for (x in lalu.reversed()) {
                sb.append("- ").append(Tgl.bulanTahun(x.awal)).append(": masuk ").append(Uang.rp(x.masuk)).append(", keluar ").append(Uang.rp(x.keluar))
                    .append(", ").append(if (x.selisih >= 0) "surplus " else "defisit ").append(Uang.rp(Math.abs(x.selisih))).append("\n")
            }
        }
        val sal = saldo(s, lembarId, hariIni)
        sb.append("Saldo dari seluruh catatan: ").append(if (sal < 0) "-" else "").append(Uang.rp(Math.abs(sal)))
            .append(" (pemasukan dikurangi pengeluaran yang tercatat, tanpa saldo awal).")
        return sb.toString()
    }
}

/** Pemasukan atau pengeluaran yang berulang otomatis. [hari]: tanggal 1-31 (bulanan; 31 berarti akhir bulan bila bulannya lebih pendek) atau 1-7 Senin-Minggu (mingguan). */
class Berulang(
    val id: Long, val lembarId: Long, val masuk: Boolean, val jumlah: Long, val kategori: String, val catatan: String,
    val mingguan: Boolean, val hari: Int, val mulai: LocalDate, val terakhir: LocalDate?,
)

object Ulang {
    private const val BATAS = 400

    /** Semua tanggal berlaku dari [mulai] sampai [batas] termasuk. */
    fun tanggal(b: Berulang, batas: LocalDate): List<LocalDate> {
        val h = ArrayList<LocalDate>()
        if (b.mingguan) {
            var d = b.mulai
            while (d.dayOfWeek.value != b.hari) d = d.plusDays(1)
            while (!d.isAfter(batas) && h.size < BATAS) { h.add(d); d = d.plusDays(7) }
        } else {
            var ym = YearMonth.from(b.mulai)
            val akhir = YearMonth.from(batas)
            while (!ym.isAfter(akhir) && h.size < BATAS) {
                val d = ym.atDay(minOf(b.hari, ym.lengthOfMonth()))
                if (!d.isBefore(b.mulai) && !d.isAfter(batas)) h.add(d)
                ym = ym.plusMonths(1)
            }
        }
        return h
    }

    /** Tanggal yang sudah jatuh tempo tetapi belum dicatat. */
    fun tertunda(b: Berulang, hariIni: LocalDate): List<LocalDate> =
        tanggal(b, hariIni).filter { b.terakhir == null || it.isAfter(b.terakhir) }

    fun berikut(b: Berulang, hariIni: LocalDate): LocalDate? = tanggal(b, hariIni.plusDays(400)).firstOrNull { it.isAfter(hariIni) }

    fun teks(b: Berulang): String {
        val nama = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
        return (if (b.masuk) "Pemasukan " else "Pengeluaran ") + Uang.rp(b.jumlah) + " " + b.kategori +
            (if (b.catatan.isBlank()) "" else " (" + b.catatan + ")") + ", " +
            (if (b.mingguan) "tiap " + nama[b.hari - 1] else if (b.hari >= 31) "tiap akhir bulan" else "tiap tanggal " + b.hari)
    }
}

class Target(val id: Long, val nama: String, val jumlah: Long, val terkumpul: Long, val dibuat: LocalDate, val tenggat: LocalDate?)

object Tabung {
    fun persen(t: Target): Int = if (t.jumlah <= 0) 0 else minOf(100L, t.terkumpul * 100 / t.jumlah).toInt()

    fun teks(t: Target, hariIni: LocalDate = LocalDate.now()): String {
        val sb = StringBuilder(t.nama).append(": ").append(Uang.rp(t.terkumpul)).append(" dari ").append(Uang.rp(t.jumlah)).append(" (").append(persen(t)).append("%)")
        val sisa = t.jumlah - t.terkumpul
        if (sisa <= 0) return sb.append(". Tercapai!").toString()
        sb.append(". Sisa ").append(Uang.rp(sisa))
        val hari = ChronoUnit.DAYS.between(t.dibuat, hariIni)
        if (t.terkumpul > 0 && hari >= 7) {
            val perHari = t.terkumpul.toDouble() / hari
            val perluHari = Math.ceil(sisa / perHari).toLong()
            val perBulan = Math.round(perHari * 30.4)
            sb.append(". Dengan laju sekarang (sekitar ").append(Uang.rp(perBulan)).append(" per bulan) tercapai sekitar ").append(Tgl.bulanTahun(hariIni.plusDays(perluHari)))
        } else if (t.terkumpul == 0L || hari < 7) {
            sb.append(". Belum cukup data untuk memperkirakan kapan tercapai")
        }
        if (t.tenggat != null) {
            val bulan = ChronoUnit.MONTHS.between(YearMonth.from(hariIni).atDay(1), YearMonth.from(t.tenggat).atDay(1)) + 1
            if (t.tenggat.isBefore(hariIni)) sb.append(". Tenggat ").append(Tgl.penuh(t.tenggat)).append(" sudah lewat")
            else sb.append(". Untuk mengejar tenggat ").append(Tgl.penuh(t.tenggat)).append(" perlu menyisihkan sekitar ").append(Uang.rp((sisa + bulan - 1) / bulan)).append(" per bulan")
        }
        return sb.append(".").toString()
    }
}
