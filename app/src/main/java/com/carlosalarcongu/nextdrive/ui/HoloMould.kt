package com.carlosalarcongu.nextdrive.ui

import kotlin.math.abs
import kotlin.math.cos

/** Amolda la maqueta genérica al coche de una foto concreta y le pega la foto encima. Cálculo puro. */
internal object HoloMould {
    private const val COLS = 72; private const val ROWS = 96

    /** Borde superior e inferior (0..1 del alto) de una silueta en cada columna; −1 donde no hay nada. */
    class Outline(val top: FloatArray, val bottom: FloatArray) {
        /**
         * Dónde pisan las dos ruedas de este costado (fracción del ancho), o null si no se distinguen. Son los puntos en los
         * que la silueta se apoya en la recta del suelo, que en tres cuartos sale inclinada. Visto con el morro cerca, el
         * costado ocupa la parte izquierda de la foto; con la zaga cerca, la derecha.
         */
        fun wheels(yaw: Float): Pair<Float, Float>? {
            val n = bottom.size
            val sin = kotlin.math.sin(yaw * HoloCamera.RAD) * (if (cos(yaw * HoloCamera.RAD) < 0) -1 else 1)
            val middle = ((0.5f + 0.32f * sin) * n).toInt()
            // Envolvente inferior: solo quedan los puntos que tocarían una regla puesta por debajo
            val hull = ArrayList<Int>()
            for (i in 0 until n) {
                if (bottom[i] < 0) continue
                while (hull.size > 1) { val p = hull[hull.size - 2]; val q = hull.last(); if ((bottom[q] - bottom[p]) * (i - p) <= (bottom[i] - bottom[p]) * (q - p)) hull.removeAt(hull.lastIndex) else break }
                hull += i
            }
            val k = (1 until hull.size).firstOrNull { hull[it - 1] <= middle && hull[it] >= middle } ?: return null
            val a = hull[k - 1]; val b = hull[k]
            if (b - a < n * 0.24f) return null
            fun line(i: Int) = bottom[a] + (bottom[b] - bottom[a]) * (i - a) / (b - a)
            fun centre(at: Int): Float? {
                var lo = at; var hi = at
                while (lo > 0 && bottom[lo - 1] > line(lo - 1) - 0.035f) lo--
                while (hi < n - 1 && bottom[hi + 1] > line(hi + 1) - 0.035f) hi++
                return if (hi - lo > n * 0.26f) null else (lo + hi + 1) / 2f / n
            }
            return (centre(a) ?: return null) to (centre(b) ?: return null)
        }
    }
    inline fun outline(cols: Int, rows: Int, filled: (Int, Int) -> Boolean): Outline {
        val top = FloatArray(cols) { -1f }; val bottom = FloatArray(cols) { -1f }
        for (x in 0 until cols) for (y in 0 until rows) if (filled(x, y)) { if (top[x] < 0) top[x] = y / rows.toFloat(); bottom[x] = (y + 1) / rows.toFloat() }
        return Outline(top, bottom)
    }

    fun fit(mesh: HoloMesh, inside: BooleanArray, w: Int, h: Int, l: Int, t: Int, r: Int, b: Int, yaw: Float, pitch: Float): HoloMesh {
        val bw = (r - l + 1).toFloat(); val bh = (b - t + 1).toFloat()
        val photo = outline(COLS, ROWS) { x, y -> inside[(t + (y + 0.5f) / ROWS * bh).toInt().coerceAtMost(b) * w + (l + (x + 0.5f) / COLS * bw).toInt().coerceAtMost(r)] }
        // 1. Proporciones: misma relación entre largo y alto que en la foto
        var m = mesh
        val limit = if (mesh.moto) 1.35f else 1.16f
        repeat(2) {
            val view = HoloReliefs.Projected(m, HoloCamera(yaw, pitch, m)); val q = (bw / bh) / (view.w / view.h)
            val sx = kotlin.math.sqrt(q).coerceIn(1 / limit, limit); val sy = 1 / sx; val cx = m.cx
            m = m.reshaped(FloatArray(m.xyz.size) { i -> when (i % 3) { 0 -> cx + (m.xyz[i] - cx) * sx; 1 -> m.xyz[i] * sy; else -> m.xyz[i] * (if (mesh.moto) 1f else sx) } })
        }
        if (mesh.moto) return m
        // 2. Silueta: ruedas en su sitio y techo, capó y bajos a la altura de la foto. Dos pasadas, porque una mueve a la otra
        // De costado el contorno es el del coche; cuanto más de tres cuartos es la foto, más mezcla capó y frontal y menos se le hace caso
        val trust = if (mesh.openTop) 0f else ((abs(cos(yaw * HoloCamera.RAD)) - 0.86f) / 0.11f).coerceIn(0f, 1f)
        repeat(2) { m = bend(m, photo, yaw, pitch, trust) }
        return m
    }

