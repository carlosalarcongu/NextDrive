package com.carlosalarcongu.nextdrive.ui

/** Diseño de llanta. */
enum class WheelStyle { FIVE, SPLIT_FIVE, DOUBLE_FIVE, MULTI, TURBINE, AERO, MESH, Y_SPOKE, STEEL }

/** Forma del pilar C / borde trasero de las ventanillas. */
enum class CPillar { NORMAL, THICK, HOFMEISTER, FLOATING, SHARK }

/**
 * Lenguaje de diseño de una marca visto de perfil: las líneas que hacen reconocible un coche aunque
 * se vea solo su silueta (la "tornado line" de Audi, el codo Hofmeister de BMW, la línea que cae de
 * Mercedes, las llantas de cada casa…).
 */
data class DesignLanguage(
    /** Línea de carácter bajo las ventanillas: altura relativa entre cintura y bajos (0 = sin línea). */
    val shoulderCrease: Float,
    /** La línea sube (+) o cae (−) hacia atrás, en metros a lo largo del coche. */
    val creaseRise: Float = 0f,
    /** Segunda línea más baja (puertas). */
    val lowerCrease: Boolean = false,
    /** Abultamiento sobre los pasos de rueda (caderas). */
    val haunches: Boolean = false,
    val cPillar: CPillar = CPillar.NORMAL,
    val wheels: List<WheelStyle> = listOf(WheelStyle.FIVE),
    /** Faro alargado hacia atrás (×), firma de luz diurna en forma de L, piloto que se mete en el portón. */
    val lightReach: Float = 1f,
    val lDrl: Boolean = false,
    val wrapTail: Boolean = false,
    /** Ventanillas con esquinas muy redondeadas. */
    val roundWindows: Boolean = false,
    /** Tiradores enrasados (eléctricos y deportivos modernos). */
    val flushHandles: Boolean = false
)

/** Rasgos propios de un modelo concreto dentro de su marca (y de su generación). */
data class ModelSignature(
    val language: DesignLanguage,
    val wheel: WheelStyle,
    val creaseOffset: Float,
    val sillHeight: Float,
    val lightLength: Float,
    val pillarFactor: Float,
    val mirrorSize: Float,
    val badge: Boolean,
    /** La línea inferior de las ventanillas sube hacia atrás (m). */
    val beltKick: Float,
    /** El techo baja hacia atrás (m). */
    val roofDrop: Float,
    /** Huella estable del modelo (sirve para comprobar que dos modelos no se dibujan igual). */
    val fingerprint: Int
)

object CarSignatures {

