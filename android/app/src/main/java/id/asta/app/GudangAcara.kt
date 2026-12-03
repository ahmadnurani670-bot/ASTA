package id.asta.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Penyimpanan Kalender Asta: satu berkas acara.json di penyimpanan pribadi Asta, ditambah folder lampiran_acara berisi
 * dokumen yang dilampirkan. Penghapusan disimpan sebagai batu nisan supaya ikut tersinkron ke HP lain (lihat [AcaraAturan.gabung]).
 */
object GudangAcara {
    private val kunci = Any()
    private const val SIMPAN_BATU_NISAN_MS = 30L * 24 * 3600 * 1000
    private const val UMUR_YATIM_MS = 24L * 3600 * 1000

    /** Ukuran dokumen terbesar yang boleh dilampirkan di HP ini. */
    const val BATAS_LOKAL = 5L * 1024 * 1024

    /** Dokumen hanya ikut sinkron kalau tidak lebih dari ini, dan jumlah seluruhnya tidak lebih dari [BATAS_TOTAL_SINKRON]. */
    const val BATAS_SINKRON = 512L * 1024
    const val BATAS_TOTAL_SINKRON = 4L * 1024 * 1024

    private val POLA_ID = Regex("^[A-Za-z0-9_-]{1,64}$")

    private fun berkas(ctx: Context) = File(ctx.applicationContext.filesDir, "acara.json")

    private fun folder(ctx: Context): File {
        val f = File(ctx.applicationContext.filesDir, "lampiran_acara")
        f.mkdirs()
        return f
    }

    /** Berkas dokumen untuk id lampiran, atau null kalau id-nya tidak aman dipakai sebagai nama berkas. */
    fun fileLampiran(ctx: Context, id: String): File? = if (POLA_ID.matches(id)) File(folder(ctx), id) else null

    // ---------- JSON ----------

    /** [data] mengisi isi dokumen (Base64) saat sinkron. Batu nisan hanya membawa id dan waktu. */
    private fun keJson(a: Acara, data: ((LampiranAcara) -> String?)?): JSONObject {
        val o = JSONObject().put("id", a.id).put("d", a.diubah)
        if (!a.hidup) {
            o.put("x", a.hapus)
            return o
        }
        o.put("j", a.judul).put("m", a.mulai).put("s", a.selesai)
        if (a.seharian) o.put("sh", true)
        if (a.lokasi.isNotEmpty()) o.put("l", a.lokasi)
        if (a.catatan.isNotEmpty()) o.put("c", a.catatan)
        val ingat = JSONArray()
        for (m in a.ingatMenit) ingat.put(m)
        o.put("i", ingat)
        val lampiran = JSONArray()
        for (l in a.lampiran) {
            val x = JSONObject().put("id", l.id).put("k", l.jenis).put("j", l.judul)
            if (l.teks.isNotEmpty()) x.put("t", l.teks)
            if (l.mime.isNotEmpty()) x.put("mi", l.mime)
            if (l.ukuran > 0) x.put("u", l.ukuran)
            val isi = l.data ?: (if (data != null && !l.catatan) data(l) else null)
            if (isi != null) x.put("data", isi)
            lampiran.put(x)
        }
        o.put("lp", lampiran)
        return o
    }

    private fun dariJson(o: JSONObject): Acara {
        val id = o.getString("id")
        val diubah = o.optLong("d", 0L)
        val hapus = o.optLong("x", 0L)
        if (hapus > 0) return Acara(id, "", 0L, 0L, false, "", "", emptyList(), emptyList(), diubah, hapus)
        val ingat = ArrayList<Int>()
        val ia = o.optJSONArray("i")
        if (ia != null) for (k in 0 until ia.length()) ingat.add(ia.optInt(k))
        val lampiran = ArrayList<LampiranAcara>()
        val la = o.optJSONArray("lp")
        if (la != null) {
            for (k in 0 until la.length()) {
                val q = la.getJSONObject(k)
                lampiran.add(
                    LampiranAcara(
                        q.getString("id"), q.optString("k", LampiranAcara.JENIS_CATATAN), q.optString("j", ""), q.optString("t", ""),
                        q.optString("mi", ""), q.optLong("u", 0L), if (q.has("data")) q.optString("data") else null,
                    )
                )
            }
        }
        val mulai = o.optLong("m", 0L)
        return Acara(
            id, o.optString("j", ""), mulai, o.optLong("s", mulai), o.optBoolean("sh", false), o.optString("l", ""),
            o.optString("c", ""), ingat, lampiran, diubah, 0L,
        )
    }

    private fun parse(arr: JSONArray?): List<Acara> {
        val hasil = ArrayList<Acara>()
        if (arr == null) return hasil
        for (i in 0 until arr.length()) {
            try {
                hasil.add(dariJson(arr.getJSONObject(i)))
            } catch (e: Exception) {
                // satu acara rusak tidak boleh menggagalkan sisanya
            }
        }
        return hasil
    }

