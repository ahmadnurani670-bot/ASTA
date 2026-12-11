package id.asta.kebiasaan

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import java.time.LocalDate

/** Grafik keberhasilan harian atau mingguan, plus persen dan streak tiap kebiasaan. */
class StatistikActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private var mingguan = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.dapat(this)
        val k = Kerangka(this)
        isi = k.isi
        setContentView(k.gulir)
    }

    override fun onResume() {
        super.onResume()
        bangun()
    }

    private fun bangun() {
        isi.removeAllViews()
        val hariIni = LocalDate.now()
        val semua = db.semua()
        val centang = db.centang()
        isi.addView(buatTeks("Statistik", 24f, Warna.TEKS, true))
        isi.addView(barisTombol(buatTombol("14 hari", !mingguan) { mingguan = false; bangun() }, buatTombol("8 minggu", mingguan) { mingguan = true; bangun() }), paramLebar(8))
        if (semua.isEmpty()) {
            isi.addView(buatTeks("Belum ada data. Tambah kebiasaan dan mulai centang dulu.", 14f, Warna.REDUP), paramLebar(12))
            return
        }
        val titik = if (mingguan) Aturan.mingguanTitik(semua, centang, hariIni, 8) else Aturan.harianTitik(semua, centang, hariIni, 14)
        val ada = titik.filter { it.ada }
        val kartu = buatKartu()
        kartu.addView(buatTeks(if (mingguan) "Keberhasilan per minggu" else "Keberhasilan per hari", 14f, Warna.TEKS, true))
        if (ada.isNotEmpty()) kartu.addView(buatTeks("Rata-rata " + Math.round(ada.map { it.persen }.average()) + "%", 13f, Warna.CYAN))
        kartu.addView(BarPersen(this, titik), paramLebar(8))
        isi.addView(kartu, paramLebar(12))

        isi.addView(buatTeks("PER KEBIASAAN (30 HARI)", 12f, Warna.REDUP, true), paramLebar(16))
        for (k in semua.filter { it.berhenti == null }) {
            val c = centang[k.id] ?: emptySet()
            val s = Aturan.streak(k, c, hariIni)
            val p = Aturan.persenKebiasaan(k, c, hariIni)
            val kt = buatKartu()
            kt.addView(buatTeks(k.nama, 15f, Warna.TEKS, true))
            kt.addView(buatTeks((p?.let { "$it% berhasil" } ?: "belum ada data") + " · " + Aturan.streakTeks(s) + " · terpanjang " + s.terpanjang + " " + s.satuan, 12f, Warna.REDUP))
            isi.addView(kt, paramLebar(6))
        }
    }
}
