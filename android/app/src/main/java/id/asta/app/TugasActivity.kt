package id.asta.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate

/** Daftar tugas: centang selesai, kategori, catatan bahan, prioritas otomatis dari tenggat, dan perkiraan waktu pengerjaan. */
class TugasActivity : Activity() {
    private lateinit var daftar: LinearLayout
    private lateinit var barisKategori: LinearLayout
    private lateinit var ringkas: TextView
    private lateinit var tombolMentor: android.widget.Button
    private var saring: String? = null
    private var generasi = 0
    private var semua: List<Tugas> = emptyList()

    private fun warnaPrioritas(p: Prioritas): Int = when (p) {
        Prioritas.LEWAT -> Color.parseColor("#FF6B6B")
        Prioritas.MENDESAK -> Warna.AMBER
        Prioritas.TINGGI -> Warna.UNGU
        Prioritas.SEDANG -> Warna.CYAN
        Prioritas.RENDAH -> Warna.GARIS
        Prioritas.TANPA -> Warna.GARIS
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val gulir = ScrollView(this)
        gulir.setBackgroundColor(Warna.LATAR)
        val isi = LinearLayout(this)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(dp(16), dp(24), dp(16), dp(32))
        gulir.addView(isi)
        setContentView(gulir)

        val atas = LinearLayout(this)
        atas.gravity = Gravity.CENTER_VERTICAL
        atas.addView(buatTeks("Tugas", 22f, Warna.CYAN, true), LinearLayout.LayoutParams(0, -2, 1f))
        atas.addView(buatTombol("+ Tugas", true) { bukaForm(null) })
        isi.addView(atas)
        val alat = LinearLayout(this)
        alat.addView(buatTombol("Statistik") { startActivity(android.content.Intent(this, StatistikActivity::class.java)) }, paramBagi(8))
        tombolMentor = buatTombol("") { gantiMentor() }
        alat.addView(tombolMentor, paramBagi(0))
        isi.addView(alat, paramLebar(8))
        segarkanMentor()
        ringkas = buatTeks("", 12f, Warna.REDUP)
        isi.addView(ringkas)
        isi.addView(buatTeks("Prioritas diatur otomatis dari tenggat. Pengingat: sehari setelah tugas diberikan, sehari sebelum tenggat, dan sehari sebelum hari membawa bahan.", 11f, Warna.REDUP))

        barisKategori = LinearLayout(this)
        barisKategori.orientation = LinearLayout.VERTICAL
        isi.addView(barisKategori, paramLebar(8))

        daftar = LinearLayout(this)
        daftar.orientation = LinearLayout.VERTICAL
        isi.addView(daftar, paramLebar(8))
    }

    override fun onResume() {
        super.onResume()
        muat()
        val app = applicationContext
        Thread { PengingatTugas.selaraskan(app) }.start()
    }

    private fun segarkanMentor() {
        tombolMentor.text = "Mentor: " + MentorAturan.labelInterval(Mentor.interval(this))
    }

