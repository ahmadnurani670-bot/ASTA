package id.asta.kebiasaan

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.CheckBox
import android.widget.LinearLayout
import java.time.LocalDate

/** Layar utama: kebiasaan satu hari beserta centangnya. */
class MainActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private var tgl: LocalDate = LocalDate.now()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.dapat(this)
        val k = Kerangka(this)
        isi = k.isi
        setContentView(k.gulir)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val app = applicationContext
        Thread { try { Pengingat.pasang(app) } catch (e: Exception) { } }.start()
    }

    override fun onResume() {
        super.onResume()
        if (tgl.isAfter(LocalDate.now())) tgl = LocalDate.now()
        bangun()
    }

    private fun bangun() {
        isi.removeAllViews()
        val hariIni = LocalDate.now()
        val semua = db.semua()
        val centang = db.centang()
        isi.addView(buatTeks("Kebiasaan", 26f, Warna.TEKS, true))

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER_VERTICAL
        nav.addView(buatTombol("‹") { tgl = tgl.minusDays(1); bangun() }, paramBagi(8).also { it.width = dp(52); it.weight = 0f })
        val judul = buatTeks(tanggalTeks(tgl, hariIni), 16f, Warna.CYAN, true)
        judul.gravity = Gravity.CENTER
        nav.addView(judul, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val maju = buatTombol("›") { tgl = tgl.plusDays(1); bangun() }
        maju.isEnabled = tgl.isBefore(hariIni)
        maju.alpha = if (maju.isEnabled) 1f else 0.35f
        nav.addView(maju, LinearLayout.LayoutParams(dp(52), LinearLayout.LayoutParams.WRAP_CONTENT))
        isi.addView(nav, paramLebar(8))

        val tampil = semua.filter { Aturan.aktif(it, tgl) && (Aturan.terjadwal(it, tgl) || it.jenis == Jenis.KUOTA || tgl in (centang[it.id] ?: emptySet())) }
        val h = Aturan.hari(semua, centang, tgl)
        val kartuRingkas = buatKartu()
        if (semua.none { it.berhenti == null }) {
            kartuRingkas.addView(buatTeks("Belum ada kebiasaan. Ketuk \"Kelola\" untuk menambah, atau minta Asta lewat suara.", 14f, Warna.REDUP))
        } else if (tampil.isEmpty()) {
            kartuRingkas.addView(buatTeks("Tidak ada kebiasaan terjadwal pada hari ini.", 14f, Warna.REDUP))
        } else {
            kartuRingkas.addView(buatTeks(h.selesai.toString() + " dari " + h.jadwal + " selesai" + (h.persen?.let { " ($it%)" } ?: ""), 16f, Warna.TEKS, true))
        }
        isi.addView(kartuRingkas, paramLebar(12))

        val perKategori = tampil.groupBy { it.kategori.ifBlank { "Lainnya" } }
        for ((kat, daftar) in perKategori.toSortedMap()) {
            isi.addView(buatTeks(kat.uppercase(), 12f, Warna.REDUP, true), paramLebar(14))
            for (b in daftar.sortedBy { it.id }) isi.addView(baris(b, centang[b.id] ?: emptySet(), hariIni), paramLebar(6))
        }

        isi.addView(barisTombol(buatTombol("Kalender") { startActivity(Intent(this, KalenderActivity::class.java)) },
            buatTombol("Statistik") { startActivity(Intent(this, StatistikActivity::class.java)) }), paramLebar(20))
        isi.addView(barisTombol(buatTombol("Catatan") { startActivity(Intent(this, CatatanActivity::class.java).putExtra("tgl", tgl.toString())) },
            buatTombol("Kelola", true) { startActivity(Intent(this, KebiasaanActivity::class.java)) }), paramLebar(8))
    }

    private fun baris(k: Kebiasaan, c: Set<LocalDate>, hariIni: LocalDate): LinearLayout {
        val kartu = buatKartu()
        val s = Aturan.streak(k, c, hariIni)
        val kuota = if (k.jenis == Jenis.KUOTA) Aturan.capaianMinggu(k, c, Aturan.awalMinggu(tgl), null) else 0
        val kotak = CheckBox(this)
        kotak.text = k.nama
        kotak.textSize = 16f
        kotak.setTextColor(Warna.TEKS)
        kotak.isChecked = tgl in c
        kotak.setOnCheckedChangeListener { _, ada ->
            Thread { db.setCentang(k.id, tgl, ada); runOnUiThread { bangun() } }.start()
        }
        kartu.addView(kotak)
        val info = Aturan.jadwalTeks(k) + (if (k.jenis == Jenis.KUOTA) ", minggu ini $kuota/${k.kuota}" else "") + (if (k.jamMenit >= 0) ", " + Aturan.jamTeks(k.jamMenit) else "")
        kartu.addView(buatTeks(info, 12f, Warna.REDUP))
        kartu.addView(buatTeks(Aturan.streakTeks(s), 12f, if (s.sekarang > 0) Warna.AMBER else Warna.REDUP))
        return kartu
    }
}
