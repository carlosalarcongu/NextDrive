package com.carlosalarcongu.nextdrive.ui

import androidx.compose.ui.geometry.Offset
import java.text.Normalizer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Una generación concreta de un modelo (por ejemplo, Golf VII 2012-2019, restyling 2017). */
data class CarGeneration(
    val code: String?,
    val fromYear: Int,
    val toYear: Int?,
    val lengthM: Float,
    val heightM: Float,
    val wheelbaseM: Float,
    val faceliftYear: Int?,
    val body: BodyStyle?,
    val traits: Set<String>
) {
    fun contains(year: Int) = year >= fromYear && (toYear == null || year <= toYear)
    val yearsLabel: String get() = if (toYear == null) "$fromYear–actualidad" else "$fromYear–$toYear"
}

enum class LightStyle { ROUND, RECT, SWEPT, SLIM, POPUP }
enum class RearShape { HATCH, NOTCH, FASTBACK, SQUARE, OPEN, BED, ENGINE }

/** Todo lo que define el dibujo de un vehículo concreto (modelo + generación + año). */
data class CarDesign(
    val brand: String?,
    val model: String?,
    val year: Int?,
    val body: BodyStyle,
    val generation: CarGeneration?,
    val isFacelift: Boolean,
    val lengthM: Float,
    val heightM: Float,
    val wheelbaseM: Float,
    val styleYear: Int,
    val headlights: LightStyle,
    val rear: RearShape,
    val traits: Set<String>
) {
    fun has(trait: String) = trait in traits
    val threeDoor: Boolean get() = has("3p") || body == BodyStyle.COUPE || body == BodyStyle.CONVERTIBLE

    /** "Golf VII (2012–2019) · restyling", para mostrar en el holograma. */
    val generationLabel: String? get() = generation?.let { g ->
        listOfNotNull(listOfNotNull(model, g.code).joinToString(" "), "(${g.yearsLabel})").joinToString(" ") +
            if (isFacelift) " · restyling ${g.faceliftYear}" else ""
    }
}

/** Geometría del perfil lateral en metros (x desde la trasera, y hacia arriba desde el suelo). */
data class CarGeometry(
    val body: List<Offset>,
    val windows: List<List<Offset>>,
    val doorLines: List<Pair<Offset, Offset>>,
    val beltLine: Pair<Offset, Offset>,
    val wheels: List<Offset>,
    val wheelRadius: Float,
    val headlight: List<Offset>,
    val drl: Pair<Offset, Offset>?,
    val taillight: List<Offset>,
    val extras: List<Pair<Offset, Offset>>,
    val spareWheel: Pair<Offset, Float>?,
    val minX: Float,
    val maxX: Float,
    val maxY: Float,
    /** Rasgos propios de la marca y del modelo (ver [CarSignatures]). */
    val signature: ModelSignature? = null,
    val creases: List<List<Offset>> = emptyList(),
    val haunches: List<List<Offset>> = emptyList(),
    val handles: List<Pair<Offset, Offset>> = emptyList(),
    val mirror: List<Offset> = emptyList(),
    val sill: Pair<Offset, Offset>? = null,
    val pillarFill: List<Offset>? = null,
    val drlLeg: Pair<Offset, Offset>? = null,
    val windowCorner: Float = 0.4f,
    /** Puntos de apoyo para levantar la maqueta 3D ([HoloMeshes]): bajos, cintura, pilar A y extremos del techo. */
    val floorY: Float = 0.15f,
    val beltY: Float = 0.9f,
    val cowlX: Float = 0f,
    val roofFrontX: Float = 0f,
    val roofRearX: Float = 0f
)

object CarDesigns {

    private val parsed: Map<String, Map<String, List<CarGeneration>>> by lazy {
        CarGenerations.data.map { (brand, models) ->
            norm(brand) to models.map { (model, spec) -> norm(model) to parseGenerations(spec) }.toMap()
        }.toMap()
    }

    /** Generaciones conocidas de un modelo (vacío si no está en el catálogo). */
    fun generationsFor(brand: String?, model: String?): List<CarGeneration> = findGenerations(brand, model)?.second.orEmpty()

