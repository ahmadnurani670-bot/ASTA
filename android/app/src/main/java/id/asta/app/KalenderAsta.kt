package id.asta.app

import android.content.Context
import android.content.Intent
import java.time.ZoneId
import java.util.Locale

/**
 * Alat suara untuk Kalender Asta. Acara disimpan di [GudangAcara]; acara Google Kalender ikut terlihat tetapi hanya dibaca.
 * Jawabannya teks siap sampaikan.
 */
object KalenderAsta {
    private val zona: ZoneId get() = ZoneId.systemDefault()
    private const val FORMAT = "Pakai yyyy-MM-ddTHH:mm (atau yyyy-MM-dd untuk acara seharian)."

    private fun ya(s: String): Boolean = s.trim().lowercase(Locale.ROOT) in listOf("ya", "true", "iya", "y", "1")

    /** Mengubah "10", "60,10", "tidak" menjadi daftar menit. Null kalau tidak dimengerti. */
    private fun bacaIngat(s: String): List<Int>? {
        val t = s.trim().lowercase(Locale.ROOT)
        if (t.isEmpty()) return listOf(10)
        if (t in listOf("tidak", "tanpa", "none", "tidak ada")) return emptyList()
        val hasil = ArrayList<Int>()
        for (bagian in t.split(',', ';', ' ')) {
            if (bagian.isBlank()) continue
            hasil.add(bagian.toIntOrNull() ?: return null)
        }
        return AcaraAturan.rapikanIngat(hasil)
    }

    private fun waktuAcara(@Suppress("UNUSED_PARAMETER") ctx: Context, a: Acara): String = Kisi.baris(a, zona)

    private fun kapan(a: Acara): String {
        val tgl = Kisi.waktuLokal(a.mulai, zona).toLocalDate().toString()
        return if (a.seharian) "$tgl (seharian)" else tgl + " pukul " + Kisi.jam(a.mulai, zona)
    }

    fun lihat(ctx: Context, dari: String, sampai: String): String {
        val awal = if (dari.isBlank()) System.currentTimeMillis() else (Kisi.bacaWaktu(dari, zona) ?: return "Format 'dari' tidak dikenali. $FORMAT")
        var akhir = if (sampai.isBlank()) awal + 7L * 24 * 3600 * 1000 else (Kisi.bacaWaktu(sampai, zona) ?: return "Format 'sampai' tidak dikenali. $FORMAT")
        // "sampai" berupa tanggal saja berarti sampai akhir hari itu.
        if (sampai.isNotBlank() && sampai.trim().length <= 10) akhir += 24L * 3600 * 1000
        if (akhir <= awal) return "Rentang waktu tidak valid."
        val asta = AcaraAturan.dalamRentang(GudangAcara.semua(ctx), awal, akhir)
        val google = AcaraAturan.dalamRentang(Kalender.acaraGoogle(ctx, awal, akhir), awal, akhir)
        val tugas = AcaraAturan.dalamRentang(TugasKalender.acara(ctx, zona), awal, akhir)
        val semua = (asta + google + tugas).sortedBy { it.mulai }
        if (semua.isEmpty()) return "Tidak ada acara pada rentang itu."
        val teks = semua.take(30).joinToString("\n") { waktuAcara(ctx, it) }
        return if (semua.size > 30) teks + "\n(" + (semua.size - 30) + " acara lagi tidak ditampilkan)" else teks
    }

