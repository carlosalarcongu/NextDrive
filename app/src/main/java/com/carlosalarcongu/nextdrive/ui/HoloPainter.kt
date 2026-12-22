package com.carlosalarcongu.nextdrive.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/** Cuánto se ve la foto y cuánto la maqueta según el giro. */
internal object HoloTurn {
    /** Hasta aquí la foto con relieve aguanta sin deformarse; a partir de [GONE] solo queda la maqueta. */
    const val SOLID = 21f; const val GONE = 37f
    /** Con la foto pegada a la maqueta el relevo puede ser antes, sin llegar a estirarla. */
    const val WRAP_SOLID = 11f; const val WRAP_GONE = 25f
    /** Una moto es casi plana: su foto aguanta mucho más giro. */
    const val MOTO_SOLID = 52f; const val MOTO_GONE = 62f

    /** Ángulo entre −180 y 180. */
    fun wrap(a: Float): Float { val m = ((a % 360f) + 360f) % 360f; return if (m > 180f) m - 360f else m }
    /** Vuelta al frente por el camino más corto. */
    fun home(angle: Float): Float = Math.round(angle / 360f) * 360f

    fun photo(away: Float, solid: Float = SOLID, gone: Float = GONE): Float { val k = ((gone - abs(away)) / (gone - solid)).coerceIn(0f, 1f); return k * k * (3 - 2 * k) }

    /** Giro lento sin tocarlo, en grados por segundo: se recrea en la foto y pasa más ligero por la maqueta. */
    fun idleSpeed(photo: Float): Float = 20f - 13f * photo
}

/** Dónde se dibuja la maqueta: metros → píxeles y posición de su centro. */
internal class HoloPlace(val scale: Float, val x: Float, val y: Float)

/**
 * Pinta la maqueta y la foto con relieve. Guarda sus tablas de trabajo entre fotogramas para no pedir memoria al
 * girar; cada holograma en pantalla tiene el suyo y solo se usa desde el hilo de dibujo.
 */
internal class HoloPainter {
    private var xy = FloatArray(0); private var z = FloatArray(0); private var facing = FloatArray(0); private var screen = FloatArray(0); private var colors = IntArray(0)
    private var faces = BooleanArray(0); private var order = ShortArray(0); private val buckets = IntArray(BUCKETS + 1); private var slot = IntArray(0)
    private val segments = Array(LEVELS * TONES) { FloatArray(256) }; private val counts = IntArray(LEVELS * TONES)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
    private val photo = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private var gridXy = FloatArray(0); private var gridZ = FloatArray(0)

    /** Hasta dónde llega a cada lado de su centro lo que se proyectó en [look], en metros. */
    var left = 0f; private set
    var right = 0f; private set

    /** Proyecta la maqueta desde [cam]. */
    fun look(mesh: HoloMesh, cam: HoloCamera) {
        val n = mesh.vertices
        if (z.size < n) { xy = FloatArray(n * 2); z = FloatArray(n); facing = FloatArray(n); screen = FloatArray(n * 2); colors = IntArray(n) }
        cam.project(mesh.xyz, xy, z)
        left = 0f; right = 0f
        for (i in 0 until n) { left = minOf(left, xy[i * 2]); right = maxOf(right, xy[i * 2]) }
    }

