package id.asta.kebiasaan

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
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

/** Daftar dan formulir kebiasaan: nama, kategori, jadwal fleksibel, jam pengingat. */
class KebiasaanActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout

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
        isi.addView(buatTeks("Kelola kebiasaan", 24f, Warna.TEKS, true))
        isi.addView(buatTombol("+ Kebiasaan baru", true) { form(null) }, paramLebar(8))
        val semua = db.semua()
        for (arsip in listOf(false, true)) {
            val bagian = semua.filter { (it.berhenti != null) == arsip }
            if (bagian.isEmpty()) continue
            isi.addView(buatTeks(if (arsip) "DIARSIPKAN" else "AKTIF", 12f, Warna.REDUP, true), paramLebar(16))
            for (k in bagian) {
                val kt = buatKartu()
                kt.addView(buatTeks(k.nama, 16f, Warna.TEKS, true))
                kt.addView(buatTeks((k.kategori.ifBlank { "tanpa kategori" }) + " · " + Aturan.jadwalTeks(k) + (if (k.jamMenit >= 0) " · " + Aturan.jamTeks(k.jamMenit) else ""), 12f, Warna.REDUP))
                kt.setOnClickListener { if (arsip) menuArsip(k) else form(k) }
                isi.addView(kt, paramLebar(6))
            }
        }
    }

    private fun menuArsip(k: Kebiasaan) {
        AlertDialog.Builder(this).setTitle(k.nama).setItems(arrayOf("Aktifkan kembali", "Hapus permanen beserta riwayat")) { _, i ->
            if (i == 0) { db.arsipkan(k.id, null); bangun() }
            else AlertDialog.Builder(this).setMessage("Hapus \"" + k.nama + "\" dan seluruh riwayat centangnya? Ini tidak bisa dibatalkan.")
                .setPositiveButton("Hapus") { _, _ -> db.hapus(k.id); bangun() }.setNegativeButton("Batal", null).show()
        }.show()
    }

    private fun form(lama: Kebiasaan?) {
        val dasar = LinearLayout(this)
        dasar.orientation = LinearLayout.VERTICAL
        dasar.setPadding(dp(20), dp(8), dp(20), dp(8))

        val nama = EditText(this)
        nama.hint = "Nama kebiasaan"
        nama.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        nama.setText(lama?.nama ?: "")
        dasar.addView(nama)

        val kategori = EditText(this)
        kategori.hint = "Kategori (kesehatan, produktivitas, pengembangan diri, ...)"
        kategori.inputType = InputType.TYPE_CLASS_TEXT
        kategori.setText(lama?.kategori ?: "")
        dasar.addView(kategori)
        val ada = (Aturan.KATEGORI_BAWAAN + db.kategoriAda()).distinct()
        dasar.addView(buatTombol("Pilih kategori") {
            AlertDialog.Builder(this).setItems(ada.toTypedArray()) { _, i -> kategori.setText(ada[i]) }.show()
        }, paramLebar(4))

        val grup = RadioGroup(this)
        val rHarian = RadioButton(this).also { it.text = "Setiap hari"; it.id = 1 }
        val rHari = RadioButton(this).also { it.text = "Hari tertentu"; it.id = 2 }
        val rKuota = RadioButton(this).also { it.text = "Berapa kali seminggu"; it.id = 3 }
        grup.addView(rHarian); grup.addView(rHari); grup.addView(rKuota)
        grup.check(when (lama?.jenis) { Jenis.HARI -> 2; Jenis.KUOTA -> 3; else -> 1 })
        dasar.addView(grup, paramLebar(10))

        val barisHari = LinearLayout(this)
        val kotakHari = (0 until 7).map { i ->
            val c = CheckBox(this)
            c.text = Aturan.NAMA_HARI_PENDEK[i]
            c.textSize = 10f
            c.isChecked = lama?.let { it.hariMask and (1 shl i) != 0 } ?: (i < 5)
            barisHari.addView(c, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            c
        }
        dasar.addView(barisHari)

        val kuota = EditText(this)
        kuota.hint = "Kali per minggu (1-7)"
        kuota.inputType = InputType.TYPE_CLASS_NUMBER
        kuota.setText((lama?.kuota ?: 3).toString())
        dasar.addView(kuota)

        fun segarkan() {
            barisHari.visibility = if (grup.checkedRadioButtonId == 2) android.view.View.VISIBLE else android.view.View.GONE
            kuota.visibility = if (grup.checkedRadioButtonId == 3) android.view.View.VISIBLE else android.view.View.GONE
        }
        grup.setOnCheckedChangeListener { _, _ -> segarkan() }
        segarkan()

        var jam = lama?.jamMenit ?: -1
        val tombolJam = buatTombol("") { }
        fun teksJam() { tombolJam.text = if (jam < 0) "Pengingat: mati (ketuk untuk atur)" else "Pengingat: " + Aturan.jamTeks(jam) + " (ketuk untuk ubah)" }
        teksJam()
        tombolJam.setOnClickListener {
            val awal = if (jam < 0) 7 * 60 else jam
            TimePickerDialog(this, { _, h, m -> jam = h * 60 + m; teksJam() }, awal / 60, awal % 60, true).show()
        }
        dasar.addView(tombolJam, paramLebar(10))
        dasar.addView(buatTombol("Matikan pengingat") { jam = -1; teksJam() }, paramLebar(4))

        val gulir = ScrollView(this)
        gulir.addView(dasar)
        val dlg = AlertDialog.Builder(this).setTitle(if (lama == null) "Kebiasaan baru" else "Ubah kebiasaan").setView(gulir)
            .setPositiveButton("Simpan", null).setNegativeButton("Batal", null)
        if (lama != null) dlg.setNeutralButton("Arsipkan") { _, _ ->
            AlertDialog.Builder(this).setMessage("Arsipkan \"" + lama.nama + "\"? Riwayat tetap tersimpan, tetapi kebiasaan tidak ditagih lagi.")
                .setPositiveButton("Arsipkan") { _, _ -> db.arsipkan(lama.id, LocalDate.now()); bangun() }.setNegativeButton("Batal", null).show()
        }
        val d = dlg.create()
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val n = Aturan.rapikanNama(nama.text.toString())
            if (n.isEmpty()) { nama.error = "Isi nama"; return@setOnClickListener }
            if (db.semua().any { it.berhenti == null && it.id != lama?.id && it.nama.equals(n, ignoreCase = true) }) { nama.error = "Nama sudah dipakai"; return@setOnClickListener }
            val jenis = when (grup.checkedRadioButtonId) { 2 -> Jenis.HARI; 3 -> Jenis.KUOTA; else -> Jenis.HARIAN }
            var mask = Aturan.SEMUA_HARI
            var q = lama?.kuota ?: 3
            if (jenis == Jenis.HARI) {
                mask = kotakHari.withIndex().sumOf { (i, c) -> if (c.isChecked) 1 shl i else 0 }
                if (mask == 0) { Toast.makeText(this, "Pilih minimal satu hari", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            }
            if (jenis == Jenis.KUOTA) {
                q = kuota.text.toString().toIntOrNull() ?: 0
                if (q !in 1..7) { kuota.error = "1 sampai 7"; return@setOnClickListener }
            }
            val kat = Aturan.rapikanKategori(kategori.text.toString())
            if (lama == null) db.tambah(n, kat, jenis, mask, q, jam, LocalDate.now())
            else db.ubah(Kebiasaan(lama.id, n, kat, jenis, mask, q, jam, lama.mulai, lama.berhenti))
            d.dismiss()
            bangun()
        }
    }
}
