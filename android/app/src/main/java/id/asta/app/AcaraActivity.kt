package id.asta.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Satu layar untuk melihat, menambah, mengubah, menjadwal ulang, dan menghapus acara, termasuk pengingat dan lampiran.
 * Extra "id" membuka acara yang ada; tanpa itu, extra "tanggal" (yyyy-MM-dd) menjadi tanggal acara baru.
 */
class AcaraActivity : Activity() {
    private val zona: ZoneId = ZoneId.systemDefault()
    private val lokal = Locale("id", "ID")
    private val fTanggal = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", lokal)
    private val fJam = DateTimeFormatter.ofPattern("HH:mm", lokal)

    private var idAcara: String? = null
    private var asli: Acara? = null

    private lateinit var eJudul: EditText
    private lateinit var eLokasi: EditText
    private lateinit var eCatatan: EditText
    private lateinit var swSeharian: Switch
    private lateinit var tMulai: TextView
    private lateinit var tSelesai: TextView
    private lateinit var tIngat: TextView
    private lateinit var kolomWaktuMulai: LinearLayout
    private lateinit var kolomWaktuSelesai: LinearLayout
    private lateinit var kolomLampiran: LinearLayout

    private var mulai: LocalDateTime = LocalDateTime.now()
    private var selesai: LocalDateTime = LocalDateTime.now().plusHours(1)
    private var seharian = false
    private var ingat: List<Int> = listOf(10)
    private val lampiran = ArrayList<LampiranAcara>()

