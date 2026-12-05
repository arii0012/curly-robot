package com.codewall
import android.annotation.TargetApi
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import kotlin.math.min

/**
 * ASCII-режим («обои собраны из символов»): сцена рисуется в маленькую картинку, затем каждая ячейка
 * превращается в цветной символ по яркости. На Android 13+ это один проход шейдера на видеокарте,
 * на более старых системах работает упрощённая версия на Canvas.
 */
class AsciiFx(private val ctx: Context, private val prefs: Prefs) {
    companion object {
        val RAMPS = listOf(
            " .:-=+*#%@",
            " .'`^\",:;Il!i><~+_-?][}{1)(|/tfjrxnuvczXYUJCLQ0OZmwqpdbkhao*#MW&8%B@$",
            " 01",
            " ░▒▓█",
            " .,;:{}[]()<>/\\=+*#@",
            " ⠁⠃⠇⠧⠷⠿⡿⣿",
            " ｰｲｼﾄﾅﾍﾑﾒﾕﾖｾｻﾓﾜﾘﾝ",
            " .,:;ьъиэюжшщыфЖШЩЭЮФ@",
            " ·∘○◎◉●",
            " 1747259360B8",
            " ·+±×÷=≠≈∑∫∞#",
            " ╴╶┈┉┅╪╬▒▓█",
            " ·:+*✦★",
            " ▁▂▃▄▅▆▇█",
            " .'`,:;~="
        )
        val RAMP_NAMES = listOf("Классика", "Подробно", "Двоичный", "Блоки", "Код", "Брайль", "Катакана", "Кириллица", "Круги",
            "Цифры", "Математика", "Линии", "Звёзды", "Столбики", "Лёгкие")
        val MODES = listOf("С картинки", "Терминал", "Акцент", "Радуга")

        private const val AGSL = """
uniform shader src;
uniform shader atlas;
uniform float2 iRes;
uniform float2 cell;
uniform float2 srcSize;
uniform float2 atlasSize;
uniform float nGlyph;
uniform float iTime;
uniform float iMode;
uniform float3 iTint;
uniform float iScan;
uniform float iBg;

half4 main(float2 fc) {
    float2 g = floor(fc / cell);
    float2 center = (g + 0.5) * cell;
    float2 uv = center / iRes;
    float3 s = src.eval(uv * srcSize).rgb;
    float lum = dot(s, float3(0.299, 0.587, 0.114));
    float wave = iScan * pow(max(0.0, sin(uv.y * 5.0 - iTime * 1.3)), 10.0) * 0.45;
    float l2 = clamp(lum * 1.1 + wave, 0.0, 0.999);
    float gi = floor(l2 * nGlyph);
    float2 lp = (fc - g * cell) / cell;
    float a = atlas.eval(float2((gi + lp.x) / nGlyph * atlasSize.x, lp.y * atlasSize.y)).a;
    float3 col;
    if (iMode < 0.5) {
        col = s * 1.25 + wave;
    } else if (iMode < 1.5) {
        col = float3(0.25, 1.0, 0.45) * (0.35 + lum * 0.9);
    } else if (iMode < 2.5) {
        col = iTint * (0.35 + lum * 0.9);
    } else {
        float hh = fract(uv.x * 0.6 + uv.y * 0.4 + iTime * 0.08);
        col = clamp(abs(fract(float3(hh, hh + 0.6667, hh + 0.3333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0) * (0.4 + lum);
    }
    float3 outc = mix(s * iBg, col, a);
    return half4(float4(outc, 1.0));
}
"""
    }

    private var off: Bitmap? = null
    private var offCanvas: Canvas? = null
    private var atlasBmp: Bitmap? = null
    private var atlasKey = ""
    private var atlasSh: BitmapShader? = null
    private var ramp = RAMPS[0]
    private var rampCh: Array<String> = arrayOf(" ")
    private var shader: RuntimeShader? = null
    private var shaderFailed = false
    private val paint = Paint()
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hsv = FloatArray(3)
    private var px = IntArray(0)
    private var cols = 90
    private var rows = 100
    private var cw = 0f
    private var chh = 0f

    fun active(sceneIsAscii: Boolean): Boolean = prefs.asciiOn || sceneIsAscii

    /** Ширина ячейки символа в пикселях экрана (для привязки картинки к сетке). */
    fun cellSize(w: Float): Float {
        val modern = Build.VERSION.SDK_INT >= 33 && !shaderFailed
        return w / (if (modern) prefs.asciiCols else min(prefs.asciiCols, 44)).coerceIn(30, 160)
    }

    /** Готовит маленькую картинку и возвращает холст, в который нужно нарисовать сцену в координатах экрана w×h. */
    fun begin(w: Float, h: Float): Canvas {
        val modern = Build.VERSION.SDK_INT >= 33 && !shaderFailed
        cols = (if (modern) prefs.asciiCols else min(prefs.asciiCols, 44)).coerceIn(30, 160)
        cw = w / cols
        chh = cw * 1.75f
        rows = maxOf(8, (h / chh).toInt() + 1)
        val over = when (prefs.asciiQuality) { 0 -> 1; 2 -> 3; else -> 2 }
        val ow = cols * over; val oh = rows * over
        var b = off
        if (b == null || b.width != ow || b.height != oh) {
            b?.recycle()
            b = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            off = b; offCanvas = Canvas(b); px = IntArray(ow * oh)
        }
        b.eraseColor(Color.BLACK)
        val oc = offCanvas!!
        oc.setMatrix(null)
        oc.scale(ow / w, oh / h)
        return oc
    }

