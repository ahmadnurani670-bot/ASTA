package id.asta.keuangan

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate

/** Layar utama: pilih lembar, catat pengeluaran, lihat ringkasan dan daftar terbaru. */
class MainActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private var lembarId = 0L

    private fun prefs() = getSharedPreferences("keuangan", MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.dapat(this)
        lembarId = prefs().getLong("lembar_aktif", 0L)
        val gulir = ScrollView(this)
        gulir.setBackgroundColor(Warna.LATAR)
        isi = LinearLayout(this)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(dp(16), dp(24), dp(16), dp(32))
        gulir.addView(isi)
        setContentView(gulir)

        Otomatis.jadwalkan(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val app = applicationContext
        Thread { try { db.jalankanBerulang(); Otomatis.jalankan(app) } catch (e: Exception) { }; runOnUiThread { bangun() } }.start()
    }

    override fun onResume() {
        super.onResume()
        bangun()
    }

    private fun bangun() {
        isi.removeAllViews()
        val semua = db.semuaLembar()
        if (semua.none { it.id == lembarId }) lembarId = semua.first().id

        isi.addView(buatTeks("Asta Keuangan", 22f, Warna.CYAN, true))
        isi.addView(buatTeks("Catatan pengeluaran yang bisa dibaca dan dirangkum Asta.", 13f, Warna.REDUP))

        // Lembar, seperti sheet pada lembar kerja. Ketuk lama untuk mengganti nama atau menghapus.
        val gulirTab = HorizontalScrollView(this)
        gulirTab.isHorizontalScrollBarEnabled = false
        val barisTab = LinearLayout(this)
        barisTab.orientation = LinearLayout.HORIZONTAL
        for (l in semua) {
            val b = buatTombol(l.nama, l.id == lembarId) { pilih(l.id) }
            b.setOnLongClickListener { menuLembar(l); true }
            barisTab.addView(b, LinearLayout.LayoutParams(-2, -2).also { it.rightMargin = dp(8) })
        }
        barisTab.addView(buatTombol("+ Lembar") { tanya("Nama lembar baru", "") { n ->
            if (db.tambahLembar(n)) {
                lembarId = db.idLembar(n.trim().take(30)) ?: lembarId
                prefs().edit().putLong("lembar_aktif", lembarId).apply()
            } else toast("Nama kosong atau sudah dipakai.")
            bangun()
        } })
        gulirTab.addView(barisTab)
        isi.addView(gulirTab, paramLebar(12))

        // Ringkasan tiga periode.
        val hariIni = LocalDate.now()
        val pHari = Laporan.buat("hari", hariIni)
        val pMinggu = Laporan.buat("minggu", hariIni)
        val pBulan = Laporan.buat("bulan", hariIni)
        val kartu = buatKartu()
        kartu.addView(buatTeks("Pengeluaran " + Tgl.bulanTahun(hariIni), 12f, Warna.REDUP))
        kartu.addView(buatTeks(Uang.rp(db.total(lembarId, pBulan.awal, pBulan.akhir)), 28f, Warna.TEKS, true))
        kartu.addView(baris2("Minggu ini", Uang.rp(db.total(lembarId, pMinggu.awal, pMinggu.akhir))))
        kartu.addView(baris2("Hari ini", Uang.rp(db.total(lembarId, pHari.awal, pHari.akhir))))
        val masukBulan = db.totalMasuk(lembarId, pBulan.awal, pBulan.akhir)
        if (masukBulan > 0) {
            kartu.addView(baris2("Pemasukan bulan ini", Uang.rp(masukBulan)))
            val sel = masukBulan - db.total(lembarId, pBulan.awal, pBulan.akhir)
            kartu.addView(baris2(if (sel >= 0) "Surplus bulan ini" else "Defisit bulan ini", Uang.rp(Math.abs(sel))))
        }
        isi.addView(kartu, paramLebar(16))

        val catat = LinearLayout(this)
        catat.orientation = LinearLayout.HORIZONTAL
        catat.addView(buatTombol("+ Pengeluaran", true) { form(null, false) }, paramBagi())
        catat.addView(buatTombol("+ Pemasukan") { form(null, true) }, paramBagi(0))
        isi.addView(catat, paramLebar(16))
        val aksi0 = LinearLayout(this)
        aksi0.orientation = LinearLayout.HORIZONTAL
        aksi0.addView(buatTombol("Arus kas") { startActivity(Intent(this, ArusActivity::class.java).putExtra("lembar", lembarId)) }, paramBagi())
        aksi0.addView(buatTombol("Rencana") { startActivity(Intent(this, RencanaActivity::class.java).putExtra("lembar", lembarId)) }, paramBagi(0))
        isi.addView(aksi0, paramLebar(8))
        val aksi = LinearLayout(this)
        aksi.orientation = LinearLayout.HORIZONTAL
        aksi.addView(buatTombol("Laporan") {
            startActivity(Intent(this, LaporanActivity::class.java).putExtra("lembar", lembarId))
        }, paramBagi())
        aksi.addView(buatTombol("Ekspor Excel") { ekspor() }, paramBagi())
        aksi.addView(buatTombol("Kategori") { kelolaKategori() }, paramBagi(0))
        isi.addView(aksi, paramLebar(8))

        // Daftar terbaru, dikelompokkan per tanggal.
        isi.addView(buatTeks("Terbaru", 16f, Warna.CYAN, true), paramLebar(20))
        val daftar = db.terbaru(lembarId, 60)
        if (daftar.isEmpty()) {
            isi.addView(buatTeks("Belum ada catatan di lembar ini. Ketuk \"+ Pengeluaran\" atau \"+ Pemasukan\", atau minta Asta: \"catat makan siang 25 ribu\".", 14f, Warna.REDUP))
            return
        }
        var tanggalTerakhir = ""
        for (t in daftar) {
            if (t.tanggal != tanggalTerakhir) {
                tanggalTerakhir = t.tanggal
                val d = LocalDate.parse(t.tanggal)
                val h = baris2(Tgl.hari(d), Uang.rp(db.total(lembarId, d, d)))
                h.setPadding(0, dp(12), 0, 0)
                isi.addView(h)
            }
            isi.addView(barisTransaksi(t))
        }
    }

    private fun baris2(kiri: String, kanan: String): LinearLayout {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.HORIZONTAL
        b.addView(buatTeks(kiri, 14f, Warna.REDUP), LinearLayout.LayoutParams(0, -2, 1f))
        b.addView(buatTeks(kanan, 14f, Warna.TEKS, true))
        return b
    }

    private fun barisTransaksi(t: Transaksi): LinearLayout {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.HORIZONTAL
        b.gravity = Gravity.CENTER_VERTICAL
        b.background = kotak(Warna.PERMUKAAN, 12, Warna.GARIS)
        b.setPadding(dp(14), dp(10), dp(14), dp(10))
        val kiri = LinearLayout(this)
        kiri.orientation = LinearLayout.VERTICAL
        kiri.addView(buatTeks(t.kategori, 15f, Warna.TEKS, true))
        if (t.catatan.isNotBlank()) kiri.addView(buatTeks(t.catatan, 13f, Warna.REDUP))
        b.addView(kiri, LinearLayout.LayoutParams(0, -2, 1f))
        b.addView(buatTeks((if (t.masuk) "+ " else "") + Uang.rp(t.jumlah), 15f, if (t.masuk) Warna.CYAN else Warna.AMBER, true))
        b.setOnClickListener { form(t, t.masuk) }
        b.setOnLongClickListener {
            AlertDialog.Builder(this)
                .setMessage("Hapus " + (if (t.masuk) "pemasukan " else "") + Uang.rp(t.jumlah) + " (" + t.kategori + ")?")
                .setPositiveButton("Hapus") { _, _ -> db.hapus(t.id); bangun() }
                .setNegativeButton("Batal", null)
                .show()
            true
        }
        b.layoutParams = paramLebar(6)
        return b
    }

    private fun pilih(id: Long) {
        lembarId = id
        prefs().edit().putLong("lembar_aktif", id).apply()
        bangun()
    }

    private fun menuLembar(l: Lembar) {
        AlertDialog.Builder(this)
            .setTitle(l.nama)
            .setItems(arrayOf("Ganti nama", "Hapus lembar")) { _, i ->
                if (i == 0) {
                    tanya("Nama baru", l.nama) { n ->
                        if (!db.ubahLembar(l.id, n)) toast("Nama kosong atau sudah dipakai.")
                        bangun()
                    }
                } else {
                    val n = db.jumlahTransaksiLembar(l.id)
                    AlertDialog.Builder(this)
                        .setMessage("Hapus lembar \"" + l.nama + "\" beserta $n pengeluaran di dalamnya? Ini tidak bisa dibatalkan.")
                        .setPositiveButton("Hapus") { _, _ ->
                            if (!db.hapusLembar(l.id)) toast("Minimal harus ada satu lembar.")
                            bangun()
                        }
                        .setNegativeButton("Batal", null)
                        .show()
                }
            }
            .show()
    }

    private fun kelolaKategori() {
        val daftar = db.kategori()
        AlertDialog.Builder(this)
            .setTitle("Kategori (ketuk untuk menghapus)")
            .setItems(daftar.toTypedArray()) { _, i ->
                AlertDialog.Builder(this)
                    .setMessage("Hapus kategori \"" + daftar[i] + "\" dari daftar saran? Pengeluaran lama tetap memakai kategori ini.")
                    .setPositiveButton("Hapus") { _, _ -> db.hapusKategori(daftar[i]); kelolaKategori() }
                    .setNegativeButton("Kembali") { _, _ -> kelolaKategori() }
                    .show()
            }
            .setPositiveButton("Tambah") { _, _ -> tanya("Kategori baru", "") { db.tambahKategori(it); kelolaKategori() } }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun ekspor() {
        toast("Membuat berkas Excel...")
        val app = applicationContext
        Thread {
            val h = Ekspor.simpan(app)
            runOnUiThread {
                toast(h.pesan)
                val uri = h.uri
                if (uri != null) {
                    try {
                        startActivity(
                            Intent(Intent.ACTION_VIEW)
                                .setDataAndType(uri, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        )
                    } catch (e: Exception) {
                        // tidak ada aplikasi pembuka xlsx; berkas tetap tersimpan
                    }
                }
            }
        }.start()
    }

    /** Formulir catat atau ubah satu pengeluaran. Tetap terbuka kalau isiannya belum valid. */
    private fun form(t: Transaksi?, masuk: Boolean) {
        val kolom = LinearLayout(this)
        kolom.orientation = LinearLayout.VERTICAL
        kolom.setPadding(dp(20), dp(8), dp(20), 0)

        val eJumlah = EditText(this)
        eJumlah.hint = "Jumlah (Rp)"
        eJumlah.inputType = InputType.TYPE_CLASS_NUMBER
        if (t != null) eJumlah.setText(t.jumlah.toString())

        val eKat = AutoCompleteTextView(this)
        eKat.hint = if (masuk) "Kategori (Gaji, Bonus, Hadiah, ...)" else "Kategori"
        eKat.setSingleLine(true)
        eKat.threshold = 0
        eKat.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, db.kategori()))
        if (t != null) eKat.setText(t.kategori)
        eKat.setOnClickListener { eKat.showDropDown() }
        eKat.setOnFocusChangeListener { _, f -> if (f) eKat.showDropDown() }

        val eCatatan = EditText(this)
        eCatatan.hint = "Catatan (opsional)"
        eCatatan.setSingleLine(true)
        if (t != null) eCatatan.setText(t.catatan)

        var tgl = if (t != null) LocalDate.parse(t.tanggal) else LocalDate.now()
        lateinit var bTgl: Button
        bTgl = buatTombol(Tgl.penuh(tgl)) {
            DatePickerDialog(this, { _, y, m, d ->
                tgl = LocalDate.of(y, m + 1, d)
                bTgl.text = Tgl.penuh(tgl)
            }, tgl.year, tgl.monthValue - 1, tgl.dayOfMonth).show()
        }

        kolom.addView(eJumlah)
        kolom.addView(eKat)
        kolom.addView(eCatatan)
        kolom.addView(bTgl, paramLebar(12))

        val dlg = AlertDialog.Builder(this)
            .setTitle((if (t == null) "Catat " else "Ubah ") + (if (masuk) "pemasukan" else "pengeluaran"))
            .setView(kolom)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
            .create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val jumlah = Uang.baca(eJumlah.text.toString())
            if (jumlah == null) {
                eJumlah.error = "Isi jumlah lebih dari nol"
                return@setOnClickListener
            }
            val kat = eKat.text.toString()
            val cat = eCatatan.text.toString()
            if (t == null) db.tambah(lembarId, tgl, jumlah, kat, cat, masuk) else db.ubah(t.id, t.lembarId, tgl, jumlah, kat, cat, masuk)
            dlg.dismiss()
            bangun()
        }
    }

    private fun tanya(judul: String, awal: String, ok: (String) -> Unit) {
        val e = EditText(this)
        e.setSingleLine(true)
        e.setText(awal)
        val k = LinearLayout(this)
        k.setPadding(dp(20), dp(8), dp(20), 0)
        k.addView(e, LinearLayout.LayoutParams(-1, -2))
        AlertDialog.Builder(this)
            .setTitle(judul)
            .setView(k)
            .setPositiveButton("Simpan") { _, _ -> ok(e.text.toString()) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toast(teks: String) = Toast.makeText(this, teks, Toast.LENGTH_LONG).show()
}