    private fun baca(ctx: Context): MutableList<Acara> {
        try {
            val f = berkas(ctx)
            if (f.exists()) return parse(JSONArray(f.readText())).toMutableList()
        } catch (e: Exception) {
            // berkas rusak: mulai kosong
        }
        return mutableListOf()
    }

    private fun tulis(ctx: Context, daftar: List<Acara>) {
        val batas = System.currentTimeMillis() - SIMPAN_BATU_NISAN_MS
        val arr = JSONArray()
        for (a in daftar) {
            if (a.hapus in 1 until batas) continue
            arr.put(keJson(a, null))
        }
        val f = berkas(ctx)
        val sementara = File(f.parentFile, "acara.json.tmp")
        sementara.writeText(arr.toString())
        if (!sementara.renameTo(f)) {
            f.writeText(arr.toString())
            sementara.delete()
        }
    }

    // ---------- baca ----------

    fun semua(ctx: Context): List<Acara> = synchronized(kunci) { baca(ctx).filter { it.hidup } }

    fun semuaMentah(ctx: Context): List<Acara> = synchronized(kunci) { baca(ctx) }

    fun cari(ctx: Context, id: String): Acara? = synchronized(kunci) { baca(ctx).firstOrNull { it.id == id && it.hidup } }

    fun cariLampiran(ctx: Context, id: String): LampiranAcara? = synchronized(kunci) {
        var hasil: LampiranAcara? = null
        for (a in baca(ctx)) {
            if (!a.hidup) continue
            val l = a.lampiran.firstOrNull { it.id == id }
            if (l != null) {
                hasil = l
                break
            }
        }
        hasil
    }

    // ---------- tulis ----------

    private fun sesudahUbah(ctx: Context) {
        Sinkron.jadwalkan(ctx)
        PengingatAcara.selaraskan(ctx)
    }

    fun baru(
        ctx: Context, judul: String, mulai: Long, selesai: Long, seharian: Boolean, lokasi: String, catatan: String,
        ingat: List<Int>, lampiran: List<LampiranAcara>,
    ): Acara {
        val a: Acara
        synchronized(kunci) {
            val d = baca(ctx)
            a = Acara(
                AcaraAturan.idBaru(d.map { it.id }.toSet()), judul.trim().take(120), mulai, maxOf(selesai, mulai), seharian,
                lokasi.trim().take(120), catatan.trim().take(2000), AcaraAturan.rapikanIngat(ingat), lampiran,
                System.currentTimeMillis(), 0L,
            )
            d.add(a)
            tulis(ctx, d)
        }
        sesudahUbah(ctx)
        return a
    }

    /** Mengubah acara yang ada (juga untuk jadwal ulang). Mengembalikan acara baru, atau null kalau id-nya tidak ada. */
    fun ubah(ctx: Context, id: String, f: (Acara) -> Acara): Acara? {
        var hasil: Acara? = null
        synchronized(kunci) {
            val d = baca(ctx)
            val i = d.indexOfFirst { it.id == id && it.hidup }
            if (i >= 0) {
                val lama = d[i]
                val b = f(lama)
                val rapi = b.salin(
                    judul = b.judul.trim().take(120), selesai = maxOf(b.selesai, b.mulai), lokasi = b.lokasi.trim().take(120),
                    catatan = b.catatan.trim().take(2000), ingatMenit = AcaraAturan.rapikanIngat(b.ingatMenit),
                    diubah = maxOf(System.currentTimeMillis(), lama.diubah + 1),
                )
                d[i] = rapi
                tulis(ctx, d)
                hasil = rapi
            }
        }
        if (hasil != null) sesudahUbah(ctx)
        return hasil
    }

    /** Menghapus acara. Berkas lampirannya dibiarkan sebentar supaya penghapusan bisa dibatalkan; sisanya dibersihkan oleh [bersihYatim]. */
    fun hapus(ctx: Context, id: String): Acara? {
        var lama: Acara? = null
        synchronized(kunci) {
            val d = baca(ctx)
            val i = d.indexOfFirst { it.id == id && it.hidup }
            if (i >= 0) {
                lama = d[i]
                val sekarang = System.currentTimeMillis()
                d[i] = Acara(id, "", 0L, 0L, false, "", "", emptyList(), emptyList(), maxOf(sekarang, d[i].diubah + 1), sekarang)
                tulis(ctx, d)
            }
        }
        if (lama != null) sesudahUbah(ctx)
        return lama
    }

    /** Membatalkan penghapusan. Acara dibuat ulang dengan id baru, karena id lama sudah menjadi batu nisan di semua HP. */
    fun pulihkan(ctx: Context, a: Acara): Acara =
        baru(ctx, a.judul, a.mulai, a.selesai, a.seharian, a.lokasi, a.catatan, a.ingatMenit, a.lampiran)

    // ---------- sinkron ----------

    fun ekspor(ctx: Context): JSONArray {
        var total = 0L
        val arr = JSONArray()
        for (a in semuaMentah(ctx)) {
            arr.put(keJson(a) { l ->
                var isi: String? = null
                if (l.ukuran <= BATAS_SINKRON) {
                    val f = fileLampiran(ctx, l.id)
                    if (f != null && f.exists() && f.length() <= BATAS_SINKRON && total + f.length() <= BATAS_TOTAL_SINKRON) {
                        total += f.length()
                        isi = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                    }
                }
                isi
            })
        }
        return arr
    }

