package com.codewall
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

fun lerpColor(a: Int, b: Int, k: Float): Int {
    val t = k.coerceIn(0f, 1f)
    return Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())
}

fun withAlpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

private const val RED = 0xFFFF3D5A.toInt()

/** Кнопка «Запустить ↔ Остановить»: форма и цвет перетекают друг в друга, по нажатию бежит волна, пока обои запущены — неоновое «дыхание». */
class LaunchButton(ctx: Context, private val ui: Ui, private val onTap: (Boolean) -> Unit) : View(ctx) {
    private var running = false
    private val morph = Spring(0f, 0f, 300f, 20f)
    private var wx = 0f
    private var wy = 0f
    private var wt = 9f
    private var lastT = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()

    private fun dp(v: Float) = v * resources.displayMetrics.density

    fun setRunning(r: Boolean, anim: Boolean) {
        running = r
        morph.target = if (r) 1f else 0f
        if (!anim) { morph.x = morph.target; morph.v = 0f }
        postInvalidateOnAnimation()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) { setMeasuredDimension(MeasureSpec.getSize(wSpec), dp(58f).toInt()) }

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastT == 0L) 0.016f else (now - lastT) / 1000f
        lastT = now
        morph.step(dt); wt += dt
        val w = width.toFloat(); val h = height.toFloat()
        val k = morph.x.coerceIn(0f, 1f)
        val col = lerpColor(ui.G, RED, k)
        val breathe = if (running) 0.5f + 0.5f * sin(now / 420f) else 0f
        rect.set(dp(5f), dp(5f), w - dp(5f), h - dp(5f))
        val rr = rect.height() / 2f
        p.style = Paint.Style.STROKE
        for (i in 3 downTo 1) {
            p.strokeWidth = dp(2f + 3f * i)
            p.color = withAlpha(col, (14 + 24 * breathe + 16 * (1f - k)).toInt() / i)
            c.drawRoundRect(rect, rr, rr, p)
        }
        p.style = Paint.Style.FILL
        p.color = withAlpha(col, ((1f - k) * 255).toInt())
        c.drawRoundRect(rect, rr, rr, p)
        p.color = withAlpha(ui.DARK, (k * 255).toInt())
        c.drawRoundRect(rect, rr, rr, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(2f); p.color = col
        c.drawRoundRect(rect, rr, rr, p)
        if (wt < 0.7f) {
            clip.reset(); clip.addRoundRect(rect, rr, rr, Path.Direction.CW)
            c.save(); c.clipPath(clip)
            p.style = Paint.Style.FILL
            p.color = withAlpha(Color.WHITE, ((1f - wt / 0.7f) * 90).toInt())
            c.drawCircle(wx, wy, wt / 0.7f * w, p)
            c.restore()
        }
        tp.typeface = Skin.tf; tp.textSize = dp(17f); tp.textAlign = Paint.Align.CENTER
        val ty = h / 2f - (tp.ascent() + tp.descent()) / 2f
        tp.color = withAlpha(ui.ON, ((1f - k) * 255).toInt())
        c.drawText("▶  ЗАПУСТИТЬ ОБОИ", w / 2f, ty - k * dp(10f), tp)
        tp.color = withAlpha(col, (k * 255).toInt())
        c.drawText("■  ОСТАНОВИТЬ", w / 2f, ty + (1f - k) * dp(10f), tp)
        if (!morph.atRest() || wt < 0.7f || running) postInvalidateOnAnimation()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { wx = e.x; wy = e.y; wt = 0f; performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); invalidate() }
            MotionEvent.ACTION_UP -> if (e.x in 0f..width.toFloat() && e.y in 0f..height.toFloat()) onTap(running)
        }
        return true
    }
}

/** Кнопка «Скачать / Экспорт»: заполняется как полоса прогресса и превращается в галочку. Действие запускается на середине. */
class ProgressButton(ctx: Context, private val ui: Ui, private val label: String, private val action: () -> Unit) : View(ctx) {
    private var state = 0
    private var prog = 0f
    private var checkK = 0f
    private var fired = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val check = Path()
    private val seg = Path()

