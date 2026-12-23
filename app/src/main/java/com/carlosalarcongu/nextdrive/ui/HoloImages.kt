package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Lo que se proyecta de un coche: su imagen y, si está recortada, las líneas de su diseño ([edges])
 * y la mancha de luz que lo rodea ([glow]). Las dos últimas son máscaras de un byte por píxel que se
 * calculan una vez y se tiñen al dibujar, así que cambiar el color del coche no cuesta memoria.
 */
internal class HoloLayers(val image: ImageBitmap, val edges: ImageBitmap?, val glow: ImageBitmap?, val isCutout: Boolean) {
    val bytes: Int = listOfNotNull(image, edges, glow).sumOf { it.width * it.height * if (it === image) 4 else 1 }
    /** Su escena 3D, calculada una vez para el diseño con el que se pidió. */
    @Volatile private var scene: Pair<CarDesign, HoloScene>? = null

    /** La misma escena con más fotos del coche (delante, detrás, las otras esquinas). Se guarda aparte: solo la pide la vista completa. */
    @Volatile private var full: Triple<CarDesign, List<HoloShotSource>, HoloScene>? = null

    fun readyFull(design: CarDesign, shots: List<HoloShotSource>): HoloScene? = full?.takeIf { it.first == design && it.second == shots }?.third
    fun fullScene(design: CarDesign, factory: FactoryDesign?, corner: Corner?, shots: List<HoloShotSource>, load: (HoloShotSource) -> HoloLayers?): HoloScene = readyFull(design, shots) ?: run {
        val base = scene(design, factory, corner)
        if (base.relief == null || base.relief.flat || base.mesh.moto) return base
        val extra = shots.mapNotNull { s ->
            val l = load(s)?.takeIf { it.isCutout } ?: return@mapNotNull null
            val r = HoloReliefs.of(l.image.asAndroidBitmap(), base.mesh, false, s.yaw, s.span, keep = true)
            // Una foto que no se parece a la maqueta desde ese lado (encuadre raro, coche cortado) estorba más que ayuda
            if (r.flat || r.match < HoloShot.MIN_MATCH) null else HoloShot(l, r)
        }
        HoloShot.share(base, extra).also { full = Triple(design, shots, it) }
    }

    fun readyScene(design: CarDesign): HoloScene? = scene?.takeIf { it.first == design }?.second
    /** Trabajo de segundo plano: busca desde dónde se hizo la foto y le da profundidad. */
    fun scene(design: CarDesign, factory: FactoryDesign?, corner: Corner? = null): HoloScene = readyScene(design) ?: run {
        val mesh = HoloMeshes.of(design); val bitmap = image.asAndroidBitmap()
        HoloScene(mesh, if (isCutout) (if (corner != null) HoloReliefs.of(bitmap, mesh, false, corner.yaw, Corner.DOUBT) else HoloReliefs.of(bitmap, mesh, factory != null, HoloReliefs.known[factory?.id])) else HoloReliefs.flat(bitmap.width, bitmap.height, mesh)).also { scene = design to it }
    }
}

/** Fotos y hologramas en memoria. Comparten un límite en bytes (no en número de imágenes) y se sueltan si el móvil va justo. */
internal object HoloImages {
    /** Lado mayor de la máscara de líneas. */
    private const val EDGE_SIDE = 640
    private const val GLOW_SIDE = 96
    /** Margen de la mancha de luz alrededor del coche, en fracción de su tamaño. */
    const val GLOW_PAD = 0.16f

    private val budget = (Runtime.getRuntime().maxMemory() / 10).coerceIn(12L shl 20, 48L shl 20).toInt()
    private val cache = object : LruCache<String, HoloLayers>(budget) { override fun sizeOf(key: String, value: HoloLayers) = value.bytes }

    fun get(key: String): HoloLayers? = cache.get(key)
    fun put(key: String, layers: HoloLayers) { cache.put(key, layers) }