    /** Memutar pilihan mentor: tiap 1 jam, tiap 2 jam, mati. */
    private fun gantiMentor() {
        val baru = when (Mentor.interval(this)) { 1 -> 2; 2 -> 0; else -> 1 }
        val app = applicationContext
        Thread { Mentor.simpanInterval(app, baru) }.start()
        Setelan.simpanTeks(this, "mentor_jam", if (baru == 0) "mati" else baru.toString())
        segarkanMentor()
        Toast.makeText(
            this,
            when (baru) {
                0 -> "Mentor dimatikan."
                2 -> "Mentor mengingatkan tiap 2 jam saat tenggat tugas tinggal hari ini."
                else -> "Mentor mengingatkan tiap 1 jam saat tenggat tugas tinggal hari ini."
            },
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun muat() {
        val g = ++generasi
        val app = applicationContext
        Thread {
            val data = try { GudangTugas.semua(app) } catch (e: Exception) { emptyList() }
            runOnUiThread { if (g == generasi && !isFinishing) { semua = data; tampil() } }
        }.start()
    }

    private fun tampil() {
        val hariIni = LocalDate.now()
        val kategori = semua.map { it.kategori }.filter { it.isNotBlank() }.distinct().sorted()
        if (saring != null && saring !in kategori) saring = null
        val belum = semua.count { !it.selesai }
        val telat = semua.count { !it.selesai && TugasAturan.prioritas(it, hariIni) == Prioritas.LEWAT }
        ringkas.text = "$belum belum selesai" + (if (telat > 0) ", $telat terlambat" else "") + ", " + semua.count { it.selesai } + " selesai"

        barisKategori.removeAllViews()
        if (kategori.isNotEmpty()) {
            var baris = LinearLayout(this)
            barisKategori.addView(baris)
            val pilihan = listOf<String?>(null) + kategori
            for ((n, k) in pilihan.withIndex()) {
                if (n > 0 && n % 3 == 0) {
                    baris = LinearLayout(this)
                    barisKategori.addView(baris, paramLebar(4))
                }
                val aktif = saring == k
                baris.addView(buatTombol((k ?: "Semua") + if (aktif) " ✓" else "", aktif) { saring = k; tampil() }, paramBagi(4))
            }
        }

        daftar.removeAllViews()
        val tampilkan = TugasAturan.urutkan(if (saring == null) semua else semua.filter { it.kategori == saring }, hariIni)
        if (tampilkan.isEmpty()) {
            daftar.addView(buatTeks("Belum ada tugas. Tambah dengan tombol di atas, atau minta Asta: \"catat tugas matematika bab 4, tenggat besok\".", 14f, Warna.REDUP))
            return
        }
        var judulTerakhir = ""
        for (t in tampilkan) {
            val p = TugasAturan.prioritas(t, hariIni)
            val judul = if (t.selesai) "Selesai" else p.label
            if (judul != judulTerakhir) {
                judulTerakhir = judul
                daftar.addView(buatTeks(judul, 13f, if (t.selesai) Warna.REDUP else warnaPrioritas(p), true), paramLebar(12))
            }
            daftar.addView(kartu(t, p, hariIni), paramLebar(6))
        }
        if (semua.any { it.selesai }) {
            daftar.addView(buatTombol("Bersihkan yang selesai") { konfirmasiBersih() }, paramLebar(16))
        }
    }

    private fun kartu(t: Tugas, p: Prioritas, hariIni: LocalDate): LinearLayout {
        val k = LinearLayout(this)
        k.orientation = LinearLayout.HORIZONTAL
        k.gravity = Gravity.CENTER_VERTICAL
        k.background = kotak(Warna.PERMUKAAN, 12, if (t.selesai) Warna.GARIS else warnaPrioritas(p))
        k.setPadding(dp(8), dp(8), dp(12), dp(8))

        val cb = CheckBox(this)
        cb.isChecked = t.selesai
        cb.setOnClickListener {
            val app = applicationContext
            val centang = cb.isChecked
            Thread {
                val baru = GudangTugas.setSelesai(app, t.id, centang)
                if (baru != null) Alat.catatUrung("tugas \"" + t.judul.take(30) + "\"") { GudangTugas.setSelesai(app, t.id, !centang) }
                runOnUiThread { muat() }
            }.start()
        }
        k.addView(cb)

        val kanan = LinearLayout(this)
        kanan.orientation = LinearLayout.VERTICAL
        val judul = buatTeks(t.judul, 15f, if (t.selesai) Warna.REDUP else Warna.TEKS, true)
        if (t.selesai) judul.paintFlags = judul.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        kanan.addView(judul)
        val rincian = ArrayList<String>()
        if (t.kategori.isNotBlank()) rincian.add(t.kategori)
        if (!t.selesai) {
            t.tenggat?.let { rincian.add("tenggat " + TugasAturan.tanggalPendek(it) + " (" + TugasAturan.tenggatRelatif(it, hariIni) + ")") }
            if (t.estimasiMenit > 0) rincian.add("perkiraan " + TugasAturan.formatEstimasi(t.estimasiMenit))
        }
        if (rincian.isNotEmpty()) kanan.addView(buatTeks(rincian.joinToString(" - "), 12f, Warna.REDUP))
        if (!t.selesai && t.hariBawa != null && !t.hariBawa.isBefore(hariIni)) {
            kanan.addView(buatTeks("Bawa: " + (if (t.bahan.isBlank()) "perlengkapan" else t.bahan.replace('\n', ' ')) + " (" + TugasAturan.tanggalPendek(t.hariBawa) + ")", 12f, Warna.AMBER))
        }
        if (t.catatan.isNotBlank()) kanan.addView(buatTeks(t.catatan.replace('\n', ' '), 12f, Warna.REDUP))
        k.addView(kanan, LinearLayout.LayoutParams(0, -2, 1f))
        k.setOnClickListener { bukaForm(t) }
        return k
    }

    private fun isianForm(kolom: LinearLayout, label: String, awal: String, banyak: Boolean): EditText {
        kolom.addView(buatTeks(label, 12f, Warna.REDUP), paramLebar(8))
        val e = EditText(this)
        e.setText(awal)
        e.setTextColor(Warna.TEKS)
        if (banyak) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            e.minLines = 2
            e.gravity = Gravity.TOP
        } else {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            e.setSingleLine(true)
        }
        kolom.addView(e)
        return e
    }

    /** Baris tombol tanggal dengan tombol hapus tanggal (bila boleh kosong). Mengembalikan fungsi pembaca nilai sekarang. */
    private fun pilihTanggal(kolom: LinearLayout, label: String, awal: LocalDate?, bolehKosong: Boolean): () -> LocalDate? {
        var nilai = awal
        kolom.addView(buatTeks(label, 12f, Warna.REDUP), paramLebar(8))
        val baris = LinearLayout(this)
        baris.gravity = Gravity.CENTER_VERTICAL
        val tombol = buatTombol("") { }
        fun segarkan() { tombol.text = nilai?.let { TugasAturan.tanggalPendek(it) + " " + it.year } ?: "Belum diatur" }
        segarkan()
        tombol.setOnClickListener {
            val a = nilai ?: LocalDate.now()
            DatePickerDialog(this, { _, y, m, d -> nilai = LocalDate.of(y, m + 1, d); segarkan() }, a.year, a.monthValue - 1, a.dayOfMonth).show()
        }
        baris.addView(tombol, LinearLayout.LayoutParams(0, -2, 1f))
        if (bolehKosong) baris.addView(buatTombol("Hapus") { nilai = null; segarkan() })
        kolom.addView(baris)
        return { nilai }
    }

    private fun bukaForm(lama: Tugas?) {
        val gulirForm = ScrollView(this)
        val kolom = LinearLayout(this)
        kolom.orientation = LinearLayout.VERTICAL
        kolom.setPadding(dp(20), dp(8), dp(20), dp(8))
        gulirForm.addView(kolom)
        val eJudul = isianForm(kolom, "Tugas", lama?.judul ?: "", false)
        val ada = semua.map { it.kategori }.filter { it.isNotBlank() }.distinct().sorted()
        val eKat = isianForm(kolom, "Kategori atau mata pelajaran" + if (ada.isEmpty()) "" else " (" + ada.take(6).joinToString(", ") + ")", lama?.kategori ?: (saring ?: ""), false)
        val tenggat = pilihTanggal(kolom, "Tenggat pengumpulan", lama?.tenggat, true)
        val diberi = pilihTanggal(kolom, "Tugas diberikan pada", lama?.diberi ?: LocalDate.now(), false)
        val eEst = isianForm(kolom, "Perkiraan waktu pengerjaan (misalnya 90, 2 jam, 1,5 jam)", if (lama == null || lama.estimasiMenit == 0) "" else TugasAturan.formatEstimasi(lama.estimasiMenit), false)
        val eBahan = isianForm(kolom, "Alat atau bahan yang perlu dibawa", lama?.bahan ?: "", true)
        val bawa = pilihTanggal(kolom, "Dibawa pada hari", lama?.hariBawa, true)
        val eCatatan = isianForm(kolom, "Catatan", lama?.catatan ?: "", true)

        val app = applicationContext
        val b = AlertDialog.Builder(this)
            .setTitle(if (lama == null) "Tugas baru" else "Ubah tugas #" + lama.id)
            .setView(gulirForm)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
        if (lama != null) b.setNeutralButton("Hapus") { _, _ ->
            Thread {
                val hapus = GudangTugas.hapus(app, lama.id)
                if (hapus != null) Alat.catatUrung("hapus tugas \"" + hapus.judul.take(30) + "\"") { GudangTugas.pulihkan(app, hapus) }
                runOnUiThread { muat() }
            }.start()
        }
        val dialog = b.create()
        dialog.show()
        // Simpan tidak menutup dialog bila isinya belum valid.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val judul = eJudul.text.toString().trim()
            val est = TugasAturan.bacaEstimasi(eEst.text.toString())
            val tgl = tenggat()
            val dibagi = diberi() ?: LocalDate.now()
            val hariBawa = bawa()
            when {
                judul.isEmpty() -> Toast.makeText(this, "Isi nama tugas dulu.", Toast.LENGTH_SHORT).show()
                est == null -> Toast.makeText(this, "Perkiraan waktu tidak dimengerti. Contoh: 90, 2 jam, 1,5 jam.", Toast.LENGTH_LONG).show()
                tgl != null && tgl.isBefore(dibagi) -> Toast.makeText(this, "Tenggat tidak boleh sebelum tanggal tugas diberikan.", Toast.LENGTH_LONG).show()
                else -> {
                    val kat = eKat.text.toString()
                    val bahan = eBahan.text.toString()
                    val catatan = eCatatan.text.toString()
                    dialog.dismiss()
                    Thread {
                        if (lama == null) {
                            val baru = GudangTugas.tambah(app, judul, kat, catatan, bahan, hariBawa, dibagi, tgl, est)
                            Alat.catatUrung("tugas \"" + baru.judul.take(30) + "\"") { GudangTugas.hapus(app, baru.id) }
                        } else {
                            GudangTugas.ubah(app, lama.id) {
                                it.salin(
                                    judul = TugasAturan.rapikan(judul, TugasAturan.MAKS_JUDUL), kategori = TugasAturan.rapikanKategori(kat),
                                    catatan = TugasAturan.rapikan(catatan, TugasAturan.MAKS_CATATAN), bahan = TugasAturan.rapikan(bahan, TugasAturan.MAKS_CATATAN),
                                    hariBawa = hariBawa, diberi = dibagi, tenggat = tgl, estimasiMenit = est,
                                )
                            }
                        }
                        runOnUiThread { muat() }
                    }.start()
                }
            }
        }
    }

    private fun konfirmasiBersih() {
        val app = applicationContext
        val n = semua.count { it.selesai }
        AlertDialog.Builder(this).setTitle("Hapus $n tugas selesai?")
            .setPositiveButton("Hapus") { _, _ ->
                Thread {
                    for (t in GudangTugas.semua(app).filter { it.selesai }) GudangTugas.hapus(app, t.id)
                    runOnUiThread { muat() }
                }.start()
            }
            .setNegativeButton("Batal", null).show()
    }
}
