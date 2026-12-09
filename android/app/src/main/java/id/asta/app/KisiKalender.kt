package id.asta.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Kalender bulanan berbentuk kotak: enam baris, tujuh kolom (Senin sampai Minggu). Setiap kotak menunjukkan tanggal dan
 * paling banyak dua acara; sisanya ditulis "+N". Ketuk kotak untuk memilih tanggal, geser ke kiri atau kanan untuk pindah bulan.
 */
class KisiKalender(ctx: Context) : View(ctx) {
    interface Pendengar {
        fun saatPilih(tanggal: LocalDate)
        fun saatGantiBulan(selisih: Int)
    }

    var pendengar: Pendengar? = null

    var bulan: YearMonth = YearMonth.now()
        set(v) {
            field = v
            matriks = Kisi.matriksBulan(v)
            invalidate()
        }

    var dipilih: LocalDate = LocalDate.now()
        set(v) {
            field = v
            invalidate()
        }

    var acaraPerHari: Map<LocalDate, List<Acara>> = emptyMap()
        set(v) {
            field = v
            invalidate()
        }

    private var matriks: List<List<LocalDate>> = Kisi.matriksBulan(bulan)
    private val zona: ZoneId = ZoneId.systemDefault()
    private val dens = ctx.resources.displayMetrics.density
    private fun sp(n: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, n, resources.displayMetrics)
    private val redupBanget: Int = android.graphics.Color.parseColor("#4A5380")

    private val tinggiJudul = 24 * dens
    private val tinggiBaris = 62 * dens
    private val jarak = 2 * dens

    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val garis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dens
    }
    private val judulHari = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(11f)
        color = Warna.REDUP
        textAlign = Paint.Align.CENTER
    }
    private val angka = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(12f) }
    private val chip = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(9f) }
    private val lebihTeks = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(9f)
        color = Warna.REDUP
    }
    private val kotak = RectF()
    private val chipKotak = RectF()

    private val gerak = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val t = tanggalDi(e.x, e.y) ?: return false
            pendengar?.saatPilih(t)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            val awal = e1 ?: return false
            val dx = e2.x - awal.x
            val dy = e2.y - awal.y
            if (Math.abs(dx) > 80 * dens && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                pendengar?.saatGantiBulan(if (dx < 0) 1 else -1)
                return true
            }
            return false
        }
    })

    override fun onMeasure(lebarSpec: Int, tinggiSpec: Int) {
        val w = MeasureSpec.getSize(lebarSpec)
        setMeasuredDimension(w, (tinggiJudul + 6 * tinggiBaris).toInt())
    }

    override fun onTouchEvent(e: MotionEvent): Boolean = gerak.onTouchEvent(e) || super.onTouchEvent(e)

    private fun tanggalDi(x: Float, y: Float): LocalDate? {
        if (y < tinggiJudul) return null
        val k = (x / (width / 7f)).toInt()
        val b = ((y - tinggiJudul) / tinggiBaris).toInt()
        if (k !in 0..6 || b !in 0..5) return null
        return matriks[b][k]
    }

    private fun warnaAcara(a: Acara): Int = if (a.sumber == "tugas") Warna.AMBER else if (a.milikAsta) Warna.CYAN else Warna.UNGU

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val lebarKolom = width / 7f
        for (k in 0..6) {
            judulHari.color = if (k >= 5) Warna.AMBER else Warna.REDUP
            c.drawText(Kisi.NAMA_HARI[k], lebarKolom * k + lebarKolom / 2, tinggiJudul - 8 * dens, judulHari)
        }
        val hariIni = LocalDate.now()
        for (b in 0..5) {
            for (k in 0..6) {
                val t = matriks[b][k]
                val kiri = lebarKolom * k + jarak
                val atas = tinggiJudul + tinggiBaris * b + jarak
                kotak.set(kiri, atas, kiri + lebarKolom - 2 * jarak, atas + tinggiBaris - 2 * jarak)
                val dalamBulan = YearMonth.from(t) == bulan
                val pilih = t == dipilih

                cat.style = Paint.Style.FILL
                cat.color = if (pilih) Warna.PERMUKAAN2 else Warna.PERMUKAAN
                c.drawRoundRect(kotak, 8 * dens, 8 * dens, cat)
                garis.color = if (pilih) Warna.CYAN else Warna.GARIS
                garis.strokeWidth = if (pilih) 2 * dens else dens
                c.drawRoundRect(kotak, 8 * dens, 8 * dens, garis)

                // Tanggal. Hari ini diberi lingkaran amber.
                val cx = kotak.left + 12 * dens
                val cy = kotak.top + 13 * dens
                if (t == hariIni) {
                    cat.color = Warna.AMBER
                    c.drawCircle(cx, cy, 9 * dens, cat)
                    angka.color = Warna.LATAR
                } else {
                    angka.color = when {
                        !dalamBulan -> redupBanget
                        k >= 5 -> Warna.AMBER
                        else -> Warna.TEKS
                    }
                }
                angka.textAlign = Paint.Align.CENTER
                c.drawText(t.dayOfMonth.toString(), cx, cy + 4 * dens, angka)

                val daftar = acaraPerHari[t] ?: continue
                val maksChip = if (daftar.size > 2) 1 else 2
                var y = kotak.top + 26 * dens
                val lebarChip = kotak.width() - 6 * dens
                for (i in 0 until minOf(maksChip, daftar.size)) {
                    val a = daftar[i]
                    chipKotak.set(kotak.left + 3 * dens, y, kotak.left + 3 * dens + lebarChip, y + 12 * dens)
                    cat.color = warnaAcara(a)
                    cat.alpha = if (dalamBulan) 255 else 110
                    c.drawRoundRect(chipKotak, 3 * dens, 3 * dens, cat)
                    cat.alpha = 255
                    chip.color = Warna.LATAR
                    val teks = TextUtils.ellipsize(a.judul, chip, lebarChip - 6 * dens, TextUtils.TruncateAt.END).toString()
                    chip.textAlign = Paint.Align.LEFT
                    c.drawText(teks, chipKotak.left + 3 * dens, chipKotak.bottom - 3 * dens, chip)
                    y += 14 * dens
                }
                val sisa = daftar.size - minOf(maksChip, daftar.size)
                if (sisa > 0) {
                    lebihTeks.textAlign = Paint.Align.LEFT
                    c.drawText("+$sisa lagi", kotak.left + 4 * dens, y + 9 * dens, lebihTeks)
                }
            }
        }
    }
}
