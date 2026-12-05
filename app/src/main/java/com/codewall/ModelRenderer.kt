package com.codewall
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Рендер 3D-модели на Canvas без OpenGL: проекция вершин, отсечение невидимых граней, сортировка по глубине,
 * освещение по сглаженным нормалям.
 * Стили: 0 объём, 1 каркас, 2 голограмма, 3 X-Ray, 4 стекло, 5 глина, 6 пиксели, 7 точки.
 * Все буферы создаются при сборке модели, в кадре новых больших объектов нет.
 */
class ModelRenderer(private val ctx: Context, private val prefs: Prefs) {
    private var prep: Prepared? = null
    private var yaw = 0.6f
    private var pitch = 0.3f
    private var tumble = 0f
    private var vYaw = 0f
    private var vPitch = 0f
    private var tiltX = 0f
    private var tiltY = 0f
    private var tgtX = 0f
    private var tgtY = 0f
    private var lastT = -1f
    private var rx = FloatArray(0)
    private var ry = FloatArray(0)
    private var pz = FloatArray(0)
    private var px = FloatArray(0)
    private var py = FloatArray(0)
    private var rnx = FloatArray(0)
    private var rny = FloatArray(0)
    private var rnz = FloatArray(0)
    private var keys = LongArray(0)
    private var edgeBuf = FloatArray(0)
    private var dotN = FloatArray(0)
    private var dotM = FloatArray(0)
    private var dotF = FloatArray(0)
    private val scanBuf = FloatArray(160)
    private val path = Path()
    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edgeP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val glowP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pixPaint = Paint()
    private val hsvT = FloatArray(3)
    private var glowSh: RadialGradient? = null
    private var glowKey = 0
    private var pixBmp: Bitmap? = null
    private var pixCanvas: Canvas? = null
    private var pixPx = IntArray(0)
    private val NB = 12
    private var eBucket = IntArray(0)
    private var vBucket = IntArray(0)
    private val bCnt = IntArray(12)
    private val bOff = IntArray(12)

    private fun rbColor(v: Float, t: Float): Int {
        hsvT[0] = (((v * 360f * prefs.modelRbScale + t * 30f * prefs.modelRbSpeed) % 360f) + 360f) % 360f
        hsvT[1] = prefs.modelRbSat; hsvT[2] = prefs.modelRbBright
        return Color.HSVToColor(hsvT)
    }

    /** Положение 0..1 для радуги: 1 высота, 2 вокруг по экрану, 3 глубина, 4 вокруг оси. */
    private fun rbV(mode: Int, x: Float, y: Float, z: Float): Float = when (mode) {
        1 -> (y + 1f) / 2f
        2 -> atan2(y, x) / 6.2832f + 0.5f
        3 -> (z + 1f) / 2f
        else -> atan2(x, z) / 6.2832f + 0.5f
    }.coerceIn(0f, 0.999f)

    /** Собирает модель под текущее качество: упрощает до бюджета треугольников и готовит нормали и рёбра. */
    fun build() {
        val full = ModelStore.resolve(ctx, prefs.modelId) ?: Mesh.builtin(0)
        val q = when (prefs.quality) { 0 -> 0.5f; 2 -> 1.6f; else -> 1f }
        val budget = (2500f * q * PerformanceGuard.scale).toInt().coerceAtLeast(300)
        var m = if (full.open) full else full.axisFixed(prefs.modelAxis)
        if (!m.open && m.triCount > budget) m = m.decimated(budget)
        val p = m.prepare()
        prep = p
        val vc = m.vertCount; val tc = m.triCount
        if (rx.size != vc) {
            rx = FloatArray(vc); ry = FloatArray(vc); pz = FloatArray(vc); px = FloatArray(vc); py = FloatArray(vc)
            dotN = FloatArray(vc * 2); dotM = FloatArray(vc * 2); dotF = FloatArray(vc * 2)
            vBucket = IntArray(vc)
        }
        if (rnx.size != tc) { rnx = FloatArray(tc); rny = FloatArray(tc); rnz = FloatArray(tc); keys = LongArray(tc) }
        edgeBuf = FloatArray(p.edges.size * 2)
        eBucket = IntArray(p.edges.size / 2)
    }