    fun tambah(
        ctx: Context, judul: String, mulai: String, selesai: String, lokasi: String, ingat: String, catatan: String, seharian: String,
    ): String {
        if (judul.isBlank()) return "Judul acara kosong."
        val hariPenuh = ya(seharian) || (mulai.trim().length <= 10 && mulai.isNotBlank())
        val ms0 = Kisi.bacaWaktu(mulai, zona) ?: return "Format waktu mulai tidak dikenali. $FORMAT"
        val ms: Long
        val me: Long
        if (hariPenuh) {
            val hari = Kisi.waktuLokal(ms0, zona).toLocalDate()
            val akhir = if (selesai.isBlank()) hari else (Kisi.bacaWaktu(selesai, zona)?.let { Kisi.waktuLokal(it, zona).toLocalDate() } ?: return "Format waktu selesai tidak dikenali.")
            if (akhir.isBefore(hari)) return "Tanggal selesai harus sama atau setelah tanggal mulai."
            ms = Kisi.awalHari(hari, zona)
            me = Kisi.awalHari(akhir.plusDays(1), zona)
        } else {
            ms = ms0
            me = if (selesai.isBlank()) ms + 3600_000L else (Kisi.bacaWaktu(selesai, zona) ?: return "Format waktu selesai tidak dikenali. $FORMAT")
            if (me <= ms) return "Waktu selesai harus setelah waktu mulai."
        }
        val ing = bacaIngat(ingat) ?: return "Pengingat tidak dimengerti. Isi jumlah menit sebelum acara, misalnya 10, atau 'tidak'."
        val bentrok = if (hariPenuh) emptyList() else AcaraAturan.bentrok(GudangAcara.semua(ctx), ms, me)
        val a = GudangAcara.baru(ctx, judul, ms, me, hariPenuh, lokasi, catatan, ing, emptyList())
        Alat.catatUrung("acara \"" + a.judul.take(30) + "\"") { GudangAcara.hapus(ctx, a.id) }
        CatatanAsta.tulis(ctx, "Menambah acara Kalender Asta: " + a.judul.take(60))
        val peringatan = if (bentrok.isNotEmpty()) " Perhatian, bentrok dengan: " + bentrok.joinToString("; ") { it.judul + " (" + Kisi.jam(it.mulai, zona) + ")" } else ""
        val pengingat = if (a.ingatMenit.isEmpty()) "Tanpa pengingat." else "Pengingat: " + a.ingatMenit.joinToString(", ") { Kisi.labelIngat(it).lowercase(Locale.ROOT) } + "."
        return "Acara #" + a.id + " \"" + a.judul + "\" ditambahkan. " + waktuAcara(ctx, a) + ". " + pengingat + peringatan
    }

    private fun acaraAtauGalat(ctx: Context, id: String): Pair<Acara?, String?> {
        val bersih = id.trim().removePrefix("#").lowercase(Locale.ROOT)
        if (bersih.isEmpty()) return null to "Nomor acara kosong."
        if (bersih.startsWith("t") && bersih.drop(1).all { it.isDigit() } && bersih.length > 1) return null to "Itu tenggat tugas. Ubah lewat ubah_tugas atau selesaikan_tugas."
        if (bersih.startsWith("g") && bersih.length > 6) return null to "Itu acara Google Kalender dan hanya bisa diubah di aplikasi Google Kalender."
        val a = GudangAcara.cari(ctx, bersih)
        if (a == null) {
            val mirip = AcaraAturan.cariJudul(GudangAcara.semua(ctx), id)
            if (mirip.size == 1) return mirip[0] to null
            if (mirip.size > 1) return null to "Ada beberapa acara yang cocok, sebutkan nomornya: " + mirip.take(5).joinToString("; ") { "#" + it.id + " " + it.judul }
            return null to "Tidak ada acara dengan nomor atau judul \"" + id.trim() + "\". Lihat nomornya dengan lihat_jadwal."
        }
        return a to null
    }

