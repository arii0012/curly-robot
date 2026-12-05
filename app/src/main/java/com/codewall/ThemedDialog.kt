package com.codewall
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** ScrollView с ограничением высоты: длинные списки в диалоге прокручиваются, а не вылезают за экран. */
class MaxScroll(ctx: Context, private val maxH: Int) : ScrollView(ctx) {
    override fun onMeasure(w: Int, h: Int) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST)) }
}

/**
 * Диалог в стиле выбранной темы приложения: закруглённая панель с рамкой, значки у пунктов, кнопки-таблетки.
 * Используется вместо серых системных окон выбора.
 */
class ThemedDialog(private val act: Activity, private val ui: Ui) {
    private var titleT: String? = null
    private var msg: String? = null
    private var glyphs: List<String>? = null
    private var names: List<String> = emptyList()
    private var sel = -1
    private var onPick: ((Int) -> Unit)? = null
    private var custom: View? = null
    private val buttons = ArrayList<Triple<String, Boolean, () -> Unit>>()
    private var cancelable = true

    fun title(t: String) = apply { titleT = t }
    fun message(m: String) = apply { msg = m }
    fun view(v: View) = apply { custom = v }
    fun cancelable(c: Boolean) = apply { cancelable = c }
    fun items(g: List<String>?, n: List<String>, selected: Int = -1, pick: (Int) -> Unit) = apply { glyphs = g; names = n; sel = selected; onPick = pick }
    fun button(text: String, primary: Boolean = false, click: () -> Unit = {}) = apply { buttons.add(Triple(text, primary, click)) }

    fun show(): Dialog {
        val d = Dialog(act)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val card = LinearLayout(act)
        card.orientation = LinearLayout.VERTICAL
        card.background = ui.bg(ui.BG, ui.G, 26)
        card.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(12))
        if (titleT != null) {
            val t = TextView(act)
            t.text = titleT; t.setTextColor(ui.TXT); t.textSize = 19f; t.typeface = Skin.tf
            t.setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(10))
            card.addView(t)
        }
        if (msg != null) {
            val m = TextView(act)
            m.text = msg; m.setTextColor(ui.DIM); m.textSize = 14f
            m.setLineSpacing(0f, 1.12f)
            m.setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(10))
            card.addView(m)
        }
        val body = LinearLayout(act)
        body.orientation = LinearLayout.VERTICAL
        if (custom != null) body.addView(custom)
        for (i in names.indices) {
            val row = LinearLayout(act)
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(ui.dp(8), ui.dp(7), ui.dp(10), ui.dp(7))
            row.background = if (i == sel) ui.bg(Skin.chipOn(), ui.G, 16) else null
            val g = glyphs
            if (g != null) {
                val gt = TextView(act)
                gt.text = g.getOrElse(i) { "•" }; gt.textSize = 19f; gt.gravity = Gravity.CENTER; gt.setTextColor(ui.G)
                gt.background = ui.bg(ui.PANEL, ui.LINE, 12)
                row.addView(gt, LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)).apply { marginEnd = ui.dp(12) })
            }
            val nt = TextView(act)
            nt.text = names[i]; nt.setTextColor(if (i == sel) ui.ON else ui.TXT); nt.textSize = 16f; nt.typeface = Skin.tf
            row.addView(nt, LinearLayout.LayoutParams(0, -2, 1f))
            if (i == sel) { val ck = TextView(act); ck.text = "✓"; ck.setTextColor(ui.ON); ck.textSize = 16f; row.addView(ck) }
            row.setOnClickListener { ui.hap(row); d.dismiss(); onPick?.invoke(i) }
            body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(3) })
        }
        val maxH = (act.resources.displayMetrics.heightPixels * 0.62f).toInt()
        val sv = MaxScroll(act, maxH)
        sv.isVerticalScrollBarEnabled = false
        sv.addView(body)
        card.addView(sv, LinearLayout.LayoutParams(-1, -2))
        if (buttons.isNotEmpty()) {
            val br = LinearLayout(act)
            br.gravity = Gravity.END or Gravity.CENTER_VERTICAL
            br.setPadding(0, ui.dp(10), 0, 0)
            for ((text, primary, click) in buttons) {
                val b = TextView(act)
                b.text = text; b.textSize = 14f; b.typeface = Skin.tf; b.gravity = Gravity.CENTER
                b.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10))
                if (primary) { b.setTextColor(ui.ON); b.background = ui.bg(ui.G, ui.G, 18) } else b.setTextColor(ui.G)
                b.setOnClickListener { ui.hap(b); d.dismiss(); click() }
                br.addView(b, LinearLayout.LayoutParams(-2, -2).apply { marginStart = ui.dp(6) })
            }
            card.addView(br, LinearLayout.LayoutParams(-1, -2))
        }
        d.setContentView(card)
        d.setCancelable(cancelable)
        d.setCanceledOnTouchOutside(cancelable)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((act.resources.displayMetrics.widthPixels * 0.9f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.62f)
        }
        card.alpha = 0f; card.scaleX = 0.92f; card.scaleY = 0.92f
        d.show()
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
        return d
    }
}
