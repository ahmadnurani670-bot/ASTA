package id.asta.app

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.DayOfWeek
import java.util.Locale

/**
 * Lampiran pada satu acara: catatan teks atau dokumen. Berkas dokumen disimpan di penyimpanan Asta dengan nama [id];
 * [data] hanya terisi saat sinkron (isi berkas dalam Base64), tidak pernah disimpan di daftar acara lokal.
 */
class LampiranAcara(
    val id: String,
    val jenis: String,      // "catatan" atau "berkas"
    val judul: String,      // judul catatan, atau nama berkas
    val teks: String = "",  // isi catatan
    val mime: String = "",
    val ukuran: Long = 0L,
    val data: String? = null,
) {
    val catatan: Boolean get() = jenis == JENIS_CATATAN

    companion object {
        const val JENIS_CATATAN = "catatan"
        const val JENIS_BERKAS = "berkas"
    }
}

/**
 * Satu acara Kalender Asta. Waktu dalam milidetik epoch. Acara seharian memakai [mulai] = awal hari pertama dan
 * [selesai] = awal hari setelah hari terakhir (sama dengan Kalender Android). [hapus] > 0 berarti sudah dihapus (batu nisan
 * untuk sinkron); acara seperti itu tidak pernah ditampilkan.
 */
class Acara(
    val id: String,
    val judul: String,
    val mulai: Long,
    val selesai: Long,
    val seharian: Boolean = false,
    val lokasi: String = "",
    val catatan: String = "",
    val ingatMenit: List<Int> = listOf(10),
    val lampiran: List<LampiranAcara> = emptyList(),
    val diubah: Long = 0L,
    val hapus: Long = 0L,
    /** "asta" untuk milik Kalender Asta, "google" untuk acara Google Kalender yang hanya dibaca. Tidak disimpan. */
    val sumber: String = "asta",
) {
    val hidup: Boolean get() = hapus <= 0L
    val milikAsta: Boolean get() = sumber == "asta"

    fun salin(
        judul: String = this.judul, mulai: Long = this.mulai, selesai: Long = this.selesai, seharian: Boolean = this.seharian,
        lokasi: String = this.lokasi, catatan: String = this.catatan, ingatMenit: List<Int> = this.ingatMenit,
        lampiran: List<LampiranAcara> = this.lampiran, diubah: Long = this.diubah, hapus: Long = this.hapus,
    ) = Acara(id, judul, mulai, selesai, seharian, lokasi, catatan, ingatMenit, lampiran, diubah, hapus, sumber)
}

/** Aturan kalender yang tidak bergantung pada Android, supaya bisa diuji di JVM. */
object Kisi {
    val NAMA_HARI = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    const val MENIT_HARI = 24 * 60

    /** Pilihan pengingat yang ditawarkan di formulir, dalam menit sebelum mulai. */
    val PILIHAN_INGAT = listOf(0, 5, 10, 30, 60, 120, MENIT_HARI)

    fun labelIngat(menit: Int): String = when {
        menit <= 0 -> "Tepat waktu"
        menit % MENIT_HARI == 0 -> (menit / MENIT_HARI).toString() + " hari sebelum"
        menit % 60 == 0 -> (menit / 60).toString() + " jam sebelum"
        else -> "$menit menit sebelum"
    }

    /** Enam baris tujuh kolom (Senin sampai Minggu) yang selalu penuh, termasuk hari dari bulan sebelum dan sesudahnya. */
    fun matriksBulan(bulan: YearMonth): List<List<LocalDate>> {
        val awal = bulan.atDay(1)
        val geser = awal.dayOfWeek.value - DayOfWeek.MONDAY.value // Senin = 0
        val pertama = awal.minusDays(geser.toLong())
        return (0 until 6).map { b -> (0 until 7).map { k -> pertama.plusDays((b * 7 + k).toLong()) } }
    }

    /** Hari-hari yang disentuh acara. Acara yang berakhir tepat tengah malam tidak menyentuh hari berikutnya. */
    fun hariAcara(a: Acara, zona: ZoneId): List<LocalDate> {
        val awal = Instant.ofEpochMilli(a.mulai).atZone(zona).toLocalDate()
        val akhirMs = if (a.selesai > a.mulai) a.selesai - 1 else a.mulai
        val akhir = Instant.ofEpochMilli(akhirMs).atZone(zona).toLocalDate()
        val hasil = ArrayList<LocalDate>()
        var d = awal
        var jaga = 0
        while (!d.isAfter(akhir) && jaga++ < 400) {
            hasil.add(d)
            d = d.plusDays(1)
        }
        return hasil
    }