    private fun atlas(): Bitmap {
        val r = RAMPS[prefs.asciiRamp.coerceIn(0, RAMPS.size - 1)]
        var a = atlasBmp
        if (a == null || atlasKey != r) {
            a?.recycle()
            val gw = 24; val gh = 42
            val bmp = Bitmap.createBitmap(gw * r.length, gh, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.WHITE; p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); p.textSize = 36f; p.textAlign = Paint.Align.CENTER
            val fm = p.fontMetrics
            val base = gh / 2f - (fm.ascent + fm.descent) / 2f
            for (i in r.indices) cv.drawText(r.substring(i, i + 1), gw * i + gw / 2f, base, p)
            atlasBmp = bmp; atlasKey = r; ramp = r
            rampCh = Array(r.length) { r.substring(it, it + 1) }
            atlasSh = null
            a = bmp
        }
        return a
    }

    /** Выводит ASCII-картинку на экран. */
    fun finish(c: Canvas, w: Float, h: Float, t: Float) {
        val b = off ?: return
        if (Build.VERSION.SDK_INT >= 33 && !shaderFailed) {
            try { drawShader(c, w, h, t, b); return }
            catch (e: Throwable) { shaderFailed = true; CrashLog.add(ctx, "ASCII-шейдер (включён запасной режим)", e) }
        }
        drawFallback(c, w, h, t, b)
    }

    @TargetApi(33)
    private fun drawShader(c: Canvas, w: Float, h: Float, t: Float, b: Bitmap) {
        var sh = shader
        if (sh == null) { sh = RuntimeShader(AGSL); shader = sh }
        val at = atlas()
        var ash = atlasSh
        if (ash == null) {
            ash = BitmapShader(at, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            ash.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            atlasSh = ash
        }
        val ssh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        ssh.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        sh.setInputShader("src", ssh)
        sh.setInputShader("atlas", ash)
        sh.setFloatUniform("iRes", w, h)
        sh.setFloatUniform("cell", cw, chh)
        sh.setFloatUniform("srcSize", b.width.toFloat(), b.height.toFloat())
        sh.setFloatUniform("atlasSize", at.width.toFloat(), at.height.toFloat())
        sh.setFloatUniform("nGlyph", ramp.length.toFloat())
        sh.setFloatUniform("iTime", t)
        sh.setFloatUniform("iMode", prefs.asciiMode.toFloat())
        val ac = prefs.colorInt
        sh.setFloatUniform("iTint", Color.red(ac) / 255f, Color.green(ac) / 255f, Color.blue(ac) / 255f)
        sh.setFloatUniform("iScan", prefs.asciiScan)
        sh.setFloatUniform("iBg", prefs.asciiBg)
        paint.shader = sh
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    /** Запасной вариант для Android ниже 13: символы рисуются по одному, ячеек меньше. */
    private fun drawFallback(c: Canvas, w: Float, h: Float, t: Float, b: Bitmap) {
        atlas()
        val ow = b.width; val oh = b.height
        b.getPixels(px, 0, ow, 0, 0, ow, oh)
        c.drawColor(Color.BLACK)
        tp.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        tp.textSize = chh * 0.95f
        tp.textAlign = Paint.Align.CENTER
        val mode = prefs.asciiMode
        val ac = prefs.colorInt
        for (gy in 0 until rows) {
            val sy = min(oh - 1, ((gy + 0.5f) * chh / h * oh).toInt())
            for (gx in 0 until cols) {
                val sx = min(ow - 1, ((gx + 0.5f) * cw / w * ow).toInt())
                val p0 = px[sy * ow + sx]
                val r = (p0 shr 16) and 255; val g = (p0 shr 8) and 255; val bl = p0 and 255
                val lum = (r * 299 + g * 587 + bl * 114) / 255000f
                val gi = (lum * 1.1f * ramp.length).toInt().coerceIn(0, ramp.length - 1)
                if (gi == 0) continue
                tp.color = when (mode) {
                    0 -> Color.rgb(min(255, r * 5 / 4), min(255, g * 5 / 4), min(255, bl * 5 / 4))
                    1 -> Color.rgb((60 * (0.35f + lum)).toInt().coerceIn(0, 255), (255 * (0.35f + lum * 0.65f)).toInt().coerceIn(0, 255), (115 * (0.35f + lum)).toInt().coerceIn(0, 255))
                    2 -> Color.rgb((Color.red(ac) * (0.35f + lum * 0.65f)).toInt(), (Color.green(ac) * (0.35f + lum * 0.65f)).toInt(), (Color.blue(ac) * (0.35f + lum * 0.65f)).toInt())
                    else -> { hsv[0] = ((gx * 3f + gy * 2f + t * 30f) % 360f); hsv[1] = 0.8f; hsv[2] = 0.4f + lum * 0.6f; Color.HSVToColor(hsv) }
                }
                c.drawText(rampCh[gi], (gx + 0.5f) * cw, (gy + 0.82f) * chh, tp)
            }
        }
    }
}
