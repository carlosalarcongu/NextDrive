package com.carlosalarcongu.nextdrive.ui

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Foto con relieve: una rejilla de puntos 3D que, vista desde [yaw] y [pitch] (el sitio desde el que se hizo la
 * foto), reproduce la foto tal cual y, al mover la cámara, separa el morro, las ruedas y el techo. La profundidad
 * sale de la maqueta del propio coche, por eso foto y maqueta coinciden y se puede pasar de una a otra girando.
 */
internal class HoloRelief(
    val points: FloatArray, val yaw: Float, val pitch: Float,
    /** Píxeles de la foto por metro y dónde cae en ella el centro de la maqueta, en fracción del ancho y del alto. */
    val pixelsPerMeter: Float, val pixelsWide: Float, val originX: Float, val originY: Float,
    /** Parecido entre la silueta de la foto y la de la maqueta (0..1). */
    val match: Float,
    val flat: Boolean = false,
    /** La maqueta amoldada a la silueta de esta foto y la foto repartida sobre ella. */
    val mesh: HoloMesh? = null, val wrap: HoloWrap? = null
) {
    /** La misma foto reflejada sirve para el otro costado del coche, que es simétrico. */
    val mirrored: FloatArray by lazy { FloatArray(points.size) { if (it % 3 == 2) -points[it] else points[it] } }
    val mirrorYaw: Float get() = 180f - yaw

    fun with(mesh: HoloMesh, wrap: HoloWrap?) = HoloRelief(points, yaw, pitch, pixelsPerMeter, pixelsWide, originX, originY, match, flat, mesh, wrap)

    companion object { const val COLUMNS = 48; const val ROWS = 24 }
}

/**
 * La foto pegada sobre la maqueta: a cada vértice le toca un punto de la foto ([uv], 0..1) con más o menos fuerza
 * ([weight]) según lo bien que se viera desde la cámara. [uvTwin] y [weightTwin] son lo mismo para el costado que
 * la foto no enseña, que copia al otro porque los coches son simétricos.
 */
internal class HoloWrap(val uv: FloatArray, val weight: FloatArray, val uvTwin: FloatArray, val weightTwin: FloatArray, /** Brillo medio de la foto (0..1). */ val tone: Float) {
    fun copy() = HoloWrap(uv, weight.copyOf(), uvTwin, weightTwin.copyOf(), tone)

    /** Cuánto cubre la foto cada vértice, por un lado o por el otro. */
    val cover = FloatArray(weight.size) { maxOf(weight[it], weightTwin[it]) }
}

/** Encuentra desde dónde se hizo la foto y le da profundidad. Cálculo puro, para el segundo plano. */
internal object HoloReliefs {
    private const val MW = 64; private const val MH = 40
    private const val DW = 96; private const val DH = 48
    /** Vista de las maquetas sin foto: tres cuartos delantero, un poco desde arriba. */
    const val DEFAULT_YAW = -32f; const val DEFAULT_PITCH = 9f

    /** Fotos de fábrica cuyo contorno engaña al cálculo (encuadre torcido, coche tuneado…): su giro, visto a ojo. */
    internal val known = mapOf("mb_190" to 0f, "mb_c126" to 0f, "mb_s_w140" to 30f, "mb_cla_c118" to 0f, "mb_gle_v167" to 0f, "amarok" to 0f, "scirocco3" to -12f, "masera_mc12_04" to -54f, "smart_forfour_14" to -45f)

