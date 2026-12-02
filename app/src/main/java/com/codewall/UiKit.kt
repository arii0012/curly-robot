package com.codewall
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import kotlin.math.cos
import kotlin.math.sin

/** Кнопка с заливкой, которая поднимается снизу при нажатии. */
class RiseButton(ctx: Context) : Button(ctx) {
    var riseColor = 0x30FFFFFF
    private var rise = 0f
    private var anim: ValueAnimator? = null
    private val pt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> go(1f)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> go(0f)
        }
        return super.onTouchEvent(e)
    }

    private fun go(to: Float) {
        anim?.cancel()
        anim = ValueAnimator.ofFloat(rise, to).apply {
            duration = 260
            interpolator = DecelerateInterpolator()
            addUpdateListener { rise = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        if (rise > 0.001f) {
            val w = width.toFloat(); val h = height.toFloat()
            val rr = w * 0.8f
            clip.reset()
            clip.addRoundRect(0f, 0f, w, h, h * 0.4f, h * 0.4f, Path.Direction.CW)
            c.save()
            c.clipPath(clip)
            pt.color = riseColor
            c.drawCircle(w / 2f, h + rr - rise * (rr + h * 0.75f), rr, pt)
            c.restore()
        }
        super.onDraw(c)
    }
}

/** Логотип с электрическими разрядами вокруг (анимация). */
class ElectricLogoView(ctx: Context, private val color: Int) : View(ctx) {
    private val logo = ctx.getDrawable(R.drawable.ic_avatar)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val rnd = java.util.Random()
    private val arcs = FloatArray(3 * 16)
    private var lastGen = 0L

    private fun regen(r0: Float) {
        for (k in 0 until 3) {
            val a0 = rnd.nextFloat() * 6.2831855f
            val len = 0.7f + rnd.nextFloat() * 1.0f
            for (i in 0 until 8) {
                val a = a0 + len * i / 7f
                val rr = r0 * (1.02f + (rnd.nextFloat() - 0.5f) * (if (i == 0 || i == 7) 0.05f else 0.34f))
                arcs[k * 16 + 2 * i] = cos(a) * rr
                arcs[k * 16 + 2 * i + 1] = sin(a) * rr
            }
        }
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        val side = (minOf(w, h) * 0.62f).toInt()
        logo?.setBounds((cx - side / 2f).toInt(), (cy - side / 2f).toInt(), (cx + side / 2f).toInt(), (cy + side / 2f).toInt())
        logo?.draw(c)
        val now = System.currentTimeMillis()
        val r0 = side * 0.52f
        if (now - lastGen > 90) { regen(r0); lastGen = now }
        val flick = if (rnd.nextInt(7) == 0) 0.45f else 1f
        for (k in 0 until 3) {
            path.reset()
            for (i in 0 until 8) {
                val x = cx + arcs[k * 16 + 2 * i]; val y = cy + arcs[k * 16 + 2 * i + 1]
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            glow.color = color; glow.strokeWidth = w * 0.07f; glow.alpha = (50 * flick).toInt(); c.drawPath(path, glow)
            glow.strokeWidth = w * 0.035f; glow.alpha = (130 * flick).toInt(); c.drawPath(path, glow)
            glow.color = Color.WHITE; glow.strokeWidth = w * 0.015f; glow.alpha = (255 * flick).toInt(); c.drawPath(path, glow)
        }
        postInvalidateDelayed(40)
    }
}
