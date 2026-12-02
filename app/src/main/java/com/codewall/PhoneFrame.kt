package com.codewall
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout

/** Рамка телефона вокруг предпросмотра: корпус, кнопки, камера-«капля». При касании (если tilt=true) корпус наклоняется в 3D. */
class PhoneFrame(ctx: Context, private val ui: Ui, private val tilt: Boolean) : FrameLayout(ctx) {
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    init {
        setWillNotDraw(false)
        val b = ui.dp(6)
        setPadding(b, b, b, b)
        cameraDistance = 9000f * ctx.resources.displayMetrics.density
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val rad = ui.dp(30).toFloat()
        body.color = 0xFF14171C.toInt()
        rect.set(0f, 0f, w, h)
        c.drawRoundRect(rect, rad, rad, body)
        line.color = ui.LINE; line.strokeWidth = ui.dp(1).toFloat()
        rect.set(line.strokeWidth / 2, line.strokeWidth / 2, w - line.strokeWidth / 2, h - line.strokeWidth / 2)
        c.drawRoundRect(rect, rad, rad, line)
        // боковые кнопки
        body.color = 0xFF2A2F37.toInt()
        val bw = ui.dp(2).toFloat()
        rect.set(w - bw + 1f, h * 0.22f, w + 1f, h * 0.22f + ui.dp(34)); c.drawRoundRect(rect, bw, bw, body)
        rect.set(-1f, h * 0.18f, bw - 1f, h * 0.18f + ui.dp(22)); c.drawRoundRect(rect, bw, bw, body)
        rect.set(-1f, h * 0.18f + ui.dp(30), bw - 1f, h * 0.18f + ui.dp(52)); c.drawRoundRect(rect, bw, bw, body)
    }

    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        // камера-«капля» поверх картинки
        body.color = 0xFF000000.toInt()
        c.drawCircle(width / 2f, ui.dp(14).toFloat(), ui.dp(4).toFloat(), body)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (tilt && width > 0) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    animate().cancel()
                    rotationY = ((ev.x / width) - 0.5f) * 16f
                    rotationX = -((ev.y / height) - 0.5f) * 12f
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    animate().rotationX(0f).rotationY(0f).setDuration(420).setInterpolator(OvershootInterpolator(1.4f)).start()
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}
