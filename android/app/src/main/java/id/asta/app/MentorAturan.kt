package id.asta.app

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Mode Mentor Proaktif ("cerewet terkontrol"): tugas yang tenggatnya hari ini (sisa waktu kurang dari sehari, tenggat dihitung
 * sampai akhir hari) dan belum selesai diingatkan tiap [interval] jam. Aturan pengendali: hanya pukul 08.00 sampai 21.00,
 * satu notifikasi gabungan per waktu (bukan satu per tugas), bisa diatur 1 jam, 2 jam, atau mati, dan berhenti sendiri
 * begitu semua tugas hari itu dicentang. Tanpa Android, supaya bisa diuji di JVM.
 */
object MentorAturan {
    const val JAM_MULAI = 8
    const val JAM_AKHIR = 21

    /** 0 = mati; selain 1 dan 2 dianggap 1. */
    fun interval(teks: String): Int = when (teks.trim().lowercase()) {
        "mati", "off", "0", "tidak" -> 0
        "2", "2 jam" -> 2
        else -> 1
    }

    fun labelInterval(n: Int): String = when (n) {
        0 -> "mati"
        2 -> "tiap 2 jam"
        else -> "tiap 1 jam"
    }

    /** Tugas belum selesai dengan tenggat hari ini, yang paling lama dikerjakan dulu. */
    fun desak(daftar: List<Tugas>, hariIni: LocalDate): List<Tugas> =
        daftar.filter { !it.selesai && it.tenggat == hariIni }.sortedWith(compareByDescending<Tugas> { it.estimasiMenit }.thenBy { it.id })

    fun adaSlot(jam: Int, interval: Int): Boolean = interval > 0 && jam in JAM_MULAI..JAM_AKHIR && (jam - JAM_MULAI) % interval == 0

    /**
     * Waktu notifikasi mentor berikutnya (milidetik) yang lebih besar dari [sekarangMs], atau null kalau tidak ada.
     * Hanya hari tenggat tiap tugas belum selesai, pada jam-jam yang diizinkan.
     */
    fun slotBerikut(daftar: List<Tugas>, sekarangMs: Long, interval: Int, zona: ZoneId): Long? {
        if (interval <= 0) return null
        var terbaik: Long? = null
        val hariTenggat = daftar.filter { !it.selesai }.mapNotNull { it.tenggat }.distinct()
        for (d in hariTenggat) {
            var jam = JAM_MULAI
            while (jam <= JAM_AKHIR) {
                val w = d.atTime(jam, 0).atZone(zona).toInstant().toEpochMilli()
                if (w > sekarangMs) {
                    if (terbaik == null || w < terbaik) terbaik = w
                    break
                }
                jam += interval
            }
        }
        return terbaik
    }

    /** Sisa jam penuh sampai akhir hari. */
    fun sisaJam(sekarang: LocalDateTime): Int = (24 * 60 - (sekarang.hour * 60 + sekarang.minute)) / 60

    class Pesan(val judul: String, val isi: String)

    /**
     * Isi notifikasi gabungan. [jadwalSisa] adalah baris acara kalender yang masih ada hari ini (sudah berformat, misalnya
     * "15.00 Rapat"). Nadanya mengikuti sisa waktu: santai di pagi hari, tegas saat tinggal beberapa jam.
     */
    fun pesan(desak: List<Tugas>, sekarang: LocalDateTime, nama: String, jadwalSisa: List<String>): Pesan {
        val sapa = if (nama.isBlank()) "" else nama.trim() + ", "
        val sisa = sisaJam(sekarang)
        val daftar = desak.take(4).joinToString("; ") { t ->
            (if (t.kategori.isBlank()) "" else t.kategori + ": ") + t.judul + if (t.estimasiMenit > 0) " (perkiraan " + TugasAturan.formatEstimasi(t.estimasiMenit) + ")" else ""
        } + if (desak.size > 4) "; dan " + (desak.size - 4) + " lagi" else ""
        val total = desak.sumOf { it.estimasiMenit }
        val judul = if (desak.size == 1) "Tenggat hari ini: " + desak[0].judul else "${desak.size} tugas bertenggat hari ini"

        val sb = StringBuilder()
        sb.append(sapa).append(if (desak.size == 1) "tugas ini" else "tugas-tugas ini").append(" tenggatnya hari ini dan belum selesai: ").append(daftar).append(". ")
        sb.append(
            when {
                sisa >= 8 -> "Masih ada waktu sekitar $sisa jam, mulai dari yang paling lama dikerjakan."
                sisa >= 3 -> "Sisa waktu hari ini sekitar $sisa jam."
                else -> "Tinggal sekitar $sisa jam lagi, kerjakan sekarang."
            },
        )
        if (total > 0) {
            val sisaMenit = sisa * 60
            sb.append(' ').append(
                when {
                    total >= sisaMenit -> "Total perkiraan pengerjaan " + TugasAturan.formatEstimasi(total) + " sudah melewati sisa waktu, jadi mulai sekarang."
                    total * 2 >= sisaMenit -> "Total perkiraan pengerjaan " + TugasAturan.formatEstimasi(total) + ", waktunya mulai mepet."
                    else -> "Total perkiraan pengerjaan " + TugasAturan.formatEstimasi(total) + ", masih cukup kalau tidak ditunda."
                },
            )
        }
        if (jadwalSisa.isNotEmpty()) sb.append(" Jadwal sisa hari ini: ").append(jadwalSisa.take(3).joinToString(", ")).append('.')
        return Pesan(judul, sb.toString().trim())
    }
}
