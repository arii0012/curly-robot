package com.codewall
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.min

/** Карточка-«переворот»: спереди только название (без предпросмотра), по нажатию переворачивается и применяет фигуру. */
class FlipCard(ctx: Context, private val ui: Ui, private val title: String, private val glyph: String,
               private val loader: () -> Bitmap?, flipped: Boolean) : View(ctx) {
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bp = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bmp: Bitmap? = null
    private val dst = RectF()

    init {
        cameraDistance = 9000f * ctx.resources.displayMetrics.density
        background = ui.bg(if (flipped) Skin.chipOn() else ui.PANEL, if (flipped) ui.G else ui.LINE, 18)
        rotationY = if (flipped) 180f else 0f
        bp.colorFilter = PorterDuffColorFilter(ui.G, PorterDuff.Mode.SRC_IN)
    }

    fun flip(onEnd: () -> Unit) {
        background = ui.bg(Skin.chipOn(), ui.G, 18)
        animate().rotationY(180f).setDuration(460).setInterpolator(OvershootInterpolator(0.9f)).withEndAction { onEnd() }.start()
    }

    private fun fitText(s: String, base: Float, maxW: Float): Float {
        tp.textSize = base
        val m = tp.measureText(s)
        return if (m > maxW) base * maxW / m else base
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        tp.typeface = Skin.tf
        if (rotationY < 90f) {
            tp.color = ui.G; tp.textSize = h * 0.34f
            c.drawText(glyph, w / 2, h * 0.52f, tp)
            tp.color = ui.TXT; tp.textSize = fitText(title, h * 0.15f, w * 0.9f)
            c.drawText(title, w / 2, h * 0.86f, tp)
        } else {
            c.save()
            c.scale(-1f, 1f, w / 2, h / 2)
            if (bmp == null) bmp = loader()
            val b = bmp
            if (b != null) {
                val k = min((w * 0.7f) / b.width, (h * 0.6f) / b.height)
                val bw = b.width * k; val bh = b.height * k
                dst.set((w - bw) / 2, h * 0.08f, (w + bw) / 2, h * 0.08f + bh)
                c.drawBitmap(b, null, dst, bp)
            }
            tp.color = ui.G; tp.textSize = fitText("✓ $title", h * 0.14f, w * 0.9f)
            c.drawText("✓ $title", w / 2, h * 0.93f, tp)
            c.restore()
        }
    }
}