    /** Dibuja lo que se proyectó en [look]. [power] = opacidad del conjunto. */
    fun model(canvas: Canvas, mesh: HoloMesh, cam: HoloCamera, at: HoloPlace, tint: Color, style: HoloStyle, power: Float, px: Float, wrap: HoloWrap? = null, skin: Bitmap? = null) {
        if (power <= 0.01f) return
        val n = mesh.vertices
        for (i in 0 until n) { screen[i * 2] = at.x + xy[i * 2] * at.scale; screen[i * 2 + 1] = at.y + xy[i * 2 + 1] * at.scale; facing[i] = cam.facing(mesh.normals, mesh.xyz, i) }
        val tris = mesh.body.size / 3
        if (faces.size < tris) { faces = BooleanArray(tris); order = ShortArray(maxOf(mesh.body.size, mesh.decals.size)); slot = IntArray(tris) }
        if (order.size < mesh.decals.size) order = ShortArray(mesh.decals.size)
        for (t in 0 until tris) faces[t] = front(mesh.body, t * 3)

        cover(mesh)
        // drawVertices con aceleración solo existe desde Android 10; antes queda la maqueta de líneas, que se entiende igual
        if (Build.VERSION.SDK_INT >= 29 || !canvas.isHardwareAccelerated) {
            shade(mesh, cam, tint, style, power, wrap)
            val count = sorted(mesh)
            if (count > 0) canvas.drawVertices(Canvas.VertexMode.TRIANGLES, n * 2, screen, 0, null, 0, colors, 0, order, 0, count, fill)
            if (wrap != null && skin != null) dress(canvas, mesh, cam, wrap, skin, power)
            var m = 0
            for (t in mesh.decals.indices step 3) if (front(mesh.decals, t)) { order[m++] = mesh.decals[t]; order[m++] = mesh.decals[t + 1]; order[m++] = mesh.decals[t + 2] }
            if (m > 0) canvas.drawVertices(Canvas.VertexMode.TRIANGLES, n * 2, screen, 0, null, 0, colors, 0, order, 0, m, fill)
        }
        traces(canvas, mesh, tint, style, power, px, wrap)
    }

    private fun front(list: ShortArray, t: Int): Boolean {
        val a = list[t] * 2; val b = list[t + 1] * 2; val c = list[t + 2] * 2
        // En pantalla la y va hacia abajo: lo que mira a la cámara gira en el sentido contrario
        return (screen[b] - screen[a]) * (screen[c + 1] - screen[a + 1]) - (screen[b + 1] - screen[a + 1]) * (screen[c] - screen[a]) < 0f
    }

    // ------------------------------------------------------------------------- Foto pegada a la maqueta

    private val cloth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private var clothOf: Bitmap? = null
    private var texts = Array(2) { FloatArray(0) }; private var textsOf: HoloWrap? = null

    /** Viste la maqueta: primero el costado reflejado y encima lo que la foto enseñaba de verdad. */
    private fun dress(canvas: Canvas, mesh: HoloMesh, cam: HoloCamera, wrap: HoloWrap, skin: Bitmap, power: Float) {
        if (clothOf !== skin || textsOf !== wrap) {
            cloth.shader = BitmapShader(skin, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); clothOf = skin; textsOf = wrap
            texts = Array(2) { k -> val uv = if (k == 0) wrap.uvTwin else wrap.uv; FloatArray(uv.size) { uv[it] * (if (it % 2 == 0) skin.width else skin.height) } }
            light = IntArray(mesh.vertices)
        }
        val n = mesh.vertices
        for (pass in 0..1) {
            val weight = if (pass == 0) wrap.weightTwin else wrap.weight
            for (i in 0 until n) {
                // La luz de la habitación se queda quieta mientras el coche gira: por eso se nota el volumen
                val lamp = (cam.turnX(mesh.normals, i) * -0.38f + cam.turnY(mesh.normals, i) * 0.72f + cam.turnZ(mesh.normals, i) * 0.58f).coerceIn(0f, 1f)
                val v = 0.62f + 0.42f * lamp
                light[i] = argb(weight[i] * power, v, v, v)
            }
            for (list in arrayOf(mesh.body, mesh.decals)) {
                var m = 0
                for (t in list.indices step 3) {
                    val a = list[t].toInt(); val b = list[t + 1].toInt(); val c = list[t + 2].toInt()
                    if (weight[a] + weight[b] + weight[c] < 0.02f || !front(list, t)) continue
                    // Las lunas de la maqueta van pegadas a la chapa, que ya lleva la foto; las ruedas, no
                    if (list === mesh.decals && mesh.skin[a].toInt() != TYRE) continue
                    if (buried(a, b, c)) continue
                    order[m++] = list[t]; order[m++] = list[t + 1]; order[m++] = list[t + 2]
                }
                if (m > 0) canvas.drawVertices(Canvas.VertexMode.TRIANGLES, n * 2, screen, 0, texts[pass], 0, light, 0, order, 0, m, cloth)
            }
        }
    }
    private var light = IntArray(0)
    private fun buried(a: Int, b: Int, c: Int): Boolean {
        val i = (((xy[a * 2] + xy[b * 2] + xy[c * 2]) / 3 - gx) * gkx).toInt().coerceIn(0, GW - 2); val j = (((xy[a * 2 + 1] + xy[b * 2 + 1] + xy[c * 2 + 1]) / 3 - gy) * gky).toInt().coerceIn(0, GH - 2)
        return minOf(minOf(near[j * GW + i], near[j * GW + i + 1]), minOf(near[(j + 1) * GW + i], near[(j + 1) * GW + i + 1])) > (z[a] + z[b] + z[c]) / 3 + 0.14f
    }

