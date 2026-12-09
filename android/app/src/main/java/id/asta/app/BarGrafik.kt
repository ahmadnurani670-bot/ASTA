package id.asta.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.util.TypedValue
import android.view.View

/** Grafik batang sederhana: jumlah tugas selesai per hari, per tanggal, atau per bulan. */
class BarGrafik(ctx: Context) : View(ctx) {
    var batang: List<Batang> = emptyList()
        set(v) {
            field = v
            invalidate()
        }

    private val dens = ctx.resources.displayMetrics.density
    private fun sp(n: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, n, resources.displayMetrics)
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val garis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Warna.GARIS
        strokeWidth = dens
    }
    private val teksLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
        color = Warna.REDUP
        textAlign = Paint.Align.CENTER
    }
    private val teksNilai = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10f)
        color = Warna.TEKS
        textAlign = Paint.Align.CENTER
    }
    private val kotak = RectF()

    override fun onMeasure(lebarSpec: Int, tinggiSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(lebarSpec), (190 * dens).toInt())
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat()
        val h = height.toFloat()
        val bawah = h - 22 * dens
        val atas = 18 * dens
        c.drawLine(0f, bawah, w, bawah, garis)
        if (batang.isEmpty() || batang.all { it.nilai == 0 }) {
            teksLabel.textSize = sp(12f)
            c.drawText("Belum ada tugas selesai pada periode ini", w / 2, (atas + bawah) / 2, teksLabel)
            teksLabel.textSize = sp(10f)
            return
        }
        val maks = batang.maxOf { it.nilai }
        val n = batang.size
        val lebarKolom = w / n
        val lebarBatang = lebarKolom * 0.62f
        for ((i, b) in batang.withIndex()) {
            val tengah = lebarKolom * i + lebarKolom / 2
            if (b.nilai > 0) {
                val tinggi = (bawah - atas) * b.nilai / maks
                kotak.set(tengah - lebarBatang / 2, bawah - tinggi, tengah + lebarBatang / 2, bawah)
                cat.color = if (b.nilai == maks) Warna.AMBER else Warna.CYAN
                c.drawRoundRect(kotak, 3 * dens, 3 * dens, cat)
                if (n <= 12) c.drawText(b.nilai.toString(), tengah, kotak.top - 4 * dens, teksNilai)
            }
            // Banyak batang (satu bulan penuh): beri label tiap lima hari saja supaya tidak berdesakan.
            val tampilLabel = n <= 12 || i == 0 || (i + 1) % 5 == 0
            if (tampilLabel) c.drawText(b.label, tengah, h - 6 * dens, teksLabel)
        }
    }
}
