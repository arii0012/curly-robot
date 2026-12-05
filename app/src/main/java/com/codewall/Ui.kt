package com.codewall
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.*

class Ui(private val a: Activity) {
    val G: Int get() = Skin.accent
    val DIM: Int get() = Skin.cur.dim
    val LINE: Int get() = Skin.cur.line
    val DARK: Int get() = Skin.cur.panel2
    val PANEL: Int get() = Skin.cur.panel
    val TXT: Int get() = Skin.cur.text
    val BG: Int get() = Skin.cur.bg
    val ON: Int get() = Skin.onAccent()

    fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    fun toast(m: String) { Toast.makeText(a, m, Toast.LENGTH_SHORT).show() }
    fun hap(v: View) { v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

    fun bg(fill: Int, stroke: Int, rad: Int = 16): PanelDrawable {
        val sk = Skin.cur
        var f = fill
        if ((fill == sk.panel || fill == sk.panel2) && sk.panelAlpha < 1f) f = (fill and 0x00FFFFFF) or ((sk.panelAlpha * 255f).toInt() shl 24)
        return PanelDrawable(f, stroke, dp(rad).toFloat() * Skin.radius, dp(1).toFloat() * sk.strokeDp, sk.kind, sk.accent2)
    }

    fun card(root: LinearLayout, tag: String, title: String): LinearLayout {
        val c = LinearLayout(a)
        c.orientation = LinearLayout.VERTICAL
        c.background = bg(PANEL, LINE, 24)
        c.setPadding(dp(18), dp(14), dp(18), dp(16))
        if (tag.isNotEmpty()) {
            val t1 = TextView(a)
            t1.text = tag; t1.setTextColor(G); t1.textSize = 12f; t1.typeface = Typeface.MONOSPACE
            c.addView(t1)
        }
        val t2 = TextView(a)
        t2.text = title; t2.setTextColor(TXT); t2.textSize = 19f; t2.typeface = Skin.tf
        t2.setPadding(0, dp(3), 0, dp(10))
        c.addView(t2)
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.bottomMargin = dp(10)
        root.addView(c, lp)
        return c
    }

    fun note(c: LinearLayout, t: String): TextView {
        val tv = TextView(a)
        tv.text = t; tv.setTextColor(DIM); tv.textSize = 13f
        tv.setPadding(0, dp(8), 0, 0)
        c.addView(tv)
        return tv
    }

    fun btn(c: LinearLayout, t: String, accent: Boolean, click: () -> Unit) {
        val b = RiseButton(a)
        b.riseColor = if (accent) ((ON and 0x00FFFFFF) or 0x38000000) else 0x22FFFFFF
        b.text = t; b.typeface = Skin.tf
        b.setTextColor(if (accent) ON else TXT)
        b.background = bg(if (accent) G else DARK, if (accent) G else LINE, 20)
        b.setOnClickListener { hap(b); click() }
        val lp = LinearLayout.LayoutParams(-1, dp(50))
        lp.bottomMargin = dp(8)
        c.addView(b, lp)
    }

    fun small(row: LinearLayout, t: String, click: () -> Unit) {
        val tv = TextView(a)
        tv.text = t; tv.setTextColor(G); tv.textSize = 12f; tv.gravity = Gravity.CENTER
        tv.setPadding(dp(10), dp(6), dp(10), dp(6))
        tv.setOnClickListener { hap(tv); click() }
        row.addView(tv)
    }

    /** Плитка-кнопка с глифом сверху. */
    fun tile(row: LinearLayout, glyph: String, label: String, primary: Boolean, click: () -> Unit) {
        val t = LinearLayout(a)
        t.orientation = LinearLayout.VERTICAL; t.gravity = Gravity.CENTER
        t.background = bg(if (primary) G else PANEL, if (primary) G else LINE, 20)
        val g = TextView(a)
        g.text = glyph; g.textSize = 24f; g.setTextColor(if (primary) ON else G); g.gravity = Gravity.CENTER
        val l = TextView(a)
        l.text = label; l.textSize = 12f; l.typeface = Typeface.DEFAULT_BOLD; l.setTextColor(if (primary) ON else TXT); l.gravity = Gravity.CENTER
        t.addView(g); t.addView(l)
        t.setOnClickListener { hap(t); click() }
        row.addView(t, LinearLayout.LayoutParams(0, dp(84), 1f).apply { marginEnd = dp(8) })
    }

    private val openSec = HashMap<String, Boolean>()

    /** Сворачиваемый раздел. Состояние (открыт/закрыт) запоминается по названию. help — подсказка по значку «?». */
    fun section(root: LinearLayout, title: String, defOpen: Boolean = true, help: String? = null): LinearLayout {
        val outer = LinearLayout(a)
        outer.orientation = LinearLayout.VERTICAL
        outer.background = bg(PANEL, LINE, 22)
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(16), dp(11), dp(12), dp(11))
        val t = TextView(a)
        t.text = title; t.setTextColor(TXT); t.textSize = 16f; t.typeface = Skin.tf
        head.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
        if (help != null) {
            val q = TextView(a)
            q.text = "?"; q.textSize = 14f; q.gravity = Gravity.CENTER; q.setTextColor(G); q.typeface = Skin.tf
            q.background = bg(DARK, LINE, 14)
            q.setOnClickListener { hap(q); AlertDialog.Builder(a).setTitle(title).setMessage(help).setPositiveButton("ПОНЯТНО", null).show() }
            head.addView(q, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(10) })
        }
        val chev = TextView(a)
        chev.text = "▾"; chev.setTextColor(DIM); chev.textSize = 16f
        head.addView(chev)
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(dp(16), 0, dp(16), dp(12))
        var open = openSec[title] ?: defOpen
        fun refresh(anim: Boolean) {
            body.visibility = if (open) View.VISIBLE else View.GONE
            chev.rotation = if (open) 0f else -90f
            if (anim && open) { body.alpha = 0f; body.animate().alpha(1f).setDuration(180).start() }
        }
        head.setOnClickListener { hap(head); open = !open; openSec[title] = open; refresh(true) }
        refresh(false)
        outer.addView(head)
        outer.addView(body)
        root.addView(outer, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        return body
    }

