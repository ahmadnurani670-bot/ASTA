package id.asta.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.ZoneId

/** Statistik produktivitas per minggu, bulan, dan tahun: grafik penyelesaian tugas, ketepatan waktu, dan kecepatan pengerjaan. */
class StatistikActivity : Activity() {
    private lateinit var judul: TextView
    private lateinit var grafik: BarGrafik
    private lateinit var kotakAngka: LinearLayout
    private lateinit var isiTeks: TextView
    private lateinit var tombolPeriode: List<android.widget.Button>
    private val zona: ZoneId = ZoneId.systemDefault()
    private var jenis = JenisPeriode.MINGGU
    private var rentang: Rentang = StatistikAturan.rentang(JenisPeriode.MINGGU, LocalDate.now())
    private var generasi = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val gulir = ScrollView(this)
        gulir.setBackgroundColor(Warna.LATAR)
        val isi = LinearLayout(this)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(dp(16), dp(24), dp(16), dp(32))
        gulir.addView(isi)
        setContentView(gulir)

        isi.addView(buatTeks("Statistik produktivitas", 22f, Warna.CYAN, true))
        isi.addView(buatTeks("Dihitung dari tugas yang kamu centang selesai. Catatannya tetap ada walau tugasnya dibersihkan dari daftar.", 11f, Warna.REDUP))

        val pilih = LinearLayout(this)
        val tombol = ArrayList<android.widget.Button>()
        for (j in JenisPeriode.values()) {
            val t = buatTombol(j.label) { ganti(j) }
            tombol.add(t)
            pilih.addView(t, paramBagi(if (j == JenisPeriode.TAHUN) 0 else 6))
        }
        tombolPeriode = tombol
        isi.addView(pilih, paramLebar(12))

        val nav = LinearLayout(this)
        nav.gravity = Gravity.CENTER_VERTICAL
        nav.addView(buatTombol("<") { geser(-1) })
        judul = buatTeks("", 16f, Warna.TEKS, true)
        judul.gravity = Gravity.CENTER
        nav.addView(judul, LinearLayout.LayoutParams(0, -2, 1f))
        nav.addView(buatTombol(">") { geser(1) })
        isi.addView(nav, paramLebar(8))

        grafik = BarGrafik(this)
        isi.addView(grafik, paramLebar(8))

        kotakAngka = LinearLayout(this)
        kotakAngka.orientation = LinearLayout.VERTICAL
        isi.addView(kotakAngka, paramLebar(8))

        isiTeks = buatTeks("", 14f, Warna.TEKS)
        isi.addView(isiTeks, paramLebar(12))
    }

    override fun onResume() {
        super.onResume()
        segarkan()
    }

    private fun ganti(j: JenisPeriode) {
        jenis = j
        rentang = StatistikAturan.rentang(j, LocalDate.now())
        segarkan()
    }

    private fun geser(n: Int) {
        rentang = StatistikAturan.geser(rentang, n)
        segarkan()
    }

    private fun angka(nilai: String, label: String): LinearLayout {
        val k = LinearLayout(this)
        k.orientation = LinearLayout.VERTICAL
        k.background = kotak(Warna.PERMUKAAN, 12, Warna.GARIS)
        k.setPadding(dp(12), dp(8), dp(12), dp(8))
        k.addView(buatTeks(nilai, 20f, Warna.CYAN, true))
        k.addView(buatTeks(label, 11f, Warna.REDUP))
        return k
    }

    private fun segarkan() {
        for ((i, t) in tombolPeriode.withIndex()) t.alpha = if (JenisPeriode.values()[i] == jenis) 1f else 0.55f
        judul.text = rentang.judul
        val g = ++generasi
        val app = applicationContext
        val r = rentang
        Thread {
            val sel = try { GudangTugas.riwayat(app) } catch (e: Exception) { emptyList() }
            val ada = try { GudangTugas.semua(app) } catch (e: Exception) { emptyList() }
            val sekarang = StatistikAturan.hitung(r, sel, ada, zona)
            val sebelum = StatistikAturan.hitung(StatistikAturan.geser(r, -1), sel, ada, zona)
            val hariIni = LocalDate.now()
            val telat = ada.count { !it.selesai && TugasAturan.prioritas(it, hariIni) == Prioritas.LEWAT }
            val hariIniTenggat = ada.count { !it.selesai && it.tenggat == hariIni }
            runOnUiThread {
                if (g != generasi || isFinishing) return@runOnUiThread
                tampil(sekarang, sebelum, telat, hariIniTenggat)
            }
        }.start()
    }

    private fun tampil(s: Statistik, sebelum: Statistik, telat: Int, tenggatHariIni: Int) {
        grafik.batang = s.batang
        kotakAngka.removeAllViews()
        val baris1 = LinearLayout(this)
        baris1.addView(angka(s.selesai.toString(), "tugas selesai"), paramBagi(8))
        baris1.addView(angka(s.persenTepat?.let { "$it%" } ?: "-", "tepat waktu"), paramBagi(0))
        kotakAngka.addView(baris1)
        val baris2 = LinearLayout(this)
        baris2.addView(angka(s.rataRataJam?.let { StatistikAturan.formatDurasi(it) } ?: "-", "rata-rata pengerjaan"), paramBagi(8))
        baris2.addView(angka(if (s.totalEstimasiMenit > 0) StatistikAturan.formatEstimasi(s.totalEstimasiMenit) else "-", "perkiraan terselesaikan"), paramBagi(0))
        kotakAngka.addView(baris2, paramLebar(8))

        val sb = StringBuilder(StatistikAturan.ringkas(s, sebelum))
        sb.append("\n\nSaat ini: ")
        sb.append(if (tenggatHariIni > 0) "$tenggatHariIni tugas bertenggat hari ini" else "tidak ada tugas bertenggat hari ini")
        if (telat > 0) sb.append(", $telat tugas terlambat")
        sb.append(".\nMode Mentor: ").append(MentorAturan.labelInterval(Mentor.interval(this))).append(" (atur di layar Tugas).")
        isiTeks.text = sb.toString()
    }
}
