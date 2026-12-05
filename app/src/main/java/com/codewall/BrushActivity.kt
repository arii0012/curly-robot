package com.codewall
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max

/** Холст рисования: обои, готовые линии, текущая линия в выбранном стиле, ластик. */
class BrushCanvas(ctx: Context, private val r: Renderer, private val p: Prefs, val nb: NeonBrush) : View(ctx) {
    var color = Color.WHITE
    var brushWidth = 4f
    var style = 0
    var eraser = false
    var onStroke: (() -> Unit)? = null
    var onLimit: (() -> Unit)? = null
    var onEraseStart: (() -> Unit)? = null
    var onEraseEnd: (() -> Unit)? = null
    private val t0 = SystemClock.uptimeMillis()
    private val cur = ArrayList<Float>()
    private val live = NeonBrush()
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var ex = -1f
    private var ey = -1f
    private var erasing = false

    private fun dp(v: Float) = v * resources.displayMetrics.density

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        r.render(c, w, h, t)
        nb.draw(c, w, h, t, p.brushSpeed, p.brushGlow, p.brushParticles)
        if (cur.size >= 4 && !eraser) live.draw(c, w, h, t, p.brushSpeed, p.brushGlow, p.brushParticles)
        if (eraser && erasing) {
            ring.strokeWidth = dp(2f); ring.color = Color.WHITE
            c.drawCircle(ex * w, ey * h, dp(22f), ring)
            ring.strokeWidth = dp(1f); ring.color = withAlpha(Color.BLACK, 140)
            c.drawCircle(ex * w, ey * h, dp(24f), ring)
        }
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.pointerCount > 1) return true
        val w = max(1, width); val h = max(1, height)
        if (eraser) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { parent?.requestDisallowInterceptTouchEvent(true); erasing = true; onEraseStart?.invoke(); eraseAt(e.x, e.y) }
                MotionEvent.ACTION_MOVE -> { for (i in 0 until e.historySize) eraseAt(e.getHistoricalX(i), e.getHistoricalY(i)); eraseAt(e.x, e.y) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { erasing = false; onEraseEnd?.invoke() }
            }
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                cur.clear()
                add(e.x / w, e.y / h, true)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.historySize) add(e.getHistoricalX(i) / w, e.getHistoricalY(i) / h, false)
                add(e.x / w, e.y / h, false)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { add(e.x / w, e.y / h, false); finish() }
        }
        return true
    }

    private fun eraseAt(x: Float, y: Float) {
        ex = x / max(1, width); ey = y / max(1, height)
        nb.eraseAt(ex, ey, width.toFloat(), height.toFloat(), dp(22f))
    }

    private fun add(x: Float, y: Float, force: Boolean) {
        val nx = x.coerceIn(0f, 1f); val ny = y.coerceIn(0f, 1f)
        val n = cur.size
        if (!force && n >= 2 && abs(cur[n - 2] - nx) + abs(cur[n - 1] - ny) < 0.004f) return
        cur.add(nx); cur.add(ny)
        if (cur.size >= 4) { live.clear(); live.add(NeonBrush.Stroke(color, brushWidth, cur.toFloatArray(), style)) }
    }

    private fun finish() {
        live.clear()
        if (cur.size >= 2) {
            if (nb.strokes.size >= NeonBrush.MAX_STROKES) { cur.clear(); onLimit?.invoke(); return }
            var pts = cur.toFloatArray()
            if (pts.size == 2) pts = floatArrayOf(pts[0], pts[1], pts[0] + 0.002f, pts[1])
            val n = pts.size / 2
            if (n > NeonBrush.MAX_POINTS) {
                val out = FloatArray(NeonBrush.MAX_POINTS * 2)
                for (i in 0 until NeonBrush.MAX_POINTS) {
                    val s = (i * (n - 1)) / (NeonBrush.MAX_POINTS - 1)
                    out[2 * i] = pts[2 * s]; out[2 * i + 1] = pts[2 * s + 1]
                }
                pts = out
            }
            onStroke?.invoke()
            nb.add(NeonBrush.Stroke(color, brushWidth, pts, style))
        }
        cur.clear()
    }
}

class BrushActivity : Activity() {
    private lateinit var p: Prefs
    private lateinit var ui: Ui
    private lateinit var cv: BrushCanvas
    private val undo = ArrayList<String>()
    private val redo = ArrayList<String>()
    private lateinit var eraserBtn: TextView

    private fun snap() { undo.add(cv.nb.toJson()); if (undo.size > 30) undo.removeAt(0); redo.clear() }
    private fun save() { p.brushJson = cv.nb.toJson(); p.brushOn = true }

