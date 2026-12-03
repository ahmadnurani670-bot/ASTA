package id.asta.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Grup AI: ruang obrolan dengan beberapa model sesuai bidangnya. Ketuk nama anggota untuk menyebutnya, atau tulis @Nama atau @semua. */
class GrupActivity : Activity() {
    private lateinit var gulir: ScrollView
    private lateinit var daftarPesan: LinearLayout
    private lateinit var barisAnggota: LinearLayout
    private lateinit var status: TextView
    private lateinit var isian: EditText
    private var anggota: List<Anggota> = emptyList()
    private var sibuk = false
    private val jam = SimpleDateFormat("HH:mm", Locale("id", "ID"))
    private val warnaAnggota = listOf("#5CC8FF", "#8B6CFF", "#FFB347", "#5CE0A0", "#FF7A9A", "#E0E05C", "#7AA8FF", "#FF9E5C").map { Color.parseColor(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val akar = LinearLayout(this)
        akar.orientation = LinearLayout.VERTICAL
        akar.setBackgroundColor(Warna.LATAR)

        val kepala = LinearLayout(this)
        kepala.gravity = Gravity.CENTER_VERTICAL
        kepala.setPadding(dp(16), dp(20), dp(8), dp(4))
        kepala.addView(buatTeks("Grup AI", 22f, Warna.CYAN, true), LinearLayout.LayoutParams(0, -2, 1f))
        kepala.addView(buatTombol("Atur") { menuAtur() })
        akar.addView(kepala)

        val gesek = HorizontalScrollView(this)
        gesek.isHorizontalScrollBarEnabled = false
        barisAnggota = LinearLayout(this)
        barisAnggota.setPadding(dp(12), 0, dp(12), 0)
        gesek.addView(barisAnggota)
        akar.addView(gesek)

        gulir = ScrollView(this)
        daftarPesan = LinearLayout(this)
        daftarPesan.orientation = LinearLayout.VERTICAL
        daftarPesan.setPadding(dp(12), dp(8), dp(12), dp(8))
        gulir.addView(daftarPesan)
        akar.addView(gulir, LinearLayout.LayoutParams(-1, 0, 1f))

        status = buatTeks("", 12f, Warna.REDUP)
        status.setPadding(dp(16), 0, dp(16), 0)
        akar.addView(status)

        val bawah = LinearLayout(this)
        bawah.gravity = Gravity.CENTER_VERTICAL
        bawah.setPadding(dp(12), dp(4), dp(12), dp(12))
        isian = EditText(this)
        isian.hint = "Tulis pesan. @Nama untuk memanggil, @semua untuk semua"
        isian.setTextColor(Warna.TEKS)
        isian.setHintTextColor(Warna.REDUP)
        isian.textSize = 15f
        isian.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        isian.maxLines = 4
        isian.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        bawah.addView(isian, LinearLayout.LayoutParams(0, -2, 1f))
        bawah.addView(buatTombol("Kirim", true) { kirim() })
        akar.addView(bawah)
        setContentView(akar)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    override fun onResume() {
        super.onResume()
        muat()
    }

    private fun warna(a: Anggota): Int {
        val n = anggota.indexOfFirst { it.id == a.id }
        return warnaAnggota[(if (n < 0) 0 else n) % warnaAnggota.size]
    }

    private fun muat() {
        val app = applicationContext
        Thread {
            val isi = GrupAI.muat(app)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                anggota = isi.anggota
                tampilAnggota()
                daftarPesan.removeAllViews()
                if (isi.pesan.isEmpty()) {
                    daftarPesan.addView(buatTeks("Belum ada percakapan. Tanya apa saja: anggota yang bidangnya paling cocok akan menjawab. Ketuk nama anggota di atas untuk memanggilnya langsung.", 13f, Warna.REDUP))
                }
                for (p in isi.pesan) tambahGelembung(p)
                gulirBawah()
            }
        }.start()
    }

    private fun tampilAnggota() {
        barisAnggota.removeAllViews()
        for (a in anggota) {
            val t = buatTeks(a.nama, 13f, if (a.aktif) warna(a) else Warna.REDUP, true)
            t.setPadding(dp(12), dp(6), dp(12), dp(6))
            t.background = kotak(Warna.PERMUKAAN, 16, if (a.aktif) warna(a) else Warna.GARIS)
            t.setOnClickListener {
                val sekarang = isian.text.toString()
                isian.setText("@" + a.nama + " " + sekarang.trimStart())
                isian.setSelection(isian.text.length)
                isian.requestFocus()
            }
            val lp = LinearLayout.LayoutParams(-2, -2)
            lp.rightMargin = dp(6)
            barisAnggota.addView(t, lp)
        }
        val semua = buatTeks("@semua", 13f, Warna.TEKS, true)
        semua.setPadding(dp(12), dp(6), dp(12), dp(6))
        semua.background = kotak(Warna.PERMUKAAN2, 16, Warna.GARIS)
        semua.setOnClickListener {
            isian.setText("@semua " + isian.text.toString().trimStart())
            isian.setSelection(isian.text.length)
            isian.requestFocus()
        }
        barisAnggota.addView(semua)
    }

    private fun tambahGelembung(p: PesanGrup) {
        val dariPengguna = p.pengirim.isEmpty()
        val a = anggota.firstOrNull { it.id == p.pengirim }
        val g = LinearLayout(this)
        g.orientation = LinearLayout.VERTICAL
        g.setPadding(dp(12), dp(8), dp(12), dp(8))
        g.background = kotak(if (dariPengguna) Warna.PERMUKAAN2 else Warna.PERMUKAAN, 14, if (dariPengguna) Warna.UNGU_TUA else (a?.let { warna(it) } ?: Warna.GARIS))
        val kepalaTeks = (if (dariPengguna) "Kamu" else (a?.nama ?: "Anggota")) + "  " + jam.format(Date(p.waktu))
        g.addView(buatTeks(kepalaTeks, 11f, if (dariPengguna) Warna.REDUP else (a?.let { warna(it) } ?: Warna.REDUP), true))
        val isi = buatTeks(p.teks, 15f, Warna.TEKS)
        isi.setTextIsSelectable(true)
        g.addView(isi)
        val lp = LinearLayout.LayoutParams(-2, -2)
        lp.topMargin = dp(6)
        lp.gravity = if (dariPengguna) Gravity.END else Gravity.START
        if (dariPengguna) lp.leftMargin = dp(40) else lp.rightMargin = dp(40)
        daftarPesan.addView(g, lp)
    }

    private fun tambahGalat(a: Anggota, pesan: String) {
        val t = buatTeks(a.nama + ": " + pesan, 12f, Warna.AMBER)
        daftarPesan.addView(t, paramLebar(4))
    }

    private fun gulirBawah() {
        gulir.post { gulir.fullScroll(android.view.View.FOCUS_DOWN) }
    }

    private fun kirim() {
        val teks = isian.text.toString().trim()
        if (teks.isEmpty() || sibuk) return
        sibuk = true
        isian.setText("")
        if (daftarPesan.childCount == 1 && daftarPesan.getChildAt(0) is TextView) daftarPesan.removeAllViews()
        tambahGelembung(PesanGrup("", teks, System.currentTimeMillis()))
        val tujuan = GrupAturan.tentukan(teks, anggota)
        status.text = if (tujuan.penerima.isEmpty()) "" else tujuan.penerima.joinToString(", ") { it.nama } + " sedang menjawab..." +
            (if (tujuan.otomatis && tujuan.penerima.isNotEmpty()) " (dipilih otomatis)" else "")
        gulirBawah()
        val app = applicationContext
        Thread {
            GrupAI.kirim(app, teks) { b ->
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    if (b.jawaban != null) tambahGelembung(PesanGrup(b.anggota.id, b.jawaban, System.currentTimeMillis())) else tambahGalat(b.anggota, b.galat ?: "gagal")
                    gulirBawah()
                }
            }
            runOnUiThread {
                sibuk = false
                status.text = ""
            }
        }.start()
    }