    private fun bend(mesh: HoloMesh, photo: Outline, yaw: Float, pitch: Float, trust: Float): HoloMesh {
        val view = HoloReliefs.Projected(mesh, HoloCamera(yaw, pitch, mesh))
        val z = FloatArray(COLS * ROWS); view.raster(COLS, ROWS, z)
        val model = outline(COLS, ROWS) { x, y -> z[y * COLS + x] > HoloReliefs.NOTHING }
        val c = cos(yaw * HoloCamera.RAD)
        // Reparto a lo ancho: extremos y ruedas de la maqueta → extremos y ruedas de la foto
        val from = ArrayList<Float>().apply { add(0f) }; val to = ArrayList<Float>().apply { add(0f) }
        val p = photo.wheels(yaw); val q = model.wheels(yaw)
        if (abs(c) > 0.55f && p != null && q != null && abs(p.first - q.first) < 0.11f && abs(p.second - q.second) < 0.11f) { from += q.first; to += p.first; from += q.second; to += p.second }
        from += 1f; to += 1f
        fun across(u: Float): Float { for (i in 1 until from.size) if (u <= from[i] || i == from.lastIndex) return to[i - 1] + (u - from[i - 1]) / (from[i] - from[i - 1]) * (to[i] - to[i - 1]); return u }
        // Diferencia de altura por columnas, suavizada para no copiar antenas ni retrovisores
        val up = FloatArray(COLS); val down = FloatArray(COLS)
        for (i in 0 until COLS) {
            val j = (across((i + 0.5f) / COLS) * COLS - 0.5f).toInt().coerceIn(0, COLS - 1)
            if (model.top[i] >= 0 && photo.top[j] >= 0) { up[i] = (photo.top[j] - model.top[i]).coerceIn(-MAX / 2, MAX); down[i] = (photo.bottom[j] - model.bottom[i]).coerceIn(-MAX / 2, MAX / 2) }
        }
        val top = smooth(up); val bottom = smooth(down)
        val side = if (c >= 0) 1f else -1f
        val near = FloatArray(mesh.xyz.size) { if (it % 3 == 2) abs(mesh.xyz[it]) * side else mesh.xyz[it] }
        val xy = FloatArray(mesh.vertices * 2); val depth = FloatArray(mesh.vertices)
        HoloCamera(yaw, pitch, mesh).project(near, xy, depth)
        val out = mesh.xyz.copyOf()
        for (i in 0 until mesh.vertices) {
            val u = ((xy[i * 2] - view.x0) / view.w).coerceIn(0f, 1f); val v = ((xy[i * 2 + 1] - view.y0) / view.h).coerceIn(0f, 1f)
            val f = u * COLS - 0.5f; val a = f.toInt().coerceIn(0, COLS - 2); val k = (f - a).coerceIn(0f, 1f)
            val ta = mix(model.top, a, k).coerceAtLeast(0f); val ba = mix(model.bottom, a, k).coerceAtLeast(ta + 0.05f)
            val q = ((v - ta) / (ba - ta)).coerceIn(0f, 1f)
            val dv = (mix(top, a, k) * (1 - q) + mix(bottom, a, k) * q) * trust
            out[i * 3 + 1] = (out[i * 3 + 1] - dv * view.h).coerceAtLeast(0f)
            // En tres cuartos, un desplazamiento en pantalla son más metros a lo largo
            out[i * 3] += (across(u) - u) * view.w / (if (abs(c) < 0.6f) 0.6f * side else c)
        }
        // Las ruedas siguen siendo redondas: se mueven enteras, lo mismo que su centro, y siguen pisando el suelo
        for (k in mesh.wheels.indices step 3) {
            val from0 = mesh.wheels[k]; val end = mesh.wheels[k + 2]; var dx = 0f
            for (i in from0 until mesh.wheels[k + 1]) dx += out[i * 3] - mesh.xyz[i * 3]
            dx /= mesh.wheels[k + 1] - from0
            for (i in from0 until end) { out[i * 3] = mesh.xyz[i * 3] + dx; out[i * 3 + 1] = mesh.xyz[i * 3 + 1] }
        }
        return mesh.reshaped(out)
    }
    private const val MAX = 0.11f
    private fun mix(a: FloatArray, i: Int, k: Float) = a[i] * (1 - k) + a[i + 1] * k
    private fun smooth(a: FloatArray): FloatArray {
        // Los extremos son casi verticales: medir ahí la altura no dice nada, así que siguen a su vecino
        val e = 5; val held = FloatArray(a.size) { a[it.coerceIn(e, a.size - 1 - e)] }
        val med = FloatArray(a.size) { i -> val s = FloatArray(9) { held[(i + it - 4).coerceIn(0, a.size - 1)] }; s.sort(); s[4] }
        var o = med
        repeat(2) { val p = o; o = FloatArray(a.size) { i -> var s = 0f; for (d in -2..2) s += p[(i + d).coerceIn(0, a.size - 1)]; s / 5 } }
        return o
    }