    private fun tool(row: LinearLayout, glyph: String, click: (TextView) -> Unit): TextView {
        val tv = TextView(this)
        tv.text = glyph; tv.textSize = 17f; tv.gravity = Gravity.CENTER; tv.setTextColor(ui.TXT)
        tv.background = ui.bg(withAlpha(ui.BG, 225), ui.LINE, 20)
        tv.setOnClickListener { ui.hap(tv); click(tv) }
        row.addView(tv, LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)).apply { marginEnd = ui.dp(6) })
        return tv
    }

    @Suppress("DEPRECATION")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Prefs(this); Skin.load(p); ui = Ui(this)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        val r = Renderer(this, p)
        r.showBrush = false
        val nb = NeonBrush()
        nb.load(p.brushJson)
        cv = BrushCanvas(this, r, p, nb)
        cv.color = p.brushColor
        cv.brushWidth = p.brushWidth
        cv.style = p.brushStyle
        cv.onStroke = { snap() }
        cv.onEraseStart = { snap() }
        cv.onEraseEnd = { save() }
        cv.onLimit = { ui.toast("Максимум " + NeonBrush.MAX_STROKES + " линий. Сотри лишние.") }

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(cv, FrameLayout.LayoutParams(-1, -1))

        // ----- верхняя панель: инструменты слева, «Готово» справа -----
        val top = LinearLayout(this)
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(ui.dp(10), ui.dp(30), ui.dp(10), ui.dp(8))
        top.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xAA000000.toInt(), 0))
        tool(top, "↶") {
            if (undo.isNotEmpty()) { redo.add(cv.nb.toJson()); cv.nb.load(undo.removeAt(undo.size - 1)); save() }
        }
        tool(top, "↷") {
            if (redo.isNotEmpty()) { undo.add(cv.nb.toJson()); cv.nb.load(redo.removeAt(redo.size - 1)); save() }
        }
        eraserBtn = tool(top, "🧽") { tv ->
            cv.eraser = !cv.eraser
            tv.background = if (cv.eraser) ui.bg(ui.G, ui.G, 20) else ui.bg(withAlpha(ui.BG, 225), ui.LINE, 20)
            tv.setTextColor(if (cv.eraser) ui.ON else ui.TXT)
        }
        tool(top, "🗑") {
            ui.dialog().title("Стереть весь рисунок?").button("ОТМЕНА")
                .button("СТЕРЕТЬ", true) { snap(); cv.nb.clear(); save() }.show()
        }
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val done = TextView(this)
        done.text = "✓  ГОТОВО"; done.textSize = 15f; done.typeface = Skin.tf; done.gravity = Gravity.CENTER; done.setTextColor(ui.ON)
        done.background = ui.bg(ui.G, ui.G, 21)
        done.setPadding(ui.dp(18), 0, ui.dp(18), 0)
        done.setOnClickListener { ui.hap(done); save(); finish() }
        top.addView(done, LinearLayout.LayoutParams(-2, ui.dp(42)))
        root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        // ----- нижняя панель: стили, цвета, толщина -----
        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.background = ui.bg(withAlpha(ui.BG, 238), ui.LINE, 24)
        panel.setPadding(ui.dp(10), ui.dp(4), ui.dp(10), ui.dp(8))
        val handle = TextView(this)
        handle.text = "⌄"; handle.textSize = 18f; handle.gravity = Gravity.CENTER; handle.setTextColor(ui.DIM)
        panel.addView(handle, LinearLayout.LayoutParams(-1, ui.dp(24)))
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        handle.setOnClickListener {
            val open = body.visibility == View.VISIBLE
            body.visibility = if (open) View.GONE else View.VISIBLE
            handle.text = if (open) "⌃" else "⌄"
        }
        // стили
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        val srow = LinearLayout(this)
        hs.addView(srow)
        val cells = ArrayList<LinearLayout>()
        fun paintStyles() {
            for (i in cells.indices) {
                val on = i == cv.style
                cells[i].background = if (on) ui.bg(ui.G, ui.G, 16) else ui.bg(ui.PANEL, ui.LINE, 16)
                (cells[i].getChildAt(0) as TextView).setTextColor(if (on) ui.ON else ui.G)
                (cells[i].getChildAt(1) as TextView).setTextColor(if (on) ui.ON else ui.TXT)
            }
        }
        for (i in NeonBrush.STYLES.indices) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL; cell.gravity = Gravity.CENTER
            val g = TextView(this); g.text = NeonBrush.GLYPHS[i]; g.textSize = 20f; g.gravity = Gravity.CENTER
            val n = TextView(this); n.text = NeonBrush.STYLES[i]; n.textSize = 10f; n.gravity = Gravity.CENTER; n.maxLines = 1
            cell.addView(g); cell.addView(n)
            cell.setOnClickListener {
                ui.hap(cell); cv.style = i; p.brushStyle = i
                if (cv.eraser) { cv.eraser = false; eraserBtn.background = ui.bg(withAlpha(ui.BG, 225), ui.LINE, 20); eraserBtn.setTextColor(ui.TXT) }
                paintStyles()
            }
            cells.add(cell)
            srow.addView(cell, LinearLayout.LayoutParams(ui.dp(64), ui.dp(56)).apply { marginEnd = ui.dp(6) })
        }
        paintStyles()
        body.addView(hs, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(6) })
        val colors = Prefs.PALETTE + Prefs.PALETTE2
        ui.swatches(body, colors, colors.indexOf(p.brushColor)) { i -> cv.color = colors[i]; p.brushColor = colors[i] }
        ui.slider(body, "толщина", 1f, 12f, p.brushWidth, { v -> "%.0f".format(v) }) { v -> cv.brushWidth = v; p.brushWidth = v }
        panel.addView(body)
        root.addView(panel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(ui.dp(8), 0, ui.dp(8), ui.dp(10)) })
        setContentView(root)
    }

    override fun onPause() { save(); super.onPause() }
}
