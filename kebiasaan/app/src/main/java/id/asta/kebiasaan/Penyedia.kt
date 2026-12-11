package id.asta.kebiasaan

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import java.time.LocalDate

/**
 * Pintu data untuk Asta, lewat ContentResolver.call(). Tidak ada tabel yang dibuka; semua permintaan berupa perintah bernama
 * dan jawabannya teks siap baca. Hanya Asta (paket id.asta.app dengan tanda tangan yang sama) yang dilayani; pemeriksaan
 * dilakukan di sini, bukan lewat izin manifes, supaya bekerja berapa pun urutan pemasangan kedua aplikasi.
 *
 * Perintah: hari_ini, daftar, centang, tambah, streak, statistik, catatan. Semua parameter berupa String.
 * Jawaban: ok (Boolean), teks (String), id (Long, hanya untuk tambah dan centang).
 */
class Penyedia : ContentProvider() {
    companion object {
        const val PAKET_ASTA = "id.asta.app"
    }

    override fun onCreate(): Boolean = true
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun diizinkan(): Boolean {
        val ctx = context ?: return false
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid()) return true
        val pm = ctx.packageManager
        val paket = pm.getPackagesForUid(uid) ?: return false
        if (PAKET_ASTA !in paket) return false
        return pm.checkSignatures(uid, Process.myUid()) == PackageManager.SIGNATURE_MATCH
    }

    private fun galat(pesan: String): Bundle {
        val b = Bundle()
        b.putBoolean("ok", false)
        b.putString("teks", pesan)
        return b
    }

    private fun sukses(teks: String, id: Long = 0L): Bundle {
        val b = Bundle()
        b.putBoolean("ok", true)
        b.putString("teks", teks)
        b.putLong("id", id)
        return b
    }

    private fun tanggal(s: String?, bawaan: LocalDate): LocalDate? {
        val t = s?.trim()?.lowercase() ?: ""
        return when (t) {
            "" , "hari ini" -> bawaan
            "kemarin" -> bawaan.minusDays(1)
            "besok" -> bawaan.plusDays(1)
            else -> try { LocalDate.parse(t.take(10)) } catch (e: Exception) { null }
        }
    }

    private fun ya(s: String?): Boolean = (s ?: "").trim().lowercase() in listOf("ya", "true", "iya", "y", "1")

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return galat("Aplikasi belum siap.")
        if (!diizinkan()) return galat("Akses ditolak: hanya Asta yang boleh membaca data ini.")
        val e = extras ?: Bundle()
        val db = Db.dapat(ctx)
        val hariIni = LocalDate.now()
        return try {
            when (method) {
                "hari_ini" -> {
                    val tgl = tanggal(e.getString("tanggal"), hariIni) ?: return galat("Format tanggal salah, pakai yyyy-MM-dd.")
                    sukses(Laporan.hariIni(db.semua(), db.centang(), tgl, hariIni))
                }
                "daftar" -> {
                    val semua = db.semua()
                    if (semua.isEmpty()) sukses("Belum ada kebiasaan.")
                    else sukses(semua.joinToString("\n") { "#" + it.id + " " + it.nama + " (" + (it.kategori.ifBlank { "tanpa kategori" }) + "), " + Aturan.jadwalTeks(it) +
                        (if (it.jamMenit >= 0) ", pengingat " + Aturan.jamTeks(it.jamMenit) else "") + (if (it.berhenti != null) " [diarsipkan]" else "") })
                }
                "centang" -> centang(db, e, hariIni)
                "tambah" -> tambah(db, e, hariIni)
                "streak" -> streak(db, e, hariIni)
                "statistik" -> {
                    val hari = when ((e.getString("periode") ?: "").trim().lowercase()) { "", "minggu" -> 7; "bulan" -> 30; else -> return galat("Periode tidak dikenal. Pilih minggu atau bulan.") }
                    sukses(Laporan.statistik(db.semua(), db.centang(), hariIni, hari))
                }
                "catatan" -> catatan(db, e, hariIni)
                else -> galat("Perintah tidak dikenal: $method")
            }
        } catch (x: Exception) {
            galat("Gagal: " + (x.message ?: x.javaClass.simpleName))
        }
    }

    private fun centang(db: Db, e: Bundle, hariIni: LocalDate): Bundle {
        val (k, salah) = db.temukan(e.getString("kebiasaan") ?: "")
        if (k == null) return galat(salah ?: "Kebiasaan tidak ditemukan.")
        val tgl = tanggal(e.getString("tanggal"), hariIni) ?: return galat("Format tanggal salah, pakai yyyy-MM-dd.")
        if (tgl.isAfter(hariIni)) return galat("Tanggal belum tiba, jadi belum bisa dicentang.")
        if (!Aturan.aktif(k, tgl)) return galat("Kebiasaan \"" + k.nama + "\" belum atau tidak lagi berlaku pada tanggal itu.")
        val selesai = e.getString("selesai").let { it.isNullOrBlank() || ya(it) }
        val sudah = tgl in (db.centang()[k.id] ?: emptySet())
        if (sudah == selesai) return sukses("\"" + k.nama + "\" memang sudah " + (if (selesai) "dicentang" else "belum dicentang") + " pada $tgl.", k.id.toLong())
        db.setCentang(k.id, tgl, selesai)
        val c = db.centang()[k.id] ?: emptySet()
        val s = Aturan.streak(k, c, hariIni)
        val ringkas = Aturan.hari(db.semua(), db.centang(), tgl)
        val teks = (if (selesai) "\"" + k.nama + "\" dicentang" else "Centang \"" + k.nama + "\" dibatalkan") + " pada " + (if (tgl == hariIni) "hari ini" else tgl.toString()) + ". " +
            Aturan.streakTeks(s).replaceFirstChar { it.uppercase() } + (if (s.terpanjang > s.sekarang) " (terpanjang " + s.terpanjang + " " + s.satuan + ")" else "") + ". " +
            ringkas.selesai + " dari " + ringkas.jadwal + " kebiasaan selesai pada hari itu."
        return sukses(teks, k.id.toLong())
    }

    private fun tambah(db: Db, e: Bundle, hariIni: LocalDate): Bundle {
        val nama = Aturan.rapikanNama(e.getString("nama") ?: "")
        if (nama.isEmpty()) return galat("Nama kebiasaan kosong.")
        if (db.semua().any { it.berhenti == null && it.nama.equals(nama, ignoreCase = true) }) return galat("Kebiasaan \"" + nama + "\" sudah ada.")
        val hari = e.getString("hari") ?: ""
        val kuota = e.getString("kuota")?.trim()?.toIntOrNull()
        val jenis: Jenis
        var mask = Aturan.SEMUA_HARI
        if (kuota != null) {
            if (kuota !in 1..7) return galat("Kuota mingguan harus antara 1 dan 7.")
            jenis = Jenis.KUOTA
        } else if (hari.isNotBlank()) {
            mask = Aturan.bacaHari(hari) ?: return galat("Hari tidak dikenali. Contoh: senin rabu jumat, hari kerja, akhir pekan.")
            jenis = if (mask == Aturan.SEMUA_HARI) Jenis.HARIAN else Jenis.HARI
        } else jenis = Jenis.HARIAN
        val jam = Aturan.bacaJam(e.getString("jam") ?: "") ?: return galat("Jam pengingat tidak dikenali. Contoh: 07.30.")
        val id = db.tambah(nama, e.getString("kategori") ?: "", jenis, mask, kuota ?: 3, jam, hariIni)
        if (id <= 0) return galat("Gagal menyimpan kebiasaan.")
        val k = db.cari(id)
        return sukses("Kebiasaan #" + id + " \"" + nama + "\" dibuat: " + (k?.let { Aturan.jadwalTeks(it) } ?: "") + (if (jam >= 0) ", pengingat " + Aturan.jamTeks(jam) else ", tanpa pengingat") + ".", id.toLong())
    }

    private fun streak(db: Db, e: Bundle, hariIni: LocalDate): Bundle {
        val kunci = e.getString("kebiasaan") ?: ""
        val centang = db.centang()
        if (kunci.isBlank()) {
            val aktif = db.semua().filter { it.berhenti == null }
            if (aktif.isEmpty()) return sukses("Belum ada kebiasaan.")
            return sukses(aktif.joinToString("\n") { k -> val s = Aturan.streak(k, centang[k.id] ?: emptySet(), hariIni); k.nama + ": " + Aturan.streakTeks(s) + " (terpanjang " + s.terpanjang + " " + s.satuan + ")" })
        }
        val (k, salah) = db.temukan(kunci)
        if (k == null) return galat(salah ?: "Kebiasaan tidak ditemukan.")
        val s = Aturan.streak(k, centang[k.id] ?: emptySet(), hariIni)
        val persen = Aturan.persenKebiasaan(k, centang[k.id] ?: emptySet(), hariIni)
        return sukses(k.nama + ": " + Aturan.streakTeks(s) + ", terpanjang " + s.terpanjang + " " + s.satuan + (persen?.let { ", keberhasilan 30 hari terakhir $it%" } ?: "") + ".")
    }

    private fun catatan(db: Db, e: Bundle, hariIni: LocalDate): Bundle {
        val tgl = tanggal(e.getString("tanggal"), hariIni) ?: return galat("Format tanggal salah, pakai yyyy-MM-dd.")
        val teks = (e.getString("teks") ?: "").trim()
        if (teks.isEmpty()) {
            val c = db.catatan(tgl)
            return sukses(if (c.isBlank()) "Belum ada catatan pada $tgl." else "Catatan $tgl: $c")
        }
        if (tgl.isAfter(hariIni)) return galat("Tanggal belum tiba.")
        db.tambahCatatan(tgl, teks)
        return sukses("Catatan ditambahkan pada $tgl.")
    }
}
