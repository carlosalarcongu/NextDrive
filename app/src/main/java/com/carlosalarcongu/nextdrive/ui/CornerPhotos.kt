package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot

/**
 * Esquina desde la que se fotografía el coche. Izquierda y derecha son las del propio coche (las de quien conduce).
 * [yaw] = giro con el que se ve el coche desde ahí; [dx], [dy] = dónde se pone la persona en el plano, con el morro arriba.
 */
internal enum class Corner(val label: String, val place: String, val yaw: Float, val dx: Int, val dy: Int) {
    FRONT_LEFT("Delantera izquierda", "delante, por el lado izquierdo del coche", -135f, -1, -1), FRONT_RIGHT("Delantera derecha", "delante, por el lado derecho del coche", -45f, 1, -1),
    REAR_RIGHT("Trasera derecha", "detrás, por el lado derecho del coche", 45f, 1, 1), REAR_LEFT("Trasera izquierda", "detrás, por el lado izquierdo del coche", 135f, -1, 1);

    val front get() = dy < 0
    /** De qué lado de la foto pisa más abajo el coche: +1 derecha, −1 izquierda. Delata en qué diagonal está quien la hace. */
    val lowSide get() = if (this == FRONT_RIGHT || this == REAR_LEFT) 1 else -1

    companion object { /** Grados de duda alrededor de [yaw]: nadie se pone justo en la esquina. */ const val DOUBT = 30 }
}

/** Las fotos del coche desde sus cuatro esquinas (esquina → enlace), guardadas en [Vehicle.cornerPhotos]. */
internal data class CornerPhotos(val photos: Map<String, String> = emptyMap()) {
    operator fun get(c: Corner): String? = photos[c.name]
    fun with(c: Corner, uri: String?) = CornerPhotos(if (uri == null) photos - c.name else photos + (c.name to uri))
    val complete get() = Corner.entries.all { get(it) != null }
    val missing get() = Corner.entries.filter { get(it) == null }
    fun cornerOf(uri: String?): Corner? = Corner.entries.firstOrNull { uri != null && get(it) == uri }
    fun toJson(): String? = if (photos.isEmpty()) null else gson.toJson(this)
    fun map(change: (String) -> String) = CornerPhotos(photos.mapValues { change(it.value) })

    companion object {
        private val gson = Gson()
        fun parse(json: String?): CornerPhotos = json?.let { runCatching { gson.fromJson(it, CornerPhotos::class.java) }.getOrNull() }
            ?.let { p -> @Suppress("USELESS_ELVIS") CornerPhotos((p.photos ?: emptyMap()).filter { (k, v) -> v.isNotBlank() && Corner.entries.any { it.name == k } }) } ?: CornerPhotos()
    }
}

/** La foto que representa al coche: la que se eligió o, si no hay, la primera de las esquinas. */
internal val Vehicle.mainPhoto: String? get() = imageUri?.takeIf { it.isNotBlank() } ?: cornerPhotos?.let { j -> CornerPhotos.parse(j).let { p -> listOf(Corner.FRONT_RIGHT, Corner.FRONT_LEFT, Corner.REAR_RIGHT, Corner.REAR_LEFT).firstNotNullOfOrNull { p[it] } } }

/** Pintura del coche en una foto, en el espacio Lab: claridad y color por separado, porque la luz cambia de una foto a otra. */
internal data class Paint3(val l: Float, val a: Float, val b: Float) {
    val chroma get() = hypot(a, b)
    val hue get() = atan2(b, a) / HoloCamera.RAD
}

/** Lo que se mide en cada foto para saber si todas son del mismo coche. */
internal data class CornerShot(
    /** Si se ha podido separar un coche del fondo. */
    val found: Boolean,
    val paint: Paint3 = Paint3(50f, 0f, 0f),
    /** Ancho entre alto del coche en la foto. */
    val aspect: Float = 1.9f,
    /** Cuánto más abajo pisa a la derecha que a la izquierda, en fracción del alto. */
    val slope: Float = 0f,
    /** Parte del coche ocupada por rojo vivo: los pilotos. */
    val red: Float = 0f,
    /** Huella de la imagen, para detectar la misma foto repetida. */
    val print: Long = 0L,
    val plate: String? = null,
    /** Parecido con la maqueta vista desde esa esquina (0..1). */
    val match: Float = 1f
)