    /** Luz de cada vértice: una lámpara arriba a la izquierda y el filo encendido de los hologramas. */
    private fun shade(mesh: HoloMesh, cam: HoloCamera, tint: Color, style: HoloStyle, power: Float, wrap: HoloWrap?) {
        val (opaque, base) = when (style) { HoloStyle.CLASICO -> 0.80f to 0.10f; HoloStyle.CONTORNOS -> 0.34f to 0.03f; HoloStyle.SOLIDO -> 0.96f to 0.16f }
        val lit = if (style == HoloStyle.CONTORNOS) 0.18f else 0.52f
        val red = Color(0xFFFF4D6D)
        // La chapa que la foto no enseña lleva su mismo brillo, para que no se note el cambio
        val gain = if (wrap == null) 1f else 0.75f + wrap.tone * 1.1f
        for (i in 0 until mesh.vertices) {
            val f = abs(facing[i]).coerceAtMost(1f); val rim = (1 - f) * (1 - f)
            val lamp = (cam.turnX(mesh.normals, i) * -0.38f + cam.turnY(mesh.normals, i) * 0.72f + cam.turnZ(mesh.normals, i) * 0.58f).coerceIn(0f, 1f)
            val skin = mesh.skin[i].toInt()
            val s = when (skin) { GLASS -> 0.05f + 0.55f * lamp * lamp * lamp * lamp + 0.25f * rim; TYRE -> 0.07f + 0.13f * lamp + 0.12f * rim; else -> (base + lit * lamp) * gain + 0.42f * rim }
            val hot = if (skin == GLASS) 0f else ((lamp - 0.86f) * 2.2f).coerceIn(0f, 0.35f)
            var r = tint.red * s + hot; var g = tint.green * s + hot; var b = tint.blue * s + hot; var a = opaque
            if (skin == GLASS) a *= 0.86f
            if (skin == HEAD) { r = 0.75f + tint.red * 0.25f; g = 0.75f + tint.green * 0.25f; b = 0.75f + tint.blue * 0.25f; a = 0.9f }
            if (skin == TAIL) { r = red.red; g = red.green; b = red.blue; a = 0.85f }
            // Lunas, faros y ruedas dibujados se apagan donde ya están los de la foto
            if (wrap != null && skin != BODY) a *= 1 - (wrap.cover[i] * 2.6f).coerceAtMost(1f)
            colors[i] = argb(a * power, r, g, b)
        }
    }

