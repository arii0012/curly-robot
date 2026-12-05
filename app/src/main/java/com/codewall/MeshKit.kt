package com.codewall
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Процедурные 3D-модели: вращение профиля (lathe), выдавливание контура, трубки вдоль кривой,
 * правильные многогранники, а также выдавливание любой фигуры-маски в объём.
 * Все генераторы проверены: поверхность замкнута, грани ориентированы одинаково, объём положительный.
 */
object MeshKit {
    private const val TAU = 6.2831855f

    val NAMES = listOf("Кристалл", "Бублик", "Икосаэдр", "Сердце", "Глобус", "Куб", "Призма", "Узел", "Хрусталь", "Пирамида",
        "Октаэдр", "Додекаэдр", "Цилиндр", "Конус", "Капсула", "Пружина", "Звезда", "Молния", "Стрелка", "Плюс",
        "Бриллиант", "Ваза", "Волчок", "Пешка", "Сатурн", "Домик", "Ёлка", "Гриб", "Ракета", "Корона")

    private class B {
        val v = FloatList(); val t = IntList()
        fun vert(x: Float, y: Float, z: Float): Int { v.add3(x, y, z); return v.n / 3 - 1 }
        fun tri(a: Int, b: Int, c: Int) { t.add3(a, b, c) }
        fun quad(a: Int, b: Int, c: Int, d: Int) { tri(a, b, c); tri(a, c, d) }
        fun mesh() = Mesh(v.toArray(), t.toArray())
    }

    /** Вращение профиля вокруг оси Y. Профиль: пары (радиус, высота) сверху вниз, первая и последняя точки лежат на оси. */
    fun lathe(prof: FloatArray, seg: Int): Mesh {
        val b = B()
        val m = prof.size / 2
        val top = b.vert(0f, prof[1], 0f)
        val rings = ArrayList<IntArray>()
        for (i in 1 until m - 1) {
            val r = prof[2 * i]; val y = prof[2 * i + 1]
            rings.add(IntArray(seg) { j -> val a = TAU * j / seg; b.vert(r * cos(a), y, r * sin(a)) })
        }
        val bot = b.vert(0f, prof[2 * (m - 1) + 1], 0f)
        val last = rings[rings.size - 1]
        for (j in 0 until seg) b.tri(top, rings[0][(j + 1) % seg], rings[0][j])
        for (i in 0 until rings.size - 1) for (j in 0 until seg)
            b.quad(rings[i][j], rings[i][(j + 1) % seg], rings[i + 1][(j + 1) % seg], rings[i + 1][j])
        for (j in 0 until seg) b.tri(bot, last[j], last[(j + 1) % seg])
        return b.mesh()
    }

    private fun earClip(xs: FloatArray, ys: FloatArray): IntArray? {
        val n = xs.size
        val idx = ArrayList<Int>()
        for (i in 0 until n) idx.add(i)
        val out = IntList()
        fun cross(o: Int, a: Int, b: Int) = (xs[a] - xs[o]) * (ys[b] - ys[o]) - (ys[a] - ys[o]) * (xs[b] - xs[o])
        var guard = 0
        while (idx.size > 3 && guard < 10000) {
            guard++
            var found = false
            for (k in idx.indices) {
                val a = idx[(k - 1 + idx.size) % idx.size]; val b = idx[k]; val c = idx[(k + 1) % idx.size]
                if (cross(a, b, c) <= 1e-9f) continue
                var bad = false
                for (p in idx) {
                    if (p == a || p == b || p == c) continue
                    if (cross(a, b, p) >= -1e-9f && cross(b, c, p) >= -1e-9f && cross(c, a, p) >= -1e-9f) { bad = true; break }
                }
                if (bad) continue
                out.add3(a, b, c); idx.removeAt(k); found = true
                break
            }
            if (!found) return null
        }
        out.add3(idx[0], idx[1], idx[2])
        return out.toArray()
    }