    /** Mengubah satu atau lebih bagian acara; bagian yang kosong tidak disentuh. Dipakai juga untuk menjadwal ulang. */
    fun ubah(
        ctx: Context, id: String, judul: String, mulai: String, selesai: String, lokasi: String, ingat: String, catatan: String,
    ): String {
        val (lama, galat) = acaraAtauGalat(ctx, id)
        if (lama == null) return galat ?: "Acara tidak ditemukan."
        var ms = lama.mulai
        var me = lama.selesai
        val penuh = lama.seharian
        if (mulai.isNotBlank()) {
            val baruMulai = Kisi.bacaWaktu(mulai, zona) ?: return "Format waktu mulai tidak dikenali. $FORMAT"
            if (mulai.trim().length <= 10 && !lama.seharian) {
                // Tanggal saja untuk acara berjam: pindah tanggal, jam tetap.
                val jam = Kisi.waktuLokal(lama.mulai, zona).toLocalTime()
                ms = Kisi.ms(Kisi.waktuLokal(baruMulai, zona).toLocalDate().atTime(jam), zona)
            } else if (lama.seharian) {
                ms = Kisi.awalHari(Kisi.waktuLokal(baruMulai, zona).toLocalDate(), zona)
            } else {
                ms = baruMulai
            }
            // Selesai ikut bergeser menjaga lama acara, kecuali selesai disebut sendiri.
            me = ms + (lama.selesai - lama.mulai)
        }
        if (selesai.isNotBlank()) {
            val baruSelesai = Kisi.bacaWaktu(selesai, zona) ?: return "Format waktu selesai tidak dikenali. $FORMAT"
            me = if (penuh) Kisi.awalHari(Kisi.waktuLokal(baruSelesai, zona).toLocalDate().plusDays(1), zona) else baruSelesai
        }
        if (me <= ms) return "Waktu selesai harus setelah waktu mulai."
        val ing = if (ingat.isBlank()) lama.ingatMenit else (bacaIngat(ingat) ?: return "Pengingat tidak dimengerti. Isi jumlah menit sebelum acara, atau 'tidak'.")
        val bentrok = if (penuh || (ms == lama.mulai && me == lama.selesai)) emptyList() else AcaraAturan.bentrok(GudangAcara.semua(ctx), ms, me, lama.id)

        val baru = GudangAcara.ubah(ctx, lama.id) {
            it.salin(
                judul = if (judul.isBlank()) it.judul else judul, mulai = ms, selesai = me,
                lokasi = if (lokasi.isBlank()) it.lokasi else lokasi, catatan = if (catatan.isBlank()) it.catatan else catatan, ingatMenit = ing,
            )
        } ?: return "Acara sudah tidak ada."
        Alat.catatUrung("ubah acara \"" + baru.judul.take(30) + "\"") {
            GudangAcara.ubah(ctx, lama.id) { _ ->
                lama.salin()
            }
        }
        CatatanAsta.tulis(ctx, "Mengubah acara Kalender Asta: " + baru.judul.take(60))
        val peringatan = if (bentrok.isNotEmpty()) " Perhatian, bentrok dengan: " + bentrok.joinToString("; ") { it.judul + " (" + Kisi.jam(it.mulai, zona) + ")" } else ""
        return "Acara #" + baru.id + " diperbarui. " + waktuAcara(ctx, baru) + "." + peringatan
    }

    fun hapus(ctx: Context, id: String): String {
        val (a, galat) = acaraAtauGalat(ctx, id)
        if (a == null) return galat ?: "Acara tidak ditemukan."
        if (!Persetujuan.minta(ctx, "Hapus acara kalender", "Asta ingin menghapus acara \"" + a.judul + "\" pada " + kapan(a) + ".")) {
            return "Pengguna tidak menyetujui penghapusan acara."
        }
        val lama = GudangAcara.hapus(ctx, a.id) ?: return "Acara gagal dihapus."
        CatatanAsta.tulis(ctx, "Menghapus acara Kalender Asta: " + lama.judul.take(60))
        Alat.catatUrung("hapus acara \"" + lama.judul.take(30) + "\"") { GudangAcara.pulihkan(ctx, lama) }
        return "Acara \"" + lama.judul + "\" dihapus."
    }

    fun lampirCatatan(ctx: Context, id: String, judul: String, teks: String): String {
        if (teks.isBlank()) return "Isi catatan kosong."
        val (a, galat) = acaraAtauGalat(ctx, id)
        if (a == null) return galat ?: "Acara tidak ditemukan."
        val l = GudangAcara.lampiranCatatan(judul, teks)
        val baru = GudangAcara.ubah(ctx, a.id) { it.salin(lampiran = it.lampiran + l) } ?: return "Acara sudah tidak ada."
        Alat.catatUrung("catatan di acara \"" + baru.judul.take(30) + "\"") {
            GudangAcara.ubah(ctx, a.id) { x -> x.salin(lampiran = x.lampiran.filter { it.id != l.id }) }
        }
        CatatanAsta.tulis(ctx, "Menambah catatan pada acara: " + baru.judul.take(60))
        return "Catatan \"" + l.judul + "\" dilampirkan pada acara \"" + baru.judul + "\"."
    }

    fun buka(ctx: Context, tanggal: String): String {
        val i = Intent(ctx, KalenderActivity::class.java)
        val t = Kisi.bacaTanggal(tanggal)
        if (tanggal.isNotBlank() && t == null) return "Format tanggal tidak dikenali. Pakai yyyy-MM-dd."
        if (t != null) i.putExtra("tanggal", t.toString())
        return Pembuka.buka(ctx, i, "Kalender Asta")
    }
}
