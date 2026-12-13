package id.asta.keuangan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.time.LocalDate

/** Laporan mingguan dan bulanan otomatis: dibuat begitu periodenya selesai, disimpan, lalu diberitahukan lewat notifikasi. */
object Otomatis {
    private const val ID_JOB = 7001
    private const val SALURAN = "laporan"

    fun jadwalkan(ctx: Context) {
        try {
            val js = ctx.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(ID_JOB) != null) return
            val info = JobInfo.Builder(ID_JOB, ComponentName(ctx, LaporanJob::class.java))
                .setPeriodic(6 * 60 * 60 * 1000L)
                .setPersisted(true)
                .build()
            js.schedule(info)
        } catch (e: Exception) {
            // penjadwalan gagal tidak boleh membuat aplikasi macet; laporan tetap dicek tiap aplikasi dibuka
        }
    }

    /** Membuat laporan untuk minggu dan bulan yang baru selesai kalau belum ada dan ada pengeluarannya. Mengembalikan jumlah yang dibuat. */
    fun jalankan(ctx: Context): Int {
        val app = ctx.applicationContext
        val db = Db.dapat(app)
        val hariIni = LocalDate.now()
        var dibuat = 0
        for (jenis in listOf("minggu", "bulan")) {
            val lalu = Laporan.geser(Laporan.buat(jenis, hariIni), -1)
            if (db.adaLaporan(lalu.kunci)) continue
            if (db.hitungTransaksi(lalu.awal, lalu.akhir) == 0) continue
            val teks = Laporan.teks(db, lalu, null, null, hariIni)
            val judul = "Laporan " + (if (jenis == "minggu") "mingguan" else "bulanan") + " " + lalu.judul
            if (db.simpanLaporan(jenis, lalu.kunci, judul, teks)) {
                beritahu(app, lalu, judul, teks)
                dibuat++
            }
        }
        return dibuat
    }

    private fun beritahu(app: Context, p: Periode, judul: String, teks: String) {
        try {
            val nm = app.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(SALURAN, "Laporan otomatis", NotificationManager.IMPORTANCE_DEFAULT))
            val i = Intent(app, LaporanActivity::class.java)
                .putExtra("jenis", p.jenis)
                .putExtra("awal", p.awal.toString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(app, p.kunci.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val ringkas = teks.lines().drop(1).take(2).joinToString(" ")
            val n = Notification.Builder(app, SALURAN)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(judul)
                .setContentText(ringkas)
                .setStyle(Notification.BigTextStyle().bigText(teks))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(p.kunci.hashCode(), n)
        } catch (e: Exception) {
            // izin notifikasi ditolak: laporan tetap tersimpan dan bisa dibuka dari aplikasi
        }
    }
}

class LaporanJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            try {
                Db.dapat(applicationContext).jalankanBerulang()
                Otomatis.jalankan(applicationContext)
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
