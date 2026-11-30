package com.codewall
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Генератор фигур: 16 типов с двумя параметрами. Идентификатор фигуры: «g:тип:n:k».
 * Есть список готовых пресетов (40+) и конструктор с ползунками.
 */
object ShapeGen {
    class Type(val key: String, val name: String, val pName: String, val pMin: Int, val pMax: Int, val pDef: Int,
               val kName: String, val kMin: Int, val kMax: Int, val kDef: Int) {
        val hasN: Boolean get() = pMax > pMin
        val hasK: Boolean get() = kMax > kMin
    }

    val TYPES = listOf(
        Type("poly", "Многоугольник", "стороны", 3, 12, 6, "поворот", 0, 100, 0),
        Type("rpoly", "Мягкий многоугольник", "стороны", 3, 12, 6, "скругление", 10, 90, 60),
        Type("star", "Звезда", "лучи", 4, 16, 5, "глубина", 20, 80, 45),
        Type("cross", "Крест", "—", 4, 4, 4, "толщина", 15, 60, 30),
        Type("crescent", "Полумесяц", "—", 1, 1, 1, "сдвиг", 20, 70, 45),
        Type("gear", "Шестерня", "зубья", 6, 16, 8, "глубина зубьев", 10, 40, 25),
        Type("ring", "Кольца", "кольца", 1, 3, 1, "толщина", 8, 30, 20),
        Type("petals", "Цветок", "лепестки", 2, 12, 5, "—", 0, 0, 0),
        Type("wave", "Волна", "волны", 1, 6, 2, "высота", 10, 50, 35),
        Type("blob", "Метаболы", "шары", 3, 9, 5, "размер", 30, 80, 55),
        Type("liss", "Кривая Лиссажу", "частота X", 1, 7, 3, "частота Y", 1, 9, 2),
        Type("spiral", "Спираль Архимеда", "витки", 2, 8, 5, "толщина", 4, 14, 9),
        Type("rose", "Роза Гранди", "лепестки", 2, 9, 5, "—", 0, 0, 0),
        Type("cardioid", "Кардиоида / улитка", "—", 1, 1, 1, "форма", 40, 100, 100),
        Type("koch", "Снежинка Коха", "уровень", 1, 4, 3, "—", 0, 0, 0),
        Type("lemn", "Бесконечность", "—", 1, 1, 1, "толщина", 6, 16, 10)
    )

    val PRESETS: List<Pair<String, String>> = listOf(
        "Треугольник" to "poly:3:0", "Квадрат" to "poly:4:0", "Ромб" to "poly:4:25", "Пятиугольник" to "poly:5:0",
        "Шестиугольник" to "poly:6:0", "Восьмиугольник" to "poly:8:0", "Мягкий шестиугольник" to "rpoly:6:60",
        "Мягкий квадрат" to "rpoly:4:70", "Мягкий треугольник" to "rpoly:3:70",
        "Звезда 4" to "star:4:40", "Звезда 5" to "star:5:45", "Звезда 8" to "star:8:50", "Звезда 12" to "star:12:60",
        "Звезда 16" to "star:16:70", "Острая звезда" to "star:5:25",
        "Крест" to "cross:4:30", "Плюс" to "cross:4:48", "Полумесяц" to "crescent:1:45", "Тонкий месяц" to "crescent:1:30",
        "Шестерня 8" to "gear:8:25", "Шестерня 12" to "gear:12:20", "Кольцо" to "ring:1:20", "Две орбиты" to "ring:2:12",
        "Три кольца" to "ring:3:9", "Цветок 3" to "petals:3:0", "Цветок 5" to "petals:5:0", "Цветок 8" to "petals:8:0",
        "Волна" to "wave:2:35", "Три волны" to "wave:3:25", "Метаболы" to "blob:5:55", "Капли-метаболы" to "blob:8:40",
        "Лиссажу 3:2" to "liss:3:2", "Лиссажу 5:4" to "liss:5:4", "Лиссажу 3:4" to "liss:3:4",
        "Спираль" to "spiral:5:9", "Роза Гранди 3" to "rose:3:0", "Роза Гранди 7" to "rose:7:0",
        "Кардиоида" to "cardioid:1:100", "Улитка" to "cardioid:1:60", "Снежинка Коха" to "koch:3:0", "Бесконечность" to "lemn:1:10"
    )

    private fun type(key: String) = TYPES.firstOrNull { it.key == key } ?: TYPES[0]

    fun nameOf(spec: String): String {
        PRESETS.firstOrNull { it.second == spec }?.let { return it.first }
        val parts = spec.split(':')
        return type(parts[0]).name + " " + (parts.getOrNull(1) ?: "")
    }

    fun mask(spec: String): Mask {
        val b = bitmap(spec)
        val r = Shapes.bitmapToOn(b, false, 90)
        b.recycle()
        return Mask(r.second, r.first)
    }

