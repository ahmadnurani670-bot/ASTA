package id.asta.kebiasaan

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

/**
 * Basis data kebiasaan (SQLite, di HP ini saja). Tanggal disimpan sebagai nomor hari (epoch day).
 * Tabel: kebiasaan, centang (satu baris per kebiasaan per hari yang dicentang), catatan_hari (satu catatan per tanggal).
 * Setiap perubahan memasang ulang pengingat.
 */
class Db private constructor(private val app: Context) : SQLiteOpenHelper(app, "kebiasaan.db", null, 1) {
    companion object {
        @Volatile private var contoh: Db? = null

        fun dapat(ctx: Context): Db = contoh ?: synchronized(this) {
            contoh ?: Db(ctx.applicationContext).also { contoh = it }
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE kebiasaan (id INTEGER PRIMARY KEY AUTOINCREMENT, nama TEXT NOT NULL, kategori TEXT NOT NULL, jenis INTEGER NOT NULL, " +
                "hari_mask INTEGER NOT NULL, kuota INTEGER NOT NULL, jam_menit INTEGER NOT NULL, mulai INTEGER NOT NULL, berhenti INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE centang (id_kebiasaan INTEGER NOT NULL REFERENCES kebiasaan(id) ON DELETE CASCADE, tanggal INTEGER NOT NULL, " +
                "PRIMARY KEY (id_kebiasaan, tanggal))",
        )
        db.execSQL("CREATE TABLE catatan_hari (tanggal INTEGER PRIMARY KEY, teks TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, lama: Int, baru: Int) {}

    private fun jenisKe(n: Int): Jenis = Jenis.values().getOrElse(n) { Jenis.HARIAN }

    fun semua(): List<Kebiasaan> {
        val hasil = ArrayList<Kebiasaan>()
        readableDatabase.rawQuery(
            "SELECT id, nama, kategori, jenis, hari_mask, kuota, jam_menit, mulai, berhenti FROM kebiasaan ORDER BY id", null,
        ).use { c ->
            while (c.moveToNext()) {
                val berhenti = c.getLong(8)
                hasil.add(
                    Kebiasaan(
                        c.getInt(0), c.getString(1), c.getString(2), jenisKe(c.getInt(3)), c.getInt(4), c.getInt(5), c.getInt(6),
                        LocalDate.ofEpochDay(c.getLong(7)), if (berhenti < 0) null else LocalDate.ofEpochDay(berhenti),
                    ),
                )
            }
        }
        return hasil
    }

    fun cari(id: Int): Kebiasaan? = semua().firstOrNull { it.id == id }

    /** Mencari menurut nomor atau nama (persis dulu, lalu mengandung). Hasil: kebiasaan, atau pesan galat. */
    fun temukan(kunci: String): Pair<Kebiasaan?, String?> {
        val t = kunci.trim().removePrefix("#")
        if (t.isEmpty()) return null to "Nama atau nomor kebiasaan kosong."
        val semua = semua()
        t.toIntOrNull()?.let { n -> semua.firstOrNull { it.id == n }?.let { return it to null } }
        val aktif = semua.filter { it.berhenti == null }
        val rendah = t.lowercase()
        aktif.firstOrNull { it.nama.lowercase() == rendah }?.let { return it to null }
        val mirip = aktif.filter { it.nama.lowercase().contains(rendah) }
        if (mirip.size == 1) return mirip[0] to null
        if (mirip.size > 1) return null to "Ada beberapa kebiasaan yang cocok, sebutkan nomornya: " + mirip.take(5).joinToString("; ") { "#" + it.id + " " + it.nama }
        return null to "Tidak ada kebiasaan bernama \"" + t + "\"."
    }

    fun tambah(nama: String, kategori: String, jenis: Jenis, mask: Int, kuota: Int, jamMenit: Int, mulai: LocalDate): Int {
        val v = ContentValues()
        v.put("nama", Aturan.rapikanNama(nama))
        v.put("kategori", Aturan.rapikanKategori(kategori))
        v.put("jenis", jenis.ordinal)
        v.put("hari_mask", if (jenis == Jenis.HARI) mask else Aturan.SEMUA_HARI)
        v.put("kuota", kuota.coerceIn(1, 7))
        v.put("jam_menit", jamMenit)
        v.put("mulai", mulai.toEpochDay())
        v.put("berhenti", -1L)
        val id = writableDatabase.insert("kebiasaan", null, v).toInt()
        Pengingat.pasang(app)
        return id
    }

    fun ubah(k: Kebiasaan) {
        val v = ContentValues()
        v.put("nama", Aturan.rapikanNama(k.nama))
        v.put("kategori", Aturan.rapikanKategori(k.kategori))
        v.put("jenis", k.jenis.ordinal)
        v.put("hari_mask", if (k.jenis == Jenis.HARI) k.hariMask else Aturan.SEMUA_HARI)
        v.put("kuota", k.kuota.coerceIn(1, 7))
        v.put("jam_menit", k.jamMenit)
        v.put("berhenti", k.berhenti?.toEpochDay() ?: -1L)
        writableDatabase.update("kebiasaan", v, "id=?", arrayOf(k.id.toString()))
        Pengingat.pasang(app)
    }

    /** Mengarsipkan (berhenti mulai [tgl], riwayat tetap) atau mengaktifkan lagi bila [tgl] null. */
    fun arsipkan(id: Int, tgl: LocalDate?) {
        val v = ContentValues()
        v.put("berhenti", tgl?.toEpochDay() ?: -1L)
        writableDatabase.update("kebiasaan", v, "id=?", arrayOf(id.toString()))
        Pengingat.pasang(app)
    }

    fun hapus(id: Int): Boolean {
        val n = writableDatabase.delete("kebiasaan", "id=?", arrayOf(id.toString()))
        Pengingat.pasang(app)
        return n > 0
    }

    // ---------- centang ----------

    fun centang(): Map<Int, Set<LocalDate>> {
        val peta = HashMap<Int, MutableSet<LocalDate>>()
        readableDatabase.rawQuery("SELECT id_kebiasaan, tanggal FROM centang", null).use { c ->
            while (c.moveToNext()) peta.getOrPut(c.getInt(0)) { HashSet() }.add(LocalDate.ofEpochDay(c.getLong(1)))
        }
        return peta
    }

    fun setCentang(id: Int, tgl: LocalDate, ada: Boolean) {
        if (ada) {
            val v = ContentValues()
            v.put("id_kebiasaan", id)
            v.put("tanggal", tgl.toEpochDay())
            writableDatabase.insertWithOnConflict("centang", null, v, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            writableDatabase.delete("centang", "id_kebiasaan=? AND tanggal=?", arrayOf(id.toString(), tgl.toEpochDay().toString()))
        }
        Pengingat.pasang(app)
    }

    // ---------- catatan harian ----------

    fun catatan(tgl: LocalDate): String {
        var hasil = ""
        readableDatabase.rawQuery("SELECT teks FROM catatan_hari WHERE tanggal=?", arrayOf(tgl.toEpochDay().toString())).use { c ->
            if (c.moveToFirst()) hasil = c.getString(0)
        }
        return hasil
    }

    fun simpanCatatan(tgl: LocalDate, teks: String) {
        val bersih = teks.trim().take(Aturan.MAKS_CATATAN)
        if (bersih.isEmpty()) {
            writableDatabase.delete("catatan_hari", "tanggal=?", arrayOf(tgl.toEpochDay().toString()))
            return
        }
        val v = ContentValues()
        v.put("tanggal", tgl.toEpochDay())
        v.put("teks", bersih)
        writableDatabase.insertWithOnConflict("catatan_hari", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Menambah kalimat di akhir catatan hari itu (dipisah baris baru). */
    fun tambahCatatan(tgl: LocalDate, teks: String) {
        val lama = catatan(tgl)
        simpanCatatan(tgl, if (lama.isBlank()) teks else lama.trimEnd() + "\n" + teks.trim())
    }

    fun catatanTerakhir(n: Int): List<Pair<LocalDate, String>> {
        val hasil = ArrayList<Pair<LocalDate, String>>()
        readableDatabase.rawQuery("SELECT tanggal, teks FROM catatan_hari ORDER BY tanggal DESC LIMIT " + n, null).use { c ->
            while (c.moveToNext()) hasil.add(LocalDate.ofEpochDay(c.getLong(0)) to c.getString(1))
        }
        return hasil
    }

    fun kategoriAda(): List<String> =
        (Aturan.KATEGORI_BAWAAN + semua().map { it.kategori }.filter { it.isNotBlank() }).distinct()
}
