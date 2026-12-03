package id.asta.app

import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Satu pengingat yang seharusnya terpasang. [kunci] unik per pasangan acara dan menit. */
class RencanaPengingat(val kunci: String, val waktuMs: Long, val pesan: String)

/** Aturan sinkron dan pengingat untuk acara. Murni, tanpa Android. */
object AcaraAturan {
    /**
     * Gabung dua daftar acara dari dua HP. Per id: yang sudah dihapus menang (sama seperti catatan, supaya acara yang
     * dihapus tidak hidup lagi); selain itu yang [Acara.diubah]-nya lebih baru menang, dan kalau sama, yang lokal ([a]).
     * Lampiran ikut acara pemenangnya, jadi mengubah lampiran harus ikut menaikkan [Acara.diubah].
     */
    fun gabung(a: List<Acara>, b: List<Acara>): List<Acara> {
        val peta = LinkedHashMap<String, Acara>()
        for (x in a) peta[x.id] = x
        for (y in b) {
            val x = peta[y.id]
            peta[y.id] = when {
                x == null -> y
                !x.hidup && y.hidup -> x
                x.hidup && !y.hidup -> y
                !x.hidup && !y.hidup -> if (y.hapus > x.hapus) y else x
                y.diubah > x.diubah -> y
                else -> x
            }
        }
        return peta.values.toList()
    }

    /** Pengingat yang harus terpasang untuk acara hidup yang akan datang. Yang waktunya sudah lewat tidak dibuat. */
    fun rencana(daftar: List<Acara>, sekarangMs: Long, nama: String, zona: ZoneId): List<RencanaPengingat> {
        val hasil = ArrayList<RencanaPengingat>()
        for (a in daftar) {
            if (!a.hidup || !a.milikAsta) continue
            // Acara seharian diingatkan relatif ke jam 08:00 hari pertama, bukan tengah malam.
            val patokan = if (a.seharian) a.mulai + 8L * 3600_000L else a.mulai
            for (menit in a.ingatMenit.distinct().filter { it >= 0 }) {
                val waktu = patokan - menit * 60_000L
                if (waktu <= sekarangMs + 1_000L) continue
                hasil.add(RencanaPengingat(a.id + "|" + menit, waktu, pesanIngat(a, menit, nama, zona)))
            }
        }
        return hasil
    }

    fun pesanIngat(a: Acara, menit: Int, nama: String, zona: ZoneId): String {
        val sapa = if (nama.isBlank()) "" else nama.trim() + ", "
        val kapan = if (a.seharian) {
            if (menit == 0) "hari ini" else Kisi.selisihKata(menit)
        } else if (menit == 0) {
            "pukul " + Kisi.jam(a.mulai, zona) + ", sekarang"
        } else {
            "pukul " + Kisi.jam(a.mulai, zona) + ", " + Kisi.selisihKata(menit)
        }
        return sapa + a.judul + " " + kapan + (if (a.lokasi.isBlank()) "" else " di " + a.lokasi.trim())
    }

    /** ID acara baru: enam karakter huruf kecil dan angka, mudah diucapkan dan diketik. */
    fun idBaru(terpakai: Set<String>, acak: java.util.Random = java.util.Random()): String {
        val huruf = "abcdefghjkmnpqrstuvwxyz23456789" // tanpa i, l, o, 0, 1 yang mudah tertukar
        while (true) {
            val sb = StringBuilder()
            repeat(6) { sb.append(huruf[acak.nextInt(huruf.length)]) }
            val s = sb.toString()
            if (s !in terpakai) return s
        }
    }

    /** Acara hidup yang bersinggungan dengan rentang [dari, sampai) milidetik, terurut menurut mulai. */
    fun dalamRentang(daftar: List<Acara>, dari: Long, sampai: Long): List<Acara> =
        daftar.filter { it.hidup && it.mulai < sampai && maxOf(it.selesai, it.mulai + 1) > dari }.sortedBy { it.mulai }

    /** Acara yang bentrok waktunya dengan [mulai, selesai), tidak termasuk acara seharian dan [kecualiId]. */
    fun bentrok(daftar: List<Acara>, mulai: Long, selesai: Long, kecualiId: String? = null): List<Acara> =
        dalamRentang(daftar, mulai, selesai).filter { !it.seharian && it.id != kecualiId }

    /** Cari acara berdasarkan judul bila pengguna tidak menyebut nomor. Hanya satu kecocokan yang dianggap pasti. */
    fun cariJudul(daftar: List<Acara>, kata: String): List<Acara> {
        val q = kata.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return emptyList()
        val tepat = daftar.filter { it.hidup && it.judul.lowercase(Locale.ROOT) == q }
        if (tepat.isNotEmpty()) return tepat
        return daftar.filter { it.hidup && it.judul.lowercase(Locale.ROOT).contains(q) }
    }

    /** Memangkas daftar pengingat ke pilihan yang masuk akal: unik, tidak negatif, maksimal 5, terurut dari terjauh. */
    fun rapikanIngat(m: List<Int>): List<Int> = m.filter { it in 0..(60 * 24 * 30) }.distinct().sortedDescending().take(5)

    fun zonaDari(id: String?): ZoneId = try { if (id.isNullOrBlank()) ZoneId.systemDefault() else ZoneId.of(id) } catch (e: Exception) { ZoneId.systemDefault() }

    fun stempel(ms: Long): String = Instant.ofEpochMilli(ms).toString()
}
