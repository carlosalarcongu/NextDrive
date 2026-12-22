package com.carlosalarcongu.nextdrive.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** De qué está hecha cada cara de la maqueta. */
internal enum class Skin { BODY, GLASS, TYRE, HEAD, TAIL }
/** Qué papel tiene cada trazo de la maqueta: malla de fondo, línea del diseño, contorno marcado o luz. */
internal enum class Trace { GRID, FEATURE, STRONG, HEAD, TAIL }

/**
 * Maqueta 3D de un vehículo en metros: x = largo (el morro hacia +x), y = alto, z = ancho (hacia +z, su
 * costado derecho). Son números sueltos, sin nada de Android, para poder comprobarla en los tests.
 */
internal class HoloMesh(
    val xyz: FloatArray, val normals: FloatArray, val skin: ByteArray,
    /** Volumen: se pinta de atrás hacia delante. */
    val body: ShortArray,
    /** Láminas pegadas al volumen (lunas, faros, ruedas): se pintan encima si miran a la cámara. */
    val decals: ShortArray,
    val lines: ShortArray, val traces: ByteArray,
    /** Aristas del volumen (dos vértices) y las dos caras que separan: donde una se ve y la otra no, está el contorno. */
    val edges: ShortArray, val edgeFaces: IntArray,
    val length: Float,
    val moto: Boolean = false,
    /** Descapotables y pick-ups: su perfil superior (capota, barras) no es chapa y no se copia de la foto. */
    val openTop: Boolean = false,
    /** Vértices de cada rueda con su paso: primero, fin de la rueda y fin del paso. Se mueven en bloque. */
    val wheels: IntArray = IntArray(0)
) {
    /** La misma maqueta con los puntos movidos. */
    fun reshaped(points: FloatArray) = HoloMesh(points, normals, skin, body, decals, lines, traces, edges, edgeFaces, length, moto, openTop, wheels)

    val vertices: Int get() = xyz.size / 3
    val cx: Float; val cy: Float; val height: Float; val width: Float

    init {
        var x0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f; var z1 = 0f
        for (i in 0 until vertices) { x0 = minOf(x0, xyz[i * 3]); x1 = maxOf(x1, xyz[i * 3]); y1 = maxOf(y1, xyz[i * 3 + 1]); z1 = maxOf(z1, abs(xyz[i * 3 + 2])) }
        cx = (x0 + x1) / 2; cy = y1 / 2; height = y1; width = z1 * 2
    }
}

/**
 * Cámara: mira al centro de la maqueta desde [distance] metros. [yaw] en grados (0 = de costado mirando a la
 * derecha, negativo = el morro se acerca) y [pitch] = cuántos grados está por encima.
 */
internal class HoloCamera(yaw: Float, pitch: Float, private val cx: Float, private val cy: Float, private val distance: Float) {
    private val c = cos(yaw * RAD); private val s = sin(yaw * RAD)
    private val cp = cos(pitch * RAD); private val sp = sin(pitch * RAD)

    constructor(yaw: Float, pitch: Float, mesh: HoloMesh) : this(yaw, pitch, mesh.cx, mesh.cy, distanceFor(mesh.length))

    /** Proyecta [xyz] en [xy] (metros en el plano central, y hacia abajo) y deja en [depth] lo cerca que queda cada punto. */
    fun project(xyz: FloatArray, xy: FloatArray, depth: FloatArray) {
        for (i in 0 until xyz.size / 3) {
            val x = xyz[i * 3] - cx; val y = xyz[i * 3 + 1] - cy; val z = xyz[i * 3 + 2]
            val x1 = x * c + z * s; val z1 = z * c - x * s
            val y2 = y * cp - z1 * sp; val z2 = y * sp + z1 * cp
            val k = distance / (distance - z2)
            xy[i * 2] = x1 * k; xy[i * 2 + 1] = -y2 * k; depth[i] = z2
        }
    }

    /** Deshace [project]: el punto que se ve en ([sx], [sy]) a profundidad [z2]. */
    fun unproject(sx: Float, sy: Float, z2: Float, out: FloatArray, at: Int) {
        val k = distance / (distance - z2)
        val x1 = sx / k; val y2 = -sy / k
        val y = y2 * cp + z2 * sp; val z1 = z2 * cp - y2 * sp
        out[at] = x1 * c - z1 * s + cx; out[at + 1] = y + cy; out[at + 2] = x1 * s + z1 * c
    }

    /** Vector girado a la vista: x derecha, y arriba, z hacia la cámara. */
    fun turnX(n: FloatArray, i: Int) = n[i * 3] * c + n[i * 3 + 2] * s
    fun turnY(n: FloatArray, i: Int) = n[i * 3 + 1] * cp - (n[i * 3 + 2] * c - n[i * 3] * s) * sp
    fun turnZ(n: FloatArray, i: Int) = n[i * 3 + 1] * sp + (n[i * 3 + 2] * c - n[i * 3] * s) * cp

    /** Cuánto mira a la cámara la cara de normal [n] situada en [p] (con perspectiva): > 0 se ve. */
    fun facing(n: FloatArray, p: FloatArray, i: Int): Float {
        val x = p[i * 3] - cx; val y = p[i * 3 + 1] - cy; val z = p[i * 3 + 2]
        val z1 = z * c - x * s
        val vx = -(x * c + z * s); val vy = -(y * cp - z1 * sp); val vz = distance - (y * sp + z1 * cp)
        val l = sqrt(vx * vx + vy * vy + vz * vz)
        return (turnX(n, i) * vx + turnY(n, i) * vy + turnZ(n, i) * vz) / l
    }

    companion object {
        const val RAD = (PI / 180).toFloat()
        /** A dos cuerpos y medio de distancia, como quien le hace una foto. */
        fun distanceFor(length: Float) = length * 2.5f
    }
}

/** Va juntando vértices, caras y líneas hasta formar un [HoloMesh]. */
private class MeshBuilder {
    private val xyz = ArrayList<Float>(6000); private val nrm = ArrayList<Float>(6000); private val skin = ArrayList<Byte>(2000)
    private val fixed = ArrayList<Boolean>(2000)
    private val body = ArrayList<Int>(8000); private val decals = ArrayList<Int>(2000)
    private val lines = ArrayList<Int>(6000); private val traces = ArrayList<Byte>(3000)

