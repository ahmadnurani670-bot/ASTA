package id.asta.keuangan

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.time.LocalDate

/** Mengekspor seluruh data menjadi satu berkas Excel: sheet Ringkasan, sheet Per Kategori, lalu satu sheet per lembar. */
object Ekspor {
    private const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun buatXlsx(db: Db): ByteArray {
        val semua = db.semuaLembar()
        val terpakai = HashSet<String>()
        fun nama(asal: String): String {
            val n = Xlsx.namaAman(asal, terpakai)
            terpakai.add(n)
            return n
        }
        val namaRingkasan = nama("Ringkasan")
        val namaKategori = nama("Per Kategori")
        val sheetLembar = ArrayList<LembarXlsx>()

        val ringkasan = ArrayList<List<Xlsx.Sel>>()
        ringkasan.add(listOf(Xlsx.Sel.Teks("Lembar", Xlsx.GAYA_TEBAL), Xlsx.Sel.Teks("Jumlah transaksi", Xlsx.GAYA_TEBAL), Xlsx.Sel.Teks("Total (Rp)", Xlsx.GAYA_TEBAL)))
        val perKategori = LinkedHashMap<String, Long>()
        var totalSemua = 0L
        var jumlahSemua = 0

        for (l in semua) {
            val data = db.semuaUrut(l.id)
            val baris = ArrayList<List<Xlsx.Sel>>()
            baris.add(listOf(Xlsx.Sel.Teks("Tanggal", Xlsx.GAYA_TEBAL), Xlsx.Sel.Teks("Kategori", Xlsx.GAYA_TEBAL),
                Xlsx.Sel.Teks("Catatan", Xlsx.GAYA_TEBAL), Xlsx.Sel.Teks("Jumlah (Rp)", Xlsx.GAYA_TEBAL)))
            var total = 0L
            for (t in data) {
                baris.add(listOf(Xlsx.Sel.Tanggal(LocalDate.parse(t.tanggal)), Xlsx.Sel.Teks(t.kategori), Xlsx.Sel.Teks(t.catatan), Xlsx.Sel.Angka(t.jumlah)))
                total += t.jumlah
                perKategori[t.kategori] = (perKategori[t.kategori] ?: 0L) + t.jumlah
            }
            if (data.isNotEmpty()) {
                baris.add(listOf(Xlsx.Sel.Teks("Total", Xlsx.GAYA_TEBAL), Xlsx.Sel.Teks(""), Xlsx.Sel.Teks(""),
                    Xlsx.Sel.Rumus("SUM(D2:D" + (data.size + 1) + ")", total)))
            }
            val n = nama(l.nama)
            sheetLembar.add(Xlsx.lembar(n, listOf(14, 18, 36, 16), baris))
            ringkasan.add(listOf(Xlsx.Sel.Teks(l.nama), Xlsx.Sel.Angka(data.size.toLong()), Xlsx.Sel.Angka(total)))
            totalSemua += total
            jumlahSemua += data.size
        }
        ringkasan.add(listOf(Xlsx.Sel.Teks("Semua lembar", Xlsx.GAYA_TEBAL), Xlsx.Sel.Angka(jumlahSemua.toLong()), Xlsx.Sel.Angka(totalSemua)))

        val kategori = ArrayList<List<Xlsx.Sel>>()
        kategori.add(listOf(Xlsx.Sel.Teks("Kategori", Xlsx.GAYA_TEBAL), Xlsx.Sel.Teks("Total (Rp)", Xlsx.GAYA_TEBAL)))
        for ((k, v) in perKategori.entries.sortedByDescending { it.value }) {
            kategori.add(listOf(Xlsx.Sel.Teks(k), Xlsx.Sel.Angka(v)))
        }

        val semuaSheet = ArrayList<LembarXlsx>()
        semuaSheet.add(Xlsx.lembar(namaRingkasan, listOf(24, 18, 18), ringkasan))
        semuaSheet.add(Xlsx.lembar(namaKategori, listOf(24, 18), kategori))
        semuaSheet.addAll(sheetLembar)
        return Xlsx.bungkus(semuaSheet)
    }

    class Hasil(val ok: Boolean, val uri: Uri?, val pesan: String)

    /** Membuat dan menyimpan berkas di Unduhan/Asta Keuangan. Dipanggil dari thread latar. */
    fun simpan(ctx: Context): Hasil {
        val app = ctx.applicationContext
        val bytes = try {
            buatXlsx(Db.dapat(app))
        } catch (e: Exception) {
            return Hasil(false, null, "Gagal membuat berkas: " + (e.message ?: e.javaClass.simpleName))
        }
        val nama = "AstaKeuangan_" + LocalDate.now() + ".xlsx"
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues()
            v.put(MediaStore.Downloads.DISPLAY_NAME, nama)
            v.put(MediaStore.Downloads.MIME_TYPE, MIME)
            v.put(MediaStore.Downloads.RELATIVE_PATH, "Download/Asta Keuangan")
            val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return Hasil(false, null, "Gagal menyimpan berkas.")
            try {
                app.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            } catch (e: Exception) {
                app.contentResolver.delete(uri, null, null)
                return Hasil(false, null, "Gagal menulis berkas.")
            }
            return Hasil(true, uri, "Berkas $nama tersimpan di Unduhan/Asta Keuangan.")
        }
        val folder = app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: return Hasil(false, null, "Penyimpanan tidak tersedia.")
        folder.mkdirs()
        val f = File(folder, nama)
        f.writeBytes(bytes)
        return Hasil(true, null, "Berkas $nama tersimpan di " + f.absolutePath + ".")
    }
}