    companion object {
        private const val KODE_BERKAS = 31
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        idAcara = intent.getStringExtra("id")
        val a = idAcara?.let { GudangAcara.cari(this, it) }
        if (idAcara != null && a == null) {
            Toast.makeText(this, "Acara tidak ditemukan. Mungkin sudah dihapus di HP lain.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        asli = a
        if (a != null) {
            mulai = Kisi.waktuLokal(a.mulai, zona)
            seharian = a.seharian
            // Acara seharian disimpan sampai awal hari setelahnya; di formulir tanggal selesai adalah hari terakhir.
            selesai = if (a.seharian) Kisi.waktuLokal(a.selesai, zona).minusDays(1) else Kisi.waktuLokal(a.selesai, zona)
            if (selesai.isBefore(mulai)) selesai = mulai
            ingat = a.ingatMenit
            lampiran.addAll(a.lampiran)
        } else {
            val tgl = Kisi.bacaTanggal(intent.getStringExtra("tanggal") ?: "") ?: LocalDate.now()
            val jam = if (tgl == LocalDate.now()) minOf(LocalTime.now().hour + 1, 23) else 9
            mulai = tgl.atTime(jam, 0)
            selesai = mulai.plusHours(1)
        }
        bangun(a)
        segarkan()
    }

    private fun isian(isi: LinearLayout, label: String, petunjuk: String, banyak: Boolean, awal: String): EditText {
        isi.addView(buatTeks(label, 13f, Warna.REDUP), paramLebar(12))
        val e = EditText(this)
        e.hint = petunjuk
        e.setTextColor(Warna.TEKS)
        e.setHintTextColor(Warna.REDUP)
        if (banyak) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            e.minLines = 2
            e.gravity = Gravity.TOP
        } else {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            e.setSingleLine(true)
        }
        e.setText(awal)
        isi.addView(e)
        return e
    }

    private fun bangun(a: Acara?) {
        val gulir = ScrollView(this)
        gulir.setBackgroundColor(Warna.LATAR)
        val isi = LinearLayout(this)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(dp(16), dp(24), dp(16), dp(40))
        gulir.addView(isi)
        setContentView(gulir)

        isi.addView(buatTeks(if (a == null) "Acara baru" else "Acara", 22f, Warna.CYAN, true))
        eJudul = isian(isi, "Judul", "Misalnya: Rapat tim", false, a?.judul ?: "")

        swSeharian = Switch(this)
        swSeharian.text = "Seharian"
        swSeharian.setTextColor(Warna.TEKS)
        swSeharian.isChecked = seharian
        swSeharian.setOnCheckedChangeListener { _, nyala ->
            seharian = nyala
            if (nyala) {
                mulai = mulai.toLocalDate().atStartOfDay()
                selesai = selesai.toLocalDate().atStartOfDay()
            } else {
                if (mulai.toLocalTime() == LocalTime.MIDNIGHT) mulai = mulai.toLocalDate().atTime(9, 0)
                selesai = if (selesai.toLocalDate() == mulai.toLocalDate() || !selesai.isAfter(mulai)) mulai.plusHours(1) else selesai.toLocalDate().atTime(mulai.toLocalTime().plusHours(1))
            }
            segarkan()
        }
        isi.addView(swSeharian, paramLebar(12))

        isi.addView(buatTeks("Mulai", 13f, Warna.REDUP), paramLebar(8))
        val barisMulai = LinearLayout(this)
        tMulai = buatTombolWaktu { pilihTanggal(mulai.toLocalDate()) { t -> ubahMulai(t.atTime(mulai.toLocalTime())) } }
        kolomWaktuMulai = LinearLayout(this)
        kolomWaktuMulai.addView(buatTombol("Jam") { pilihJam(mulai.toLocalTime()) { j -> ubahMulai(mulai.toLocalDate().atTime(j)) } }.also { jamMulai = it })
        barisMulai.addView(tMulai, LinearLayout.LayoutParams(0, -2, 1f))
        barisMulai.addView(kolomWaktuMulai)
        isi.addView(barisMulai, paramLebar(4))

        isi.addView(buatTeks("Selesai", 13f, Warna.REDUP), paramLebar(8))
        val barisSelesai = LinearLayout(this)
        tSelesai = buatTombolWaktu { pilihTanggal(selesai.toLocalDate()) { t -> selesai = t.atTime(selesai.toLocalTime()); segarkan() } }
        kolomWaktuSelesai = LinearLayout(this)
        kolomWaktuSelesai.addView(buatTombol("Jam") { pilihJam(selesai.toLocalTime()) { j -> selesai = selesai.toLocalDate().atTime(j); segarkan() } }.also { jamSelesai = it })
        barisSelesai.addView(tSelesai, LinearLayout.LayoutParams(0, -2, 1f))
        barisSelesai.addView(kolomWaktuSelesai)
        isi.addView(barisSelesai, paramLebar(4))

        eLokasi = isian(isi, "Lokasi (boleh kosong)", "Misalnya: Ruang 2", false, a?.lokasi ?: "")
        eCatatan = isian(isi, "Keterangan (boleh kosong)", "Catatan singkat tentang acara ini", true, a?.catatan ?: "")

        isi.addView(buatTeks("Pengingat", 13f, Warna.REDUP), paramLebar(12))
        tIngat = buatTeks("", 14f, Warna.TEKS)
        isi.addView(tIngat)
        isi.addView(buatTombol("Atur pengingat") { dialogIngat() }, paramLebar(4))
        isi.addView(buatTeks("Pengingat berbunyi seperti alarm Asta dan bisa ditunda 10 menit. Setiap HP yang tersinkron memasang pengingatnya sendiri.", 11f, Warna.REDUP), paramLebar(4))

        isi.addView(buatTeks("Lampiran", 16f, Warna.CYAN, true), paramLebar(20))
        kolomLampiran = LinearLayout(this)
        kolomLampiran.orientation = LinearLayout.VERTICAL
        isi.addView(kolomLampiran, paramLebar(4))
        val tombolLampiran = LinearLayout(this)
        tombolLampiran.addView(buatTombol("+ Catatan") { dialogCatatan(-1) }, paramBagi())
        tombolLampiran.addView(buatTombol("+ Dokumen") { pilihBerkas() }, paramBagi(0))
        isi.addView(tombolLampiran, paramLebar(8))
        isi.addView(
            buatTeks(
                "Dokumen maksimal 5 MB. Yang lebih dari 512 KB hanya tersimpan di HP ini dan tidak ikut sinkron.",
                11f, Warna.REDUP,
            ),
            paramLebar(4),
        )

        isi.addView(buatTombol("Simpan", true) { simpan(false) }, paramLebar(24))
        if (a != null) {
            isi.addView(buatTombol("Jadwal ulang") { jadwalUlang() }, paramLebar())
            isi.addView(buatTombol("Hapus acara") { konfirmasiHapus() }, paramLebar())
        }
        isi.addView(buatTombol("Batal") { finish() }, paramLebar())
    }

    private var jamMulai: android.widget.Button? = null
    private var jamSelesai: android.widget.Button? = null

    /** Tombol lebar untuk tanggal; isinya diisi oleh [segarkan]. */
    private fun buatTombolWaktu(aksi: () -> Unit): TextView = buatTombol("", false, aksi)

    private fun segarkan() {
        tMulai.text = mulai.format(fTanggal)
        tSelesai.text = selesai.format(fTanggal)
        jamMulai?.text = mulai.format(fJam)
        jamSelesai?.text = selesai.format(fJam)
        kolomWaktuMulai.visibility = if (seharian) android.view.View.GONE else android.view.View.VISIBLE
        kolomWaktuSelesai.visibility = if (seharian) android.view.View.GONE else android.view.View.VISIBLE
        tIngat.text = if (ingat.isEmpty()) "Tanpa pengingat" else ingat.joinToString("\n") { Kisi.labelIngat(it) }
        segarkanLampiran()
    }

    // ---------- waktu ----------

    private fun pilihTanggal(awal: LocalDate, ok: (LocalDate) -> Unit) {
        DatePickerDialog(this, { _, y, m, d -> ok(LocalDate.of(y, m + 1, d)) }, awal.year, awal.monthValue - 1, awal.dayOfMonth).show()
    }

    private fun pilihJam(awal: LocalTime, ok: (LocalTime) -> Unit) {
        TimePickerDialog(this, { _, h, m -> ok(LocalTime.of(h, m)) }, awal.hour, awal.minute, true).show()
    }

    /** Memindahkan waktu mulai dengan menjaga lama acara, jadi selesai ikut bergeser. */
    private fun ubahMulai(baru: LocalDateTime) {
        val lama = Duration.between(mulai, selesai)
        mulai = baru
        selesai = baru.plus(if (lama.isNegative) Duration.ofHours(1) else lama)
        segarkan()
    }

    // ---------- pengingat ----------

    private fun dialogIngat() {
        val pilihan = Kisi.PILIHAN_INGAT
        val label = Array(pilihan.size) { Kisi.labelIngat(pilihan[it]) }
        val dicentang = BooleanArray(pilihan.size) { pilihan[it] in ingat }
        AlertDialog.Builder(this)
            .setTitle("Ingatkan saya")
            .setMultiChoiceItems(label, dicentang) { _, i, nyala -> dicentang[i] = nyala }
            .setPositiveButton("Simpan") { _, _ ->
                ingat = pilihan.filterIndexed { i, _ -> dicentang[i] }
                segarkan()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- lampiran ----------

    private fun segarkanLampiran() {
        kolomLampiran.removeAllViews()
        if (lampiran.isEmpty()) {
            kolomLampiran.addView(buatTeks("Belum ada lampiran.", 13f, Warna.REDUP))
            return
        }
        for ((i, l) in lampiran.withIndex()) {
            val baris = LinearLayout(this)
            baris.gravity = Gravity.CENTER_VERTICAL
            baris.background = kotak(Warna.PERMUKAAN, 12, Warna.GARIS)
            baris.setPadding(dp(14), dp(8), dp(8), dp(8))

            val teks = LinearLayout(this)
            teks.orientation = LinearLayout.VERTICAL
            teks.addView(buatTeks((if (l.catatan) "Catatan: " else "") + l.judul, 14f, Warna.TEKS, true))
            val ket = if (l.catatan) {
                l.teks.replace('\n', ' ').take(60)
            } else if (!GudangAcara.adaBerkas(this, l)) {
                "Belum tersedia di HP ini (tidak ikut sinkron karena besar)"
            } else {
                GudangAcara.ukuranTeks(l.ukuran) + (if (l.ukuran > GudangAcara.BATAS_SINKRON) ", hanya di HP ini" else "")
            }
            if (ket.isNotBlank()) teks.addView(buatTeks(ket, 12f, Warna.REDUP))
            baris.addView(teks, LinearLayout.LayoutParams(0, -2, 1f))

            val hapus = buatTeks("Hapus", 13f, Warna.AMBER, true)
            hapus.setPadding(dp(12), dp(10), dp(12), dp(10))
            hapus.setOnClickListener {
                lampiran.removeAt(i)
                segarkanLampiran()
            }
            baris.addView(hapus)
            baris.setOnClickListener { if (l.catatan) dialogCatatan(i) else bukaBerkas(l) }
            kolomLampiran.addView(baris, paramLebar(6))
        }
    }

    /** [indeks] -1 untuk catatan baru. */
    private fun dialogCatatan(indeks: Int) {
        val lama = if (indeks >= 0) lampiran[indeks] else null
        val kolom = LinearLayout(this)
        kolom.orientation = LinearLayout.VERTICAL
        kolom.setPadding(dp(20), dp(8), dp(20), 0)
        val eJ = EditText(this)
        eJ.hint = "Judul catatan"
        eJ.setSingleLine(true)
        eJ.setText(lama?.judul ?: "")
        val eT = EditText(this)
        eT.hint = "Isi catatan"
        eT.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        eT.minLines = 4
        eT.gravity = Gravity.TOP
        eT.setText(lama?.teks ?: "")
        kolom.addView(eJ)
        kolom.addView(eT)
        AlertDialog.Builder(this)
            .setTitle(if (lama == null) "Catatan baru" else "Ubah catatan")
            .setView(kolom)
            .setPositiveButton("Simpan") { _, _ ->
                val teks = eT.text.toString()
                if (teks.isBlank() && eJ.text.isBlank()) return@setPositiveButton
                val baru = GudangAcara.lampiranCatatan(eJ.text.toString(), teks)
                // Id lampiran yang diubah dipertahankan supaya sinkron tidak menganggapnya lampiran baru.
                val tetap = if (lama != null) LampiranAcara(lama.id, baru.jenis, baru.judul, baru.teks) else baru
                if (indeks >= 0) lampiran[indeks] = tetap else lampiran.add(tetap)
                segarkanLampiran()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun pilihBerkas() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        try {
            startActivityForResult(i, KODE_BERKAS)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Tidak ada aplikasi pemilih berkas di ponsel ini.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != KODE_BERKAS || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val app = applicationContext
        Toast.makeText(this, "Menyalin dokumen...", Toast.LENGTH_SHORT).show()
        Thread {
            val h = GudangAcara.salinBerkas(app, uri)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val l = h.lampiran
                if (l == null) {
                    Toast.makeText(this, h.pesan, Toast.LENGTH_LONG).show()
                } else {
                    lampiran.add(l)
                    segarkanLampiran()
                }
            }
        }.start()
    }

    private fun bukaBerkas(l: LampiranAcara) {
        val i = GudangAcara.intentBuka(this, l)
        if (i == null) {
            Toast.makeText(this, "Dokumen ini belum ada di HP ini.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            startActivity(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Tidak ada aplikasi yang bisa membuka dokumen ini.", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- simpan, jadwal ulang, hapus ----------

    private fun simpan(paksa: Boolean) {
        val judul = eJudul.text.toString().trim()
        if (judul.isEmpty()) {
            eJudul.error = "Isi judul acara"
            return
        }
        val mulaiMs: Long
        val selesaiMs: Long
        if (seharian) {
            val hariMulai = mulai.toLocalDate()
            val hariAkhir = selesai.toLocalDate()
            if (hariAkhir.isBefore(hariMulai)) {
                Toast.makeText(this, "Tanggal selesai tidak boleh sebelum tanggal mulai.", Toast.LENGTH_LONG).show()
                return
            }
            mulaiMs = Kisi.awalHari(hariMulai, zona)
            selesaiMs = Kisi.awalHari(hariAkhir.plusDays(1), zona)
        } else {
            mulaiMs = Kisi.ms(mulai, zona)
            selesaiMs = Kisi.ms(selesai, zona)
            if (selesaiMs <= mulaiMs) {
                Toast.makeText(this, "Waktu selesai harus setelah waktu mulai.", Toast.LENGTH_LONG).show()
                return
            }
        }
        val idIni = idAcara
        if (!paksa && !seharian) {
            val bentrok = AcaraAturan.bentrok(GudangAcara.semua(this), mulaiMs, selesaiMs, idIni)
            if (bentrok.isNotEmpty()) {
                val daftar = bentrok.take(3).joinToString("\n") { Kisi.jam(it.mulai, zona) + " " + it.judul }
                AlertDialog.Builder(this)
                    .setTitle("Waktunya bentrok")
                    .setMessage("Bersamaan dengan:\n$daftar")
                    .setPositiveButton("Tetap simpan") { _, _ -> simpan(true) }
                    .setNegativeButton("Ubah waktu", null)
                    .show()
                return
            }
        }
        val lokasi = eLokasi.text.toString()
        val catatan = eCatatan.text.toString()
        val daftarLampiran = ArrayList(lampiran)
        if (idIni == null) {
            GudangAcara.baru(this, judul, mulaiMs, selesaiMs, seharian, lokasi, catatan, ingat, daftarLampiran)
        } else {
            val hasil = GudangAcara.ubah(this, idIni) {
                it.salin(
                    judul = judul, mulai = mulaiMs, selesai = selesaiMs, seharian = seharian, lokasi = lokasi,
                    catatan = catatan, ingatMenit = ingat, lampiran = daftarLampiran,
                )
            }
            if (hasil == null) {
                Toast.makeText(this, "Acara sudah dihapus di HP lain, jadi perubahan tidak disimpan.", Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }
        Toast.makeText(this, "Acara disimpan.", Toast.LENGTH_SHORT).show()
        finish()
    }

    /** Mengubah waktu acara tanpa membuat dari awal: lama acara, lokasi, pengingat, dan lampiran tetap. */
    private fun jadwalUlang() {
        val opsi = ArrayList<Pair<String, () -> Unit>>()
        if (!seharian) opsi.add("Tunda 1 jam" to { ubahMulai(mulai.plusHours(1)); simpan(false) })
        opsi.add("Besok, jam yang sama" to { ubahMulai(mulai.plusDays(1)); simpan(false) })
        opsi.add("Minggu depan, hari yang sama" to { ubahMulai(mulai.plusWeeks(1)); simpan(false) })
        opsi.add("Pilih tanggal dan jam..." to {
            pilihTanggal(mulai.toLocalDate()) { t ->
                if (seharian) {
                    ubahMulai(t.atStartOfDay())
                    simpan(false)
                } else {
                    pilihJam(mulai.toLocalTime()) { j ->
                        ubahMulai(t.atTime(j))
                        simpan(false)
                    }
                }
            }
        })
        AlertDialog.Builder(this)
            .setTitle("Jadwal ulang")
            .setItems(Array(opsi.size) { opsi[it].first }) { _, i -> opsi[i].second() }
            .show()
    }

    private fun konfirmasiHapus() {
        val idIni = idAcara ?: return
        AlertDialog.Builder(this)
            .setMessage("Hapus acara \"" + (asli?.judul ?: "") + "\"? Acara juga hilang di HP lain yang tersinkron.")
            .setPositiveButton("Hapus") { _, _ ->
                GudangAcara.hapus(this, idIni)
                Toast.makeText(this, "Acara dihapus.", Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}
