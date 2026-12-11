package id.asta.kebiasaan

import android.app.Activity
import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import java.time.LocalDate
import java.util.Locale

/** Catatan harian dengan masukan suara (speech-to-text bawaan ponsel). */
class CatatanActivity : Activity() {
    private lateinit var db: Db
    private lateinit var isi: LinearLayout
    private lateinit var kolom: EditText
    private var tgl: LocalDate = LocalDate.now()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.dapat(this)
        tgl = try { LocalDate.parse(intent.getStringExtra("tgl")) } catch (e: Exception) { LocalDate.now() }
        val k = Kerangka(this)
        isi = k.isi
        setContentView(k.gulir)
        bangun("")
    }

    private fun bangun(tertunda: String) {
        isi.removeAllViews()
        val hariIni = LocalDate.now()
        isi.addView(buatTeks("Catatan harian", 24f, Warna.TEKS, true))
        isi.addView(buatTombol(tanggalTeks(tgl, hariIni) + " (ubah)") {
            DatePickerDialog(this, { _, y, m, d ->
                val baru = LocalDate.of(y, m + 1, d)
                tgl = if (baru.isAfter(hariIni)) hariIni else baru
                bangun("")
            }, tgl.year, tgl.monthValue - 1, tgl.dayOfMonth).show()
        }, paramLebar(8))

        kolom = EditText(this)
        kolom.setTextColor(Warna.TEKS)
        kolom.setHintTextColor(Warna.REDUP)
        kolom.hint = "Bagaimana hari ini? Ketik atau pakai mikrofon."
        kolom.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        kolom.minLines = 5
        kolom.gravity = Gravity.TOP
        kolom.background = kotak(Warna.PERMUKAAN, 12, Warna.GARIS)
        kolom.setPadding(dp(12), dp(12), dp(12), dp(12))
        kolom.setText(if (tertunda.isNotEmpty()) tertunda else db.catatan(tgl))
        isi.addView(kolom, paramLebar(12))

        isi.addView(barisTombol(buatTombol("🎤 Bicara") { bicara() }, buatTombol("Simpan", true) {
            db.simpanCatatan(tgl, kolom.text.toString())
            Toast.makeText(this, "Catatan disimpan", Toast.LENGTH_SHORT).show()
            bangun("")
        }), paramLebar(10))

        val terakhir = db.catatanTerakhir(10).filter { it.first != tgl }
        if (terakhir.isNotEmpty()) {
            isi.addView(buatTeks("CATATAN TERBARU", 12f, Warna.REDUP, true), paramLebar(18))
            for ((d, teks) in terakhir) {
                val kt = buatKartu()
                kt.addView(buatTeks(tanggalTeks(d, hariIni), 12f, Warna.CYAN, true))
                kt.addView(buatTeks(teks, 14f, Warna.TEKS))
                kt.setOnClickListener { tgl = d; bangun("") }
                isi.addView(kt, paramLebar(6))
            }
        }
    }

    private fun bicara() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Silakan bicara")
        try {
            startActivityForResult(i, 77)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Layanan suara tidak ditemukan di ponsel ini. Ketik saja, atau pakai mikrofon di keyboard.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("API framework lama dipakai agar tanpa AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 77 || resultCode != RESULT_OK) return
        val hasil = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        val lama = kolom.text.toString().trim()
        bangun(if (lama.isEmpty()) hasil.replaceFirstChar { it.titlecase(Locale.getDefault()) } else "$lama $hasil")
    }
}
