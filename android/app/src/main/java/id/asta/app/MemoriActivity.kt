package id.asta.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.YearMonth
import java.time.ZoneId

/** Layar Memori: melihat, menyaring menurut kategori, menambah, mengubah, menghapus, dan mengekspor memori jangka panjang. */
class MemoriActivity : Activity() {
    private lateinit var daftar: LinearLayout
    private lateinit var barisKategori: LinearLayout
    private lateinit var ringkas: TextView
    private val zona: ZoneId = ZoneId.systemDefault()
    private var saring: String? = null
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

        isi.addView(buatTeks("Memori Asta", 22f, Warna.CYAN, true))
        ringkas = buatTeks("", 12f, Warna.REDUP)
        isi.addView(ringkas)
        isi.addView(buatTeks("Disimpan hanya di HP ini dan tidak ikut sinkronisasi. Arsip bulanan otomatis ada di Unduhan/Asta Memori.", 11f, Warna.REDUP))

        val aksi = LinearLayout(this)
        aksi.orientation = LinearLayout.HORIZONTAL
        aksi.addView(buatTombol("+ Memori", true) { bukaForm(null) }, paramBagi())
        aksi.addView(buatTombol("Ekspor bulan ini") { ekspor(YearMonth.now()) }, paramBagi())
        aksi.addView(buatTombol("Ekspor semua") { eksporSemua() }, paramBagi(0))
        isi.addView(aksi, paramLebar(12))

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
        Thread { try { Memori.arsipkanBulanLalu(app) } catch (e: Exception) { } }.start()
    }

    private fun muat() {
        val g = ++generasi
        val app = applicationContext
        Thread {
            val semua = try { Memori.semua(app) } catch (e: Exception) { emptyList() }
            runOnUiThread { if (g == generasi && !isFinishing) tampil(semua) }
        }.start()
    }

    private fun tampil(semua: List<Ingatan>) {
        val kategori = semua.map { it.kategori }.distinct().sorted()
        if (saring != null && saring !in kategori) saring = null
        ringkas.text = semua.size.toString() + " memori" + if (kategori.isEmpty()) "" else " dalam " + kategori.size + " kategori"

        barisKategori.removeAllViews()
        if (kategori.isNotEmpty()) {
            var baris = LinearLayout(this)
            baris.orientation = LinearLayout.HORIZONTAL
            barisKategori.addView(baris)
            val pilihan = listOf<String?>(null) + kategori
            for ((n, k) in pilihan.withIndex()) {
                if (n > 0 && n % 3 == 0) {
                    baris = LinearLayout(this)
                    baris.orientation = LinearLayout.HORIZONTAL
                    barisKategori.addView(baris, paramLebar(4))
                }
                val aktif = saring == k
                val t = buatTombol((k ?: "Semua") + if (aktif) " ✓" else "", aktif) { saring = k; tampil(semua) }
                baris.addView(t, paramBagi(4))
            }
        }

        daftar.removeAllViews()
        val tampilkan = if (saring == null) semua else semua.filter { it.kategori == saring }
        if (tampilkan.isEmpty()) {
            daftar.addView(buatTeks("Belum ada memori. Minta Asta mengingat sesuatu, atau tambah sendiri.", 14f, Warna.REDUP))
            return
        }
        for (i in tampilkan) daftar.addView(kartu(i), paramLebar(8))
    }

    private fun kartu(i: Ingatan): LinearLayout {
        val k = LinearLayout(this)
        k.orientation = LinearLayout.VERTICAL
        k.background = kotak(Warna.PERMUKAAN, 12, Warna.GARIS)
        k.setPadding(dp(14), dp(10), dp(14), dp(10))
        k.addView(buatTeks(i.kategori + "  -  " + MemoriAturan.tanggalSingkat(i.tanggal, zona) + "  -  #" + i.id, 12f,
            if (i.kategori.equals(MemoriAturan.KATEGORI_PREFERENSI, ignoreCase = true)) Warna.AMBER else Warna.CYAN, true))
        k.addView(buatTeks(i.isi, 15f, Warna.TEKS))
        k.setOnClickListener { bukaForm(i) }
        return k
    }

    private fun teksIsian(petunjuk: String, banyak: Boolean, awal: String): EditText {
        val e = EditText(this)
        e.hint = petunjuk
        e.setTextColor(Warna.TEKS)
        e.setHintTextColor(Warna.REDUP)
        if (banyak) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            e.minLines = 3
            e.gravity = Gravity.TOP
        } else {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            e.setSingleLine(true)
        }
        e.setText(awal)
        return e
    }

    private fun bukaForm(lama: Ingatan?) {
        val kolom = LinearLayout(this)
        kolom.orientation = LinearLayout.VERTICAL
        kolom.setPadding(dp(20), dp(8), dp(20), 0)
        val eKat = teksIsian("Kategori (Preferensi, Tugas, Catatan, ...)", false, lama?.kategori ?: (saring ?: MemoriAturan.KATEGORI_BAWAAN))
        val eIsi = teksIsian("Isi memori", true, lama?.isi ?: "")
        kolom.addView(eKat)
        kolom.addView(eIsi)
        val app = applicationContext
        val b = AlertDialog.Builder(this)
            .setTitle(if (lama == null) "Memori baru" else "Ubah memori #" + lama.id)
            .setView(kolom)
            .setPositiveButton("Simpan") { _, _ ->
                val kat = eKat.text.toString()
                val teks = eIsi.text.toString()
                Thread {
                    val h = if (lama == null) Memori.simpan(app, kat, teks) else Memori.ubah(app, lama.id, kat, teks)
                    runOnUiThread {
                        Toast.makeText(this, h.pesan, Toast.LENGTH_SHORT).show()
                        muat()
                    }
                }.start()
            }
            .setNegativeButton("Batal", null)
        if (lama != null) b.setNeutralButton("Hapus") { _, _ -> konfirmasiHapus(lama) }
        b.show()
    }

    private fun konfirmasiHapus(i: Ingatan) {
        val app = applicationContext
        AlertDialog.Builder(this)
            .setTitle("Hapus memori?")
            .setMessage(i.isi)
            .setPositiveButton("Hapus") { _, _ ->
                Thread {
                    Memori.hapus(app, i.id)
                    runOnUiThread { muat() }
                }.start()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun ekspor(b: YearMonth) {
        val app = applicationContext
        Thread {
            val h = Memori.eksporBulan(app, b)
            runOnUiThread { Toast.makeText(this, if (h.ok) h.nama + ". " + h.pesan else h.pesan, Toast.LENGTH_LONG).show() }
        }.start()
    }

    private fun eksporSemua() {
        val app = applicationContext
        Thread {
            val h = Memori.eksporSemua(app)
            runOnUiThread { Toast.makeText(this, if (h.ok) h.nama + ". " + h.pesan else h.pesan, Toast.LENGTH_LONG).show() }
        }.start()
    }
}