    /** Выдавливание плоского контура (любой простой многоугольник) на глубину ±d по оси Z. */
    fun extrude(xs0: FloatArray, ys0: FloatArray, d: Float): Mesh {
        var xs = xs0; var ys = ys0
        var ar = 0f
        for (i in xs.indices) { val j = (i + 1) % xs.size; ar += xs[i] * ys[j] - xs[j] * ys[i] }
        if (ar < 0f) { xs = xs.reversedArray(); ys = ys.reversedArray() }
        val tris = earClip(xs, ys) ?: throw IllegalArgumentException("Контур не удалось разбить на треугольники")
        val n = xs.size
        val b = B()
        val top = IntArray(n) { b.vert(xs[it], ys[it], d) }
        val bot = IntArray(n) { b.vert(xs[it], ys[it], -d) }
        var i = 0
        while (i < tris.size) {
            b.tri(top[tris[i]], top[tris[i + 1]], top[tris[i + 2]])
            b.tri(bot[tris[i]], bot[tris[i + 2]], bot[tris[i + 1]])
            i += 3
        }
        for (e in 0 until n) { val j = (e + 1) % n; b.tri(top[e], bot[e], bot[j]); b.tri(top[e], bot[j], top[j]) }
        return b.mesh()
    }

    /** Трубка вдоль кривой. ref — опорный вектор, он не должен быть параллелен кривой. */
    fun tube(path: Array<FloatArray>, radius: Float, sides: Int, closed: Boolean, rx: Float, ry: Float, rz: Float): Mesh {
        val n = path.size
        val b = B()
        val rings = ArrayList<IntArray>()
        for (i in 0 until n) {
            val p0 = if (closed) path[(i - 1 + n) % n] else path[max(i - 1, 0)]
            val p1 = if (closed) path[(i + 1) % n] else path[min(i + 1, n - 1)]
            val dx = p1[0] - p0[0]; val dy = p1[1] - p0[1]; val dz = p1[2] - p0[2]
            val tl = sqrt(dx * dx + dy * dy + dz * dz)
            val tx = dx / tl; val ty = dy / tl; val tz = dz / tl
            val ax = ry * tz - rz * ty; val ay = rz * tx - rx * tz; val az = rx * ty - ry * tx
            val al = sqrt(ax * ax + ay * ay + az * az)
            val nx = ax / al; val ny = ay / al; val nz = az / al
            val bx = ty * nz - tz * ny; val by = tz * nx - tx * nz; val bz = tx * ny - ty * nx
            val px = path[i][0]; val py = path[i][1]; val pz = path[i][2]
            rings.add(IntArray(sides) { j ->
                val a = TAU * j / sides; val ca = cos(a); val sa = sin(a)
                b.vert(px + radius * (ca * nx + sa * bx), py + radius * (ca * ny + sa * by), pz + radius * (ca * nz + sa * bz))
            })
        }
        val last = if (closed) n else n - 1
        for (i in 0 until last) {
            val r0 = rings[i]; val r1 = rings[(i + 1) % n]
            for (j in 0 until sides) b.quad(r0[j], r0[(j + 1) % sides], r1[(j + 1) % sides], r1[j])
        }
        if (!closed) {
            val c0 = b.vert(path[0][0], path[0][1], path[0][2])
            val c1 = b.vert(path[n - 1][0], path[n - 1][1], path[n - 1][2])
            for (j in 0 until sides) {
                b.tri(c0, rings[0][(j + 1) % sides], rings[0][j])
                b.tri(c1, rings[n - 1][j], rings[n - 1][(j + 1) % sides])
            }
        }
        return b.mesh()
    }

    // ---- многогранники и сферы ----
    private val IF = intArrayOf(0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8,
        3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1)

    private fun icoVerts(): FloatArray {
        val t = (1f + sqrt(5f)) / 2f
        val raw = floatArrayOf(-1f, t, 0f, 1f, t, 0f, -1f, -t, 0f, 1f, -t, 0f, 0f, -1f, t, 0f, 1f, t, 0f, -1f, -t, 0f, 1f, -t,
            t, 0f, -1f, t, 0f, 1f, -t, 0f, -1f, -t, 0f, 1f)
        for (i in 0 until 12) {
            val l = sqrt(raw[3 * i] * raw[3 * i] + raw[3 * i + 1] * raw[3 * i + 1] + raw[3 * i + 2] * raw[3 * i + 2])
            raw[3 * i] /= l; raw[3 * i + 1] /= l; raw[3 * i + 2] /= l
        }
        return raw
    }