    /** Suelta imágenes cuando Android lo pide; las que están en pantalla siguen vivas hasta que dejan de usarse. */
    fun trim(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) cache.evictAll()
        else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) cache.trimToSize(budget / 3)
    }

    /** Prepara un coche recortado: su imagen, sus líneas y su halo. Trabajo de segundo plano. */
    fun layers(bitmap: Bitmap): HoloLayers = HoloLayers(bitmap.asImageBitmap(), runCatching { edges(bitmap) }.getOrNull(), runCatching { glow(bitmap) }.getOrNull(), true)

    fun factoryKey(design: FactoryDesign) = "fabrica:${design.id}"

    /** Líneas del coche: cambios bruscos de brillo (molduras, faros, puertas) y su contorno. */
    internal fun edges(source: Bitmap): ImageBitmap {
        val k = (EDGE_SIDE.toFloat() / maxOf(source.width, source.height)).coerceAtMost(1f)
        val w = (source.width * k).toInt().coerceAtLeast(3); val h = (source.height * k).toInt().coerceAtLeast(3)
        val small = if (w == source.width && h == source.height) source else Bitmap.createScaledBitmap(source, w, h, true)
        val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== source) small.recycle()
        return mask(w, h, edgeMask(w, h, px))
    }

    /** Sobel sobre el brillo y sobre la opacidad; devuelve la fuerza (0..255) de la línea en cada píxel. */
    internal fun edgeMask(w: Int, h: Int, argb: IntArray): ByteArray {
        val lum = IntArray(w * h) { i -> val c = argb[i]; ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29 shr 8) * (c ushr 24) / 255 }
        val out = ByteArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val alpha = argb[i] ushr 24
            if (alpha < 16) continue
            fun g(at: (Int) -> Int): Int {
                val gx = at(i - w + 1) + 2 * at(i + 1) + at(i + w + 1) - at(i - w - 1) - 2 * at(i - 1) - at(i + w - 1)
                val gy = at(i + w - 1) + 2 * at(i + w) + at(i + w + 1) - at(i - w - 1) - 2 * at(i - w) - at(i - w + 1)
                return abs(gx) + abs(gy)
            }
            // El ruido de la foto queda por debajo del umbral; el contorno cuenta siempre
            val inner = ((g { lum[it] } - 90) * 0.55f).toInt().coerceIn(0, 215)
            val outline = (g { argb[it] ushr 24 } / 3).coerceAtMost(255)
            out[i] = maxOf(inner * alpha / 255, outline).toByte()
        }
        return out
    }

    /** Silueta muy reducida y desenfocada: ampliada al dibujar es un halo suave que casi no ocupa. */
    internal fun glow(source: Bitmap): ImageBitmap {
        val k = GLOW_SIDE.toFloat() / maxOf(source.width, source.height)
        val iw = (source.width * k).toInt().coerceAtLeast(2); val ih = (source.height * k).toInt().coerceAtLeast(2)
        val padX = (iw * GLOW_PAD).toInt(); val padY = (ih * GLOW_PAD).toInt()
        val w = iw + padX * 2; val h = ih + padY * 2
        val small = Bitmap.createScaledBitmap(source, iw, ih, true)
        val px = IntArray(iw * ih); small.getPixels(px, 0, iw, 0, 0, iw, ih)
        if (small !== source) small.recycle()
        var a = IntArray(w * h)
        for (y in 0 until ih) for (x in 0 until iw) a[(y + padY) * w + x + padX] = px[y * iw + x] ushr 24
        val r = maxOf(1, minOf(padX, padY) / 3)
        repeat(3) { a = blur(blur(a, w, h, r, 1, w), w, h, r, w, h) }
        return mask(w, h, ByteArray(w * h) { a[it].toByte() })
    }

    /** Media móvil a lo largo de una dirección ([step] = 1 filas, [step] = ancho columnas). */
    private fun blur(src: IntArray, w: Int, h: Int, r: Int, step: Int, length: Int): IntArray {
        val out = IntArray(src.size); val lines = if (step == 1) h else w; val n = r * 2 + 1
        for (l in 0 until lines) {
            val base = if (step == 1) l * w else l
            var sum = 0
            for (i in 0..minOf(r, length - 1)) sum += src[base + i * step]
            for (i in 0 until length) {
                out[base + i * step] = sum / n
                if (i + r + 1 < length) sum += src[base + (i + r + 1) * step]
                if (i - r >= 0) sum -= src[base + (i - r) * step]
            }
        }
        return out
    }

    private fun mask(w: Int, h: Int, values: ByteArray): ImageBitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val stride = bmp.rowBytes
        val buffer = ByteBuffer.allocate(stride * h)
        for (y in 0 until h) { buffer.position(y * stride); buffer.put(values, y * w, w) }
        buffer.rewind(); bmp.copyPixelsFromBuffer(buffer)
        return bmp.asImageBitmap()
    }
}

/** Holograma del vehículo listo para dibujar, o null mientras carga o si solo hay silueta orientativa. */
@Composable
internal fun rememberHoloLayers(imageUri: String?, factory: FactoryDesign?): HoloLayers? {
    val context = LocalContext.current
    val key = if (!imageUri.isNullOrBlank()) imageUri else factory?.let(HoloImages::factoryKey)
    // Si ya está en memoria sale en el primer fotograma, sin parpadeo
    var layers by remember(key) { mutableStateOf(key?.let(HoloImages::get)) }
    LaunchedEffect(key) {
        if (key == null || layers != null) return@LaunchedEffect
        if (imageUri.isNullOrBlank()) { layers = withContext(Dispatchers.IO) { FactoryDesigns.loadLayers(context, factory!!) }; return@LaunchedEffect }
        val app: Context = context.applicationContext
        fun ready(b: Bitmap) = HoloImages.layers(b).also { HoloImages.put(key, it) }
        val cached = withContext(Dispatchers.IO) { runCatching { HoloCutout.cached(app, imageUri)?.let(::ready) }.getOrNull() }
        if (cached != null) { layers = cached; return@LaunchedEffect }
        // Mientras se recorta (o si no se puede), la foto entera
        withContext(Dispatchers.IO) { HoloCutout.loadScaled(app, imageUri) }?.let { layers = HoloLayers(it.asImageBitmap(), null, null, false) }
        HoloCutout.cutout(app, imageUri)?.let { b -> layers = withContext(Dispatchers.Default) { ready(b) } }
    }
    return layers
}

