package id.asta.kebiasaan

import java.time.LocalDate

/** Teks ringkasan untuk layar dan jawaban suara. Tidak bergantung pada Android. */
object Laporan {
    /** Ringkasan [hari] hari terakhir: rata-rata, per hari, kebiasaan terbaik dan yang perlu perhatian, serta streak. */
    fun statistik(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, hariIni: LocalDate, hari: Int): String {
        val aktif = daftar.filter { it.berhenti == null || it.berhenti.isAfter(hariIni.minusDays(hari.toLong())) }
        if (aktif.isEmpty()) return "Belum ada kebiasaan."
        val titik = Aturan.harianTitik(aktif, centang, hariIni, hari).filter { it.ada }
        val sb = StringBuilder("Kebiasaan $hari hari terakhir:\n")
        if (titik.isEmpty()) return sb.append("Belum ada hari berjadwal pada periode ini.").toString()
        val rata = Math.round(titik.map { it.persen }.average()).toInt()
        sb.append("Rata-rata keberhasilan harian ").append(rata).append("%, ").append(titik.count { it.persen == 100 }).append(" dari ").append(titik.size).append(" hari sempurna.\n")
        if (hari <= 7) sb.append("Per hari: ").append(titik.joinToString(", ") { it.label + " " + it.persen + "%" }).append(".\n")
        val per = aktif.mapNotNull { k -> Aturan.persenKebiasaan(k, centang[k.id] ?: emptySet(), hariIni, hari)?.let { k to it } }.sortedByDescending { it.second }
        if (per.isNotEmpty()) {
            sb.append("Terbaik: ").append(per.first().first.nama).append(" (").append(per.first().second).append("%).\n")
            val buruk = per.last()
            if (per.size > 1 && buruk.second < 100) sb.append("Perlu perhatian: ").append(buruk.first.nama).append(" (").append(buruk.second).append("%).\n")
        }
        val streaks = aktif.filter { it.berhenti == null }.map { it to Aturan.streak(it, centang[it.id] ?: emptySet(), hariIni) }.filter { it.second.sekarang > 0 }.sortedByDescending { it.second.sekarang }
        if (streaks.isNotEmpty()) sb.append("Streak: ").append(streaks.take(4).joinToString("; ") { it.first.nama + " " + Aturan.streakTeks(it.second) }).append('.')
        return sb.toString().trim()
    }

    /** Daftar kebiasaan satu hari beserta status centang dan streak. */
    fun hariIni(daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, tgl: LocalDate, hariSekarang: LocalDate): String {
        val tampil = daftar.filter { Aturan.aktif(it, tgl) && (Aturan.terjadwal(it, tgl) || it.jenis == Jenis.KUOTA || tgl in (centang[it.id] ?: emptySet())) }
        val sb = StringBuilder()
        val judul = if (tgl == hariSekarang) "hari ini" else Aturan.namaHari(tgl) + ", " + tgl
        if (tampil.isEmpty()) return "Tidak ada kebiasaan terjadwal pada $judul."
        val h = Aturan.hari(daftar, centang, tgl)
        sb.append("Kebiasaan ").append(judul).append(": ").append(h.selesai).append(" dari ").append(h.jadwal).append(" selesai.\n")
        for (k in tampil.sortedBy { it.id }) {
            val c = centang[k.id] ?: emptySet()
            val kuota = if (k.jenis == Jenis.KUOTA) Aturan.capaianMinggu(k, c, Aturan.awalMinggu(tgl), null) else 0
            sb.append(Aturan.baris(k, tgl in c, Aturan.streak(k, c, hariSekarang), kuota)).append('\n')
        }
        return sb.toString().trim()
    }
}