    fun designFor(brand: String?, model: String?, year: Int?): CarDesign {
        val found = findGenerations(brand, model)
        val gens = found?.second.orEmpty()
        val gen = when {
            gens.isEmpty() -> null
            year == null -> gens.last()
            else -> gens.lastOrNull { it.fromYear <= year } ?: gens.first()
        }
        val catalogBody = CarCatalog.bodyStyleFor(brand, model)
        val modelWords = norm(model).split(Regex("[^a-z0-9]+")).toSet()
        val nameForcesBody = modelWords.any { it in setOf("cabrio", "cabriolet", "spider", "spyder", "roadster", "descapotable", "convertible", "coupe", "avant", "touring", "sportstourer", "familiar", "estate", "kombi", "sw", "break", "variant", "pickup") }
        val body = if (nameForcesBody) catalogBody else gen?.body ?: catalogBody
        val effectiveYear = year ?: gen?.let { it.faceliftYear ?: it.fromYear } ?: 2020
        val isFacelift = gen?.faceliftYear?.let { year != null && year >= it } ?: false
        val traits = gen?.traits.orEmpty()

        val (dl, dh, dwb) = defaultDims(body, effectiveYear)
        var length = gen?.lengthM ?: dl
        var height = gen?.heightM ?: dh
        val wheelbase = gen?.wheelbaseM ?: dwb
        // Variantes de carrocería que el nombre indica sobre la base de un modelo (Serie 3 Touring, Astra Cabrio…)
        if (gen != null && nameForcesBody && gen.body != body) {
            when (body) {
                BodyStyle.ESTATE -> length += 0.10f
                BodyStyle.CONVERTIBLE -> height -= 0.04f
                BodyStyle.COUPE -> height -= 0.03f
                else -> {}
            }
        }
        val styleYear = gen?.let { if (isFacelift) maxOf(it.fromYear + 4, it.faceliftYear ?: it.fromYear) else it.fromYear } ?: effectiveYear
        val headlights = when {
            "pop" in traits -> LightStyle.POPUP
            "round" in traits -> LightStyle.ROUND
            styleYear < 1978 -> LightStyle.ROUND
            styleYear < 1996 -> LightStyle.RECT
            styleYear < 2016 -> LightStyle.SWEPT
            else -> LightStyle.SLIM
        }
        val rear = when {
            body == BodyStyle.PICKUP -> RearShape.BED
            body == BodyStyle.CONVERTIBLE -> RearShape.OPEN
            "mid" in traits -> RearShape.ENGINE
            "rear" in traits || "fb" in traits || "cs" in traits -> RearShape.FASTBACK
            body == BodyStyle.SEDAN -> RearShape.NOTCH
            body == BodyStyle.COUPE -> RearShape.FASTBACK
            body in setOf(BodyStyle.ESTATE, BodyStyle.SUV, BodyStyle.OFFROAD, BodyStyle.MPV, BodyStyle.VAN) -> RearShape.SQUARE
            else -> RearShape.HATCH
        }
        return CarDesign(brand, model, year, body, gen, isFacelift, length, height, wheelbase, styleYear, headlights, rear, traits)
    }

    // ------------------------------------------------------------------ geometría