    private fun poly(n: Int, r: Float, rotDeg: Float, cx: Float, cy: Float): Path {
        val p = Path()
        for (i in 0 until n) {
            val a = Math.toRadians(rotDeg.toDouble() + 360.0 * i / n - 90.0)
            val x = (cx + r * cos(a)).toFloat(); val y = (cy + r * sin(a)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    /** Масштабирует и центрирует набор точек в рамку boxW×boxH вокруг центра битмапа. */
    private fun fit(xs: FloatArray, ys: FloatArray, boxW: Float, boxH: Float) {
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in xs.indices) { minX = min(minX, xs[i]); maxX = max(maxX, xs[i]); minY = min(minY, ys[i]); maxY = max(maxY, ys[i]) }
        val sc = min(boxW / max(maxX - minX, 1e-6f), boxH / max(maxY - minY, 1e-6f))
        val mx = (minX + maxX) / 2; val my = (minY + maxY) / 2
        for (i in xs.indices) { xs[i] = 100f + (xs[i] - mx) * sc; ys[i] = 112f + (ys[i] - my) * sc }
    }

    private fun pathOf(xs: FloatArray, ys: FloatArray, closed: Boolean): Path {
        val p = Path()
        for (i in xs.indices) if (i == 0) p.moveTo(xs[i], ys[i]) else p.lineTo(xs[i], ys[i])
        if (closed) p.close()
        return p
    }

    private fun curve(n: Int, f: (Float) -> FloatArray, t1: Float): Pair<FloatArray, FloatArray> {
        val xs = FloatArray(n + 1); val ys = FloatArray(n + 1)
        for (i in 0..n) { val v = f(t1 * i / n); xs[i] = v[0]; ys[i] = v[1] }
        return Pair(xs, ys)
    }

    private fun koch(iter: Int): Pair<FloatArray, FloatArray> {
        var xs = floatArrayOf(0f, 1f, 0.5f)
        var ys = floatArrayOf(0f, 0f, 0.8660254f)
        repeat(iter) {
            val n = xs.size
            val nx = FloatArray(n * 4); val ny = FloatArray(n * 4)
            for (i in 0 until n) {
                val j = (i + 1) % n
                val x1 = xs[i]; val y1 = ys[i]; val x2 = xs[j]; val y2 = ys[j]
                val dx = (x2 - x1) / 3f; val dy = (y2 - y1) / 3f
                val ax = x1 + dx; val ay = y1 + dy; val bx = x1 + 2f * dx; val by = y1 + 2f * dy
                nx[4 * i] = x1; ny[4 * i] = y1
                nx[4 * i + 1] = ax; ny[4 * i + 1] = ay
                nx[4 * i + 2] = ax + 0.5f * dx + 0.8660254f * dy; ny[4 * i + 2] = ay - 0.8660254f * dx + 0.5f * dy
                nx[4 * i + 3] = bx; ny[4 * i + 3] = by
            }
            xs = nx; ys = ny
        }
        return Pair(xs, ys)
    }

    /** Белый силуэт на прозрачном фоне, 200×220. */
    fun bitmap(spec: String): Bitmap {
        val parts = spec.split(':')
        val t = type(parts[0])
        val n = (parts.getOrNull(1)?.toIntOrNull() ?: t.pDef).coerceIn(t.pMin, t.pMax)
        val k0 = parts.getOrNull(2)?.toIntOrNull() ?: t.kDef
        val k = if (t.hasK) k0.coerceIn(t.kMin, t.kMax) else k0
        val bmp = Bitmap.createBitmap(200, 220, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.WHITE
        val cx = 100f; val cy = 112f; val big = 92f
        val clear = Paint(Paint.ANTI_ALIAS_FLAG)
        clear.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        fun stroke(w: Float) { p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND }
        when (t.key) {
            "poly" -> c.drawPath(poly(n, big, k * 1.8f, cx, cy), p)
            "rpoly" -> { p.pathEffect = CornerPathEffect(8f + k * 0.5f); c.drawPath(poly(n, big * 0.92f, 0f, cx, cy), p) }
            "star" -> {
                val ratio = k / 100f
                val path = Path()
                for (i in 0 until n * 2) {
                    val rr = if (i % 2 == 0) big else big * ratio
                    val a = Math.toRadians(-90.0 + 180.0 * i / n)
                    val x = (cx + rr * cos(a)).toFloat(); val y = (cy + rr * sin(a)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, p)
            }
            "cross" -> {
                val th = 180f * k / 100f
                c.drawRoundRect(RectF(cx - 92f, cy - th / 2, cx + 92f, cy + th / 2), th * 0.2f, th * 0.2f, p)
                c.drawRoundRect(RectF(cx - th / 2, cy - 98f, cx + th / 2, cy + 98f), th * 0.2f, th * 0.2f, p)
            }
            "crescent" -> {
                c.drawCircle(cx, cy, big, p)
                c.drawCircle(cx + big * k / 100f, cy - big * 0.05f, big * 0.82f, clear)
            }
            "gear" -> {
                val rin = 62f; val rout = rin + 8f + k * 0.5f
                val pitch = (2 * PI / n).toFloat()
                val path = Path()
                var first = true
                for (i in 0 until n) {
                    val base = pitch * i - (PI / 2).toFloat()
                    val angs = floatArrayOf(base - 0.22f * pitch, base - 0.14f * pitch, base + 0.14f * pitch, base + 0.22f * pitch)
                    val rads = floatArrayOf(rin, rout, rout, rin)
                    for (q in 0..3) {
                        val x = cx + rads[q] * cos(angs[q]); val y = cy + rads[q] * sin(angs[q])
                        if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
                    }
                }
                path.close()
                c.drawPath(path, p)
                c.drawCircle(cx, cy, 22f, clear)
            }
            "ring" -> {
                val sw = 3f + k * 0.6f
                stroke(sw)
                for (j in 0 until n) {
                    val r = big - sw / 2f - j * (sw * 2f + 6f)
                    if (r > sw) c.drawCircle(cx, cy, r, p)
                }
            }
            "petals" -> {
                val kk = if (n % 2 == 1) n else max(1, n / 2)
                val cv = curve(720, { th -> val r = cos(kk * th); floatArrayOf(r * cos(th), r * sin(th)) }, (2 * PI).toFloat())
                fit(cv.first, cv.second, 180f, 200f)
                c.drawPath(pathOf(cv.first, cv.second, true), p)
            }
            "wave" -> {
                stroke(16f)
                val amp = k * 0.9f
                for (side in -1..1 step 2) {
                    val path = Path()
                    var x = 14f
                    while (x <= 186f) {
                        val y = cy + side * 16f + amp * sin(2.0 * PI * n * (x - 14f) / 172f).toFloat()
                        if (x == 14f) path.moveTo(x, y) else path.lineTo(x, y)
                        x += 2f
                    }
                    c.drawPath(path, p)
                }
            }
            "blob" -> {
                val rnd = java.util.Random(n * 31L + k)
                p.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
                for (i in 0 until n) {
                    val bx = 100f + (rnd.nextFloat() - 0.5f) * 110f
                    val by = 112f + (rnd.nextFloat() - 0.5f) * 120f
                    val br = 30f + k * 0.4f + rnd.nextFloat() * 14f
                    p.shader = RadialGradient(bx, by, br * 1.6f, Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP)
                    c.drawCircle(bx, by, br * 1.6f, p)
                }
                p.shader = null; p.xfermode = null
            }
            "liss" -> {
                val cv = curve(600, { th -> floatArrayOf(sin(n * th + (PI / 2).toFloat()), sin(k * th)) }, (2 * PI).toFloat())
                fit(cv.first, cv.second, 170f, 190f)
                stroke(9f)
                c.drawPath(pathOf(cv.first, cv.second, true), p)
            }
            "spiral" -> {
                val cv = curve(720, { th -> floatArrayOf(th * cos(th), th * sin(th)) }, (2 * PI * n).toFloat())
                fit(cv.first, cv.second, 176f, 196f)
                stroke(k.toFloat())
                c.drawPath(pathOf(cv.first, cv.second, false), p)
            }
            "rose" -> {
                val cv = curve(900, { th -> val r = cos(n * th); floatArrayOf(r * cos(th), r * sin(th)) }, (2 * PI).toFloat())
                fit(cv.first, cv.second, 176f, 196f)
                stroke(8f)
                c.drawPath(pathOf(cv.first, cv.second, true), p)
            }
            "cardioid" -> {
                val b = k / 100f
                val cv = curve(600, { th -> val r = 1f + b * cos(th); floatArrayOf(r * cos(th), r * sin(th)) }, (2 * PI).toFloat())
                fit(cv.first, cv.second, 170f, 190f)
                c.drawPath(pathOf(cv.first, cv.second, true), p)
            }
            "koch" -> {
                val kc = koch(n)
                fit(kc.first, kc.second, 184f, 190f)
                c.drawPath(pathOf(kc.first, kc.second, true), p)
            }
            else -> {
                val cv = curve(600, { th -> val d = 1f + sin(th) * sin(th); floatArrayOf(cos(th) / d, sin(th) * cos(th) / d) }, (2 * PI).toFloat())
                fit(cv.first, cv.second, 180f, 100f)
                stroke(k.toFloat())
                c.drawPath(pathOf(cv.first, cv.second, true), p)
            }
        }
        return bmp
    }
}
