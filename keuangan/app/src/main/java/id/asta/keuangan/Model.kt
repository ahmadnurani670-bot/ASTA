package id.asta.keuangan

import java.time.LocalDate

class Lembar(val id: Long, val nama: String)

/** Satu pengeluaran, atau pemasukan bila [masuk]. [tanggal] berformat yyyy-MM-dd (tanggal setempat), [jumlah] dalam rupiah. */
class Transaksi(
    val id: Long,
    val lembarId: Long,
    val tanggal: String,
    val jumlah: Long,
    val kategori: String,
    val catatan: String,
    val masuk: Boolean = false,
)

class LaporanTersimpan(val id: Long, val jenis: String, val kunci: String, val judul: String, val teks: String, val dibuat: Long)

/** Sumber data untuk Laporan. Dipisah dari Db supaya logika laporan bisa diuji tanpa Android. */
interface Sumber {
    /** Urut tanggal terbaru dulu. [lembarId] null berarti semua lembar. */
    fun cari(lembarId: Long?, dari: LocalDate, sampai: LocalDate): List<Transaksi>
    fun total(lembarId: Long?, dari: LocalDate, sampai: LocalDate): Long
}