    /** Caras que miran a la cámara, de la más lejana a la más cercana (orden por cubetas, sin pedir memoria). */
    private fun sorted(mesh: HoloMesh): Int {
        val list = mesh.body; val tris = list.size / 3
        val span = mesh.length * 0.62f; buckets.fill(0)
        for (t in 0 until tris) if (faces[t]) {
            val d = (z[list[t * 3].toInt()] + z[list[t * 3 + 1].toInt()] + z[list[t * 3 + 2].toInt()]) / 3
            slot[t] = ((d + span) / (2 * span) * BUCKETS).toInt().coerceIn(0, BUCKETS - 1); buckets[slot[t] + 1]++
        }
        for (i in 1..BUCKETS) buckets[i] += buckets[i - 1]
        val count = buckets[BUCKETS] * 3
        for (t in 0 until tris) if (faces[t]) { val o = buckets[slot[t]]++ * 3; order[o] = list[t * 3]; order[o + 1] = list[t * 3 + 1]; order[o + 2] = list[t * 3 + 2] }
        return count
    }

    // Rejilla de profundidad: qué parte del coche tapa a cuál, para no encender las líneas del lado oculto
    private val near = FloatArray(GW * GH); private var gx = 0f; private var gy = 0f; private var gkx = 1f; private var gky = 1f
    private fun cover(mesh: HoloMesh) {
        var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f
        for (i in 0 until mesh.vertices) { x0 = minOf(x0, xy[i * 2]); x1 = maxOf(x1, xy[i * 2]); y0 = minOf(y0, xy[i * 2 + 1]); y1 = maxOf(y1, xy[i * 2 + 1]) }
        gx = x0; gy = y0; gkx = (GW - 1) / (x1 - x0).coerceAtLeast(0.01f); gky = (GH - 1) / (y1 - y0).coerceAtLeast(0.01f)
        near.fill(-1e9f)
        val list = mesh.body
        for (t in 0 until list.size / 3) if (faces[t]) {
            val a = list[t * 3].toInt(); val b = list[t * 3 + 1].toInt(); val c = list[t * 3 + 2].toInt()
            val ax = (xy[a * 2] - gx) * gkx; val ay = (xy[a * 2 + 1] - gy) * gky; val bx = (xy[b * 2] - gx) * gkx; val by = (xy[b * 2 + 1] - gy) * gky; val cx = (xy[c * 2] - gx) * gkx; val cy = (xy[c * 2 + 1] - gy) * gky
            val area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
            if (abs(area) < 1e-5f) continue
            for (y in ceil(minOf(ay, by, cy)).toInt().coerceAtLeast(0)..floor(maxOf(ay, by, cy)).toInt().coerceAtMost(GH - 1)) for (x in ceil(minOf(ax, bx, cx)).toInt().coerceAtLeast(0)..floor(maxOf(ax, bx, cx)).toInt().coerceAtMost(GW - 1)) {
                val u = ((bx - x) * (cy - y) - (by - y) * (cx - x)) / area; val v = ((cx - x) * (ay - y) - (cy - y) * (ax - x)) / area; val q = 1 - u - v
                if (u < -0.001f || v < -0.001f || q < -0.001f) continue
                val d = z[a] * u + z[b] * v + z[c] * q; if (d > near[y * GW + x]) near[y * GW + x] = d
            }
        }
    }
    private fun hidden(a: Int, b: Int): Boolean {
        val x = ((xy[a * 2] + xy[b * 2]) / 2 - gx) * gkx; val y = ((xy[a * 2 + 1] + xy[b * 2 + 1]) / 2 - gy) * gky
        // El más lejano de los cuatro puntos vecinos: en los bordes, ante la duda, la línea se ve
        val i = x.toInt().coerceIn(0, GW - 2); val j = y.toInt().coerceIn(0, GH - 2)
        val cover = minOf(minOf(near[j * GW + i], near[j * GW + i + 1]), minOf(near[(j + 1) * GW + i], near[(j + 1) * GW + i + 1]))
        return cover > (z[a] + z[b]) / 2 + 0.09f
    }