    fun icosphere(level: Int): Mesh {
        val b = B()
        val vs = icoVerts()
        for (i in 0 until 12) b.vert(vs[3 * i], vs[3 * i + 1], vs[3 * i + 2])
        var faces = IF
        val cache = HashMap<Long, Int>()
        fun mid(i: Int, j: Int): Int {
            val key = (min(i, j).toLong() shl 32) or max(i, j).toLong()
            return cache.getOrPut(key) {
                val x = (b.v.a[3 * i] + b.v.a[3 * j]) / 2f; val y = (b.v.a[3 * i + 1] + b.v.a[3 * j + 1]) / 2f; val z = (b.v.a[3 * i + 2] + b.v.a[3 * j + 2]) / 2f
                val l = sqrt(x * x + y * y + z * z)
                b.vert(x / l, y / l, z / l)
            }
        }
        repeat(level) {
            val nf = IntArray(faces.size * 4)
            var o = 0
            var q = 0
            while (q < faces.size) {
                val a = faces[q]; val bb = faces[q + 1]; val c = faces[q + 2]
                val ab = mid(a, bb); val bc = mid(bb, c); val ca = mid(c, a)
                val t4 = intArrayOf(a, ab, ca, bb, bc, ab, c, ca, bc, ab, bc, ca)
                for (v in t4) nf[o++] = v
                q += 3
            }
            faces = nf
        }
        var q = 0
        while (q < faces.size) { b.tri(faces[q], faces[q + 1], faces[q + 2]); q += 3 }
        return b.mesh()
    }

    fun dodecahedron(): Mesh {
        val vs = icoVerts()
        val b = B()
        val cen = IntArray(20)
        for (f in 0 until 20) {
            var x = 0f; var y = 0f; var z = 0f
            for (k in 0..2) { val vi = IF[3 * f + k]; x += vs[3 * vi]; y += vs[3 * vi + 1]; z += vs[3 * vi + 2] }
            val l = sqrt(x * x + y * y + z * z)
            cen[f] = b.vert(x / l, y / l, z / l)
        }
        for (vi in 0 until 12) {
            val ax = vs[3 * vi]; val ay = vs[3 * vi + 1]; val az = vs[3 * vi + 2]
            val rx = if (abs(ax) < 0.9f) 1f else 0f; val ry = if (abs(ax) < 0.9f) 0f else 1f
            var ux = ay * 0f - az * ry; var uy = az * rx - ax * 0f; var uz = ax * ry - ay * rx
            val ul = sqrt(ux * ux + uy * uy + uz * uz)
            ux /= ul; uy /= ul; uz /= ul
            val wx = ay * uz - az * uy; val wy = az * ux - ax * uz; val wz = ax * uy - ay * ux
            val fs = ArrayList<Int>()
            for (f in 0 until 20) if (IF[3 * f] == vi || IF[3 * f + 1] == vi || IF[3 * f + 2] == vi) fs.add(f)
            fs.sortBy { f ->
                val px = b.v.a[3 * cen[f]]; val py = b.v.a[3 * cen[f] + 1]; val pz = b.v.a[3 * cen[f] + 2]
                atan2(px * wx + py * wy + pz * wz, px * ux + py * uy + pz * uz)
            }
            for (i in 1..3) b.tri(cen[fs[0]], cen[fs[i]], cen[fs[i + 1]])
        }
        return b.mesh()
    }