/** Otra foto del mismo coche: de dónde sale y desde qué giro se hizo, con [span] grados de duda. */
internal data class HoloShotSource(val key: String, val yaw: Float, val span: Int, val factory: Boolean)

/** Foto adicional ya colocada sobre la maqueta. */
internal class HoloShot(val layers: HoloLayers, val relief: HoloRelief) {
    companion object {
        const val MIN_MATCH = 0.42f
        /** Reparte cada punto de la chapa: manda la foto que mejor lo ve y las demás se apartan. El reflejo cuenta menos que una foto de verdad. */
        fun share(base: HoloScene, extra: List<HoloShot>): HoloScene {
            // La escena de una sola foto sigue en uso en otros sitios: se reparte sobre una copia
            val main = base.relief?.wrap?.copy(); val wraps = listOfNotNull(main) + extra.mapNotNull { it.relief.wrap }
            if (wraps.size < 2) return HoloScene(base.mesh, base.relief, extra)
            for (i in wraps[0].weight.indices) {
                val best = wraps.maxOf { it.weight[i] }
                for (w in wraps) {
                    if (best > 0.05f) { w.weight[i] *= ((w.weight[i] / best - 0.55f) / 0.4f).coerceIn(0f, 1f); w.weightTwin[i] *= 1 - best }
                    w.cover[i] = maxOf(w.weight[i], w.weightTwin[i])
                }
            }
            return HoloScene(base.mesh, base.relief, extra, main, HoloWrap(wraps[0].uv, FloatArray(wraps[0].weight.size) { i -> wraps.maxOf { it.weight[i] } }, wraps[0].uvTwin, FloatArray(wraps[0].weight.size) { i -> wraps.maxOf { it.weightTwin[i] } }, (main ?: wraps[0]).tone))
        }
    }
}

/** La escena con todas las fotos del coche; mientras se prepara vale la de la foto principal. */
@Composable
internal fun rememberFullScene(design: CarDesign, layers: HoloLayers?, factory: FactoryDesign?, corner: Corner?, shots: List<HoloShotSource>, base: HoloScene?): HoloScene? {
    val app: Context = LocalContext.current.applicationContext
    if (layers == null || shots.isEmpty() || base?.relief == null) return base
    var full by remember(layers, design, shots) { mutableStateOf(layers.readyFull(design, shots)) }
    LaunchedEffect(layers, design, shots) {
        if (full != null) return@LaunchedEffect
        // Las fotos propias se recortan antes, que necesita su propio hilo; las de fábrica ya vienen recortadas
        shots.filter { !it.factory }.forEach { if (HoloImages.get(it.key) == null) HoloCutout.cutout(app, it.key)?.let { b -> withContext(Dispatchers.Default) { HoloImages.put(it.key, HoloImages.layers(b)) } } }
        full = withContext(Dispatchers.Default) {
            runCatching { layers.fullScene(design, factory, corner, shots) { s -> HoloImages.get(s.key) ?: if (s.factory) FactoryViews.loadLayers(app, s.key) else null } }.getOrNull()
        }
    }
    return full ?: base
}

/** La escena 3D del vehículo. Se calcula en segundo plano una sola vez; mientras llega se ve la foto plana. */
@Composable
internal fun rememberHoloScene(design: CarDesign, layers: HoloLayers?, factory: FactoryDesign?, drawing: Boolean, corner: Corner? = null): HoloScene? {
    if (drawing) {
        var bare by remember(design) { mutableStateOf(HoloMeshes.ready(design)?.let { HoloScene(it, null) }) }
        LaunchedEffect(design) { if (bare == null) bare = withContext(Dispatchers.Default) { HoloScene(HoloMeshes.of(design), null) } }
        return bare
    }
    if (layers == null) return null
    var scene by remember(layers, design) { mutableStateOf(layers.readyScene(design)) }
    LaunchedEffect(layers, design) { if (scene == null) scene = withContext(Dispatchers.Default) { runCatching { layers.scene(design, factory, corner) }.getOrNull() } }
    return scene
}