/** Un problema: la foto [a] no encaja con la [b], o falla ella sola si [b] es null. */
internal data class CornerIssue(val a: Corner, val b: Corner?, val reason: String) {
    /** Frase completa para el usuario. */
    fun text(tr: (String) -> String = { I18n.tr(it) }): String =
        if (b == null) "«${tr(a.label)}»: ${tr(reason)}" else "«${tr(a.label)}» ${tr("no encaja con")} «${tr(b.label)}»: ${tr(reason)}"
}

/** Comprueba que las cuatro fotos sean del mismo coche y cada una de su esquina. Cálculo puro. */
internal object CornerCheck {
    const val NO_CAR = "no se distingue el coche. Que salga entero y sin otros coches pegados."
    const val SAME = "son la misma foto."
    const val PLATE = "la matrícula es distinta."
    const val PAINT = "el color del coche es distinto."
    const val SHAPE = "la forma del coche es muy distinta."
    const val SIDE = "parece hecha desde el otro lado del coche."
    const val SWAPPED = "la delantera y la trasera parecen cambiadas."
    const val ANGLE = "el coche no se reconoce bien desde ese ángulo. Acércate a la esquina y que salga entero."

    fun samePaint(p: Paint3, q: Paint3): Boolean = when {
        p.chroma > 20 && q.chroma > 20 -> abs(HoloTurn.wrap(p.hue - q.hue)) < 40f && abs(p.l - q.l) < 50f
        maxOf(p.chroma, q.chroma) > 32 && minOf(p.chroma, q.chroma) < 10 -> false
        else -> abs(p.l - q.l) < 42f
    }

    fun issues(shots: Map<Corner, CornerShot>): List<CornerIssue> {
        val out = ArrayList<CornerIssue>()
        shots.filter { !it.value.found }.keys.forEach { out += CornerIssue(it, null, NO_CAR) }
        val ok = shots.filter { it.value.found }
        /** Señala primero la foto que choca con más de las otras: es la que sobra, no las demás. */
        fun odd(reason: String, among: Set<Corner> = ok.keys, clash: (CornerShot, CornerShot) -> Boolean) {
            var left = among.sorted()
            while (true) {
                val hits = left.associateWith { x -> left.filter { it != x && clash(ok.getValue(x), ok.getValue(it)) } }
                val worst = left.reversed().maxByOrNull { hits.getValue(it).size }?.takeIf { hits.getValue(it).isNotEmpty() } ?: return
                out += CornerIssue(worst, hits.getValue(worst).minByOrNull { hits.getValue(it).size }, reason)
                left = left - worst
            }
        }
        odd(SAME) { x, y -> java.lang.Long.bitCount(x.print xor y.print) <= 3 && abs(x.aspect - y.aspect) < 0.03f && x.print != 0L }
        odd(PLATE) { x, y -> x.plate != null && y.plate != null && x.plate != y.plate }
        odd(PAINT) { x, y -> !samePaint(x.paint, y.paint) }
        for (end in listOf(true, false)) odd(SHAPE, ok.keys.filter { it.front == end }.toSet()) { x, y -> maxOf(x.aspect, y.aspect) / minOf(x.aspect, y.aspect) > 1.45f }
        // La inclinación del suelo dice la diagonal; solo se avisa si es clara
        ok.forEach { (c, s) -> if (s.slope * c.lowSide < -0.05f) out += CornerIssue(c, null, SIDE) }
        // En un coche rojo los pilotos no se distinguen de la chapa
        val redCar = ok.values.any { it.paint.chroma > 28 && abs(HoloTurn.wrap(it.paint.hue - 30f)) < 35f }
        val front = ok.filter { it.key.front }.maxByOrNull { it.value.red }; val rear = ok.filter { !it.key.front }.minByOrNull { it.value.red }
        if (!redCar && front != null && rear != null && front.value.red > 0.008f && front.value.red > rear.value.red * 3) out += CornerIssue(front.key, rear.key, SWAPPED)
        ok.forEach { (c, s) -> if (s.match < HoloShot.MIN_MATCH && out.none { it.a == c }) out += CornerIssue(c, null, ANGLE) }
        return out
    }

