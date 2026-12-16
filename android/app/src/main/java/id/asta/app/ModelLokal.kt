package id.asta.app

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File

/** Berkas model di penyimpanan Asta dan siklus hidup mesinnya (dimuat saat dibutuhkan, dilepas saat lama menganggur). */
object ModelLokal {
    private const val MENGANGGUR_MS = 3 * 60 * 1000L
    private var mesin: MesinLokal? = null
    private val utama = Handler(Looper.getMainLooper())
    private val lepas = Runnable { tutup() }

    val tersediaDiBuild: Boolean get() = Mesin.TERSEDIA

    fun berkas(ctx: Context): File = File(File(ctx.applicationContext.filesDir, "model"), "asta.litertlm")

    fun ada(ctx: Context): Boolean = berkas(ctx).let { it.isFile && it.length() > 1_000_000L }

    fun ukuranMb(ctx: Context): Long = berkas(ctx).length() / (1024 * 1024)

    /** Menyalin berkas pilihan pengguna ke penyimpanan Asta. Mengembalikan null kalau berhasil, atau pesan galat. */
    fun impor(ctx: Context, uri: Uri, progres: (Long) -> Unit): String? {
        val tujuan = berkas(ctx)
        val sementara = File(tujuan.parentFile, "asta.litertlm.unduh")
        return try {
            tujuan.parentFile?.mkdirs()
            val masuk = ctx.contentResolver.openInputStream(uri) ?: return "Berkas tidak bisa dibuka."
            var total = 0L
            masuk.use { i ->
                sementara.outputStream().use { o ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = i.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        total += n
                        progres(total / (1024 * 1024))
                    }
                }
            }
            if (total < 1_000_000L) {
                sementara.delete()
                return "Berkas terlalu kecil untuk model. Pastikan memilih berkas .litertlm yang utuh."
            }
            tutup()
            if (tujuan.exists()) tujuan.delete()
            if (!sementara.renameTo(tujuan)) return "Gagal menyimpan model."
            null
        } catch (e: Exception) {
            sementara.delete()
            "Gagal menyalin model: " + (e.message ?: e.javaClass.simpleName)
        }
    }

    fun hapus(ctx: Context) {
        tutup()
        berkas(ctx).delete()
    }

    @Synchronized
    fun tutup() {
        utama.removeCallbacks(lepas)
        try { mesin?.tutup() } catch (e: Exception) { }
        mesin = null
    }

    /** Menjalankan satu prompt. Memuat model dulu bila belum (beberapa detik pertama). Melempar Exception dengan pesan ramah. */
    @Synchronized
    fun jawab(ctx: Context, prompt: String): String {
        val app = ctx.applicationContext
        utama.removeCallbacks(lepas)
        try {
            if (mesin == null) {
                val f = berkas(app)
                if (!ada(app)) throw IllegalStateException("Model offline belum dipasang.")
                val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                if (info.availMem < f.length() + 300L * 1024 * 1024) {
                    throw IllegalStateException("Memori ponsel sedang tidak cukup untuk memuat model. Tutup beberapa aplikasi lalu coba lagi.")
                }
                val m = Mesin.buat(f.absolutePath)
                m.siap()
                mesin = m
            }
            return mesin!!.jawab(prompt)
        } catch (e: Throwable) {
            tutup()
            if (e is OutOfMemoryError) throw IllegalStateException("Memori habis saat menjalankan model.")
            if (e is IllegalStateException) throw e
            throw IllegalStateException("Model lokal gagal berjalan: " + (e.message ?: e.javaClass.simpleName))
        } finally {
            if (mesin != null) utama.postDelayed(lepas, MENGANGGUR_MS)
        }
    }
}