    /**
     * [factory] = es una foto incluida en la app; [near] = giro aproximado, si ya se conoce, con [span] grados de duda a cada lado.
     * [keep] = la maqueta ya está amoldada a otra foto del mismo coche: esta se le pega sin deformarla.
     */
    fun of(bitmap: Bitmap, mesh: HoloMesh, factory: Boolean, near: Float? = null, span: Int = 6, keep: Boolean = false): HoloRelief {
        val k = (200f / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1f)
        val w = (bitmap.width * k).toInt().coerceAtLeast(2); val h = (bitmap.height * k).toInt().coerceAtLeast(2)
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        var light = 0L; var n = 0
        for (c in px) if (c ushr 24 > 110) { light += (c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29 shr 8; n++ }
        return of(w, h, BooleanArray(w * h) { px[it] ushr 24 > 110 }, bitmap.width / w.toFloat(), mesh, factory, if (n == 0) 0.5f else light / n / 255f, near, span, keep)
    }

    /** Foto sin recortar: no hay silueta de la que sacar relieve, así que gira como una lámina. */
    fun flat(w: Int, h: Int, mesh: HoloMesh): HoloRelief {
        val cam = HoloCamera(DEFAULT_YAW, DEFAULT_PITCH, mesh); val view = Projected(mesh, cam)
        val ppm = minOf(w / view.w, h / view.h)
        val pts = FloatArray((HoloRelief.COLUMNS + 1) * (HoloRelief.ROWS + 1) * 3)
        grid { i, u, v -> cam.unproject((u - 0.5f) * w / ppm, (v - 0.5f) * h / ppm, 0f, pts, i * 3) }
        return HoloRelief(pts, DEFAULT_YAW, DEFAULT_PITCH, ppm, w.toFloat(), 0.5f, 0.5f, 0f, flat = true)
    }

    /** [inside] = máscara del coche en una foto de [w]×[h]; [scale] = píxeles reales por píxel de la máscara. */
    fun of(w: Int, h: Int, inside: BooleanArray, scale: Float, mesh: HoloMesh, factory: Boolean, tone: Float = 0.5f, near: Float? = null, span: Int = 6, keep: Boolean = false): HoloRelief {
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) for (x in 0 until w) if (inside[y * w + x]) { l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y) }
        if (r - l < 4 || b - t < 4) return flat((w * scale).toInt(), (h * scale).toInt(), mesh)
        val bw = (r - l + 1).toFloat(); val bh = (b - t + 1).toFloat()
        val mask = BooleanArray(MW * MH) { i -> inside[(t + (i / MW + 0.5f) / MH * bh).toInt().coerceAtMost(b) * w + (l + (i % MW + 0.5f) / MW * bw).toInt().coerceAtMost(r)] }
        val aspect = bw / bh
        val outline = HoloMould.outline(MW, MH) { x, y -> mask[y * MW + x] }
        // De costado las dos ruedas pisan a la misma altura; en tres cuartos, la más cercana queda más abajo
        fun lowest(from: Int, to: Int): Float { for (y in b downTo t) for (x in from..to) if (inside[y * w + x]) return y.toFloat(); return b.toFloat() }
        val third = (r - l) * 2 / 5
        val slope = (lowest(r - third, r) - lowest(l, l + third)) / bh
        val z = FloatArray(MW * MH)
        fun score(yaw: Float, pitch: Float): Float {
            val view = Projected(mesh, HoloCamera(yaw, pitch, mesh))
            view.raster(MW, MH, z)
            var both = 0; var any = 0
            for (i in z.indices) { val m = z[i] > NOTHING; if (m && mask[i]) both++; if (m || mask[i]) any++ }
            // Las ruedas dicen mucho del giro: si no caen donde las de la foto, el ángulo es otro
            var off = 0f
            if (!mesh.moto) { val p = outline.wheels(yaw); val q = HoloMould.outline(MW, MH) { x, y -> z[y * MW + x] > NOTHING }.wheels(yaw); off = if (p != null && q != null) abs(p.first - q.first) + abs(p.second - q.second) else 0.08f }
            // Casi todas las fotos enseñan el morro y se hacen de pie: la duda se resuelve a favor de eso
            val showsTail = near == null && kotlin.math.sin(HoloCamera.RAD * yaw) > 0.09f // con el lado ya sabido no hay duda
            return both / any.toFloat() - 0.75f * abs(ln(aspect / (view.w / view.h))) - (if (showsTail) 0.06f + (if (factory) (yaw - 25f).coerceAtLeast(0f) * 0.004f else 0f) else 0f) - abs(pitch - 6f) * 0.003f - (0.9f * abs(slope - view.slope)).coerceAtMost(0.09f) - (off * 0.6f).coerceAtMost(0.09f)
        }
        var best = -9f; var yaw = 0f; var pitch = 6f
        fun test(y: Float, p: Float) { val s = score(y, p); if (s > best) { best = s; yaw = y; pitch = p } }
        // Las fotos de fábrica miran todas a la derecha; alguna está hecha un poco desde atrás
        val yaws = if (near != null) (near.toInt() - span..near.toInt() + span step 6) else if (factory) (-60..48 step 6) else (-180..174 step 9)
        for (y in yaws) for (p in floatArrayOf(2f, 8f, 15f)) test(y.toFloat(), p)
        val step = if (factory) 3f else 4.5f
        val y0 = yaw; val p0 = pitch
        for (y in floatArrayOf(-step, 0f, step)) for (p in floatArrayOf(-3f, 0f, 3f)) test(y0 + y, (p0 + p).coerceIn(0f, 20f))
        val match = (best + 0.02f).coerceIn(0f, 1f)
        val shape = if (keep) mesh else HoloMould.fit(mesh, inside, w, h, l, t, r, b, yaw, pitch)
        val out = relief(w * scale, h * scale, l * scale, t * scale, bw * scale, bh * scale, shape, yaw, pitch, match)
        if (mesh.moto || match < WRAP_FROM) return out.with(shape, null)
        return out.with(shape, HoloMould.wrap(shape, inside, w, h, out, tone))
    }

    /** Lleva la profundidad de la maqueta, vista desde el mismo sitio, a la rejilla de la foto. */
    private fun relief(w: Float, h: Float, left: Float, top: Float, bw: Float, bh: Float, mesh: HoloMesh, yaw: Float, pitch: Float, match: Float): HoloRelief {
        val cam = HoloCamera(yaw, pitch, mesh); val view = Projected(mesh, cam)
        val z = FloatArray(DW * DH); view.raster(DW, DH, z)
        val depth = spread(z)
        // Si la maqueta no se parece mucho a la foto (una moto distinta, un coche raro), el relieve es más prudente
        val trust = ((match - 0.35f) / 0.35f).coerceIn(0.3f, 1f); val mean = depth.average().toFloat()
        if (trust < 1f) for (i in depth.indices) depth[i] = mean + (depth[i] - mean) * trust
        val ppm = sqrt(bw / view.w * (bh / view.h))
        val ox = left + bw / 2 - (view.x0 + view.x1) / 2 * ppm; val oy = top + bh / 2 - (view.y0 + view.y1) / 2 * ppm
        val pts = FloatArray((HoloRelief.COLUMNS + 1) * (HoloRelief.ROWS + 1) * 3)
        grid { i, u, v ->
            val px = u * w; val py = v * h
            cam.unproject((px - ox) / ppm, (py - oy) / ppm, sample(depth, (px - left) / bw * DW - 0.5f, (py - top) / bh * DH - 0.5f), pts, i * 3)
        }
        return HoloRelief(pts, yaw, pitch, ppm, w, ox / w, oy / h, match)
    }

    private inline fun grid(put: (Int, Float, Float) -> Unit) {
        var i = 0
        for (y in 0..HoloRelief.ROWS) for (x in 0..HoloRelief.COLUMNS) put(i++, x / HoloRelief.COLUMNS.toFloat(), y / HoloRelief.ROWS.toFloat())
    }

    /** Rellena lo que la maqueta no cubre con la profundidad de al lado y lo suaviza: sin saltos, la foto no se rasga. */
    internal fun spread(z: FloatArray): FloatArray {
        var a = z.copyOf()
        while (true) {
            var holes = 0; val n = a.copyOf()
            for (y in 0 until DH) for (x in 0 until DW) if (a[y * DW + x] <= NOTHING) {
                var s = 0f; var c = 0
                for (dy in -1..1) for (dx in -1..1) { val q = x + dx; val p = y + dy; if (q in 0 until DW && p in 0 until DH && a[p * DW + q] > NOTHING) { s += a[p * DW + q]; c++ } }
                if (c > 0) n[y * DW + x] = s / c else holes++
            }
            a = n
            if (holes == 0 || holes == a.size) break
        }
        // Cierra las rendijas estrechas (entre la rueda y su aleta se vería el otro lado del coche)
        fun widest(sign: Float) {
            for (step in intArrayOf(1, DW)) {
                val n = FloatArray(a.size)
                for (y in 0 until DH) for (x in 0 until DW) {
                    var m = -1e9f
                    for (d in -4..4) { val q = if (step == 1) y * DW + (x + d).coerceIn(0, DW - 1) else (y + d).coerceIn(0, DH - 1) * DW + x; m = maxOf(m, a[q] * sign) }
                    n[y * DW + x] = m * sign
                }
                a = n
            }
        }
        widest(1f); widest(-1f)
        repeat(4) {
            val n = FloatArray(a.size)
            for (y in 0 until DH) for (x in 0 until DW) { var s = 0f; for (dy in -1..1) for (dx in -1..1) s += a[(y + dy).coerceIn(0, DH - 1) * DW + (x + dx).coerceIn(0, DW - 1)]; n[y * DW + x] = s / 9 }
            a = n
        }
        return a
    }
    private fun sample(a: FloatArray, x: Float, y: Float): Float {
        val cx = x.coerceIn(0f, DW - 1.001f); val cy = y.coerceIn(0f, DH - 1.001f); val i = cx.toInt(); val j = cy.toInt(); val u = cx - i; val v = cy - j
        fun at(p: Int, q: Int) = a[q * DW + p]
        return (at(i, j) * (1 - u) + at(i + 1, j) * u) * (1 - v) + (at(i, j + 1) * (1 - u) + at(i + 1, j + 1) * u) * v
    }

    /** Por debajo de este parecido la foto no casa con la maqueta y pegarla quedaría peor que dejarla lisa. */
    private const val WRAP_FROM = 0.58f

    const val NOTHING = -1e8f

    /** La maqueta vista desde una cámara, con su recuadro. */
    class Projected(private val mesh: HoloMesh, cam: HoloCamera) {
        val xy = FloatArray(mesh.vertices * 2); val z = FloatArray(mesh.vertices)
        var x0 = 1e9f; var y0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f
        val w: Float get() = x1 - x0
        val h: Float get() = y1 - y0
        init {
            cam.project(mesh.xyz, xy, z)
            for (list in listOf(mesh.body, mesh.decals)) for (s in list) { val i = s.toInt(); x0 = minOf(x0, xy[i * 2]); x1 = maxOf(x1, xy[i * 2]); y0 = minOf(y0, xy[i * 2 + 1]); y1 = maxOf(y1, xy[i * 2 + 1]) }
        }

        /** Cuánto más abajo pisa el lado derecho que el izquierdo, en fracción del alto. */
        val slope: Float get() {
            var a = -1e9f; var b = -1e9f; val part = w * 0.4f
            for (s in mesh.decals) { val i = s.toInt(); val x = xy[i * 2]; if (x < x0 + part) a = maxOf(a, xy[i * 2 + 1]); if (x > x1 - part) b = maxOf(b, xy[i * 2 + 1]) }
            return (b - a) / h
        }

        /** Dibuja la profundidad del coche en una rejilla ajustada a su recuadro; lo de delante tapa lo de detrás. */
        fun raster(gw: Int, gh: Int, out: FloatArray) {
            out.fill(NOTHING * 10)
            val kx = gw / w; val ky = gh / h
            for (list in listOf(mesh.body, mesh.decals)) for (t in list.indices step 3) {
                val a = list[t].toInt(); val b = list[t + 1].toInt(); val c = list[t + 2].toInt()
                val ax = (xy[a * 2] - x0) * kx - 0.5f; val ay = (xy[a * 2 + 1] - y0) * ky - 0.5f; val bx = (xy[b * 2] - x0) * kx - 0.5f; val by = (xy[b * 2 + 1] - y0) * ky - 0.5f
                val cx = (xy[c * 2] - x0) * kx - 0.5f; val cy = (xy[c * 2 + 1] - y0) * ky - 0.5f
                val area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
                if (abs(area) < 1e-6f) continue
                for (y in ceil(minOf(ay, by, cy)).toInt().coerceAtLeast(0)..floor(maxOf(ay, by, cy)).toInt().coerceAtMost(gh - 1))
                    for (x in ceil(minOf(ax, bx, cx)).toInt().coerceAtLeast(0)..floor(maxOf(ax, bx, cx)).toInt().coerceAtMost(gw - 1)) {
                        val u = ((bx - x) * (cy - y) - (by - y) * (cx - x)) / area; val v = ((cx - x) * (ay - y) - (cy - y) * (ax - x)) / area; val q = 1 - u - v
                        if (u < -1e-4f || v < -1e-4f || q < -1e-4f) continue
                        val d = z[a] * u + z[b] * v + z[c] * q
                        if (d > out[y * gw + x]) out[y * gw + x] = d
                    }
            }
        }
    }
}