    /** Mide una foto ya recortada (fondo transparente). */
    fun measure(car: Bitmap, corner: Corner, mesh: HoloMesh?): CornerShot {
        val k = 160f / maxOf(car.width, car.height); val w = (car.width * k).toInt().coerceAtLeast(8); val h = (car.height * k).toInt().coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(car, w, h, true); val px = IntArray(w * h); small.getPixels(px, 0, w, 0, 0, w, h)
        fun solid(x: Int, y: Int) = px[y * w + x] ushr 24 > 110
        // La chapa: franja media del coche, sin las lunas de arriba ni las ruedas de abajo
        val ls = ArrayList<Float>(); val la = ArrayList<Float>(); val lb = ArrayList<Float>(); var red = 0; var all = 0
        for (y in 0 until h) for (x in 0 until w) if (solid(x, y)) {
            all++; val c = px[y * w + x]; val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            if (r > 90 && r > g * 2.2f && r > b * 1.9f) red++
            if (y > h * 0.36f && y < h * 0.72f) lab(r, g, b).let { ls += it.l; la += it.a; lb += it.b }
        }
        if (all < w * h * 0.2f || ls.size < 40) return CornerShot(false)
        fun median(v: ArrayList<Float>): Float { v.sort(); return v[v.size / 2] }
        fun lowest(from: Int, to: Int): Int { for (y in h - 1 downTo 0) for (x in from..to) if (solid(x, y)) return y; return h }
        val third = w * 2 / 5
        // Huella de 8×8: cada casilla más clara o más oscura que la media
        val cell = FloatArray(64); val n = IntArray(64)
        for (y in 0 until h) for (x in 0 until w) { val i = (y * 8 / h) * 8 + x * 8 / w; val c = px[y * w + x]; cell[i] += if (c ushr 24 > 110) ((c shr 16 and 255) * 0.3f + (c shr 8 and 255) * 0.59f + (c and 255) * 0.11f) else 255f; n[i]++ }
        for (i in 0 until 64) cell[i] /= n[i].coerceAtLeast(1)
        val mean = cell.average(); var print = 0L
        for (i in 0 until 64) if (cell[i] > mean) print = print or (1L shl i)
        val match = if (mesh == null || mesh.moto) 1f else HoloReliefs.of(car, mesh, false, corner.yaw, Corner.DOUBT).match
        return CornerShot(true, Paint3(median(ls), median(la), median(lb)), w / h.toFloat(), (lowest(w - 1 - third, w - 1) - lowest(0, third)) / h.toFloat(), red / all.toFloat(), print, match = match)
    }

    internal fun lab(r: Int, g: Int, b: Int): Paint3 {
        fun lin(v: Int): Float { val c = v / 255f; return if (c <= 0.04045f) c / 12.92f else Math.pow((c + 0.055) / 1.055, 2.4).toFloat() }
        val lr = lin(r); val lg = lin(g); val lb = lin(b)
        fun f(t: Float) = if (t > 0.008856f) cbrt(t) else 7.787f * t + 16f / 116f
        val x = f((0.4124f * lr + 0.3576f * lg + 0.1805f * lb) / 0.95047f); val y = f(0.2126f * lr + 0.7152f * lg + 0.0722f * lb); val z = f((0.0193f * lr + 0.1192f * lg + 0.9505f * lb) / 1.08883f)
        return Paint3(116f * y - 16f, 500f * (x - y), 200f * (y - z))
    }
}

internal object CornerInspector {
    /** Recorta el coche de la foto en el propio móvil, lo mide y lee su matrícula si se ve. */
    suspend fun inspect(context: Context, corner: Corner, uri: String, design: CarDesign): CornerShot {
        val car = HoloCutout.cutout(context, uri) ?: return CornerShot(false)
        val shot = withContext(Dispatchers.Default) { CornerCheck.measure(car, corner, HoloMeshes.of(design)) }
        val plate = runCatching { RegistrationParser.parse(ReceiptScanner.recognizeRows(context, Uri.parse(uri))).plate }.getOrNull()
        return shot.copy(plate = plate)
    }
}