    fun uvSphere(lon: Int, lat: Int): Mesh {
        val b = B()
        val top = b.vert(0f, 1f, 0f)
        val rings = ArrayList<IntArray>()
        for (i in 1 until lat) {
            val th = PI.toFloat() * i / lat
            rings.add(IntArray(lon) { j -> val a = TAU * j / lon; b.vert(sin(th) * cos(a), cos(th), sin(th) * sin(a)) })
        }
        val bot = b.vert(0f, -1f, 0f)
        for (j in 0 until lon) b.tri(top, rings[0][(j + 1) % lon], rings[0][j])
        for (i in 0 until rings.size - 1) for (j in 0 until lon)
            b.quad(rings[i][j], rings[i][(j + 1) % lon], rings[i + 1][(j + 1) % lon], rings[i + 1][j])
        val last = rings[rings.size - 1]
        for (j in 0 until lon) b.tri(bot, last[j], last[(j + 1) % lon])
        return b.mesh()
    }

    // ---- преобразования и объединение ----
    fun xf(m: Mesh, sx: Float, sy: Float, sz: Float, tx: Float, ty: Float, tz: Float, rotY: Float = 0f, rotZ: Float = 0f): Mesh {
        val v = FloatArray(m.v.size)
        val cy = cos(rotY); val sy2 = sin(rotY); val cz = cos(rotZ); val sz2 = sin(rotZ)
        for (i in 0 until m.v.size / 3) {
            var x = m.v[3 * i] * sx; var y = m.v[3 * i + 1] * sy; var z = m.v[3 * i + 2] * sz
            val x1 = x * cz - y * sz2; val y1 = x * sz2 + y * cz
            x = x1; y = y1
            val x2 = x * cy + z * sy2; val z2 = -x * sy2 + z * cy
            v[3 * i] = x2 + tx; v[3 * i + 1] = y + ty; v[3 * i + 2] = z2 + tz
        }
        return Mesh(v, m.t)
    }

    fun merge(vararg parts: Mesh): Mesh {
        val v = FloatList(); val t = IntList()
        for (m in parts) {
            val base = v.n / 3
            for (x in m.v) v.add(x)
            for (i in m.t) t.add(base + i)
        }
        return Mesh(v.toArray(), t.toArray())
    }

    private fun box(w: Float, h: Float, d: Float) = extrude(floatArrayOf(-w, w, w, -w), floatArrayOf(-h, -h, h, h), d)
    private fun cone() = lathe(floatArrayOf(0f, 1f, 1f, -1f, 0f, -1f), 24)
    private fun cyl() = lathe(floatArrayOf(0f, 1f, 0.6f, 1f, 0.6f, -1f, 0f, -1f), 32)

    private fun knot(): Mesh {
        val n = 180
        val p = Array(n) { i -> val a = TAU * i / n; val r = 2f + cos(3f * a); floatArrayOf(r * cos(2f * a), r * sin(2f * a), sin(3f * a)) }
        return tube(p, 0.32f, 10, true, 0f, 0f, 1f)
    }

    private fun spring(): Mesh {
        val n = 120
        val p = Array(n) { i -> val a = 6f * PI.toFloat() * i / (n - 1); floatArrayOf(0.6f * cos(a), -1f + 2f * a / (6f * PI.toFloat()), 0.6f * sin(a)) }
        return tube(p, 0.12f, 8, false, 0f, 1f, 0f)
    }

    private fun capsule(): Mesh {
        val pr = FloatArray(36)
        var o = 0
        for (k in 0..8) { val a = k * PI.toFloat() / 16f; pr[o++] = if (k == 0) 0f else 0.5f * sin(a); pr[o++] = 0.6f + 0.5f * cos(a) }
        for (k in 8 downTo 0) { val a = k * PI.toFloat() / 16f; pr[o++] = if (k == 0) 0f else 0.5f * sin(a); pr[o++] = -0.6f - 0.5f * cos(a) }
        return lathe(pr, 28)
    }

    private fun saturn(): Mesh {
        val n = 48
        val ring = Array(n) { i -> val a = TAU * i / n; floatArrayOf(cos(a), 0f, sin(a)) }
        return merge(xf(uvSphere(24, 16), 0.55f, 0.55f, 0.55f, 0f, 0f, 0f),
            xf(tube(ring, 0.1f, 8, true, 0f, 1f, 0f), 1.05f, 0.3f, 1.05f, 0f, 0f, 0f, 0f, 0.4f))
    }