    private fun dp(v: Float) = v * resources.displayMetrics.density

    override fun onMeasure(wSpec: Int, hSpec: Int) { setMeasuredDimension(MeasureSpec.getSize(wSpec), dp(50f).toInt()) }

    fun start() {
        if (state != 0) return
        state = 1; prog = 0f; checkK = 0f; fired = false
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000
            addUpdateListener {
                prog = it.animatedValue as Float
                if (!fired && prog > 0.55f) { fired = true; action() }
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) {
                    state = 2
                    ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 420
                        addUpdateListener { checkK = it.animatedValue as Float; invalidate() }
                        start()
                    }
                    postDelayed({ state = 0; prog = 0f; invalidate() }, 1500)
                }
            })
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        rect.set(dp(3f), dp(3f), w - dp(3f), h - dp(3f))
        val rr = rect.height() / 2f
        p.style = Paint.Style.FILL; p.color = ui.PANEL
        c.drawRoundRect(rect, rr, rr, p)
        if (state >= 1) {
            clip.reset(); clip.addRoundRect(rect, rr, rr, Path.Direction.CW)
            c.save(); c.clipPath(clip)
            p.shader = LinearGradient(0f, 0f, w, 0f, ui.G, lerpColor(ui.G, Color.WHITE, 0.35f), Shader.TileMode.CLAMP)
            c.drawRect(rect.left, rect.top, rect.left + rect.width() * (if (state == 2) 1f else prog), rect.bottom, p)
            p.shader = null
            c.restore()
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.5f); p.color = if (state == 0) ui.LINE else ui.G
        c.drawRoundRect(rect, rr, rr, p)
        tp.typeface = Skin.tf; tp.textSize = dp(15f); tp.textAlign = Paint.Align.CENTER
        val ty = h / 2f - (tp.ascent() + tp.descent()) / 2f
        when (state) {
            0 -> { tp.color = ui.TXT; c.drawText(label, w / 2f, ty, tp) }
            1 -> { tp.color = if (prog > 0.5f) ui.ON else ui.TXT; c.drawText("Сохраняю…  " + (prog * 100).toInt() + "%", w / 2f, ty, tp) }
            else -> {
                check.reset()
                val cx = w / 2f - dp(34f); val cy = h / 2f
                check.moveTo(cx - dp(8f), cy); check.lineTo(cx - dp(2f), cy + dp(6f)); check.lineTo(cx + dp(9f), cy - dp(7f))
                val pm = PathMeasure(check, false)
                seg.reset()
                pm.getSegment(0f, pm.length * checkK, seg, true)
                p.style = Paint.Style.STROKE; p.strokeWidth = dp(3f); p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = ui.ON
                c.drawPath(seg, p)
                tp.color = ui.ON; tp.textAlign = Paint.Align.LEFT
                c.drawText("Готово", cx + dp(18f), ty, tp)
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); start() }
        return true
    }
}

/** Кнопка «Удалить»: нужно удерживать. Крышка корзины открывается, кольцо заполняется, в конце предмет рассыпается. */
class DeleteButton(ctx: Context, private val ui: Ui, private val onDelete: () -> Unit) : View(ctx) {
    private var hold = 0f
    private var holdAnim: ValueAnimator? = null
    private var burst = -1f
    private val part = FloatArray(16 * 4)
    private var shake = 0f
    private var downT = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val rect = RectF()
    private val body = Path()

    private fun dp(v: Float) = v * resources.displayMetrics.density

