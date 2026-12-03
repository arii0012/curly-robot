package com.codewall
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Интерактивная 3D-сфера цвета: объёмный шар с бликом и тенью. Палец по шару выбирает насыщенность и яркость,
 * полоса снизу — оттенок. Три режима: тень, основной, свечение. При смене цвета есть лёгкая вибрация.
 */
class ColorSphereView(ctx: Context, private val ui: Ui, private val onColor: (Int, Int) -> Unit) : View(ctx) {
    var mode = 1
    private val cols = intArrayOf(0xFF1A1030.toInt(), 0xFFFF2D6F.toInt(), 0xFFFFD166.toInt())
    private var hue = 330f
    private var mx = 0.3f
    private var my = -0.2f
    private var sphere: Bitmap? = null
    private var sphereHue = -1f
    private var drag = 0
    private var lastTick = 0L
    private var lastPush = 0L
    private var tickX = 0f
    private var tickY = 0f
    private val bp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hsv = FloatArray(3)
    private val px = IntArray(168 * 168)
    private val rect = RectF()
    private var cx = 0f; private var cy = 0f; private var rad = 0f
    private var dotY = 0f; private var barY = 0f; private var barL = 0f; private var barR = 0f

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun satAt(x: Float) = (0.12f + 0.88f * (x + 1f) / 2f).coerceIn(0f, 1f)
    private fun valAt(y: Float) = (1f - 0.72f * (y + 1f) / 2f).coerceIn(0f, 1f)

    fun setColors(shadow: Int, main: Int, glow: Int) {
        cols[0] = shadow; cols[1] = main; cols[2] = glow
        loadFromMode()
        invalidate()
    }

    private fun loadFromMode() {
        Color.colorToHSV(cols[mode], hsv)
        hue = hsv[0]
        mx = ((hsv[1] - 0.12f) / 0.88f * 2f - 1f).coerceIn(-1f, 1f)
        my = ((1f - hsv[2]) / 0.72f * 2f - 1f).coerceIn(-1f, 1f)
    }

    private fun picked(): Int { hsv[0] = hue; hsv[1] = satAt(mx); hsv[2] = valAt(my); return Color.HSVToColor(hsv) }

