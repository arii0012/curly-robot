package com.codewall
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** Короткое обучение: страницы со шагами. Открывается при первом запуске и из значка «?». */
object Tutorial {
    class Page(val glyph: String, val title: String, val text: String)

    val PAGES = listOf(
        Page("✦", "Добро пожаловать в PoiPaper",
            "Живые обои, которые рисуются кодом. Обои состоят из сцены (что рисуется), цвета и виджетов. Любое изменение сразу видно в предпросмотре сверху. Это обучение займёт минуту."),
        Page("≡", "Боковая панель",
            "Справа тонкая стеклянная капсула с иконками. Нажми «≡», и она раскроется с подписями: Главная, Холст, Стиль и шейдеры, Парные обои, Виджеты, Экран, Темы, Профиль. Сторону, матовость стекла и размер значков можно поменять в «Темы» → «Интерфейс»."),
        Page("①", "Установи обои",
            "Главная → большая кнопка «Запустить обои». Откроется системное окно: нажми «Установить» и выбери, куда поставить (экран блокировки, рабочий стол или оба). Дальше все правки видны сразу, ставить заново не нужно."),
        Page("②", "Выбери сцену",
            "Вкладка «Обои» → «Сцена»: код-фигура, чёрная дыра, планета, галактика, матрица, сердце из слов, подарок, 3D-модель. Ниже выбирается форма: фигуры — это карточки, нажми и она перевернётся и применится. «Конструктор» собирает свою фигуру ползунками."),
        Page("③", "3D-модели",
            "Сцена «3D-модель»: десятки встроенных моделей, загрузка .obj, .stl, .glb по ссылке или из файла, а ещё «Из фигуры»: любая фигура выдавливается в 3D. Крути пальцем, наклоняй телефон. Стили: объём, каркас, пиксели, точки и другие."),
        Page("④", "Виджеты и картинки",
            "Вкладка «Виджеты» → «+»: часы, дата, батарея, счётчик, текст-арт с изгибом, картинка с маской по любой фигуре и 9 эффектов. Подвинуть всё пальцем можно в «⤢ Разметке» на главной."),
        Page("⑤", "Неоновая кисть",
            "Обои → «Стиль» → «Неоновая кисть»: рисуй пальцем прямо поверх обоев. Линии светятся, по ним бегут импульсы. Есть отмена, цвета и толщина."),
        Page("◈", "ASCII-обои",
            "Как в роликах «обои из ASCII»: картинка собирается из цветных символов. Сцена «ASCII-фото» берёт твоё фото из галереи, анимация «Отъезд» отдаляет камеру. Режим «ASCII-фильтр» (вкладка «Стиль») превращает в символы любую сцену, даже 3D-модель."),
        Page("⑥", "Парные обои",
            "Обои → «Пара»: одна картинка на экране блокировки, другая на рабочем столе. При разблокировке — плавный переход (4 вида). Есть готовые пары. Виджеты можно показывать только на нужном экране."),
        Page("⑦", "Темы и сборки",
            "«Темы»: готовые наборы и внешний вид самого приложения. «Мои сборки»: сохрани текущие обои и включи автосмену. «Поделиться» создаёт файл .poa, его можно отправить другу."),
        Page("⑧", "Экономия и помощь",
            "Обои → «Экран»: частота кадров, замирание, эко-режим. Значок «?» в разделах объясняет, что внутри. Кнопка «Удиви меня» собирает случайную красивую комбинацию. Если что-то сломалось: Профиль → Журнал ошибок.")
    )

    fun show(host: FrameLayout, ui: Ui, p: Prefs, onClose: () -> Unit) {
        val scrim = FrameLayout(host.context)
        scrim.setBackgroundColor(0xCC000000.toInt())
        scrim.isClickable = true
        val card = LinearLayout(host.context)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.background = ui.bg(ui.PANEL, ui.G, 28)
        card.setPadding(ui.dp(22), ui.dp(26), ui.dp(22), ui.dp(18))
        val glyph = TextView(host.context)
        glyph.textSize = 46f; glyph.setTextColor(ui.G); glyph.gravity = Gravity.CENTER
        val title = TextView(host.context)
        title.textSize = 20f; title.setTextColor(ui.TXT); title.typeface = Typeface.DEFAULT_BOLD; title.gravity = Gravity.CENTER
        title.setPadding(0, ui.dp(8), 0, ui.dp(10))
        val text = TextView(host.context)
        text.textSize = 15f; text.setTextColor(ui.DIM); text.gravity = Gravity.CENTER
        text.setLineSpacing(0f, 1.15f)
        val dots = LinearLayout(host.context)
        dots.gravity = Gravity.CENTER
        dots.setPadding(0, ui.dp(16), 0, ui.dp(10))
        val body = LinearLayout(host.context)
        body.orientation = LinearLayout.VERTICAL
        body.gravity = Gravity.CENTER_HORIZONTAL
        body.addView(glyph); body.addView(title); body.addView(text)
        card.addView(body, LinearLayout.LayoutParams(-1, ui.dp(250)))
        card.addView(dots)
        val btns = LinearLayout(host.context)
        card.addView(btns, LinearLayout.LayoutParams(-1, -2))
        scrim.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).apply { marginStart = ui.dp(20); marginEnd = ui.dp(20) })
        host.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration(200).start()

        var idx = 0
        fun close() {
            p.tutSeen = true
            scrim.animate().alpha(0f).setDuration(180).withEndAction { host.removeView(scrim); onClose() }.start()
        }
        fun render(dir: Int) {
            val pg = PAGES[idx]
            body.animate().alpha(0f).translationX(-dir * ui.dp(30).toFloat()).setDuration(110).withEndAction {
                glyph.text = pg.glyph; title.text = pg.title; text.text = pg.text
                body.translationX = dir * ui.dp(30).toFloat()
                body.animate().alpha(1f).translationX(0f).setDuration(160).start()
            }.start()
            dots.removeAllViews()
            for (i in PAGES.indices) {
                val d = View(host.context)
                d.background = ui.bg(if (i == idx) ui.G else ui.LINE, if (i == idx) ui.G else ui.LINE, 8)
                dots.addView(d, LinearLayout.LayoutParams(ui.dp(if (i == idx) 18 else 7), ui.dp(7)).apply { marginEnd = ui.dp(5) })
            }
            btns.removeAllViews()
            if (idx == 0) ui.small(btns, "ПРОПУСТИТЬ") { close() } else ui.small(btns, "← НАЗАД") { idx--; render(-1) }
            btns.addView(View(host.context), LinearLayout.LayoutParams(0, 1, 1f))
            if (idx == PAGES.size - 1) ui.small(btns, "НАЧАТЬ ✦") { close() } else ui.small(btns, "ДАЛЕЕ →") { idx++; render(1) }
        }
        glyph.text = PAGES[0].glyph; title.text = PAGES[0].title; text.text = PAGES[0].text
        render(1)
    }

    /** Шаги чек-листа «Первые шаги»: название и выполнен ли шаг. */
    fun steps(p: Prefs, installed: Boolean, widgets: Int): List<Pair<String, Boolean>> = listOf(
        "Установить обои (кнопка «Применить»)" to installed,
        "Выбрать сцену во вкладке «Обои»" to ((p.tutSteps and 2) != 0),
        "Добавить виджет во вкладке «Виджеты»" to (widgets > 0),
        "Нарисовать что-то неоновой кистью" to (p.brushJson.length > 4)
    )
}
