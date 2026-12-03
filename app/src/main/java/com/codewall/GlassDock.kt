package com.codewall
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min

/** Простая пружина: значение x тянется к target с затуханием. Шаг считается по реальному времени кадра. */
class Spring(var x: Float, var target: Float = x, private val k: Float = 380f, private val c: Float = 24f) {
    var v = 0f
    fun step(dt: Float) {
        val d = min(dt, 0.033f)
        val a = -k * (x - target) - c * v
        v += a * d
        x += v * d
    }
    fun atRest() = abs(v) < 0.02f && abs(x - target) < 0.002f
}

/**
 * Плавающий стеклянный сайдбар. В свёрнутом виде это тонкая капсула с иконками, при нажатии она раскрывается
 * с пружинной анимацией и показывает подписи. Выбранный пункт подсвечивает «жидкая» таблетка, которая
 * перетекает между пунктами. Сторона, матовость, скругление, размер иконок и автоскрытие настраиваются.
 */
class GlassDock(ctx: Context, private val ui: Ui, private val items: List<Pair<String, String>>, private val onPick: (Int) -> Unit) : View(ctx) {
    var side = 0           // 0 справа, 1 слева
    var glass = 0.5f       // 0..1 матовость стекла
    var radius = 1f        // 0..1 скругление
    var iconScale = 1f     // 0.8..1.4
    var autoHide = false
    var selected = 0
        set(v) { field = v; pillS.target = (v + 1).toFloat(); kick() }

    private val open = Spring(0f)
    private val pillS = Spring(1f)
    private val hide = Spring(0f)
    private var lastT = 0L
    private val base = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cap = RectF()
    private val rect = RectF()
    private val handler = Handler(Looper.getMainLooper())
    private val autoRun = Runnable { open.target = 0f; if (autoHide) hide.target = 1f; kick() }
    private var downRow = -1

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun rowH() = dp(46f) * iconScale
    private fun colW() = dp(46f) * iconScale
    private fun fullW() = dp(196f)
    private fun capH() = rowH() * (items.size + 1) + dp(12f)

    fun relayout() { requestLayout(); kick() }

    private fun kick() { postInvalidateOnAnimation() }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        setMeasuredDimension((fullW() + dp(8f)).toInt(), (capH() + dp(8f)).toInt())
    }

    private fun wake() {
        hide.target = 0f
        handler.removeCallbacks(autoRun)
        handler.postDelayed(autoRun, 4500)
        kick()
    }

    private fun toggle() {
        open.target = if (open.target > 0.5f) 0f else 1f
        wake()
    }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastT == 0L) 0.016f else (now - lastT) / 1000f
        lastT = now
        open.step(dt); pillS.step(dt); hide.step(dt)
        val ok = open.x.coerceIn(0f, 1.12f)
        val w = colW() + (fullW() - colW()) * ok
        val h = capH()
        val m = dp(4f)
        val right = side == 0
        val off = hide.x * colW() * 0.85f * (if (right) 1f else -1f)
        val left = (if (right) width - m - w else m) + off
        val top = m
        cap.set(left, top, left + w, top + h)
        val rr = dp(12f) + (colW() / 2f - dp(12f)) * radius

        // мягкая тень и стеклянная заливка
        for (i in 3 downTo 1) {
            base.color = Color.argb(14, 0, 0, 0)
            rect.set(cap.left - i * dp(2f), cap.top - i * dp(1f), cap.right + i * dp(2f), cap.bottom + i * dp(3f))
            c.drawRoundRect(rect, rr + i * dp(2f), rr + i * dp(2f), base)
        }
        base.color = Color.argb((70 + glass * 120).toInt(), Color.red(ui.DARK), Color.green(ui.DARK), Color.blue(ui.DARK))
        c.drawRoundRect(cap, rr, rr, base)
        fill.shader = LinearGradient(cap.left, cap.top, cap.left, cap.bottom,
            Color.argb((26 + glass * 60).toInt(), 255, 255, 255), Color.argb((8 + glass * 30).toInt(), 255, 255, 255), Shader.TileMode.CLAMP)
        c.drawRoundRect(cap, rr, rr, fill)
        line.strokeWidth = dp(1.2f)
        line.color = Color.argb(80, 255, 255, 255)
        c.drawRoundRect(cap, rr, rr, line)

        // «жидкая» таблетка выбранного пункта
        val rh = rowH()
        val stretch = 1f + min(0.4f, abs(pillS.v) * 0.03f)
        val pcy = cap.top + dp(6f) + rh * (pillS.x + 0.5f)
        val ph = (rh - dp(8f)) * stretch
        rect.set(cap.left + dp(5f), pcy - ph / 2f, cap.right - dp(5f), pcy + ph / 2f)
        fill.shader = null
        fill.color = ui.G
        c.drawRoundRect(rect, min(ph / 2f, rr), min(ph / 2f, rr), fill)

        // иконки и подписи
        val iconX = if (right) cap.right - colW() / 2f else cap.left + colW() / 2f
        val la = ((ok - 0.35f) / 0.65f).coerceIn(0f, 1f)
        c.save()
        c.clipRect(cap)
        for (i in 0..items.size) {
            val cy = cap.top + dp(6f) + rh * (i + 0.5f)
            val on = abs(pillS.x - i) < 0.5f && i > 0
            val col = if (on) ui.ON else ui.TXT
            txt.typeface = Skin.tf
            txt.color = col
            txt.textAlign = Paint.Align.CENTER
            txt.textSize = dp(19f) * iconScale
            val glyph = if (i == 0) (if (open.target > 0.5f) "✕" else "≡") else items[i - 1].first
            c.drawText(glyph, iconX, cy - (txt.ascent() + txt.descent()) / 2f, txt)
            if (i > 0 && la > 0.02f) {
                txt.textSize = dp(14f)
                txt.alpha = (255 * la).toInt()
                txt.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
                val lx = if (right) iconX - colW() / 2f - dp(4f) else iconX + colW() / 2f + dp(4f)
                c.drawText(items[i - 1].second, lx, cy - (txt.ascent() + txt.descent()) / 2f, txt)
            }
        }
        c.restore()
        if (!open.atRest() || !pillS.atRest() || !hide.atRest()) postInvalidateOnAnimation()
    }

    private fun rowAt(y: Float): Int {
        val r = ((y - cap.top - dp(6f)) / rowH()).toInt()
        return if (r in 0..items.size) r else -1
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!cap.contains(e.x, e.y)) return false
                if (hide.target > 0.5f) { wake(); return true }
                downRow = rowAt(e.y)
                wake()
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (downRow >= 0 && rowAt(e.y) == downRow) {
                    ui.hap(this)
                    if (downRow == 0) toggle()
                    else {
                        selected = downRow - 1
                        onPick(downRow - 1)
                        if (open.target > 0.5f) handler.postDelayed({ open.target = 0f; kick() }, 380)
                    }
                }
                downRow = -1
                return true
            }
            MotionEvent.ACTION_CANCEL -> { downRow = -1; return true }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(autoRun)
        super.onDetachedFromWindow()
    }
}