    val wheels = ArrayList<Int>(); val count: Int get() = skin.size
    fun x(i: Int) = xyz[i * 3]; fun y(i: Int) = xyz[i * 3 + 1]; fun z(i: Int) = xyz[i * 3 + 2]

    /** Sin normal (0,0,0) se calcula al final con las caras que la tocan. */
    fun vertex(x: Float, y: Float, z: Float, s: Skin = Skin.BODY, nx: Float = 0f, ny: Float = 0f, nz: Float = 0f): Int {
        xyz += x; xyz += y; xyz += z; skin += s.ordinal.toByte()
        val l = sqrt(nx * nx + ny * ny + nz * nz); fixed += l > 0f
        if (l > 0f) { nrm += nx / l; nrm += ny / l; nrm += nz / l } else { nrm += 0f; nrm += 0f; nrm += 0f }
        return skin.size - 1
    }

    /** Cara orientada hacia fuera, según la dirección aproximada ([ox], [oy], [oz]). */
    fun tri(a: Int, b: Int, c: Int, ox: Float, oy: Float, oz: Float, decal: Boolean = false) {
        val n = cross(a, b, c)
        if (n[0] * n[0] + n[1] * n[1] + n[2] * n[2] < 1e-14f) return
        val list = if (decal) decals else body
        if (n[0] * ox + n[1] * oy + n[2] * oz >= 0) { list += a; list += b; list += c } else { list += a; list += c; list += b }
    }
    fun quad(a: Int, b: Int, c: Int, d: Int, ox: Float, oy: Float, oz: Float, decal: Boolean = false) { tri(a, b, c, ox, oy, oz, decal); tri(a, c, d, ox, oy, oz, decal) }

    fun line(a: Int, b: Int, t: Trace) { if (a != b) { lines += a; lines += b; traces += t.ordinal.toByte() } }
    fun path(ids: List<Int>, t: Trace, closed: Boolean = false) {
        for (i in 1 until ids.size) line(ids[i - 1], ids[i], t)
        if (closed && ids.size > 2) line(ids.last(), ids.first(), t)
    }

    private fun cross(a: Int, b: Int, c: Int): FloatArray {
        val ux = x(b) - x(a); val uy = y(b) - y(a); val uz = z(b) - z(a); val vx = x(c) - x(a); val vy = y(c) - y(a); val vz = z(c) - z(a)
        return floatArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
    }

    fun build(length: Float, moto: Boolean = false, openTop: Boolean = false): HoloMesh {
        for (list in listOf(body, decals)) for (t in list.indices step 3) {
            val n = cross(list[t], list[t + 1], list[t + 2])
            for (k in 0..2) { val v = list[t + k]; if (!fixed[v]) for (q in 0..2) nrm[v * 3 + q] = nrm[v * 3 + q] + n[q] }
        }
        for (v in fixed.indices) if (!fixed[v]) {
            val l = sqrt(nrm[v * 3] * nrm[v * 3] + nrm[v * 3 + 1] * nrm[v * 3 + 1] + nrm[v * 3 + 2] * nrm[v * 3 + 2])
            if (l > 1e-9f) for (q in 0..2) nrm[v * 3 + q] = nrm[v * 3 + q] / l else nrm[v * 3 + 1] = 1f
        }
        // Aristas compartidas por dos caras del volumen
        val seen = HashMap<Int, Int>(body.size); val e = ArrayList<Int>(body.size); val f = ArrayList<Int>(body.size)
        for (t in 0 until body.size / 3) for (k in 0..2) {
            val a = body[t * 3 + k]; val b = body[t * 3 + (k + 1) % 3]
            val key = minOf(a, b) * 40000 + maxOf(a, b)
            val other = seen.put(key, t) ?: continue
            e += a; e += b; f += other; f += t
        }
        fun shorts(l: List<Int>) = ShortArray(l.size) { l[it].toShort() }
        return HoloMesh(xyz.toFloatArray(), nrm.toFloatArray(), skin.toByteArray(), shorts(body), shorts(decals), shorts(lines), traces.toByteArray(), shorts(e), f.toIntArray(), length, moto, openTop, wheels.toIntArray())
    }
}

/**
 * Levanta la maqueta de cada vehículo a partir de su [CarDesign]: el perfil lateral de su generación se
 * extiende a lo ancho con la carrocería abombada, la cabina más estrecha que las puertas y las esquinas
 * redondeadas. Es una aproximación: de la trasera y el frontal solo se conocen las proporciones y la época.
 */
