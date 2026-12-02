package id.asta.keuangan

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.TextStyle

/** Laporan mingguan atau bulanan dengan grafik per hari, tren, dan per kategori. */
class LaporanActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private var jenis = "minggu"
    private var titik: LocalDate = LocalDate.now()
    private var lembarId = 0L // 0 = semua lembar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.dapat(this)
        lembarId = intent.getLongExtra("lembar", 0L)
        val j = intent.getStringExtra("jenis")
        if (j == "minggu" || j == "bulan") jenis = j
        Tgl.baca(intent.getStringExtra("awal"))?.let { titik = it }
        // Dari notifikasi: laporan otomatis selalu untuk semua lembar.
        if (intent.hasExtra("jenis")) lembarId = 0L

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
        val p = Laporan.buat(jenis, titik)
        val lid: Long? = if (lembarId == 0L) null else lembarId
        val namaLembar: String? = if (lid == null) null else db.namaLembar(lid)
        if (lid != null && namaLembar == null) {
            lembarId = 0L
            bangun()
            return
        }

        isi.addView(buatTeks("Laporan", 22f, Warna.CYAN, true))

        val pilihJenis = LinearLayout(this)
        pilihJenis.addView(buatTombol("Mingguan", jenis == "minggu") { jenis = "minggu"; bangun() }, paramBagi())
        pilihJenis.addView(buatTombol("Bulanan", jenis == "bulan") { jenis = "bulan"; bangun() }, paramBagi(0))
        isi.addView(pilihJenis, paramLebar(8))

        val nav = LinearLayout(this)
        nav.gravity = Gravity.CENTER_VERTICAL
        nav.addView(buatTombol("<") { titik = Laporan.geser(p, -1).awal; bangun() })
        val judul = buatTeks(p.judul.replaceFirstChar { it.uppercase() }, 15f, Warna.TEKS, true)
        judul.gravity = Gravity.CENTER
        nav.addView(judul, LinearLayout.LayoutParams(0, -2, 1f))
        val berikut = buatTombol(">") { titik = Laporan.geser(p, 1).awal; bangun() }
        if (!p.akhir.isBefore(hariIni)) {
            berikut.isEnabled = false
            berikut.alpha = 0.35f
        }
        nav.addView(berikut)
        isi.addView(nav, paramLebar(8))

        isi.addView(buatTombol("Lembar: " + (namaLembar ?: "Semua") + "  ▾") { pilihLembar() }, paramLebar(8))

        val data = db.cari(lid, p.awal, p.akhir)
        val r = Laporan.hitung(data)

        val kartu = buatKartu()
        kartu.addView(buatTeks("Total pengeluaran", 12f, Warna.REDUP))
        kartu.addView(buatTeks(Uang.rp(r.total), 28f, Warna.TEKS, true))
        kartu.addView(buatTeks(r.jumlah.toString() + " transaksi", 13f, Warna.REDUP))
        isi.addView(kartu, paramLebar(12))

        // Per hari.
        isi.addView(buatTeks("Per hari", 16f, Warna.CYAN, true), paramLebar(20))
        val perHari = Laporan.perHariUrut(p, r).map { (d, v) ->
            val nama = if (jenis == "minggu") d.dayOfWeek.getDisplayName(TextStyle.SHORT, Tgl.ID) else d.dayOfMonth.toString()
            nama to v
        }
        val g1 = GrafikBatang(this)
        g1.data = perHari
        isi.addView(g1, LinearLayout.LayoutParams(-1, dp(170)))

        // Tren beberapa periode terakhir.
        val jumlahTren = 6
        isi.addView(buatTeks(if (jenis == "minggu") "Tren $jumlahTren minggu terakhir" else "Tren $jumlahTren bulan terakhir", 16f, Warna.CYAN, true), paramLebar(16))
        val tren = ArrayList<Pair<String, Long>>()
        for (i in -(jumlahTren - 1)..0) {
            val q = Laporan.geser(p, i)
            tren.add((if (jenis == "minggu") q.awal.dayOfMonth.toString() + "/" + q.awal.monthValue else Tgl.bulanSingkat(q.awal)) to db.total(lid, q.awal, q.akhir))
        }
        val g2 = GrafikBatang(this)
        g2.data = tren
        isi.addView(g2, LinearLayout.LayoutParams(-1, dp(170)))

        // Per kategori.
        isi.addView(buatTeks("Per kategori", 16f, Warna.CYAN, true), paramLebar(16))
        val g3 = GrafikKategori(this)
        g3.data = r.perKategori.take(8)
        isi.addView(g3, LinearLayout.LayoutParams(-1, -2))

        // Teks lengkap, sama dengan yang dibaca Asta.
        val teks = Laporan.teks(db, p, lid, namaLembar, hariIni)
        isi.addView(buatTeks("Rincian", 16f, Warna.CYAN, true), paramLebar(16))
        val kartuTeks = buatKartu()
        kartuTeks.addView(buatTeks(teks, 13f, Warna.TEKS))
        isi.addView(kartuTeks, paramLebar(4))

        val aksi = LinearLayout(this)
        aksi.addView(buatTombol("Bagikan") {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, teks)
            startActivity(Intent.createChooser(i, "Bagikan laporan"))
        }, paramBagi())
        aksi.addView(buatTombol("Salin") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("laporan", teks))
            Toast.makeText(this, "Laporan disalin.", Toast.LENGTH_SHORT).show()
        }, paramBagi())
        aksi.addView(buatTombol("Otomatis") { laporanTersimpan() }, paramBagi(0))
        isi.addView(aksi, paramLebar(12))
    }

    private fun pilihLembar() {
        val semua = db.semuaLembar()
        val nama = arrayOf("Semua lembar") + semua.map { it.nama }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Tampilkan lembar")
            .setItems(nama) { _, i ->
                lembarId = if (i == 0) 0L else semua[i - 1].id
                bangun()
            }
            .show()
    }

    /** Laporan mingguan dan bulanan yang sudah dibuat otomatis. */
    private fun laporanTersimpan() {
        val daftar = db.laporanTersimpan()
        if (daftar.isEmpty()) {
            Toast.makeText(this, "Belum ada laporan otomatis. Laporan dibuat begitu minggu atau bulan berakhir.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Laporan otomatis")
            .setItems(daftar.map { it.judul }.toTypedArray()) { _, i ->
                AlertDialog.Builder(this)
                    .setTitle(daftar[i].judul)
                    .setMessage(daftar[i].teks)
                    .setPositiveButton("Tutup", null)
                    .show()
            }
            .show()
    }
}
