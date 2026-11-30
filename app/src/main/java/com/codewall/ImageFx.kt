package com.codewall
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Обработка картинок для виджета «Картинка»: вписывание (Cover / Contain / Stretch), 9 стилей и маска по форме
 * любой фигуры (фото внутри сердца, звезды, капли…). Тяжёлая работа — один раз, в фоновом потоке.
 */
object ImageFx {
    val EFFECTS = listOf("Без эффекта", "Neon Edges", "Duotone", "Pixel Art", "Blur", "Vignette", "Glitch", "VHS Horror", "Fisheye", "Deep Fried 144p")
    val FITS = listOf("Cover", "Contain", "Stretch")

    private fun r(p: Int) = (p shr 16) and 255
    private fun g(p: Int) = (p shr 8) and 255
    private fun b(p: Int) = p and 255
    private fun cl(v: Float): Int = v.toInt().coerceIn(0, 255)
    private fun pack(a: Int, rr: Int, gg: Int, bb: Int) = (a shl 24) or (rr shl 16) or (gg shl 8) or bb

    /** Возвращает готовую картинку. Если задана маска, размер картинки повторяет пропорции маски. */
    fun render(src: Bitmap, size: Int, fit: Int, effect: Int, mask: Bitmap?, c1: Int, c2: Int): Bitmap {
        var bw = size; var bh = size
        if (mask != null) {
            val k = min(size.toFloat() / mask.width, size.toFloat() / mask.height)
            bw = max(8, (mask.width * k).toInt()); bh = max(8, (mask.height * k).toInt())
        }
        var bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val sw = src.width.toFloat(); val sh = src.height.toFloat()
        val sx: Float; val sy: Float
        when (fit) {
            0 -> { val k = max(bw / sw, bh / sh); sx = k; sy = k }
            1 -> { val k = min(bw / sw, bh / sh); sx = k; sy = k }
            else -> { sx = bw / sw; sy = bh / sh }
        }
        val m = Matrix()
        m.setScale(sx, sy)
        m.postTranslate((bw - sw * sx) / 2f, (bh - sh * sy) / 2f)
        cv.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
        bmp = applyEffect(bmp, effect, c1, c2)
        if (mask == null) return bmp
        val out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        oc.drawBitmap(bmp, 0f, 0f, null)
        val mp = Paint(Paint.FILTER_BITMAP_FLAG)
        mp.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        oc.drawBitmap(mask, null, RectF(0f, 0f, bw.toFloat(), bh.toFloat()), mp)
        bmp.recycle()
        return out
    }

