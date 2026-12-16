package id.asta.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONObject
import java.time.LocalDateTime

object Jaringan {
    /** True kalau ada jaringan yang benar-benar tersambung ke internet. */
    fun ada(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork ?: return false
            val c = cm.getNetworkCapabilities(n) ?: return false
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (e: Exception) {
            true
        }
    }
}

/**
 * Mode offline. Urutan: (1) jalur cepat berbasis aturan, (2) model lokal menerjemahkan perintah menjadi satu alat, (3) pesan jujur
 * bahwa perintah itu perlu internet. Alat yang dijalankan sama dengan mode online, jadi izin, persetujuan, dan "batalkan" tetap berlaku.
 */
object Offline {
    fun mode(ctx: Context): String = Setelan.teks(ctx, "mode_offline", "otomatis").let { if (it in listOf("otomatis", "selalu", "mati")) it else "otomatis" }

    fun tanya(ctx: Context, teks: String, saatAlat: (String) -> Unit, karenaGagal: Boolean = false): String {
        val app = ctx.applicationContext
        val sekarang = LocalDateTime.now()
        val awal = if (karenaGagal) "Koneksi bermasalah, jadi saya pakai mode offline. " else ""

        LokalAturan.cepat(teks)?.let { return awal + jalankan(app, it, sekarang, saatAlat) }

        if (!ModelLokal.tersediaDiBuild || !ModelLokal.ada(app)) {
            return awal + "Saya sedang offline dan hanya paham perintah dasar: jam berapa, pasang alarm jam 7, timer 5 menit, atau catat sesuatu. " +
                (if (ModelLokal.tersediaDiBuild) "Untuk perintah lain, pasang model offline di Setelan." else "Build ini tidak menyertakan model offline.")
        }
        saatAlat("memahami perintah (offline)")
        val keluaran = try {
            ModelLokal.jawab(app, LokalAturan.prompt(teks, sekarang))
        } catch (e: Exception) {
            return awal + (e.message ?: "Model offline gagal berjalan.")
        }
        return awal + when (val u = LokalAturan.urai(keluaran, sekarang)) {
            is Urai.Alat -> jalankan(app, u.panggilan, sekarang, saatAlat)
            is Urai.Teks -> u.isi
            is Urai.Gagal -> u.pesan
        }
    }

    private fun jalankan(app: Context, p: Panggilan, sekarang: LocalDateTime, saatAlat: (String) -> Unit): String {
        val periksa = LokalAturan.periksa(p, sekarang)
        val panggilan = when (periksa) {
            is Urai.Alat -> periksa.panggilan
            is Urai.Gagal -> return periksa.pesan
            is Urai.Teks -> return periksa.isi
        }
        saatAlat(panggilan.nama)
        val args = JSONObject()
        for ((k, v) in panggilan.args) args.put(k, v)
        val hasil = try {
            Alat.jalankan(app, panggilan.nama, args)
        } catch (e: Exception) {
            "Alat gagal: " + (e.message ?: panggilan.nama)
        }
        return LokalAturan.ringkas(hasil)
    }
}
