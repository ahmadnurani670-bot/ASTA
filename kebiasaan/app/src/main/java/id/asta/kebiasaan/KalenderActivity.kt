package id.asta.kebiasaan

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth

/** Kalender bulanan riwayat centang; bisa disaring per kebiasaan. */
class KalenderActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private var bulan: YearMonth = YearMonth.now()
    private var saring: Int = 0 // 0 = semua kebiasaan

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
        val terpilih = semua.firstOrNull { it.id == saring }
        if (terpilih == null) saring = 0
        isi.addView(buatTeks("Kalender kebiasaan", 24f, Warna.TEKS, true))

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER_VERTICAL
        nav.addView(buatTombol("‹") { bulan = bulan.minusMonths(1); bangun() }, LinearLayout.LayoutParams(dp(52), LinearLayout.LayoutParams.WRAP_CONTENT))
        val judul = buatTeks(NAMA_BULAN[bulan.monthValue - 1] + " " + bulan.year, 16f, Warna.CYAN, true)
        judul.gravity = Gravity.CENTER
        nav.addView(judul, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val maju = buatTombol("›") { bulan = bulan.plusMonths(1); bangun() }
        maju.isEnabled = bulan.isBefore(YearMonth.from(hariIni))
        maju.alpha = if (maju.isEnabled) 1f else 0.35f
        nav.addView(maju, LinearLayout.LayoutParams(dp(52), LinearLayout.LayoutParams.WRAP_CONTENT))
        isi.addView(nav, paramLebar(8))

        isi.addView(buatTombol("Tampilkan: " + (terpilih?.nama ?: "semua kebiasaan")) {
            val nama = listOf("Semua kebiasaan") + semua.map { it.nama + (if (it.berhenti != null) " (arsip)" else "") }
            AlertDialog.Builder(this).setItems(nama.toTypedArray()) { _, i -> saring = if (i == 0) 0 else semua[i - 1].id; bangun() }.show()
        }, paramLebar(8))

        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        val kepala = LinearLayout(this)
        for (n in Aturan.NAMA_HARI_PENDEK) {
            val t = buatTeks(n, 11f, Warna.REDUP, true)
            t.gravity = Gravity.CENTER
            kepala.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        grid.addView(kepala)
        val pertama = bulan.atDay(1)
        var kursor = pertama.minusDays((pertama.dayOfWeek.value - 1).toLong())
        val daftar = if (terpilih != null) listOf(terpilih) else semua
        while (!kursor.isAfter(bulan.atEndOfMonth())) {
            val baris = LinearLayout(this)
            for (i in 0 until 7) {
                val d = kursor
                baris.addView(sel(d, daftar, centang, hariIni), LinearLayout.LayoutParams(0, dp(46), 1f).also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) })
                kursor = kursor.plusDays(1)
            }
            grid.addView(baris)
        }
        isi.addView(grid, paramLebar(8))

        val ket = buatTeks("Cyan: semua selesai · Ungu: sebagian · Abu: belum ada yang dicentang · Kosong: tidak ada jadwal. Ketuk tanggal untuk rincian.", 11f, Warna.REDUP)
        isi.addView(ket, paramLebar(10))
    }

    private fun sel(d: LocalDate, daftar: List<Kebiasaan>, centang: Map<Int, Set<LocalDate>>, hariIni: LocalDate): TextView {
        val t = TextView(this)
        t.text = d.dayOfMonth.toString()
        t.gravity = Gravity.CENTER
        t.textSize = 13f
        val diBulan = YearMonth.from(d) == bulan
        val h = if (d.isAfter(hariIni)) null else Aturan.hari(daftar, centang, d)
        val persen = h?.persen
        val warna = when {
            !diBulan -> Color.TRANSPARENT
            persen == null -> Color.TRANSPARENT
            persen >= 100 -> Warna.CYAN
            persen > 0 -> Warna.UNGU
            else -> Warna.PERMUKAAN2
        }
        t.background = kotak(warna, 8, if (d == hariIni) Warna.AMBER else 0)
        t.setTextColor(when { !diBulan -> Color.TRANSPARENT; persen != null && persen >= 100 -> Warna.LATAR; else -> Warna.TEKS })
        if (diBulan) t.setOnClickListener { rincian(d, centang, hariIni) }
        return t
    }

    private fun rincian(d: LocalDate, centang: Map<Int, Set<LocalDate>>, hariIni: LocalDate) {
        val semua = db.semua()
        val teks = Laporan.hariIni(semua, centang, d, hariIni) + (db.catatan(d).let { if (it.isBlank()) "" else "\n\nCatatan: $it" })
        AlertDialog.Builder(this).setTitle(tanggalTeks(d, hariIni)).setMessage(teks).setPositiveButton("Tutup", null).show()
    }
}