    private fun traces(canvas: Canvas, mesh: HoloMesh, tint: Color, style: HoloStyle, power: Float, px: Float, wrap: HoloWrap?) {
        counts.fill(0)
        val bare = style == HoloStyle.CONTORNOS; val solid = style == HoloStyle.SOLIDO
        for (l in mesh.traces.indices) {
            val a = mesh.lines[l * 2].toInt(); val b = mesh.lines[l * 2 + 1].toInt()
            val f = (facing[a] + facing[b]) / 2
            val seen = if (f < -0.04f || hidden(a, b)) 0f else ((f + 0.04f) / 0.16f).coerceIn(0f, 1f)
            val trace = mesh.traces[l].toInt()
            val (tone, on, behind) = STRENGTH[trace]
            var k = on * seen + behind * (1 - seen)
            if (trace == GRID) k *= if (solid) 0.35f else if (bare) 1.25f else 1f
            if (solid) k *= if (seen < 0.5f) 0.2f else 0.9f
            // Sobre la foto las líneas de la maqueta sobran: ya trae las suyas
            if (wrap != null) k *= 1 - 0.94f * minOf(1f, (wrap.cover[a] + wrap.cover[b]) * 0.5f * (if (seen > 0f) 1.15f else 1f))
            put(tone.toInt(), k, a, b)
        }
        // Contorno: la arista entre una cara que se ve y otra que no
        for (e in 0 until mesh.edges.size / 2) if (faces[mesh.edgeFaces[e * 2]] != faces[mesh.edgeFaces[e * 2 + 1]]) { val a = mesh.edges[e * 2].toInt(); val b = mesh.edges[e * 2 + 1].toInt(); put(0, if (hidden(a, b)) (if (wrap != null) 0f else 0.13f) else if (wrap != null) 0.62f else 0.85f, a, b) }
        val inks = intArrayOf(lerp(tint, Color.White, if (bare) 0.15f else 0.32f).toArgb(), lerp(tint, Color.White, 0.8f).toArgb(), Color(0xFFFF6B84).toArgb())
        val glow = tint.toArgb()
        for (tone in 0 until TONES) for (level in 0 until LEVELS) {
            val i = tone * LEVELS + level; if (counts[i] == 0) continue
            val a = (level + 1f) / LEVELS
            if (a > 0.45f) { pen.color = if (tone == 2) inks[2] else glow; pen.alpha = (a * 46 * power).toInt(); pen.strokeWidth = px * 4.6f; canvas.drawLines(segments[i], 0, counts[i], pen) }
            pen.color = inks[tone]; pen.alpha = (a * 255 * power).toInt().coerceIn(0, 255); pen.strokeWidth = px * (0.6f + 0.7f * a); canvas.drawLines(segments[i], 0, counts[i], pen)
        }
    }
    private fun put(tone: Int, strength: Float, a: Int, b: Int) {
        val level = (strength * LEVELS).toInt() - 1
        if (level < 0) return
        val i = tone * LEVELS + minOf(level, LEVELS - 1); val n = counts[i]
        if (segments[i].size < n + 4) segments[i] = segments[i].copyOf(segments[i].size * 2)
        val s = segments[i]; s[n] = screen[a * 2]; s[n + 1] = screen[a * 2 + 1]; s[n + 2] = screen[b * 2]; s[n + 3] = screen[b * 2 + 1]
        counts[i] = n + 4
    }

    // ------------------------------------------------------------------------- Foto con relieve

    /** Coloca la rejilla de la foto para esta cámara; después se pinta con [image] tantas capas como hagan falta. */
    fun aim(points: FloatArray, cam: HoloCamera, at: HoloPlace) {
        val n = points.size / 3
        if (gridZ.size < n) { gridZ = FloatArray(n); gridXy = FloatArray(n * 2) }
        cam.project(points, gridXy, gridZ)
        for (i in 0 until n) { gridXy[i * 2] = at.x + gridXy[i * 2] * at.scale; gridXy[i * 2 + 1] = at.y + gridXy[i * 2 + 1] * at.scale }
    }
    fun image(canvas: Canvas, bitmap: Bitmap, alpha: Float) {
        photo.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        canvas.drawBitmapMesh(bitmap, HoloRelief.COLUMNS, HoloRelief.ROWS, gridXy, 0, null, 0, photo)
    }