    override fun onMeasure(wSpec: Int, hSpec: Int) { setMeasuredDimension(dp(46f).toInt(), dp(46f).toInt()) }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val s = dp(1f)
        val col = lerpColor(ui.TXT, RED, hold)
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(2.5f)
        if (hold > 0f && burst < 0f) {
            p.color = RED
            rect.set(cx - dp(20f), cy - dp(20f), cx + dp(20f), cy + dp(20f))
            c.drawArc(rect, -90f, 360f * hold, false, p)
        }
        if (burst < 0f) {
            c.save()
            c.rotate(shake, cx, cy)
            p.strokeWidth = dp(2f); p.color = col
            body.reset()
            body.moveTo(cx - 9 * s, cy - 4 * s); body.lineTo(cx - 7 * s, cy + 12 * s); body.lineTo(cx + 7 * s, cy + 12 * s); body.lineTo(cx + 9 * s, cy - 4 * s)
            c.drawPath(body, p)
            c.drawLine(cx - 3 * s, cy, cx - 3 * s, cy + 8 * s, p)
            c.drawLine(cx + 3 * s, cy, cx + 3 * s, cy + 8 * s, p)
            c.save()
            c.rotate(-hold * 55f, cx - 10 * s, cy - 7 * s)
            c.drawLine(cx - 10 * s, cy - 7 * s, cx + 10 * s, cy - 7 * s, p)
            c.drawLine(cx - 3 * s, cy - 7 * s, cx - 3 * s, cy - 10 * s, p)
            c.drawLine(cx - 3 * s, cy - 10 * s, cx + 3 * s, cy - 10 * s, p)
            c.drawLine(cx + 3 * s, cy - 10 * s, cx + 3 * s, cy - 7 * s, p)
            c.restore()
            c.restore()
        } else {
            p.style = Paint.Style.FILL
            for (i in 0 until 16) {
                val x = cx + part[4 * i] + part[4 * i + 2] * burst * dp(46f)
                val y = cy + part[4 * i + 1] + part[4 * i + 3] * burst * dp(46f) + burst * burst * dp(18f)
                p.color = withAlpha(RED, ((1f - burst) * 255).toInt())
                c.drawCircle(x, y, dp(3f) * (1f - burst * 0.6f), p)
            }
        }
    }

    private fun explode() {
        val rnd = java.util.Random()
        for (i in 0 until 16) {
            part[4 * i] = (rnd.nextFloat() - 0.5f) * dp(14f); part[4 * i + 1] = (rnd.nextFloat() - 0.5f) * dp(14f)
            val a = rnd.nextFloat() * 6.2831855f
            part[4 * i + 2] = cos(a) * (0.4f + rnd.nextFloat()); part[4 * i + 3] = sin(a) * (0.4f + rnd.nextFloat()) - 0.3f
        }
        burst = 0f
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 480
            addUpdateListener { burst = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { onDelete() } })
            start()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (burst >= 0f) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                downT = System.currentTimeMillis()
                holdAnim?.cancel()
                holdAnim = ValueAnimator.ofFloat(hold, 1f).apply {
                    duration = ((1f - hold) * 700).toLong()
                    interpolator = android.view.animation.LinearInterpolator()
                    addUpdateListener { hold = it.animatedValue as Float; invalidate() }
                    addListener(object : AnimatorListenerAdapter() {
                        var cancelled = false
                        override fun onAnimationCancel(a: Animator) { cancelled = true }
                        override fun onAnimationEnd(a: Animator) {
                            if (!cancelled) { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); explode() }
                        }
                    })
                    start()
                }
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                holdAnim?.cancel()
                val short = System.currentTimeMillis() - downT < 250
                ValueAnimator.ofFloat(hold, 0f).apply {
                    duration = 220
                    addUpdateListener { hold = it.animatedValue as Float; invalidate() }
                    start()
                }
                if (short && e.actionMasked == MotionEvent.ACTION_UP) {
                    ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 380
                        addUpdateListener { shake = sin(it.animatedValue as Float * 25f) * 9f * (1f - it.animatedValue as Float); invalidate() }
                        start()
                    }
                    ui.toast("Удерживай, чтобы удалить")
                }
            }
        }
        return true
    }
}

/** Гипнотический геометрический загрузчик: тоннель вращающихся квадратов и вращающийся куб. Превращается в галочку. */
class LoaderView(ctx: Context, private val col: Int) : View(ctx) {
    var doneK = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val rect = RectF()
    private val vx = floatArrayOf(-1f, 1f, 1f, -1f, -1f, 1f, 1f, -1f)
    private val vy = floatArrayOf(-1f, -1f, 1f, 1f, -1f, -1f, 1f, 1f)
    private val vz = floatArrayOf(-1f, -1f, -1f, -1f, 1f, 1f, 1f, 1f)
    private val ed = intArrayOf(0, 1, 1, 2, 2, 3, 3, 0, 4, 5, 5, 6, 6, 7, 7, 4, 0, 4, 1, 5, 2, 6, 3, 7)
    private val sx = FloatArray(8)
    private val sy = FloatArray(8)
    private val check = Path()
    private val seg = Path()