    /** Peta tanggal ke acara pada tanggal itu, hanya untuk tanggal di dalam [dari]..[sampai], terurut menurut waktu. */
    fun petaHari(daftar: List<Acara>, dari: LocalDate, sampai: LocalDate, zona: ZoneId): Map<LocalDate, List<Acara>> {
        val peta = HashMap<LocalDate, MutableList<Acara>>()
        for (a in daftar) {
            if (!a.hidup) continue
            for (d in hariAcara(a, zona)) {
                if (d.isBefore(dari) || d.isAfter(sampai)) continue
                peta.getOrPut(d) { ArrayList() }.add(a)
            }
        }
        for (l in peta.values) l.sortWith(compareByDescending<Acara> { it.seharian }.thenBy { it.mulai }.thenBy { it.judul.lowercase(Locale.ROOT) })
        return peta
    }

    fun waktuLokal(ms: Long, zona: ZoneId): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zona).toLocalDateTime()

    fun ms(t: LocalDateTime, zona: ZoneId): Long = t.atZone(zona).toInstant().toEpochMilli()

    /** Awal hari (tengah malam) dalam milidetik. */
    fun awalHari(d: LocalDate, zona: ZoneId): Long = d.atStartOfDay(zona).toInstant().toEpochMilli()

    private fun dua(n: Int) = if (n < 10) "0$n" else n.toString()

    fun jam(ms: Long, zona: ZoneId): String {
        val t = waktuLokal(ms, zona)
        return dua(t.hour) + ":" + dua(t.minute)
    }

    /** Teks waktu singkat untuk daftar: "Seharian", "14:00-15:00", atau "14:00" bila selesai tidak berarti. */
    fun waktuSingkat(a: Acara, hari: LocalDate, zona: ZoneId): String {
        if (a.seharian) return "Seharian"
        val dMulai = waktuLokal(a.mulai, zona).toLocalDate()
        val dSelesai = waktuLokal(maxOf(a.mulai, a.selesai - 1), zona).toLocalDate()
        return when {
            dMulai == hari && dSelesai == hari -> jam(a.mulai, zona) + "-" + jam(a.selesai, zona)
            dMulai == hari -> jam(a.mulai, zona) + " dst"
            dSelesai == hari -> "s/d " + jam(a.selesai, zona)
            else -> "Sepanjang hari"
        }
    }

    /**
     * Membaca waktu dari teks alat suara: yyyy-MM-ddTHH:mm (boleh dengan spasi, detik, atau zona di belakang),
     * atau yyyy-MM-dd saja. Mengembalikan null kalau tidak dikenali.
     */
    fun bacaWaktu(s: String, zona: ZoneId): Long? {
        val t = s.trim().replace(Regex("(Z|[+-]\\d{2}:?\\d{2})$"), "").replace(' ', 'T')
        if (t.isEmpty()) return null
        return try {
            if (t.length <= 10) ms(LocalDate.parse(t).atStartOfDay(), zona) else ms(LocalDateTime.parse(t), zona)
        } catch (e: Exception) {
            null
        }
    }

    fun bacaTanggal(s: String): LocalDate? = try { LocalDate.parse(s.trim().take(10)) } catch (e: Exception) { null }

    /** Teks satu baris untuk jawaban alat suara. */
    fun baris(a: Acara, zona: ZoneId): String {
        val m = waktuLokal(a.mulai, zona)
        val tgl = m.toLocalDate().toString()
        val waktu = if (a.seharian) "$tgl (seharian)" else tgl + " " + jam(a.mulai, zona) + "-" + jam(a.selesai, zona)
        val pustaka = a.lampiran.size
        return "#" + a.id + " " + a.judul + ", " + waktu +
            (if (a.lokasi.isNotBlank()) ", di " + a.lokasi else "") +
            (if (pustaka > 0) ", " + pustaka + " lampiran" else "") +
            (if (a.sumber == "tugas") " [tenggat tugas]" else if (!a.milikAsta) " [Google, hanya baca]" else "")
    }

    /** Selisih waktu dalam kata: "sekarang", "10 menit lagi", "2 jam lagi", "besok". */
    fun selisihKata(menit: Int): String = when {
        menit <= 0 -> "sekarang"
        menit < 60 -> "$menit menit lagi"
        menit < MENIT_HARI && menit % 60 == 0 -> (menit / 60).toString() + " jam lagi"
        menit < MENIT_HARI -> (menit / 60).toString() + " jam " + (menit % 60) + " menit lagi"
        menit % MENIT_HARI == 0 -> if (menit == MENIT_HARI) "besok" else (menit / MENIT_HARI).toString() + " hari lagi"
        else -> (menit / MENIT_HARI).toString() + " hari lagi"
    }
}
