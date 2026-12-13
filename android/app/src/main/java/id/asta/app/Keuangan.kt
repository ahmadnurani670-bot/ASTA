package id.asta.app

import android.content.Context
import android.net.Uri
import android.os.Bundle

/**
 * Jembatan ke aplikasi Asta Keuangan (id.asta.keuangan). Data tidak pernah disalin ke Asta: setiap permintaan
 * dikirim lewat ContentResolver.call() ke Penyedia milik Asta Keuangan, yang membalas dengan teks siap baca.
 *
 * Izin memakai layar Izin Asta yang sudah ada, untuk paket id.asta.keuangan:
 * tingkat 1 (Buka) boleh membaca laporan dan daftar; tingkat 2 (Kirim teks) boleh juga mencatat pengeluaran.
 */
object Keuangan {
    const val PAKET = "id.asta.keuangan"
    private val ALAMAT: Uri = Uri.parse("content://id.asta.keuangan.data")
    private const val BELUM = "Aplikasi Asta Keuangan belum terpasang di ponsel ini, jadi data keuangan tidak bisa diakses."

    private class Hasil(val ok: Boolean, val teks: String, val id: Long)

    /** Teks penolakan, atau null kalau boleh lanjut. */
    private fun periksa(ctx: Context, tulis: Boolean): String? {
        if (Izin.dijeda(ctx)) return "Asta sedang dihentikan oleh pengguna, jadi tidak bisa menyentuh aplikasi lain."
        val perlu = if (tulis) Izin.KIRIM else Izin.BUKA
        if (Izin.tingkat(ctx, PAKET) < perlu) {
            CatatanAsta.tulis(ctx, "DITOLAK akses Asta Keuangan (" + (if (tulis) "tulis" else "baca") + ", izin kurang)")
            return "Asta Keuangan belum diizinkan untuk Asta" + (if (tulis) " mencatat pengeluaran" else "") +
                ". Pengguna bisa mengubahnya di layar Izin Asta: tingkat 1 untuk membaca laporan, tingkat 2 untuk mencatat pengeluaran."
        }
        return null
    }

    private fun panggil(ctx: Context, metode: String, vararg isi: Pair<String, String>): Hasil {
        val e = Bundle()
        for ((k, v) in isi) if (v.isNotBlank()) e.putString(k, v.trim())
        return try {
            val b = ctx.contentResolver.call(ALAMAT, metode, null, e) ?: return Hasil(false, BELUM, 0L)
            Hasil(b.getBoolean("ok"), b.getString("teks") ?: "", b.getLong("id"))
        } catch (x: SecurityException) {
            Hasil(false, "Asta Keuangan menolak akses. Kedua aplikasi harus dipasang dari build yang sama (tanda tangan harus cocok).", 0L)
        } catch (x: IllegalArgumentException) {
            Hasil(false, BELUM, 0L)
        } catch (x: Exception) {
            Hasil(false, "Gagal menghubungi Asta Keuangan: " + (x.message ?: x.javaClass.simpleName), 0L)
        }
    }

    fun laporan(ctx: Context, periode: String, dari: String, sampai: String, lembar: String): String {
        periksa(ctx, false)?.let { return it }
        CatatanAsta.tulis(ctx, "Membaca laporan Asta Keuangan")
        return panggil(ctx, "laporan", "periode" to periode, "dari" to dari, "sampai" to sampai, "lembar" to lembar).teks
    }

    fun daftar(ctx: Context, periode: String, dari: String, sampai: String, lembar: String): String {
        periksa(ctx, false)?.let { return it }
        CatatanAsta.tulis(ctx, "Membaca daftar pengeluaran Asta Keuangan")
        return panggil(ctx, "daftar", "periode" to periode, "dari" to dari, "sampai" to sampai, "lembar" to lembar).teks
    }

    fun lembar(ctx: Context): String {
        periksa(ctx, false)?.let { return it }
        return panggil(ctx, "lembar").teks
    }

    fun catat(ctx: Context, jumlah: String, kategori: String, catatan: String, tanggal: String, lembar: String, jenis: String = ""): String {
        periksa(ctx, true)?.let { return it }
        if (jumlah.isBlank()) return "Jumlah kosong."
        val h = panggil(ctx, "tambah", "jumlah" to jumlah, "kategori" to kategori, "catatan" to catatan, "tanggal" to tanggal, "lembar" to lembar, "jenis" to jenis)
        if (h.ok && h.id > 0) {
            CatatanAsta.tulis(ctx, "Mencatat " + (if (jenis.trim().lowercase() in listOf("masuk", "pemasukan")) "pemasukan" else "pengeluaran") + " di Asta Keuangan: " + h.teks.take(100))
            val id = h.id
            Alat.catatUrung("pengeluaran #$id") { panggil(ctx, "hapus", "id" to id.toString()) }
        }
        return h.teks
    }

    fun arus(ctx: Context, lembar: String): String {
        periksa(ctx, false)?.let { return it }
        CatatanAsta.tulis(ctx, "Membaca arus kas Asta Keuangan")
        return panggil(ctx, "arus", "lembar" to lembar).teks
    }

    fun target(ctx: Context): String {
        periksa(ctx, false)?.let { return it }
        return panggil(ctx, "target").teks
    }

    fun setor(ctx: Context, target: String, jumlah: String, arah: String): String {
        periksa(ctx, true)?.let { return it }
        if (target.isBlank() || jumlah.isBlank()) return "Nama target atau jumlah kosong."
        val h = panggil(ctx, "setor", "target" to target, "jumlah" to jumlah, "arah" to arah)
        if (h.ok) {
            CatatanAsta.tulis(ctx, "Memperbarui target tabungan: " + h.teks.take(100))
            val balik = if (arah.trim().lowercase() in listOf("tarik", "kurang", "keluar")) "" else "tarik"
            Alat.catatUrung("setoran " + target) { panggil(ctx, "setor", "target" to target, "jumlah" to jumlah, "arah" to balik) }
        }
        return h.teks
    }

    fun ekspor(ctx: Context): String {
        periksa(ctx, false)?.let { return it }
        CatatanAsta.tulis(ctx, "Mengekspor Asta Keuangan ke Excel")
        return panggil(ctx, "ekspor").teks
    }

    fun buka(ctx: Context): String {
        periksa(ctx, false)?.let { return it }
        val i = ctx.packageManager.getLaunchIntentForPackage(PAKET) ?: return BELUM
        CatatanAsta.tulis(ctx, "Membuka Asta Keuangan")
        return Pembuka.buka(ctx, i, "Asta Keuangan")
    }
}