internal object HoloMeshes {
    private val cache = object : LinkedHashMap<CarDesign, HoloMesh>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CarDesign, HoloMesh>?) = size > 12
    }

    fun ready(d: CarDesign): HoloMesh? = synchronized(cache) { cache[d] }

    /** La primera vez hay que calcularla entera: mejor en segundo plano. */
    fun of(d: CarDesign): HoloMesh {
        ready(d)?.let { return it }
        val mesh = if (d.body == BodyStyle.MOTO) moto() else CarModel(d, CarDesigns.geometry(d)).build()
        synchronized(cache) { cache[d] = mesh }
        return mesh
    }

    /** Ancho sin retrovisores: los coches han ido engordando con los años. */
    internal fun widthOf(d: CarDesign): Float {
        val now = when (d.body) {
            BodyStyle.MICRO -> 1.66f; BodyStyle.HATCHBACK -> 1.80f; BodyStyle.SEDAN, BodyStyle.ESTATE -> 1.85f
            BodyStyle.SUV -> 1.87f; BodyStyle.OFFROAD -> 1.92f; BodyStyle.COUPE -> 1.86f; BodyStyle.CONVERTIBLE -> 1.82f
            BodyStyle.MPV -> 1.84f; BodyStyle.VAN -> 1.95f; BodyStyle.PICKUP -> 1.88f; BodyStyle.MOTO -> 0.8f
        }
        val t = ((d.styleYear - 1970) / 50f).coerceIn(0f, 1f)
        return minOf(now * (0.88f + 0.12f * t), d.lengthM * 0.46f)
    }

    /** Radios de la llanta: ángulo y radio (0..1) de cada extremo. */
    private fun spokes(style: WheelStyle): List<FloatArray> = buildList {
        fun ray(a0: Float, r0: Float, a1: Float, r1: Float) { add(floatArrayOf(a0, r0, a1, r1)) }
        when (style) {
            WheelStyle.FIVE -> repeat(5) { ray(it * 72f - 4f, 0.12f, it * 72f - 6f, 1f); ray(it * 72f + 4f, 0.12f, it * 72f + 6f, 1f) }
            WheelStyle.SPLIT_FIVE -> repeat(5) { ray(it * 72f, 0.12f, it * 72f - 8f, 1f); ray(it * 72f, 0.12f, it * 72f + 8f, 1f) }
            WheelStyle.DOUBLE_FIVE -> repeat(5) { ray(it * 72f - 9f, 0.15f, it * 72f - 9f, 1f); ray(it * 72f + 9f, 0.15f, it * 72f + 9f, 1f) }
            WheelStyle.MULTI -> repeat(10) { ray(it * 36f, 0.12f, it * 36f, 1f) }
            WheelStyle.Y_SPOKE -> repeat(5) { val a = it * 72f; ray(a, 0.12f, a, 0.55f); ray(a, 0.55f, a - 13f, 1f); ray(a, 0.55f, a + 13f, 1f) }
            WheelStyle.TURBINE -> repeat(8) { val a = it * 45f; ray(a, 0.15f, a + 18f, 0.55f); ray(a + 18f, 0.55f, a + 38f, 1f) }
            WheelStyle.AERO -> repeat(4) { ray(it * 90f, 0.5f, it * 90f, 0.9f) }
            WheelStyle.MESH -> repeat(12) { ray(it * 30f, 0.12f, it * 30f + 15f, 1f); ray(it * 30f, 0.12f, it * 30f - 15f, 1f) }
            WheelStyle.STEEL -> repeat(6) { ray(it * 60f - 9f, 0.6f, it * 60f + 9f, 0.6f) }
        }
    }

    /** Rueda completa con su banda de rodadura; [outer] = cara que se ve (z) e [inner] = cara opuesta. */
    private fun MeshBuilder.wheel(x: Float, y: Float, r: Float, outer: Float, inner: Float, style: WheelStyle, bothSides: Boolean) {
        val n = 24
        fun ring(z: Float, k: Float, side: Float, s: Skin) = List(n) { i -> val a = i * 2 * PI.toFloat() / n; vertex(x + cos(a) * r * k, y + sin(a) * r * k, z, s, 0f, 0f, side) }
        fun tread(z: Float) = List(n) { i -> val a = i * 2 * PI.toFloat() / n; vertex(x + cos(a) * r, y + sin(a) * r, z, Skin.TYRE, cos(a), sin(a), 0f) }
        val a = tread(outer); val b = tread(inner)
        for (i in 0 until n) { val j = (i + 1) % n; val m = (i + 0.5f) * 2 * PI.toFloat() / n; quad(a[i], a[j], b[j], b[i], cos(m), sin(m), 0f) }
        path(b, Trace.GRID, true)
        for (face in if (bothSides) listOf(outer, inner) else listOf(outer)) {
            val side = if ((face == outer) == (outer > inner)) 1f else -1f
            val hub = vertex(x, y, face, Skin.TYRE, 0f, 0f, side)
            val rim = ring(face, 1f, side, Skin.TYRE)
            for (i in 0 until n) tri(hub, rim[i], rim[(i + 1) % n], 0f, 0f, side, decal = true)
            path(rim, Trace.STRONG, true)
            path(ring(face, 0.66f, side, Skin.TYRE), Trace.FEATURE, true)
            path(ring(face, 0.10f, side, Skin.TYRE).filterIndexed { i, _ -> i % 3 == 0 }, Trace.FEATURE, true)
            for (s in spokes(style)) {
                fun at(deg: Float, k: Float) = vertex(x + cos(deg * HoloCamera.RAD) * r * 0.66f * k, y + sin(deg * HoloCamera.RAD) * r * 0.66f * k, face, Skin.TYRE, 0f, 0f, side)
                line(at(s[0], s[1]), at(s[2], s[3]), Trace.FEATURE)
            }
        }
    }

    // ------------------------------------------------------------------------- Coche

    private class CarModel(private val d: CarDesign, private val g: CarGeometry) {
        private val b = MeshBuilder()
        private val open = d.rear == RearShape.OPEN
        private val boxy = d.body == BodyStyle.VAN || d.body == BodyStyle.OFFROAD || d.has("box")
        private val gc = g.floorY; private val yb = g.beltY; private val r = g.wheelRadius; private val arch = r * 1.17f
        private val half = widthOf(d) / 2
        /** El volumen empieza y acaba un poco dentro del perfil: ahí se cierran las tapas delantera y trasera. */
        private val x0 = 0.02f; private val x1 = g.maxX - 0.02f
        private val outline = if (open) g.body.filter { it.y <= yb + 0.12f } else g.body
        private val lean = when { d.body == BodyStyle.VAN || d.body == BodyStyle.OFFROAD -> 0.10f; d.body == BodyStyle.SUV || d.body == BodyStyle.MPV -> 0.26f; boxy -> 0.24f; else -> 0.36f }

        private fun span(x: Float, highest: Boolean): Float {
            var best = if (highest) -1e9f else 1e9f
            for (i in outline.indices) {
                val p = outline[i]; val q = outline[(i + 1) % outline.size]
                if (x < minOf(p.x, q.x) - 1e-4f || x > maxOf(p.x, q.x) + 1e-4f) continue
                val y = if (abs(q.x - p.x) < 1e-4f) (if (highest) maxOf(p.y, q.y) else minOf(p.y, q.y)) else p.y + (q.y - p.y) * ((x - p.x) / (q.x - p.x)).coerceIn(0f, 1f)
                best = if (highest) maxOf(best, y) else minOf(best, y)
            }
            return best
        }
        /** Perfil superior, con las aristas del dibujo un poco suavizadas. */
        private fun top(x: Float): Float { var s = 0f; for (i in -2..2) s += span((x + i * 0.022f).coerceIn(x0, x1), true); return s / 5 }
        private fun bottom(x: Float): Float {
            var y = span(x.coerceIn(x0, x1), false)
            for (w in g.wheels) { val dx = abs(x - w.x); if (dx < arch) y = maxOf(y, r + sqrt(arch * arch - dx * dx)) }
            return y
        }
        /** Medio ancho visto desde arriba: esquinas redondeadas y aletas algo más anchas sobre las ruedas. */
        private fun plan(x: Float): Float {
            val soft = if (boxy) 0.45f else 1f
            fun corner(e: Float, reach: Float, cut: Float) = if (e >= reach) 0f else cut * soft * (1 - e / reach).coerceIn(0f, 1f).pow(2.3f)
            var f = 1f - corner(x1 - x, 0.75f, 0.26f) - corner(x - x0, 0.55f, 0.17f)
            for (w in g.wheels) { val k = 1 - abs(x - w.x) / (arch * 1.7f); if (k > 0) f += 0.018f * k * (2 - k) }
            return half * 0.98f * f
        }
        /** Costado abombado: se mete hacia los bajos y hacia la línea de ventanillas. */
        private fun bulge(u: Float): Float = when {
            u < 0.15f -> 0.90f + 0.07f * (u / 0.15f); u < 0.5f -> 0.97f + 0.03f * ((u - 0.15f) / 0.35f)
            u < 0.8f -> 1f - 0.015f * ((u - 0.5f) / 0.3f); else -> 0.985f - 0.05f * ((u - 0.8f) / 0.2f)
        }

        private val sec = FloatArray(K * 2)
        /** Media sección en [x]: puntos (z, y) desde los bajos hasta el centro del techo. */
        private fun section(x: Float): FloatArray {
            val t = top(x); val lo = minOf(bottom(x), t - 0.06f); val s = minOf(yb, t - 0.02f).coerceAtLeast(lo + 0.03f); val w = plan(x)
            for (i in 0 until SIDE) { val y = lo + (s - lo) * (i / (SIDE - 1f)); sec[i * 2] = w * bulge(((y - gc) / (s - gc)).coerceIn(0f, 1f)); sec[i * 2 + 1] = y }
            val h = (t - s).coerceAtLeast(0f); val zs = w * 0.925f
            val ye = t - minOf(0.055f, h * 0.3f); val ze = (zs - (ye - s) * lean).coerceAtLeast(w * 0.5f)
            sec[SIDE * 2] = (zs + ze) / 2 + 0.008f; sec[SIDE * 2 + 1] = (s + ye) / 2
            sec[(SIDE + 1) * 2] = ze; sec[(SIDE + 1) * 2 + 1] = ye
            val crown = t - ye
            sec[(SIDE + 2) * 2] = ze * 0.84f; sec[(SIDE + 2) * 2 + 1] = ye + crown * 0.72f
            sec[(SIDE + 3) * 2] = ze * 0.45f; sec[(SIDE + 3) * 2 + 1] = ye + crown * 0.95f
            sec[(SIDE + 4) * 2] = 0f; sec[(SIDE + 4) * 2 + 1] = t
            return sec
        }
        /** Medio ancho de la carrocería a la altura [y]. */
        private fun sideZ(x: Float, y: Float): Float {
            val p = section(x.coerceIn(x0, x1)); val last = SIDE + 1
            if (y <= p[1]) return p[0]
            for (i in 1..last) if (y <= p[i * 2 + 1]) { val a = p[i * 2 - 1]; val k = (y - a) / (p[i * 2 + 1] - a).coerceAtLeast(1e-5f); return p[i * 2 - 2] + (p[i * 2] - p[i * 2 - 2]) * k }
            return p[last * 2]
        }

        /** Punto pegado al costado ([side] = ±1), con la normal de la chapa en ese sitio. */
        private fun onSide(at: Offset, side: Float, skin: Skin, lift: Float = 0.007f): Int {
            // Nada del costado asoma por encima del canto del techo (en un monovolumen el parabrisas baja muy tendido)
            val p = Offset(at.x, minOf(at.y, section(at.x.coerceIn(x0, x1))[(SIDE + 1) * 2 + 1]))
            val z = sideZ(p.x, p.y); val e = 0.03f
            val nx = -(sideZ(p.x + e, p.y) - sideZ(p.x - e, p.y)) / (2 * e); val ny = -(sideZ(p.x, p.y + e) - sideZ(p.x, p.y - e)) / (2 * e)
            return b.vertex(p.x, p.y, (z + lift) * side, skin, nx.coerceIn(-1f, 1f), ny.coerceIn(-1f, 1f), side)
        }
        private fun fine(points: List<Offset>, closed: Boolean, step: Float = 0.14f): List<Offset> = buildList {
            val n = if (closed) points.size else points.size - 1
            for (i in 0 until n) { val p = points[i]; val q = points[(i + 1) % points.size]; val k = maxOf(1, (hypot(q.x - p.x, q.y - p.y) / step).toInt()); for (j in 0 until k) add(p + (q - p) * (j / k.toFloat())) }
            if (!closed) add(points.last())
        }
        private fun sideLine(points: List<Offset>, t: Trace) { val f = fine(points, false); for (s in SIDES) b.path(f.map { onSide(it, s, Skin.BODY) }, t) }
        private fun sideShape(points: List<Offset>, skin: Skin, t: Trace) {
            if (points.size < 3) return
            val f = fine(points, true); val mid = Offset(points.sumOf { it.x.toDouble() }.toFloat() / points.size, points.sumOf { it.y.toDouble() }.toFloat() / points.size)
            for (s in SIDES) {
                val hub = onSide(mid, s, skin); val ring = f.map { onSide(it, s, skin) }
                for (i in ring.indices) b.tri(hub, ring[i], ring[(i + 1) % ring.size], 0f, 0f, s, decal = true)
                b.path(ring, t, true)
            }
        }

        /** Lámina en el frontal ([front]) o la trasera: puntos (z, y). Con [twin], también la simétrica. */
        private fun endShape(front: Boolean, zy: List<Offset>, skin: Skin?, t: Trace, twin: Boolean = false) {
            val dir = if (front) 1f else -1f; val x = if (front) x1 + 0.012f else x0 - 0.012f
            for (s in if (twin) SIDES else SIDES.take(1)) {
                val ring = zy.map { b.vertex(x, it.y, it.x * s, skin ?: Skin.BODY, dir, 0f, 0f) }
                if (skin != null) for (i in 2 until ring.size) b.tri(ring[0], ring[i - 1], ring[i], dir, 0f, 0f, decal = true)
                b.path(ring, t, ring.size > 2)
            }
        }
        private fun box(z0: Float, y0: Float, z1: Float, y1: Float) = listOf(Offset(z0, y0), Offset(z1, y0), Offset(z1, y1), Offset(z0, y1))
        private fun disc(z: Float, y: Float, rad: Float) = List(14) { val a = it * 2 * PI.toFloat() / 14; Offset(z + cos(a) * rad, y + sin(a) * rad) }

        fun build(): HoloMesh {
            val xs = stations(); val rows = xs.map { hull(it) }
            loft(xs, rows)
            glass(xs)
            g.windows.forEach { sideShape(it, Skin.GLASS, Trace.FEATURE) }
            g.doorLines.forEach { (p, q) -> sideLine(listOf(p, q), Trace.FEATURE) }
            g.creases.forEach { sideLine(it, Trace.FEATURE) }
            g.handles.forEach { (p, q) -> sideLine(listOf(p, q), Trace.STRONG) }
            g.sill?.let { (p, q) -> sideLine(listOf(p, q), Trace.GRID) }
            sideShape(g.headlight.map { it.copy(x = minOf(it.x, x1)) }, Skin.HEAD, Trace.HEAD)
            g.drl?.let { (p, q) -> sideLine(listOf(p, q), Trace.HEAD) }
            sideShape(g.taillight.map { it.copy(x = maxOf(it.x, x0)) }, Skin.TAIL, Trace.TAIL)
            nose(); tail(); mirrors(); if (open) cockpit() else roofGear()
            if (d.rear == RearShape.BED) well(0.10f, g.roofRearX - 0.20f, 0.88f)
            val style = g.signature?.wheel ?: WheelStyle.FIVE
            for (w in g.wheels) for (s in SIDES) { 
                val face = plan(w.x) * 0.985f
                b.wheels += b.count; b.wheel(w.x, r, r, face * s, (face - 0.21f) * s, style, false)
                b.wheels += b.count; arch(w.x, (face - 0.012f) * s, s); b.wheels += b.count
            }
            g.spareWheel?.let { (c, rad) -> spare(c.y, rad) }
            return b.build(g.maxX, openTop = open || d.rear == RearShape.BED)
        }

        /** Fondo del paso de rueda: sin él se vería el vacío entre el neumático y la aleta. */
        private fun arch(x: Float, z: Float, s: Float) {
            val n = 16
            fun ring(k: Float) = List(n + 1) { val a = (-12f + 204f * it / n) * HoloCamera.RAD; b.vertex(x + cos(a) * k, r + sin(a) * k, z, Skin.TYRE, 0f, 0f, s) }
            val inner = ring(r * 0.97f); val outer = ring(arch * 1.02f)
            for (i in 0 until n) b.quad(inner[i], outer[i], outer[i + 1], inner[i + 1], 0f, 0f, s, decal = true)
        }

        /** Cortes a lo largo del coche: repartidos y, además, justo donde cambia la forma. */
        private fun stations(): List<Float> {
            val all = ArrayList<Float>()
            for (i in 0..34) all += x0 + (x1 - x0) * i / 34f
            for (p in outline) if (p.x in x0..x1) all += p.x
            for (w in g.wheels) for (k in floatArrayOf(-1.03f, -1f, -0.92f, -0.72f, -0.4f, 0f, 0.4f, 0.72f, 0.92f, 1f, 1.03f)) all += w.x + arch * k
            val exact = g.wheels.flatMap { w -> listOf(w.x - arch * 1.03f, w.x - arch, w.x + arch, w.x + arch * 1.03f) } + x0 + x1
            fun isExact(x: Float) = exact.any { abs(it - x) < 1e-3f }
            val out = ArrayList<Float>()
            for (x in all.filter { it in x0..x1 }.sorted()) {
                val last = out.lastOrNull()
                if (last == null || x - last > 0.032f) out += x
                else if (isExact(x) && x - last > 2e-3f) { if (!isExact(last)) out[out.lastIndex] = x else out += x }
            }
            if (out.last() != x1) out[out.lastIndex] = x1
            return out
        }

        /** Un corte entero, de los bajos de un lado a los del otro pasando por el techo. */
        private fun hull(x: Float): IntArray {
            val p = section(x).copyOf()
            return IntArray(RING) { i -> val k = if (i < K) i else RING - 1 - i; val s = if (i < K) 1f else -1f; b.vertex(x, p[k * 2 + 1], p[k * 2] * s) }
        }

        private fun loft(xs: List<Float>, rows: List<IntArray>) {
            for (i in 1 until rows.size) for (j in 1 until RING) {
                val side = if (j < K) 1f else -1f; val roof = (minOf(j, RING - j) >= SIDE + 1)
                b.quad(rows[i - 1][j - 1], rows[i][j - 1], rows[i][j], rows[i - 1][j], 0f, if (roof) 1f else 0.02f, if (roof) 0f else side)
            }
            // Tapas de morro y zaga, con su propio borde para que la arista quede viva
            for ((row, dir) in listOf(rows.first() to -1f, rows.last() to 1f)) {
                val rim = row.map { b.vertex(b.x(it), b.y(it), b.z(it), Skin.BODY, dir, 0f, 0f) }
                for (j in 1 until K) b.quad(rim[j - 1], rim[j], rim[RING - 1 - j], rim[RING - j], dir, 0f, 0f)
                b.path(rim, Trace.FEATURE, true)
            }
            // Líneas a lo largo: bajos y pasos de rueda, cintura y canto del techo; el resto, malla tenue
            for (i in 1 until rows.size) for (j in 0 until RING) {
                val k = minOf(j, RING - 1 - j)
                val cabin = top((xs[i - 1] + xs[i]) / 2) - yb > 0.12f
                val t = when { k == 0 -> Trace.FEATURE; k == SIDE - 1 -> if (cabin) Trace.FEATURE else Trace.GRID; k == SIDE + 1 -> if (cabin) Trace.FEATURE else null; k == 2 || k == K - 1 -> Trace.GRID; else -> null }
                if (t != null) b.line(rows[i - 1][j], rows[i][j], t)
            }
            var last = -1f
            for (i in rows.indices) if (xs[i] - last > 0.26f) { last = xs[i]; b.path(rows[i].toList(), Trace.GRID) }
        }

        /** Parabrisas y luneta: la parte inclinada de la cabina, entre los pilares. */
        private fun glass(xs: List<Float>) {
            if (open) return
            val roof = g.roofFrontX
            pane(roof + 0.03f, g.cowlX - 0.03f)
            if (d.rear == RearShape.ENGINE || d.body == BodyStyle.VAN && d.has("panel")) return
            val base = xs.firstOrNull { top(it) > yb + 0.10f } ?: return
            if (g.roofRearX - 0.02f - base > 0.02f) pane(base, g.roofRearX - 0.02f)
        }
        /** Hueco abierto visto desde arriba (habitáculo de un descapotable, caja de una pick-up). */
        private fun well(from: Float, to: Float, wide: Float) {
            val n = 8
            val rows = List(n + 1) { i -> val x = from + (to - from) * i / n; val z = sideZ(x, yb - 0.02f) * wide; val y = top(x) + 0.012f; listOf(z, 0f, -z).map { b.vertex(x, y, it, Skin.TYRE, 0f, 1f, 0f) } }
            for (i in 1..n) for (q in 1..2) b.quad(rows[i - 1][q - 1], rows[i][q - 1], rows[i][q], rows[i - 1][q], 0f, 1f, 0f, decal = true)
            b.path(rows.map { it[0] } + rows.reversed().map { it[2] }, Trace.STRONG, true)
        }
        private fun pane(from: Float, to: Float) {
            if (to - from < 0.01f) return
            val n = 6; val rows = List(n + 1) { i ->
                val x = from + (to - from) * i / n; val p = section(x).copyOf()
                val e = 0.02f; val ny = 1f; val nx = -(top(x + e) - top(x - e)) / (2 * e)
                val l = sqrt(nx * nx + 1); val edge = SIDE + 1
                listOf(edge, edge + 1, edge + 2, edge + 3, edge + 2, edge + 1, edge).mapIndexed { q, k ->
                    val z = p[k * 2] * 0.93f * (if (q < 3) 1f else if (q == 3) 0f else -1f)
                    b.vertex(x + nx / l * 0.012f, p[k * 2 + 1] + 0.012f / l, z, Skin.GLASS, nx, ny, z * 0.25f)
                }
            }
            val slope = if (top(to) < top(from)) 1f else -1f
            for (i in 1..n) for (q in 1..6) b.quad(rows[i - 1][q - 1], rows[i][q - 1], rows[i][q], rows[i - 1][q], slope, 1f, 0f, decal = true)
            b.path(rows.first() + rows.last().reversed(), Trace.FEATURE, true)
        }

        private fun nose() {
            val hi = top(x1); val lo = bottom(x1); val h = hi - lo; val w = sideZ(x1, lo + h * 0.6f)
            val lightTop = hi - 0.02f
            when (d.headlights) {
                LightStyle.ROUND -> { val rad = minOf(0.095f, h * 0.3f); endShape(true, disc(w * 0.74f, lightTop - rad, rad), Skin.HEAD, Trace.HEAD, true) }
                LightStyle.RECT -> endShape(true, box(w * 0.95f, lightTop - 0.14f, w * 0.52f, lightTop - 0.01f), Skin.HEAD, Trace.HEAD, true)
                LightStyle.SWEPT -> endShape(true, listOf(Offset(w * 0.97f, lightTop), Offset(w * 0.97f, lightTop - 0.12f), Offset(w * 0.52f, lightTop - 0.13f), Offset(w * 0.62f, lightTop - 0.03f)), Skin.HEAD, Trace.HEAD, true)
                LightStyle.SLIM -> endShape(true, listOf(Offset(w * 0.97f, lightTop), Offset(w * 0.97f, lightTop - 0.05f), Offset(w * 0.46f, lightTop - 0.075f), Offset(w * 0.46f, lightTop - 0.045f)), Skin.HEAD, Trace.HEAD, true)
                LightStyle.POPUP -> endShape(true, box(w * 0.9f, lightTop - 0.10f, w * 0.62f, lightTop - 0.06f), Skin.HEAD, Trace.HEAD, true)
            }
            // Calandra: arriba entre los faros en los clásicos, cada vez más grande y baja en los modernos
            val electric = CarDesigns.norm(d.brand) == "tesla"
            if (!electric) {
                val old = d.styleYear < 1996
                val y1 = if (old) lightTop - 0.02f else lightTop - 0.05f; val y0 = if (old) lightTop - 0.13f else lo + h * (0.42f - 0.12f * ((d.styleYear - 1996) / 28f).coerceIn(0f, 1f))
                val z0 = w * (if (old) 0.46f else 0.40f)
                endShape(true, listOf(Offset(-z0, y1), Offset(z0, y1), Offset(z0 * 0.86f, y0), Offset(-z0 * 0.86f, y0)), Skin.TYRE, Trace.STRONG)
                for (i in 1..3) { val y = y0 + (y1 - y0) * i / 4f; val z = z0 * (0.86f + 0.14f * i / 4f); endShape(true, listOf(Offset(-z, y), Offset(z, y)), null, Trace.GRID) }
            }
            endShape(true, box(-0.26f, lo + h * 0.20f, 0.26f, lo + h * 0.20f + 0.11f), Skin.GLASS, Trace.FEATURE) // matrícula
            endShape(true, listOf(Offset(-w * 0.86f, lo + h * 0.14f), Offset(w * 0.86f, lo + h * 0.14f)), null, Trace.FEATURE)
            endShape(true, box(w * 0.88f, lo + h * 0.20f, w * 0.62f, lo + h * 0.34f), Skin.TYRE, Trace.FEATURE, true)
        }

        private fun tail() {
            val hi = top(x0); val lo = bottom(x0); val h = hi - lo; val w = sideZ(x0, lo + h * 0.6f)
            val t1 = minOf(g.taillight.maxOfOrNull { it.y } ?: hi, hi - 0.02f); val t0 = minOf(g.taillight.minOfOrNull { it.y } ?: (hi - 0.15f), t1 - 0.08f)
            if (d.has("lb")) endShape(false, box(-w * 0.96f, t1 - 0.05f, w * 0.96f, t1), Skin.TAIL, Trace.TAIL)
            else endShape(false, box(w * 0.96f, t0, w * (if (g.signature?.language?.wrapTail == true) 0.56f else 0.76f), t1), Skin.TAIL, Trace.TAIL, true)
            val plate = lo + h * 0.42f
            endShape(false, box(-0.26f, plate, 0.26f, plate + 0.11f), Skin.GLASS, Trace.FEATURE)
            endShape(false, listOf(Offset(-w * 0.95f, lo + h * 0.34f), Offset(w * 0.95f, lo + h * 0.34f)), null, Trace.FEATURE)
            endShape(false, box(-w * 0.7f, lo + 0.02f, w * 0.7f, lo + h * 0.18f), Skin.TYRE, Trace.GRID)
            if (d.rear == RearShape.BED) endShape(false, listOf(Offset(-w * 0.82f, hi - 0.03f), Offset(w * 0.82f, hi - 0.03f)), null, Trace.STRONG)
        }

        private fun mirrors() {
            if (g.mirror.size < 3) return
            for (s in SIDES) {
                val z0 = sideZ(g.mirror[0].x, yb) - 0.01f; val z1 = z0 + 0.19f
                val mid = Offset(g.mirror.sumOf { it.x.toDouble() }.toFloat() / g.mirror.size, g.mirror.sumOf { it.y.toDouble() }.toFloat() / g.mirror.size)
                val near = g.mirror.map { b.vertex(it.x, it.y, z0 * s) }; val far = g.mirror.map { b.vertex(it.x, it.y, z1 * s) }
                for (i in near.indices) { val j = (i + 1) % near.size; val m = (g.mirror[i] + g.mirror[j]) / 2f - mid; b.quad(near[i], near[j], far[j], far[i], m.x, m.y, 0f) }
                for (i in 2 until far.size) b.tri(far[0], far[i - 1], far[i], 0f, 0f, s)
                b.path(far, Trace.FEATURE, true)
                b.line(near[0], far[0], Trace.FEATURE); b.line(near.last(), far.last(), Trace.FEATURE)
            }
        }

        /** Barras de techo, alerones y molduras que el perfil ya trae dibujados. */
        private fun roofGear() {
            for ((p, q) in g.extras) {
                val above = maxOf(p.y, q.y) > top(((p.x + q.x) / 2).coerceIn(x0, x1)) - 0.03f
                if (!above) { sideLine(listOf(p, q), Trace.FEATURE); continue }
                val wing = d.has("wing") && p.x < g.maxX * 0.25f
                val z = if (wing) plan(0.3f) * 0.82f else sideZ(g.roofFrontX, g.maxY) * 0.95f
                val ends = SIDES.map { s -> b.vertex(p.x, p.y, z * s, Skin.BODY, 0f, 1f, 0f) to b.vertex(q.x, q.y, z * s, Skin.BODY, 0f, 1f, 0f) }
                ends.forEach { (u, v) -> b.line(u, v, Trace.STRONG) }
                val rail = d.has("rr") && !wing && abs(p.y - q.y) < 0.001f && p.y > g.maxY - 0.03f
                if (rail) for ((u, v) in ends) for (e in listOf(u, v)) b.line(e, b.vertex(b.x(e), b.y(e) - 0.05f, b.z(e), Skin.BODY, 0f, 1f, 0f), Trace.FEATURE)
                else if (!wing || abs(p.y - q.y) < 0.001f) { b.line(ends[0].first, ends[1].first, Trace.STRONG); b.line(ends[0].second, ends[1].second, Trace.STRONG) }
            }
        }

        /** Descapotable: marco del parabrisas, asientos y arcos. */
        private fun cockpit() {
            well((g.cowlX - (if (g.maxX > 4.3f && !d.threeDoor) 1.9f else 1.35f)).coerceAtLeast(0.6f), g.cowlX - 0.12f, 0.84f)
            val zb = sideZ(g.cowlX, yb) * 0.9f; val hi = g.maxY - 0.015f; val fx = g.roofFrontX
            for (dir in listOf(1f, -1f)) {
                val f = listOf(b.vertex(g.cowlX - 0.05f, yb + 0.04f, zb, Skin.GLASS, dir, 0.5f * dir, 0f), b.vertex(fx, hi, zb * 0.84f, Skin.GLASS, dir, 0.5f * dir, 0f), b.vertex(fx, hi, -zb * 0.84f, Skin.GLASS, dir, 0.5f * dir, 0f), b.vertex(g.cowlX - 0.05f, yb + 0.04f, -zb, Skin.GLASS, dir, 0.5f * dir, 0f))
                b.quad(f[0], f[1], f[2], f[3], dir, 0.5f * dir, 0f, decal = true)
                b.path(f, Trace.STRONG, true)
            }
            for (s in SIDES) {
                val x = g.cowlX - 1.02f; val z = half * 0.42f * s
                fun p(dx: Float, y: Float, dz: Float) = b.vertex(x + dx, yb + y, z + dz, Skin.BODY, 0f, 1f, 0f)
                b.path(listOf(p(0.05f, -0.02f, -0.22f), p(-0.03f, 0.24f, -0.20f), p(-0.05f, 0.33f, -0.11f), p(-0.05f, 0.33f, 0.11f), p(-0.03f, 0.24f, 0.20f), p(0.05f, -0.02f, 0.22f)), Trace.FEATURE)
            }
        }

        private fun spare(y: Float, rad: Float) {
            val zs = 0f; val xo = x0 - 0.17f
            fun ring(x: Float, k: Float) = List(20) { val a = it * 2 * PI.toFloat() / 20; b.vertex(x, y + sin(a) * rad * k, zs + cos(a) * rad * k, Skin.TYRE, -1f, 0f, 0f) }
            val out = ring(xo, 1f); val hub = b.vertex(xo, y, zs, Skin.TYRE, -1f, 0f, 0f)
            for (i in out.indices) b.tri(hub, out[i], out[(i + 1) % out.size], -1f, 0f, 0f, decal = true)
            fun tread(x: Float) = List(20) { val a = it * 2 * PI.toFloat() / 20; b.vertex(x, y + sin(a) * rad, zs + cos(a) * rad, Skin.TYRE, 0f, sin(a), cos(a)) }
            val a = tread(xo); val c = tread(x0)
            for (i in a.indices) { val j = (i + 1) % a.size; val m = (i + 0.5f) * 2 * PI.toFloat() / 20; b.quad(a[i], a[j], c[j], c[i], 0f, sin(m), cos(m)) }
            b.path(out, Trace.STRONG, true); b.path(ring(xo - 0.004f, 0.6f), Trace.FEATURE, true)
        }

        private companion object {
            /** Puntos del costado (de los bajos a la cintura) y de media sección completa. */
            const val SIDE = 7
            const val K = SIDE + 5
            const val RING = K * 2 - 1
            val SIDES = floatArrayOf(1f, -1f).toList()
        }
    }

    // ------------------------------------------------------------------------- Moto

    /** Moto naked orientativa, la misma que se dibujaba de perfil, ahora con volumen. */
    private fun moto(): HoloMesh {
        val b = MeshBuilder(); val r = 0.30f
        /** Volumen hecho de óvalos seguidos: (x, y, medio alto, medio ancho). */
        fun blob(t: Trace, vararg s: FloatArray) {
            val n = 14
            val rows = s.map { q -> IntArray(n) { i -> val a = i * 2 * PI.toFloat() / n; b.vertex(q[0], q[1] + sin(a) * q[2], cos(a) * q[3]) } }
            for (i in 1 until rows.size) for (j in 0 until n) { val k = (j + 1) % n; val a = (j + 0.5f) * 2 * PI.toFloat() / n; b.quad(rows[i - 1][j], rows[i][j], rows[i][k], rows[i - 1][k], 0f, sin(a), cos(a)) }
            for ((row, q, dir) in listOf(Triple(rows.first(), s.first(), -1f), Triple(rows.last(), s.last(), 1f))) { val c = b.vertex(q[0], q[1], 0f); for (j in 0 until n) b.tri(c, row[j], row[(j + 1) % n], dir, 0f, 0f) }
            for (i in rows.indices) b.path(rows[i].toList(), if (i == 0 || i == rows.lastIndex) t else Trace.GRID, true)
            for (i in 1 until rows.size) for (j in intArrayOf(0, 3, 7, 11)) b.line(rows[i - 1][j], rows[i][j], if (j == 0 || j == 7) t else Trace.GRID)
        }
        fun tube(z: Float, t: Trace, p: List<Offset>) { val ids = p.map { b.vertex(it.x, it.y, z, Skin.BODY, 0f, 0.4f, if (z == 0f) 0f else z) }; b.path(ids, t) }

        b.wheel(r, r, r, 0.09f, -0.09f, WheelStyle.SPLIT_FIVE, true)
        b.wheel(1.60f, r, r, 0.06f, -0.06f, WheelStyle.SPLIT_FIVE, true)
        blob(Trace.FEATURE, floatArrayOf(0.74f, 0.84f, 0.05f, 0.09f), floatArrayOf(0.84f, 0.90f, 0.10f, 0.14f), floatArrayOf(1.00f, 0.93f, 0.13f, 0.18f), floatArrayOf(1.16f, 0.93f, 0.12f, 0.17f), floatArrayOf(1.28f, 0.90f, 0.07f, 0.09f)) // depósito
        blob(Trace.FEATURE, floatArrayOf(0.08f, 0.93f, 0.02f, 0.04f), floatArrayOf(0.26f, 0.88f, 0.05f, 0.10f), floatArrayOf(0.52f, 0.82f, 0.05f, 0.14f), floatArrayOf(0.78f, 0.82f, 0.05f, 0.11f)) // asiento y colín
        blob(Trace.GRID, floatArrayOf(0.70f, 0.50f, 0.14f, 0.12f), floatArrayOf(0.84f, 0.50f, 0.22f, 0.18f), floatArrayOf(1.04f, 0.52f, 0.22f, 0.18f), floatArrayOf(1.18f, 0.56f, 0.13f, 0.12f)) // motor
        blob(Trace.FEATURE, floatArrayOf(1.30f, 0.92f, 0.06f, 0.06f), floatArrayOf(1.38f, 0.92f, 0.09f, 0.09f), floatArrayOf(1.43f, 0.92f, 0.085f, 0.085f)) // faro
        val lens = List(14) { val a = it * 2 * PI.toFloat() / 14; b.vertex(1.437f, 0.92f + sin(a) * 0.07f, cos(a) * 0.07f, Skin.HEAD, 1f, 0f, 0f) }
        for (i in 2 until lens.size) b.tri(lens[0], lens[i - 1], lens[i], 1f, 0f, 0f, decal = true)
        b.path(lens, Trace.HEAD, true)
        val stop = listOf(b.vertex(0.07f, 0.945f, 0.04f, Skin.TAIL, -1f, 0f, 0f), b.vertex(0.07f, 0.945f, -0.04f, Skin.TAIL, -1f, 0f, 0f), b.vertex(0.07f, 0.915f, -0.04f, Skin.TAIL, -1f, 0f, 0f), b.vertex(0.07f, 0.915f, 0.04f, Skin.TAIL, -1f, 0f, 0f))
        b.quad(stop[0], stop[1], stop[2], stop[3], -1f, 0f, 0f, decal = true); b.path(stop, Trace.TAIL, true)
        for (s in floatArrayOf(1f, -1f)) {
            tube(0.105f * s, Trace.STRONG, listOf(Offset(1.60f, r), Offset(1.30f, 1.00f))) // horquilla
            tube(0.115f * s, Trace.STRONG, listOf(Offset(r, r), Offset(0.78f, 0.44f))) // basculante
            tube(0.10f * s, Trace.FEATURE, listOf(Offset(1.24f, 0.90f), Offset(0.80f, 0.62f), Offset(0.72f, 0.34f), Offset(1.06f, 0.29f), Offset(1.22f, 0.86f))) // bastidor
            tube(0.11f * s, Trace.FEATURE, listOf(Offset(0.72f, 0.58f), Offset(0.24f, 0.86f)))
            val bar = listOf(Offset(0f, 1.03f) to 1.28f, Offset(0.16f, 1.09f) to 1.26f, Offset(0.38f, 1.10f) to 1.14f).map { (zy, x) -> b.vertex(x, zy.y, zy.x * s, Skin.BODY, 0f, 1f, 0f) }
            b.path(bar, Trace.STRONG)
            val stalk = b.vertex(1.16f, 1.10f, 0.30f * s, Skin.BODY, 0f, 1f, 0f)
            val glass = List(8) { val a = it * 2 * PI.toFloat() / 8; b.vertex(1.13f, 1.23f + sin(a) * 0.035f, 0.36f * s + cos(a) * 0.055f, Skin.GLASS, -1f, 0f, 0f) }
            b.line(stalk, glass[6], Trace.FEATURE); b.path(glass, Trace.FEATURE, true)
        }
        // Escape, solo por su lado derecho
        val pipe = listOf(Offset(1.12f, 0.42f), Offset(1.00f, 0.24f), Offset(0.66f, 0.26f)); tube(0.16f, Trace.FEATURE, pipe)
        tube(0.19f, Trace.STRONG, listOf(Offset(0.66f, 0.22f), Offset(0.24f, 0.40f), Offset(0.22f, 0.48f), Offset(0.64f, 0.31f), Offset(0.66f, 0.22f)))
        return b.build(1.9f, moto = true)
    }
}