    /** Движение пальца по экрану: dx, dy в пикселях. Даёт поворот с инерцией. */
    fun swipe(dx: Float, dy: Float) {
        yaw += dx * 0.012f
        pitch = (pitch + dy * 0.012f).coerceIn(-1.3f, 1.3f)
        vYaw = dx * 0.4f
        vPitch = dy * 0.4f
    }

    /** Наклон телефона, -1..1 по каждой оси. */
    fun setTilt(x: Float, y: Float) { tgtX = x; tgtY = y }

    private fun mixc(a: Int, b: Int, k: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
        return Color.rgb(r, g, bl)
    }

    fun draw(c: Canvas, w: Float, h: Float, t: Float, cyFrac: Float) {
        val pr = prep ?: return
        val style = prefs.modelStyle.coerceIn(0, 7)
        val dt = if (lastT < 0f) 0f else (t - lastT).coerceIn(0f, 0.1f)
        lastT = t
        yaw += (prefs.modelSpin * 0.8f + vYaw) * dt
        vYaw *= max(0f, 1f - 3f * dt)
        pitch = (pitch + vPitch * dt).coerceIn(-1.3f, 1.3f)
        vPitch *= max(0f, 1f - 3f * dt)
        tumble += prefs.modelTumble * 1.1f * dt
        val kk = min(1f, dt * 8f)
        tiltX += (tgtX - tiltX) * kk
        tiltY += (tgtY - tiltY) * kk
        if (style == 6) drawPixels(c, w, h, t, cyFrac, pr) else render(c, w, h, t, cyFrac, pr, style)
    }

    /** Пиксельный стиль: модель рисуется в крошечную картинку, цвета огрубляются, затем картинка растягивается без сглаживания. */
    private fun drawPixels(c: Canvas, w: Float, h: Float, t: Float, cyFrac: Float, pr: Prepared) {
        val pw = 72
        val ph = max(8, (72f * h / w).toInt())
        var b = pixBmp
        if (b == null || b.width != pw || b.height != ph) {
            b?.recycle()
            b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            pixBmp = b; pixCanvas = Canvas(b); pixPx = IntArray(pw * ph)
        }
        b.eraseColor(0)
        render(pixCanvas!!, pw.toFloat(), ph.toFloat(), t, cyFrac, pr, 0)
        b.getPixels(pixPx, 0, pw, 0, 0, pw, ph)
        for (i in pixPx.indices) {
            val p0 = pixPx[i]
            if ((p0 ushr 24) < 110) pixPx[i] = 0
            else pixPx[i] = Color.rgb(((p0 shr 16) and 255) / 51 * 51, ((p0 shr 8) and 255) / 51 * 51, (p0 and 255) / 51 * 51)
        }
        b.setPixels(pixPx, 0, pw, 0, 0, pw, ph)
        rect.set(0f, 0f, w, h)
        c.drawBitmap(b, null, rect, pixPaint)
    }

    private fun drawDots(c: Canvas, vc: Int, s: Float, base: Int, t: Float) {
        val cm = prefs.modelColor
        if (cm != 0) {
            java.util.Arrays.fill(bCnt, 0)
            for (i in 0 until vc) {
                val bk = (rbV(cm, rx[i], ry[i], pz[i]) * NB).toInt().coerceIn(0, NB - 1)
                vBucket[i] = bk; bCnt[bk]++
            }
            var o = 0
            for (k in 0 until NB) { bOff[k] = o; o += bCnt[k] }
            java.util.Arrays.fill(bCnt, 0)
            for (i in 0 until vc) {
                val bk = vBucket[i]; val pos = (bOff[bk] + bCnt[bk]++) * 2
                dotM[pos] = px[i]; dotM[pos + 1] = py[i]
            }
            edgeP.strokeWidth = s * 0.02f
            for (k in 0 until NB) {
                if (bCnt[k] == 0) continue
                edgeP.color = withAlpha(rbColor((k + 0.5f) / NB, t), 235)
                c.drawPoints(dotM, bOff[k] * 2, bCnt[k] * 2, edgeP)
            }
            return
        }
        var nn = 0; var nm = 0; var nf = 0
        for (i in 0 until vc) {
            val z = pz[i]
            if (z > 0.3f) { dotN[nn++] = px[i]; dotN[nn++] = py[i] }
            else if (z < -0.3f) { dotF[nf++] = px[i]; dotF[nf++] = py[i] }
            else { dotM[nm++] = px[i]; dotM[nm++] = py[i] }
        }
        edgeP.color = (base and 0x00FFFFFF) or 0x5A000000; edgeP.strokeWidth = s * 0.012f; c.drawPoints(dotF, 0, nf, edgeP)
        edgeP.color = (base and 0x00FFFFFF) or 0xAA000000.toInt(); edgeP.strokeWidth = s * 0.018f; c.drawPoints(dotM, 0, nm, edgeP)
        edgeP.color = (mixc(base, Color.WHITE, 0.55f) and 0x00FFFFFF) or 0xFF000000.toInt(); edgeP.strokeWidth = s * 0.026f; c.drawPoints(dotN, 0, nn, edgeP)
    }

