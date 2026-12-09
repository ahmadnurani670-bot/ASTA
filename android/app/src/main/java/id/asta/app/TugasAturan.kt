package id.asta.app

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Satu tugas. [tenggat] boleh kosong. [bahan] dan [hariBawa] untuk catatan alat atau bahan yang perlu dibawa pada hari tertentu.
 * [estimasiMenit] nol berarti belum diperkirakan.
 */
class Tugas(
    val id: Int,
    val judul: String,
    val kategori: String,
    val catatan: String,
    val bahan: String,
    val hariBawa: LocalDate?,
    val diberi: LocalDate,
    val tenggat: LocalDate?,
    val estimasiMenit: Int,
    val selesai: Boolean,
    val selesaiPada: Long,
    val dibuat: Long,
) {
    fun salin(
        judul: String = this.judul, kategori: String = this.kategori, catatan: String = this.catatan, bahan: String = this.bahan,
        hariBawa: LocalDate? = this.hariBawa, diberi: LocalDate = this.diberi, tenggat: LocalDate? = this.tenggat,
        estimasiMenit: Int = this.estimasiMenit, selesai: Boolean = this.selesai, selesaiPada: Long = this.selesaiPada,
    ) = Tugas(id, judul, kategori, catatan, bahan, hariBawa, diberi, tenggat, estimasiMenit, selesai, selesaiPada, dibuat)
}

/** Urutan enum = urutan tampil: yang paling perlu perhatian dulu. */
enum class Prioritas(val label: String) {
    LEWAT("Terlambat"), MENDESAK("Mendesak"), TINGGI("Tinggi"), SEDANG("Sedang"), RENDAH("Rendah"), TANPA("Tanpa tenggat"),
}

/** Satu pengingat terencana. [kunci] "id|jenis" menjadi identitas untuk menyelaraskan dengan Gudang. */
class RencanaTugas(val kunci: String, val waktuMs: Long, val pesan: String)

/** Aturan daftar tugas yang tidak bergantung pada Android, supaya bisa diuji di JVM. */
object TugasAturan {
    const val MAKS_JUDUL = 120
    const val MAKS_KATEGORI = 30
    const val MAKS_CATATAN = 500
    const val MAKS_ESTIMASI = 5000
    const val JAM_PENGINGAT_PAGI = 8
    const val JAM_PENGINGAT_BAWA = 17

    private val lokal = Locale("id", "ID")
    private val NAMA_HARI = mapOf(
        DayOfWeek.MONDAY to "Senin", DayOfWeek.TUESDAY to "Selasa", DayOfWeek.WEDNESDAY to "Rabu", DayOfWeek.THURSDAY to "Kamis",
        DayOfWeek.FRIDAY to "Jumat", DayOfWeek.SATURDAY to "Sabtu", DayOfWeek.SUNDAY to "Minggu",
    )
    private val NAMA_BULAN = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

    fun rapikanKategori(k: String): String {
        val t = k.trim().replace(Regex("\\s+"), " ").take(MAKS_KATEGORI)
        return if (t.isEmpty()) "" else t.substring(0, 1).uppercase(lokal) + t.substring(1)
    }

    fun rapikan(s: String, maks: Int): String = s.trim().replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").take(maks)

    // ---------- prioritas otomatis ----------

    fun hariSisa(t: Tugas, hariIni: LocalDate): Long? = t.tenggat?.let { ChronoUnit.DAYS.between(hariIni, it) }

