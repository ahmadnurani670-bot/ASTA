package id.asta.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Catatan satu tugas yang selesai. Disimpan terpisah dari daftar tugas supaya statistik tidak hilang saat tugas dibersihkan. */
class Selesaian(
    val id: Int,
    val judul: String,
    val kategori: String,
    val diberi: LocalDate,
    val tenggat: LocalDate?,
    val estimasiMenit: Int,
    val selesaiPada: Long,
    val dibuat: Long,
)

enum class JenisPeriode(val label: String, val lalu: String) {
    MINGGU("Minggu", "minggu lalu"), BULAN("Bulan", "bulan lalu"), TAHUN("Tahun", "tahun lalu"),
}

class Rentang(val jenis: JenisPeriode, val awal: LocalDate, val akhir: LocalDate, val judul: String)

class Batang(val label: String, val nilai: Int)

class Statistik(
    val rentang: Rentang,
    val selesai: Int,
    val tepatWaktu: Int,
    val terlambat: Int,
    val tanpaTenggat: Int,
    val dibuat: Int,
    val rataRataJam: Double?,
    val medianJam: Double?,
    val totalEstimasiMenit: Int,
    val batang: List<Batang>,
    val jamAktif: Int?,
    val hariAktif: DayOfWeek?,
    val kategoriTeratas: List<Pair<String, Int>>,
) {
    /** Persen selesai tepat waktu dari tugas selesai yang punya tenggat. Null kalau tidak ada yang bertenggat. */
    val persenTepat: Int? get() = if (tepatWaktu + terlambat == 0) null else Math.round(tepatWaktu * 100.0 / (tepatWaktu + terlambat)).toInt()
}

/** Aturan statistik produktivitas yang tidak bergantung pada Android, supaya bisa diuji di JVM. */
object StatistikAturan {
    private val lokal = Locale("id", "ID")
    private val HARI = mapOf(
        DayOfWeek.MONDAY to "Senin", DayOfWeek.TUESDAY to "Selasa", DayOfWeek.WEDNESDAY to "Rabu", DayOfWeek.THURSDAY to "Kamis",
        DayOfWeek.FRIDAY to "Jumat", DayOfWeek.SATURDAY to "Sabtu", DayOfWeek.SUNDAY to "Minggu",
    )
    private val HARI_SINGKAT = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    private val BULAN = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
    private val BULAN_SINGKAT = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

    fun namaHari(d: DayOfWeek): String = HARI[d] ?: ""

    // ---------- rentang ----------

    /** Minggu berjalan dari Senin sampai Minggu, bulan kalender, atau tahun kalender yang memuat [tanggal]. */
    fun rentang(jenis: JenisPeriode, tanggal: LocalDate): Rentang = when (jenis) {
        JenisPeriode.MINGGU -> {
            val awal = tanggal.minusDays((tanggal.dayOfWeek.value - 1).toLong())
            val akhir = awal.plusDays(6)
            Rentang(jenis, awal, akhir, awal.dayOfMonth.toString() + " " + BULAN_SINGKAT[awal.monthValue - 1] + " - " + akhir.dayOfMonth + " " + BULAN_SINGKAT[akhir.monthValue - 1] + " " + akhir.year)
        }
        JenisPeriode.BULAN -> {
            val ym = YearMonth.from(tanggal)
            Rentang(jenis, ym.atDay(1), ym.atEndOfMonth(), BULAN[ym.monthValue - 1] + " " + ym.year)
        }
        JenisPeriode.TAHUN -> Rentang(jenis, LocalDate.of(tanggal.year, 1, 1), LocalDate.of(tanggal.year, 12, 31), tanggal.year.toString())
    }

    fun geser(r: Rentang, n: Int): Rentang = rentang(
        r.jenis,
        when (r.jenis) {
            JenisPeriode.MINGGU -> r.awal.plusWeeks(n.toLong())
            JenisPeriode.BULAN -> r.awal.plusMonths(n.toLong())
            JenisPeriode.TAHUN -> r.awal.plusYears(n.toLong())
        },
    )

