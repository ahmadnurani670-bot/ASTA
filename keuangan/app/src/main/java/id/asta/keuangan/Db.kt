package id.asta.keuangan

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.util.Locale

/**
 * Satu berkas basis data berisi beberapa lembar (seperti sheet). Setiap pengeluaran milik satu lembar.
 * Kategori disimpan sebagai teks di tiap pengeluaran; tabel kategori hanya daftar saran.
 */
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "keuangan.db", null, 2), SumberMasuk {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE lembar(id INTEGER PRIMARY KEY AUTOINCREMENT, nama TEXT NOT NULL UNIQUE)")
        db.execSQL("CREATE TABLE kategori(id INTEGER PRIMARY KEY AUTOINCREMENT, nama TEXT NOT NULL UNIQUE)")
        db.execSQL(
            "CREATE TABLE transaksi(id INTEGER PRIMARY KEY AUTOINCREMENT, lembar_id INTEGER NOT NULL, tanggal TEXT NOT NULL, " +
                "jumlah INTEGER NOT NULL, kategori TEXT NOT NULL, catatan TEXT NOT NULL DEFAULT '', dibuat INTEGER NOT NULL, jenis INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("CREATE INDEX idx_transaksi ON transaksi(lembar_id, tanggal)")
        db.execSQL("CREATE INDEX idx_transaksi_tgl ON transaksi(tanggal)")
        db.execSQL(
            "CREATE TABLE laporan(id INTEGER PRIMARY KEY AUTOINCREMENT, jenis TEXT NOT NULL, kunci TEXT NOT NULL UNIQUE, " +
                "judul TEXT NOT NULL, teks TEXT NOT NULL, dibuat INTEGER NOT NULL)"
        )
        buatTabelBaru(db)
        db.execSQL("INSERT INTO lembar(nama) VALUES('Harian')")
        for (k in listOf("Makan", "Transportasi", "Belanja", "Tagihan", "Hiburan", "Kesehatan", "Lainnya", "Gaji", "Bonus", "Hadiah")) {
            db.execSQL("INSERT INTO kategori(nama) VALUES(?)", arrayOf<Any>(k))
        }
    }

    /** Tabel untuk transaksi berulang dan target tabungan (ada sejak versi 2). */
    private fun buatTabelBaru(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE berulang(id INTEGER PRIMARY KEY AUTOINCREMENT, lembar_id INTEGER NOT NULL, masuk INTEGER NOT NULL, jumlah INTEGER NOT NULL, " +
                "kategori TEXT NOT NULL, catatan TEXT NOT NULL DEFAULT '', mingguan INTEGER NOT NULL, hari INTEGER NOT NULL, mulai TEXT NOT NULL, terakhir TEXT)"
        )
        db.execSQL(
            "CREATE TABLE target(id INTEGER PRIMARY KEY AUTOINCREMENT, nama TEXT NOT NULL, jumlah INTEGER NOT NULL, terkumpul INTEGER NOT NULL DEFAULT 0, " +
                "dibuat TEXT NOT NULL, tenggat TEXT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, lama: Int, baru: Int) {
        if (lama < 2) {
            db.execSQL("ALTER TABLE transaksi ADD COLUMN jenis INTEGER NOT NULL DEFAULT 0")
            buatTabelBaru(db)
            for (k in listOf("Gaji", "Bonus", "Hadiah")) db.execSQL("INSERT OR IGNORE INTO kategori(nama) VALUES(?)", arrayOf<Any>(k))
        }
    }

    // ---------- lembar ----------

    fun semuaLembar(): List<Lembar> {
        val h = ArrayList<Lembar>()
        readableDatabase.rawQuery("SELECT id, nama FROM lembar ORDER BY id", null).use { c ->
            while (c.moveToNext()) h.add(Lembar(c.getLong(0), c.getString(1)))
        }
        return h
    }

    /** Kosong atau null berarti lembar pertama. Nama yang tidak ada mengembalikan null. */
    fun idLembar(nama: String?): Long? {
        val semua = semuaLembar()
        if (nama.isNullOrBlank()) return semua.firstOrNull()?.id
        val q = nama.trim().lowercase(Locale.ROOT)
        return (semua.firstOrNull { it.nama.lowercase(Locale.ROOT) == q }
            ?: semua.firstOrNull { it.nama.lowercase(Locale.ROOT).contains(q) })?.id
    }

    fun namaLembar(id: Long): String? = semuaLembar().firstOrNull { it.id == id }?.nama

    fun tambahLembar(nama: String): Boolean {
        val n = nama.trim().take(30)
        if (n.isEmpty()) return false
        val v = ContentValues()
        v.put("nama", n)
        return writableDatabase.insert("lembar", null, v) > 0
    }

    fun ubahLembar(id: Long, nama: String): Boolean {
        val n = nama.trim().take(30)
        if (n.isEmpty()) return false
        val v = ContentValues()
        v.put("nama", n)
        return try {
            writableDatabase.update("lembar", v, "id=?", arrayOf(id.toString())) > 0
        } catch (e: Exception) {
            false // nama kembar
        }
    }

    fun jumlahTransaksiLembar(id: Long): Int {
        return readableDatabase.rawQuery("SELECT COUNT(*) FROM transaksi WHERE lembar_id=?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    /** Menghapus lembar beserta isinya. Lembar terakhir tidak boleh dihapus. */
    fun hapusLembar(id: Long): Boolean {
        if (semuaLembar().size <= 1) return false
        val d = writableDatabase
        d.beginTransaction()
        try {
            d.delete("transaksi", "lembar_id=?", arrayOf(id.toString()))
            d.delete("berulang", "lembar_id=?", arrayOf(id.toString()))
            d.delete("lembar", "id=?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
        return true
    }

    // ---------- kategori ----------

    fun kategori(): List<String> {
        val h = ArrayList<String>()
        readableDatabase.rawQuery("SELECT nama FROM kategori ORDER BY nama COLLATE NOCASE", null).use { c ->
            while (c.moveToNext()) h.add(c.getString(0))
        }
        return h
    }

    /** Merapikan nama, memakai ejaan kategori yang sudah ada kalau hurufnya hanya beda besar-kecil. */
    fun bersihKategori(k: String): String {
        val t = k.trim().replace(Regex("\\s+"), " ").take(30)
        if (t.isEmpty()) return "Lainnya"
        return kategori().firstOrNull { it.equals(t, ignoreCase = true) } ?: t.replaceFirstChar { it.uppercase() }
    }

    fun tambahKategori(nama: String) {
        val n = bersihKategori(nama)
        val v = ContentValues()
        v.put("nama", n)
        writableDatabase.insertWithOnConflict("kategori", null, v, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun hapusKategori(nama: String) {
        writableDatabase.delete("kategori", "nama=?", arrayOf(nama))
    }

    // ---------- pengeluaran ----------

    private fun isi(lembarId: Long, tgl: LocalDate, jumlah: Long, kategori: String, catatan: String, masuk: Boolean): ContentValues {
        val v = ContentValues()
        v.put("jenis", if (masuk) 1 else 0)
        v.put("lembar_id", lembarId)
        v.put("tanggal", tgl.toString())
        v.put("jumlah", jumlah)
        v.put("kategori", kategori)
        v.put("catatan", catatan.trim().take(200))
        return v
    }

    fun tambah(lembarId: Long, tgl: LocalDate, jumlah: Long, kategori: String, catatan: String, masuk: Boolean = false): Long {
        val kat = bersihKategori(kategori)
        val v = isi(lembarId, tgl, jumlah, kat, catatan, masuk)
        v.put("dibuat", System.currentTimeMillis())
        val id = writableDatabase.insert("transaksi", null, v)
        if (id > 0) tambahKategori(kat)
        return id
    }

    fun ubah(id: Long, lembarId: Long, tgl: LocalDate, jumlah: Long, kategori: String, catatan: String, masuk: Boolean = false): Boolean {
        val kat = bersihKategori(kategori)
        val ok = writableDatabase.update("transaksi", isi(lembarId, tgl, jumlah, kat, catatan, masuk), "id=?", arrayOf(id.toString())) > 0
        if (ok) tambahKategori(kat)
        return ok
    }

    fun hapus(id: Long): Boolean = writableDatabase.delete("transaksi", "id=?", arrayOf(id.toString())) > 0

    private fun baca(sql: String, args: List<String>): List<Transaksi> {
        val h = ArrayList<Transaksi>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                h.add(Transaksi(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), c.getString(4), c.getString(5), c.getInt(6) == 1))
            }
        }
        return h
    }

    private val KOLOM = "SELECT id, lembar_id, tanggal, jumlah, kategori, catatan, jenis FROM transaksi"

    override fun cari(lembarId: Long?, dari: LocalDate, sampai: LocalDate): List<Transaksi> {
        val args = mutableListOf(dari.toString(), sampai.toString())
        var sql = "$KOLOM WHERE jenis = 0 AND tanggal >= ? AND tanggal <= ?"
        if (lembarId != null) {
            sql += " AND lembar_id = ?"
            args.add(lembarId.toString())
        }
        return baca("$sql ORDER BY tanggal DESC, id DESC", args)
    }

    fun terbaru(lembarId: Long, batas: Int): List<Transaksi> =
        baca("$KOLOM WHERE lembar_id = ? ORDER BY tanggal DESC, id DESC LIMIT $batas", listOf(lembarId.toString()))

    fun semuaUrut(lembarId: Long): List<Transaksi> =
        baca("$KOLOM WHERE jenis = 0 AND lembar_id = ? ORDER BY tanggal ASC, id ASC", listOf(lembarId.toString()))

    override fun total(lembarId: Long?, dari: LocalDate, sampai: LocalDate): Long = jumlahJenis(0, lembarId, dari, sampai)

    override fun totalMasuk(lembarId: Long?, dari: LocalDate, sampai: LocalDate): Long = jumlahJenis(1, lembarId, dari, sampai)

    private fun jumlahJenis(jenis: Int, lembarId: Long?, dari: LocalDate, sampai: LocalDate): Long {
        val args = mutableListOf(dari.toString(), sampai.toString())
        var sql = "SELECT COALESCE(SUM(jumlah), 0) FROM transaksi WHERE jenis = $jenis AND tanggal >= ? AND tanggal <= ?"
        if (lembarId != null) {
            sql += " AND lembar_id = ?"
            args.add(lembarId.toString())
        }
        return readableDatabase.rawQuery(sql, args.toTypedArray()).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }

    fun hitungTransaksi(dari: LocalDate, sampai: LocalDate): Int {
        return readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM transaksi WHERE jenis = 0 AND tanggal >= ? AND tanggal <= ?",
            arrayOf(dari.toString(), sampai.toString()),
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    // ---------- transaksi berulang ----------

    fun semuaBerulang(): List<Berulang> {
        val h = ArrayList<Berulang>()
        readableDatabase.rawQuery("SELECT id, lembar_id, masuk, jumlah, kategori, catatan, mingguan, hari, mulai, terakhir FROM berulang ORDER BY id", null).use { c ->
            while (c.moveToNext()) {
                h.add(Berulang(c.getLong(0), c.getLong(1), c.getInt(2) == 1, c.getLong(3), c.getString(4), c.getString(5), c.getInt(6) == 1, c.getInt(7),
                    LocalDate.parse(c.getString(8)), if (c.isNull(9)) null else LocalDate.parse(c.getString(9))))
            }
        }
        return h
    }

    fun tambahBerulang(lembarId: Long, masuk: Boolean, jumlah: Long, kategori: String, catatan: String, mingguan: Boolean, hari: Int, mulai: LocalDate): Long {
        val kat = bersihKategori(kategori)
        val v = ContentValues()
        v.put("lembar_id", lembarId)
        v.put("masuk", if (masuk) 1 else 0)
        v.put("jumlah", jumlah)
        v.put("kategori", kat)
        v.put("catatan", catatan.trim().take(200))
        v.put("mingguan", if (mingguan) 1 else 0)
        v.put("hari", hari)
        v.put("mulai", mulai.toString())
        val id = writableDatabase.insert("berulang", null, v)
        if (id > 0) tambahKategori(kat)
        return id
    }

    fun hapusBerulang(id: Long): Boolean = writableDatabase.delete("berulang", "id=?", arrayOf(id.toString())) > 0

    /**
     * Mencatat semua transaksi berulang yang sudah jatuh tempo dan belum tercatat. Aman dipanggil berkali-kali: tanggal terakhir
     * disimpan dalam transaksi yang sama dengan pencatatannya. Mengembalikan jumlah transaksi yang dibuat.
     */
    fun jalankanBerulang(hariIni: LocalDate = LocalDate.now()): Int {
        var dibuat = 0
        val lembar = semuaLembar().map { it.id }.toSet()
        for (b in semuaBerulang()) {
            if (b.lembarId !in lembar) continue
            val tunda = Ulang.tertunda(b, hariIni)
            if (tunda.isEmpty()) continue
            val d = writableDatabase
            d.beginTransaction()
            try {
                for (t in tunda) {
                    val v = isi(b.lembarId, t, b.jumlah, b.kategori, b.catatan, b.masuk)
                    v.put("dibuat", System.currentTimeMillis())
                    d.insert("transaksi", null, v)
                    dibuat++
                }
                val u = ContentValues()
                u.put("terakhir", tunda.last().toString())
                d.update("berulang", u, "id=?", arrayOf(b.id.toString()))
                d.setTransactionSuccessful()
            } finally {
                d.endTransaction()
            }
        }
        return dibuat
    }

    // ---------- target tabungan ----------

    fun semuaTarget(): List<Target> {
        val h = ArrayList<Target>()
        readableDatabase.rawQuery("SELECT id, nama, jumlah, terkumpul, dibuat, tenggat FROM target ORDER BY id", null).use { c ->
            while (c.moveToNext()) {
                h.add(Target(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), LocalDate.parse(c.getString(4)), if (c.isNull(5)) null else LocalDate.parse(c.getString(5))))
            }
        }
        return h
    }

    fun tambahTarget(nama: String, jumlah: Long, tenggat: LocalDate?): Long {
        val v = ContentValues()
        v.put("nama", nama.trim().take(40))
        v.put("jumlah", jumlah)
        v.put("dibuat", LocalDate.now().toString())
        if (tenggat != null) v.put("tenggat", tenggat.toString())
        return writableDatabase.insert("target", null, v)
    }

    /** Menambah (atau, bila negatif, mengurangi) tabungan pada target. Hasilnya tidak pernah di bawah nol. */
    fun setor(id: Long, jumlah: Long): Boolean {
        val d = writableDatabase
        val lama = d.rawQuery("SELECT terkumpul FROM target WHERE id=?", arrayOf(id.toString())).use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
        if (lama < 0) return false
        val v = ContentValues()
        v.put("terkumpul", maxOf(0L, lama + jumlah))
        return d.update("target", v, "id=?", arrayOf(id.toString())) > 0
    }

    fun hapusTarget(id: Long): Boolean = writableDatabase.delete("target", "id=?", arrayOf(id.toString())) > 0

    /** Mencari target menurut nomor atau nama (boleh sebagian). */
    fun cariTarget(kunci: String): Target? {
        val semua = semuaTarget()
        val k = kunci.trim().removePrefix("#")
        k.toLongOrNull()?.let { n -> semua.firstOrNull { it.id == n }?.let { return it } }
        val q = k.lowercase(Locale.ROOT)
        return semua.firstOrNull { it.nama.lowercase(Locale.ROOT) == q } ?: semua.firstOrNull { it.nama.lowercase(Locale.ROOT).contains(q) }
    }

    // ---------- laporan otomatis ----------

    fun adaLaporan(kunci: String): Boolean {
        return readableDatabase.rawQuery("SELECT 1 FROM laporan WHERE kunci=?", arrayOf(kunci)).use { c -> c.moveToFirst() }
    }

    /** True hanya untuk yang pertama menyimpan, jadi pemanggil ganda tidak mengirim notifikasi dua kali. */
    fun simpanLaporan(jenis: String, kunci: String, judul: String, teks: String): Boolean {
        val v = ContentValues()
        v.put("jenis", jenis)
        v.put("kunci", kunci)
        v.put("judul", judul)
        v.put("teks", teks)
        v.put("dibuat", System.currentTimeMillis())
        return writableDatabase.insertWithOnConflict("laporan", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun laporanTersimpan(): List<LaporanTersimpan> {
        val h = ArrayList<LaporanTersimpan>()
        readableDatabase.rawQuery("SELECT id, jenis, kunci, judul, teks, dibuat FROM laporan ORDER BY dibuat DESC LIMIT 50", null).use { c ->
            while (c.moveToNext()) h.add(LaporanTersimpan(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getLong(5)))
        }
        return h
    }

    companion object {
        @Volatile private var contoh: Db? = null

        fun dapat(ctx: Context): Db = contoh ?: synchronized(this) {
            contoh ?: Db(ctx.applicationContext).also { contoh = it }
        }
    }
}