    private fun dp(v: Float) = v * resources.displayMetrics.density

    override fun onDraw(c: Canvas) {
        val t = SystemClock.uptimeMillis() / 1000f
        val cx = width / 2f; val cy = height / 2f
        val rad = min(width, height) / 2f * 0.92f
        val lk = 1f - doneK
        if (lk > 0.01f) {
            for (i in 0 until 9) {
                val u = ((i + t * 0.9f) % 9f) / 9f
                val s = rad * (0.12f + 0.88f * u)
                p.strokeWidth = dp(1.2f + 2.4f * (1f - u))
                p.color = withAlpha(lerpColor(col, Color.WHITE, 0.25f * (1f - u)), ((1f - u) * 230 * lk).toInt())
                c.save()
                c.rotate(t * 40f + i * 14f + u * 40f, cx, cy)
                rect.set(cx - s, cy - s, cx + s, cy + s)
                c.drawRoundRect(rect, s * 0.18f, s * 0.18f, p)
                c.restore()
            }
            val yaw = t * 1.3f; val pit = t * 0.9f
            val sc = rad * 0.26f * (1f + 0.12f * sin(t * 2f)) * lk
            for (i in 0 until 8) {
                val x1 = vx[i] * cos(yaw) + vz[i] * sin(yaw)
                val z1 = -vx[i] * sin(yaw) + vz[i] * cos(yaw)
                val y2 = vy[i] * cos(pit) - z1 * sin(pit)
                val z2 = vy[i] * sin(pit) + z1 * cos(pit)
                val f = 3.2f / (3.2f - z2)
                sx[i] = cx + x1 * sc * f; sy[i] = cy + y2 * sc * f
            }
            p.strokeWidth = dp(2.2f); p.color = withAlpha(Color.WHITE, (240 * lk).toInt())
            var i = 0
            while (i < ed.size) { c.drawLine(sx[ed[i]], sy[ed[i]], sx[ed[i + 1]], sy[ed[i + 1]], p); i += 2 }
        }
        if (doneK > 0.01f) {
            p.strokeWidth = dp(4f); p.color = col
            c.drawCircle(cx, cy, rad * 0.55f * doneK, p)
            check.reset()
            check.moveTo(cx - rad * 0.22f, cy); check.lineTo(cx - rad * 0.06f, cy + rad * 0.17f); check.lineTo(cx + rad * 0.26f, cy - rad * 0.18f)
            val pm = PathMeasure(check, false)
            seg.reset()
            pm.getSegment(0f, pm.length * ((doneK - 0.3f) / 0.7f).coerceIn(0f, 1f), seg, true)
            p.color = Color.WHITE
            c.drawPath(seg, p)
        }
        postInvalidateOnAnimation()
    }
}

/** Экран ожидания установки: загрузчик → «Успешно! Обои запущены». */
class InstallOverlay(ctx: Context, private val ui: Ui) : FrameLayout(ctx) {
    private val loader = LoaderView(ctx, ui.G)
    private val title = TextView(ctx)
    private val sub = TextView(ctx)
    private val close = TextView(ctx)
    private val h = Handler(Looper.getMainLooper())
    private val dismissRun = Runnable { dismiss() }

