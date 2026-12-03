package id.asta.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Memori jangka panjang Asta. Dua tabel sesuai rancangan: pengguna dan memori_riwayat.
 * Tersimpan hanya di HP ini (memori.db) dan tidak ikut sinkronisasi antar HP.
 */
class MemoriDb(ctx: Context) : SQLiteOpenHelper(ctx, "memori.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE pengguna (id_pengguna INTEGER PRIMARY KEY AUTOINCREMENT, nama TEXT NOT NULL, dibuat_pada INTEGER NOT NULL)")
        db.execSQL(
            "CREATE TABLE memori_riwayat (id_memori INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "id_pengguna INTEGER NOT NULL REFERENCES pengguna(id_pengguna) ON DELETE CASCADE, " +
                "kategori TEXT NOT NULL, isi_memori TEXT NOT NULL, tanggal_simpan INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX idx_memori_tanggal ON memori_riwayat(id_pengguna, tanggal_simpan)")
        db.execSQL("CREATE INDEX idx_memori_kategori ON memori_riwayat(id_pengguna, kategori)")
    }

    override fun onUpgrade(db: SQLiteDatabase, lama: Int, baru: Int) {}
}

object Memori {
    private const val MAKS_DIMUAT = 3000
    private const val SALURAN = "memori"
    private const val ID_JOB = 7101
    private const val FOLDER = "Asta Memori"
    private val kunci = Any()
    private var db: MemoriDb? = null

    private val zona: ZoneId get() = ZoneId.systemDefault()

    private fun buka(ctx: Context): MemoriDb = synchronized(kunci) {
        db ?: MemoriDb(ctx.applicationContext).also { db = it }
    }

    /** Baris pengguna tunggal; namanya mengikuti setelan nama. */
    private fun idPengguna(ctx: Context, d: SQLiteDatabase): Long {
        val nama = Setelan.teks(ctx, "nama").ifBlank { "Pengguna" }
        var id = -1L
        var namaLama = ""
        d.rawQuery("SELECT id_pengguna, nama FROM pengguna ORDER BY id_pengguna LIMIT 1", null).use { c ->
            if (c.moveToFirst()) {
                id = c.getLong(0)
                namaLama = c.getString(1)
            }
        }
        if (id >= 0) {
            if (namaLama != nama) {
                val u = ContentValues()
                u.put("nama", nama)
                d.update("pengguna", u, "id_pengguna=?", arrayOf(id.toString()))
            }
            return id
        }
        val v = ContentValues()
        v.put("nama", nama)
        v.put("dibuat_pada", System.currentTimeMillis())
        return d.insertOrThrow("pengguna", null, v)
    }

    private fun namaPengguna(ctx: Context): String = Setelan.teks(ctx, "nama")

    /** Semua memori, yang terbaru dulu (dibatasi supaya ringan). */
    fun semua(ctx: Context): List<Ingatan> {
        val d = buka(ctx).writableDatabase
        val idp = idPengguna(ctx, d)
        val hasil = ArrayList<Ingatan>()
        d.rawQuery(
            "SELECT id_memori, id_pengguna, kategori, isi_memori, tanggal_simpan FROM memori_riwayat WHERE id_pengguna=? ORDER BY tanggal_simpan DESC, id_memori DESC LIMIT " + MAKS_DIMUAT,
            arrayOf(idp.toString()),
        ).use { c ->
            while (c.moveToNext()) hasil.add(Ingatan(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getLong(4)))
        }
        return hasil
    }

    fun cari(ctx: Context, id: Long): Ingatan? = semua(ctx).firstOrNull { it.id == id }

    class Hasil(val ok: Boolean, val pesan: String, val ingatan: Ingatan? = null)

    fun simpan(ctx: Context, kategori: String, isi: String): Hasil {
        val kat = MemoriAturan.rapikanKategori(kategori)
        val teks = MemoriAturan.rapikanIsi(isi)
        MemoriAturan.alasanDitolak(teks)?.let { return Hasil(false, it) }
        val ada = MemoriAturan.kembar(semua(ctx), kat, teks)
        if (ada != null) return Hasil(false, "Memori yang sama sudah tersimpan (#" + ada.id + ").", ada)
        return try {
            val d = buka(ctx).writableDatabase
            val v = ContentValues()
            v.put("id_pengguna", idPengguna(ctx, d))
            v.put("kategori", kat)
            v.put("isi_memori", teks)
            v.put("tanggal_simpan", System.currentTimeMillis())
            val id = d.insertOrThrow("memori_riwayat", null, v)
            Hasil(true, "Memori #$id disimpan.", cari(ctx, id))
        } catch (e: Exception) {
            Hasil(false, "Gagal menyimpan memori.")
        }
    }

