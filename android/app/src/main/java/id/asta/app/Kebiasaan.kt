package id.asta.app

import android.content.Context
import android.net.Uri
import android.os.Bundle

/**
 * Jembatan ke aplikasi Asta Kebiasaan (id.asta.kebiasaan), dengan pola yang sama seperti Asta Keuangan: data tidak disalin
 * ke Asta, setiap permintaan lewat ContentResolver.call() dan dijawab teks siap baca.
 * Izin memakai layar Izin Asta untuk paket id.asta.kebiasaan: tingkat 1 (Buka) boleh membaca; tingkat 2 (Kirim teks)
 * boleh juga mencentang, menambah kebiasaan, dan menulis catatan.
 */
object Kebiasaan {
    const val PAKET = "id.asta.kebiasaan"
    private val ALAMAT: Uri = Uri.parse("content://id.asta.kebiasaan.data")
    private const val BELUM = "Aplikasi Asta Kebiasaan belum terpasang di ponsel ini, jadi data kebiasaan tidak bisa diakses."

    private class Hasil(val ok: Boolean, val teks: String, val id: Long)

    private fun periksa(ctx: Context, tulis: Boolean): String? {
        if (Izin.dijeda(ctx)) return "Asta sedang dihentikan oleh pengguna, jadi tidak bisa menyentuh aplikasi lain."
        val perlu = if (tulis) Izin.KIRIM else Izin.BUKA
        if (Izin.tingkat(ctx, PAKET) < perlu) {
            CatatanAsta.tulis(ctx, "DITOLAK akses Asta Kebiasaan (" + (if (tulis) "tulis" else "baca") + ", izin kurang)")
            return "Asta Kebiasaan belum diizinkan untuk Asta" + (if (tulis) " mengubah data kebiasaan" else "") +
                ". Pengguna bisa mengubahnya di layar Izin Asta: tingkat 1 untuk membaca, tingkat 2 untuk mencentang, menambah, dan mencatat."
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
            Hasil(false, "Asta Kebiasaan menolak akses. Kedua aplikasi harus dipasang dari build yang sama (tanda tangan harus cocok).", 0L)
        } catch (x: IllegalArgumentException) {
            Hasil(false, BELUM, 0L)
        } catch (x: Exception) {
            Hasil(false, "Gagal menghubungi Asta Kebiasaan: " + (x.message ?: x.javaClass.simpleName), 0L)
        }
    }

    fun hariIni(ctx: Context, tanggal: String): String {
        periksa(ctx, false)?.let { return it }
        CatatanAsta.tulis(ctx, "Membaca kebiasaan di Asta Kebiasaan")
        return panggil(ctx, "hari_ini", "tanggal" to tanggal).teks
    }

    fun daftar(ctx: Context): String {
        periksa(ctx, false)?.let { return it }
        return panggil(ctx, "daftar").teks
    }

    fun streak(ctx: Context, kebiasaan: String): String {
        periksa(ctx, false)?.let { return it }
        return panggil(ctx, "streak", "kebiasaan" to kebiasaan).teks
    }

    fun statistik(ctx: Context, periode: String): String {
        periksa(ctx, false)?.let { return it }
        CatatanAsta.tulis(ctx, "Membaca statistik Asta Kebiasaan")
        return panggil(ctx, "statistik", "periode" to periode).teks
    }

    fun centang(ctx: Context, kebiasaan: String, tanggal: String, selesai: String): String {
        periksa(ctx, true)?.let { return it }
        if (kebiasaan.isBlank()) return "Nama kebiasaan kosong."
        val ya = selesai.isBlank() || selesai.trim().lowercase() in listOf("ya", "true", "iya")
        val h = panggil(ctx, "centang", "kebiasaan" to kebiasaan, "tanggal" to tanggal, "selesai" to (if (ya) "ya" else "tidak"))
        if (h.ok) {
            CatatanAsta.tulis(ctx, "Mencentang kebiasaan: " + h.teks.take(100))
            val tgl = tanggal
            val k = kebiasaan
            Alat.catatUrung("centang kebiasaan " + kebiasaan) { panggil(ctx, "centang", "kebiasaan" to k, "tanggal" to tgl, "selesai" to (if (ya) "tidak" else "ya")) }
        }
        return h.teks
    }

    fun tambah(ctx: Context, nama: String, kategori: String, hari: String, kuota: String, jam: String): String {
        periksa(ctx, true)?.let { return it }
        if (nama.isBlank()) return "Nama kebiasaan kosong."
        val h = panggil(ctx, "tambah", "nama" to nama, "kategori" to kategori, "hari" to hari, "kuota" to kuota, "jam" to jam)
        if (h.ok && h.id > 0) CatatanAsta.tulis(ctx, "Menambah kebiasaan: " + h.teks.take(100))
        return h.teks
    }

    fun catatan(ctx: Context, tanggal: String, teks: String): String {
        periksa(ctx, teks.isNotBlank())?.let { return it }
        return panggil(ctx, "catatan", "tanggal" to tanggal, "teks" to teks).teks
    }

    fun buka(ctx: Context): String {
        periksa(ctx, false)?.let { return it }
        val i = ctx.packageManager.getLaunchIntentForPackage(PAKET) ?: return BELUM
        CatatanAsta.tulis(ctx, "Membuka Asta Kebiasaan")
        return Pembuka.buka(ctx, i, "Asta Kebiasaan")
    }
}