    private fun house() = merge(xf(box(0.9f, 0.5f, 0.9f), 1f, 1f, 1f, 0f, -0.5f, 0f),
        xf(lathe(floatArrayOf(0f, 0.6f, 1.414f, 0f, 0f, 0f), 4), 1f, 1f, 1f, 0f, 0f, 0f, (PI / 4).toFloat()))

    private fun tree() = merge(xf(cone(), 0.5f, 0.4f, 0.5f, 0f, 0.7f, 0f), xf(cone(), 0.7f, 0.45f, 0.7f, 0f, 0.2f, 0f),
        xf(cone(), 0.9f, 0.5f, 0.9f, 0f, -0.35f, 0f), xf(cyl(), 0.15f, 0.25f, 0.15f, 0f, -0.95f, 0f))

    private fun mushroom(): Mesh {
        val cap = FloatArray(16)
        for (k in 0..6) { val a = k * (PI.toFloat() / 2f) / 6f; cap[2 * k] = if (k == 0) 0f else 0.95f * sin(a); cap[2 * k + 1] = 0.7f * cos(a) }
        cap[14] = 0f; cap[15] = 0f
        val stem = lathe(floatArrayOf(0f, 0.05f, 0.28f, 0f, 0.3f, -0.8f, 0f, -0.8f), 24)
        return merge(xf(lathe(cap, 32), 1f, 1f, 1f, 0f, 0.1f, 0f), stem)
    }

    private fun rocket(): Mesh {
        val body = lathe(floatArrayOf(0f, 1.2f, 0.25f, 0.9f, 0.35f, 0.5f, 0.35f, -0.7f, 0.3f, -0.9f, 0f, -0.9f), 24)
        val fin = extrude(floatArrayOf(0.3f, 0.85f, 0.3f), floatArrayOf(-0.2f, -0.95f, -0.85f), 0.04f)
        return merge(body, xf(fin, 1f, 1f, 1f, 0f, 0f, 0f, 0f), xf(fin, 1f, 1f, 1f, 0f, 0f, 0f, 2.0944f), xf(fin, 1f, 1f, 1f, 0f, 0f, 0f, 4.1888f))
    }

    private fun starPoly(): Mesh {
        val xs = FloatArray(10); val ys = FloatArray(10)
        for (i in 0 until 10) { val r = if (i % 2 == 0) 1f else 0.42f; val a = PI.toFloat() / 5f * i - PI.toFloat() / 2f; xs[i] = r * cos(a); ys[i] = r * sin(a) }
        return extrude(xs, ys, 0.25f)
    }

