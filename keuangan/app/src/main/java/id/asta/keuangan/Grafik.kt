package id.asta.keuangan

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextUtils
import android.util.TypedValue
import android.view.View

private fun Context.sp(n: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, n, resources.displayMetrics)

/** Grafik batang tegak untuk tren. Batang tertinggi diberi warna amber. */
class GrafikBatang(ctx: Context) : View(ctx) {
    var data: List<Pair<String, Long>> = emptyList()
        set(v) {
            field = v
            invalidate()
        }

    private val dens = ctx.resources.displayMetrics.density
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = ctx.sp(10f)
        color = Warna.REDUP
    }
    private val nilai = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = ctx.sp(10f)
        color = Warna.TEKS
    }
    private val garis = Paint().apply {
        color = Warna.GARIS
        strokeWidth = dens
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (data.isEmpty() || data.all { it.second == 0L }) {
            c.drawText("Belum ada data", width / 2f, height / 2f, label)
            return
        }
        val kiri = 4 * dens
        val atas = 18 * dens
        val bawah = 20 * dens
        val lebar = width - 2 * kiri
        val tinggi = height - atas - bawah
        val dasar = atas + tinggi
        val maks = data.maxOf { it.second }.toFloat()
        val n = data.size
        val slot = lebar / n
        val bar = slot * 0.64f
        val langkah = Math.ceil(n / 7.0).toInt().coerceAtLeast(1)
        val tertinggi = data.indexOfFirst { it.second.toFloat() == maks }
        for ((i, p) in data.withIndex()) {
            val x = kiri + slot * i + (slot - bar) / 2
            if (p.second > 0) {
                val h = maxOf(2 * dens, tinggi * p.second / maks)
                cat.color = if (i == tertinggi) Warna.AMBER else Warna.CYAN
                c.drawRoundRect(x, dasar - h, x + bar, dasar, 3 * dens, 3 * dens, cat)
                if (n <= 8) c.drawText(Uang.singkat(p.second), x + bar / 2, dasar - h - 4 * dens, nilai)
            }
            if (n <= 8 || i % langkah == 0) c.drawText(p.first, x + bar / 2, height - 5 * dens, label)
        }
        c.drawLine(kiri, dasar, kiri + lebar, dasar, garis)
    }
}

/** Grafik batang mendatar per kategori: nama di kiri, batang, lalu jumlah di kanan. */
class GrafikKategori(ctx: Context) : View(ctx) {
    var data: List<Pair<String, Long>> = emptyList()
        set(v) {
            field = v
            requestLayout()
            invalidate()
        }

    private val dens = ctx.resources.displayMetrics.density
    private val tinggiBaris = 30 * dens
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val teks = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = ctx.sp(12f)
        color = Warna.TEKS
    }
    private val nilai = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = ctx.sp(11f)
        color = Warna.REDUP
        textAlign = Paint.Align.RIGHT
    }
    private val warna = intArrayOf(Warna.CYAN, Warna.UNGU, Warna.AMBER, Warna.BIRU_TUA, Warna.UNGU_TUA)

    override fun onMeasure(lebarSpec: Int, tinggiSpec: Int) {
        val w = MeasureSpec.getSize(lebarSpec)
        setMeasuredDimension(w, (maxOf(1, data.size) * tinggiBaris + 4 * dens).toInt())
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (data.isEmpty()) {
            teks.textAlign = Paint.Align.CENTER
            c.drawText("Belum ada data", width / 2f, tinggiBaris / 2f + 4 * dens, teks)
            teks.textAlign = Paint.Align.LEFT
            return
        }
        val lebarLabel = width * 0.30f
        val lebarNilai = 76 * dens
        val x0 = lebarLabel + 6 * dens
        val zonaBatang = width - x0 - lebarNilai
        val maks = data.maxOf { it.second }.toFloat()
        for ((i, p) in data.withIndex()) {
            val tengah = i * tinggiBaris + tinggiBaris / 2
            val nama = TextUtils.ellipsize(p.first, android.text.TextPaint(teks), lebarLabel, TextUtils.TruncateAt.END).toString()
            c.drawText(nama, 0f, tengah + 4 * dens, teks)
            cat.color = warna[i % warna.size]
            val panjang = maxOf(3 * dens, zonaBatang * p.second / maks)
            c.drawRoundRect(x0, tengah - 6 * dens, x0 + panjang, tengah + 6 * dens, 3 * dens, 3 * dens, cat)
            c.drawText(Uang.singkat(p.second), width.toFloat(), tengah + 4 * dens, nilai)
        }
    }
}
