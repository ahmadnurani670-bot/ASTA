package id.asta.keuangan

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.LocalDate

/** Saldo dan arus kas: pemasukan, pengeluaran, dan selisihnya per bulan. */
class ArusActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private var lembarId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.dapat(this)
        lembarId = intent.getLongExtra("lembar", 0L)
        val gulir = ScrollView(this)
        gulir.setBackgroundColor(Warna.LATAR)
        isi = LinearLayout(this)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(dp(16), dp(24), dp(16), dp(32))
        gulir.addView(isi)
        setContentView(gulir)
    }

    override fun onResume() {
        super.onResume()
        bangun()
    }

    private fun bangun() {
        isi.removeAllViews()
        val hariIni = LocalDate.now()
        val lid: Long? = if (lembarId == 0L) null else lembarId
        val nama = lid?.let { db.namaLembar(it) }
        isi.addView(buatTeks("Arus kas", 22f, Warna.CYAN, true))
        isi.addView(buatTeks(if (lid != null && nama == null) "Semua lembar" else (nama ?: "Semua lembar"), 13f, Warna.REDUP))
        isi.addView(buatTombol(if (lid == null) "Tampilkan lembar ini saja" else "Tampilkan semua lembar") {
            lembarId = if (lid == null) intent.getLongExtra("lembar", 0L) else 0L
            bangun()
        }, paramLebar(8))

        val sal = Arus.saldo(db, lid, hariIni)
        val kartu = buatKartu()
        kartu.addView(buatTeks("Saldo dari seluruh catatan", 12f, Warna.REDUP))
        kartu.addView(buatTeks((if (sal < 0) "-" else "") + Uang.rp(Math.abs(sal)), 28f, if (sal < 0) Warna.AMBER else Warna.TEKS, true))
        kartu.addView(buatTeks("Pemasukan dikurangi pengeluaran yang tercatat, tanpa saldo awal.", 11f, Warna.REDUP))
        isi.addView(kartu, paramLebar(12))

        val bulan = Arus.bulanan(db, lid, hariIni, 6).reversed()
        isi.addView(buatTeks("6 bulan terakhir", 16f, Warna.CYAN, true), paramLebar(20))
        val puncak = maxOf(1L, bulan.maxOf { maxOf(it.masuk, it.keluar) })
        for (b in bulan) {
            val k = buatKartu()
            k.addView(buatTeks(Tgl.bulanTahun(b.awal), 14f, Warna.TEKS, true))
            k.addView(batang("Masuk", b.masuk, puncak, Warna.CYAN))
            k.addView(batang("Keluar", b.keluar, puncak, Warna.AMBER))
            k.addView(buatTeks((if (b.selisih >= 0) "Surplus " else "Defisit ") + Uang.rp(Math.abs(b.selisih)), 13f, if (b.selisih >= 0) Warna.CYAN else Warna.AMBER, true))
            isi.addView(k, paramLebar(8))
        }
    }

    private fun batang(label: String, nilai: Long, puncak: Long, warna: Int): LinearLayout {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.HORIZONTAL
        b.gravity = android.view.Gravity.CENTER_VERTICAL
        b.addView(buatTeks(label, 12f, Warna.REDUP), LinearLayout.LayoutParams(dp(52), -2))
        val area = LinearLayout(this)
        val isiBar = android.view.View(this)
        isiBar.background = kotak(warna, 4)
        area.addView(isiBar, LinearLayout.LayoutParams(0, dp(10), maxOf(0.001f, nilai.toFloat() / puncak)))
        area.addView(android.view.View(this), LinearLayout.LayoutParams(0, dp(10), maxOf(0.0f, 1f - nilai.toFloat() / puncak)))
        b.addView(area, LinearLayout.LayoutParams(0, -2, 1f))
        b.addView(buatTeks(Uang.singkat(nilai), 12f, Warna.TEKS), LinearLayout.LayoutParams(dp(64), -2))
        return b
    }
}
