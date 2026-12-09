package id.asta.app

import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Alat suara untuk daftar tugas. Jawabannya teks siap sampaikan. */
object TugasAsta {
    private const val FORMAT = "Pakai yyyy-MM-dd, atau kata hari ini, besok, lusa."

    private fun nomor(id: String): Int? = id.trim().removePrefix("#").toIntOrNull()

    private fun cariAtauGalat(ctx: Context, id: String): Pair<Tugas?, String?> {
        val semua = GudangTugas.semua(ctx)
        val n = nomor(id)
        if (n != null) return (semua.firstOrNull { it.id == n } ?: return null to "Tidak ada tugas nomor $n. Lihat nomornya dengan lihat_tugas.") to null
        val kata = id.trim().lowercase(Locale.ROOT)
        if (kata.isEmpty()) return null to "Nomor tugas kosong."
        val mirip = semua.filter { !it.selesai && it.judul.lowercase(Locale.ROOT).contains(kata) }
        if (mirip.size == 1) return mirip[0] to null
        if (mirip.size > 1) return null to "Ada beberapa tugas yang cocok, sebutkan nomornya: " + mirip.take(5).joinToString("; ") { "#" + it.id + " " + it.judul }
        return null to "Tidak ada tugas bernama \"" + id.trim() + "\". Lihat nomornya dengan lihat_tugas."
    }

    fun tambah(
        ctx: Context, judul: String, kategori: String, tenggat: String, estimasi: String, bahan: String, hariBawa: String, catatan: String,
    ): String {
        if (judul.isBlank()) return "Nama tugas kosong."
        val hariIni = LocalDate.now()
        val tgl = if (tenggat.isBlank()) null else (TugasAturan.bacaTanggal(tenggat, hariIni) ?: return "Format tenggat tidak dikenali. $FORMAT")
        if (tgl != null && tgl.isBefore(hariIni)) return "Tenggat sudah lewat. Sebutkan tanggal yang benar."
        val bawa = if (hariBawa.isBlank()) null else (TugasAturan.bacaTanggal(hariBawa, hariIni) ?: return "Format hari membawa tidak dikenali. $FORMAT")
        val est = TugasAturan.bacaEstimasi(estimasi) ?: return "Perkiraan waktu tidak dimengerti. Contoh: 90 menit, 2 jam."
        val t = GudangTugas.tambah(ctx, judul, kategori, catatan, bahan, bawa, hariIni, tgl, est)
        Alat.catatUrung("tugas \"" + t.judul.take(30) + "\"") { GudangTugas.hapus(ctx, t.id) }
        CatatanAsta.tulis(ctx, "Menambah tugas: " + t.judul.take(60))
        return "Tugas dicatat. " + TugasAturan.baris(t, hariIni) + ". Pengingat bertahap sudah dipasang."
    }

    fun lihat(ctx: Context, kategori: String, semuaTermasukSelesai: String): String {
        val hariIni = LocalDate.now()
        val kat = TugasAturan.rapikanKategori(kategori)
        val termasuk = semuaTermasukSelesai.trim().lowercase(Locale.ROOT) in listOf("ya", "true", "iya", "y", "1")
        var daftar = GudangTugas.semua(ctx)
        if (kat.isNotEmpty()) daftar = daftar.filter { it.kategori.equals(kat, ignoreCase = true) }
        if (!termasuk) daftar = daftar.filter { !it.selesai }
        if (daftar.isEmpty()) return if (termasuk) "Belum ada tugas." else "Tidak ada tugas yang belum selesai."
        val urut = TugasAturan.urutkan(daftar, hariIni)
        val teks = urut.take(20).joinToString("\n") { TugasAturan.baris(it, hariIni) }
        return if (urut.size > 20) teks + "\n(" + (urut.size - 20) + " tugas lagi tidak ditampilkan)" else teks
    }

    fun selesai(ctx: Context, id: String, belum: String): String {
        val (t, galat) = cariAtauGalat(ctx, id)
        if (t == null) return galat ?: "Tugas tidak ditemukan."
        val tandai = belum.trim().lowercase(Locale.ROOT) !in listOf("ya", "true", "iya", "y", "1")
        if (t.selesai == tandai) return "Tugas \"" + t.judul + "\" memang sudah " + (if (tandai) "selesai." else "belum selesai.")
        GudangTugas.setSelesai(ctx, t.id, tandai) ?: return "Tugas sudah tidak ada."
        Alat.catatUrung("tugas \"" + t.judul.take(30) + "\"") { GudangTugas.setSelesai(ctx, t.id, !tandai) }
        CatatanAsta.tulis(ctx, (if (tandai) "Menyelesaikan tugas: " else "Membuka lagi tugas: ") + t.judul.take(60))
        return if (tandai) "Tugas \"" + t.judul + "\" ditandai selesai. Pengingatnya dibatalkan." else "Tugas \"" + t.judul + "\" dibuka lagi."
    }

