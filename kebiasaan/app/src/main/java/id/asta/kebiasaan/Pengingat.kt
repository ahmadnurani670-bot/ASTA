package id.asta.kebiasaan

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pengingat harian. Satu alarm tidak tepat waktu dipasang untuk pengingat berikutnya; saat berbunyi, kebiasaan yang jamnya tepat dan
 * belum dicentang digabung dalam satu notifikasi, lalu alarm berikutnya dipasang. Pengingat hanya untuk hari yang berlaku
 * (hari terjadwal, atau selama kuota mingguan belum terpenuhi) dan berhenti sendiri begitu kebiasaan dicentang.
 */
object Pengingat {
    const val AKSI_KETUK = "id.asta.kebiasaan.KETUK"
    const val AKSI_SELESAI = "id.asta.kebiasaan.SELESAI"
    private const val SALURAN = "pengingat_kebiasaan"
    private const val KODE_ALARM = 9101
    private const val ID_NOTIF = 9102
    private const val FLAG = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private val zona: ZoneId get() = ZoneId.systemDefault()

    private fun pi(ctx: Context, waktu: Long): PendingIntent =
        PendingIntent.getBroadcast(ctx, KODE_ALARM, Intent(ctx, PengingatReceiver::class.java).setAction(AKSI_KETUK).putExtra("waktu", waktu), FLAG)

    fun pasang(ctx: Context) {
        try {
            val app = ctx.applicationContext
            val am = app.getSystemService(AlarmManager::class.java)
            val db = Db.dapat(app)
            val waktu = Aturan.slotBerikut(db.semua().filter { it.berhenti == null }, db.centang(), System.currentTimeMillis(), zona)
            if (waktu == null) {
                am.cancel(pi(app, 0L))
                return
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, waktu, pi(app, waktu))
        } catch (e: Exception) {
            // gagal memasang pengingat tidak boleh membuat data gagal disimpan
        }
    }

    /** Dipanggil saat alarm berbunyi untuk waktu [waktuMs]. */
    fun ketuk(ctx: Context, waktuMs: Long) {
        val app = ctx.applicationContext
        try {
            val w = Instant.ofEpochMilli(if (waktuMs > 0) waktuMs else System.currentTimeMillis()).atZone(zona)
            val db = Db.dapat(app)
            val centang = db.centang()
            val daftar = db.semua().filter { it.berhenti == null }
            val due = Aturan.jatuhTempo(daftar, centang, w.toLocalDate(), w.hour * 60 + w.minute)
            if (due.isNotEmpty()) kirim(app, due.map { it to Aturan.streak(it, centang[it.id] ?: emptySet(), LocalDate.now()) })
        } catch (e: Exception) {
            // lewati satu notifikasi; berikutnya tetap dipasang
        }
        pasang(app)
    }

    private fun kirim(app: Context, daftar: List<Pair<Kebiasaan, Streak>>) {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(SALURAN, "Pengingat kebiasaan", NotificationManager.IMPORTANCE_DEFAULT))
        val p = Aturan.pesan(daftar, "")
        val buka = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val b = Notification.Builder(app, SALURAN)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(p.judul)
            .setContentText(p.isi)
            .setStyle(Notification.BigTextStyle().bigText(p.isi))
            .setContentIntent(PendingIntent.getActivity(app, 9103, buka, FLAG))
            .setAutoCancel(true)
        if (daftar.size == 1) {
            val aksi = Intent(app, PengingatReceiver::class.java).setAction(AKSI_SELESAI).putExtra("id", daftar[0].first.id)
            b.addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(app, R.drawable.ic_notif), "Sudah",
                    PendingIntent.getBroadcast(app, 9200 + daftar[0].first.id, aksi, FLAG),
                ).build(),
            )
        }
        nm.notify(ID_NOTIF, b.build())
    }

    fun batalkanNotifikasi(ctx: Context) {
        try {
            ctx.getSystemService(NotificationManager::class.java).cancel(ID_NOTIF)
        } catch (e: Exception) {
        }
    }
}

class PengingatReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        val hasil = goAsync()
        Thread {
            try {
                when (intent.action) {
                    Pengingat.AKSI_KETUK -> Pengingat.ketuk(app, intent.getLongExtra("waktu", 0L))
                    Pengingat.AKSI_SELESAI -> {
                        Db.dapat(app).setCentang(intent.getIntExtra("id", -1), LocalDate.now(), true)
                        Pengingat.batalkanNotifikasi(app)
                    }
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> Pengingat.pasang(app)
                }
            } catch (e: Exception) {
                // diabaikan; pengingat berikutnya tetap dicoba
            } finally {
                hasil.finish()
            }
        }.start()
    }
}
