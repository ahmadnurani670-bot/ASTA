package id.asta.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Kalender Asta: tampilan bulan berbentuk kotak, daftar acara pada tanggal terpilih, dan jalan masuk ke tambah atau ubah acara. */
class KalenderActivity : Activity(), KisiKalender.Pendengar {
    private lateinit var kisi: KisiKalender
    private lateinit var judulBulan: TextView
    private lateinit var judulHari: TextView
    private lateinit var daftarHari: LinearLayout
    private lateinit var statusSinkron: TextView
    private val zona: ZoneId = ZoneId.systemDefault()
    private val lokal = Locale("id", "ID")
    private val fBulan = DateTimeFormatter.ofPattern("MMMM yyyy", lokal)
    private val fHari = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", lokal)

    private var bulan: YearMonth = YearMonth.now()
    private var dipilih: LocalDate = LocalDate.now()
    private var peta: Map<LocalDate, List<Acara>> = emptyMap()
    private var generasi = 0
    private var sudahSinkronAwal = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Kisi.bacaTanggal(intent.getStringExtra("tanggal") ?: "")?.let {
            dipilih = it
            bulan = YearMonth.from(it)
        }

        val gulir = ScrollView(this)
        gulir.setBackgroundColor(Warna.LATAR)
        val isi = LinearLayout(this)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(dp(12), dp(24), dp(12), dp(32))
        gulir.addView(isi)
        setContentView(gulir)

        val atas = LinearLayout(this)
        atas.gravity = Gravity.CENTER_VERTICAL
        atas.addView(buatTeks("Kalender Asta", 22f, Warna.CYAN, true), LinearLayout.LayoutParams(0, -2, 1f))
        atas.addView(buatTombol("Hari ini") {
            bulan = YearMonth.now()
            dipilih = LocalDate.now()
            segarkanSemua()
        })
        isi.addView(atas, paramLebar(0))

        val nav = LinearLayout(this)
        nav.gravity = Gravity.CENTER_VERTICAL
        nav.addView(buatTombol("<") { saatGantiBulan(-1) })
        judulBulan = buatTeks("", 17f, Warna.TEKS, true)
        judulBulan.gravity = Gravity.CENTER
        nav.addView(judulBulan, LinearLayout.LayoutParams(0, -2, 1f))
        nav.addView(buatTombol(">") { saatGantiBulan(1) })
        isi.addView(nav, paramLebar(8))

        kisi = KisiKalender(this)
        kisi.pendengar = this
        isi.addView(kisi, paramLebar(8))