    private fun applyEffect(bmp: Bitmap, e: Int, c1: Int, c2: Int): Bitmap {
        if (e == 0) return bmp
        if (e == 9) return deepFried(bmp)
        val w = bmp.width; val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val out = when (e) {
            1 -> neon(px, w, h, c1)
            2 -> duotone(px, c1, c2)
            3 -> pixel(px, w, h)
            4 -> blur(px, w, h, max(2, w / 60))
            5 -> vignette(px, w, h)
            6 -> glitch(px, w, h)
            7 -> vhs(px, w, h)
            8 -> fisheye(px, w, h)
            else -> px
        }
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    private fun neon(px: IntArray, w: Int, h: Int, c1: Int): IntArray {
        val lum = IntArray(w * h) { (r(px[it]) * 299 + g(px[it]) * 587 + b(px[it]) * 114) / 1000 }
        val out = IntArray(w * h)
        val cr = Color.red(c1); val cg = Color.green(c1); val cb = Color.blue(c1)
        for (y in 0 until h) for (x in 0 until w) {
            val xm = max(x - 1, 0); val xp = min(x + 1, w - 1); val ym = max(y - 1, 0); val yp = min(y + 1, h - 1)
            val gx = lum[y * w + xp] - lum[y * w + xm]
            val gy = lum[yp * w + x] - lum[ym * w + x]
            val mag = min(255, (sqrt((gx * gx + gy * gy).toFloat()) * 2.2f).toInt())
            val p0 = px[y * w + x]
            out[y * w + x] = pack(p0 ushr 24, min(255, cr * mag / 255 + r(p0) / 14), min(255, cg * mag / 255 + g(p0) / 14), min(255, cb * mag / 255 + b(p0) / 14))
        }
        return out
    }

    private fun duotone(px: IntArray, hi: Int, lo: Int): IntArray {
        val out = IntArray(px.size)
        for (i in px.indices) {
            val p0 = px[i]
            val t = ((r(p0) * 299 + g(p0) * 587 + b(p0) * 114) / 1000) / 255f
            out[i] = pack(p0 ushr 24, cl(Color.red(lo) + (Color.red(hi) - Color.red(lo)) * t),
                cl(Color.green(lo) + (Color.green(hi) - Color.green(lo)) * t), cl(Color.blue(lo) + (Color.blue(hi) - Color.blue(lo)) * t))
        }
        return out
    }

    private fun pixel(px: IntArray, w: Int, h: Int): IntArray {
        val step = max(2, w / 40)
        val out = IntArray(w * h)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p0 = px[min(h - 1, y + step / 2) * w + min(w - 1, x + step / 2)]
                val q = pack(p0 ushr 24, r(p0) / 64 * 64 + 32, g(p0) / 64 * 64 + 32, b(p0) / 64 * 64 + 32)
                for (yy in y until min(h, y + step)) for (xx in x until min(w, x + step)) out[yy * w + xx] = q
                x += step
            }
            y += step
        }
        return out
    }

    private fun blur(px: IntArray, w: Int, h: Int, rad: Int): IntArray {
        val tmp = IntArray(w * h)
        val out = IntArray(w * h)
        val cnt = 2 * rad + 1
        for (y in 0 until h) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in -rad..rad) { val p0 = px[y * w + i.coerceIn(0, w - 1)]; sa += p0 ushr 24; sr += r(p0); sg += g(p0); sb += b(p0) }
            for (x in 0 until w) {
                tmp[y * w + x] = pack(sa / cnt, sr / cnt, sg / cnt, sb / cnt)
                val add = px[y * w + min(w - 1, x + rad + 1)]; val rem = px[y * w + max(0, x - rad)]
                sa += (add ushr 24) - (rem ushr 24); sr += r(add) - r(rem); sg += g(add) - g(rem); sb += b(add) - b(rem)
            }
        }
        for (x in 0 until w) {
            var sa = 0; var sr = 0; var sg = 0; var sb = 0
            for (i in -rad..rad) { val p0 = tmp[i.coerceIn(0, h - 1) * w + x]; sa += p0 ushr 24; sr += r(p0); sg += g(p0); sb += b(p0) }
            for (y in 0 until h) {
                out[y * w + x] = pack(sa / cnt, sr / cnt, sg / cnt, sb / cnt)
                val add = tmp[min(h - 1, y + rad + 1) * w + x]; val rem = tmp[max(0, y - rad) * w + x]
                sa += (add ushr 24) - (rem ushr 24); sr += r(add) - r(rem); sg += g(add) - g(rem); sb += b(add) - b(rem)
            }
        }
        return out
    }

    private fun vignette(px: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        val cx = (w - 1) / 2f; val cy = (h - 1) / 2f
        val maxd = sqrt(cx * cx + cy * cy)
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            val d = sqrt(dx * dx + dy * dy) / maxd
            val k = 1f - (((d - 0.45f) / 0.55f).coerceIn(0f, 1f)).let { it * sqrt(it) } * 0.85f
            val p0 = px[y * w + x]
            out[y * w + x] = pack(p0 ushr 24, cl(r(p0) * k), cl(g(p0) * k), cl(b(p0) * k))
        }
        return out
    }

    private fun glitch(px: IntArray, w: Int, h: Int): IntArray {
        val rnd = java.util.Random(7)
        val out = IntArray(w * h)
        val d = max(2, w / 60)
        var y = 0
        while (y < h) {
            val bandH = 4 + rnd.nextInt(max(5, h / 10))
            val shift = if (rnd.nextInt(100) < 35) rnd.nextInt(w / 6 + 1) - w / 12 else 0
            for (yy in y until min(h, y + bandH)) for (x in 0 until w) {
                val sx = (x - shift).coerceIn(0, w - 1)
                val pr = px[yy * w + (sx - d).coerceIn(0, w - 1)]
                val pg = px[yy * w + sx]
                val pb = px[yy * w + (sx + d).coerceIn(0, w - 1)]
                out[yy * w + x] = pack(pg ushr 24, r(pr), g(pg), b(pb))
            }
            y += bandH
        }
        return out
    }

    private fun vhs(px: IntArray, w: Int, h: Int): IntArray {
        val rnd = java.util.Random(11)
        val out = IntArray(w * h)
        val bleed = max(2, w / 100)
        for (y in 0 until h) {
            val shift = if (rnd.nextInt(100) < 3) rnd.nextInt(w / 8 + 1) - w / 16 else 0
            val dark = if (y % 3 == 0) 0.72f else 1f
            for (x in 0 until w) {
                val sx = (x - shift).coerceIn(0, w - 1)
                val pr = px[y * w + (sx - bleed).coerceIn(0, w - 1)]
                val pg = px[y * w + sx]
                val pb = px[y * w + (sx + bleed).coerceIn(0, w - 1)]
                var rr = r(pr).toFloat(); var gg = g(pg).toFloat(); var bb = b(pb).toFloat()
                val l = rr * 0.3f + gg * 0.59f + bb * 0.11f
                rr = (l + (rr - l) * 0.55f) * 1.15f; gg = (l + (gg - l) * 0.55f) * 0.85f; bb = (l + (bb - l) * 0.55f) * 0.85f
                val n = (rnd.nextInt(41) - 20).toFloat()
                out[y * w + x] = pack(pg ushr 24, cl((rr + n) * dark), cl((gg + n) * dark), cl((bb + n) * dark))
            }
        }
        return out
    }

    private fun fisheye(px: IntArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        val cx = (w - 1) / 2f; val cy = (h - 1) / 2f
        val rmax = min(cx, cy)
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x - cx; val dy = y - cy
            val rr = sqrt(dx * dx + dy * dy) / rmax
            val f = if (rr < 1f) 0.25f + 0.75f * rr * rr else 1f
            val sx = (cx + dx * f).toInt().coerceIn(0, w - 1)
            val sy = (cy + dy * f).toInt().coerceIn(0, h - 1)
            out[y * w + x] = px[sy * w + sx]
        }
        return out
    }

    /** «Пережаренная» картинка: 144 пикселя, сверхнасыщенность и контраст, сильное JPEG-сжатие, увеличение без сглаживания. */
    private fun deepFried(bmp: Bitmap): Bitmap {
        val w = bmp.width; val h = bmp.height
        val k = 144f / max(w, h)
        val dw = max(8, (w * k).toInt()); val dh = max(8, (h * k).toInt())
        val small = Bitmap.createScaledBitmap(bmp, dw, dh, true).copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(dw * dh)
        small.getPixels(px, 0, dw, 0, 0, dw, dh)
        for (i in px.indices) {
            val p0 = px[i]
            val rr = r(p0).toFloat(); val gg = g(p0).toFloat(); val bb = b(p0).toFloat()
            val l = rr * 0.3f + gg * 0.59f + bb * 0.11f
            px[i] = pack(255, cl((l + (rr - l) * 2.2f - 128f) * 1.7f + 146f), cl((l + (gg - l) * 2.2f - 128f) * 1.7f + 146f), cl((l + (bb - l) * 2.2f - 128f) * 1.7f + 146f))
        }
        small.setPixels(px, 0, dw, 0, 0, dw, dh)
        val bo = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 7, bo)
        val dec = BitmapFactory.decodeByteArray(bo.toByteArray(), 0, bo.size())
        small.recycle()
        if (dec == null) return bmp
        val up = Bitmap.createScaledBitmap(dec, w, h, false)
        val a = IntArray(w * h); val u = IntArray(w * h)
        bmp.getPixels(a, 0, w, 0, 0, w, h)
        up.getPixels(u, 0, w, 0, 0, w, h)
        for (i in a.indices) a[i] = (a[i] and (0xFF shl 24)) or (u[i] and 0x00FFFFFF)
        bmp.setPixels(a, 0, w, 0, 0, w, h)
        if (up !== dec) up.recycle()
        dec.recycle()
        return bmp
    }
}
