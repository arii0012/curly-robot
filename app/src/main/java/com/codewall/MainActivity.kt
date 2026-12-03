package com.codewall
import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.SharedPreferences
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class MainActivity : Activity() {
    private lateinit var p: Prefs
    private lateinit var r: Renderer
    private lateinit var ui: Ui
    private lateinit var frame: FrameLayout
    private lateinit var content: LinearLayout
    private val navViews = ArrayList<TextView>()
    private var pv: PreviewView? = null
    private var tab = 0
    private var sub = 0
    private var tsub = 0
    private var wsub = 0
    private var editing = -1
    private var dest = 0
    private var fsub = 0
    private var pendingImg = -1
    private var genType = 2
    private var genN = 5
    private var genK = 45
    private var extDepth = 40
    private var started = false
    private var awaitingInstall = false
    private lateinit var dock: GlassDock
    private lateinit var overlay: InstallOverlay
    private lateinit var rootCol: LinearLayout
    private var navBar: LinearLayout? = null
    private var launchBtn: LaunchButton? = null
    private var presetSel = 0
    private var proOpen = false
    private val dockItems = listOf("⌂" to "Главная", "✎" to "Холст", "✦" to "Стиль и шейдеры", "⇄" to "Парные обои",
        "▣" to "Виджеты", "⚙" to "Экран и жесты", "◐" to "Темы", "☺" to "Профиль")
    private lateinit var rootFrame: FrameLayout
    private lateinit var backdrop: ThemeBackdrop
    private var pendingBytes: ByteArray? = null
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, k -> if (k in Prefs.RELOAD_KEYS) r.reload() }

    @Suppress("DEPRECATION")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = Prefs(this); Skin.load(p); r = Renderer(this, p); ui = Ui(this)
        if (b != null) { tab = b.getInt("tab"); sub = b.getInt("sub"); tsub = b.getInt("tsub") }
        window.statusBarColor = ui.BG; window.navigationBarColor = ui.BG
        if (Skin.isLight()) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        rootFrame = FrameLayout(this)
        rootFrame.setBackgroundColor(ui.BG)
        backdrop = ThemeBackdrop(this)
        backdrop.running = p.uiAnim
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        rootCol = root

        // верхняя панель: название, подсказка, быстрые настройки, применить
        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(ui.dp(14), ui.dp(8), ui.dp(8), ui.dp(2))
        val ttl = TextView(this)
        ttl.text = "PoiPaper"; ttl.setTextColor(ui.TXT); ttl.textSize = 18f; ttl.typeface = Typeface.DEFAULT_BOLD
        bar.addView(ttl, LinearLayout.LayoutParams(0, -2, 1f))
        ui.iconBtn(bar, "?") { Tutorial.show(rootFrame, ui, p) { } }
        ui.iconBtn(bar, "⚙") { quickSheet() }
        ui.action(bar, "✦ Применить") { applyWallpaper() }
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))

        frame = FrameLayout(this)
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this)
        nav.setBackgroundColor(ui.PANEL)
        root.addView(nav, LinearLayout.LayoutParams(-1, ui.dp(60)))
        navBar = nav
        val items = listOf("⌂" to "Главная", "✎" to "Дизайн", "▣" to "Виджеты", "◐" to "Темы", "☺" to "Профиль")
        for (i in items.indices) {
            val tv = TextView(this)
            tv.text = items[i].first + "\n" + items[i].second
            tv.gravity = Gravity.CENTER; tv.textSize = 12f
            tv.setOnClickListener { ui.hap(tv); editing = -1; showTab(i) }
            navViews.add(tv)
            nav.addView(tv, LinearLayout.LayoutParams(0, -1, 1f))
        }
        rootFrame.addView(backdrop, FrameLayout.LayoutParams(-1, -1))
        rootFrame.addView(root, FrameLayout.LayoutParams(-1, -1))
        dock = GlassDock(this, ui, dockItems) { i -> dockPick(i) }
        rootFrame.addView(dock, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL or Gravity.END))
        overlay = InstallOverlay(this, ui)
        rootFrame.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        applyDockPrefs()
        setContentView(rootFrame)
        // плавное появление после смены темы
        rootFrame.alpha = 0f
        rootFrame.animate().alpha(1f).setDuration(260).start()
        showTab(tab)
        if (!p.tutSeen) rootFrame.post { Tutorial.show(rootFrame, ui, p) { } }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("tab", tab); out.putInt("sub", sub); out.putInt("tsub", tsub)
    }

    override fun onResume() {
        super.onResume()
        p.sp.registerOnSharedPreferenceChangeListener(listener)
        r.reload()
        pv?.invalidate()
        backdrop.running = p.uiAnim
        backdrop.invalidate()
        if (awaitingInstall) {
            awaitingInstall = false
            waitInstall(0)
        } else if (started && (tab == 0)) showTab(0)
        started = true
    }

    override fun onPause() {
        backdrop.running = false
        p.sp.unregisterOnSharedPreferenceChangeListener(listener)
        super.onPause()
    }

    private fun showTab(i: Int) {
        tab = i
        r.setLocked(false, false)
        for (k in navViews.indices) navViews[k].setTextColor(if (k == i) ui.G else ui.DIM)
        frame.removeAllViews()
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(16))
        sv.addView(content)
        pv = null
        if (i == 1) {
            // предпросмотр закреплён сверху: правки видны сразу, без прокрутки
            val col = vbox()
            col.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), 0)
            frame.addView(col)
            previewCard(0.22f, col)
            col.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        } else frame.addView(sv)
        when (i) { 0 -> pageHome(); 1 -> pageDesign(); 2 -> pageWidgets(); 3 -> pageThemes(); else -> pageProfile() }
        ui.stagger(content)
        dock.selected = dockIndex()
    }

    private fun previewCard(frac: Float, into: LinearLayout = content) {
        val dm = resources.displayMetrics
        val ph = (dm.heightPixels * frac).toInt()
        val pw = (ph * dm.widthPixels.toFloat() / dm.heightPixels).toInt()
        val v = PreviewView(this, r, p)
        v.swipeModel = (p.scene == 7 && tab == 1)
        v.background = ui.bg(Color.BLACK, ui.LINE, 22)
        v.clipToOutline = true
        v.outlineProvider = ViewOutlineProvider.BACKGROUND
        pv = v
        val holder = LinearLayout(this)
        holder.gravity = Gravity.CENTER
        val pf = PhoneFrame(this, ui, into === content && tab == 0)
        pf.addView(v, FrameLayout.LayoutParams(pw, ph))
        holder.addView(pf, LinearLayout.LayoutParams(pw + ui.dp(12), ph + ui.dp(12)))
        into.addView(holder, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(6) })
    }

    private fun vbox(): LinearLayout { val a = LinearLayout(this); a.orientation = LinearLayout.VERTICAL; return a }
    private fun pct(v: Float) = "" + (v * 100).toInt() + "%"
    private fun spacer(c: LinearLayout, h: Int) { c.addView(View(this), LinearLayout.LayoutParams(-1, ui.dp(h))) }

    private fun isActive(): Boolean = try {
        WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName
    } catch (e: Exception) { false }

    private fun installWallpaper() {
        val i = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        i.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, CodeWallpaperService::class.java))
        try { startActivity(i) } catch (e: Exception) {
            try { startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) }
            catch (e2: Exception) { ui.toast("Открой: Настройки → Обои → Живые обои → PoiPaper") }
        }
    }

    /** Если обои уже установлены — обновляются мгновенно (без системных окон), иначе открывается системная установка. */
    private fun applyWallpaper() {
        if (isActive()) {
            p.stamp = System.currentTimeMillis()
            r.reload()
            Banner.show(rootFrame, ui, "Успешно обновлено и запущено!")
        } else {
            WallpaperBackup.save(this, p)
            awaitingInstall = true
            installWallpaper()
        }
    }

    private fun restorePrevious() {
        val live = WallpaperBackup.liveIntent(p)
        if (live != null) {
            try { startActivity(live); ui.toast("Возвращаю прежние живые обои") } catch (e: Exception) { ui.toast("Не удалось открыть выбор обоев") }
            return
        }
        if (WallpaperBackup.canRestore(this, p)) {
            Thread {
                val ok = WallpaperBackup.restoreStatic(this)
                runOnUiThread { ui.toast(if (ok) "Прежние обои возвращены" else "Не удалось вернуть обои") }
            }.start()
        } else {
            ui.toast("Прежние обои сохранить не удалось — выбери их в системном меню")
            try { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) } catch (e: Exception) { }
        }
    }

    private fun optimizeNow() {
        val msg = PerformanceGuard.optimize(this)
        r.reload()
        ui.toast(msg)
    }

    private fun colorChanged(a: LinearLayout) { if (p.skin == Skin.CHAMELEON) recreate() else fillDesign(a) }

    private fun applySkin(i: Int) { p.skin = i; p.accentCustom = 0; recreate() }

    private fun showLog() {
        val head = "PoiPaper · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") · " + Build.MODEL
        val log = CrashLog.read(this).ifEmpty { "Ошибок нет." }
        val tv = TextView(this)
        tv.text = head + "\n\n" + log
        tv.setTextIsSelectable(true); tv.textSize = 11f; tv.typeface = Typeface.MONOSPACE
        tv.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12))
        val sv = ScrollView(this)
        sv.addView(tv)
        AlertDialog.Builder(this).setTitle("Журнал ошибок").setView(sv)
            .setPositiveButton("КОПИРОВАТЬ") { _, _ ->
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("PoiPaper log", tv.text))
                ui.toast("Скопировано")
            }
            .setNegativeButton("ОЧИСТИТЬ") { _, _ -> CrashLog.clear(this); ui.toast("Журнал очищен") }
            .setNeutralButton("Закрыть", null).show()
    }

    private fun resetAll() {
        AlertDialog.Builder(this).setTitle("Сбросить все настройки обоев?")
            .setMessage("Фигуры, сборки и оформление приложения останутся. Вернуть можно кнопкой «Откатить последний пак».")
            .setPositiveButton("СБРОСИТЬ") { _, _ ->
                val snap = p.snapshot(Prefs.SKIP)
                val author = p.author; val sk = p.skin; val ac = p.accentCustom; val co = p.corners; val sw = p.skinWithTheme
                val ph = p.prevLive; val ps = p.prevStatic
                p.sp.edit().clear().putString("backup", snap).putBoolean("skinV2", true).commit()
                p.author = author; p.skin = sk; p.accentCustom = ac; p.corners = co; p.skinWithTheme = sw
                p.prevLive = ph; p.prevStatic = ps
                r.reload()
                ui.toast("Настройки сброшены")
                recreate()
            }
            .setNegativeButton("Отмена", null).show()
    }

    // ================= ГЛАВНАЯ =================
    private fun dockPick(i: Int) {
        editing = -1
        when (i) {
            0 -> showTab(0)
            1 -> { sub = 0; showTab(1) }
            2 -> { sub = 1; showTab(1) }
            3 -> { sub = 3; showTab(1) }
            4 -> showTab(2)
            5 -> { sub = 2; showTab(1) }
            6 -> showTab(3)
            else -> showTab(4)
        }
    }

    private fun dockIndex(): Int = when (tab) {
        0 -> 0
        1 -> when (sub) { 0 -> 1; 1 -> 2; 3 -> 3; else -> 5 }
        2 -> 4
        3 -> 6
        else -> 7
    }

    private fun applyDockPrefs() {
        val bottom = p.dockSide == 2
        navBar?.visibility = if (bottom) View.VISIBLE else View.GONE
        dock.visibility = if (bottom) View.GONE else View.VISIBLE
        dock.side = if (p.dockSide == 1) 1 else 0
        dock.glass = p.dockGlass; dock.radius = p.dockRadius; dock.iconScale = p.dockIcon; dock.autoHide = p.dockAuto
        (dock.layoutParams as FrameLayout.LayoutParams).gravity = Gravity.CENTER_VERTICAL or (if (p.dockSide == 1) Gravity.START else Gravity.END)
        dock.relayout()
        val pad = if (bottom) 0 else ui.dp((46 * p.dockIcon + 10).toInt())
        rootCol.setPadding(if (p.dockSide == 1) pad else 0, 0, if (p.dockSide == 0) pad else 0, 0)
        dock.selected = dockIndex()
    }

    private fun dockSettings(a: LinearLayout) {
        ui.section(a, "Интерфейс: панель и стекло", false,
            "Боковая стеклянная панель всегда под рукой: нажми ≡, чтобы раскрыть подписи. Здесь можно выбрать сторону (или обычное меню снизу), матовость и скругление стекла, размер значков и автоскрытие.").let { c ->
            ui.note(c, "Где панель")
            ui.chips(c, listOf("Справа", "Слева", "Снизу"), p.dockSide) { i -> p.dockSide = i; applyDockPrefs() }
            ui.slider(c, "матовость стекла", 0f, 1f, p.dockGlass, { v -> pct(v) }) { v -> p.dockGlass = v; dock.glass = v; dock.invalidate() }
            ui.slider(c, "скругление", 0f, 1f, p.dockRadius, { v -> pct(v) }) { v -> p.dockRadius = v; dock.radius = v; dock.invalidate() }
            ui.slider(c, "размер значков", 0.8f, 1.4f, p.dockIcon, { v -> pct(v) }) { v -> p.dockIcon = v; applyDockPrefs() }
            ui.toggle(c, "Автоскрытие панели", p.dockAuto) { v -> p.dockAuto = v; dock.autoHide = v }
        }
    }

    private fun waitInstall(n: Int) {
        if (n == 0) overlay.showWaiting("Проверяю установку…", "Это займёт секунду")
        if (isActive()) { overlay.showSuccess("Успешно! Обои запущены"); if (tab == 0) showTab(0); return }
        if (n >= 8) {
            overlay.showFail("Обои не установлены", "Нажми «Запустить» и в системном окне выбери «Установить».")
            if (tab == 0) showTab(0)
            return
        }
        rootFrame.postDelayed({ waitInstall(n + 1) }, 350)
    }

    private fun stopWallpaper() {
        AlertDialog.Builder(this).setTitle("Убрать живые обои?")
            .setMessage("Вернётся стандартный фон системы. Свои обои можно запустить снова кнопкой «Запустить».")
            .setPositiveButton("УБРАТЬ") { _, _ ->
                try { android.app.WallpaperManager.getInstance(this).clear() } catch (e: Throwable) { CrashLog.add(this, "Снятие обоев", e) }
                launchBtn?.setRunning(false, true)
                ui.toast("Живые обои убраны")
                if (tab == 0) showTab(0)
            }
            .setNegativeButton("Отмена", null).show()
    }

    private fun stepsDialog(st: List<Pair<String, Boolean>>) {
        AlertDialog.Builder(this).setTitle("Первые шаги")
            .setMessage(st.joinToString("\n") { (if (it.second) "✓  " else "○  ") + it.first })
            .setPositiveButton("ОБУЧЕНИЕ") { _, _ -> Tutorial.show(rootFrame, ui, p) { } }
            .setNeutralButton("СКРЫТЬ") { _, _ -> p.tutHide = true; showTab(0) }
            .setNegativeButton("ЗАКРЫТЬ", null).show()
    }

    private fun moreSheet() {
        val names = arrayOf("Обычные (статичные) обои", "Мои сборки", "Поделиться (.poa)", "Прошлые обои", "Оптимизировать сейчас", "Обучение")
        AlertDialog.Builder(this).setTitle("Ещё").setItems(names) { _, i ->
            when (i) {
                0 -> staticDialog()
                1 -> { tsub = 1; showTab(3) }
                2 -> exportPoa()
                3 -> restorePrevious()
                4 -> optimizeNow()
                else -> Tutorial.show(rootFrame, ui, p) { }
            }
        }.show()
    }

    private fun quickSheet() {
        val box = vbox()
        box.setPadding(ui.dp(18), ui.dp(8), ui.dp(18), ui.dp(4))
        ui.toggle(box, "Рябь при касании", p.touch) { v -> p.touch = v }
        ui.toggle(box, "Параллакс при листании", p.parallax) { v -> p.parallax = v }
        ui.toggle(box, "Свечение", p.glow) { v -> p.glow = v }
        ui.toggle(box, "Радужный цвет", p.rainbow) { v -> p.rainbow = v }
        ui.toggle(box, "Ночью приглушать", p.night) { v -> p.night = v }
        ui.toggle(box, "Эко при низком заряде", p.saver) { v -> p.saver = v }
        ui.toggle(box, "Статика (один кадр)", p.static) { v -> p.static = v }
        ui.toggle(box, "Парные обои", p.pair) { v -> p.pair = v; r.setLocked(false, false) }
        val sv = ScrollView(this)
        sv.addView(box)
        AlertDialog.Builder(this).setTitle("Быстрые настройки").setView(sv).setPositiveButton("ГОТОВО", null).show()
    }

    private fun pageHome() {
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        val av = ElectricLogoView(this, ui.G)
        av.setOnClickListener { showTab(4) }
        head.addView(av, LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)))
        val col = vbox()
        col.setPadding(ui.dp(8), 0, 0, 0)
        val act = isActive()
        val t1 = TextView(this)
        t1.text = if (act) "Обои запущены" else "Обои ещё не установлены"
        t1.setTextColor(ui.TXT); t1.textSize = 17f; t1.typeface = Typeface.DEFAULT_BOLD
        val t2 = TextView(this)
        t2.text = Formats.SCENES[p.scene] + (if (p.pair) "  ·  парные обои" else "")
        t2.setTextColor(if (act) ui.G else ui.DIM); t2.textSize = 12f
        col.addView(t1); col.addView(t2)
        head.addView(col)
        content.addView(head, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(4) })
        previewCard(0.36f)
        val lb = LaunchButton(this, ui) { running -> if (running) stopWallpaper() else applyWallpaper() }
        lb.setRunning(act, false)
        launchBtn = lb
        content.addView(lb, LinearLayout.LayoutParams(-1, ui.dp(58)).apply { topMargin = ui.dp(4); bottomMargin = ui.dp(12) })
        val st = Tutorial.steps(p, act, Widgets.load(p).size)
        val done = st.count { it.second }
        if (!p.tutHide && done < st.size) {
            val chip = TextView(this)
            chip.text = "Первые шаги  $done / ${st.size}   ›"
            chip.textSize = 13f; chip.setTextColor(ui.G); chip.gravity = Gravity.CENTER
            chip.background = ui.bg(ui.PANEL, ui.LINE, 18)
            chip.setPadding(0, ui.dp(10), 0, ui.dp(10))
            chip.setOnClickListener { ui.hap(chip); stepsDialog(st) }
            content.addView(chip, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(12) })
        }
        val r1 = LinearLayout(this)
        ui.iconAction(r1, "🎲", "Удиви меня") { surprise() }
        ui.iconAction(r1, "⤢", "Разметка") { startActivity(Intent(this, LayoutActivity::class.java)) }
        ui.iconAction(r1, "⬇", "Кадр") { saveFrame() }
        ui.iconAction(r1, "⋯", "Ещё") { moreSheet() }
        content.addView(r1, LinearLayout.LayoutParams(-1, -2))
    }

    private fun surprise() {
        val t = Themes.ALL.random()
        val changed = Themes.apply(p, t)
        if (Math.random() < 0.5) p.colorInt = (Prefs.PALETTE + Prefs.PALETTE2).random()
        p.speed = 0.7f + Math.random().toFloat()
        ui.toast("✦ " + t.name)
        if (changed) recreate() else showTab(tab)
    }

    private fun renderBitmap(locked: Boolean): Bitmap {
        val dm = resources.displayMetrics
        val bmp = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        val rr = Renderer(this, p)
        rr.reload()
        rr.setLocked(locked, false)
        rr.render(Canvas(bmp), bmp.width.toFloat(), bmp.height.toFloat(), p.staticT)
        return bmp
    }

    private fun saveFrame() {
        ui.toast("Рисую кадр…")
        Thread {
            try {
                val bo = ByteArrayOutputStream()
                renderBitmap(false).compress(Bitmap.CompressFormat.PNG, 100, bo)
                pendingBytes = bo.toByteArray()
                runOnUiThread { createDoc("poipaper.png", "image/png") }
            } catch (e: Throwable) {
                CrashLog.add(this, "Сохранение кадра", e)
                runOnUiThread { ui.toast("Не хватило памяти. Нажми «Оптимизировать» и повтори.") }
            }
        }.start()
    }

    /** Обычные (не живые) обои из текущего вида. Для экрана блокировки берётся состояние «блокировка» парных обоев. */
    private fun staticDialog() {
        AlertDialog.Builder(this).setTitle("Поставить как обычные обои")
            .setItems(arrayOf("Рабочий стол", "Экран блокировки", "Оба экрана")) { _, which -> setStatic(which) }.show()
    }

    private fun setStatic(which: Int) {
        ui.toast("Рисую обои…")
        Thread {
            val ok = try {
                val wm = WallpaperManager.getInstance(this)
                if (which == 0 || which == 2) wm.setBitmap(renderBitmap(false), null, true, WallpaperManager.FLAG_SYSTEM)
                if (which == 1 || which == 2) wm.setBitmap(renderBitmap(true), null, true, WallpaperManager.FLAG_LOCK)
                true
            } catch (e: Throwable) { CrashLog.add(this, "Обычные обои", e); false }
            runOnUiThread { ui.toast(if (ok) "Обои поставлены" else "Не удалось поставить обои") }
        }.start()
    }

    // ================= ДИЗАЙН =================
    private fun pageDesign() {
        if (sub > 3) sub = 0
        val a = vbox()
        ui.seg(content, listOf("Сцена", "Стиль", "Экран", "Пара"), sub) { i -> sub = i; dock.selected = dockIndex(); fillDesign(a) }
        content.addView(a)
        fillDesign(a)
    }

    private fun fillDesign(a: LinearLayout) {
        a.removeAllViews()
        if (sub != 3) r.setLocked(false, false)
        when (sub) {
            0 -> { dsScene(a); dsFigures(a); dsFine(a) }
            1 -> { dsColor(a); dsMotion(a); dsFx(a); dsBrush(a); if (p.scene != 8) asciiUi(a) }
            2 -> { dsPlace(a); dsBattery(a); dsGestures(a) }
            else -> dsPair(a)
        }
    }

    private fun dsScene(a: LinearLayout) {
        Gallery.scenes(this, ui, a, p) { p.tutSteps = p.tutSteps or 2; fillDesign(a) }
        if (p.scene == 0) return
        ui.section(a, "Скорость и параметры").let {
            ui.slider(it, "скорость", 0.3f, 2.5f, p.speed) { v -> p.speed = v }
            if (p.scene != 7 && p.scene != 8) ui.slider(it, "плотность частиц", 0.4f, 1.5f, p.density) { v -> p.density = v }
            if (p.scene == 2) ui.field(it, "Надпись на сердце мишки", p.label) { s -> p.label = s.take(14) }
            if (p.scene == 3) {
                ui.field(it, "Слова через запятую", p.words) { s -> p.words = s.take(200) }
                ui.field(it, "Письмо (печатается внизу)", p.message) { s -> p.message = s.take(120) }
            }
        }
    }

    // ----- 3D-модели -----
    private fun pickModelFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "*/*"
        startActivityForResult(i, 8)
    }

    private fun pickExtrude(a: LinearLayout) {
        val names = ArrayList<String>(); val ids = ArrayList<String>()
        for (i in Shapes.NAMES.indices) { names.add(Shapes.NAMES[i]); ids.add("b:$i") }
        for (pr in ShapeGen.PRESETS) { names.add(pr.first); ids.add("g:" + pr.second) }
        for (f in Shapes.list(this)) { names.add("★ " + f.second); ids.add(f.first) }
        AlertDialog.Builder(this).setTitle("Какую фигуру выдавить в 3D?").setItems(names.toTypedArray()) { _, k ->
            p.modelId = "x:" + ids[k] + "|" + extDepth
            p.scene = 7
            fillDesign(a)
        }.show()
    }

    private fun modelUi(a: LinearLayout) {
        val cur = if (p.modelId.startsWith("m:")) (p.modelId.substring(2).toIntOrNull() ?: -1) else -1
        ui.section(a, "3D-модель", true,
            "Выбери встроенную модель, загрузи свою (.obj, .stl, .glb, .svg) по ссылке или из файла, либо выдави в 3D любую фигуру. Крути модель пальцем в предпросмотре и на обоях. Наклон телефона тоже вращает её.").let { c ->
            twoRows(c, Mesh.BUILTIN_NAMES, cur) { i -> p.modelId = "m:$i"; fillDesign(a) }
            ui.btn(c, "ЗАГРУЗИТЬ ПО ССЫЛКЕ (URL)", true) { ModelImport(this, ui, p) { fillDesign(a) }.askUrl() }
            ui.btn(c, "ВЫБРАТЬ ФАЙЛ (.obj .stl .glb .svg)", false) { pickModelFile() }
        }
        ui.section(a, "Из фигуры (выдавливание)", false,
            "Любая фигура (классическая, новая, из конструктора, «Мои фигуры») превращается в объёмную модель. Глубина задаёт толщину. Попробуй стиль «Пиксели».").let { c ->
            ui.slider(c, "глубина", 10f, 100f, extDepth.toFloat(), { v -> "" + v.toInt() + "%" }) { v -> extDepth = v.toInt() }
            ui.btn(c, "ВЫБРАТЬ ФИГУРУ И ВЫДАВИТЬ", true) { pickExtrude(a) }
        }
        val mine = ModelStore.list(this)
        if (mine.isNotEmpty()) ui.section(a, "Мои модели", false).let { c ->
            for (f in mine) {
                val row = LinearLayout(this)
                row.gravity = Gravity.CENTER_VERTICAL
                val tv = TextView(this)
                tv.text = (if (p.modelId == f.first) "● " else "○ ") + f.second
                tv.setTextColor(if (p.modelId == f.first) ui.TXT else ui.DIM); tv.textSize = 15f
                tv.setOnClickListener { p.modelId = f.first; fillDesign(a) }
                row.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(DeleteButton(this, ui) {
                    ModelStore.delete(this, f.first)
                    if (p.modelId == f.first) p.modelId = "m:0"
                    fillDesign(a)
                }, LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)))
                c.addView(row, LinearLayout.LayoutParams(-1, ui.dp(44)))
            }
        }
        ui.section(a, "Вид модели").let { c ->
            val styles = listOf("Объём", "Каркас", "Голограмма", "X-Ray", "Стекло", "Глина", "Пиксели", "Точки")
            for (s0 in 0 until 8 step 4) {
                val part = styles.subList(s0, s0 + 4)
                ui.chips(c, part, if (p.modelStyle in s0 until s0 + 4) p.modelStyle - s0 else -1) { k -> p.modelStyle = s0 + k; fillDesign(a) }
            }
            ui.chips(c, listOf("Цвет сцены", "Радуга по высоте", "По нормали"), p.modelColor) { i -> p.modelColor = i }
            ui.slider(c, "размер", 0.4f, 1.6f, p.modelScale, { v -> pct(v) }) { v -> p.modelScale = v }
            ui.slider(c, "вращение", 0f, 3f, p.modelSpin) { v -> p.modelSpin = v }
            ui.slider(c, "кувыркание", 0f, 2f, p.modelTumble) { v -> p.modelTumble = v }
            ui.slider(c, "блеск", 0f, 1f, p.modelShine, { v -> pct(v) }) { v -> p.modelShine = v }
            ui.slider(c, "угол света", 0f, 6.28f, p.modelLight, { v -> "" + (v * 57.3f).toInt() + "°" }) { v -> p.modelLight = v }
            ui.toggle(c, "Наклон телефона вращает модель", p.modelGyro) { v -> p.modelGyro = v }
            ui.chips(c, listOf("Оси: как есть", "Z вверх", "Вверх ногами"), p.modelAxis) { i -> p.modelAxis = i }
        }
    }

    private fun curId() = when (dest) { 1 -> p.shapeB; 2 -> p.giftShape; else -> p.shapeA }

    private fun setId(id: String) {
        when (dest) { 1 -> p.shapeB = id; 2 -> { p.giftShape = id; p.target = 1 }; else -> p.shapeA = id }
        p.stamp = System.currentTimeMillis()
    }

    private fun variantCard(a: LinearLayout, title: String, labels: List<String>, cur: Int, onPick: (Int) -> Unit, extra: ((LinearLayout) -> Unit)? = null) {
        ui.section(a, title).let { c ->
            var s = 0
            while (s < labels.size) {
                val part = labels.subList(s, minOf(s + 4, labels.size))
                val base = s
                ui.chips(c, part, if (cur in base until base + part.size) cur - base else -1) { k -> onPick(base + k); fillDesign(a) }
                s += 4
            }
            if (extra != null) extra(c)
        }
    }

    private fun dsFigures(a: LinearLayout) {
        when (p.scene) {
            0, 2 -> shapeUi(a)
            1 -> {
                val presets = listOf(Triple(0.42f, -0.75f, 18), Triple(0.25f, -0.3f, 26), Triple(0.12f, -0.1f, 22), Triple(1.1f, 0f, 14), Triple(0.6f, 1.2f, 10))
                var cur = -1
                for (i in presets.indices) if (presets[i].first == p.holeTilt && presets[i].second == p.holeRoll && presets[i].third == p.holeRings) cur = i
                variantCard(a, "Вид чёрной дыры", listOf("Классика", "Квазар", "Ребром", "Сверху", "Вихрь"), cur, { i ->
                    p.holeTilt = presets[i].first; p.holeRoll = presets[i].second; p.holeRings = presets[i].third
                })
            }
            3 -> variantCard(a, "Форма из слов", listOf("Сердце", "Шар", "Тор", "Спираль", "Звезда"), p.heartShape, { i -> p.heartShape = i })
            4 -> variantCard(a, "Планета", listOf("Океан", "Газовый", "Лава", "Лёд", "Сатурн", "Марс", "Луна", "Мой цвет"), p.planetStyle, { i ->
                p.planetStyle = i; if (i == 4) p.ring = true
            }) { c ->
                ui.toggle(c, "Кольцо", p.ring) { v -> p.ring = v }
                ui.toggle(c, "Луна", p.moon) { v -> p.moon = v }
            }
            5 -> variantCard(a, "Галактика", listOf("Спираль", "4 рукава", "Эллипс", "Кольцо", "Вихрь"), p.galVar, { i -> p.galVar = i })
            7 -> modelUi(a)
            8 -> { asciiPhotoUi(a); asciiUi(a) }
            else -> variantCard(a, "Символы дождя", listOf("Катакана", "Двоичный", "Латиница", "Сердечки", "Код"), p.mxVar, { i -> p.mxVar = i })
        }
    }

    private fun shapeUi(a: LinearLayout) {
        dest = if (p.scene == 2) 2 else if (dest == 2) 0 else dest
        ui.section(a, if (p.scene == 2) "Что появится из коробки" else "Фигура").let {
            if (p.scene == 2) ui.chips(it, listOf("Мишка", "Фигура из списка"), p.target) { i -> p.target = i; fillDesign(a) }
            else {
                ui.chips(it, listOf("Фигура 1", "Фигура 2"), dest) { i -> dest = i; fillDesign(a) }
                if (dest == 1 && p.shapeB.isNotEmpty()) ui.btn(it, "УБРАТЬ ФИГУРУ 2", false) { p.shapeB = ""; fillDesign(a) }
            }
            if (p.scene == 0 || p.target == 1) {
                ui.seg(it, listOf("Классика", "Новые", "Конструктор"), fsub) { i -> fsub = i; fillDesign(a) }
                when (fsub) {
                    0 -> flipGrid(it, a, Shapes.NAMES.mapIndexed { i, n -> n to "b:$i" }, "?")
                    1 -> flipGrid(it, a, ShapeGen.PRESETS.map { pr -> pr.first to ("g:" + pr.second) }, "✦")
                    else -> constructorUi(it, a)
                }
            }
        }
        if (p.scene == 2 && p.target == 0) return
        ui.section(a, "Мои фигуры").let {
            for (f in Shapes.list(this)) {
                val row = LinearLayout(this)
                row.gravity = Gravity.CENTER_VERTICAL
                val tv = TextView(this)
                tv.text = (if (curId() == f.first) "● " else "○ ") + f.second
                tv.setTextColor(if (curId() == f.first) ui.TXT else ui.DIM); tv.textSize = 15f
                tv.setOnClickListener { setId(f.first); fillDesign(a) }
                row.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
                ui.small(row, "ЭКСПОРТ") { exportPoi(f.first, f.second) }
                ui.small(row, "УДАЛИТЬ") {
                    Shapes.delete(this, f.first)
                    if (p.shapeA == f.first) p.shapeA = "b:0"
                    if (p.shapeB == f.first) p.shapeB = ""
                    if (p.giftShape == f.first) p.giftShape = "b:2"
                    fillDesign(a)
                }
                it.addView(row, LinearLayout.LayoutParams(-1, ui.dp(44)))
            }
            ui.btn(it, "ИЗ ФОТО (РЕДАКТОР)", true) {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
                i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "image/*"
                startActivityForResult(i, 1)
            }
            ui.btn(it, "ИЗ ТЕКСТА", false) {
                ui.prompt("Текст фигуры", "до 14 символов", "POI") { t -> if (t.isNotEmpty()) { setId("t:" + t.take(14)); fillDesign(a) } }
            }
        }
    }

    /** Карточки-«перевороты»: спереди только название, по нажатию карточка переворачивается и фигура применяется. */
    private fun flipGrid(c: LinearLayout, a: LinearLayout, all: List<Pair<String, String>>, glyph: String) {
        var query = ""
        val grid = vbox()
        fun fill() {
            grid.removeAllViews()
            val items = all.filter { query.isEmpty() || it.first.contains(query, true) }
            var i = 0
            while (i < items.size) {
                val row = LinearLayout(this)
                for (k in 0..2) {
                    if (i + k >= items.size) { row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)); continue }
                    val item = items[i + k]
                    val card = FlipCard(this, ui, item.first, glyph, { Shapes.shapeBitmap(this, item.second) }, curId() == item.second)
                    card.setOnClickListener { ui.hap(card); setId(item.second); card.flip { fillDesign(a) } }
                    row.addView(card, LinearLayout.LayoutParams(0, ui.dp(92), 1f).apply { marginEnd = ui.dp(8); bottomMargin = ui.dp(8) })
                }
                grid.addView(row)
                i += 3
            }
        }
        ui.search(c, "Поиск по фигурам…") { q -> query = q.trim(); fill() }
        c.addView(grid)
        fill()
    }

    private fun applyGen() {
        val t = ShapeGen.TYPES[genType]
        setId("g:" + t.key + ":" + genN + ":" + genK)
    }

    private fun constructorUi(c: LinearLayout, a: LinearLayout) {
        val t = ShapeGen.TYPES[genType]
        ui.seg(c, ShapeGen.TYPES.map { it.name }, genType) { i ->
            genType = i
            val tt = ShapeGen.TYPES[i]
            genN = tt.pDef; genK = tt.kDef
            applyGen(); fillDesign(a)
        }
        if (t.hasN) ui.slider(c, t.pName, t.pMin.toFloat(), t.pMax.toFloat(), genN.toFloat(), { v -> "" + v.toInt() }) { v -> genN = v.toInt(); applyGen() }
        if (t.hasK) ui.slider(c, t.kName, t.kMin.toFloat(), t.kMax.toFloat(), genK.toFloat(), { v -> "" + v.toInt() }) { v -> genK = v.toInt(); applyGen() }
        ui.btn(c, "ПРИМЕНИТЬ ФИГУРУ", true) { applyGen(); fillDesign(a) }
        ui.btn(c, "СОХРАНИТЬ В «МОИ ФИГУРЫ»", false) {
            val spec = t.key + ":" + genN + ":" + genK
            ui.prompt("Название фигуры", "например: Моя звезда", ShapeGen.nameOf(spec)) { nm ->
                if (nm.isNotEmpty()) { Shapes.save(this, nm.take(24), ShapeGen.mask(spec)); fillDesign(a) }
            }
        }
    }

    private fun asciiUi(a: LinearLayout) {
        ui.section(a, "ASCII-режим", p.scene == 8,
            "Превращает картинку в символы, как в роликах «обои из ASCII»: вблизи это цветной текст, издали обычная картинка. Фильтр работает с любой сценой. Чем больше символов в ширину, тем ближе результат к оригиналу. Нагрузка небольшая, всё считает видеокарта.").let { c ->
            if (p.scene != 8) ui.toggle(c, "ASCII-фильтр для всей сцены", p.asciiOn) { v -> p.asciiOn = v }
            ui.slider(c, "символов в ширину", 40f, 160f, p.asciiCols.toFloat(), { v -> "" + v.toInt() }) { v -> p.asciiCols = v.toInt() }
            ui.note(c, "Набор символов")
            twoRows(c, AsciiFx.RAMP_NAMES, p.asciiRamp) { i -> p.asciiRamp = i }
            ui.note(c, "Цвет символов")
            ui.chips(c, AsciiFx.MODES, p.asciiMode) { i -> p.asciiMode = i }
            ui.slider(c, "бегущая волна яркости", 0f, 1f, p.asciiScan, { v -> pct(v) }) { v -> p.asciiScan = v }
            ui.slider(c, "подложка под символами", 0f, 0.3f, p.asciiBg, { v -> pct(v) }) { v -> p.asciiBg = v }
            if (android.os.Build.VERSION.SDK_INT < 33) ui.note(c, "На Android ниже 13 работает упрощённая версия: символов меньше.")
        }
    }

    private fun asciiPhotoUi(a: LinearLayout) {
        ui.section(a, "ASCII-фото", true,
            "Выбери фото из галереи, и обои будут собраны из его символов. Анимация «Отъезд» повторяет эффект из роликов: камера медленно отъезжает, и текст складывается в картинку.").let { c ->
            ui.btn(c, "ВЫБРАТЬ ФОТО ИЗ ГАЛЕРЕИ", true) { pickAsciiImage() }
            ui.btn(c, "ДЕМО-КАРТИНКА (ГЛАЗ)", false) { p.asciiImg = ""; p.stamp = System.currentTimeMillis(); fillDesign(a) }
            ui.chips(c, listOf("Без анимации", "Дыхание", "Дрейф", "Отъезд"), p.asciiAnim) { i -> p.asciiAnim = i }
        }
    }

    private fun pickAsciiImage() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "image/*"
        startActivityForResult(i, 10)
    }

    private fun handleAsciiPick(uri: Uri) {
        Thread {
            try {
                val name = ImageStore.save(this, uri)
                runOnUiThread {
                    p.asciiImg = name; p.scene = 8; p.stamp = System.currentTimeMillis()
                    ui.toast("Фото добавлено")
                    showTab(tab)
                }
            } catch (e: ModelException) {
                runOnUiThread { ui.toast(e.message ?: "Не удалось открыть фото") }
            } catch (e: Throwable) {
                CrashLog.add(this, "Импорт ASCII-фото", e)
                runOnUiThread { ui.toast("Не удалось открыть фото") }
            }
        }.start()
    }

    private fun dsBrush(a: LinearLayout) {
        val n = try { val o = NeonBrush(); o.load(p.brushJson); o.strokes.size } catch (e: Exception) { 0 }
        ui.section(a, "Неоновая кисть").let { c ->
            ui.btn(c, "РИСОВАТЬ НА ОБОЯХ" + (if (n > 0) " ($n)" else ""), true) { startActivity(Intent(this, BrushActivity::class.java)) }
            ui.toggle(c, "Показывать рисунок", p.brushOn) { v -> p.brushOn = v }
            ui.slider(c, "скорость импульсов", 0.2f, 3f, p.brushSpeed) { v -> p.brushSpeed = v }
            ui.slider(c, "свечение", 0.3f, 2f, p.brushGlow) { v -> p.brushGlow = v }
            ui.toggle(c, "Частицы за импульсами", p.brushParticles) { v -> p.brushParticles = v }
            if (n > 0) ui.btn(c, "СТЕРЕТЬ РИСУНОК", false) { p.brushJson = "[]"; fillDesign(a) }
        }
    }

    private fun pickImage(idx: Int) {
        pendingImg = idx
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "image/*"
        startActivityForResult(i, 9)
    }

    private fun handleImagePick(uri: Uri) {
        val idx = pendingImg
        Thread {
            try {
                val name = ImageStore.save(this, uri)
                runOnUiThread {
                    val wl = Widgets.load(p)
                    if (idx in wl.indices) {
                        val sh = wl[idx].text.split(';').getOrElse(1) { "" }
                        wl[idx].text = "$name;$sh"
                        Widgets.save(p, wl)
                    }
                    ui.toast("Картинка добавлена")
                    showTab(tab)
                }
            } catch (e: ModelException) {
                runOnUiThread { ui.toast(e.message ?: "Не удалось открыть картинку") }
            } catch (e: Throwable) {
                CrashLog.add(this, "Импорт картинки", e)
                runOnUiThread { ui.toast("Не удалось открыть картинку") }
            }
        }.start()
    }

    private fun pickShape(wl: MutableList<Wdg>, idx: Int, a: LinearLayout) {
        val names = ArrayList<String>(); val ids = ArrayList<String>()
        names.add("Без маски (прямоугольник)"); ids.add("")
        for (i in Shapes.NAMES.indices) { names.add(Shapes.NAMES[i]); ids.add("b:$i") }
        for (pr in ShapeGen.PRESETS) { names.add(pr.first); ids.add("g:" + pr.second) }
        for (f in Shapes.list(this)) { names.add("★ " + f.second); ids.add(f.first) }
        AlertDialog.Builder(this).setTitle("Форма для фото").setItems(names.toTypedArray()) { _, k ->
            val w = wl[idx]
            w.text = w.text.split(';')[0] + ";" + ids[k]
            Widgets.save(p, wl)
            fillWidget(a, wl, idx)
        }.show()
    }

    private fun dsColor(a: LinearLayout) {
        ui.section(a, "Цвет").let {
            val sph = ColorSphereView(this, ui) { mode, col ->
                when (mode) { 0 -> p.colShadow = col; 2 -> p.colGlow = col; else -> { p.colorInt = col; p.rainbow = false } }
            }
            sph.setColors(if (p.colShadow != 0) p.colShadow else 0xFF1A1030.toInt(), p.colorInt,
                if (p.colGlow != 0) p.colGlow else lerpColor(p.colorInt, Color.WHITE, 0.5f))
            it.addView(sph, LinearLayout.LayoutParams(-1, -2))
            ui.note(it, "Неоновые пары цветов")
            ColorPills.add(it, ui, -1) { _, c1, c2 -> p.colorInt = c1; p.colGlow = c2; p.rainbow = false; colorChanged(a) }
            ui.note(it, "Быстрые цвета")
            ui.swatches(it, Prefs.PALETTE, Prefs.PALETTE.indexOf(p.colorInt)) { i -> p.colorInt = Prefs.PALETTE[i]; p.rainbow = false; colorChanged(a) }
            ui.swatches(it, Prefs.PALETTE2, Prefs.PALETTE2.indexOf(p.colorInt)) { i -> p.colorInt = Prefs.PALETTE2[i]; p.rainbow = false; colorChanged(a) }
            ui.field(it, "Свой цвет, например #FF8800", String.format("#%06X", p.colorInt and 0xFFFFFF)) { s ->
                val m = Regex("^#?([0-9A-Fa-f]{6})$").find(s.trim())
                if (m != null) { p.colorInt = 0xFF000000.toInt() or m.groupValues[1].toInt(16); p.rainbow = false }
            }
            if (p.scene == 0) ui.chips(it, listOf("Один цвет", "Радуга"), if (p.rainbow) 1 else 0) { i -> p.rainbow = (i == 1) }
        }
    }

    private fun dsMotion(a: LinearLayout) {
        ui.section(a, "Движение", false).let {
            if (p.scene == 0) ui.chips(it, listOf("Вращение", "Покачивание"), p.mode) { i -> p.mode = i }
            ui.slider(it, "скорость", 0.2f, 3f, p.speed) { v -> p.speed = v }
            if (p.scene == 0) {
                ui.slider(it, "глубина 3D", 0f, 2f, p.depth) { v -> p.depth = v }
                ui.slider(it, "толщина линий", 0.5f, 3f, p.lineW) { v -> p.lineW = v }
            }
            ui.toggle(it, "Рябь при касании и разблокировке", p.touch) { v -> p.touch = v }
            ui.toggle(it, "Параллакс при листании", p.parallax) { v -> p.parallax = v }
        }
    }

    private fun dsPlace(a: LinearLayout) {
        ui.section(a, "Размер и место").let {
            ui.slider(it, "размер", 0.4f, 2f, p.scale) { v -> p.scale = v }
            ui.slider(it, "по горизонтали", 0f, 1f, p.posX, { v -> pct(v) }) { v -> p.posX = v }
            ui.slider(it, "по вертикали", 0f, 1f, p.posY, { v -> pct(v) }) { v -> p.posY = v }
            ui.slider(it, "яркость", 0.2f, 1f, p.bright, { v -> pct(v) }) { v -> p.bright = v }
            ui.toggle(it, "Ночью приглушать (22:00–07:00)", p.night) { v -> p.night = v }
            spacer(it, 8)
            ui.btn(it, "ДВИГАТЬ ПАЛЬЦЕМ НА ЭКРАНЕ", true) { startActivity(Intent(this, LayoutActivity::class.java)) }
            ui.btn(it, "СБРОСИТЬ ПОЛОЖЕНИЕ", false) { p.posX = 0.5f; p.posY = 0.46f; p.scale = 1f; fillDesign(a) }
        }
    }

    private fun dsFx(a: LinearLayout) {
        ui.section(a, "Фон и эффекты", false).let {
            ui.chips(it, listOf("Чёрный", "Градиент", "Сетка", "Звёзды", "Дождь"), p.bg) { i -> p.bg = i }
            if (p.scene == 0) ui.chips(it, listOf("Свечение вкл", "Свечение выкл"), if (p.glow) 0 else 1) { i -> p.glow = (i == 0) }
        }
    }

    private fun sceneLabel(i: Int) = Formats.SCENES[i]

    private fun dsPair(a: LinearLayout) {
        ui.section(a, "Парные обои", true,
            "Одни обои на экране блокировки, другие на рабочем столе. При разблокировке происходит плавный переход. Включи переключатель и выбери готовую пару или настрой каждую сторону сам. Виджетам можно задать, на каком экране они видны (в редакторе виджета, вкладка «Место»).").let { c ->
            ui.toggle(c, "Включить парные обои", p.pair) { v -> p.pair = v; r.setLocked(false, false); fillDesign(a) }
        }
        ui.section(a, "Готовые пары", !p.pair).let { c ->
            for (t in PairKit.ALL) ui.btn(c, t.name, false) { PairKit.apply(p, t); r.setLocked(false, false); fillDesign(a) }
            ui.btn(c, "Планета приближается", false) { Themes.apply(p, Themes.ALL.first { it.name == "Планета: приближение" }); fillDesign(a) }
            ui.btn(c, "Подарок → Сердце", false) { Themes.apply(p, Themes.ALL.first { it.name == "Сюрприз" }); fillDesign(a) }
        }
        if (!p.pair) return
        ui.section(a, "Предпросмотр перехода").let { c ->
            ui.chips(c, listOf("Блокировка", "Рабочий стол", "▶ Переход"), -1) { i ->
                when (i) { 0 -> r.setLocked(true, false); 1 -> r.setLocked(false, false); else -> { r.setLocked(true, false); r.setLocked(false, true) } }
            }
            ui.slider(c, "прокрутить вручную", 0f, 1f, 0f, { v -> pct(v) }) { v -> r.scrubPair(v) }
        }
        ui.section(a, "Экран блокировки").let { c ->
            val names = listOf("Та же") + (0 until Formats.SCENES.size).map { sceneLabel(it) }
            var s = 0
            while (s < names.size) {
                val part = names.subList(s, minOf(s + 4, names.size))
                val base = s
                ui.chips(c, part, if ((p.lockScene + 1) in base until base + part.size) p.lockScene + 1 - base else -1) { k -> p.lockScene = base + k - 1; fillDesign(a) }
                s += 4
            }
            ui.toggle(c, "Свой цвет на блокировке", p.lockColorOn) { v -> p.lockColorOn = v; fillDesign(a) }
            if (p.lockColorOn) ui.swatches(c, Prefs.PALETTE, Prefs.PALETTE.indexOf(p.lockColor)) { i -> p.lockColor = Prefs.PALETTE[i] }
            ui.slider(c, "размер", 0.2f, 2f, p.lockScale) { v -> p.lockScale = v }
            ui.slider(c, "по горизонтали", 0f, 1f, p.lockX, { v -> pct(v) }) { v -> p.lockX = v }
            ui.slider(c, "по вертикали", 0f, 1f, p.lockY, { v -> pct(v) }) { v -> p.lockY = v }
            ui.slider(c, "яркость", 0.2f, 1f, p.lockBright, { v -> pct(v) }) { v -> p.lockBright = v }
            ui.slider(c, "скорость движения", 0f, 3f, p.lockSpeed) { v -> p.lockSpeed = v }
            ui.toggle(c, "Виджеты показывать и на блокировке", p.lockWidgets) { v -> p.lockWidgets = v }
        }
        ui.section(a, "Переход").let { c ->
            ui.chips(c, listOf("Плавно", "Приближение", "Сдвиг", "Вспышка"), p.pairStyle) { i -> p.pairStyle = i }
            ui.slider(c, "длительность", 0.3f, 3f, p.pairDur, { v -> "%.1f с".format(v) }) { v -> p.pairDur = v }
            ui.chips(c, listOf("Плавно", "Быстро", "Пружина", "Сразу"), p.pairEase) { i -> p.pairEase = i }
        }
        ui.section(a, "Быстрые действия", false).let { c ->
            ui.btn(c, "ПОМЕНЯТЬ МЕСТАМИ БЛОКИРОВКУ И РАБОЧИЙ СТОЛ", false) { PairKit.swap(p); r.setLocked(false, false); fillDesign(a) }
            ui.btn(c, "СДЕЛАТЬ БЛОКИРОВКУ КАК РАБОЧИЙ СТОЛ", false) { PairKit.copyHomeToLock(p); fillDesign(a) }
        }
    }

    private fun dsFine(a: LinearLayout) {
        ui.section(a, "Тонкая настройка: " + Formats.SCENES[p.scene], false).let { c ->
            when (p.scene) {
                0 -> ui.field(c, "Свой текст вместо кода", p.codeText) { s -> p.codeText = s.take(120) }
                1 -> {
                    ui.slider(c, "наклон диска", 0.05f, 1.4f, p.holeTilt, { v -> "" + (v * 57.3f).toInt() + "°" }) { v -> p.holeTilt = v }
                    ui.slider(c, "поворот", -1.6f, 1.6f, p.holeRoll, { v -> "" + (v * 57.3f).toInt() + "°" }) { v -> p.holeRoll = v }
                    ui.slider(c, "число колец", 6f, 30f, p.holeRings.toFloat(), { v -> "" + v.toInt() }) { v -> p.holeRings = v.toInt() }
                }
                2 -> ui.slider(c, "длина цикла", 8f, 30f, p.giftLoop, { v -> "" + v.toInt() + " с" }) { v -> p.giftLoop = v }
                3 -> {
                    ui.slider(c, "частота пульса", 0.5f, 2f, p.beat) { v -> p.beat = v }
                    ui.slider(c, "скорость вращения", 0f, 3f, p.heartSpin) { v -> p.heartSpin = v }
                }
                4, 5 -> {
                    ui.slider(c, "наклон", 0.05f, 1.4f, p.holeTilt, { v -> "" + (v * 57.3f).toInt() + "°" }) { v -> p.holeTilt = v }
                    ui.slider(c, "поворот", -1.6f, 1.6f, p.holeRoll, { v -> "" + (v * 57.3f).toInt() + "°" }) { v -> p.holeRoll = v }
                }
                7 -> ui.slider(c, "скорость вращения", 0f, 3f, p.modelSpin) { v -> p.modelSpin = v }
                8 -> ui.note(c, "Настройки ASCII — в разделе «ASCII-режим» выше.")
                else -> ui.slider(c, "скорость падения", 0.2f, 3f, p.speed) { v -> p.speed = v }
            }
        }
    }

    private fun dsGestures(a: LinearLayout) {
        ui.section(a, "Жесты на обоях", false,
            "Двойное касание по обоям (на пустом месте рабочего стола) запускает выбранное действие. Работает, если лаунчер передаёт касания обоям.").let { c ->
            ui.note(c, "Двойной тап:")
            twoRows(c, listOf("Ничего", "Случайная тема", "Пауза / старт", "Следующая сборка", "Случайный цвет"), p.dblTap) { i -> p.dblTap = i }
        }
    }

    private fun dsBattery(a: LinearLayout) {
        ui.section(a, "Статичные обои", false).let {
            ui.toggle(it, "Не двигаются (один кадр)", p.static) { v -> p.static = v }
            ui.slider(it, "какой кадр показать", 0f, 20f, p.staticT, { v -> "" + v.toInt() + " с" }) { v -> p.staticT = v }
        }
        ui.section(a, "Плавность и экономия").let {
            val f = listOf(30, 45, 60, 90, 120)
            ui.chips(it, f.map { x -> "$x" }, f.indexOf(p.fps).coerceAtLeast(0)) { i -> p.fps = f[i] }
            val ecos = listOf(0, 30, 60, 120)
            ui.chips(it, listOf("Не замирать", "30 с", "1 мин", "2 мин"), ecos.indexOf(p.eco).coerceAtLeast(0)) { i -> p.eco = ecos[i] }
            ui.chips(it, listOf("Лёгкое", "Баланс", "Красивое"), p.quality) { i -> p.quality = i }
            ui.toggle(it, "Экономить при низком заряде", p.saver) { v -> p.saver = v }
            ui.btn(it, "ОПТИМИЗИРОВАТЬ СЕЙЧАС", false) { optimizeNow() }
        }
    }

    // ================= ВИДЖЕТЫ =================
    private fun pageWidgets() {
        previewCard(0.26f)
        val wl = Widgets.load(p)
        if (editing in wl.indices) { widgetEditor(wl, editing); return }
        ui.card(content, "", "Виджеты на экране: " + wl.size).let { c ->
            for (i in wl.indices) {
                val w = wl[i]
                val row = LinearLayout(this)
                row.gravity = Gravity.CENTER_VERTICAL
                val dot = View(this)
                val g = GradientDrawable()
                g.setShape(GradientDrawable.OVAL); g.setColor(w.color)
                dot.background = g
                row.addView(dot, LinearLayout.LayoutParams(ui.dp(14), ui.dp(14)).apply { marginEnd = ui.dp(10) })
                val tv = TextView(this)
                tv.text = Widgets.TYPES[w.type] + " · " + Widgets.STYLES[w.type][w.style]
                tv.setTextColor(ui.TXT); tv.textSize = 15f
                tv.setOnClickListener { editing = i; wsub = 0; showTab(2) }
                row.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
                ui.small(row, "ИЗМЕНИТЬ") { editing = i; wsub = 0; showTab(2) }
                c.addView(row, LinearLayout.LayoutParams(-1, ui.dp(44)))
            }
            if (wl.size < Widgets.MAX) ui.btn(c, "+ ДОБАВИТЬ ВИДЖЕТ", true) {
                AlertDialog.Builder(this).setTitle("Тип виджета").setItems(Widgets.TYPES.toTypedArray()) { _, k ->
                    wl.add(Widgets.make(k, p.colorInt, wl.size)); Widgets.save(p, wl); editing = wl.size - 1; wsub = 0; showTab(2)
                    if (k == 13) pickImage(wl.size - 1)
                }.show()
            }
            if (wl.isNotEmpty()) ui.btn(c, "ПЕРЕМЕСТИТЬ ПАЛЬЦЕМ", false) { startActivity(Intent(this, LayoutActivity::class.java)) }
        }
    }

    private fun widgetEditor(wl: MutableList<Wdg>, idx: Int) {
        val w = wl[idx]
        val a = vbox()
        ui.card(content, "", Widgets.TYPES[w.type]).let { c ->
            ui.seg(c, listOf("Вид", "Цвет", "Место"), wsub) { i -> wsub = i; fillWidget(a, wl, idx) }
            c.addView(a)
            fillWidget(a, wl, idx)
            spacer(c, 6)
            ui.btn(c, "УДАЛИТЬ ВИДЖЕТ", false) { wl.removeAt(idx); Widgets.save(p, wl); editing = -1; showTab(2) }
            ui.btn(c, "ГОТОВО", true) { editing = -1; showTab(2) }
        }
    }

    private fun twoRows(a: LinearLayout, labels: List<String>, cur: Int, onPick: (Int) -> Unit) {
        var s = 0
        while (s < labels.size) {
            val part = labels.subList(s, minOf(s + 5, labels.size))
            val base = s
            ui.chips(a, part, if (cur in base until base + part.size) cur - base else -1) { k -> onPick(base + k) }
            s += 5
        }
    }

    private fun fillWidget(a: LinearLayout, wl: MutableList<Wdg>, idx: Int) {
        a.removeAllViews()
        val w = wl[idx]
        fun save() { Widgets.save(p, wl) }
        when (wsub) {
            0 -> {
                if (Widgets.STYLES[w.type].size > 1) twoRows(a, Widgets.STYLES[w.type], w.style) { i -> w.style = i; save(); fillWidget(a, wl, idx) }
                twoRows(a, Widgets.ANIMS, w.anim) { i -> w.anim = i; save(); fillWidget(a, wl, idx) }
                twoRows(a, Widgets.FONTS, w.font) { i -> w.font = i; save(); fillWidget(a, wl, idx) }
                twoRows(a, Widgets.FX, w.fx) { i -> w.fx = i; save(); fillWidget(a, wl, idx) }
                if (w.type == 13) twoRows(a, ImageFx.EFFECTS, w.ex) { i -> w.ex = i; save(); fillWidget(a, wl, idx) }
            }
            1 -> {
                ui.swatches(a, Prefs.PALETTE, Prefs.PALETTE.indexOf(w.color)) { i -> w.color = Prefs.PALETTE[i]; save(); fillWidget(a, wl, idx) }
                ui.swatches(a, Prefs.PALETTE2, Prefs.PALETTE2.indexOf(w.color)) { i -> w.color = Prefs.PALETTE2[i]; save(); fillWidget(a, wl, idx) }
                if (w.fx == 3 || w.type == 13 || w.type == 14) ui.swatches(a, Prefs.PALETTE, Prefs.PALETTE.indexOf(w.color2)) { i -> w.color2 = Prefs.PALETTE[i]; save(); fillWidget(a, wl, idx) }
                ui.slider(a, "прозрачность", 0.2f, 1f, w.op, { v -> pct(v) }) { v -> w.op = v; save() }
                ui.toggle(a, "Свечение", w.glow) { v -> w.glow = v; save() }
                ui.chips(a, Widgets.PLATES, w.plate) { i -> w.plate = i; save() }
            }
            else -> {
                ui.slider(a, "размер", 0.4f, 3f, w.size) { v -> w.size = v; save() }
                ui.slider(a, "поворот", -45f, 45f, w.rot, { v -> "" + v.toInt() + "°" }) { v -> w.rot = v; save() }
                ui.slider(a, "по горизонтали", 0f, 1f, w.x, { v -> pct(v) }) { v -> w.x = v; save() }
                ui.slider(a, "по вертикали", 0f, 1f, w.y, { v -> pct(v) }) { v -> w.y = v; save() }
                if (w.type == 3) ui.field(a, "Текст", w.text) { s -> w.text = s.take(80); save() }
                ui.note(a, "Показывать на:")
                ui.chips(a, listOf("Везде", "Блокировка", "Раб. стол"), w.scr) { i -> w.scr = i; save() }
                if (w.type == 12) ui.field(a, "Бегущий текст", w.text) { s -> w.text = s.take(80); save() }
                if (w.type == 13) {
                    ui.btn(a, "ВЫБРАТЬ ДРУГОЕ ФОТО", false) { pickImage(idx) }
                    val shapeId = w.text.split(';').getOrElse(1) { "" }
                    ui.btn(a, "ФОРМА: " + (if (shapeId.isEmpty()) "без маски" else Shapes.nameOf(shapeId)), true) { pickShape(wl, idx, a) }
                }
                if (w.type == 14) {
                    ui.field(a, "Текст", w.text) { s -> w.text = s.take(40); save() }
                    ui.slider(a, "изгиб по дуге", -180f, 180f, w.pa, { v -> "" + v.toInt() + "°" }) { v -> w.pa = v; save() }
                    ui.slider(a, "3D-тень (глубина)", 0f, 1f, w.pb, { v -> pct(v) }) { v -> w.pb = v; save() }
                }
                if (!proOpen) ui.btn(a, "⚙  ГЛУБОКАЯ НАСТРОЙКА (PRO)", false) { proOpen = true; fillWidget(a, wl, idx) }
                else ui.section(a, "Pro-студия", true,
                    "Полный набор параметров элемента: 3D-наклон, глубина, скорость и фаза анимации, режим смешивания, тень, реакция на гироскоп и на нажатия по обоям.").let { c ->
                    ui.slider(c, "3D-наклон по X", -60f, 60f, w.tiltX, { v -> "" + v.toInt() + "°" }) { v -> w.tiltX = v; save() }
                    ui.slider(c, "3D-наклон по Y", -60f, 60f, w.tiltY, { v -> "" + v.toInt() + "°" }) { v -> w.tiltY = v; save() }
                    ui.slider(c, "глубина (ближе / дальше)", -1f, 1f, w.depth, { v -> "%.2f".format(v) }) { v -> w.depth = v; save() }
                    ui.slider(c, "скорость анимации", 0.2f, 3f, w.spd) { v -> w.spd = v; save() }
                    ui.slider(c, "фаза анимации", 0f, 1f, w.phase, { v -> pct(v) }) { v -> w.phase = v; save() }
                    ui.slider(c, "тень", 0f, 1f, w.shd, { v -> pct(v) }) { v -> w.shd = v; save() }
                    ui.slider(c, "реакция на гироскоп", 0f, 1f, w.gyro, { v -> pct(v) }) { v -> w.gyro = v; save() }
                    ui.note(c, "Режим смешивания")
                    twoRows(c, listOf("Обычное", "Сложение", "Экран", "Умножение", "Наложение", "Светлее", "Темнее"), w.blend) { i -> w.blend = i; save() }
                    ui.toggle(c, "Пульс при нажатии на обои", w.tapPulse) { v -> w.tapPulse = v; save() }
                    ui.btn(c, "СВЕРНУТЬ PRO", false) { proOpen = false; fillWidget(a, wl, idx) }
                }
                if (w.type == 7) {
                    val parts = w.text.split(';')
                    val date = parts[0]
                    ui.field(a, "Название события", parts.getOrElse(1) { "" }) { s -> w.text = w.text.split(';')[0] + ";" + s.take(20); save() }
                    ui.btn(a, "ДАТА: $date", false) {
                        val d = try { LocalDate.parse(date) } catch (e: Exception) { LocalDate.now() }
                        DatePickerDialog(this, { _, y, m, dd ->
                            w.text = String.format("%04d-%02d-%02d", y, m + 1, dd) + ";" + w.text.split(';').getOrElse(1) { "" }
                            save(); fillWidget(a, wl, idx)
                        }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }
                }
                if (w.type == 9) {
                    val parts = w.text.split(';')
                    ui.field(a, "Название города", parts[0]) { s -> w.text = s.take(16) + ";" + w.text.split(';').getOrElse(1) { "0" }; save() }
                    val off = parts.getOrElse(1) { "0" }.trim().toIntOrNull() ?: 0
                    ui.slider(a, "часовой пояс", -12f, 14f, off.toFloat(), { v -> "UTC" + (if (v >= 0) "+" else "") + v.toInt() }) { v ->
                        w.text = w.text.split(';')[0] + ";" + v.toInt(); save()
                    }
                }
                spacer(a, 6)
                ui.btn(a, "ПЕРЕМЕСТИТЬ ПАЛЬЦЕМ", true) { startActivity(Intent(this, LayoutActivity::class.java).putExtra("sel", idx)) }
            }
        }
    }

    // ================= ТЕМЫ =================
    private fun pageThemes() {
        previewCard(0.22f)
        val a = vbox()
        ui.seg(content, listOf("Обои", "Сборки", "Приложение"), tsub) { i -> tsub = i; fillThemes(a) }
        content.addView(a)
        fillThemes(a)
    }

    private fun fillThemes(a: LinearLayout) {
        a.removeAllViews()
        when (tsub) {
            0 -> Gallery.themes(this, ui, a, p) { changed -> if (changed) recreate() else pv?.invalidate() }
            1 -> {
                val list = Presets.list(this)
                ui.section(a, "Мои сборки").let { c ->
                    if (list.isEmpty()) ui.note(c, "Пока нет сохранённых сборок. Нажми «Сохранить текущие обои».")
                    else {
                        presetSel = presetSel.coerceIn(0, list.size - 1)
                        c.addView(GlideCarousel(this, ui, list.map { it.name }, presetSel) { i -> presetSel = i }, LinearLayout.LayoutParams(-1, ui.dp(98)))
                        ui.btn(c, "ПРИМЕНИТЬ ВЫБРАННУЮ", true) {
                            val f = list[presetSel.coerceIn(0, list.size - 1)]
                            Presets.apply(this, p, f.file); r.reload(); ui.toast(f.name)
                        }
                        val dr = LinearLayout(this)
                        dr.gravity = Gravity.CENTER_VERTICAL
                        val dt = TextView(this)
                        dt.text = "Удалить выбранную: удерживай корзину"; dt.setTextColor(ui.DIM); dt.textSize = 13f
                        dr.addView(dt, LinearLayout.LayoutParams(0, -2, 1f))
                        dr.addView(DeleteButton(this, ui) {
                            Presets.delete(this, list[presetSel.coerceIn(0, list.size - 1)].file)
                            presetSel = 0; fillThemes(a)
                        }, LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)))
                        c.addView(dr)
                    }
                    ui.btn(c, "+ СОХРАНИТЬ ТЕКУЩИЕ ОБОИ", true) {
                        ui.prompt("Название сборки", "например: Вечерняя", "") { n -> if (n.isNotEmpty()) { Presets.save(this, p, n); presetSel = 0; fillThemes(a) } }
                    }
                }
                ui.section(a, "Автосмена").let { c ->
                    ui.chips(c, listOf("Выкл", "Каждый раз", "Каждый час", "Каждый день"), p.shuffle) { i ->
                        p.shuffle = i
                        if (i > 0 && list.size < 2) ui.toast("Сохрани минимум 2 сборки")
                    }
                }
            }
            else -> {
                ui.section(a, "Темы приложения").let { c ->
                    for (i in 0 until Skin.COUNT) {
                        val sd = Skin.def(i, p)
                        val row = LinearLayout(this)
                        row.gravity = Gravity.CENTER_VERTICAL
                        row.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8))
                        row.background = ui.bg(sd.panel2, if (p.skin == i) ui.G else sd.line, 16)
                        val dot = View(this)
                        val g = GradientDrawable()
                        g.setShape(GradientDrawable.OVAL); g.setColor(sd.accent)
                        dot.background = g
                        row.addView(dot, LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)))
                        val tv = TextView(this)
                        tv.text = sd.name + (if (sd.mood) "  · настроение" else "") + (if (i == Skin.CHAMELEON) "  · под цвет обоев" else "")
                        tv.setTextColor(sd.text); tv.textSize = 16f; tv.setPadding(ui.dp(12), 0, 0, 0)
                        row.addView(tv)
                        row.setOnClickListener { ui.hap(row); applySkin(i) }
                        c.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(8) })
                    }
                }
                ui.section(a, "Своя тема").let { c ->
                    ui.slider(c, "оттенок", 0f, 360f, p.customH, { v -> "" + v.toInt() + "°" }) { v -> p.customH = v }
                    ui.slider(c, "насыщенность", 0f, 1f, p.customS, { v -> pct(v) }) { v -> p.customS = v }
                    ui.slider(c, "яркость акцента", 0.3f, 1f, p.customV, { v -> pct(v) }) { v -> p.customV = v }
                    ui.slider(c, "прозрачность панелей", 0.3f, 1f, p.customA, { v -> pct(v) }) { v -> p.customA = v }
                    ui.btn(c, "ПРИМЕНИТЬ СВОЮ ТЕМУ", true) { applySkin(Skin.CUSTOM) }
                }
                dockSettings(a); ui.section(a, "Акцент и углы").let { c ->
                    ui.swatches(c, Prefs.PALETTE, Prefs.PALETTE.indexOf(p.accentCustom)) { i -> p.accentCustom = Prefs.PALETTE[i]; recreate() }
                    ui.swatches(c, Prefs.PALETTE2, Prefs.PALETTE2.indexOf(p.accentCustom)) { i -> p.accentCustom = Prefs.PALETTE2[i]; recreate() }
                    ui.btn(c, "АКЦЕНТ ИЗ ТЕМЫ", false) { p.accentCustom = 0; recreate() }
                    ui.chips(c, listOf("Острые", "Мягкие", "Круглые"), p.corners) { i -> p.corners = i; recreate() }
                    ui.toggle(c, "Менять оформление вместе с темой обоев", p.skinWithTheme) { v -> p.skinWithTheme = v }
                    ui.toggle(c, "Анимированный фон интерфейса", p.uiAnim) { v -> p.uiAnim = v; backdrop.running = v; backdrop.invalidate() }
                }
            }
        }
    }

    // ================= ПРОФИЛЬ =================
    private fun pageProfile() {
        ui.card(content, "", "Профиль").let { c ->
            val row = LinearLayout(this)
            row.gravity = Gravity.CENTER_VERTICAL
            val av = ImageView(this)
            av.setImageResource(R.drawable.ic_avatar)
            row.addView(av, LinearLayout.LayoutParams(ui.dp(64), ui.dp(64)))
            val col = vbox()
            col.setPadding(ui.dp(12), 0, 0, 0)
            ui.field(col, "Твой ник", p.author) { s -> p.author = s.take(24).ifEmpty { "аноним" } }
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            c.addView(row)
        }
        ui.card(content, "", "Файлы и обмен").let {
            ui.btn(it, "ИМПОРТ .poa / .poi", true) { pickFile() }
            it.addView(ProgressButton(this, ui, "⬇  ЭКСПОРТ ОБОЕВ В .poa") { exportPoa() }, LinearLayout.LayoutParams(-1, ui.dp(50)).apply { bottomMargin = ui.dp(8) })
            it.addView(ProgressButton(this, ui, "⬇  СОХРАНИТЬ КАДР В ГАЛЕРЕЮ") { saveFrame() }, LinearLayout.LayoutParams(-1, ui.dp(50)).apply { bottomMargin = ui.dp(8) })
            ui.btn(it, "ОТКАТИТЬ ПОСЛЕДНИЙ ПАК", false) {
                if (p.restoreBackup()) { r.reload(); ui.toast("Откат выполнен"); showTab(4) } else ui.toast("Нечего откатывать")
            }
        }
        ui.card(content, "", "Диагностика").let {
            ui.toggle(it, "Показывать FPS и нагрузку в предпросмотре", p.hud) { v -> p.hud = v }
            ui.btn(it, "ОПТИМИЗИРОВАТЬ ПАМЯТЬ И FPS", true) { optimizeNow() }
            ui.btn(it, "ЖУРНАЛ ОШИБОК", false) { showLog() }
            ui.btn(it, "СБРОСИТЬ ВСЕ НАСТРОЙКИ ОБОЕВ", false) { resetAll() }
        }
    }

    // ================= Файлы =================
    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = "*/*"
        startActivityForResult(i, 2)
    }

    private fun createDoc(fileName: String, mime: String = "application/octet-stream") {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE); i.type = mime
        i.putExtra(Intent.EXTRA_TITLE, fileName)
        startActivityForResult(i, 3)
    }

    private fun exportPoi(id: String, name: String) {
        val m = Shapes.resolve(this, id)
        if (m == null) { ui.toast("Не удалось прочитать фигуру"); return }
        pendingBytes = Formats.poiToText(name, m).toByteArray(Charsets.UTF_8)
        createDoc("$name.poi")
    }

    private fun exportPoa() {
        ui.prompt("Название пака", "например: Неоновая планета", "") { name ->
            if (name.isNotEmpty()) {
                AlertDialog.Builder(this).setTitle("Категория").setItems(Formats.CATEGORIES.toTypedArray()) { _, w ->
                    pendingBytes = Formats.buildPoa(p, Shapes.nameOf(p.shapeA), Shapes.resolve(this, p.shapeA), name, p.author, Formats.CATEGORIES[w], "").toByteArray(Charsets.UTF_8)
                    createDoc("$name.poa")
                }.show()
            }
        }
    }

    private fun importFile(uri: Uri) {
        try {
            val text = Formats.readText(contentResolver, uri)
            when (Formats.kind(text)) {
                "poa" -> ui.showPoa(Formats.parsePoa(text), p) { r.reload(); showTab(tab) }
                "poi" -> {
                    val sh = Formats.parsePoi(text)
                    dest = 0
                    setId(Shapes.save(this, sh.first, sh.second))
                    ui.toast("Фигура «" + sh.first + "» добавлена")
                    showTab(tab)
                }
                else -> throw Formats.Invalid("неизвестный формат файла")
            }
        } catch (e: Formats.Invalid) {
            AlertDialog.Builder(this).setTitle("Файл отклонён").setMessage(e.message).setPositiveButton("ОК", null).show()
        }
    }

    override fun onActivityResult(rc: Int, res: Int, d: Intent?) {
        super.onActivityResult(rc, res, d)
        if (rc == 5) { showTab(tab); return }
        if (res != RESULT_OK) return
        val uri = d?.data ?: return
        when (rc) {
            1 -> {
                val i = Intent(this, EditorActivity::class.java)
                i.data = uri
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                i.putExtra("dest", dest)
                startActivityForResult(i, 5)
            }
            2 -> importFile(uri)
            9 -> handleImagePick(uri)
            10 -> handleAsciiPick(uri)
            8 -> ModelImport(this, ui, p) { showTab(tab) }.fromUri(uri)
            3 -> {
                val data = pendingBytes
                if (data == null) ui.toast("Нечего сохранять")
                else try {
                    contentResolver.openOutputStream(uri)?.use { it.write(data) }
                    pendingBytes = null
                    ui.toast("Файл сохранён")
                } catch (e: Exception) { CrashLog.add(this, "Сохранение файла", e); ui.toast("Не удалось сохранить файл") }
            }
        }
    }
}