    private class Inked(val layers: HoloLayers, val tint: Color, val style: HoloStyle, val bitmap: Bitmap)
    @Volatile private var inked: Inked? = null

    /** La foto ya teñida, en una sola imagen: al deformar una malla no todos los móviles aplican filtros de color. */
    fun ink(layers: HoloLayers, tint: Color, style: HoloStyle): Bitmap {
        inked?.let { if (it.layers === layers && it.tint == tint && it.style == style) return it.bitmap }
        val k = (INK_SIDE / maxOf(layers.image.width, layers.image.height)).coerceAtMost(1f)
        val size = Size((layers.image.width * k).toInt().coerceAtLeast(1).toFloat(), (layers.image.height * k).toInt().coerceAtLeast(1).toFloat())
        val out = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(out.asImageBitmap()), size) { drawHoloLayers(layers, Rect(Offset.Zero, size), tint, style) }
        inked = Inked(layers, tint, style, out)
        return out
    }

    private companion object {
        const val INK_SIDE = 900f; const val GW = 112; const val GH = 48; const val BUCKETS = 512; const val LEVELS = 8; const val TONES = 3
        val GRID = Trace.GRID.ordinal; val BODY = Skin.BODY.ordinal; val GLASS = Skin.GLASS.ordinal; val TYRE = Skin.TYRE.ordinal; val HEAD = Skin.HEAD.ordinal; val TAIL = Skin.TAIL.ordinal
        /** Por tipo de trazo: tinta, fuerza de frente y fuerza visto a través del coche. */
        val STRENGTH = Trace.entries.map {
            when (it) {
                Trace.GRID -> floatArrayOf(0f, 0.26f, 0.13f); Trace.FEATURE -> floatArrayOf(0f, 0.70f, 0.14f); Trace.STRONG -> floatArrayOf(0f, 1f, 0.26f)
                Trace.HEAD -> floatArrayOf(1f, 1f, 0.15f); Trace.TAIL -> floatArrayOf(2f, 1f, 0.15f)
            }
        }
        fun argb(a: Float, r: Float, g: Float, b: Float): Int {
            fun c(v: Float) = (v.coerceIn(0f, 1f) * 255).toInt()
            return (c(a) shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
        }
    }
}

/** Todo lo necesario para dibujar un vehículo en 3D: su maqueta y, si hay foto, su relieve. */
internal class HoloScene(base: HoloMesh, val relief: HoloRelief?) {
    /** La maqueta, amoldada a la foto si la hay. */
    val mesh: HoloMesh = relief?.mesh ?: base
    val yaw: Float get() = relief?.yaw ?: HoloReliefs.DEFAULT_YAW
    val pitch: Float get() = relief?.pitch ?: HoloReliefs.DEFAULT_PITCH

    /** Lo que falta para volver a la foto ([turn] = giro desde el inicio), contando también su reflejo del otro costado. */
    fun view(turn: Float): PhotoView {
        val r = relief ?: return PhotoView(0f, false)
        val direct = HoloTurn.wrap(turn); val other = HoloTurn.wrap(r.yaw + turn - r.mirrorYaw)
        // Una foto casi de frente ya enseña los dos costados: su reflejo sobra
        val solid = if (mesh.moto) HoloTurn.MOTO_SOLID else if (r.wrap != null) HoloTurn.WRAP_SOLID else HoloTurn.SOLID
        val gone = if (mesh.moto) HoloTurn.MOTO_GONE else if (r.wrap != null) HoloTurn.WRAP_GONE else HoloTurn.GONE
        val twin = !r.flat && abs(HoloTurn.wrap(r.mirrorYaw - r.yaw)) > gone * 2
        return if (twin && abs(other) < abs(direct)) PhotoView(HoloTurn.photo(other, solid, gone), true) else PhotoView(HoloTurn.photo(direct, solid, gone), false)
    }

