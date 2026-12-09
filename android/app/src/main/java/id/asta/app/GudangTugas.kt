package id.asta.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Penyimpanan daftar tugas (tugas.json) di HP ini; tidak ikut sinkronisasi. Setiap perubahan menyelaraskan pengingat bertahap.
 * Nomor tugas berurutan dan tidak dipakai ulang, supaya "tugas 3" selalu merujuk tugas yang sama.
 */
object GudangTugas {
    private val kunci = Any()

    private fun berkas(ctx: Context) = File(ctx.applicationContext.filesDir, "tugas.json")

    private class Isi(val berikut: Int, val daftar: MutableList<Tugas>)

    private fun tanggal(s: String): LocalDate? = if (s.isBlank()) null else try { LocalDate.parse(s) } catch (e: Exception) { null }

    private fun baca(ctx: Context): Isi {
        val daftar = ArrayList<Tugas>()
        var berikut = 1
        try {
            val f = berkas(ctx)
            if (f.exists()) {
                val o = JSONObject(f.readText(Charsets.UTF_8))
                berikut = o.optInt("berikut", 1)
                val ja = o.optJSONArray("tugas") ?: JSONArray()
                for (i in 0 until ja.length()) {
                    val x = ja.getJSONObject(i)
                    daftar.add(
                        Tugas(
                            x.getInt("id"), x.getString("judul"), x.optString("kategori"), x.optString("catatan"), x.optString("bahan"),
                            tanggal(x.optString("bawa")), tanggal(x.optString("diberi")) ?: LocalDate.now(), tanggal(x.optString("tenggat")),
                            x.optInt("estimasi", 0), x.optBoolean("selesai", false), x.optLong("selesaiPada", 0), x.optLong("dibuat", 0),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            // berkas rusak: mulai dari data yang sempat terbaca
        }
        berikut = maxOf(berikut, (daftar.maxOfOrNull { it.id } ?: 0) + 1)
        return Isi(berikut, daftar)
    }

    private fun tulis(ctx: Context, isi: Isi) {
        val o = JSONObject().put("berikut", isi.berikut)
        val ja = JSONArray()
        for (t in isi.daftar) {
            ja.put(
                JSONObject().put("id", t.id).put("judul", t.judul).put("kategori", t.kategori).put("catatan", t.catatan).put("bahan", t.bahan)
                    .put("bawa", t.hariBawa?.toString() ?: "").put("diberi", t.diberi.toString()).put("tenggat", t.tenggat?.toString() ?: "")
                    .put("estimasi", t.estimasiMenit).put("selesai", t.selesai).put("selesaiPada", t.selesaiPada).put("dibuat", t.dibuat),
            )
        }
        o.put("tugas", ja)
        val sementara = File(ctx.applicationContext.filesDir, "tugas.json.tmp")
        sementara.writeText(o.toString(), Charsets.UTF_8)
        if (!sementara.renameTo(berkas(ctx))) {
            berkas(ctx).writeText(o.toString(), Charsets.UTF_8)
            sementara.delete()
        }
    }

    fun semua(ctx: Context): List<Tugas> = synchronized(kunci) { baca(ctx).daftar.toList() }

    fun cari(ctx: Context, id: Int): Tugas? = semua(ctx).firstOrNull { it.id == id }

    fun tambah(
        ctx: Context, judul: String, kategori: String, catatan: String, bahan: String, hariBawa: LocalDate?,
        diberi: LocalDate, tenggat: LocalDate?, estimasiMenit: Int,
    ): Tugas {
        val t = synchronized(kunci) {
            val isi = baca(ctx)
            val baru = Tugas(
                isi.berikut, TugasAturan.rapikan(judul, TugasAturan.MAKS_JUDUL), TugasAturan.rapikanKategori(kategori),
                TugasAturan.rapikan(catatan, TugasAturan.MAKS_CATATAN), TugasAturan.rapikan(bahan, TugasAturan.MAKS_CATATAN),
                hariBawa, diberi, tenggat, estimasiMenit, false, 0, System.currentTimeMillis(),
            )
            isi.daftar.add(baru)
            tulis(ctx, Isi(isi.berikut + 1, isi.daftar))
            baru
        }
        PengingatTugas.selaraskan(ctx)
        return t
    }

    /** Mengubah satu tugas dengan fungsi [ubah]. Mengembalikan tugas yang baru, atau null kalau tidak ada. */
    fun ubah(ctx: Context, id: Int, ubah: (Tugas) -> Tugas): Tugas? {
        val hasil = synchronized(kunci) {
            val isi = baca(ctx)
            val n = isi.daftar.indexOfFirst { it.id == id }
            if (n < 0) null else {
                val baru = ubah(isi.daftar[n])
                isi.daftar[n] = baru
                tulis(ctx, isi)
                catatRiwayat(ctx, baru)
                baru
            }
        }
        if (hasil != null) PengingatTugas.selaraskan(ctx)
        return hasil
    }

    fun setSelesai(ctx: Context, id: Int, selesai: Boolean): Tugas? =
        ubah(ctx, id) { it.salin(selesai = selesai, selesaiPada = if (selesai) System.currentTimeMillis() else 0) }

    fun hapus(ctx: Context, id: Int): Tugas? {
        val lama = synchronized(kunci) {
            val isi = baca(ctx)
            val t = isi.daftar.firstOrNull { it.id == id }
            if (t != null) {
                isi.daftar.remove(t)
                tulis(ctx, isi)
            }
            t
        }
        if (lama != null) PengingatTugas.selaraskan(ctx)
        return lama
    }

    /** Mengembalikan tugas yang dihapus dengan nomor aslinya (untuk urungkan). */
    fun pulihkan(ctx: Context, t: Tugas) {
        synchronized(kunci) {
            val isi = baca(ctx)
            if (isi.daftar.none { it.id == t.id }) {
                isi.daftar.add(t)
                tulis(ctx, Isi(maxOf(isi.berikut, t.id + 1), isi.daftar))
                catatRiwayat(ctx, t)
            }
        }
        PengingatTugas.selaraskan(ctx)
    }

    // ---------- riwayat penyelesaian (untuk statistik) ----------

    private fun berkasRiwayat(ctx: Context) = File(ctx.applicationContext.filesDir, "tugas_riwayat.json")

    private fun daripada(t: Tugas) = Selesaian(t.id, t.judul, t.kategori, t.diberi, t.tenggat, t.estimasiMenit, t.selesaiPada, t.dibuat)

    private fun bacaRiwayat(ctx: Context): LinkedHashMap<Int, Selesaian> {
        val hasil = LinkedHashMap<Int, Selesaian>()
        val f = berkasRiwayat(ctx)
        if (!f.exists()) {
            // Pertama kali: ambil tugas yang sudah selesai sebelum fitur statistik ada.
            for (t in baca(ctx).daftar) if (t.selesai && t.selesaiPada > 0) hasil[t.id] = daripada(t)
            return hasil
        }
        try {
            val ja = JSONArray(f.readText(Charsets.UTF_8))
            for (i in 0 until ja.length()) {
                val x = ja.getJSONObject(i)
                val id = x.getInt("id")
                hasil[id] = Selesaian(
                    id, x.optString("judul"), x.optString("kategori"), tanggal(x.optString("diberi")) ?: LocalDate.now(), tanggal(x.optString("tenggat")),
                    x.optInt("estimasi", 0), x.optLong("selesaiPada", 0), x.optLong("dibuat", 0),
                )
            }
        } catch (e: Exception) {
            // berkas rusak: pakai yang sempat terbaca
        }
        return hasil
    }

    private fun tulisRiwayat(ctx: Context, peta: Map<Int, Selesaian>) {
        val ja = JSONArray()
        for (s in peta.values) {
            ja.put(
                JSONObject().put("id", s.id).put("judul", s.judul).put("kategori", s.kategori).put("diberi", s.diberi.toString())
                    .put("tenggat", s.tenggat?.toString() ?: "").put("estimasi", s.estimasiMenit).put("selesaiPada", s.selesaiPada).put("dibuat", s.dibuat),
            )
        }
        berkasRiwayat(ctx).writeText(ja.toString(), Charsets.UTF_8)
    }

    /** Menyimpan catatan penyelesaian bila tugas selesai, atau menghapusnya bila dibuka lagi. Catatan tidak dihapus saat tugasnya dihapus. */
    private fun catatRiwayat(ctx: Context, t: Tugas) {
        try {
            val peta = bacaRiwayat(ctx)
            if (t.selesai && t.selesaiPada > 0) peta[t.id] = daripada(t) else peta.remove(t.id)
            tulisRiwayat(ctx, peta)
        } catch (e: Exception) {
            // statistik boleh kurang satu catatan; tugas tidak boleh gagal disimpan karenanya
        }
    }

    fun riwayat(ctx: Context): List<Selesaian> = synchronized(kunci) { bacaRiwayat(ctx).values.toList() }

    fun kategoriAda(ctx: Context): List<String> = semua(ctx).map { it.kategori }.filter { it.isNotBlank() }.distinct().sorted()
}

/**
 * Menjaga pengingat bertahap tetap sama dengan isi daftar tugas. Setiap pengingat adalah entri biasa di Gudang dan dijadwalkan
 * lewat Penjadwal, jadi berbunyi dengan layar alarm yang sama dan bertahan setelah restart. Pemetaan "tugas|jenis" ke entri
 * Gudang disimpan di tugas_pengingat.json.
 */
object PengingatTugas {
    private val kunci = Any()

    private class Entri(val gudangId: Int, val waktuMs: Long, val pesan: String)

    private fun berkas(ctx: Context) = File(ctx.applicationContext.filesDir, "tugas_pengingat.json")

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

    /** Memasang yang kurang, mengganti yang berubah, membuang yang tugasnya selesai, dihapus, atau sudah lewat. Aman dipanggil berulang. */
    fun selaraskan(ctx: Context) {
        val app = ctx.applicationContext
        synchronized(kunci) {
            try {
                val rencana = TugasAturan.rencana(GudangTugas.semua(app), System.currentTimeMillis(), Setelan.teks(app, "nama"), ZoneId.systemDefault())
                    .associateBy { it.kunci }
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
                // gagal memasang pengingat tidak boleh membuat penyimpanan tugas ikut gagal
            }
        }
        Mentor.pasang(app)
    }
}