    /**
     * Prioritas dari tenggat: lewat, sampai besok (mendesak), 2-3 hari (tinggi), 4-7 hari (sedang), lebih jauh (rendah).
     * Tugas yang perkiraannya tiga jam atau lebih dan tenggatnya dalam seminggu naik satu tingkat (paling tinggi mendesak),
     * karena butuh waktu lebih lama untuk dikerjakan. Tugas selesai tidak punya prioritas.
     */
    fun prioritas(t: Tugas, hariIni: LocalDate): Prioritas {
        val sisa = hariSisa(t, hariIni) ?: return Prioritas.TANPA
        val dasar = when {
            sisa < 0 -> return Prioritas.LEWAT
            sisa <= 1 -> Prioritas.MENDESAK
            sisa <= 3 -> Prioritas.TINGGI
            sisa <= 7 -> Prioritas.SEDANG
            else -> Prioritas.RENDAH
        }
        if (t.estimasiMenit >= 180 && sisa <= 7 && dasar.ordinal > Prioritas.MENDESAK.ordinal) return Prioritas.values()[dasar.ordinal - 1]
        return dasar
    }

    /** Belum selesai dulu menurut prioritas lalu tenggat; yang selesai di akhir, terbaru dulu. */
    fun urutkan(daftar: List<Tugas>, hariIni: LocalDate): List<Tugas> {
        val belum = daftar.filter { !it.selesai }.sortedWith(
            compareBy<Tugas> { prioritas(it, hariIni).ordinal }.thenBy { it.tenggat ?: LocalDate.MAX }.thenBy { it.id },
        )
        val sudah = daftar.filter { it.selesai }.sortedByDescending { it.selesaiPada }
        return belum + sudah
    }

    // ---------- tampilan teks ----------

    fun tanggalPendek(d: LocalDate): String = (NAMA_HARI[d.dayOfWeek] ?: "") + ", " + d.dayOfMonth + " " + NAMA_BULAN[d.monthValue - 1]

    fun tenggatRelatif(tenggat: LocalDate, hariIni: LocalDate): String {
        val s = ChronoUnit.DAYS.between(hariIni, tenggat)
        return when {
            s < -1 -> "terlambat " + (-s) + " hari"
            s == -1L -> "terlambat 1 hari"
            s == 0L -> "hari ini"
            s == 1L -> "besok"
            s == 2L -> "lusa"
            else -> "$s hari lagi"
        }
    }

    fun formatEstimasi(menit: Int): String {
        if (menit <= 0) return ""
        val j = menit / 60
        val m = menit % 60
        return when {
            j == 0 -> "$m menit"
            m == 0 -> "$j jam"
            else -> "$j jam $m menit"
        }
    }

    /** Membaca "90", "45 menit", "2 jam", "1,5 jam", "1 jam 30 menit". Bilangan polos dianggap menit. Null kalau tidak dimengerti atau di luar batas. */
    fun bacaEstimasi(s: String): Int? {
        val t = s.trim().lowercase(lokal).replace(',', '.')
        if (t.isEmpty()) return 0
        t.toIntOrNull()?.let { return if (it in 0..MAKS_ESTIMASI) it else null }
        val cocok = Regex("^(?:(\\d+(?:\\.\\d+)?)\\s*(?:jam|j))?\\s*(?:(\\d+)\\s*(?:menit|mnt|m))?$").matchEntire(t) ?: return null
        val jam = cocok.groupValues[1]
        val mnt = cocok.groupValues[2]
        if (jam.isEmpty() && mnt.isEmpty()) return null
        val total = (if (jam.isEmpty()) 0.0 else jam.toDouble() * 60) + (if (mnt.isEmpty()) 0 else mnt.toInt())
        val bulat = Math.round(total).toInt()
        return if (bulat in 0..MAKS_ESTIMASI) bulat else null
    }

    fun baris(t: Tugas, hariIni: LocalDate): String {
        val sb = StringBuilder("#").append(t.id).append(if (t.selesai) " [selesai] " else " ")
        if (t.kategori.isNotBlank()) sb.append('[').append(t.kategori).append("] ")
        sb.append(t.judul)
        if (!t.selesai) {
            t.tenggat?.let { sb.append(" - tenggat ").append(tanggalPendek(it)).append(" (").append(tenggatRelatif(it, hariIni)).append(')') }
            sb.append(", prioritas ").append(prioritas(t, hariIni).label.lowercase(lokal))
            if (t.estimasiMenit > 0) sb.append(", perkiraan ").append(formatEstimasi(t.estimasiMenit))
            if (t.hariBawa != null && !t.hariBawa.isBefore(hariIni)) {
                sb.append(", bawa ").append(if (t.bahan.isBlank()) "perlengkapan" else t.bahan.replace('\n', ' ')).append(" pada ").append(tanggalPendek(t.hariBawa))
            }
        }
        return sb.toString()
    }