    /** Cuánto más ancho (o estrecho) se ve que en la postura inicial: para el resplandor, que no necesita más detalle. */
    fun girth(turn: Float): Float {
        fun w(deg: Float) = abs(kotlin.math.cos(deg * HoloCamera.RAD)) * mesh.length + abs(kotlin.math.sin(deg * HoloCamera.RAD)) * mesh.width
        return if (turn == 0f) 1f else (w(yaw + turn) / w(yaw)).coerceIn(0.3f, 1.3f)
    }

    /** Posición en pantalla cuando la foto cae en [r], o apoyada en el suelo de [area] si no hay foto. */
    fun place(r: Rect?, layers: HoloLayers?, area: Size, moto: Boolean): HoloPlace {
        val f = relief
        if (f != null && r != null && layers != null) return HoloPlace(r.width / layers.image.width * f.pixelsPerMeter, r.left + r.width * f.originX, r.top + r.height * f.originY)
        val view = rest; val slot = holoRect(area, (view.w * 100).toInt().coerceAtLeast(1), (view.h * 100).toInt().coerceAtLeast(1), moto, true)
        val k = slot.width / view.w
        return HoloPlace(k, slot.left - view.x0 * k, slot.top - view.y0 * k)
    }
    /** La maqueta en su postura inicial. */
    private val rest by lazy { HoloReliefs.Projected(mesh, HoloCamera(yaw, pitch, mesh)) }

    /** Al girar, un coche fotografiado de frente es luego más ancho que su hueco: se aleja y se centra lo justo para que quepa. */
    fun fit(at: HoloPlace, painter: HoloPainter, turn: Float, area: Size): HoloPlace {
        // Empieza poco a poco: en la postura inicial manda la foto
        val b = (abs(HoloTurn.wrap(turn)) / 5f).coerceAtMost(1f)
        if (b == 0f) return at
        val span = (painter.right - painter.left) * at.scale
        val k = 1f + (minOf(1f, area.width * 0.975f / span) - 1f) * b
        val scale = at.scale * k; val edge = area.width * 0.012f
        val x0 = at.x + painter.left * scale; val x1 = at.x + painter.right * scale
        val shift = if (x0 < edge) edge - x0 else if (x1 > area.width - edge) area.width - edge - x1 else 0f
        return HoloPlace(scale, at.x + shift * b, at.y + rest.y1 * (at.scale - scale))
    }
}
internal class PhotoView(val weight: Float, val mirrored: Boolean)

/**
 * El vehículo en 3D: la foto con relieve cerca de su ángulo original y, al seguir girando, la maqueta de luz.
 * [turn] y [tip] = grados girados a los lados y de arriba abajo desde la postura inicial.
 */
internal fun DrawScope.drawHolo3D(scene: HoloScene, layers: HoloLayers?, r: Rect?, turn: Float, tip: Float, tint: Color, style: HoloStyle, painter: HoloPainter, moto: Boolean, power: Float = 1f) {
    val photo = scene.view(turn)
    val cam = HoloCamera(scene.yaw + turn, scene.pitch + tip, scene.mesh)
    painter.look(scene.mesh, cam)
    val at = scene.fit(scene.place(r, layers, size, moto), painter, turn, size)
    drawIntoCanvas { c ->
        val canvas = c.nativeCanvas
        val px = (at.scale / 170f).coerceIn(0.7f, 3f)
        painter.model(canvas, scene.mesh, cam, at, tint, style, (1 - photo.weight * photo.weight) * power, px, scene.relief?.wrap, if (scene.relief?.wrap != null && layers != null) painter.ink(layers, tint, style) else null)
        if (photo.weight > 0.01f && layers != null && scene.relief != null) {
            painter.aim(if (photo.mirrored) scene.relief.mirrored else scene.relief.points, cam, at)
            painter.image(canvas, painter.ink(layers, tint, style), photo.weight * power)
        }
    }
}