    private val languages: Map<String, DesignLanguage> = mapOf(
        "volkswagen" to DesignLanguage(0.78f, creaseRise = 0.02f, cPillar = CPillar.THICK, wheels = listOf(WheelStyle.SPLIT_FIVE, WheelStyle.FIVE, WheelStyle.MULTI), lightReach = 1.0f),
        "audi" to DesignLanguage(0.86f, creaseRise = 0.0f, haunches = true, cPillar = CPillar.SHARK, wheels = listOf(WheelStyle.DOUBLE_FIVE, WheelStyle.MULTI, WheelStyle.Y_SPOKE), lightReach = 1.25f, lDrl = true),
        "seat" to DesignLanguage(0.80f, creaseRise = 0.03f, lowerCrease = true, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.SPLIT_FIVE), lightReach = 1.15f, wrapTail = true),
        "cupra" to DesignLanguage(0.80f, creaseRise = 0.04f, lowerCrease = true, haunches = true, cPillar = CPillar.SHARK, wheels = listOf(WheelStyle.TURBINE, WheelStyle.Y_SPOKE), lightReach = 1.2f, wrapTail = true),
        "skoda" to DesignLanguage(0.82f, lowerCrease = true, wheels = listOf(WheelStyle.MULTI, WheelStyle.TURBINE, WheelStyle.FIVE), lightReach = 1.1f),
        "bmw" to DesignLanguage(0.70f, creaseRise = 0.05f, lowerCrease = true, cPillar = CPillar.HOFMEISTER, wheels = listOf(WheelStyle.MULTI, WheelStyle.Y_SPOKE, WheelStyle.DOUBLE_FIVE), lightReach = 1.15f, lDrl = true),
        "mini" to DesignLanguage(0f, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.MULTI, WheelStyle.TURBINE), lightReach = 0.8f, roundWindows = true),
        "mercedes-benz" to DesignLanguage(0.62f, creaseRise = -0.06f, haunches = true, wheels = listOf(WheelStyle.DOUBLE_FIVE, WheelStyle.MULTI, WheelStyle.FIVE), lightReach = 1.2f, wrapTail = true),
        "peugeot" to DesignLanguage(0.74f, creaseRise = 0.06f, lowerCrease = true, cPillar = CPillar.SHARK, wheels = listOf(WheelStyle.TURBINE, WheelStyle.DOUBLE_FIVE), lightReach = 1.3f, lDrl = true),
        "citroen" to DesignLanguage(0.40f, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.AERO, WheelStyle.MULTI), lightReach = 0.9f, roundWindows = true),
        "ds automobiles" to DesignLanguage(0.70f, creaseRise = 0.03f, cPillar = CPillar.SHARK, wheels = listOf(WheelStyle.MESH, WheelStyle.TURBINE), lightReach = 1.25f, lDrl = true),
        "opel" to DesignLanguage(0.66f, creaseRise = 0.05f, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.FIVE), lightReach = 1.1f),
        "renault" to DesignLanguage(0.55f, creaseRise = 0.02f, haunches = true, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.AERO, WheelStyle.FIVE), lightReach = 1.0f, lDrl = true, wrapTail = true),
        "dacia" to DesignLanguage(0.60f, wheels = listOf(WheelStyle.STEEL, WheelStyle.FIVE), lightReach = 0.9f),
        "fiat" to DesignLanguage(0.35f, wheels = listOf(WheelStyle.MULTI, WheelStyle.FIVE), lightReach = 0.8f, roundWindows = true),
        "abarth" to DesignLanguage(0.35f, wheels = listOf(WheelStyle.MULTI, WheelStyle.FIVE, WheelStyle.SPLIT_FIVE, WheelStyle.Y_SPOKE), lightReach = 0.8f, roundWindows = true),
        "alfa romeo" to DesignLanguage(0.66f, creaseRise = 0.04f, haunches = true, wheels = listOf(WheelStyle.TURBINE, WheelStyle.FIVE), lightReach = 1.1f, flushHandles = true),
        "ford" to DesignLanguage(0.72f, creaseRise = 0.07f, lowerCrease = true, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.FIVE, WheelStyle.MULTI), lightReach = 1.2f),
        "toyota" to DesignLanguage(0.76f, creaseRise = 0.08f, lowerCrease = true, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.TURBINE, WheelStyle.Y_SPOKE, WheelStyle.FIVE), lightReach = 1.3f),
        "lexus" to DesignLanguage(0.74f, creaseRise = 0.06f, lowerCrease = true, cPillar = CPillar.SHARK, wheels = listOf(WheelStyle.MULTI, WheelStyle.TURBINE), lightReach = 1.3f, lDrl = true),
        "honda" to DesignLanguage(0.70f, creaseRise = 0.04f, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.FIVE), lightReach = 1.15f),
        "nissan" to DesignLanguage(0.68f, creaseRise = 0.06f, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.TURBINE, WheelStyle.Y_SPOKE), lightReach = 1.2f, lDrl = true),
        "hyundai" to DesignLanguage(0.76f, creaseRise = 0.03f, lowerCrease = true, wheels = listOf(WheelStyle.TURBINE, WheelStyle.AERO, WheelStyle.MULTI), lightReach = 1.2f, wrapTail = true),
        "kia" to DesignLanguage(0.74f, creaseRise = 0.04f, lowerCrease = true, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.TURBINE, WheelStyle.Y_SPOKE, WheelStyle.AERO), lightReach = 1.25f, wrapTail = true),
        "mazda" to DesignLanguage(0f, haunches = true, wheels = listOf(WheelStyle.FIVE, WheelStyle.Y_SPOKE), lightReach = 1.3f),
        "volvo" to DesignLanguage(0.72f, haunches = true, wheels = listOf(WheelStyle.FIVE, WheelStyle.TURBINE, WheelStyle.MULTI), lightReach = 1.1f, lDrl = true),
        "tesla" to DesignLanguage(0f, wheels = listOf(WheelStyle.AERO, WheelStyle.TURBINE), lightReach = 1.25f, flushHandles = true),
        "byd" to DesignLanguage(0.70f, creaseRise = 0.03f, wheels = listOf(WheelStyle.AERO, WheelStyle.TURBINE), lightReach = 1.25f, flushHandles = true, wrapTail = true),
        "porsche" to DesignLanguage(0f, haunches = true, wheels = listOf(WheelStyle.FIVE, WheelStyle.DOUBLE_FIVE), lightReach = 1.0f, wrapTail = true),
        "ferrari" to DesignLanguage(0.4f, creaseRise = 0.06f, haunches = true, wheels = listOf(WheelStyle.FIVE, WheelStyle.SPLIT_FIVE), lightReach = 1.3f, flushHandles = true),
        "lamborghini" to DesignLanguage(0.5f, creaseRise = 0.08f, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.TURBINE), lightReach = 1.4f, flushHandles = true),
        "land rover" to DesignLanguage(0.82f, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.FIVE, WheelStyle.SPLIT_FIVE), lightReach = 1.0f),
        "jeep" to DesignLanguage(0.6f, wheels = listOf(WheelStyle.FIVE, WheelStyle.STEEL), lightReach = 0.8f),
        "suzuki" to DesignLanguage(0.6f, cPillar = CPillar.FLOATING, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.STEEL), lightReach = 1.0f),
        "mitsubishi" to DesignLanguage(0.66f, creaseRise = 0.05f, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.FIVE), lightReach = 1.1f),
        "subaru" to DesignLanguage(0.64f, haunches = true, wheels = listOf(WheelStyle.Y_SPOKE, WheelStyle.FIVE), lightReach = 1.1f)
    )

    private val default = DesignLanguage(0.66f, creaseRise = 0.02f, wheels = listOf(WheelStyle.FIVE, WheelStyle.Y_SPOKE, WheelStyle.MULTI))

    fun languageFor(brand: String?): DesignLanguage = languages[CarDesigns.norm(brand)] ?: default

    /** Firma de un modelo y generación: estable (siempre igual para el mismo coche) y distinta entre modelos. */
    fun signatureFor(d: CarDesign): ModelSignature {
        val lang = languageFor(d.brand)
        val key = "${CarDesigns.norm(d.brand)}|${CarDesigns.norm(d.model)}|${d.generation?.code ?: d.generation?.fromYear ?: ""}"
        val h = stableHash(key)
        fun unit(shift: Int) = ((h ushr shift) and 0xFF) / 255f // 0..1
        // Llanta: la posición del modelo en el catálogo de su marca garantiza que dos modelos
        // vecinos (Golf y Polo, A3 y A4…) no lleven la misma; la generación la hace variar
        val catalogIndex = CarCatalog.brands.entries.firstOrNull { CarDesigns.norm(it.key) == CarDesigns.norm(d.brand) }?.value
            ?.let { list ->
                val m = CarDesigns.norm(d.model)
                list.indexOfFirst { CarDesigns.norm(it.name) == m }.takeIf { it >= 0 }
                    ?: list.indexOfFirst { m.startsWith(CarDesigns.norm(it.name) + " ") }.takeIf { it >= 0 }
            } ?: (h ushr 3)
        val genIndex = d.generation?.let { g -> CarDesigns.generationsFor(d.brand, d.model).indexOf(g) }?.coerceAtLeast(0) ?: 0
        val wheel = when {
            d.styleYear < 1985 -> WheelStyle.STEEL
            d.body == BodyStyle.VAN -> if (unit(0) < 0.6f) WheelStyle.STEEL else lang.wheels.first()
            else -> lang.wheels[(catalogIndex + genIndex).mod(lang.wheels.size)]
        }
        return ModelSignature(
            language = lang,
            wheel = wheel,
            creaseOffset = (unit(8) - 0.5f) * 0.06f,
            sillHeight = 0.05f + unit(16) * 0.05f,
            lightLength = lang.lightReach * (0.85f + unit(24) * 0.3f),
            pillarFactor = 0.85f + unit(4) * 0.35f,
            mirrorSize = 0.10f + unit(12) * 0.05f,
            badge = d.styleYear >= 1960,
            beltKick = unit(20) * 0.07f,
            roofDrop = unit(28) * 0.05f,
            fingerprint = h
        )
    }

    /** Hash FNV-1a: estable entre ejecuciones y dispositivos (String.hashCode también lo es, pero así es explícito). */
    private fun stableHash(s: String): Int {
        var h = 0x811C9DC5.toInt()
        for (c in s) { h = h xor c.code; h *= 0x01000193 }
        return h
    }
}