    fun ubah(ctx: Context, id: Long, kategori: String, isi: String): Hasil {
        val lama = cari(ctx, id) ?: return Hasil(false, "Memori tidak ditemukan.")
        val kat = if (kategori.isBlank()) lama.kategori else MemoriAturan.rapikanKategori(kategori)
        val teks = if (isi.isBlank()) lama.isi else MemoriAturan.rapikanIsi(isi)
        MemoriAturan.alasanDitolak(teks)?.let { return Hasil(false, it) }
        return try {
            val v = ContentValues()
            v.put("kategori", kat)
            v.put("isi_memori", teks)
            buka(ctx).writableDatabase.update("memori_riwayat", v, "id_memori=?", arrayOf(id.toString()))
            Hasil(true, "Memori #$id diperbarui.", cari(ctx, id))
        } catch (e: Exception) {
            Hasil(false, "Gagal memperbarui memori.")
        }
    }

    /** Menghapus satu memori dan mengembalikan salinannya (untuk urungkan). */
    fun hapus(ctx: Context, id: Long): Ingatan? {
        val lama = cari(ctx, id) ?: return null
        buka(ctx).writableDatabase.delete("memori_riwayat", "id_memori=?", arrayOf(id.toString()))
        return lama
    }

    /** Memasukkan kembali memori yang dihapus dengan nomor dan tanggal aslinya. */
    fun pulihkan(ctx: Context, i: Ingatan) {
        try {
            val d = buka(ctx).writableDatabase
            val v = ContentValues()
            v.put("id_memori", i.id)
            v.put("id_pengguna", idPengguna(ctx, d))
            v.put("kategori", i.kategori)
            v.put("isi_memori", i.isi)
            v.put("tanggal_simpan", i.tanggal)
            d.insertWithOnConflict("memori_riwayat", null, v, SQLiteDatabase.CONFLICT_IGNORE)
        } catch (e: Exception) {
            // tidak ada yang bisa dilakukan; memori tetap terhapus
        }
    }

    fun kategoriAda(ctx: Context): List<String> = semua(ctx).map { it.kategori }.distinct().sorted()

    /** Teks konteks untuk Gemini: memori yang terkait dengan ucapan pengguna. Kosong kalau tidak ada. */
    fun konteks(ctx: Context, ucapan: String): String = try {
        MemoriAturan.konteks(MemoriAturan.terkait(semua(ctx), ucapan), zona)
    } catch (e: Exception) {
        ""
    }

    fun cariTeks(ctx: Context, kata: String, kategori: String, maks: Int = 10): String {
        val daftar = semua(ctx)
        val kat = if (kategori.isBlank()) null else MemoriAturan.rapikanKategori(kategori)
        val saring = if (kat == null) daftar else daftar.filter { it.kategori.equals(kat, ignoreCase = true) }
        val kuncinya = MemoriAturan.kataKunci(kata)
        val hasil = if (kuncinya.isEmpty()) saring.take(maks) else
            saring.map { it to MemoriAturan.skor(it, kuncinya) }.filter { it.second > 0 }
                .sortedWith(compareByDescending<Pair<Ingatan, Int>> { it.second }.thenByDescending { it.first.tanggal })
                .take(maks).map { it.first }
        if (hasil.isEmpty()) return "Tidak ada memori yang cocok."
        return hasil.joinToString("\n") { "#" + it.id + " [" + it.kategori + ", " + MemoriAturan.tanggalSingkat(it.tanggal, zona) + "] " + it.isi.replace('\n', ' ') }
    }

    // ---------- ekspor ----------

    class HasilEkspor(val ok: Boolean, val pesan: String, val nama: String = "")

