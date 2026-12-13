package id.asta.keuangan

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import java.time.LocalDate

/**
 * Pintu data untuk Asta, lewat ContentResolver.call(). Tidak ada tabel yang dibuka; semua permintaan berupa
 * perintah bernama dan jawabannya teks siap baca, jadi Asta tidak perlu tahu struktur basis datanya.
 *
 * Hanya Asta (paket id.asta.app dengan tanda tangan yang sama) yang dilayani. Pemeriksaan dilakukan di sini,
 * bukan lewat izin manifes, supaya tetap bekerja berapa pun urutan pemasangan kedua aplikasi.
 *
 * Perintah: lembar, laporan, daftar, tambah (pengeluaran atau pemasukan), hapus, ekspor, arus, target, setor. Semua parameter berupa String.
 * Jawaban: ok (Boolean), teks (String), id (Long, hanya untuk tambah).
 */
class Penyedia : ContentProvider() {
    companion object {
        const val PAKET_ASTA = "id.asta.app"
    }

    override fun onCreate(): Boolean = true

    // Data tidak dibuka sebagai tabel.
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun diizinkan(): Boolean {
        val ctx = context ?: return false
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid()) return true
        val pm = ctx.packageManager
        val paket = pm.getPackagesForUid(uid) ?: return false
        if (PAKET_ASTA !in paket) return false
        return pm.checkSignatures(uid, Process.myUid()) == PackageManager.SIGNATURE_MATCH
    }

    private fun galat(pesan: String): Bundle {
        val b = Bundle()
        b.putBoolean("ok", false)
        b.putString("teks", pesan)
        return b
    }

    private fun sukses(teks: String, id: Long = 0L): Bundle {
        val b = Bundle()
        b.putBoolean("ok", true)
        b.putString("teks", teks)
        b.putLong("id", id)
        return b
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return galat("Aplikasi belum siap.")
        if (!diizinkan()) return galat("Akses ditolak: hanya Asta yang boleh membaca data ini.")
        val e = extras ?: Bundle()
        val db = Db.dapat(ctx)
        return try {
            when (method) {
                "lembar" -> sukses(
                    "Lembar: " + db.semuaLembar().joinToString(", ") { it.nama } +
                        ". Kategori: " + db.kategori().joinToString(", ") + "."
                )
                "laporan" -> laporan(db, e)
                "daftar" -> daftar(db, e)
                "tambah" -> tambah(db, e)
                "hapus" -> {
                    val id = e.getString("id")?.toLongOrNull() ?: return galat("Nomor pengeluaran tidak valid.")
                    if (db.hapus(id)) sukses("Pengeluaran #$id dihapus.") else galat("Pengeluaran #$id tidak ditemukan.")
                }
                "arus" -> {
                    val (lid, salah) = lembarBaca(db, e.getString("lembar"))
                    if (salah != null) galat(salah) else sukses(Arus.teks(db, lid, lid?.let { db.namaLembar(it) }))
                }
                "target" -> sukses(
                    if (db.semuaTarget().isEmpty()) "Belum ada target tabungan."
                    else db.semuaTarget().joinToString("\n") { "#" + it.id + " " + Tabung.teks(it) }
                )
                "setor" -> setor(db, e)
                "ekspor" -> {
                    val h = Ekspor.simpan(ctx)
                    if (h.ok) sukses(h.pesan) else galat(h.pesan)
                }
                else -> galat("Perintah tidak dikenal: $method")
            }
        } catch (x: Exception) {
            galat("Gagal: " + (x.message ?: x.javaClass.simpleName))
        }
    }

    /** Lembar kosong berarti semua lembar (untuk membaca). Hasilnya pasangan (id, pesan galat): id null tanpa galat berarti semua lembar, dan galat terisi kalau namanya tidak ada. */
    private fun lembarBaca(db: Db, nama: String?): Pair<Long?, String?> {
        if (nama.isNullOrBlank()) return null to null
        val id = db.idLembar(nama) ?: return null to ("Lembar \"" + nama + "\" tidak ada. " + daftarLembar(db))
        return id to null
    }

    private fun daftarLembar(db: Db) = "Lembar yang ada: " + db.semuaLembar().joinToString(", ") { it.nama } + "."

    private fun periode(e: Bundle): Periode? {
        val dari = Tgl.baca(e.getString("dari"))
        val sampai = Tgl.baca(e.getString("sampai"))
        if (dari != null || sampai != null) return Laporan.rentang(dari ?: sampai!!, sampai ?: dari!!)
        return Laporan.dariNama(e.getString("periode"))
    }

    private val PERIODE_SALAH = "Periode tidak dikenal. Pilih hari_ini, kemarin, minggu_ini, minggu_lalu, bulan_ini, bulan_lalu, atau isi dari dan sampai (yyyy-MM-dd)."

    private fun laporan(db: Db, e: Bundle): Bundle {
        val p = periode(e) ?: return galat(PERIODE_SALAH)
        val (lid, salah) = lembarBaca(db, e.getString("lembar"))
        if (salah != null) return galat(salah)
        return sukses(Laporan.teks(db, p, lid, lid?.let { db.namaLembar(it) }))
    }

    private fun daftar(db: Db, e: Bundle): Bundle {
        val p = periode(e) ?: return galat(PERIODE_SALAH)
        val (lid, salah) = lembarBaca(db, e.getString("lembar"))
        if (salah != null) return galat(salah)
        return sukses(Laporan.daftarTeks(db, p, lid, 30))
    }

    private fun setor(db: Db, e: Bundle): Bundle {
        val kunci = e.getString("target") ?: ""
        val t = db.cariTarget(kunci) ?: return galat("Target \"" + kunci + "\" tidak ditemukan. " + (if (db.semuaTarget().isEmpty()) "Belum ada target." else "Target yang ada: " + db.semuaTarget().joinToString(", ") { it.nama } + "."))
        val n = Uang.baca(e.getString("jumlah") ?: "") ?: return galat("Jumlah tidak valid. Isi angka rupiah lebih dari nol.")
        val tarik = (e.getString("arah") ?: "").trim().lowercase() in listOf("tarik", "kurang", "keluar")
        if (!db.setor(t.id, if (tarik) -n else n)) return galat("Gagal memperbarui target.")
        val baru = db.cariTarget("#" + t.id) ?: t
        return sukses((if (tarik) "Ditarik " else "Disetor ") + Uang.rp(n) + (if (tarik) " dari " else " ke ") + t.nama + ". " + Tabung.teks(baru), t.id)
    }

    private fun tambah(db: Db, e: Bundle): Bundle {
        val jumlah = Uang.baca(e.getString("jumlah") ?: "") ?: return galat("Jumlah tidak valid. Isi angka rupiah lebih dari nol.")
        val tglMentah = e.getString("tanggal")
        val tgl = if (tglMentah.isNullOrBlank()) LocalDate.now() else (Tgl.baca(tglMentah) ?: return galat("Format tanggal salah, pakai yyyy-MM-dd."))
        val namaLembar = e.getString("lembar")
        val lid = db.idLembar(namaLembar) ?: return galat("Lembar \"" + namaLembar + "\" tidak ada. " + daftarLembar(db))
        val kategori = db.bersihKategori(e.getString("kategori") ?: "")
        val catatan = e.getString("catatan") ?: ""
        val masuk = (e.getString("jenis") ?: "").trim().lowercase() in listOf("masuk", "pemasukan")
        val id = db.tambah(lid, tgl, jumlah, kategori, catatan, masuk)
        if (id <= 0) return galat("Gagal menyimpan " + (if (masuk) "pemasukan." else "pengeluaran."))

        val hariIni = LocalDate.now()
        val bulan = Laporan.buat("bulan", hariIni)
        val teks = (if (masuk) "Pemasukan tercatat #" else "Tercatat #") + id + ": " + Uang.rp(jumlah) + ", " + kategori + (if (catatan.isBlank()) "" else " (" + catatan.trim() + ")") +
            ", " + Tgl.penuh(tgl) + ", lembar " + db.namaLembar(lid) + ". " +
            (if (masuk) "Pemasukan " else "Total pengeluaran ") + Tgl.bulanTahun(hariIni) + " di lembar ini: " +
            Uang.rp(if (masuk) db.totalMasuk(lid, bulan.awal, bulan.akhir) else db.total(lid, bulan.awal, bulan.akhir)) + "."
        return sukses(teks, id)
    }
}