    // ---------- pengaturan ----------

    private fun menuAtur() {
        val pilihan = arrayOf("Tambah anggota", "Ubah anggota", "Kunci OpenRouter", "Pulihkan anggota bawaan", "Kosongkan obrolan")
        AlertDialog.Builder(this).setTitle("Atur Grup AI").setItems(pilihan) { _, n ->
            when (n) {
                0 -> formAnggota(null)
                1 -> pilihAnggota()
                2 -> formKunci()
                3 -> AlertDialog.Builder(this).setTitle("Pulihkan bawaan?")
                    .setMessage("Daftar anggota kembali ke Asta, Llama, Qwen, Mistral, Gemma, dan DeepSeek. Obrolan tidak dihapus.")
                    .setPositiveButton("Pulihkan") { _, _ -> bgThread { GrupAI.pulihkanBawaan(applicationContext) }; muat() }
                    .setNegativeButton("Batal", null).show()
                4 -> AlertDialog.Builder(this).setTitle("Kosongkan obrolan?")
                    .setPositiveButton("Kosongkan") { _, _ -> bgThread { GrupAI.kosongkanObrolan(applicationContext) }; muat() }
                    .setNegativeButton("Batal", null).show()
            }
        }.show()
    }

    private fun bgThread(kerja: () -> Unit) {
        val t = Thread { try { kerja() } catch (e: Exception) { } }
        t.start()
        try { t.join(2000) } catch (e: InterruptedException) { }
    }

