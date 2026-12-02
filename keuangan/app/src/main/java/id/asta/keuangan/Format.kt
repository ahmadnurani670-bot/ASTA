package id.asta.keuangan

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Uang {
    /** 1250000 -> "Rp 1.250.000". */
    fun rp(n: Long): String {
        val s = Math.abs(n).toString()
        val sb = StringBuilder()
        for ((i, c) in s.withIndex()) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append('.')
            sb.append(c)
        }
        return (if (n < 0) "-Rp " else "Rp ") + sb
    }

    /** Untuk label grafik: 1250000 -> "1,3 jt". */
    fun singkat(n: Long): String = when {
        n >= 1_000_000_000L -> sepuluh(n / 1e9) + " M"
        n >= 1_000_000L -> sepuluh(n / 1e6) + " jt"
        n >= 1_000L -> sepuluh(n / 1e3) + " rb"
        else -> n.toString()
    }

    private fun sepuluh(d: Double): String =
        String.format(Locale("id", "ID"), "%.1f", d).removeSuffix(",0")

    /**
     * Membaca jumlah yang diketik atau diucapkan: "25000", "25.000", "Rp 25.000", "25rb", "25k", "1,5jt", "2 juta".
     * Mengembalikan null kalau bukan angka yang masuk akal (nol, negatif, atau terlalu besar).
     */
    fun baca(mentah: String): Long? {
        var t = mentah.lowercase(Locale.ROOT).replace("rp", "").replace(" ", "").trim()
        if (t.isEmpty()) return null
        var kali = 1.0
        for ((akhiran, k) in listOf("juta" to 1e6, "jt" to 1e6, "ribu" to 1e3, "rb" to 1e3, "k" to 1e3)) {
            if (t.endsWith(akhiran)) {
                kali = k
                t = t.removeSuffix(akhiran)
                break
            }
        }
        if (t.isEmpty() || !t.all { it.isDigit() || it == '.' || it == ',' }) return null
        val nilai: Double = if (kali > 1.0) {
            (t.replace(',', '.').toDoubleOrNull() ?: return null) * kali
        } else {
            val bulat = if (Regex("^\\d{1,3}([.,]\\d{3})+$").matches(t)) t.replace(".", "").replace(",", "")
            else t.substringBefore(',').substringBefore('.')
            (bulat.toDoubleOrNull() ?: return null)
        }
        val r = Math.round(nilai)
        return if (r in 1..99_999_999_999_999L) r else null
    }
}

object Tgl {
    val ID: Locale = Locale("id", "ID")
    private val pendek = DateTimeFormatter.ofPattern("d MMM", ID)
    private val penuh = DateTimeFormatter.ofPattern("d MMM yyyy", ID)
    private val hari = DateTimeFormatter.ofPattern("EEEE, d MMM", ID)
    private val bulanTahun = DateTimeFormatter.ofPattern("MMMM yyyy", ID)
    private val bulanSingkat = DateTimeFormatter.ofPattern("MMM", ID)

    fun pendek(d: LocalDate): String = d.format(pendek)
    fun penuh(d: LocalDate): String = d.format(penuh)
    fun hari(d: LocalDate): String = d.format(hari)
    fun bulanTahun(d: LocalDate): String = d.format(bulanTahun)
    fun bulanSingkat(d: LocalDate): String = d.format(bulanSingkat)

    /** Menerima yyyy-MM-dd, "hari ini", "kemarin". Null kalau tidak dikenali. */
    fun baca(teks: String?, hariIni: LocalDate = LocalDate.now()): LocalDate? {
        val t = teks?.trim()?.lowercase(Locale.ROOT)?.replace('_', ' ') ?: return null
        return when (t) {
            "hari ini", "today" -> hariIni
            "kemarin", "yesterday" -> hariIni.minusDays(1)
            else -> try { LocalDate.parse(t.take(10)) } catch (e: Exception) { null }
        }
    }
}
