package com.codewall
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.min

/**
 * Живая неоновая кисть: линии в нормализованных координатах (0..1), свечение в три прохода,
 * по каждой линии бегут яркие импульсы с шлейфом частиц. Используется и на обоях, и в редакторе.
 */
class NeonBrush {
    class Stroke(val color: Int, val width: Float, val pts: FloatArray)

    private class Built(val path: Path, val pm: PathMeasure, val len: Float, val color: Int, val width: Float)

    val strokes = ArrayList<Stroke>()
    private var built = ArrayList<Built>()
    private var bw = 0f
    private var bh = 0f
    private var dirty = true
    private val pos = FloatArray(2)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun load(json: String) {
        strokes.clear()
        try {
            val a = JSONArray(json)
            for (i in 0 until min(a.length(), MAX_STROKES)) {
                val o = a.getJSONObject(i)
                val p = o.getJSONArray("p")
                val n = min(p.length(), MAX_POINTS * 2) / 2 * 2
                if (n < 4) continue
                strokes.add(Stroke(o.getInt("c") or 0xFF000000.toInt(), o.optDouble("w", 4.0).toFloat().coerceIn(1f, 12f),
                    FloatArray(n) { p.getDouble(it).toFloat().coerceIn(0f, 1f) }))
            }
        } catch (e: Exception) { strokes.clear() }
        dirty = true
    }

    fun toJson(): String {
        val a = JSONArray()
        for (s in strokes) {
            val o = JSONObject()
            o.put("c", s.color); o.put("w", s.width.toDouble())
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

    private fun rebuild(w: Float, h: Float) {
        built = ArrayList()
        for (s in strokes) {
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
            if (pm.length < 1f) continue
            built.add(Built(path, pm, pm.length, s.color, s.width))
        }
        bw = w; bh = h; dirty = false
    }

    private fun mix(a: Int, k: Float): Int {
        val r = (Color.red(a) + (255 - Color.red(a)) * k).toInt()
        val g = (Color.green(a) + (255 - Color.green(a)) * k).toInt()
        val b = (Color.blue(a) + (255 - Color.blue(a)) * k).toInt()
        return Color.rgb(r, g, b)
    }

    fun draw(c: Canvas, w: Float, h: Float, t: Float, speed: Float, glowK: Float, particles: Boolean) {
        if (strokes.isEmpty()) return
        if (dirty || w != bw || h != bh) rebuild(w, h)
        for ((idx, b) in built.withIndex()) {
            val base = min(w, h) * 0.0045f * b.width
            glow.color = b.color; glow.strokeWidth = base * 4f * glowK; glow.alpha = 36
            c.drawPath(b.path, glow)
            glow.color = b.color; glow.strokeWidth = base * 2.2f * glowK; glow.alpha = 80
            c.drawPath(b.path, glow)
            glow.color = mix(b.color, 0.55f); glow.strokeWidth = base
            c.drawPath(b.path, glow)
            val n = 3
            val sp = speed * (0.8f + 0.15f * (idx % 3))
            for (i in 0 until n) {
                val d = ((t * sp * 0.35f + i / n.toFloat()) % 1f) * b.len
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
    }

    companion object {
        const val MAX_STROKES = 60
        const val MAX_POINTS = 80
    }
}