    private fun pilihAnggota() {
        val nama = anggota.map { it.nama + if (it.aktif) "" else " (nonaktif)" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Pilih anggota").setItems(nama) { _, n -> formAnggota(anggota[n]) }.show()
    }

    private fun formKunci() {
        val e = EditText(this)
        e.hint = if (GrupAI.kunciOpenRouter(this).isBlank()) "Tempel kunci dari openrouter.ai/keys" else "Sudah tersimpan. Isi untuk mengganti, kosongkan lalu simpan untuk menghapus."
        e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        e.setSingleLine(true)
        val kolom = LinearLayout(this)
        kolom.setPadding(dp(20), dp(8), dp(20), 0)
        kolom.addView(e, LinearLayout.LayoutParams(-1, -2))
        AlertDialog.Builder(this).setTitle("Kunci OpenRouter")
            .setMessage("Dipakai untuk Llama, Qwen, Mistral, Gemma, dan DeepSeek. Disimpan terenkripsi di HP ini dan tidak ikut sinkronisasi. Pesan grup dikirim ke OpenRouter dan penyedia modelnya.")
            .setView(kolom)
            .setPositiveButton("Simpan") { _, _ ->
                val k = e.text.toString()
                if (k.isBlank() && GrupAI.kunciOpenRouter(this).isNotBlank()) {
                    GrupAI.simpanKunciOpenRouter(this, "")
                    Toast.makeText(this, "Kunci dihapus.", Toast.LENGTH_SHORT).show()
                } else if (k.isNotBlank()) {
                    GrupAI.simpanKunciOpenRouter(this, k)
                    Toast.makeText(this, "Kunci disimpan.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun isianForm(kolom: LinearLayout, label: String, awal: String, banyak: Boolean): EditText {
        kolom.addView(buatTeks(label, 12f, Warna.REDUP), paramLebar(8))
        val e = EditText(this)
        e.setText(awal)
        e.setTextColor(Warna.TEKS)
        if (banyak) {
            e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            e.minLines = 3
            e.gravity = Gravity.TOP
        } else {
            e.inputType = InputType.TYPE_CLASS_TEXT
            e.setSingleLine(true)
        }
        kolom.addView(e)
        return e
    }

    private fun formAnggota(lama: Anggota?) {
        val gulirForm = ScrollView(this)
        val kolom = LinearLayout(this)
        kolom.orientation = LinearLayout.VERTICAL
        kolom.setPadding(dp(20), dp(8), dp(20), dp(8))
        gulirForm.addView(kolom)
        val eNama = isianForm(kolom, "Nama (tanpa spasi, dipakai untuk @Nama)", lama?.nama ?: "", false)
        val eBidang = isianForm(kolom, "Bidang (kata kunci dipisah spasi, untuk pemilihan otomatis)", lama?.bidang ?: "", false)
        var penyedia = lama?.penyedia ?: GrupAturan.PENYEDIA_OPENROUTER
        val tPenyedia = buatTombol("") { }
        fun labelPenyedia() { tPenyedia.text = "Penyedia: " + (if (penyedia == GrupAturan.PENYEDIA_GEMINI) "Gemini (kunci Asta)" else "OpenRouter") }
        labelPenyedia()
        tPenyedia.setOnClickListener {
            penyedia = if (penyedia == GrupAturan.PENYEDIA_GEMINI) GrupAturan.PENYEDIA_OPENROUTER else GrupAturan.PENYEDIA_GEMINI
            labelPenyedia()
        }
        kolom.addView(tPenyedia, paramLebar(10))
        val eModel = isianForm(kolom, "Model (OpenRouter: nama dari openrouter.ai/models; Gemini: kosong = model obrolan Asta)", lama?.model ?: "", false)
        val eInstruksi = isianForm(kolom, "Peran dan gaya menjawab", lama?.instruksi ?: "", true)
        val sw = Switch(this)
        sw.text = "Aktif"
        sw.setTextColor(Warna.TEKS)
        sw.isChecked = lama?.aktif ?: true
        kolom.addView(sw, paramLebar(10))
        val hasilUji = buatTeks("", 12f, Warna.REDUP)

        fun dariForm(): Anggota = Anggota(
            lama?.id ?: GrupAI.idBaru(this), eNama.text.toString(), eBidang.text.toString(), penyedia,
            eModel.text.toString(), eInstruksi.text.toString(), sw.isChecked,
        )
        kolom.addView(buatTombol("Uji anggota ini") {
            val a = dariForm()
            hasilUji.text = "Menguji..."
            val app = applicationContext
            Thread {
                val r = GrupAI.uji(app, a)
                runOnUiThread { hasilUji.text = r }
            }.start()
        }, paramLebar(10))
        kolom.addView(hasilUji)

        val b = AlertDialog.Builder(this)
            .setTitle(if (lama == null) "Anggota baru" else "Ubah " + lama.nama)
            .setView(gulirForm)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
        if (lama != null) b.setNeutralButton("Hapus") { _, _ ->
            val ok = GrupAI.hapusAnggota(applicationContext, lama.id)
            Toast.makeText(this, if (ok) "Anggota dihapus." else "Anggota terakhir tidak bisa dihapus.", Toast.LENGTH_SHORT).show()
            muat()
        }
        val dialog = b.create()
        dialog.show()
        // Simpan tidak menutup dialog bila isinya belum valid.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val galat = GrupAI.simpanAnggota(applicationContext, dariForm())
            if (galat != null) {
                Toast.makeText(this, galat, Toast.LENGTH_LONG).show()
            } else {
                dialog.dismiss()
                muat()
            }
        }
    }
}
