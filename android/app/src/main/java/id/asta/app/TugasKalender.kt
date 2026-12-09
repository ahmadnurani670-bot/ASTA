package id.asta.app

import android.content.Context
import java.time.ZoneId

/** Menampilkan tenggat tugas di Kalender sebagai acara seharian yang hanya dibaca (sumber "tugas"), tanpa menyalinnya ke penyimpanan acara. */
object TugasKalender {
    const val SUMBER = "tugas"

    fun acara(ctx: Context, zona: ZoneId): List<Acara> = try {
        GudangTugas.semua(ctx).filter { !it.selesai && it.tenggat != null }.map { t ->
            val d = t.tenggat!!
            Acara(
                id = "t" + t.id, judul = "Tenggat: " + t.judul, mulai = Kisi.awalHari(d, zona), selesai = Kisi.awalHari(d.plusDays(1), zona),
                seharian = true, lokasi = t.kategori, catatan = t.catatan, ingatMenit = emptyList(), sumber = SUMBER,
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun adalahTugas(a: Acara): Boolean = a.sumber == SUMBER
}
