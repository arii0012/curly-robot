package com.codewall
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Кисть для рисования поверх обоев. 16 стилей: неон, аниме, манга, классика, карандаш, ручка, маркер, акварель,
 * мел, пунктир, двойная линия, радуга, огонь, звёзды, молния, каллиграфия. Линии хранятся в долях экрана (0..1).
 * «Живые» стили (неон, радуга, огонь, звёзды, молния) анимируются, остальные рисуются статично и почти ничего не стоят.
 */
class NeonBrush {
    class Stroke(val color: Int, val width: Float, val pts: FloatArray, val style: Int = 0)

    private class Built(val path: Path, val pm: PathMeasure, val len: Float, val color: Int, val width: Float, val style: Int,
                        val ns: Int, val s: FloatArray, val jit: FloatArray)

    val strokes = ArrayList<Stroke>()
    private var built = ArrayList<Built>()
    private var bw = 0f
    private var bh = 0f
    private var dirty = true
    private val pos = FloatArray(2)
    private val tan = FloatArray(2)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val ln = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val hsv = FloatArray(3)
    private val jag = Path()

    fun load(json: String) {
        strokes.clear()
        try {
            val a = JSONArray(json)
            for (i in 0 until min(a.length(), MAX_STROKES)) {
                val o = a.getJSONObject(i)
                val p = o.getJSONArray("p")
                val n = min(p.length(), MAX_POINTS * 2) / 2 * 2
                if (n < 4) continue
                strokes.add(Stroke(o.getInt("c") or 0xFF000000.toInt(), o.optDouble("w", 4.0).toFloat().coerceIn(1f, 14f),
                    FloatArray(n) { p.getDouble(it).toFloat().coerceIn(0f, 1f) }, o.optInt("s", 0).coerceIn(0, STYLES.size - 1)))
            }
        } catch (e: Exception) { strokes.clear() }
        dirty = true
    }

    fun toJson(): String {
        val a = JSONArray()
        for (s in strokes) {
            val o = JSONObject()
            o.put("c", s.color); o.put("w", s.width.toDouble()); o.put("s", s.style)
            val p = JSONArray()
            for (v in s.pts) p.put(Math.round(v * 10000f) / 10000.0)
            o.put("p", p)
            a.put(o)
        }
        return a.toString()
    }

    fun add(s: Stroke) { strokes.add(s); dirty = true }
    fun removeLast(): Stroke? { if (strokes.isEmpty()) return null; dirty = true; return strokes.removeAt(strokes.size - 1) }
    fun clear() { strokes.clear(); dirty = true }

    /** Ластик: стирает участки линий в радиусе radiusPx от точки (ex, ey в долях экрана). Линия может разделиться на части. */
    fun eraseAt(ex: Float, ey: Float, w: Float, h: Float, radiusPx: Float): Boolean {
        var changed = false
        val out = ArrayList<Stroke>()
        val r2 = radiusPx * radiusPx
        for (s in strokes) {
            val n = s.pts.size / 2
            val keep = BooleanArray(n) { i -> val dx = (s.pts[2 * i] - ex) * w; val dy = (s.pts[2 * i + 1] - ey) * h; dx * dx + dy * dy > r2 }
            if (keep.all { it }) { out.add(s); continue }
            changed = true
            var i = 0
            while (i < n) {
                if (!keep[i]) { i++; continue }
                var j = i
                while (j < n && keep[j]) j++
                if (j - i >= 2) out.add(Stroke(s.color, s.width, s.pts.copyOfRange(2 * i, 2 * j), s.style))
                i = j
            }
        }
        if (changed) { strokes.clear(); strokes.addAll(out); dirty = true }
        return changed
    }