    /** Reparte la foto sobre la maqueta [mesh] ya amoldada. */
    fun wrap(mesh: HoloMesh, inside: BooleanArray, w: Int, h: Int, relief: HoloRelief, tone: Float): HoloWrap {
        val cam = HoloCamera(relief.yaw, relief.pitch, mesh); val view = HoloReliefs.Projected(mesh, cam)
        val gw = 128; val gh = 64; val z = FloatArray(gw * gh); view.raster(gw, gh, z)
        // Dentro del coche y no en su borde, donde el recorte se mezcla con el fondo
        fun solid(x: Int, y: Int) = x in 1 until w - 1 && y in 1 until h - 1 && inside[y * w + x] && inside[y * w + x - 1] && inside[y * w + x + 1] && inside[(y - 1) * w + x] && inside[(y + 1) * w + x]
        val reach = w / 14
        fun half(flip: Boolean): Pair<FloatArray, FloatArray> {
            val p = if (!flip) mesh.xyz else FloatArray(mesh.xyz.size) { if (it % 3 == 2) -mesh.xyz[it] else mesh.xyz[it] }
            val n = if (!flip) mesh.normals else FloatArray(p.size) { if (it % 3 == 2) -mesh.normals[it] else mesh.normals[it] }
            val xy = FloatArray(mesh.vertices * 2); val d = FloatArray(mesh.vertices); cam.project(p, xy, d)
            val uv = FloatArray(xy.size); val weight = FloatArray(mesh.vertices)
            val ppm = relief.pixelsPerMeter / relief.pixelsWide * w
            for (i in 0 until mesh.vertices) {
                val x = relief.originX * w + xy[i * 2] * ppm; val y = relief.originY * h + xy[i * 2 + 1] * ppm
                // Lo que cae fuera de la foto toma el color del punto de chapa más cercano
                var bx = x.toInt(); var by = y.toInt(); var ok = solid(bx, by)
                if (!ok) search@ for (r in 1..reach) for (a in 0 until 16) { val q = a * 0.3927f; val sx = (x + cos(q) * r).toInt(); val sy = (y + kotlin.math.sin(q) * r).toInt(); if (solid(sx, sy)) { bx = sx; by = sy; ok = true; break@search } }
                val moved = bx != x.toInt() || by != y.toInt()
                uv[i * 2] = (if (moved) bx + 0.5f else x) / w; uv[i * 2 + 1] = (if (moved) by + 0.5f else y) / h
                if (!ok) continue
                val gx = ((xy[i * 2] - view.x0) / view.w * gw - 0.5f).toInt().coerceIn(0, gw - 2); val gy = ((xy[i * 2 + 1] - view.y0) / view.h * gh - 0.5f).toInt().coerceIn(0, gh - 2)
                val front = minOf(minOf(z[gy * gw + gx], z[gy * gw + gx + 1]), minOf(z[(gy + 1) * gw + gx], z[(gy + 1) * gw + gx + 1]))
                if (front > d[i] + 0.16f) continue // tapado por otra parte del coche
                val f = ((cam.facing(n, p, i) - 0.10f) / 0.28f).coerceIn(0f, 1f)
                weight[i] = f * f * (3 - 2 * f)
            }
            // Cada rueda usa un trozo de foto entero, corrido lo mínimo para que caiga dentro; si no cabe, se queda la dibujada
            for (k in mesh.wheels.indices step 3) {
                val a = mesh.wheels[k]; val b = mesh.wheels[k + 1]; val end = mesh.wheels[k + 2]
                val face = (a until b).filter { abs(n[it * 3 + 2]) > 0.9f }
                fun px(i: Int) = relief.originX * w + xy[i * 2] * ppm
                fun py(i: Int) = relief.originY * h + xy[i * 2 + 1] * ppm
                var sx = 0f; var sy = 0f; var found = false
                search@ for (r in 0..reach) for (q in 0 until if (r == 0) 1 else 16) {
                    val dx = cos(q * 0.3927f) * r; val dy = kotlin.math.sin(q * 0.3927f) * r
                    if (face.count { solid((px(it) + dx).toInt(), (py(it) + dy).toInt()) } >= face.size * 0.94f) { sx = dx; sy = dy; found = true; break@search }
                }
                for (i in a until end) {
                    uv[i * 2] = (px(i) + sx) / w; uv[i * 2 + 1] = (py(i) + sy) / h
                    if (!found || (i >= b && !solid((px(i) + sx).toInt(), (py(i) + sy).toInt()))) weight[i] = 0f
                }
            }
            return uv to weight
        }
        val (uv, weight) = half(false); val (uvTwin, twin) = half(true)
        // Donde la foto ya llega de verdad, manda ella: el reflejo solo completa
        for (i in twin.indices) twin[i] *= 1 - weight[i]
        return HoloWrap(uv, weight, uvTwin, twin, tone)
    }
}