    private fun tulisBerkas(ctx: Context, nama: String, isi: String): HasilEkspor {
        val bytes = isi.toByteArray(Charsets.UTF_8)
        if (Build.VERSION.SDK_INT >= 29) {
            val r = ctx.contentResolver
            val jalur = "Download/$FOLDER/"
            // Arsip bulan yang sama ditimpa: hapus dulu berkas milik Asta dengan nama yang sama.
            try {
                r.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID),
                    MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + "=?", arrayOf(nama, jalur), null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        r.delete(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), null, null)
                    }
                }
            } catch (e: Exception) {
                // berkas lama mungkin bukan milik Asta; sistem akan memberi nama baru
            }
            val v = ContentValues()
            v.put(MediaStore.Downloads.DISPLAY_NAME, nama)
            v.put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            v.put(MediaStore.Downloads.RELATIVE_PATH, jalur)
            val uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return HasilEkspor(false, "Gagal membuat berkas.")
            return try {
                r.openOutputStream(uri)?.use { it.write(bytes) }
                HasilEkspor(true, "Tersimpan di Unduhan/$FOLDER.", nama)
            } catch (e: Exception) {
                r.delete(uri, null, null)
                HasilEkspor(false, "Gagal menulis berkas.")
            }
        }
        val folder = ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: return HasilEkspor(false, "Penyimpanan tidak tersedia.")
        return try {
            folder.mkdirs()
            val f = File(folder, nama)
            f.writeBytes(bytes)
            HasilEkspor(true, "Tersimpan di " + f.absolutePath + ".", nama)
        } catch (e: Exception) {
            HasilEkspor(false, "Gagal menulis berkas.")
        }
    }

    private fun prefArsip(ctx: Context) = ctx.getSharedPreferences("memori_arsip", Context.MODE_PRIVATE)

    private fun sudahDiarsipkan(ctx: Context): Set<String> = prefArsip(ctx).getStringSet("bulan", emptySet()) ?: emptySet()

    private fun tandai(ctx: Context, b: YearMonth) {
        val baru = HashSet(sudahDiarsipkan(ctx))
        baru.add(MemoriAturan.kunciBulan(b))
        prefArsip(ctx).edit().putStringSet("bulan", baru).apply()
    }

    /** Ekspor satu bulan ke satu berkas .txt. Bulan berjalan boleh diekspor manual; tanda arsip hanya dipasang untuk bulan yang sudah berakhir. */
    fun eksporBulan(ctx: Context, b: YearMonth): HasilEkspor {
        val daftar = semua(ctx).filter { MemoriAturan.bulanDari(it, zona) == b }
        if (daftar.isEmpty()) return HasilEkspor(false, "Tidak ada memori pada " + MemoriAturan.kunciBulan(b) + ".")
        val teks = MemoriAturan.teksEkspor(namaPengguna(ctx), b, daftar, zona, System.currentTimeMillis())
        val h = tulisBerkas(ctx, MemoriAturan.namaBerkas(b), teks)
        if (h.ok && b.isBefore(YearMonth.now())) tandai(ctx, b)
        return h
    }

    fun eksporSemua(ctx: Context): HasilEkspor {
        val daftar = semua(ctx)
        if (daftar.isEmpty()) return HasilEkspor(false, "Belum ada memori untuk diekspor.")
        val teks = MemoriAturan.teksEksporSemua(namaPengguna(ctx), daftar, zona, System.currentTimeMillis())
        return tulisBerkas(ctx, "Memori_Asta_semua.txt", teks)
    }

    /** Mengarsipkan setiap bulan yang sudah berakhir dan belum diarsipkan. Mengembalikan nama berkas yang dibuat. */
    fun arsipkanBulanLalu(ctx: Context): List<String> {
        val daftar = semua(ctx)
        val berisi = daftar.map { MemoriAturan.bulanDari(it, zona) }.toSet()
        val perlu = MemoriAturan.bulanPerluArsip(berisi, sudahDiarsipkan(ctx), LocalDate.now(zona))
        val dibuat = ArrayList<String>()
        for (b in perlu) {
            val h = eksporBulan(ctx, b)
            if (h.ok) dibuat.add(h.nama)
        }
        if (dibuat.isNotEmpty()) beritahu(ctx, dibuat)
        return dibuat
    }

    private fun beritahu(ctx: Context, nama: List<String>) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(SALURAN, "Arsip memori", NotificationManager.IMPORTANCE_DEFAULT))
            val i = Intent(ctx, MemoriActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(ctx, 7102, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val isi = (if (nama.size == 1) "Arsip " + nama[0] else nama.size.toString() + " arsip bulanan") + " tersimpan di Unduhan/" + FOLDER + "."
            val n = Notification.Builder(ctx, SALURAN)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Arsip memori Asta")
                .setContentText(isi)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(7103, n)
        } catch (e: Exception) {
            // izin notifikasi ditolak: arsip tetap tersimpan
        }
    }

    fun jadwalkan(ctx: Context) {
        try {
            val js = ctx.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(ID_JOB) != null) return
            val info = JobInfo.Builder(ID_JOB, ComponentName(ctx, MemoriJob::class.java))
                .setPeriodic(12 * 60 * 60 * 1000L)
                .setPersisted(true)
                .build()
            js.schedule(info)
        } catch (e: Exception) {
            // penjadwalan gagal tidak boleh membuat aplikasi macet; arsip juga dicek tiap layar Memori dibuka
        }
    }
}

/** Dijalankan sistem kira-kira dua kali sehari; mengarsipkan bulan yang baru berakhir. */
class MemoriJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            try {
                Memori.arsipkanBulanLalu(applicationContext)
            } catch (e: Exception) {
                // dicoba lagi pada jadwal berikutnya
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}
