package id.asta.keuangan

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.os.Bundle
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Toast
import java.time.LocalDate

/** Transaksi berulang (gaji, langganan, tagihan) dan target tabungan. */
class RencanaActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private var lembarId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.dapat(this)
        lembarId = intent.getLongExtra("lembar", 0L)
        if (db.namaLembar(lembarId) == null) lembarId = db.idLembar(null) ?: 0L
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
        isi.addView(buatTeks("Rencana", 22f, Warna.CYAN, true))

        isi.addView(buatTeks("Target tabungan", 16f, Warna.CYAN, true), paramLebar(16))
        val targets = db.semuaTarget()
        if (targets.isEmpty()) isi.addView(buatTeks("Belum ada target. Contoh: HP baru Rp3.000.000.", 13f, Warna.REDUP))
        for (t in targets) {
            val k = buatKartu()
            k.addView(buatTeks(Tabung.teks(t, hariIni), 13f, Warna.TEKS))
            val bar = LinearLayout(this)
            bar.background = kotak(Warna.PERMUKAAN2, 4)
            val p = Tabung.persen(t)
            val terisi = android.view.View(this)
            terisi.background = kotak(if (p >= 100) Warna.CYAN else Warna.UNGU, 4)
            bar.addView(terisi, LinearLayout.LayoutParams(0, dp(8), maxOf(0.001f, p / 100f)))
            bar.addView(android.view.View(this), LinearLayout.LayoutParams(0, dp(8), 1f - p / 100f))
            k.addView(bar, paramLebar(6))
            k.addView(barisTombol(buatTombol("+ Setor") { tanyaAngka("Setor ke " + t.nama, "Jumlah (Rp)") { n -> db.setor(t.id, n); bangun() } },
                buatTombol("- Tarik") { tanyaAngka("Tarik dari " + t.nama, "Jumlah (Rp)") { n -> db.setor(t.id, -n); bangun() } },
                buatTombol("Hapus") { konfirmasi("Hapus target \"" + t.nama + "\"?") { db.hapusTarget(t.id); bangun() } }), paramLebar(8))
            isi.addView(k, paramLebar(8))
        }
        isi.addView(buatTombol("+ Target baru") { formTarget() }, paramLebar(8))

        isi.addView(buatTeks("Berulang otomatis", 16f, Warna.CYAN, true), paramLebar(24))
        isi.addView(buatTeks("Dicatat sendiri saat tanggalnya tiba (dicek saat aplikasi dibuka dan beberapa jam sekali).", 12f, Warna.REDUP))
        val ulang = db.semuaBerulang()
        if (ulang.isEmpty()) isi.addView(buatTeks("Belum ada. Contoh: gaji tiap tanggal 25, atau langganan tiap tanggal 5.", 13f, Warna.REDUP))
        for (b in ulang) {
            val k = buatKartu()
            k.addView(buatTeks(Ulang.teks(b) + " (" + (db.namaLembar(b.lembarId) ?: "?") + ")", 13f, Warna.TEKS))
            Ulang.berikut(b, hariIni)?.let { k.addView(buatTeks("Berikutnya " + Tgl.penuh(it), 12f, Warna.REDUP)) }
            k.addView(buatTombol("Hapus") { konfirmasi("Hapus aturan ini? Transaksi yang sudah tercatat tidak ikut terhapus.") { db.hapusBerulang(b.id); bangun() } }, paramLebar(6))
            isi.addView(k, paramLebar(8))
        }
        isi.addView(buatTombol("+ Transaksi berulang") { formBerulang() }, paramLebar(8))
    }

    private fun konfirmasi(pesan: String, ya: () -> Unit) {
        AlertDialog.Builder(this).setMessage(pesan).setPositiveButton("Ya") { _, _ -> ya() }.setNegativeButton("Batal", null).show()
    }

    private fun tanyaAngka(judul: String, hint: String, ok: (Long) -> Unit) {
        val e = EditText(this)
        e.hint = hint
        e.inputType = InputType.TYPE_CLASS_NUMBER
        val w = LinearLayout(this)
        w.setPadding(dp(20), dp(8), dp(20), 0)
        w.addView(e, LinearLayout.LayoutParams(-1, -2))
        AlertDialog.Builder(this).setTitle(judul).setView(w).setPositiveButton("Simpan") { _, _ ->
            val n = Uang.baca(e.text.toString())
            if (n == null) Toast.makeText(this, "Jumlah tidak valid", Toast.LENGTH_SHORT).show() else ok(n)
        }.setNegativeButton("Batal", null).show()
    }

    private fun formTarget() {
        val w = LinearLayout(this)
        w.orientation = LinearLayout.VERTICAL
        w.setPadding(dp(20), dp(8), dp(20), 0)
        val eNama = EditText(this)
        eNama.hint = "Nama target (HP baru, dana darurat)"
        val eJumlah = EditText(this)
        eJumlah.hint = "Jumlah target (Rp)"
        eJumlah.inputType = InputType.TYPE_CLASS_NUMBER
        var tenggat: LocalDate? = null
        lateinit var bTgl: android.widget.Button
        bTgl = buatTombol("Tanpa tenggat (ketuk untuk memilih)") {
            val a = LocalDate.now().plusMonths(6)
            DatePickerDialog(this, { _, y, m, d -> tenggat = LocalDate.of(y, m + 1, d); bTgl.text = "Tenggat " + Tgl.penuh(tenggat!!) }, a.year, a.monthValue - 1, a.dayOfMonth).show()
        }
        w.addView(eNama); w.addView(eJumlah); w.addView(bTgl, paramLebar(10))
        val dlg = AlertDialog.Builder(this).setTitle("Target baru").setView(w).setPositiveButton("Simpan", null).setNegativeButton("Batal", null).create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val n = eNama.text.toString().trim()
            val j = Uang.baca(eJumlah.text.toString())
            if (n.isEmpty()) { eNama.error = "Isi nama"; return@setOnClickListener }
            if (j == null) { eJumlah.error = "Isi jumlah lebih dari nol"; return@setOnClickListener }
            db.tambahTarget(n, j, tenggat)
            dlg.dismiss()
            bangun()
        }
    }

    private fun formBerulang() {
        val w = LinearLayout(this)
        w.orientation = LinearLayout.VERTICAL
        w.setPadding(dp(20), dp(8), dp(20), 0)
        val jenis = RadioGroup(this)
        jenis.orientation = RadioGroup.HORIZONTAL
        jenis.addView(RadioButton(this).also { it.text = "Pengeluaran"; it.id = 1 })
        jenis.addView(RadioButton(this).also { it.text = "Pemasukan"; it.id = 2 })
        jenis.check(1)
        val eJumlah = EditText(this)
        eJumlah.hint = "Jumlah (Rp)"
        eJumlah.inputType = InputType.TYPE_CLASS_NUMBER
        val eKat = EditText(this)
        eKat.hint = "Kategori (Gaji, Tagihan, Hiburan, ...)"
        val eCatatan = EditText(this)
        eCatatan.hint = "Catatan (opsional)"
        val pola = RadioGroup(this)
        pola.orientation = RadioGroup.HORIZONTAL
        pola.addView(RadioButton(this).also { it.text = "Tiap bulan"; it.id = 1 })
        pola.addView(RadioButton(this).also { it.text = "Tiap minggu"; it.id = 2 })
        pola.check(1)
        val eHari = EditText(this)
        eHari.inputType = InputType.TYPE_CLASS_NUMBER
        eHari.hint = "Tanggal 1-31 (31 = akhir bulan)"
        pola.setOnCheckedChangeListener { _, id -> eHari.hint = if (id == 1) "Tanggal 1-31 (31 = akhir bulan)" else "Hari 1-7 (1 = Senin, 7 = Minggu)" }
        w.addView(jenis); w.addView(eJumlah); w.addView(eKat); w.addView(eCatatan); w.addView(pola); w.addView(eHari)
        val gulir = ScrollView(this)
        gulir.addView(w)
        val dlg = AlertDialog.Builder(this).setTitle("Transaksi berulang").setView(gulir).setPositiveButton("Simpan", null).setNegativeButton("Batal", null).create()
        dlg.show()
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val j = Uang.baca(eJumlah.text.toString())
            val mingguan = pola.checkedRadioButtonId == 2
            val h = eHari.text.toString().trim().toIntOrNull() ?: 0
            if (j == null) { eJumlah.error = "Isi jumlah lebih dari nol"; return@setOnClickListener }
            if (h !in 1..(if (mingguan) 7 else 31)) { eHari.error = if (mingguan) "1 sampai 7" else "1 sampai 31"; return@setOnClickListener }
            db.tambahBerulang(lembarId, jenis.checkedRadioButtonId == 2, j, eKat.text.toString(), eCatatan.text.toString(), mingguan, h, LocalDate.now())
            dlg.dismiss()
            Thread { db.jalankanBerulang(); runOnUiThread { bangun() } }.start()
        }
    }
}

private fun Activity.barisTombol(vararg t: android.view.View): LinearLayout {
    val b = LinearLayout(this)
    for ((i, v) in t.withIndex()) b.addView(v, paramBagi(if (i == t.size - 1) 0 else 8))
    return b
}