    fun ubah(
        ctx: Context, id: String, judul: String, kategori: String, tenggat: String, estimasi: String, bahan: String, hariBawa: String, catatan: String,
    ): String {
        val (lama, galat) = cariAtauGalat(ctx, id)
        if (lama == null) return galat ?: "Tugas tidak ditemukan."
        val hariIni = LocalDate.now()
        val tgl = if (tenggat.isBlank()) lama.tenggat else (TugasAturan.bacaTanggal(tenggat, hariIni) ?: return "Format tenggat tidak dikenali. $FORMAT")
        val bawa = if (hariBawa.isBlank()) lama.hariBawa else (TugasAturan.bacaTanggal(hariBawa, hariIni) ?: return "Format hari membawa tidak dikenali. $FORMAT")
        val est = if (estimasi.isBlank()) lama.estimasiMenit else (TugasAturan.bacaEstimasi(estimasi) ?: return "Perkiraan waktu tidak dimengerti. Contoh: 90 menit, 2 jam.")
        if (tgl != null && tgl.isBefore(lama.diberi)) return "Tenggat tidak boleh sebelum tanggal tugas diberikan (" + TugasAturan.tanggalPendek(lama.diberi) + ")."
        val baru = GudangTugas.ubah(ctx, lama.id) {
            it.salin(
                judul = if (judul.isBlank()) it.judul else TugasAturan.rapikan(judul, TugasAturan.MAKS_JUDUL),
                kategori = if (kategori.isBlank()) it.kategori else TugasAturan.rapikanKategori(kategori),
                catatan = if (catatan.isBlank()) it.catatan else TugasAturan.rapikan(catatan, TugasAturan.MAKS_CATATAN),
                bahan = if (bahan.isBlank()) it.bahan else TugasAturan.rapikan(bahan, TugasAturan.MAKS_CATATAN),
                hariBawa = bawa, tenggat = tgl, estimasiMenit = est,
            )
        } ?: return "Tugas sudah tidak ada."
        Alat.catatUrung("ubah tugas \"" + baru.judul.take(30) + "\"") { GudangTugas.ubah(ctx, lama.id) { lama } }
        CatatanAsta.tulis(ctx, "Mengubah tugas: " + baru.judul.take(60))
        return "Tugas diperbarui. " + TugasAturan.baris(baru, hariIni)
    }

    fun hapus(ctx: Context, id: String): String {
        val (t, galat) = cariAtauGalat(ctx, id)
        if (t == null) return galat ?: "Tugas tidak ditemukan."
        if (!Persetujuan.minta(ctx, "Hapus tugas", "Asta ingin menghapus tugas \"" + t.judul + "\".")) return "Pengguna tidak menyetujui penghapusan tugas."
        val lama = GudangTugas.hapus(ctx, t.id) ?: return "Tugas gagal dihapus."
        Alat.catatUrung("hapus tugas \"" + lama.judul.take(30) + "\"") { GudangTugas.pulihkan(ctx, lama) }
        CatatanAsta.tulis(ctx, "Menghapus tugas: " + lama.judul.take(60))
        return "Tugas \"" + lama.judul + "\" dihapus."
    }

    fun buka(ctx: Context): String = Pembuka.buka(ctx, Intent(ctx, TugasActivity::class.java), "Tugas")

    fun bukaStatistik(ctx: Context): String = Pembuka.buka(ctx, Intent(ctx, StatistikActivity::class.java), "Statistik")