    private fun buildSphere() {
        var b = sphere
        if (b == null) { b = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888); sphere = b }
        val lx = -0.4f; val ly = -0.55f; val lz = 0.73f
        var hx = lx; var hy = ly; var hz = lz + 1f
        val hl = sqrt(hx * hx + hy * hy + hz * hz)
        hx /= hl; hy /= hl; hz /= hl
        val col = FloatArray(3)
        for (j in 0 until 168) for (i in 0 until 168) {
            val x = (i + 0.5f) / 84f - 1f
            val y = (j + 0.5f) / 84f - 1f
            val r2 = x * x + y * y
            if (r2 >= 1f) { px[j * 168 + i] = 0; continue }
            val z = sqrt(1f - r2)
            val lam = max(0f, x * lx + y * ly + z * lz)
            col[0] = hue; col[1] = satAt(x); col[2] = valAt(y)
            val c0 = Color.HSVToColor(col)
            val rim = 1f - 0.4f * (1f - z).pow(2f)
            val sh = (0.42f + 0.78f * lam) * rim
            val spec = max(0f, x * hx + y * hy + z * hz).pow(38f) * 150f
            val edge = ((1f - sqrt(r2)) * 84f).coerceIn(0f, 1f)
            px[j * 168 + i] = Color.argb((255 * edge).toInt(),
                (Color.red(c0) * sh + spec).toInt().coerceIn(0, 255),
                (Color.green(c0) * sh + spec).toInt().coerceIn(0, 255),
                (Color.blue(c0) * sh + spec).toInt().coerceIn(0, 255))
        }
        b.setPixels(px, 0, 168, 0, 0, 168, 168)
        sphereHue = hue
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), dp(318f).toInt())
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        rad = min(w * 0.36f, dp(100f))
        cx = w / 2f; cy = rad + dp(10f)
        dotY = cy + rad + dp(34f)
        barY = dotY + dp(46f)
        barL = dp(18f); barR = w - dp(18f)
        if (sphere == null || abs(sphereHue - hue) > 0.01f) buildSphere()
        // тень под шаром
        for (i in 4 downTo 1) {
            p.color = Color.argb(20, 0, 0, 0)
            rect.set(cx - rad * (0.55f + 0.1f * i), cy + rad + dp(6f) - dp(2f) * i, cx + rad * (0.55f + 0.1f * i), cy + rad + dp(6f) + dp(2f) * i + dp(3f))
            c.drawOval(rect, p)
        }
        rect.set(cx - rad, cy - rad, cx + rad, cy + rad)
        c.drawBitmap(sphere!!, null, rect, bp)
        // маркер выбранного цвета
        val mxp = cx + mx * rad * 0.96f
        val myp = cy + my * rad * 0.96f
        p.style = Paint.Style.FILL
        p.color = picked()
        c.drawCircle(mxp, myp, dp(9f), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(2.5f); p.color = Color.WHITE
        c.drawCircle(mxp, myp, dp(9f), p)
        p.strokeWidth = dp(1f); p.color = Color.argb(90, 0, 0, 0)
        c.drawCircle(mxp, myp, dp(11f), p)
        // режимы: тень · основной · свечение
        val xs = floatArrayOf(w * 0.22f, w * 0.5f, w * 0.78f)
        val glyphs = arrayOf("☾", "●", "☼")
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.textAlign = Paint.Align.CENTER; tp.textSize = dp(15f); tp.color = ui.DIM
        for (i in 0..2) {
            val sel = i == mode
            val r0 = if (sel) dp(17f) else dp(11f)
            p.style = Paint.Style.FILL; p.color = cols[i]
            c.drawCircle(xs[i], dotY, r0, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(if (sel) 2.5f else 1.2f); p.color = if (sel) Color.WHITE else ui.LINE
            c.drawCircle(xs[i], dotY, r0 + dp(3f), p)
            if (i != 1) c.drawText(glyphs[i], xs[i] + (if (i == 0) -dp(26f) else dp(26f)), dotY + dp(5f), tp)
        }
        // полоса оттенка
        val stops = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) }
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(barL, 0f, barR, 0f, stops, null, Shader.TileMode.CLAMP)
        rect.set(barL, barY - dp(7f), barR, barY + dp(7f))
        c.drawRoundRect(rect, dp(7f), dp(7f), p)
        p.shader = null
        val kx = barL + (barR - barL) * hue / 360f
        hsv[0] = hue; hsv[1] = 1f; hsv[2] = 1f
        p.color = Color.HSVToColor(hsv)
        c.drawCircle(kx, barY, dp(12f), p)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(3f); p.color = Color.WHITE
        c.drawCircle(kx, barY, dp(12f), p)
        p.style = Paint.Style.FILL
    }

    private fun tick(x: Float, y: Float) {
        val now = System.currentTimeMillis()
        if (now - lastTick > 28 && (abs(x - tickX) + abs(y - tickY)) > 0.07f) {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            lastTick = now; tickX = x; tickY = y
        }
    }

    private fun push() {
        cols[mode] = picked()
        val now = System.currentTimeMillis()
        if (now - lastPush >= 90) { lastPush = now; onColor(mode, cols[mode]) }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x; val y = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val dx = x - cx; val dy = y - cy
                drag = when {
                    dx * dx + dy * dy <= rad * rad * 1.05f -> 1
                    abs(y - barY) < dp(24f) && y > dotY + dp(24f) -> 2
                    abs(y - dotY) < dp(30f) -> 3
                    else -> 0
                }
                if (drag == 3) {
                    val w = width.toFloat()
                    val i = if (x < w * 0.36f) 0 else if (x > w * 0.64f) 2 else 1
                    if (i != mode) { mode = i; loadFromMode(); sphereHue = -1f; performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); invalidate() }
                    return true
                }
            }
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) {
            if (drag == 1) {
                var nx = (x - cx) / (rad * 0.96f); var ny = (y - cy) / (rad * 0.96f)
                val l = sqrt(nx * nx + ny * ny)
                if (l > 1f) { nx /= l; ny /= l }
                mx = nx; my = ny
                tick(mx, my); push(); invalidate()
            } else if (drag == 2) {
                hue = ((x - barL) / (barR - barL)).coerceIn(0f, 1f) * 359.9f
                tick(hue / 360f * 3f, 0f); push(); invalidate()
            }
        }
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
            if (drag == 1 || drag == 2) onColor(mode, cols[mode])
            drag = 0
        }
        return true
    }
}

