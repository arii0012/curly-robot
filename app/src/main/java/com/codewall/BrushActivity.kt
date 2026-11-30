package com.codewall
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Холст рисования: показывает обои, готовые линии с бегущими импульсами и текущую линию под пальцем. */
class BrushCanvas(ctx: Context, private val r: Renderer, private val p: Prefs, val nb: NeonBrush) : View(ctx) {
    var color = Color.WHITE
    var brushWidth = 4f
    var onStroke: (() -> Unit)? = null
    var onLimit: (() -> Unit)? = null
    private val t0 = SystemClock.uptimeMillis()
    private val cur = ArrayList<Float>()
    private val live = Path()
    private val liveP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val t = (SystemClock.uptimeMillis() - t0) / 1000f
        r.render(c, w, h, t)
        nb.draw(c, w, h, t, p.brushSpeed, p.brushGlow, p.brushParticles)
        if (cur.size >= 4) {
            live.reset()
            live.moveTo(cur[0] * w, cur[1] * h)
            var i = 2
            while (i + 1 < cur.size) { live.lineTo(cur[i] * w, cur[i + 1] * h); i += 2 }
            val base = min(w, h) * 0.0045f * brushWidth
            liveP.color = color; liveP.strokeWidth = base * 4f; liveP.alpha = 40; c.drawPath(live, liveP)
            liveP.color = color; liveP.strokeWidth = base * 2f; liveP.alpha = 110; c.drawPath(live, liveP)
            liveP.color = Color.WHITE; liveP.strokeWidth = base; liveP.alpha = 255; c.drawPath(live, liveP)
        }
        postInvalidateOnAnimation()
    }


    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.pointerCount > 1) return true
        val w = max(1, width); val h = max(1, height)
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

    private fun add(x: Float, y: Float, force: Boolean) {
        val nx = x.coerceIn(0f, 1f); val ny = y.coerceIn(0f, 1f)
        val n = cur.size
        if (!force && n >= 2 && abs(cur[n - 2] - nx) + abs(cur[n - 1] - ny) < 0.004f) return
        cur.add(nx); cur.add(ny)
    }

    private fun finish() {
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
            nb.add(NeonBrush.Stroke(color, brushWidth, pts))
            onStroke?.invoke()
        }
        cur.clear()
    }
}

class BrushActivity : Activity() {
    private lateinit var p: Prefs
    private lateinit var ui: Ui
    private lateinit var cv: BrushCanvas
    private val redo = ArrayList<NeonBrush.Stroke>()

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
        cv.onStroke = { redo.clear(); save() }
        cv.onLimit = { ui.toast("Максимум " + NeonBrush.MAX_STROKES + " линий. Сотри лишние.") }

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(cv, FrameLayout.LayoutParams(-1, -1))

        val panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setBackgroundColor(Color.parseColor("#CC070B09"))
        panel.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(10))
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.visibility = View.GONE
        ui.slider(body, "толщина линии", 1f, 10f, p.brushWidth, { v -> "%.0f".format(v) }) { v -> cv.brushWidth = v; p.brushWidth = v }
        ui.slider(body, "скорость импульсов", 0.2f, 3f, p.brushSpeed) { v -> p.brushSpeed = v }
        ui.slider(body, "свечение", 0.3f, 2f, p.brushGlow) { v -> p.brushGlow = v }
        ui.toggle(body, "Частицы за импульсами", p.brushParticles) { v -> p.brushParticles = v }
        val colors = Prefs.PALETTE + Prefs.PALETTE2
        ui.swatches(panel, colors, colors.indexOf(p.brushColor)) { i -> cv.color = colors[i]; p.brushColor = colors[i] }
        panel.addView(body)
        val row = LinearLayout(this)
        ui.small(row, "↶ ОТМЕНИТЬ") {
            val s = cv.nb.removeLast()
            if (s != null) { redo.add(s); save() }
        }
        ui.small(row, "↷ ВЕРНУТЬ") {
            if (redo.isNotEmpty()) { cv.nb.add(redo.removeAt(redo.size - 1)); save() }
        }
        ui.small(row, "ОЧИСТИТЬ") {
            AlertDialog.Builder(this).setTitle("Стереть весь рисунок?")
                .setPositiveButton("СТЕРЕТЬ") { _, _ -> cv.nb.clear(); redo.clear(); save() }
                .setNegativeButton("Отмена", null).show()
        }
        ui.small(row, "⚙ НАСТРОЙКИ") { body.visibility = if (body.visibility == View.GONE) View.VISIBLE else View.GONE }
        ui.small(row, "ГОТОВО") { save(); finish() }
        panel.addView(row)
        root.addView(panel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)
    }

    private fun save() {
        p.brushJson = cv.nb.toJson()
        p.brushOn = true
    }

    override fun onPause() { save(); super.onPause() }
}