    private fun hari(ms: Long, zona: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()

    private fun dalam(d: LocalDate, r: Rentang) = !d.isBefore(r.awal) && !d.isAfter(r.akhir)

    // ---------- perhitungan ----------

    /** Jam dari tugas diberikan (awal harinya) sampai dicentang, tidak pernah negatif. */
    fun jamPengerjaan(s: Selesaian, zona: ZoneId): Double {
        val mulai = s.diberi.atStartOfDay(zona).toInstant().toEpochMilli()
        return maxOf(0.0, (s.selesaiPada - mulai) / 3_600_000.0)
    }

    /**
     * Statistik satu rentang. [selesaian] adalah catatan tugas selesai; [tugasAda] semua tugas yang masih ada (untuk menghitung
     * tugas yang dibuat). Tugas yang ada di keduanya dihitung sekali.
     */
    fun hitung(r: Rentang, selesaian: List<Selesaian>, tugasAda: List<Tugas>, zona: ZoneId): Statistik {
        val sel = selesaian.filter { dalam(hari(it.selesaiPada, zona), r) }
        var tepat = 0
        var telat = 0
        var tanpa = 0
        for (s in sel) {
            val t = s.tenggat
            if (t == null) tanpa++ else if (hari(s.selesaiPada, zona).isAfter(t)) telat++ else tepat++
        }
        val jam = sel.map { jamPengerjaan(it, zona) }.sorted()
        val rata = if (jam.isEmpty()) null else jam.average()
        val median = if (jam.isEmpty()) null else if (jam.size % 2 == 1) jam[jam.size / 2] else (jam[jam.size / 2 - 1] + jam[jam.size / 2]) / 2

        val dibuatId = HashSet<Int>()
        for (s in selesaian) if (s.dibuat > 0 && dalam(hari(s.dibuat, zona), r)) dibuatId.add(s.id)
        for (t in tugasAda) if (t.dibuat > 0 && dalam(hari(t.dibuat, zona), r)) dibuatId.add(t.id)

        val batang: List<Batang> = when (r.jenis) {
            JenisPeriode.MINGGU -> (0..6).map { i ->
                val d = r.awal.plusDays(i.toLong())
                Batang(HARI_SINGKAT[i], sel.count { hari(it.selesaiPada, zona) == d })
            }
            JenisPeriode.BULAN -> (0 until ChronoUnit.DAYS.between(r.awal, r.akhir).toInt() + 1).map { i ->
                val d = r.awal.plusDays(i.toLong())
                Batang((i + 1).toString(), sel.count { hari(it.selesaiPada, zona) == d })
            }
            JenisPeriode.TAHUN -> (1..12).map { m ->
                Batang(BULAN_SINGKAT[m - 1], sel.count { val h = hari(it.selesaiPada, zona); h.monthValue == m })
            }
        }

        val perJam = IntArray(24)
        val perHari = IntArray(7)
        for (s in sel) {
            val w = Instant.ofEpochMilli(s.selesaiPada).atZone(zona)
            perJam[w.hour]++
            perHari[w.dayOfWeek.value - 1]++
        }
        val jamTop = if (sel.isEmpty()) null else perJam.indices.maxByOrNull { perJam[it] }
        val hariTop = if (sel.isEmpty()) null else DayOfWeek.of((perHari.indices.maxByOrNull { perHari[it] } ?: 0) + 1)

        val kat = sel.filter { it.kategori.isNotBlank() }.groupingBy { it.kategori }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(3).map { it.key to it.value }

        return Statistik(r, sel.size, tepat, telat, tanpa, dibuatId.size, rata, median, sel.sumOf { it.estimasiMenit }, batang, jamTop, hariTop, kat)
    }

    // ---------- teks ----------

    fun formatDurasi(jam: Double): String = when {
        jam < 1 -> Math.max(1, Math.round(jam * 60).toInt()).toString() + " menit"
        jam < 48 -> Math.round(jam).toString() + " jam"
        else -> String.format(Locale.ROOT, "%.1f", jam / 24).removeSuffix(".0").replace('.', ',') + " hari"
    }

    fun formatEstimasi(menit: Int): String = TugasAturan.formatEstimasi(menit)

    /** Kalimat perbandingan dengan periode sebelumnya, atau kosong kalau keduanya kosong. */
    fun banding(sekarang: Statistik, sebelum: Statistik): String {
        val a = sekarang.selesai
        val b = sebelum.selesai
        if (a == 0 && b == 0) return ""
        val lalu = sekarang.rentang.jenis.lalu
        return when {
            a > b -> "Naik " + (a - b) + " tugas dibanding $lalu ($b)."
            a < b -> "Turun " + (b - a) + " tugas dibanding $lalu ($b)."
            else -> "Sama dengan $lalu ($b tugas)."
        }
    }

    fun jamAktifTeks(jam: Int): String {
        val akhir = (jam + 1) % 24
        return String.format(lokal, "%02d.00-%02d.00", jam, akhir)
    }

    /** Ringkasan teks statistik: dipakai di layar dan jawaban suara. */
    fun ringkas(s: Statistik, sebelum: Statistik?): String {
        val sb = StringBuilder()
        sb.append("Statistik ").append(s.rentang.jenis.label.lowercase(lokal)).append(' ').append(s.rentang.judul).append(":\n")
        if (s.selesai == 0) {
            sb.append("Belum ada tugas yang diselesaikan pada periode ini.")
            if (s.dibuat > 0) sb.append(" Tugas baru dicatat: ").append(s.dibuat).append('.')
            return sb.toString()
        }
        sb.append("Selesai ").append(s.selesai).append(" tugas")
        if (s.dibuat > 0) sb.append(" (dicatat ").append(s.dibuat).append(" tugas baru)")
        sb.append(".\n")
        s.persenTepat?.let { sb.append("Tepat waktu ").append(it).append("%: ").append(s.tepatWaktu).append(" tepat, ").append(s.terlambat).append(" terlambat.\n") }
        s.rataRataJam?.let {
            sb.append("Kecepatan pengerjaan rata-rata ").append(formatDurasi(it)).append(" dari tugas diberikan sampai dicentang")
            s.medianJam?.let { m -> sb.append(" (tengah ").append(formatDurasi(m)).append(')') }
            sb.append(".\n")
        }
        if (s.totalEstimasiMenit > 0) sb.append("Perkiraan total pengerjaan yang selesai ").append(formatEstimasi(s.totalEstimasiMenit)).append(".\n")
        if (s.jamAktif != null && s.hariAktif != null) {
            sb.append("Paling aktif menyelesaikan tugas pukul ").append(jamAktifTeks(s.jamAktif)).append(", paling sering hari ").append(namaHari(s.hariAktif)).append(".\n")
        }
        if (s.kategoriTeratas.isNotEmpty()) sb.append("Terbanyak: ").append(s.kategoriTeratas.joinToString(", ") { it.first + " (" + it.second + ")" }).append(".\n")
        if (sebelum != null) {
            val b = banding(s, sebelum)
            if (b.isNotEmpty()) sb.append(b).append('\n')
        }
        return sb.toString().trim()
    }
}