    /**
     * Construye el perfil a partir de las medidas y de la época: el parabrisas se inclina, las
     * ruedas crecen y la línea de cintura sube con los años, como en los coches reales.
     */
    fun geometry(d: CarDesign): CarGeometry {
        val L = d.lengthM; val H = d.heightM; val WB = d.wheelbaseM.coerceAtMost(L * 0.82f)
        val sig = CarSignatures.signatureFor(d)
        val lang = sig.language
        val t = ((d.styleYear - 1970) / 55f).coerceIn(0f, 1f)
        val sporty = H < 1.32f
        val box = d.has("box")
        val gc = when (d.body) {
            BodyStyle.OFFROAD -> 0.24f; BodyStyle.PICKUP -> 0.23f; BodyStyle.SUV -> 0.19f
            BodyStyle.VAN -> 0.17f; BodyStyle.MPV, BodyStyle.MICRO -> 0.15f
            else -> if (sporty) 0.11f else 0.14f
        }
        var r = 0.28f + 0.06f * t + when (d.body) {
            BodyStyle.OFFROAD, BodyStyle.PICKUP -> 0.07f; BodyStyle.SUV -> 0.04f; BodyStyle.VAN -> 0.02f
            BodyStyle.MICRO -> -0.02f; else -> if (sporty) 0.02f else 0f
        }
        r = r.coerceAtMost(H * 0.25f)

        val frontShare = when {
            d.has("rear") -> 0.40f
            d.has("mid") -> 0.48f
            d.has("long") -> 0.46f
            d.body == BodyStyle.OFFROAD -> 0.45f
            else -> 0.56f
        }
        val fo = (L - WB) * frontShare
        val xr = L - WB - fo
        val xf = xr + WB

        val beltRatio = when (d.body) {
            BodyStyle.VAN -> 0.46f; BodyStyle.OFFROAD -> 0.50f; BodyStyle.MPV -> 0.47f
            else -> 0.50f + 0.08f * t + if (sporty) 0.04f else 0f
        }
        val yb = gc + (H - gc) * beltRatio
        val noseY = yb - (0.06f + 0.05f * t) - if (sporty) 0.04f else 0f

        // Arranque del parabrisas (base del pilar A) según el tipo de vehículo
        val cowlX = when {
            d.has("mid") -> xf - 0.25f
            d.has("rear") -> xf - 0.45f
            d.has("long") -> xf - 0.55f
            d.body == BodyStyle.OFFROAD || d.body == BodyStyle.PICKUP -> xf - 0.45f
            d.body == BodyStyle.MPV -> xf - 0.02f
            d.body == BodyStyle.VAN -> xf - 0.12f
            d.body == BodyStyle.MICRO -> xf - 0.12f
            else -> xf - 0.22f
        }.coerceIn(L * 0.45f, L - 0.35f)
        val cowlY = yb + 0.03f
        var rakeDeg = when (d.body) {
            BodyStyle.MPV -> 30f - 6f * t
            BodyStyle.VAN -> 42f - 8f * t
            BodyStyle.OFFROAD -> 58f - 8f * t
            BodyStyle.COUPE, BodyStyle.CONVERTIBLE -> 32f - 8f * t
            else -> 40f - 13f * t
        }
        if (box) rakeDeg += 14f
        if (d.has("mid")) rakeDeg -= 6f
        val roofFrontX = (cowlX - (H - cowlY) / tan(Math.toRadians(rakeDeg.toDouble())).toFloat()).coerceAtLeast(L * 0.38f)

        val pts = mutableListOf<Offset>()
        fun p(x: Float, y: Float) = Offset(x, y)
        // Trasera (de abajo arriba) y techo hasta el pilar A
        var roofRearX: Float
        val windowRear: Pair<Offset, Offset> // borde trasero de la superficie acristalada (abajo, arriba)
        when (d.rear) {
            RearShape.HATCH -> {
                val angle = if (box) 78f else 64f - 6f * t
                pts += p(0.02f, gc + 0.10f); pts += p(0f, yb - 0.08f); pts += p(0.04f, yb + 0.02f)
                roofRearX = 0.06f + (H - yb) / tan(Math.toRadians(angle.toDouble())).toFloat()
                pts += p(roofRearX, H)
                windowRear = p(0.14f, yb + 0.03f) to p(roofRearX + 0.06f, H - 0.05f)
            }
            RearShape.SQUARE -> {
                val angle = when (d.body) { BodyStyle.VAN, BodyStyle.OFFROAD -> 86f; BodyStyle.ESTATE -> if (box) 84f else 72f; else -> if (box) 82f else 70f }
                pts += p(0.02f, gc + 0.10f); pts += p(0f, yb - 0.05f)
                roofRearX = 0.03f + (H - yb) / tan(Math.toRadians(angle.toDouble())).toFloat()
                pts += p(roofRearX, H)
                windowRear = p(0.10f, yb + 0.03f) to p(roofRearX + 0.07f, H - 0.05f)
            }
            RearShape.NOTCH -> {
                val deckY = yb + 0.07f
                val deckEnd = L * (0.16f + 0.02f * (1 - t))
                pts += p(0.02f, gc + 0.10f); pts += p(0f, yb - 0.04f); pts += p(0.05f, deckY); pts += p(deckEnd, deckY + 0.02f)
                roofRearX = deckEnd + (H - deckY) / tan(Math.toRadians((30f + 10f * (1 - t)).toDouble())).toFloat()
                pts += p(roofRearX, H)
                windowRear = p(roofRearX - 0.22f, yb + 0.03f) to p(roofRearX + 0.12f, H - 0.05f)
            }
            RearShape.FASTBACK -> {
                val slope = when { d.has("rear") -> 17f; d.has("cs") -> 28f; d.body == BodyStyle.COUPE -> 19f; else -> 21f }
                val tailY = yb + 0.05f
                pts += p(0.02f, gc + 0.10f); pts += p(0f, yb - 0.04f); pts += p(0.05f, tailY)
                roofRearX = (0.05f + (H - tailY) / tan(Math.toRadians(slope.toDouble())).toFloat()).coerceAtMost(roofFrontX - 0.6f)
                pts += p(roofRearX, H)
                windowRear = p(0.55f, yb + 0.03f) to p(roofRearX + 0.08f, H - 0.05f)
            }
            RearShape.ENGINE -> {
                val deckY = yb + 0.04f
                pts += p(0.02f, gc + 0.10f); pts += p(0f, yb - 0.02f); pts += p(0.06f, deckY)
                roofRearX = (L * 0.40f).coerceAtMost(roofFrontX - 0.55f)
                pts += p(roofRearX - 0.25f, deckY + (H - deckY) * 0.45f)
                pts += p(roofRearX, H)
                windowRear = p(roofRearX + 0.15f, yb + 0.05f) to p(roofRearX + 0.12f, H - 0.05f)
            }
            RearShape.OPEN -> {
                val deckY = yb + 0.06f
                pts += p(0.02f, gc + 0.10f); pts += p(0f, yb - 0.02f); pts += p(0.06f, deckY)
                roofRearX = roofFrontX - 0.05f
                pts += p(cowlX - 0.55f, deckY + 0.02f)
                windowRear = p(0f, 0f) to p(0f, 0f)
            }
            RearShape.BED -> {
                val bedY = yb + 0.06f
                val cabBack = cowlX - (if (L > 5.1f) 2.10f else 1.45f)
                pts += p(0.02f, gc + 0.12f); pts += p(0f, bedY); pts += p(cabBack - 0.04f, bedY)
                roofRearX = cabBack + 0.10f
                pts += p(cabBack, H - 0.10f); pts += p(roofRearX, H)
                windowRear = p(cabBack + 0.12f, yb + 0.04f) to p(roofRearX + 0.08f, H - 0.06f)
            }
        }
        if (d.rear != RearShape.OPEN) {
            pts += p((roofRearX + roofFrontX) / 2f, H + 0.012f) // ligera curvatura del techo
            pts += p(roofFrontX, H)
        } else {
            pts += p(roofFrontX, H) // marco del parabrisas
        }
        // Parabrisas, capó y morro
        pts += p(cowlX, cowlY)
        val noseTopX = L - (if (d.has("long") || d.has("mid")) 0.10f else 0.14f)
        pts += p((cowlX + noseTopX) / 2f, (cowlY + noseY) / 2f + 0.015f)
        pts += p(noseTopX, noseY)
        pts += p(L, noseY - 0.10f)
        pts += p(L - 0.02f, gc + 0.10f)
        pts += p(L - 0.12f, gc)
        pts += p(0.10f, gc)

        // Ventanillas
        val windows = mutableListOf<List<Offset>>()
        var pillarFill: List<Offset>? = null
        val doorLines = mutableListOf<Pair<Offset, Offset>>()
        val top = H - 0.05f
        val bottom = yb + 0.03f
        val aBottomX = cowlX - 0.05f
        val aTopX = roofFrontX + 0.03f
        val frontDoorLen = if (d.threeDoor) 1.25f else 1.02f
        val bX = (cowlX - frontDoorLen).coerceAtLeast(windowRear.first.x + 0.25f)
        if (d.rear != RearShape.OPEN) {
            // Ventanilla delantera
            windows += listOf(p(bX + 0.04f, bottom), p(bX + 0.04f, top), p(aTopX, top), p(aBottomX, bottom))
            val rearStartX = bX - 0.06f
            // Pilar C según la marca: grueso (Golf), codo Hofmeister (BMW), afilado o "flotante"
            val pillarShift = when (lang.cPillar) { CPillar.THICK -> 0.32f; CPillar.SHARK -> -0.06f; else -> 0f } * sig.pillarFactor
            val wrTop = windowRear.second.copy(x = windowRear.second.x + pillarShift)
            val wrBottom = windowRear.first.copy(x = windowRear.first.x + pillarShift * 0.4f)
            if (rearStartX - maxOf(wrBottom.x, wrTop.x) > 0.25f) {
                val hasQuarter = !d.threeDoor && d.body in setOf(BodyStyle.ESTATE, BodyStyle.SUV, BodyStyle.MPV, BodyStyle.OFFROAD) && rearStartX - wrTop.x > 1.15f
                if (hasQuarter) {
                    val dX = rearStartX - 0.88f
                    windows += listOf(p(dX, bottom), p(dX, top), p(rearStartX, top), p(rearStartX, bottom))
                    windows += listOf(wrBottom, wrTop, p(dX - 0.07f, top), p(dX - 0.07f, bottom))
                } else {
                    windows += listOf(wrBottom, wrTop, p(rearStartX, top), p(rearStartX, bottom))
                }
                if (lang.cPillar == CPillar.HOFMEISTER) {
                    // Codo Hofmeister: la esquina inferior trasera de la ventanilla sube hacia delante
                    val last = windows.last().toMutableList()
                    val i = last.indexOf(wrBottom)
                    if (i >= 0) { last[i] = p(wrBottom.x + 0.22f, bottom); last.add(i + 1, p(wrBottom.x + 0.06f, bottom + 0.09f)) }
                    windows[windows.size - 1] = last
                }
                if (lang.cPillar == CPillar.FLOATING) pillarFill = listOf(wrBottom, wrTop, p(roofRearX + 0.02f, H - 0.012f), p((roofRearX - 0.02f).coerceAtMost(wrBottom.x - 0.04f), bottom))
            }
        }
        // Puertas
        val doorBottom = gc + 0.10f
        doorLines += p(cowlX + 0.04f, yb + 0.02f) to p(xf - r - 0.10f, doorBottom)
        doorLines += p(bX, if (d.rear == RearShape.OPEN) yb + 0.04f else top) to p(bX, doorBottom)
        if (!d.threeDoor && d.body != BodyStyle.VAN) {
            val rearDoorEnd = maxOf(xr + r + 0.05f, bX - 0.95f)
            doorLines += p(rearDoorEnd, yb + 0.02f) to p(rearDoorEnd, doorBottom)
        }
        val extras = mutableListOf<Pair<Offset, Offset>>()
        if (d.body == BodyStyle.VAN) extras += p(bX - 1.0f, top - 0.03f) to p(bX - 0.05f, top - 0.03f) // guía de puerta corredera
        if (d.has("rr")) extras += p(roofRearX + 0.08f, H + 0.05f) to p(roofFrontX - 0.15f, H + 0.05f)
        if (d.has("sp")) extras += p(roofRearX - 0.10f, H - 0.01f) to p(roofRearX + 0.08f, H + 0.01f)
        if (d.has("wing")) {
            val wy = yb + 0.24f
            extras += p(0.02f, wy) to p(0.42f, wy)
            extras += p(0.12f, wy) to p(0.14f, yb + 0.07f)
            extras += p(0.34f, wy) to p(0.32f, yb + 0.07f)
        }
        if (d.rear == RearShape.BED) extras += p(0.06f, yb - 0.02f) to p(cowlX - 1.5f, yb - 0.02f)
        if (d.body == BodyStyle.OFFROAD) {
            extras += p(xf - r - 0.08f, gc + r * 1.65f) to p(xf + r + 0.08f, gc + r * 1.65f)
            extras += p(xr - r - 0.08f, gc + r * 1.65f) to p(xr + r + 0.08f, gc + r * 1.65f)
        }
        if (d.rear == RearShape.OPEN) {
            extras += p(aBottomX, cowlY + 0.01f) to p(aTopX, H - 0.02f) // marco del parabrisas
            // Asientos y arco de seguridad
            extras += p(cowlX - 1.05f, yb + 0.05f) to p(cowlX - 0.98f, yb + 0.38f)
            extras += p(cowlX - 0.55f, yb + 0.05f) to p(cowlX - 0.48f, yb + 0.36f)
        }

        // Faros según la época y el estilo
        val hx = L - 0.10f; val hy = noseY - 0.07f
        val headlight = when (d.headlights) {
            LightStyle.ROUND -> circle(hx - 0.04f, hy, 0.085f)
            LightStyle.RECT -> listOf(p(hx - 0.22f, hy + 0.05f), p(hx + 0.04f, hy + 0.05f), p(hx + 0.04f, hy - 0.05f), p(hx - 0.22f, hy - 0.05f))
            LightStyle.SWEPT -> listOf(p(hx + 0.06f, hy - 0.04f), p(hx - 0.42f * sig.lightLength, hy + 0.06f), p(hx - 0.30f * sig.lightLength, hy - 0.03f), p(hx + 0.04f, hy - 0.08f))
            LightStyle.SLIM -> listOf(p(hx + 0.07f, hy + 0.02f), p(hx - 0.40f * sig.lightLength, hy + 0.05f), p(hx - 0.40f * sig.lightLength, hy + 0.025f), p(hx + 0.07f, hy - 0.01f))
            LightStyle.POPUP -> listOf(p(hx - 0.40f, noseY + 0.035f), p(hx - 0.12f, noseY + 0.015f), p(hx - 0.12f, noseY + 0.005f), p(hx - 0.40f, noseY + 0.025f))
        }
        val drl = if (d.styleYear >= 2008 && d.headlights != LightStyle.POPUP) p(hx - 0.30f, hy - 0.10f) to p(hx + 0.02f, hy - 0.13f) else null
        val ty = yb - 0.04f
        val taillight = when {
            d.has("lb") -> listOf(p(0f, ty + 0.03f), p(0.28f, ty + 0.05f), p(0.28f, ty + 0.03f), p(0f, ty + 0.01f))
            d.rear == RearShape.SQUARE || d.rear == RearShape.HATCH -> {
                val reach = if (lang.wrapTail) 0.22f else 0.06f
                listOf(p(0.005f, ty + 0.10f), p(reach, ty + 0.10f), p(reach - 0.03f, ty + (if (lang.wrapTail) 0.02f else -0.14f)), p(0.005f, ty - 0.14f))
            }
            else -> { val reach = if (lang.wrapTail) 0.30f else 0.18f; listOf(p(0f, ty + 0.05f), p(reach, ty + 0.06f), p(reach - 0.02f, ty - 0.02f), p(0f, ty - 0.03f)) }
        }
        val spare = if (d.has("sw")) p(-0.09f, gc + (yb - gc) * 0.75f) to 0.30f else null

        // El techo cae y la línea de ventanillas sube hacia atrás según el modelo
        val roofSpan = (roofFrontX - roofRearX).coerceAtLeast(0.1f)
        fun dropAt(x: Float) = sig.roofDrop * ((roofFrontX - x) / roofSpan).coerceIn(0f, 1f)
        fun kickAt(x: Float) = sig.beltKick * ((cowlX - x) / cowlX).coerceIn(0f, 1f)
        if (d.rear != RearShape.OPEN && d.body != BodyStyle.VAN) {
            for (i in pts.indices) if (pts[i].y >= H - 0.001f && pts[i].x < roofFrontX - 0.01f) pts[i] = pts[i].copy(y = pts[i].y - dropAt(pts[i].x))
            for (w in windows.indices) windows[w] = windows[w].map { pt ->
                when {
                    pt.y >= top - 0.001f -> pt.copy(y = pt.y - dropAt(pt.x))
                    pt.y <= bottom + 0.001f -> pt.copy(y = pt.y + kickAt(pt.x))
                    else -> pt
                }
            }
            pillarFill = pillarFill?.map { pt -> if (pt.y >= H - 0.02f) pt.copy(y = pt.y - dropAt(pt.x)) else pt.copy(y = pt.y + kickAt(pt.x)) }
        }

        // Líneas de carácter de la marca (con la variación propia del modelo)
        val creases = mutableListOf<List<Offset>>()
        if (lang.shoulderCrease > 0f) {
            val yc = gc + (yb - gc) * lang.shoulderCrease + sig.creaseOffset
            creases += listOf(p(0.12f, yc + lang.creaseRise), p(L * 0.5f, yc + lang.creaseRise * 0.45f), p(L - 0.38f, yc))
        }
        if (lang.lowerCrease) {
            val yl = gc + 0.16f + sig.creaseOffset * 0.5f
            creases += listOf(p(xr + r + 0.12f, yl + 0.06f), p(xf - r - 0.15f, yl))
        }
        val haunches = if (lang.haunches) listOf(xr, xf).map { cx ->
            (0..10).map { i -> val a = Math.toRadians(25.0 + i * 13.0); p(cx + ((r + 0.11f) * cos(a)).toFloat(), r + ((r + 0.11f) * sin(a)).toFloat()) }
        } else emptyList()
        val handleY = yb - 0.07f
        val handleLen = if (lang.flushHandles) 0.20f else 0.14f
        val handles = buildList {
            add(p(bX + 0.14f, handleY) to p(bX + 0.14f + handleLen, handleY))
            if (!d.threeDoor && d.body != BodyStyle.VAN) {
                val rearDoorEnd = maxOf(xr + r + 0.05f, bX - 0.95f)
                add(p(rearDoorEnd + 0.12f, handleY) to p(rearDoorEnd + 0.12f + handleLen, handleY))
            }
        }
        val ms = sig.mirrorSize
        val mirror = listOf(p(cowlX - 0.04f, yb + 0.03f), p(cowlX - 0.04f - ms, yb + 0.05f), p(cowlX - 0.05f - ms * 0.9f, yb + 0.11f), p(cowlX - 0.02f, yb + 0.10f))
        val sill = if (d.body != BodyStyle.PICKUP) p(xr + r + 0.08f, gc + sig.sillHeight) to p(xf - r - 0.08f, gc + sig.sillHeight) else null
        val drlLeg = if (lang.lDrl && drl != null) drl.second to p(drl.second.x - 0.03f, drl.second.y + 0.10f) else null

        val minX = minOf(0f, spare?.let { it.first.x - it.second } ?: 0f)
        return CarGeometry(pts, windows, doorLines, p(0.08f, yb) to p(L - 0.25f, yb), listOf(p(xr, r), p(xf, r)), r,
            headlight, drl, taillight, extras, spare, minX, L, H + if (d.has("rr")) 0.06f else 0.015f,
            signature = sig, creases = creases, haunches = haunches, handles = handles, mirror = mirror, sill = sill,
            pillarFill = pillarFill, drlLeg = drlLeg, windowCorner = if (lang.roundWindows) 1.2f else 0.4f,
            floorY = gc, beltY = yb, cowlX = cowlX, roofFrontX = roofFrontX, roofRearX = roofRearX)
    }