    // ---------- pengingat bertahap ----------

    private fun saat(d: LocalDate, jam: Int, zona: ZoneId): Long = d.atTime(jam, 0).atZone(zona).toInstant().toEpochMilli()

    /**
     * Pengingat yang seharusnya terpasang untuk tugas yang belum selesai, hanya yang masih di masa depan:
     * - awal: sehari setelah tugas diberikan, pukul 08.00 (dilewati bila bertabrakan dengan pengingat H-1 atau sesudahnya);
     * - h1: sehari sebelum tenggat, pukul 08.00;
     * - bawa: sehari sebelum hari membawa bahan, pukul 17.00.
     */
    fun rencana(daftar: List<Tugas>, sekarangMs: Long, nama: String, zona: ZoneId): List<RencanaTugas> {
        val hasil = ArrayList<RencanaTugas>()
        val sapa = if (nama.isBlank()) "" else nama.trim() + ", "
        for (t in daftar) {
            if (t.selesai) continue
            val perkiraan = if (t.estimasiMenit > 0) " Perkiraan pengerjaan " + formatEstimasi(t.estimasiMenit) + "." else ""
            val judul = (if (t.kategori.isBlank()) "" else t.kategori + ": ") + t.judul

            val awal = t.diberi.plusDays(1)
            if (t.tenggat == null || awal.isBefore(t.tenggat.minusDays(1))) {
                val w = saat(awal, JAM_PENGINGAT_PAGI, zona)
                val tenggatTeks = if (t.tenggat == null) "" else " Tenggat " + tanggalPendek(t.tenggat) + "."
                if (w > sekarangMs) hasil.add(RencanaTugas(t.id.toString() + "|awal", w, sapa + "ada tugas baru: " + judul + "." + tenggatTeks + perkiraan))
            }
            if (t.tenggat != null) {
                val w = saat(t.tenggat.minusDays(1), JAM_PENGINGAT_PAGI, zona)
                if (w > sekarangMs) hasil.add(RencanaTugas(t.id.toString() + "|h1", w, sapa + "besok tenggat tugas: " + judul + "." + perkiraan))
            }
            if (t.hariBawa != null) {
                val w = saat(t.hariBawa.minusDays(1), JAM_PENGINGAT_BAWA, zona)
                val apa = if (t.bahan.isBlank()) "siapkan perlengkapan untuk $judul" else "siapkan " + t.bahan.replace('\n', ' ').trim() + " untuk " + judul
                if (w > sekarangMs) hasil.add(RencanaTugas(t.id.toString() + "|bawa", w, sapa + "besok " + (NAMA_HARI[t.hariBawa.dayOfWeek] ?: "") + ", " + apa + "."))
            }
        }
        return hasil.sortedBy { it.waktuMs }
    }

    // ---------- membaca tanggal ----------

    /** "yyyy-MM-dd" atau kata relatif (hari ini, besok, lusa). Null kalau tidak dimengerti. */
    fun bacaTanggal(s: String, hariIni: LocalDate): LocalDate? {
        val t = s.trim().lowercase(lokal)
        return when (t) {
            "hari ini", "hariini", "today" -> hariIni
            "besok", "tomorrow" -> hariIni.plusDays(1)
            "lusa" -> hariIni.plusDays(2)
            else -> try { LocalDate.parse(t.take(10)) } catch (e: Exception) { null }
        }
    }

    fun sekarang(zona: ZoneId): LocalDateTime = LocalDateTime.now(zona)
}