    init {
        setBackgroundColor(0xEE000000.toInt())
        isClickable = true
        visibility = GONE
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.addView(loader, LinearLayout.LayoutParams(ui.dp(170), ui.dp(170)))
        title.setTextColor(Color.WHITE); title.textSize = 20f; title.gravity = Gravity.CENTER; title.typeface = Skin.tf
        title.setPadding(ui.dp(24), ui.dp(18), ui.dp(24), ui.dp(4))
        sub.setTextColor(ui.DIM); sub.textSize = 14f; sub.gravity = Gravity.CENTER
        sub.setPadding(ui.dp(24), 0, ui.dp(24), 0)
        close.text = "ЗАКРЫТЬ"; close.setTextColor(ui.G); close.textSize = 15f; close.gravity = Gravity.CENTER
        close.setPadding(ui.dp(24), ui.dp(18), ui.dp(24), ui.dp(10)); close.visibility = GONE
        close.setOnClickListener { dismiss() }
        col.addView(title); col.addView(sub); col.addView(close)
        addView(col, LayoutParams(-2, -2, Gravity.CENTER))
    }

    private fun appear() {
        h.removeCallbacks(dismissRun)
        if (visibility != VISIBLE) { alpha = 0f; visibility = VISIBLE; animate().alpha(1f).setDuration(200).start() }
    }

    fun showWaiting(msg: String, hint: String) {
        appear()
        loader.doneK = 0f; title.text = msg; sub.text = hint; close.visibility = GONE
    }

    fun showSuccess(msg: String) {
        appear()
        title.text = msg; sub.text = ""; close.visibility = GONE
        ValueAnimator.ofFloat(loader.doneK, 1f).apply { duration = 650; addUpdateListener { loader.doneK = it.animatedValue as Float }; start() }
        h.postDelayed(dismissRun, 2600)
    }

    fun showFail(msg: String, hint: String) {
        appear()
        loader.doneK = 0f; title.text = msg; sub.text = hint; close.visibility = VISIBLE
    }

    fun dismiss() {
        h.removeCallbacks(dismissRun)
        animate().alpha(0f).setDuration(220).withEndAction { visibility = GONE }.start()
    }
}

/** Раскрывающийся поиск с бегущей неоновой обводкой. */
class NeonSearch(ctx: Context, private val ui: Ui, hint: String, private val onChange: (String) -> Unit) : FrameLayout(ctx) {
    private val k = Spring(0f, 0f, 320f, 26f)
    private val et = EditText(ctx)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val mat = Matrix()
    private var sweep: SweepGradient? = null
    private var lastT = 0L

    private fun dp(v: Float) = v * resources.displayMetrics.density

    init {
        setWillNotDraw(false)
        et.hint = hint; et.setHintTextColor(ui.DIM); et.setTextColor(ui.TXT); et.textSize = 15f
        et.background = null; et.isSingleLine = true; et.imeOptions = EditorInfo.IME_ACTION_SEARCH
        et.visibility = INVISIBLE
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { onChange(s?.toString() ?: "") }
        })
        addView(et, LayoutParams(-1, -1).apply { leftMargin = ui.dp(42); rightMargin = ui.dp(40) })
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(ui.dp(46), MeasureSpec.EXACTLY))
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        sweep = SweepGradient(w / 2f, h / 2f, intArrayOf(ui.G, Color.WHITE, 0xFFB07CFF.toInt(), ui.G), null)
    }

    private fun capW() = dp(46f) + (width - dp(46f)) * k.x.coerceIn(0f, 1.02f)

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastT == 0L) 0.016f else (now - lastT) / 1000f
        lastT = now
        k.step(dt)
        rect.set(dp(2f), dp(2f), capW() - dp(2f), height - dp(2f))
        p.style = Paint.Style.FILL; p.color = withAlpha(ui.PANEL, 235)
        c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, p)
    }

    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        val sw = sweep
        if (sw != null) {
            mat.setRotate((SystemClock.uptimeMillis() % 3000L) / 3000f * 360f, width / 2f, height / 2f)
            sw.setLocalMatrix(mat)
            p.shader = sw; p.style = Paint.Style.STROKE
            p.strokeWidth = dp(5f); p.alpha = 60
            c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, p)
            p.strokeWidth = dp(2f); p.alpha = 255
            c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, p)
            p.shader = null
        }
        val cy = height / 2f
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(2f); p.color = ui.TXT; p.strokeCap = Paint.Cap.ROUND
        c.drawCircle(dp(21f), cy - dp(2f), dp(6f), p)
        c.drawLine(dp(25.5f), cy + dp(2.5f), dp(30f), cy + dp(7f), p)
        if (k.x > 0.9f && et.text.isNotEmpty()) {
            p.style = Paint.Style.FILL; p.textSize = dp(16f); p.textAlign = Paint.Align.CENTER
            c.drawText("✕", capW() - dp(22f), cy + dp(6f), p)
        }
        if (!k.atRest() || true) postInvalidateOnAnimation()
    }

    private fun expand() {
        k.target = 1f
        et.visibility = VISIBLE
        et.requestFocus()
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(et, 0)
        invalidate()
    }

    private fun collapse() {
        k.target = 0f
        et.setText("")
        et.clearFocus()
        et.visibility = INVISIBLE
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0)
        invalidate()
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            if (k.target < 0.5f && e.x <= dp(46f)) { expand(); return true }
            if (k.target > 0.5f && e.x > capW() - dp(38f)) { if (et.text.isNotEmpty()) et.setText("") else collapse(); return true }
        }
        return false
    }

    override fun onTouchEvent(e: MotionEvent): Boolean = true
}