    private fun circle(cx: Float, cy: Float, rad: Float): List<Offset> =
        (0 until 16).map { i -> val a = Math.PI * 2 * i / 16; Offset(cx + (rad * Math.cos(a)).toFloat(), cy + (rad * Math.sin(a)).toFloat()) }

    // ------------------------------------------------------------------ datos

    private fun findGenerations(brand: String?, model: String?): Pair<String, List<CarGeneration>>? {
        val m = norm(model)
        if (m.isEmpty()) return null
        val brandKey = norm(brand)
        val candidates = parsed[brandKey]?.let { listOf(it) } ?: parsed.values.toList()
        for (models in candidates) models[m]?.let { return m to it }
        // "Golf GTI", "Serie 3 Touring", "Leon ST" → modelo base más largo que encaje
        val prefix = candidates.flatMap { it.entries }
            .filter { (key, _) -> listOf(" ", "-", "/").any { sep -> m.startsWith(key + sep) } }
            .maxByOrNull { it.key.length }
        return prefix?.let { it.key to it.value }
    }

    internal fun parseGenerations(spec: String): List<CarGeneration> {
        val raw = spec.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { part ->
            val tokens = part.split(Regex("\\s+"))
            var i = 0
            val code = if (!Regex("^(19|20)\\d\\d$").matches(tokens[0])) tokens[i++] else null
            val from = tokens[i++].toInt()
            val (l, h, wb) = tokens[i++].split('/').map { it.toFloat() }
            var facelift: Int? = null; var body: BodyStyle? = null; val traits = mutableSetOf<String>()
            tokens.drop(i).forEach { tk ->
                when {
                    Regex("^r(19|20)\\d\\d$").matches(tk) -> facelift = tk.drop(1).toInt()
                    tk.startsWith("b:") -> body = bodyCode(tk.drop(2))
                    else -> traits += tk
                }
            }
            CarGeneration(code, from, null, l, h, wb, facelift, body, traits)
        }.sortedBy { it.fromYear }
        // La producción se solapa: una generación se fabrica hasta el año en que llega la siguiente
        return raw.mapIndexed { idx, g -> g.copy(toYear = raw.getOrNull(idx + 1)?.fromYear) }
    }