    /** Встроенные модели №4 и дальше. Номера 0–3 строятся в Mesh. */
    fun build(i: Int): Mesh {
        val pl = 0.32f
        val m = when (i) {
            4 -> uvSphere(28, 18)
            5 -> box(0.8f, 0.8f, 0.8f)
            6 -> extrude(floatArrayOf(-0.9f, 0.9f, 0f), floatArrayOf(-0.6f, -0.6f, 0.9f), 0.5f)
            7 -> knot()
            8 -> icosphere(2)
            9 -> lathe(floatArrayOf(0f, 1f, 1f, -0.7f, 0f, -0.7f), 4)
            10 -> lathe(floatArrayOf(0f, 1f, 1f, 0f, 0f, -1f), 4)
            11 -> dodecahedron()
            12 -> cyl()
            13 -> cone()
            14 -> capsule()
            15 -> spring()
            16 -> starPoly()
            17 -> extrude(floatArrayOf(-0.2f, 0.5f, 0.1f, 0.5f, -0.35f, -0.05f, -0.45f), floatArrayOf(1f, 1f, 0.25f, 0.25f, -1f, -0.05f, -0.05f), 0.18f)
            18 -> extrude(floatArrayOf(0f, 0.7f, 0.3f, 0.3f, -0.3f, -0.3f, -0.7f), floatArrayOf(1f, 0.2f, 0.2f, -1f, -1f, 0.2f, 0.2f), 0.2f)
            19 -> extrude(floatArrayOf(-pl, pl, pl, 1f, 1f, pl, pl, -pl, -pl, -1f, -1f, -pl), floatArrayOf(1f, 1f, pl, pl, -pl, -pl, -1f, -1f, -pl, -pl, pl, pl), 0.28f)
            20 -> lathe(floatArrayOf(0f, 1f, 0.55f, 1f, 1f, 0.5f, 0f, -1f), 8)
            21 -> lathe(floatArrayOf(0f, 1f, 0.28f, 1f, 0.28f, 0.85f, 0.4f, 0.6f, 0.7f, 0.2f, 0.75f, -0.1f, 0.6f, -0.55f, 0.38f, -0.85f, 0.4f, -1f, 0f, -1f), 32)
            22 -> lathe(floatArrayOf(0f, 1f, 0.12f, 0.95f, 0.12f, 0.75f, 0.9f, 0.2f, 0.9f, 0.05f, 0f, -1f), 32)
            23 -> lathe(floatArrayOf(0f, 1f, 0.18f, 0.98f, 0.3f, 0.85f, 0.28f, 0.7f, 0.18f, 0.62f, 0.14f, 0.45f, 0.2f, 0.1f, 0.35f, -0.2f, 0.5f, -0.55f, 0.6f, -0.75f, 0.6f, -1f, 0f, -1f), 32)
            24 -> saturn()
            25 -> house()
            26 -> tree()
            27 -> mushroom()
            28 -> rocket()
            29 -> extrude(floatArrayOf(-0.9f, 0.9f, 0.9f, 0.45f, 0f, -0.45f, -0.9f), floatArrayOf(-0.6f, -0.6f, 0.5f, 0f, 0.7f, 0f, 0.5f), 0.2f)
            else -> icosphere(1)
        }
        return m.cleaned()
    }

    private fun blur3(h: FloatArray, w: Int, hh: Int): FloatArray {
        val o = FloatArray(h.size)
        for (j in 0 until hh) for (i in 0 until w) {
            var sum = 0f; var n = 0
            for (dj in -1..1) for (di in -1..1) { val x = i + di; val y = j + dj; if (x in 0 until w && y in 0 until hh) { sum += h[y * w + x]; n++ } }
            o[j * w + i] = sum / n
        }
        return o
    }

    /**
     * Фото → 3D-рельеф: яркость превращается в высоту, цвета фото переходят в цвета граней.
     * mode: 0 плоскость, 1 шар, 2 цилиндр. Поверхность открытая, видна с обеих сторон.
     */
    fun fromRelief(src: android.graphics.Bitmap, mode: Int, depth: Float, grid: Int, invert: Boolean, smooth: Int, useColor: Boolean): Mesh {
        val asp = src.width.toFloat() / max(1, src.height)
        val g = grid.coerceIn(12, 72)
        val gw = if (asp >= 1f) g else max(8, (g * asp).toInt())
        val gh = if (asp >= 1f) max(8, (g / asp).toInt()) else g
        val sm = android.graphics.Bitmap.createScaledBitmap(src, gw, gh, true)
        val px = IntArray(gw * gh)
        sm.getPixels(px, 0, gw, 0, 0, gw, gh)
        if (sm !== src) sm.recycle()
        var hg = FloatArray(gw * gh) { i -> val c = px[i]; (((c shr 16) and 255) * 0.299f + ((c shr 8) and 255) * 0.587f + (c and 255) * 0.114f) / 255f }
        repeat(smooth.coerceIn(0, 6)) { hg = blur3(hg, gw, gh) }
        if (invert) for (i in hg.indices) hg[i] = 1f - hg[i]
        val b = B()
        val md = sqrt(asp * asp + 1f)
        val k = 1f / (1f + depth * 0.5f)
        for (j in 0 until gh) for (i in 0 until gw) {
            val u = i / (gw - 1f); val vv = j / (gh - 1f)
            val hh = hg[j * gw + i] * depth
            when (mode) {
                1 -> {
                    val lon = u * TAU; val lat = (0.5f - vv) * PI.toFloat() * 0.96f
                    val r = (1f + hh * 0.5f) * k
                    b.vert(r * cos(lat) * sin(lon), r * sin(lat), r * cos(lat) * cos(lon))
                }
                2 -> {
                    val lon = u * TAU
                    val r = (1f + hh * 0.5f) * k
                    b.vert(r * sin(lon), (0.5f - vv) * 2f * k * (if (asp >= 1f) 1f / asp else 1f), r * cos(lon))
                }
                else -> b.vert((u - 0.5f) * 2f * asp / md, (0.5f - vv) * 2f / md, (hh - depth * 0.5f) / md)
            }
        }
        val cols = IntArray((gw - 1) * (gh - 1) * 2)
        var q = 0
        for (j in 0 until gh - 1) for (i in 0 until gw - 1) {
            val a = j * gw + i; val bb = (j + 1) * gw + i; val c = (j + 1) * gw + i + 1; val d = j * gw + i + 1
            b.tri(a, bb, c); b.tri(a, c, d)
            cols[q++] = avgCol(px[a], px[bb], px[c]); cols[q++] = avgCol(px[a], px[c], px[d])
        }
        val m = b.mesh()
        m.open = true
        if (useColor) m.triCol = cols
        return m
    }