/** Карусель с магнитным притягиванием: ближайшая к центру карточка подсвечивается и выбирается. */
class GlideCarousel(ctx: Context, private val ui: Ui, private val labels: List<String>, sel: Int, private val onSel: (Int) -> Unit) : HorizontalScrollView(ctx) {
    private val row = LinearLayout(ctx)
    private val cards = ArrayList<TextView>()
    private val cardW = ui.dp(116)
    private val gap = ui.dp(10)
    private var cur = sel.coerceIn(0, max(0, labels.size - 1))
    private val h = Handler(Looper.getMainLooper())
    private var lastX = -1
    private val snapRun = object : Runnable {
        override fun run() {
            if (scrollX == lastX) snap() else { lastX = scrollX; h.postDelayed(this, 70) }
        }
    }

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        row.orientation = LinearLayout.HORIZONTAL
        addView(row)
        for (i in labels.indices) {
            val tv = TextView(ctx)
            tv.text = labels[i]; tv.gravity = Gravity.CENTER; tv.textSize = 14f; tv.typeface = Skin.tf
            tv.maxLines = 3; tv.setPadding(ui.dp(8), 0, ui.dp(8), 0)
            tv.setOnClickListener { cur = i; smoothScrollTo(i * (cardW + gap), 0); mark(); onSel(i) }
            cards.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(cardW, ui.dp(78)).apply { marginEnd = gap })
        }
        mark()
    }

    private fun mark() {
        for (i in cards.indices) {
            val on = i == cur
            cards[i].setTextColor(if (on) ui.ON else ui.TXT)
            cards[i].background = ui.bg(if (on) ui.G else ui.PANEL, if (on) ui.G else ui.LINE, 18)
        }
    }

    override fun onSizeChanged(w: Int, hh: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, hh, ow, oh)
        val pad = (w - cardW) / 2
        row.setPadding(pad, ui.dp(6), pad - gap, ui.dp(6))
        post { scrollTo(cur * (cardW + gap), 0); transform() }
    }

    private fun transform() {
        val mid = scrollX + width / 2f
        for (i in cards.indices) {
            val cc = cards[i].left + cards[i].width / 2f
            val d = min(1f, abs(mid - cc) / (cardW + gap))
            val s = 1f - 0.18f * d
            cards[i].scaleX = s; cards[i].scaleY = s; cards[i].alpha = 1f - 0.5f * d
        }
    }

    override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) {
        super.onScrollChanged(l, t, ol, ot)
        transform()
    }

    private fun snap() {
        val i = Math.round(scrollX / (cardW + gap).toFloat()).coerceIn(0, max(0, labels.size - 1))
        smoothScrollTo(i * (cardW + gap), 0)
        if (i != cur) { cur = i; mark(); performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onSel(i) }
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val r = super.onTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            h.removeCallbacks(snapRun); lastX = -1; h.postDelayed(snapRun, 90)
        }
        return r
    }

    val current: Int get() = cur
}