    private fun hash(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x shr 13)) * 1274126177
        return ((x xor (x shr 16)) and 0xFFFF) / 65535f
    }

    private fun rebuild(w: Float, h: Float) {
        built = ArrayList()
        for ((idx, s) in strokes.withIndex()) {
            val path = Path()
            val n = s.pts.size / 2
            path.moveTo(s.pts[0] * w, s.pts[1] * h)
            if (n == 2) path.lineTo(s.pts[2] * w, s.pts[3] * h)
            else {
                for (i in 1 until n - 1) {
                    val mx = (s.pts[2 * i] + s.pts[2 * i + 2]) / 2f * w
                    val my = (s.pts[2 * i + 1] + s.pts[2 * i + 3]) / 2f * h
                    path.quadTo(s.pts[2 * i] * w, s.pts[2 * i + 1] * h, mx, my)
                }
                path.lineTo(s.pts[2 * n - 2] * w, s.pts[2 * n - 1] * h)
            }
            val pm = PathMeasure(path, false)
            val len = pm.length
            if (len < 1f) continue
            val ns = (len / 6f).toInt().coerceIn(6, 100)
            val arr = FloatArray(ns * 3)
            for (i in 0 until ns) {
                pm.getPosTan(len * i / (ns - 1), pos, tan)
                arr[3 * i] = pos[0]; arr[3 * i + 1] = pos[1]; arr[3 * i + 2] = atan2(tan[1], tan[0])
            }
            val jit = FloatArray(ns * 3) { hash(it + idx * 977) - 0.5f }
            built.add(Built(path, pm, len, s.color, s.width, s.style, ns, arr, jit))
        }
        bw = w; bh = h; dirty = false
    }

    private fun mix(a: Int, k: Float): Int = lerpColor(a, Color.WHITE, k)

    private fun seg(c: Canvas, b: Built, i: Int, wd: Float, col: Int) {
        ln.strokeWidth = wd; ln.color = col
        c.drawLine(b.s[3 * i], b.s[3 * i + 1], b.s[3 * i + 3], b.s[3 * i + 4], ln)
    }

    fun draw(c: Canvas, w: Float, h: Float, t: Float, speed: Float, glowK: Float, particles: Boolean) {
        if (strokes.isEmpty()) return
        if (dirty || w != bw || h != bh) rebuild(w, h)
        for ((idx, b) in built.withIndex()) {
            val base = min(w, h) * 0.0045f * b.width
            val ns = b.ns
            ln.pathEffect = null
            when (b.style) {
                0 -> neon(c, b, base, t, speed, glowK, particles, idx)
                1 -> { // аниме: тонкая «чистая» линия с утончением на концах и бликом
                    for (i in 0 until ns - 1) { val u = i / (ns - 1f); seg(c, b, i, base * (0.5f + 2.6f * sin(PI.toFloat() * u).pow(0.7f)), b.color) }
                    for (i in (ns * 0.12f).toInt() until (ns * 0.5f).toInt()) seg(c, b, i, base * 0.55f, withAlpha(Color.WHITE, 150))
                }
                2 -> { // манга: тушь, резкое утончение к концу, сухая кисть
                    val ink = lerpColor(b.color, Color.BLACK, 0.7f)
                    for (i in 0 until ns - 1) {
                        val u = i / (ns - 1f)
                        seg(c, b, i, base * 3.2f * (1f - u * 0.88f).pow(1.2f) * (0.45f + 0.55f * min(1f, u * 6f)), ink)
                        if (i % 2 == 0) { val o = (b.jit[3 * i] * base * 1.8f); ln.strokeWidth = base * 0.35f; ln.color = withAlpha(ink, 150)
                            c.drawLine(b.s[3 * i] + o, b.s[3 * i + 1] + o, b.s[3 * i + 3] + o, b.s[3 * i + 4] + o, ln) }
                    }
                }
                3 -> { ln.strokeWidth = base * 2f; ln.color = b.color; c.drawPath(b.path, ln) }
                4 -> { // карандаш: три тонких неровных штриха
                    val gr = lerpColor(b.color, 0xFF8A8A8A.toInt(), 0.45f)
                    for (k in 0..2) for (i in 0 until ns - 1) {
                        val o = b.jit[3 * i + k] * base * 2.2f
                        ln.strokeWidth = base * 0.55f; ln.color = withAlpha(gr, 150 - k * 25)
                        c.drawLine(b.s[3 * i] + o, b.s[3 * i + 1] - o, b.s[3 * i + 3] + o, b.s[3 * i + 4] - o, ln)
                    }
                }
                5 -> { // ручка: тонкая линия и клякса в начале
                    ln.strokeWidth = base * 0.95f; ln.color = b.color; c.drawPath(b.path, ln)
                    dot.color = b.color; c.drawCircle(b.s[0], b.s[1], base * 1.15f, dot)
                }
                6 -> { // маркер: широкий полупрозрачный
                    ln.strokeCap = Paint.Cap.SQUARE; ln.strokeWidth = base * 5.2f; ln.color = withAlpha(b.color, 115); c.drawPath(b.path, ln)
                    ln.strokeCap = Paint.Cap.ROUND
                }
                7 -> { // акварель: наложение мягких слоёв
                    ln.strokeWidth = base * 8f; ln.color = withAlpha(b.color, 34); c.drawPath(b.path, ln)
                    ln.strokeWidth = base * 5.5f; ln.color = withAlpha(mix(b.color, 0.15f), 46); c.drawPath(b.path, ln)
                    ln.strokeWidth = base * 3f; ln.color = withAlpha(mix(b.color, 0.3f), 70); c.drawPath(b.path, ln)
                }
                8 -> { // мел: рваный пунктир двумя проходами
                    ln.pathEffect = DashPathEffect(floatArrayOf(base * 2f, base * 1.1f, base * 0.7f, base * 1.6f), 0f)
                    ln.strokeWidth = base * 2.5f; ln.color = withAlpha(b.color, 215); c.drawPath(b.path, ln)
                    ln.pathEffect = DashPathEffect(floatArrayOf(base * 1.2f, base * 2.2f), base)
                    ln.strokeWidth = base * 1.6f; ln.color = withAlpha(mix(b.color, 0.4f), 140); c.drawPath(b.path, ln)
                    ln.pathEffect = null
                }
                9 -> { // пунктир из точек
                    ln.pathEffect = DashPathEffect(floatArrayOf(0.1f, base * 2.6f), 0f)
                    ln.strokeWidth = base * 2.3f; ln.color = b.color; c.drawPath(b.path, ln)
                    ln.pathEffect = null
                }
                10 -> { // двойная линия
                    ln.strokeWidth = base * 3.6f; ln.color = b.color; c.drawPath(b.path, ln)
                    ln.strokeWidth = base * 1.5f; ln.color = Color.BLACK; c.drawPath(b.path, ln)
                }
                11 -> for (i in 0 until ns - 1) { // радуга, цвета бегут по линии
                    hsv[0] = ((i * 360f / ns) + t * 70f * speed) % 360f; hsv[1] = 0.75f; hsv[2] = 1f
                    seg(c, b, i, base * 2.3f, Color.HSVToColor(hsv))
                }
                12 -> fire(c, b, base, t, idx)
                13 -> stars(c, b, base, t)
                14 -> lightning(c, b, base, t)
                else -> for (i in 0 until ns - 1) // каллиграфия: широкое перо под углом 45°
                    seg(c, b, i, base * 2.8f * (0.22f + 0.78f * abs(sin(b.s[3 * i + 2] - 0.8f))), b.color)
            }
        }
    }

    private fun neon(c: Canvas, b: Built, base: Float, t: Float, speed: Float, glowK: Float, particles: Boolean, idx: Int) {
        glow.color = b.color; glow.strokeWidth = base * 4f * glowK; glow.alpha = 36; c.drawPath(b.path, glow)
        glow.color = b.color; glow.strokeWidth = base * 2.2f * glowK; glow.alpha = 80; c.drawPath(b.path, glow)
        glow.color = mix(b.color, 0.55f); glow.strokeWidth = base; c.drawPath(b.path, glow)
        val sp = speed * (0.8f + 0.15f * (idx % 3))
        for (i in 0 until 3) {
            val d = ((t * sp * 0.35f + i / 3f) % 1f) * b.len
            if (!b.pm.getPosTan(d, pos, null)) continue
            dot.color = Color.WHITE
            c.drawCircle(pos[0], pos[1], base * 1.7f, dot)
            if (particles) for (k in 1..4) {
                val dd = d - k * base * 3.5f
                if (dd < 0f) continue
                if (!b.pm.getPosTan(dd, pos, null)) continue
                dot.color = b.color; dot.alpha = 210 - k * 45
                c.drawCircle(pos[0], pos[1], base * (1.3f - k * 0.2f), dot)
            }
        }
    }

    private fun fire(c: Canvas, b: Built, base: Float, t: Float, idx: Int) {
        val fl = 0.75f + 0.25f * sin(t * 31f + idx)
        glow.color = 0xFFFF3D00.toInt(); glow.strokeWidth = base * 7f; glow.alpha = (40 * fl).toInt(); c.drawPath(b.path, glow)
        glow.color = 0xFFFF9100.toInt(); glow.strokeWidth = base * 4.2f; glow.alpha = (95 * fl).toInt(); c.drawPath(b.path, glow)
        glow.color = 0xFFFFF0A0.toInt(); glow.strokeWidth = base * 1.8f; glow.alpha = 255; c.drawPath(b.path, glow)
        for (i in 0 until b.ns step 4) {
            val ph = (t * 0.9f + b.jit[3 * i] + 0.5f) % 1f
            dot.color = withAlpha(0xFFFFB300.toInt(), ((1f - ph) * 220).toInt())
            c.drawCircle(b.s[3 * i] + b.jit[3 * i + 1] * base * 4f, b.s[3 * i + 1] - ph * base * 14f, base * (1.1f - ph * 0.8f), dot)
        }
    }

    private fun stars(c: Canvas, b: Built, base: Float, t: Float) {
        ln.strokeWidth = base * 0.5f; ln.color = withAlpha(b.color, 90); c.drawPath(b.path, ln)
        for (i in 0 until b.ns step 3) {
            val tw = 0.5f + 0.5f * sin(t * 3f + i * 1.7f)
            val r = base * (1.2f + 2.6f * tw)
            val x = b.s[3 * i]; val y = b.s[3 * i + 1]
            ln.strokeWidth = base * 0.6f; ln.color = withAlpha(mix(b.color, 0.5f), (120 + 135 * tw).toInt())
            c.drawLine(x - r, y, x + r, y, ln); c.drawLine(x, y - r, x, y + r, ln)
            dot.color = withAlpha(Color.WHITE, (140 + 115 * tw).toInt()); c.drawCircle(x, y, base * 0.9f, dot)
        }
    }

    private fun lightning(c: Canvas, b: Built, base: Float, t: Float) {
        val frame = floor(t * 14f).toInt()
        jag.reset()
        for (i in 0 until b.ns) {
            val a = b.s[3 * i + 2] + 1.5708f
            val o = (hash(i * 31 + frame) - 0.5f) * base * 7f * (if (i == 0 || i == b.ns - 1) 0f else 1f)
            val x = b.s[3 * i] + cos(a) * o; val y = b.s[3 * i + 1] + sin(a) * o
            if (i == 0) jag.moveTo(x, y) else jag.lineTo(x, y)
        }
        glow.color = b.color; glow.strokeWidth = base * 4.5f; glow.alpha = 50; c.drawPath(jag, glow)
        glow.color = mix(b.color, 0.4f); glow.strokeWidth = base * 2f; glow.alpha = 170; c.drawPath(jag, glow)
        glow.color = Color.WHITE; glow.strokeWidth = base * 0.9f; glow.alpha = 255; c.drawPath(jag, glow)
    }

    companion object {
        const val MAX_STROKES = 60
        const val MAX_POINTS = 80
        val STYLES = listOf("Неон", "Аниме", "Манга", "Классика", "Карандаш", "Ручка", "Маркер", "Акварель",
            "Мел", "Пунктир", "Двойная", "Радуга", "Огонь", "Звёзды", "Молния", "Каллиграфия")
        val GLYPHS = listOf("✦", "☆", "🖌", "●", "✏", "🖊", "🖍", "💧", "▒", "┅", "═", "🌈", "🔥", "★", "⚡", "✒")
    }
}
