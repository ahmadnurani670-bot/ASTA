package id.asta.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Mode Mentor Proaktif. Alarm tidak tepat waktu berantai: tiap kali dipasang untuk jam berikutnya yang layak (lihat [MentorAturan]),
 * lalu saat berbunyi mengevaluasi tugas dan memasang yang berikutnya. Pesannya notifikasi biasa, bukan alarm berbunyi,
 * dan satu notifikasi menggantikan yang sebelumnya supaya tidak menumpuk.
 */
object Mentor {
    private const val AKSI_KETUK = "id.asta.app.MENTOR_KETUK"
    const val AKSI_SELESAI = "id.asta.app.MENTOR_SELESAI"
    private const val SALURAN = "mentor"
    private const val ID_NOTIF = 7202
    private const val KODE_ALARM = 7201
    private const val FLAG = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private val zona: ZoneId get() = ZoneId.systemDefault()

    fun interval(ctx: Context): Int = MentorAturan.interval(Setelan.teks(ctx, "mentor_jam", "1"))

    fun simpanInterval(ctx: Context, n: Int) {
        Setelan.simpanTeks(ctx, "mentor_jam", if (n == 0) "mati" else n.toString())
        pasang(ctx)
    }

    private fun intentKetuk(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, KODE_ALARM, Intent(ctx, MentorReceiver::class.java).setAction(AKSI_KETUK), FLAG)

    /** Memasang alarm untuk jam mentor berikutnya, atau membatalkannya kalau tidak ada yang perlu diingatkan. Aman dipanggil berulang. */
    fun pasang(ctx: Context) {
        try {
            val app = ctx.applicationContext
            val am = app.getSystemService(AlarmManager::class.java)
            val pi = intentKetuk(app)
            val waktu = MentorAturan.slotBerikut(GudangTugas.semua(app), System.currentTimeMillis(), interval(app), zona)
            if (waktu == null) {
                am.cancel(pi)
                return
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, waktu, pi)
        } catch (e: Exception) {
            // gagal memasang mentor tidak boleh mengganggu fitur lain
        }
    }

    /** Dipanggil saat alarm berbunyi: kirim notifikasi bila masih ada tugas hari ini yang belum selesai, lalu pasang yang berikutnya. */
    fun ketuk(ctx: Context) {
        val app = ctx.applicationContext
        try {
            if (interval(app) > 0) {
                val sekarang = LocalDateTime.now(zona)
                val jam = sekarang.hour
                val desak = MentorAturan.desak(GudangTugas.semua(app), sekarang.toLocalDate())
                if (desak.isNotEmpty() && jam >= MentorAturan.JAM_MULAI && jam <= MentorAturan.JAM_AKHIR) {
                    kirim(app, desak, sekarang)
                }
            }
        } catch (e: Exception) {
            // lewati satu notifikasi; jam berikutnya tetap dipasang
        }
        pasang(app)
    }

    /** Baris acara kalender yang masih ada hari ini, untuk dimasukkan ke pesan mentor. */
    private fun jadwalSisa(app: Context, sekarang: LocalDateTime): List<String> {
        return try {
            val hari = sekarang.toLocalDate()
            val awal = Kisi.ms(sekarang, zona)
            val akhir = Kisi.awalHari(hari.plusDays(1), zona)
            val asta = GudangAcara.semua(app)
            val google = Kalender.acaraGoogle(app, awal, akhir)
            AcaraAturan.dalamRentang(asta + google, awal, akhir).filter { !it.seharian && it.mulai >= awal }.sortedBy { it.mulai }
                .map { Kisi.jam(it.mulai, zona).replace(':', '.') + " " + it.judul }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun kirim(app: Context, desak: List<Tugas>, sekarang: LocalDateTime) {
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(SALURAN, "Mentor tugas", NotificationManager.IMPORTANCE_DEFAULT))
        val pesan = MentorAturan.pesan(desak, sekarang, Setelan.teks(app, "nama"), jadwalSisa(app, sekarang))
        val buka = Intent(app, TugasActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val bukaPi = PendingIntent.getActivity(app, 7203, buka, FLAG)
        val b = Notification.Builder(app, SALURAN)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(pesan.judul)
            .setContentText(pesan.isi)
            .setStyle(Notification.BigTextStyle().bigText(pesan.isi))
            .setContentIntent(bukaPi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
        if (desak.size == 1) {
            val selesai = Intent(app, MentorReceiver::class.java).setAction(AKSI_SELESAI).putExtra("id", desak[0].id)
            val pi = PendingIntent.getBroadcast(app, 7300 + desak[0].id, selesai, FLAG)
            b.addAction(Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(app, R.drawable.ic_notif), "Sudah selesai", pi).build())
        }
        nm.notify(ID_NOTIF, b.build())
    }

    fun batalkanNotifikasi(ctx: Context) {
        try {
            ctx.getSystemService(NotificationManager::class.java).cancel(ID_NOTIF)
        } catch (e: Exception) {
            // tidak ada yang perlu dibatalkan
        }
    }
}

class MentorReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        val hasil = goAsync()
        Thread {
            try {
                when (intent.action) {
                    "id.asta.app.MENTOR_KETUK" -> Mentor.ketuk(app)
                    Mentor.AKSI_SELESAI -> {
                        val id = intent.getIntExtra("id", -1)
                        val t = GudangTugas.cari(app, id)
                        if (t != null && !t.selesai) {
                            GudangTugas.setSelesai(app, id, true)
                            CatatanAsta.tulis(app, "Menyelesaikan tugas dari notifikasi mentor: " + t.judul.take(60))
                        }
                        Mentor.batalkanNotifikasi(app)
                    }
                }
            } catch (e: Exception) {
                // diabaikan; jam berikutnya tetap dicoba
            } finally {
                hasil.finish()
            }
        }.start()
    }
}