/** Капсульный слайдер: подпись и значение внутри, ползунок увеличивается под пальцем, на шагах лёгкая вибрация. */
class CapsuleSlider(ctx: Context, private val ui: Ui, private val label: String, private val lo: Float, private val hi: Float,
                    v0: Float, private val fmt: (Float) -> String, private val onV: (Float) -> Unit) : View(ctx) {
    private var v = v0.coerceIn(lo, hi)
    private val press = Spring(0f, 0f, 420f, 26f)
    private var lastBucket = -1
    private var lastT = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val fillR = RectF()

    private fun dp(x: Float) = x * resources.displayMetrics.density

    override fun onMeasure(wSpec: Int, hSpec: Int) { setMeasuredDimension(MeasureSpec.getSize(wSpec), dp(50f).toInt()) }

    private fun frac() = if (hi > lo) (v - lo) / (hi - lo) else 0f

    override fun onDraw(c: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = if (lastT == 0L) 0.016f else (now - lastT) / 1000f
        lastT = now
        press.step(dt)
        val w = width.toFloat(); val h = height.toFloat()
        val th = dp(40f)
        rect.set(dp(2f), (h - th) / 2f, w - dp(2f), (h + th) / 2f)
        val rr = th / 2f
        p.style = Paint.Style.FILL; p.color = withAlpha(ui.DARK, 235)
        c.drawRoundRect(rect, rr, rr, p)
        val kr = dp(14f) + dp(3f) * press.x
        val kx = rect.left + kr + dp(2f) + (rect.width() - 2 * kr - dp(4f)) * frac()
        fillR.set(rect.left, rect.top, kx + kr, rect.bottom)
        p.shader = LinearGradient(rect.left, 0f, fillR.right, 0f, withAlpha(ui.G, 200), ui.G, Shader.TileMode.CLAMP)
        c.drawRoundRect(fillR, rr, rr, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.2f); p.color = ui.LINE
        c.drawRoundRect(rect, rr, rr, p)
        tp.typeface = Skin.tf
        val ty = h / 2f - 0.5f * (tp.ascent() + tp.descent())
        val vt = fmt(v)
        // подпись и значение рисуются дважды: поверх заливки и поверх пустой части
        for (pass in 0..1) {
            c.save()
            if (pass == 0) c.clipRect(fillR.left, 0f, kx, h) else c.clipRect(kx, 0f, w, h)
            tp.color = if (pass == 0) ui.ON else ui.TXT
            tp.textAlign = Paint.Align.LEFT; tp.textSize = dp(13f)
            c.drawText(label, rect.left + dp(18f), ty, tp)
            tp.textAlign = Paint.Align.RIGHT; tp.textSize = dp(14f + 3f * press.x); tp.isFakeBoldText = true
            c.drawText(vt, rect.right - dp(18f), ty, tp)
            tp.isFakeBoldText = false
            c.restore()
        }
        // ползунок со свечением и динамической иконкой
        p.style = Paint.Style.FILL; p.color = withAlpha(ui.G, (60 + 50 * press.x).toInt())
        c.drawCircle(kx, h / 2f, kr + dp(4f) + dp(4f) * press.x, p)
        p.color = Color.WHITE
        c.drawCircle(kx, h / 2f, kr, p)
        p.color = ui.G
        c.drawCircle(kx, h / 2f, dp(3f) + dp(5f) * frac(), p)
        if (!press.atRest()) postInvalidateOnAnimation()
    }

    private fun setFromX(x: Float) {
        val kr = dp(14f)
        val f = ((x - dp(2f) - kr) / (width - dp(4f) - 2 * kr)).coerceIn(0f, 1f)
        v = lo + (hi - lo) * f
        val b = (f * 20).toInt()
        if (b != lastBucket) { lastBucket = b; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        onV(v)
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { parent?.requestDisallowInterceptTouchEvent(true); press.target = 1f; setFromX(e.x); postInvalidateOnAnimation() }
            MotionEvent.ACTION_MOVE -> setFromX(e.x)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { press.target = 0f; postInvalidateOnAnimation() }
        }
        return true
    }
}