/** Неоновые пилюли с градиентами: быстрый выбор гармоничных пар цветов, выделение плавно перетекает. */
object ColorPills {
    val PAIRS = listOf(
        0xFFFF2D6F.toInt() to 0xFFFFD166.toInt(), 0xFF3DD6FF.toInt() to 0xFF7B2CFF.toInt(), 0xFF4DFF88.toInt() to 0xFF16D9FF.toInt(),
        0xFFB07CFF.toInt() to 0xFFFF5DA8.toInt(), 0xFFFFB04D.toInt() to 0xFFFF2D6F.toInt(), 0xFF7FD6FF.toInt() to 0xFFFFFFFF.toInt(),
        0xFFFF3D3D.toInt() to 0xFF7B1020.toInt(), 0xFF00FFC6.toInt() to 0xFF0066FF.toInt(), 0xFFFFE94D.toInt() to 0xFFFF7A00.toInt(),
        0xFFE0E0FF.toInt() to 0xFF6C8CFF.toInt(), 0xFFFF9AD5.toInt() to 0xFF7B2CFF.toInt(), 0xFF9BFF4D.toInt() to 0xFF00B36B.toInt()
    )

    fun add(parent: LinearLayout, ui: Ui, selected: Int, onPick: (Int, Int, Int) -> Unit) {
        val ctx = parent.context
        val hs = HorizontalScrollView(ctx)
        hs.isHorizontalScrollBarEnabled = false
        val fl = FrameLayout(ctx)
        val ring = View(ctx)
        val rg = GradientDrawable()
        rg.setShape(GradientDrawable.RECTANGLE); rg.cornerRadius = ui.dp(20).toFloat(); rg.setStroke(ui.dp(3), ui.TXT); rg.setColor(Color.TRANSPARENT)
        ring.background = rg
        val row = LinearLayout(ctx)
        row.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4))
        fl.addView(row)
        fl.addView(ring, FrameLayout.LayoutParams(ui.dp(76), ui.dp(44)))
        hs.addView(fl)
        val pills = ArrayList<View>()
        fun place(i: Int, anim: Boolean) {
            val v = pills[i]
            val tx = v.left.toFloat() - ui.dp(4)
            if (anim) ring.animate().translationX(tx).setDuration(320).setInterpolator(android.view.animation.OvershootInterpolator(1.1f)).start() else ring.translationX = tx
        }
        for (i in PAIRS.indices) {
            val v = View(ctx)
            val g = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(PAIRS[i].first, PAIRS[i].second))
            g.cornerRadius = ui.dp(17).toFloat()
            v.background = g
            v.setOnClickListener { ui.hap(v); place(i, true); onPick(i, PAIRS[i].first, PAIRS[i].second) }
            pills.add(v)
            row.addView(v, LinearLayout.LayoutParams(ui.dp(68), ui.dp(36)).apply { marginEnd = ui.dp(8) })
        }
        fl.post { if (selected in pills.indices) place(selected, false) else ring.visibility = View.INVISIBLE }
        parent.addView(hs, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(10) })
    }
}