    private fun bodyCode(c: String) = when (c) {
        "MI" -> BodyStyle.MICRO; "HB" -> BodyStyle.HATCHBACK; "SD" -> BodyStyle.SEDAN; "ES" -> BodyStyle.ESTATE
        "SUV" -> BodyStyle.SUV; "OFF" -> BodyStyle.OFFROAD; "CP" -> BodyStyle.COUPE; "CV" -> BodyStyle.CONVERTIBLE
        "MPV" -> BodyStyle.MPV; "VAN" -> BodyStyle.VAN; "PU" -> BodyStyle.PICKUP
        else -> error("Carrocería desconocida: $c")
    }

    /** Medidas típicas para modelos que no están en el catálogo, ajustadas a la época. */
    private fun defaultDims(body: BodyStyle, year: Int): Triple<Float, Float, Float> {
        val f = 0.93f + 0.07f * ((year - 1975) / 50f).coerceIn(0f, 1f)
        val (l, h, wb) = when (body) {
            BodyStyle.MICRO -> Triple(3.60f, 1.50f, 2.40f)
            BodyStyle.HATCHBACK -> Triple(4.20f, 1.46f, 2.60f)
            BodyStyle.SEDAN -> Triple(4.70f, 1.45f, 2.80f)
            BodyStyle.ESTATE -> Triple(4.70f, 1.48f, 2.80f)
            BodyStyle.SUV -> Triple(4.50f, 1.65f, 2.68f)
            BodyStyle.OFFROAD -> Triple(4.60f, 1.85f, 2.70f)
            BodyStyle.COUPE -> Triple(4.50f, 1.32f, 2.65f)
            BodyStyle.CONVERTIBLE -> Triple(4.30f, 1.30f, 2.50f)
            BodyStyle.MPV -> Triple(4.40f, 1.65f, 2.70f)
            BodyStyle.VAN -> Triple(4.60f, 1.85f, 2.80f)
            BodyStyle.PICKUP -> Triple(5.30f, 1.82f, 3.10f)
            BodyStyle.MOTO -> Triple(2.05f, 1.10f, 1.40f)
        }
        return Triple(l * f, h, wb * f)
    }

    internal fun norm(s: String?): String =
        Normalizer.normalize(s.orEmpty().trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
