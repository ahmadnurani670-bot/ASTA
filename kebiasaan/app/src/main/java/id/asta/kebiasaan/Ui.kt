package id.asta.kebiasaan

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.time.LocalDate

/** Kerangka layar yang sama untuk semua activity: latar gelap, isi bergulir. */
class Kerangka(ctx: Context) {
    val gulir = ScrollView(ctx)
    val isi = LinearLayout(ctx)

    init {
        gulir.setBackgroundColor(Warna.LATAR)
        isi.orientation = LinearLayout.VERTICAL
        isi.setPadding(ctx.dp(16), ctx.dp(24), ctx.dp(16), ctx.dp(32))
        gulir.addView(isi)
    }
}

/** Baris tombol sejajar. */
fun Context.barisTombol(vararg tombol: android.view.View): LinearLayout {
    val b = LinearLayout(this)
    b.orientation = LinearLayout.HORIZONTAL
    for ((i, t) in tombol.withIndex()) b.addView(t, paramBagi(if (i == tombol.size - 1) 0 else 8))
    return b
}

/** Diagram batang persen. Hari tanpa jadwal digambar sebagai garis tipis. */
class BarPersen(ctx: Context, private val titik: List<Titik>) : View(ctx) {
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tinggiDp = 150

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), context.dp(tinggiDp))
    }

    override fun onDraw(c: Canvas) {
        if (titik.isEmpty()) return
        val lebar = width.toFloat()
        val atas = context.dp(8).toFloat()
        val bawahLabel = context.dp(18).toFloat()
        val tinggi = height - atas - bawahLabel
        val slot = lebar / titik.size
        val isiBar = slot * 0.6f
        cat.textSize = context.dp(10).toFloat()
        cat.textAlign = Paint.Align.CENTER
        for ((i, t) in titik.withIndex()) {
            val tengah = slot * i + slot / 2
            val dasar = atas + tinggi
            cat.color = Warna.PERMUKAAN2
            c.drawRoundRect(RectF(tengah - isiBar / 2, atas, tengah + isiBar / 2, dasar), 6f, 6f, cat)
            if (t.ada && t.persen > 0) {
                cat.color = if (t.persen >= 100) Warna.CYAN else Warna.UNGU
                c.drawRoundRect(RectF(tengah - isiBar / 2, dasar - tinggi * t.persen / 100f, tengah + isiBar / 2, dasar), 6f, 6f, cat)
            }
            cat.color = Warna.REDUP
            if (titik.size <= 10 || i % 2 == 0) c.drawText(t.label, tengah, height - context.dp(4).toFloat(), cat)
        }
    }
}

fun tanggalTeks(t: LocalDate, hariIni: LocalDate): String = when (t) {
    hariIni -> "Hari ini"
    hariIni.minusDays(1) -> "Kemarin"
    hariIni.plusDays(1) -> "Besok"
    else -> Aturan.namaHari(t) + ", " + t.dayOfMonth + " " + NAMA_BULAN[t.monthValue - 1] + " " + t.year
}

val NAMA_BULAN = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
