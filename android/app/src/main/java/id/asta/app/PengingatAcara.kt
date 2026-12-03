package id.asta.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.time.ZoneId

/**
 * Menjaga pengingat acara tetap sama dengan isi Kalender Asta. Setiap pengingat adalah entri biasa di Gudang dan dijadwalkan
 * lewat Penjadwal, jadi berbunyi dengan layar alarm yang sama, bertahan setelah restart, dan bisa ditunda 10 menit.
 *
 * Pemetaan "acara|menit" ke entri Gudang hanya ada di HP ini (acara_pengingat.json); tidak ikut sinkron, karena setiap HP
 * memasang pengingatnya sendiri dari acara yang sudah tersinkron.
 */
object PengingatAcara {
    private val kunci = Any()

    private class Entri(val gudangId: Int, val waktuMs: Long, val pesan: String)

    private fun berkas(ctx: Context) = File(ctx.applicationContext.filesDir, "acara_pengingat.json")

    private fun baca(ctx: Context): LinkedHashMap<String, Entri> {
        val hasil = LinkedHashMap<String, Entri>()
        try {
            val f = berkas(ctx)
            if (!f.exists()) return hasil
            val o = JSONObject(f.readText())
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                hasil[k] = Entri(e.getInt("g"), e.getLong("t"), e.optString("p", ""))
            }
        } catch (e: Exception) {
            // peta rusak: pengingat dipasang ulang dari awal, paling buruk bunyi dobel sekali
        }
        return hasil
    }

    private fun tulis(ctx: Context, peta: Map<String, Entri>) {
        val o = JSONObject()
        for ((k, e) in peta) o.put(k, JSONObject().put("g", e.gudangId).put("t", e.waktuMs).put("p", e.pesan))
        berkas(ctx).writeText(o.toString())
    }

    /** Memasang pengingat yang kurang, mengganti yang berubah, dan membuang yang acaranya sudah dihapus atau lewat. Aman dipanggil berulang. */
    fun selaraskan(ctx: Context) {
        val app = ctx.applicationContext
        synchronized(kunci) {
            try {
                val rencana = AcaraAturan.rencana(
                    GudangAcara.semua(app), System.currentTimeMillis(), Setelan.teks(app, "nama"), ZoneId.systemDefault(),
                ).associateBy { it.kunci }
                val baru = LinkedHashMap<String, Entri>()
                for ((k, lama) in baca(app)) {
                    val r = rencana[k]
                    if (r != null && r.waktuMs == lama.waktuMs && r.pesan == lama.pesan) {
                        // Sama persis. Kalau entri Gudang-nya sudah tidak ada, pengguna menghapusnya sendiri: hormati, jangan dipasang ulang.
                        baru[k] = lama
                    } else {
                        Penjadwal.batal(app, lama.gudangId)
                        Gudang.hapus(app, lama.gudangId)
                    }
                }
                for ((k, r) in rencana) {
                    if (k in baru) continue
                    val p = Gudang.tambah(app, "pengingat", r.pesan, r.waktuMs, emptyList(), 0, 0)
                    Penjadwal.pasang(app, p)
                    baru[k] = Entri(p.id, r.waktuMs, r.pesan)
                }
                tulis(app, baru)
            } catch (e: Exception) {
                // jangan sampai gagal memasang pengingat membuat penyimpanan acara ikut gagal
            }
        }
    }
}