    /** periode: minggu (bawaan), bulan, atau tahun. [lalu] "ya" untuk periode sebelumnya. */
    fun statistik(ctx: Context, periode: String, lalu: String): String {
        val jenis = when (periode.trim().lowercase(Locale.ROOT)) {
            "", "minggu", "mingguan", "pekan" -> JenisPeriode.MINGGU
            "bulan", "bulanan" -> JenisPeriode.BULAN
            "tahun", "tahunan" -> JenisPeriode.TAHUN
            else -> return "Periode tidak dikenali. Pilih minggu, bulan, atau tahun."
        }
        val zona = ZoneId.systemDefault()
        var r = StatistikAturan.rentang(jenis, LocalDate.now())
        if (lalu.trim().lowercase(Locale.ROOT) in listOf("ya", "true", "iya", "y", "1")) r = StatistikAturan.geser(r, -1)
        val sel = GudangTugas.riwayat(ctx)
        val ada = GudangTugas.semua(ctx)
        return StatistikAturan.ringkas(StatistikAturan.hitung(r, sel, ada, zona), StatistikAturan.hitung(StatistikAturan.geser(r, -1), sel, ada, zona))
    }

    /** Gambaran hari ini yang menyatukan kalender, tugas, mentor, dan statistik singkat. */
    fun ringkasanHari(ctx: Context): String {
        val zona = ZoneId.systemDefault()
        val hariIni = LocalDate.now()
        val sb = StringBuilder("Ringkasan hari ini, " + TugasAturan.tanggalPendek(hariIni) + ":\n")

        val awal = Kisi.awalHari(hariIni, zona)
        val akhir = Kisi.awalHari(hariIni.plusDays(1), zona)
        val acara = try {
            AcaraAturan.dalamRentang(GudangAcara.semua(ctx) + Kalender.acaraGoogle(ctx, awal, akhir), awal, akhir).sortedBy { it.mulai }
        } catch (e: Exception) {
            emptyList()
        }
        if (acara.isEmpty()) sb.append("Acara: tidak ada.\n")
        else sb.append("Acara: ").append(acara.take(6).joinToString("; ") { (if (it.seharian) "seharian " else Kisi.jam(it.mulai, zona).replace(':', '.') + " ") + it.judul }).append(".\n")

        val tugas = GudangTugas.semua(ctx)
        val belum = tugas.filter { !it.selesai }
        val telat = belum.count { TugasAturan.prioritas(it, hariIni) == Prioritas.LEWAT }
        val hariIniTenggat = MentorAturan.desak(tugas, hariIni)
        if (belum.isEmpty()) sb.append("Tugas: semua sudah selesai.\n")
        else {
            sb.append("Tugas: ").append(belum.size).append(" belum selesai")
            if (telat > 0) sb.append(", ").append(telat).append(" terlambat")
            if (hariIniTenggat.isNotEmpty()) sb.append(", ").append(hariIniTenggat.size).append(" bertenggat hari ini")
            sb.append(".\n")
            for (t in TugasAturan.urutkan(belum, hariIni).take(5)) sb.append("- ").append(TugasAturan.baris(t, hariIni)).append('\n')
            val total = hariIniTenggat.sumOf { it.estimasiMenit }
            if (total > 0) sb.append("Perkiraan pengerjaan tugas bertenggat hari ini: ").append(TugasAturan.formatEstimasi(total)).append(".\n")
        }
        val sel = GudangTugas.riwayat(ctx)
        val minggu = StatistikAturan.hitung(StatistikAturan.rentang(JenisPeriode.MINGGU, hariIni), sel, tugas, zona)
        sb.append("Minggu ini selesai ").append(minggu.selesai).append(" tugas")
        minggu.persenTepat?.let { sb.append(", ").append(it).append("% tepat waktu") }
        sb.append(".\nMode Mentor: ").append(MentorAturan.labelInterval(Mentor.interval(ctx))).append('.')
        return sb.toString()
    }

    fun aturMentor(ctx: Context, jam: String): String {
        val t = jam.trim().lowercase(Locale.ROOT)
        if (t.isEmpty()) return "Mode Mentor sekarang " + MentorAturan.labelInterval(Mentor.interval(ctx)) + "."
        if (t !in listOf("1", "2", "mati", "off", "0", "tidak", "1 jam", "2 jam")) return "Pilihan tidak dikenali. Pilih 1, 2, atau mati."
        val n = MentorAturan.interval(t)
        val lama = Mentor.interval(ctx)
        Mentor.simpanInterval(ctx, n)
        Alat.catatUrung("mode mentor") { Mentor.simpanInterval(ctx, lama) }
        CatatanAsta.tulis(ctx, "Mengatur Mode Mentor: " + MentorAturan.labelInterval(n))
        return "Mode Mentor diatur " + MentorAturan.labelInterval(n) + (if (n > 0) ", hanya pukul 08.00 sampai 21.00 pada hari tenggat tugas yang belum selesai." else ".")
    }
}