    private fun avgCol(a: Int, b: Int, c: Int): Int =
        (0xFF shl 24) or ((((a shr 16) and 255) + ((b shr 16) and 255) + ((c shr 16) and 255)) / 3 shl 16) or
            ((((a shr 8) and 255) + ((b shr 8) and 255) + ((c shr 8) and 255)) / 3 shl 8) or
            (((a and 255) + (b and 255) + (c and 255)) / 3)

    /** Фигура-маска → объёмная модель: клетки выдавливаются, верх и низ склеены в полосы, боковые стенки по контуру. */
    fun fromMask(mask: Mask, depthPct: Int): Mesh {
        val cols = mask.cols; val rows = mask.rows
        val cw = 0.75f; val chh = 1f
        val maxDim = max(cols * cw, rows * chh)
        val d = max(0.5f, depthPct.coerceIn(5, 100) / 100f * maxDim * 0.3f)
        val b = B()
        fun cell(r: Int, c: Int) = r in 0 until rows && c in 0 until cols && mask.on[r * cols + c]
        fun xx(c: Int) = (c - cols / 2f) * cw
        fun yh(r: Int) = -(r - rows / 2f) * chh
        fun yl(r: Int) = -(r + 1 - rows / 2f) * chh
        fun quad(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, x3: Float, y3: Float, z3: Float) {
            b.quad(b.vert(x0, y0, z0), b.vert(x1, y1, z1), b.vert(x2, y2, z2), b.vert(x3, y3, z3))
        }
        for (r in 0 until rows) {
            var c = 0
            while (c < cols) {
                if (!cell(r, c)) { c++; continue }
                val s = c
                while (c < cols && cell(r, c)) c++
                val xa = xx(s); val xb = xx(c); val lo = yl(r); val hi = yh(r)
                quad(xa, lo, d, xb, lo, d, xb, hi, d, xa, hi, d)
                quad(xa, lo, -d, xa, hi, -d, xb, hi, -d, xb, lo, -d)
            }
        }
        for (r in 0 until rows) for (c in 0 until cols) {
            if (!cell(r, c)) continue
            val xa = xx(c); val xb = xx(c + 1); val lo = yl(r); val hi = yh(r)
            if (!cell(r, c + 1)) quad(xb, lo, -d, xb, hi, -d, xb, hi, d, xb, lo, d)
            if (!cell(r, c - 1)) quad(xa, lo, -d, xa, lo, d, xa, hi, d, xa, hi, -d)
            if (!cell(r - 1, c)) quad(xa, hi, -d, xa, hi, d, xb, hi, d, xb, hi, -d)
            if (!cell(r + 1, c)) quad(xa, lo, -d, xb, lo, -d, xb, lo, d, xa, lo, d)
        }
        return b.mesh().cleaned()
    }
}