    private fun render(c: Canvas, w: Float, h: Float, t: Float, cyFrac: Float, pr: Prepared, style: Int) {
        val m = pr.mesh
        val yw = yaw + tiltX * 0.8f
        val cyw = cos(yw); val syw = sin(yw)
        val pt = pitch + tumble + tiltY * 0.6f
        val cp = cos(pt); val sp = sin(pt)
        val cx = w / 2f; val cy = h * cyFrac
        val s = min(w, h * 0.95f) * 0.30f * prefs.modelScale
        val cam = 3.6f
        val vc = m.vertCount; val tc = m.triCount
        val v = m.v
        for (i in 0 until vc) {
            val x = v[3 * i]; val y = v[3 * i + 1]; val z = v[3 * i + 2]
            val x1 = x * cyw + z * syw
            val z1 = -x * syw + z * cyw
            val y2 = y * cp - z1 * sp
            val z2 = y * sp + z1 * cp
            val f = cam / (cam - z2)
            rx[i] = x1; ry[i] = y2; pz[i] = z2
            px[i] = cx + x1 * s * f; py[i] = cy - y2 * s * f
        }
        val la = prefs.modelLight + tiltX * 0.9f
        var lx = cos(la) * 0.55f; var ly = 0.65f; var lz = sin(la) * 0.4f + 0.75f
        val ll = sqrt(lx * lx + ly * ly + lz * lz)
        lx /= ll; ly /= ll; lz /= ll
        var hx = lx; var hy = ly; var hz = lz + 1f
        val hl = sqrt(hx * hx + hy * hy + hz * hz)
        hx /= hl; hy /= hl; hz /= hl
        val base = prefs.colorInt
        val br = Color.red(base).toFloat(); val bg = Color.green(base).toFloat(); val bb = Color.blue(base).toFloat()
        val shine = prefs.modelShine
        val cm = prefs.modelColor
        val opaque = style == 0 || style == 5
        val noTris = style == 1 || style == 7
        val tn = pr.tn
        val tri = m.t

        var nk = 0
        if (!noTris) {
            for (ti in 0 until tc) {
                val a = tri[3 * ti]; val b = tri[3 * ti + 1]; val cc = tri[3 * ti + 2]
                val nx0 = tn[3 * ti]; val ny0 = tn[3 * ti + 1]; val nz0 = tn[3 * ti + 2]
                val nx1 = nx0 * cyw + nz0 * syw
                val nz1 = -nx0 * syw + nz0 * cyw
                val ny2 = ny0 * cp - nz1 * sp
                val nz2 = ny0 * sp + nz1 * cp
                rnx[ti] = nx1; rny[ti] = ny2; rnz[ti] = nz2
                val gx = (rx[a] + rx[b] + rx[cc]) / 3f
                val gy = (ry[a] + ry[b] + ry[cc]) / 3f
                val gz = (pz[a] + pz[b] + pz[cc]) / 3f
                if (opaque && !m.open && nx1 * (-gx) + ny2 * (-gy) + nz2 * (cam - gz) <= 0f) continue
                keys[nk++] = (((gz + 4f) * 100000f).toLong().coerceAtLeast(0L) shl 24) or ti.toLong()
            }
            java.util.Arrays.sort(keys, 0, nk)
        }

        if (opaque) {
            val sy0 = cy + s * 1.25f
            glowP.shader = null
            glowP.style = Paint.Style.FILL
            for (i in 0..2) {
                glowP.color = withAlpha(if (prefs.colShadow != 0) prefs.colShadow else Color.BLACK, 34)
                rect.set(cx - s * (0.95f - 0.17f * i), sy0 - s * (0.22f - 0.06f * i), cx + s * (0.95f - 0.17f * i), sy0 + s * (0.22f - 0.06f * i))
                c.drawOval(rect, glowP)
            }
        } else {
            val gcol = if (prefs.colGlow != 0) prefs.colGlow else base
            val key = (((cx.toInt() * 31 + cy.toInt()) * 31 + s.toInt()) * 31 + base) * 31 + gcol
            if (glowSh == null || key != glowKey) {
                glowSh = RadialGradient(cx, cy, s * 1.7f, (gcol and 0x00FFFFFF) or 0x44000000, gcol and 0x00FFFFFF, Shader.TileMode.CLAMP)
                glowKey = key
            }
            glowP.style = Paint.Style.FILL
            glowP.shader = glowSh
            c.drawCircle(cx, cy, s * 1.7f, glowP)
            glowP.shader = null
        }

        if (!noTris) {
            paint.style = if (opaque) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
            paint.strokeWidth = max(1f, s * 0.006f)
            for (q in 0 until nk) {
                val ti = (keys[q] and 0xFFFFFFL).toInt()
                val a = tri[3 * ti]; val b = tri[3 * ti + 1]; val cc = tri[3 * ti + 2]
                val nx = rnx[ti]; val ny = rny[ti]; val nz = rnz[ti]
                val d = max(0f, nx * lx + ny * ly + nz * lz)
                val nh = max(0f, nx * hx + ny * hy + nz * hz)
                var s16 = nh * nh
                s16 *= s16; s16 *= s16; s16 *= s16
                val fr = 1f - min(1f, abs(nz))
                val fr2 = fr * fr
                var tr = br; var tg = bg; var tb = bb
                val tcol = m.triCol
                if (tcol != null) { val pc = tcol[ti]; tr = ((pc shr 16) and 255).toFloat(); tg = ((pc shr 8) and 255).toFloat(); tb = (pc and 255).toFloat() }
                if (cm != 0) {
                    val gxx = (rx[a] + rx[b] + rx[cc]) / 3f; val gyy = (ry[a] + ry[b] + ry[cc]) / 3f; val gzz = (pz[a] + pz[b] + pz[cc]) / 3f
                    val vv = when (cm) { 1 -> (gyy + 1f) / 2f; 2 -> atan2(ny, nx) / 6.2832f + 0.5f; 3 -> (gzz + 1f) / 2f; else -> atan2(gxx, gzz) / 6.2832f + 0.5f }
                    val hc = rbColor(vv.coerceIn(0f, 0.999f), t)
                    tr = Color.red(hc).toFloat(); tg = Color.green(hc).toFloat(); tb = Color.blue(hc).toFloat()
                }
                val r: Float; val g: Float; val b2: Float; val al: Int
                when (style) {
                    0 -> {
                        val dif = 0.22f + 0.85f * d
                        val spec = s16 * shine * 0.7f * 255f
                        val rim = fr2 * fr * 0.35f
                        r = tr * dif + spec + 120f * rim; g = tg * dif + spec + 130f * rim; b2 = tb * dif + spec + 160f * rim; al = 255
                    }
                    5 -> {
                        val dif = 0.35f + 0.65f * d
                        r = (tr * 0.45f + 88f) * dif + 30f * fr2; g = (tg * 0.45f + 88f) * dif + 30f * fr2; b2 = (tb * 0.45f + 88f) * dif + 30f * fr2; al = 255
                    }
                    4 -> {
                        val k = 0.35f + 0.5f * s16
                        r = tr + (255f - tr) * k; g = tg + (255f - tg) * k; b2 = tb + (255f - tb) * k
                        al = (40f + 140f * fr2 + 60f * s16).toInt()
                    }
                    2 -> {
                        val gz = (pz[a] + pz[b] + pz[cc]) / 3f
                        r = tr + (255f - tr) * 0.2f; g = tg + (255f - tg) * 0.2f; b2 = tb + (255f - tb) * 0.2f
                        al = ((0.10f + 0.14f * (0.5f + 0.5f * sin(t * 6f + gz * 8f)) + 0.25f * fr2) * 255f).toInt()
                    }
                    else -> {
                        r = 255f + (tr - 255f) * 0.4f; g = 255f + (tg - 255f) * 0.4f; b2 = 255f + (tb - 255f) * 0.4f
                        al = ((0.04f + 0.45f * fr2) * 255f).toInt()
                    }
                }
                paint.color = Color.argb(al.coerceIn(0, 255), r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b2.toInt().coerceIn(0, 255))
                path.reset()
                path.moveTo(px[a], py[a]); path.lineTo(px[b], py[b]); path.lineTo(px[cc], py[cc]); path.close()
                c.drawPath(path, paint)
            }
        }

        if (style in 1..4) {
            val e = pr.edges
            val ecount = e.size / 2
            edgeP.strokeWidth = max(1f, s * (if (style == 1) 0.008f else 0.005f))
            val flicker = if (style == 2 && sin(t * 47f) * sin(t * 13f) > 0.97f) 0.5f else 1f
            val ea = when (style) { 1 -> 230; 2 -> 200; 3 -> 110; else -> 90 }
            if (cm != 0) {
                java.util.Arrays.fill(bCnt, 0)
                for (q in 0 until ecount) {
                    val a = e[2 * q]; val b = e[2 * q + 1]
                    val bk = (rbV(cm, (rx[a] + rx[b]) / 2f, (ry[a] + ry[b]) / 2f, (pz[a] + pz[b]) / 2f) * NB).toInt().coerceIn(0, NB - 1)
                    eBucket[q] = bk; bCnt[bk]++
                }
                var o = 0
                for (k in 0 until NB) { bOff[k] = o; o += bCnt[k] }
                java.util.Arrays.fill(bCnt, 0)
                for (q in 0 until ecount) {
                    val a = e[2 * q]; val b = e[2 * q + 1]
                    val bk = eBucket[q]; val pos = (bOff[bk] + bCnt[bk]++) * 4
                    edgeBuf[pos] = px[a]; edgeBuf[pos + 1] = py[a]; edgeBuf[pos + 2] = px[b]; edgeBuf[pos + 3] = py[b]
                }
                for (k in 0 until NB) {
                    if (bCnt[k] == 0) continue
                    edgeP.color = withAlpha(rbColor((k + 0.5f) / NB, t), (ea * flicker).toInt())
                    c.drawLines(edgeBuf, bOff[k] * 4, bCnt[k] * 4, edgeP)
                }
            } else {
                var ne = 0
                var i = 0
                while (i < e.size) {
                    val a = e[i]; val b = e[i + 1]
                    edgeBuf[4 * ne] = px[a]; edgeBuf[4 * ne + 1] = py[a]; edgeBuf[4 * ne + 2] = px[b]; edgeBuf[4 * ne + 3] = py[b]
                    ne++; i += 2
                }
                val ec = when (style) { 1 -> base; 2 -> mixc(base, Color.WHITE, 0.3f); 3 -> mixc(base, Color.WHITE, 0.5f); else -> Color.WHITE }
                edgeP.color = (ec and 0x00FFFFFF) or ((ea * flicker).toInt() shl 24)
                c.drawLines(edgeBuf, 0, ne * 4, edgeP)
            }
        }

        if (style == 7) drawDots(c, vc, s, base, t)

        if (style == 2) {
            var n = 0
            var yy = cy - s * 1.3f
            while (yy < cy + s * 1.3f && n + 4 <= scanBuf.size) {
                scanBuf[n] = cx - s * 1.1f; scanBuf[n + 1] = yy; scanBuf[n + 2] = cx + s * 1.1f; scanBuf[n + 3] = yy
                n += 4; yy += s * 0.07f
            }
            edgeP.strokeWidth = 1f
            edgeP.color = (base and 0x00FFFFFF) or 0x30000000
            c.drawLines(scanBuf, 0, n, edgeP)
            edgeP.strokeWidth = max(1.5f, s * 0.01f)
            edgeP.color = (base and 0x00FFFFFF) or 0xA0000000.toInt()
            rect.set(cx - s * 1.0f, cy + s * 1.15f, cx + s * 1.0f, cy + s * 1.45f)
            c.drawOval(rect, edgeP)
        }
    }
}
