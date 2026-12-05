package com.codewall
import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Настоящие виджеты рабочего стола. Каждый добавленный виджет хранит свои настройки (те же, что у виджетов обоев),
 * рисуется тем же движком в картинку нужного размера и обновляется раз в минуту. Размер меняется растягиванием в лаунчере.
 */
object RealWidgets {
    const val ACTION_TICK = "com.codewall.WIDGET_TICK"
    private var renderer: Renderer? = null

    private fun sp(ctx: Context) = ctx.getSharedPreferences("poi_widgets", Context.MODE_PRIVATE)
    private val PROVIDERS = listOf(PoiWidgetSmall::class.java, PoiWidgetMedium::class.java, PoiWidgetWide::class.java)

    fun get(ctx: Context, id: Int): Wdg {
        val s = sp(ctx).getString("w$id", null)
        if (s != null) try { return Widgets.fromJson(JSONObject(s)) } catch (e: Exception) { }
        val cls = try { AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id)?.provider?.className ?: "" } catch (e: Exception) { "" }
        val w = Widgets.make(if (cls.endsWith("Wide")) 1 else 0, Prefs(ctx).colorInt, 0)
        w.style = if (cls.endsWith("Small")) 2 else 0
        return w
    }

    fun put(ctx: Context, id: Int, w: Wdg) { sp(ctx).edit().putString("w$id", Widgets.toJson(w).toString()).apply() }
    fun remove(ctx: Context, id: Int) { sp(ctx).edit().remove("w$id").apply() }

    fun sizePx(ctx: Context, mgr: AppWidgetManager, id: Int): Pair<Int, Int> {
        val o = try { mgr.getAppWidgetOptions(id) } catch (e: Exception) { Bundle() }
        val d = ctx.resources.displayMetrics.density
        val port = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        val wd = (if (port) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0))
        val hd = (if (port) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0))
        return Pair(((if (wd > 0) wd else 250) * d).toInt(), ((if (hd > 0) hd else 110) * d).toInt())
    }

    @Synchronized
    fun render(ctx: Context, w: Int, h: Int, wd: Wdg): Bitmap {
        var bw = max(w, 48); var bh = max(h, 48)
        val maxPx = 1_300_000
        if (bw.toLong() * bh > maxPx) { val k = sqrt(maxPx / (bw.toFloat() * bh)); bw = (bw * k).toInt(); bh = (bh * k).toInt() }
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        var r = renderer
        if (r == null) { r = Renderer(ctx.applicationContext, Prefs(ctx)); renderer = r }
        r.drawSingleWidget(Canvas(bmp), bw.toFloat(), bh.toFloat(), (System.currentTimeMillis() % 100000L) / 1000f, wd)
        return bmp
    }

    fun update(ctx: Context, mgr: AppWidgetManager, id: Int) {
        try {
            val (w, h) = sizePx(ctx, mgr, id)
            val bmp = render(ctx, w, h, get(ctx, id))
            val rv = RemoteViews(ctx.packageName, R.layout.widget_root)
            rv.setImageViewBitmap(R.id.wimg, bmp)
            val i = Intent(ctx, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).setData(Uri.parse("poiwidget://$id"))
            rv.setOnClickPendingIntent(R.id.wroot, PendingIntent.getActivity(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            mgr.updateAppWidget(id, rv)
        } catch (e: Throwable) { CrashLog.add(ctx, "Обновление виджета", e) }
    }

    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        for (cls in PROVIDERS) for (id in mgr.getAppWidgetIds(ComponentName(ctx, cls))) update(ctx, mgr, id)
    }

    private fun count(ctx: Context): Int {
        val mgr = AppWidgetManager.getInstance(ctx)
        var n = 0
        for (cls in PROVIDERS) n += mgr.getAppWidgetIds(ComponentName(ctx, cls)).size
        return n
    }

    /** Следующее обновление на границе минуты (для часов). Если виджетов нет, будильник снимается. */
    fun scheduleNext(ctx: Context) {
        try {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, PoiWidgetSmall::class.java).setAction(ACTION_TICK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (count(ctx) == 0) { am.cancel(pi); return }
            val next = (System.currentTimeMillis() / 60000L + 1L) * 60000L
            am.setWindow(AlarmManager.RTC, next, 25000L, pi)
        } catch (e: Throwable) { CrashLog.add(ctx, "Расписание виджетов", e) }
    }
}

open class PoiWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) RealWidgets.update(ctx, mgr, id)
        RealWidgets.scheduleNext(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, opts: Bundle) {
        RealWidgets.update(ctx, mgr, id)
    }

    override fun onDeleted(ctx: Context, ids: IntArray) { for (id in ids) RealWidgets.remove(ctx, id) }

    override fun onEnabled(ctx: Context) { RealWidgets.scheduleNext(ctx) }

    override fun onReceive(ctx: Context, i: Intent) {
        super.onReceive(ctx, i)
        when (i.action) {
            RealWidgets.ACTION_TICK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED -> {
                RealWidgets.updateAll(ctx); RealWidgets.scheduleNext(ctx)
            }
        }
    }
}

class PoiWidgetSmall : PoiWidget()
class PoiWidgetMedium : PoiWidget()
class PoiWidgetWide : PoiWidget()