    fun gabungJson(a: JSONArray?, b: JSONArray?): JSONArray {
        val arr = JSONArray()
        for (x in AcaraAturan.gabung(parse(a), parse(b))) arr.put(keJson(x, null))
        return arr
    }

    /** Menyimpan hasil gabungan: menulis dokumen yang datang dari HP lain, lalu memasang ulang pengingat. */
    fun terapkan(ctx: Context, arr: JSONArray?) {
        if (arr == null) return
        val bersih = ArrayList<Acara>()
        for (a in parse(arr)) {
            val lampiran = a.lampiran.map { l ->
                val isi = l.data
                if (isi != null && !l.catatan) {
                    val f = fileLampiran(ctx, l.id)
                    if (f != null && !f.exists()) {
                        try {
                            f.writeBytes(Base64.decode(isi, Base64.NO_WRAP))
                        } catch (e: Exception) {
                            f.delete()
                        }
                    }
                }
                LampiranAcara(l.id, l.jenis, l.judul, l.teks, l.mime, l.ukuran, null)
            }
            bersih.add(a.salin(lampiran = lampiran))
        }
        synchronized(kunci) { tulis(ctx, bersih) }
        PengingatAcara.selaraskan(ctx)
        bersihYatim(ctx)
    }

    /** Menghapus dokumen yang tidak lagi dipakai acara mana pun dan sudah lebih dari sehari. */
    fun bersihYatim(ctx: Context) {
        try {
            val dipakai = HashSet<String>()
            for (a in semuaMentah(ctx)) for (l in a.lampiran) dipakai.add(l.id)
            val batas = System.currentTimeMillis() - UMUR_YATIM_MS
            for (f in folder(ctx).listFiles() ?: emptyArray()) {
                if (f.name !in dipakai && f.lastModified() < batas) f.delete()
            }
        } catch (e: Exception) {
            // pembersihan boleh gagal
        }
    }

    // ---------- lampiran ----------

    class HasilSalin(val lampiran: LampiranAcara?, val pesan: String)

    private fun idLampiran(awalan: String): String = awalan + System.currentTimeMillis().toString(36) + AcaraAturan.idBaru(emptySet())

    fun lampiranCatatan(judul: String, teks: String): LampiranAcara =
        LampiranAcara(idLampiran("n"), LampiranAcara.JENIS_CATATAN, judul.trim().take(80).ifEmpty { "Catatan" }, teks.trim().take(4000))

    /** Menyalin dokumen pilihan pengguna ke penyimpanan Asta. Dipanggil dari thread latar. */
    fun salinBerkas(ctx: Context, uri: Uri): HasilSalin {
        var nama = "berkas"
        val mime0 = ctx.contentResolver.getType(uri) ?: ""
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(0)
                    if (!n.isNullOrBlank()) nama = n
                }
            }
        } catch (e: Exception) {
            // nama bawaan dipakai
        }
        val id = idLampiran("f")
        val tujuan = fileLampiran(ctx, id) ?: return HasilSalin(null, "Gagal menyiapkan berkas.")
        var total = 0L
        try {
            val masuk = ctx.contentResolver.openInputStream(uri) ?: return HasilSalin(null, "Berkas tidak bisa dibuka.")
            masuk.use { dari ->
                tujuan.outputStream().use { ke ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = dari.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > BATAS_LOKAL) throw IOException("terlalu besar")
                        ke.write(buf, 0, n)
                    }
                }
            }
        } catch (e: Exception) {
            tujuan.delete()
            return HasilSalin(null, if (total > BATAS_LOKAL) "Berkas lebih dari 5 MB, terlalu besar untuk dilampirkan." else "Gagal menyalin berkas.")
        }
        val ekstensi = nama.substringAfterLast('.', "").lowercase()
        val mime = mime0.ifEmpty { MimeTypeMap.getSingleton().getMimeTypeFromExtension(ekstensi) ?: "application/octet-stream" }
        return HasilSalin(LampiranAcara(id, LampiranAcara.JENIS_BERKAS, nama.take(120), "", mime, total, null), "")
    }

    fun adaBerkas(ctx: Context, l: LampiranAcara): Boolean = fileLampiran(ctx, l.id)?.exists() == true

    /** Intent untuk membuka dokumen dengan aplikasi lain, lewat [LampiranProvider]. Null kalau berkasnya tidak ada di HP ini. */
    fun intentBuka(ctx: Context, l: LampiranAcara): Intent? {
        if (!adaBerkas(ctx, l)) return null
        val uri = Uri.parse("content://" + LampiranProvider.OTORITAS + "/" + l.id)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, l.mime.ifEmpty { "*/*" }).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun ukuranTeks(b: Long): String = when {
        b >= 1024 * 1024 -> String.format(java.util.Locale("id", "ID"), "%.1f MB", b / 1048576.0)
        b >= 1024 -> (b / 1024).toString() + " KB"
        else -> "$b B"
    }
}