        isi.addView(buatTeks("Biru: acara Asta. Kuning: tenggat tugas. Ungu: Google Kalender (hanya dibaca).", 11f, Warna.REDUP), paramLebar(4))
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            isi.addView(buatTeks("Acara Google Kalender belum tampil. Izinkan kalender lewat Setelan Asta kalau ingin melihatnya di sini.", 11f, Warna.AMBER))
        }

        judulHari = buatTeks("", 16f, Warna.CYAN, true)
        isi.addView(judulHari, paramLebar(16))
        isi.addView(buatTombol("+ Acara baru", true) { bukaForm(null) }, paramLebar(4))
        daftarHari = LinearLayout(this)
        daftarHari.orientation = LinearLayout.VERTICAL
        isi.addView(daftarHari, paramLebar(4))

        statusSinkron = buatTeks("", 12f, Warna.REDUP)
        isi.addView(statusSinkron, paramLebar(20))
        isi.addView(buatTombol(if (Sinkron.aktif(this)) "Sinkronkan sekarang" else "Atur sinkronisasi antar HP") {
            if (Sinkron.aktif(this)) sinkronkan() else startActivity(Intent(this, SinkronActivity::class.java))
        }, paramLebar(4))
    }

    override fun onResume() {
        super.onResume()
        val app = applicationContext
        Thread { PengingatAcara.selaraskan(app) }.start()
        segarkanSemua()
        if (!sudahSinkronAwal && Sinkron.aktif(this)) {
            sudahSinkronAwal = true
            sinkronkan()
        } else {
            statusSinkron.text = statusSinkronTeks()
        }
    }

    private fun statusSinkronTeks(): String =
        if (!Sinkron.aktif(this)) "Sinkronisasi antar HP belum diatur." else if (Sinkron.status.isEmpty()) "Sinkronisasi aktif." else Sinkron.status

    private fun sinkronkan() {
        statusSinkron.text = "Menyinkronkan..."
        Sinkron.jalankan(this) { pesan ->
            statusSinkron.text = pesan
            if (!isFinishing) segarkanSemua()
        }
    }

    // ---------- tampilan ----------

    private fun segarkanSemua() {
        kisi.bulan = bulan
        kisi.dipilih = dipilih
        judulBulan.text = bulan.format(fBulan).replaceFirstChar { it.uppercase() }
        judulHari.text = dipilih.format(fHari)
        tampilHari()
        muat()
    }

    /** Membaca acara untuk seluruh kotak yang terlihat. Pembacaan Google Kalender dilakukan di thread latar. */
    private fun muat() {
        val g = ++generasi
        val grid = Kisi.matriksBulan(bulan)
        val dari = grid.first().first()
        val sampai = grid.last().last()
        val app = applicationContext
        Thread {
            val asta = GudangAcara.semua(app)
            val google = Kalender.acaraGoogle(app, Kisi.awalHari(dari, zona), Kisi.awalHari(sampai.plusDays(1), zona))
            val tugas = TugasKalender.acara(app, zona)
            val hasil = Kisi.petaHari(asta + google + tugas, dari, sampai, zona)
            runOnUiThread {
                if (g == generasi && !isFinishing) {
                    peta = hasil
                    kisi.acaraPerHari = hasil
                    tampilHari()
                }
            }
        }.start()
    }

    private fun tampilHari() {
        daftarHari.removeAllViews()
        val daftar = peta[dipilih] ?: emptyList()
        if (daftar.isEmpty()) {
            daftarHari.addView(buatTeks("Tidak ada acara pada tanggal ini.", 14f, Warna.REDUP))
            return
        }
        for (a in daftar) daftarHari.addView(kartuAcara(a), paramLebar(8))
    }

    private fun kartuAcara(a: Acara): LinearLayout {
        val k = LinearLayout(this)
        k.orientation = LinearLayout.HORIZONTAL
        k.gravity = Gravity.CENTER_VERTICAL
        val tugas = TugasKalender.adalahTugas(a)
        k.background = kotak(Warna.PERMUKAAN, 12, if (tugas) Warna.AMBER else if (a.milikAsta) Warna.GARIS else Warna.UNGU_TUA)
        k.setPadding(dp(14), dp(10), dp(14), dp(10))

        val waktu = buatTeks(Kisi.waktuSingkat(a, dipilih, zona), 13f, if (tugas) Warna.AMBER else if (a.milikAsta) Warna.CYAN else Warna.UNGU, true)
        k.addView(waktu, LinearLayout.LayoutParams(dp(92), -2))

        val kanan = LinearLayout(this)
        kanan.orientation = LinearLayout.VERTICAL
        kanan.addView(buatTeks(a.judul, 15f, Warna.TEKS, true))
        val rincian = ArrayList<String>()
        if (a.lokasi.isNotBlank()) rincian.add(a.lokasi)
        if (a.lampiran.isNotEmpty()) rincian.add(a.lampiran.size.toString() + " lampiran")
        if (tugas) rincian.add("Tugas") else if (!a.milikAsta) rincian.add("Google Kalender")
        if (rincian.isNotEmpty()) kanan.addView(buatTeks(rincian.joinToString(" - "), 12f, Warna.REDUP))
        k.addView(kanan, LinearLayout.LayoutParams(0, -2, 1f))

        k.setOnClickListener {
            if (tugas) startActivity(Intent(this, TugasActivity::class.java)) else if (a.milikAsta) bukaForm(a.id) else rincianGoogle(a)
        }
        return k
    }

    private fun rincianGoogle(a: Acara) {
        val sb = StringBuilder(Kisi.waktuSingkat(a, dipilih, zona))
        if (a.lokasi.isNotBlank()) sb.append("\nDi ").append(a.lokasi)
        sb.append("\n\nAcara ini milik Google Kalender dan hanya bisa diubah di aplikasi Google Kalender.")
        AlertDialog.Builder(this).setTitle(a.judul).setMessage(sb.toString()).setPositiveButton("Tutup", null).show()
    }

    private fun bukaForm(idAcara: String?) {
        val i = Intent(this, AcaraActivity::class.java)
        if (idAcara != null) i.putExtra("id", idAcara) else i.putExtra("tanggal", dipilih.toString())
        startActivity(i)
    }

    // ---------- KisiKalender.Pendengar ----------

    override fun saatPilih(tanggal: LocalDate) {
        dipilih = tanggal
        if (YearMonth.from(tanggal) != bulan) bulan = YearMonth.from(tanggal)
        segarkanSemua()
    }

    override fun saatGantiBulan(selisih: Int) {
        bulan = bulan.plusMonths(selisih.toLong())
        dipilih = bulan.atDay(minOf(dipilih.dayOfMonth, bulan.lengthOfMonth()))
        segarkanSemua()
    }
}