/** Экран настройки настоящего виджета: живой предпросмотр сверху, параметры ниже. Открывается при добавлении и по нажатию на виджет. */
class WidgetConfigActivity : Activity() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var p: Prefs
    private lateinit var ui: Ui
    private lateinit var w: Wdg
    private lateinit var prev: ImageView
    private lateinit var body: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val refreshRun = Runnable { drawPreview() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        p = Prefs(this); Skin.load(p); ui = Ui(this)
        w = RealWidgets.get(this, id)
        window.statusBarColor = ui.BG; window.navigationBarColor = ui.BG
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(ui.BG)
        val ttl = TextView(this)
        ttl.text = "Настройка виджета"; ttl.setTextColor(ui.TXT); ttl.textSize = 19f; ttl.typeface = Skin.tf
        ttl.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(6))
        root.addView(ttl)
        prev = ImageView(this)
        prev.scaleType = ImageView.ScaleType.FIT_CENTER
        prev.background = ui.bg(0x33000000, ui.LINE, 22)
        prev.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10))
        root.addView(prev, LinearLayout.LayoutParams(-1, ui.dp(180)).apply { marginStart = ui.dp(12); marginEnd = ui.dp(12); bottomMargin = ui.dp(8) })
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(8))
        sv.addView(body)
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(10))
        ui.btn(bar, "ОТМЕНА", false) { finish() }
        ui.btn(bar, "✓  ГОТОВО", true) { done() }
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))
        for (i in 0 until bar.childCount) bar.getChildAt(i).layoutParams = LinearLayout.LayoutParams(0, ui.dp(52), 1f).apply { marginEnd = ui.dp(8) }
        setContentView(root)
        build()
        drawPreview()
    }

    private fun done() {
        RealWidgets.put(this, id, w)
        RealWidgets.update(this, AppWidgetManager.getInstance(this), id)
        RealWidgets.scheduleNext(this)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }

    private fun drawPreview() {
        val (pw, ph) = RealWidgets.sizePx(this, AppWidgetManager.getInstance(this), id)
        prev.setImageBitmap(RealWidgets.render(this, pw, ph, w))
    }

    private fun changed(rebuild: Boolean = true) {
        if (rebuild) build()
        handler.removeCallbacks(refreshRun)
        handler.postDelayed(refreshRun, 50)
    }

    private fun rows(c: LinearLayout, labels: List<String>, cur: Int, pick: (Int) -> Unit) {
        var s = 0
        while (s < labels.size) {
            val part = labels.subList(s, minOf(s + 5, labels.size))
            val base = s
            ui.chips(c, part, if (cur in base until base + part.size) cur - base else -1) { k -> pick(base + k) }
            s += 5
        }
    }

    private fun build() {
        body.removeAllViews()
        ui.section(body, "Тип и вид", true).let { c ->
            ui.btn(c, "ТИП:  " + Widgets.TYPES[w.type] + "   ▾", false) {
                val ids = (0 until Widgets.TYPES.size).filter { it != 13 }
                ui.dialog().title("Тип виджета").items(ids.map { Widgets.GLYPHS[it] }, ids.map { Widgets.TYPES[it] }, ids.indexOf(w.type)) { k ->
                    val nw = Widgets.make(ids[k], w.color, 0)
                    nw.color2 = w.color2; nw.font = w.font
                    w = nw; changed()
                }.button("Отмена").show()
            }
            val st = Widgets.STYLES[w.type]
            if (st.size > 1) rows(c, st, w.style) { i -> w.style = i; changed(false) }
            if (w.type == 3 || w.type == 12 || w.type == 14) ui.field(c, "Текст", w.text) { s -> w.text = s.take(60); changed(false) }
        }
        ui.section(body, "Цвет", true).let { c ->
            ui.swatches(c, Prefs.PALETTE, Prefs.PALETTE.indexOf(w.color)) { i -> w.color = Prefs.PALETTE[i]; changed(false) }
            ui.swatches(c, Prefs.PALETTE2, Prefs.PALETTE2.indexOf(w.color)) { i -> w.color = Prefs.PALETTE2[i]; changed(false) }
            ui.note(c, "Второй цвет (градиент, эффекты)")
            ui.swatches(c, Prefs.PALETTE, Prefs.PALETTE.indexOf(w.color2)) { i -> w.color2 = Prefs.PALETTE[i]; changed(false) }
        }
        ui.section(body, "Шрифт, эффекты, фон", false).let { c ->
            ui.note(c, "Шрифт"); rows(c, Widgets.FONTS, w.font) { i -> w.font = i; changed(false) }
            ui.note(c, "Эффект"); rows(c, Widgets.FX, w.fx) { i -> w.fx = i; changed(false) }
            ui.note(c, "Подложка"); ui.chips(c, Widgets.PLATES, w.plate) { i -> w.plate = i; changed(false) }
            ui.toggle(c, "Свечение", w.glow) { v -> w.glow = v; changed(false) }
            ui.slider(c, "прозрачность", 0.2f, 1f, w.op, { v -> "" + (v * 100).toInt() + "%" }) { v -> w.op = v; changed(false) }
        }
        ui.section(body, "Анимация и 3D", false).let { c ->
            rows(c, Widgets.ANIMS, w.anim) { i -> w.anim = i; changed(false) }
            ui.slider(c, "3D-наклон по X", -60f, 60f, w.tiltX, { v -> "" + v.toInt() + "°" }) { v -> w.tiltX = v; changed(false) }
            ui.slider(c, "3D-наклон по Y", -60f, 60f, w.tiltY, { v -> "" + v.toInt() + "°" }) { v -> w.tiltY = v; changed(false) }
            ui.slider(c, "тень", 0f, 1f, w.shd, { v -> "" + (v * 100).toInt() + "%" }) { v -> w.shd = v; changed(false) }
            ui.note(c, "На рабочем столе виджет обновляется раз в минуту, поэтому анимации видны в виде кадра.")
        }
    }

    override fun onDestroy() { handler.removeCallbacks(refreshRun); super.onDestroy() }
}
