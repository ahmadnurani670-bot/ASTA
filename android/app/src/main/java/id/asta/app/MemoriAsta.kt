package id.asta.app

import android.content.Context
import android.content.Intent
import java.time.YearMonth

/** Alat suara untuk memori jangka panjang. Jawabannya teks siap sampaikan. */
object MemoriAsta {
    private fun nomor(id: String): Long? = id.trim().removePrefix("#").toLongOrNull()

    fun simpan(ctx: Context, kategori: String, isi: String): String {
        val h = Memori.simpan(ctx, kategori, isi)
        val i = h.ingatan
        if (!h.ok || i == null) return h.pesan
        Alat.catatUrung("memori #" + i.id) { Memori.hapus(ctx, i.id) }
        CatatanAsta.tulis(ctx, "Menyimpan memori (" + i.kategori + ")")
        return h.pesan + " Kategori " + i.kategori + "."
    }

    fun cari(ctx: Context, kata: String, kategori: String): String = Memori.cariTeks(ctx, kata, kategori)

    fun ubah(ctx: Context, id: String, kategori: String, isi: String): String {
        val n = nomor(id) ?: return "Nomor memori tidak dikenali."
        val lama = Memori.cari(ctx, n) ?: return "Memori #$n tidak ditemukan."
        val h = Memori.ubah(ctx, n, kategori, isi)
        if (h.ok) {
            Alat.catatUrung("ubah memori #$n") { Memori.ubah(ctx, n, lama.kategori, lama.isi) }
            CatatanAsta.tulis(ctx, "Mengubah memori #$n")
        }
        return h.pesan
    }

    fun hapus(ctx: Context, id: String): String {
        val n = nomor(id) ?: return "Nomor memori tidak dikenali."
        val i = Memori.cari(ctx, n) ?: return "Memori #$n tidak ditemukan."
        if (!Persetujuan.minta(ctx, "Hapus memori", "Asta ingin menghapus memori: \"" + i.isi.take(120) + "\"")) {
            return "Pengguna tidak menyetujui penghapusan memori."
        }
        val lama = Memori.hapus(ctx, n) ?: return "Memori gagal dihapus."
        Alat.catatUrung("hapus memori #$n") { Memori.pulihkan(ctx, lama) }
        CatatanAsta.tulis(ctx, "Menghapus memori #$n")
        return "Memori #$n dihapus."
    }

    /** bulan kosong: semua; "yyyy-MM": satu bulan. */
    fun ekspor(ctx: Context, bulan: String): String {
        val h = if (bulan.isBlank()) Memori.eksporSemua(ctx) else {
            val b: YearMonth = MemoriAturan.bacaBulan(bulan) ?: return "Format bulan tidak dikenali. Pakai yyyy-MM, misalnya 2026-11."
            Memori.eksporBulan(ctx, b)
        }
        if (h.ok) CatatanAsta.tulis(ctx, "Mengekspor memori: " + h.nama)
        return if (h.ok) "Berkas " + h.nama + " dibuat. " + h.pesan else h.pesan
    }

    fun buka(ctx: Context): String = Pembuka.buka(ctx, Intent(ctx, MemoriActivity::class.java), "Memori Asta")
}