    /** Компактная плитка 4 в ряд: значок и короткая подпись. */
    fun tile4(row: LinearLayout, glyph: String, label: String, click: () -> Unit) {
        val t = LinearLayout(a)
        t.orientation = LinearLayout.VERTICAL; t.gravity = Gravity.CENTER
        t.background = bg(PANEL, LINE, 18)
        val g = TextView(a)
        g.text = glyph; g.textSize = 21f; g.setTextColor(G); g.gravity = Gravity.CENTER
        val l = TextView(a)
        l.text = label; l.textSize = 10.5f; l.setTextColor(TXT); l.gravity = Gravity.CENTER; l.maxLines = 1; l.typeface = Skin.tf
        t.addView(g); t.addView(l)
        t.setOnClickListener { hap(t); click() }
        row.addView(t, LinearLayout.LayoutParams(0, dp(66), 1f).apply { marginEnd = dp(6) })
    }

    /** Квадратная кнопка со значком для верхней панели. */
    fun iconBtn(row: LinearLayout, glyph: String, click: () -> Unit) {
        val tv = TextView(a)
        tv.text = glyph; tv.textSize = 16f; tv.gravity = Gravity.CENTER; tv.setTextColor(TXT); tv.typeface = Skin.tf
        tv.background = bg(PANEL, LINE, 18)
        tv.setOnClickListener { hap(tv); click() }
        row.addView(tv, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(6) })
    }

    /** Плавное последовательное появление блоков страницы (как «анимированный список»). */
    fun stagger(parent: LinearLayout) {
        val n = minOf(parent.childCount, 14)
        for (i in 0 until n) {
            val v = parent.getChildAt(i)
            v.alpha = 0f
            v.translationY = dp(18).toFloat()
            v.animate().alpha(1f).translationY(0f).setStartDelay(i * 40L).setDuration(280).start()
        }
    }

    fun chips(c: LinearLayout, labels: List<String>, sel: Int, onSel: (Int) -> Unit) {
        val row = LinearLayout(a)
        val tvs = ArrayList<TextView>()
        fun paintAll(s: Int) {
            for (i in tvs.indices) {
                val on = i == s
                tvs[i].background = bg(if (on) Skin.chipOn() else DARK, if (on) G else LINE, 14)
                tvs[i].setTextColor(if (on) TXT else DIM)
            }
        }
        for (i in labels.indices) {
            val tv = TextView(a)
            tv.text = labels[i]; tv.typeface = Skin.tf
            tv.gravity = Gravity.CENTER
            tv.textSize = if (labels.size >= 5) 12f else if (labels.size == 4) 13f else 15f
            tv.setOnClickListener { hap(tv); paintAll(i); onSel(i) }
            tvs.add(tv)
            val lp = LinearLayout.LayoutParams(0, dp(46), 1f)
            lp.marginEnd = dp(6)
            row.addView(tv, lp)
        }
        paintAll(sel)
        val lp2 = LinearLayout.LayoutParams(-1, -2)
        lp2.bottomMargin = dp(6)
        c.addView(row, lp2)
    }

    /** Меню разделов с «жидким» индикатором: он плавно переезжает на выбранный пункт. */
    fun seg(c: LinearLayout, labels: List<String>, sel: Int, onSel: (Int) -> Unit) {
        val hs = HorizontalScrollView(a)
        hs.isHorizontalScrollBarEnabled = false
        val fl = FrameLayout(a)
        fl.background = bg(PANEL, LINE, 22)
        fl.setPadding(dp(4), dp(4), dp(4), dp(4))
        val ind = View(a)
        ind.background = bg(G, G, 18)
        fl.addView(ind, FrameLayout.LayoutParams(dp(10), dp(36)))
        val row = LinearLayout(a)
        fl.addView(row)
        hs.addView(fl)
        val tvs = ArrayList<TextView>()
        var anim: ValueAnimator? = null
        fun paintAll(s: Int) { for (i in tvs.indices) tvs[i].setTextColor(if (i == s) ON else TXT) }
        fun place(s: Int, animate: Boolean) {
            val tv = tvs[s]
            val tx = tv.left.toFloat(); val tw = tv.width
            anim?.cancel()
            if (!animate || tw == 0) { ind.translationX = tx; ind.layoutParams.width = tw; ind.requestLayout(); return }
            val x0 = ind.translationX; val w0 = ind.layoutParams.width
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 320
                interpolator = OvershootInterpolator(0.9f)
                addUpdateListener {
                    val k = it.animatedValue as Float
                    ind.translationX = x0 + (tx - x0) * k
                    ind.layoutParams.width = (w0 + (tw - w0) * k).toInt().coerceAtLeast(dp(8))
                    ind.requestLayout()
                }
                start()
            }
        }
        for (i in labels.indices) {
            val tv = TextView(a)
            tv.text = labels[i]; tv.textSize = 14f; tv.gravity = Gravity.CENTER; tv.typeface = Skin.tf
            tv.setPadding(dp(16), 0, dp(16), 0)
            tv.setOnClickListener { hap(tv); paintAll(i); place(i, true); onSel(i) }
            tvs.add(tv)
            row.addView(tv, LinearLayout.LayoutParams(-2, dp(36)))
        }
        paintAll(sel)
        fl.post { place(sel, false); hs.scrollTo(maxOf(0, tvs[sel].left - dp(60)), 0) }
        c.addView(hs, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    /** Маленький переключатель-«таблетка» для полосы быстрых настроек. */
    fun pill(row: LinearLayout, label: String, v0: Boolean, onChange: (Boolean) -> Unit) {
        val tv = TextView(a)
        var on = v0
        fun paintIt() {
            tv.background = bg(if (on) Skin.chipOn() else PANEL, if (on) G else LINE, 20)
            tv.setTextColor(if (on) TXT else DIM)
        }
        tv.text = label; tv.textSize = 13f; tv.gravity = Gravity.CENTER; tv.typeface = Skin.tf
        tv.setPadding(dp(14), 0, dp(14), 0)
        paintIt()
        tv.setOnClickListener { hap(tv); on = !on; paintIt(); onChange(on) }
        row.addView(tv, LinearLayout.LayoutParams(-2, dp(36)).apply { marginEnd = dp(6) })
    }

    /** Акцентная кнопка-«таблетка» (действие, а не переключатель). */
    fun action(row: LinearLayout, label: String, click: () -> Unit) {
        val tv = TextView(a)
        tv.text = label; tv.textSize = 13f; tv.gravity = Gravity.CENTER; tv.typeface = Skin.tf
        tv.setTextColor(ON); tv.setPadding(dp(14), 0, dp(14), 0)
        tv.background = bg(G, G, 20)
        tv.setOnClickListener { hap(tv); click() }
        row.addView(tv, LinearLayout.LayoutParams(-2, dp(36)).apply { marginEnd = dp(6) })
    }

    fun swatches(c: LinearLayout, colors: IntArray, sel: Int, onSel: (Int) -> Unit) {
        val row = LinearLayout(a)
        val views = ArrayList<View>()
        fun paintAll(s: Int) {
            for (i in views.indices) {
                val g = GradientDrawable()
                g.setShape(GradientDrawable.OVAL)
                g.setColor(colors[i])
                g.setStroke(dp(if (i == s) 3 else 1), if (i == s) TXT else LINE)
                views[i].background = g
            }
        }
        for (i in colors.indices) {
            val v = View(a)
            v.setOnClickListener { hap(v); paintAll(i); onSel(i) }
            views.add(v)
            val lp = LinearLayout.LayoutParams(0, dp(36), 1f)
            lp.marginEnd = dp(8)
            row.addView(v, lp)
        }
        paintAll(sel)
        val lp2 = LinearLayout.LayoutParams(-1, -2)
        lp2.bottomMargin = dp(10)
        c.addView(row, lp2)
    }

    /** Капсульный слайдер: подпись и значение внутри, ползунок растёт под пальцем, на шагах вибрация. */
    fun slider(c: LinearLayout, label: String, lo: Float, hi: Float, v0: Float,
               fmt: (Float) -> String = { "%.1f×".format(it) }, onV: (Float) -> Unit) {
        c.addView(CapsuleSlider(a, this, label, lo, hi, v0, fmt, onV), LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(4) })
    }

    /** Диалог в стиле темы приложения. */
    fun dialog(): ThemedDialog = ThemedDialog(a, this)

    /** Раскрывающийся поиск с неоновой обводкой. */
    fun search(c: LinearLayout, hint: String, onChange: (String) -> Unit) {
        c.addView(NeonSearch(a, this, hint, onChange), LinearLayout.LayoutParams(-1, dp(46)).apply { bottomMargin = dp(8) })
    }

    /** Круглая кнопка-иконка с подписью, без рамки. */
    fun iconAction(row: LinearLayout, glyph: String, label: String, click: () -> Unit) {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL; col.gravity = Gravity.CENTER
        val g = TextView(a)
        g.text = glyph; g.textSize = 22f; g.gravity = Gravity.CENTER; g.setTextColor(G); g.background = bg(PANEL, LINE, 28)
        val l = TextView(a)
        l.text = label; l.textSize = 11f; l.setTextColor(DIM); l.gravity = Gravity.CENTER; l.maxLines = 1
        col.addView(g, LinearLayout.LayoutParams(dp(56), dp(56)))
        col.addView(l, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) })
        col.setOnClickListener { hap(col); click() }
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
    }

    fun toggle(c: LinearLayout, label: String, v0: Boolean, onChange: (Boolean) -> Unit) {
        val row = LinearLayout(a)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(4), 0, dp(4))
        val tv = TextView(a)
        tv.text = label; tv.setTextColor(TXT); tv.textSize = 15f
        val pill = TextView(a)
        pill.gravity = Gravity.CENTER; pill.textSize = 12f
        var on = v0
        fun paintPill() {
            pill.text = if (on) "ВКЛ" else "ВЫКЛ"
            pill.setTextColor(if (on) ON else DIM)
            pill.background = bg(if (on) G else DARK, if (on) G else LINE, 14)
        }
        paintPill()
        row.setOnClickListener { hap(row); on = !on; paintPill(); onChange(on) }
        row.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(pill, LinearLayout.LayoutParams(dp(60), dp(30)))
        c.addView(row)
    }

    fun field(c: LinearLayout, hint: String, initial: String, onChange: (String) -> Unit) {
        val et = EditText(a)
        et.hint = hint; et.setText(initial); et.setTextColor(TXT); et.setHintTextColor(DIM)
        et.setSingleLine(true); et.background = bg(DARK, LINE, 14); et.setPadding(dp(14), 0, dp(14), 0)
        et.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { onChange(s.toString()) }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c1: Int, a1: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c1: Int) {}
        })
        val lp = LinearLayout.LayoutParams(-1, dp(48))
        lp.bottomMargin = dp(8)
        c.addView(et, lp)
    }

    fun prompt(title: String, hint: String, initial: String, ok: (String) -> Unit) {
        val et = EditText(a)
        et.hint = hint; et.setText(initial); et.setSingleLine(true)
        AlertDialog.Builder(a).setTitle(title).setView(et)
            .setPositiveButton("ОК") { _, _ -> ok(et.text.toString().trim()) }
            .setNegativeButton("Отмена", null).show()
    }

    fun showPoa(poa: Formats.Poa, p: Prefs, done: () -> Unit) {
        val items = Formats.items(poa)
        val labels = items.map { it.second }.toTypedArray()
        val checked = BooleanArray(items.size) { true }
        AlertDialog.Builder(a)
            .setTitle(poa.name + "\n" + poa.author + " · " + poa.category + (if (poa.signed) " · ✓" else " · без подписи"))
            .setMultiChoiceItems(labels, checked) { _, which, v -> checked[which] = v }
            .setPositiveButton("ПРИМЕНИТЬ") { _, _ ->
                val keys = HashSet<String>()
                for (k in items.indices) if (checked[k]) keys.add(items[k].first)
                p.saveBackup()
                Formats.applyPoa(p, a, poa, keys)
                toast("Применено")
                done()
            }
            .setNegativeButton("Отмена", null).show()
    }
}
