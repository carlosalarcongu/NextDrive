package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Diseño de fábrica de una generación concreta: una fotografía libre (Wikimedia Commons) de ese
 * modelo, recortada y en escala de grises, que el holograma proyecta tal cual.
 */
data class FactoryDesign(
    val id: String, val brand: String, val models: List<String>, val fromYear: Int, val toYear: Int?,
    /** Palabras tras el nombre que indican otro coche distinto (p. ej. "e-tech" en el Mégane). */
    val exclude: Set<String>,
    val author: String, val license: String, val licenseUrl: String, val sourceUrl: String,
    /** Aclaración cuando la foto no es exactamente del modelo (versión hermana con el mismo diseño). */
    val note: String?
) {
    val asset: String get() = "holo/$id.webp"
    val years: String get() = if (toYear == null) "$fromYear–actualidad" else "$fromYear–$toYear"
    val title: String get() = "$brand ${models.first()} ($years)"
}

/**
 * Índice de diseños de fábrica incluidos en la app (`assets/holo/index.tsv`). Solo contiene
 * generaciones con foto revisada; para el resto, la app muestra la silueta y avisa de ello.
 */
object FactoryDesigns {
    @Volatile private var loaded: List<FactoryDesign>? = null
    private val bitmaps = LruCache<String, ImageBitmap>(12)

    fun all(context: Context): List<FactoryDesign> = loaded ?: synchronized(this) {
        loaded ?: runCatching { context.assets.open("holo/index.tsv").bufferedReader().use { parse(it.readText()) } }.getOrDefault(emptyList()).also { loaded = it }
    }

    internal fun parse(tsv: String): List<FactoryDesign> = tsv.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
        val c = line.split('\t')
        require(c.size == 11) { "Línea con ${c.size} columnas: $line" }
        FactoryDesign(
            id = c[0], brand = c[1], models = c[2].split(','), fromYear = c[3].toInt(), toYear = c[4].toIntOrNull(),
            exclude = c[5].split(',').filter { it.isNotBlank() }.toSet(),
            author = c[6], license = c[7], licenseUrl = c[8], sourceUrl = c[9], note = c[10].ifBlank { null }
        )
    }.toList()

    /** Palabras que cambian la carrocería: la foto del modelo base ya no sería su diseño. */
    private val otherBody = setOf(
        "cabrio", "cabriolet", "spider", "spyder", "roadster", "descapotable", "convertible", "coupe", "cc", "avant", "touring", "tourer", "sportstourer",
        "familiar", "estate", "kombi", "sw", "break", "variant", "wagon", "shooting", "allroad", "alltrack", "grandtour", "sedan", "limousine", "saloon",
        "cross", "plus", "sportsvan", "allspace", "verso", "scenic", "st", "pickup", "coach", "combi"
    )
    private val mercedesNumber = Regex("^(a|b|c|e|s|g|v|x|r|m|ml|cla|cls|clk|gla|glb|glc|gle|gls|glk|gl|slk|slc|sl|eqa|eqb|eqc|eqe|eqs)[ -]?\\d{2,3}\\b(.*)$")

    /**
     * Diseño de fábrica del vehículo, o null si no hay foto de su generación. Es estricto a propósito:
     * ante la duda (otra carrocería, año fuera de rango) devuelve null en vez de un coche parecido.
     */
    fun find(designs: List<FactoryDesign>, brand: String?, model: String?, year: Int?): FactoryDesign? {
        val b = brandKey(brand); val m = CarDesigns.norm(model)
        if (b.isEmpty() || m.isEmpty()) return null
        val names = buildList {
            add(m)
            // "C220 CDI", "CLA 200" → Clase C, Clase CLA
            if (b == "mercedes-benz") mercedesNumber.matchEntire(m)?.let { add("clase ${it.groupValues[1]}${it.groupValues[2]}") }
        }
        val matches = designs.filter { brandKey(it.brand) == b }.flatMap { d ->
            d.models.mapNotNull { raw ->
                val key = CarDesigns.norm(raw)
                val rest = names.firstNotNullOfOrNull { n -> if (n == key) "" else if (listOf(" ", "-", "/").any { n.startsWith(key + it) }) n.substring(key.length) else null } ?: return@mapNotNull null
                val extra = rest.trim(' ', '-', '/')
                val words = extra.split(Regex("[^a-z0-9]+")).toSet()
                if (words.any { it in otherBody } || d.exclude.any { extra.contains(it) }) null else Triple(d, key.length, d.fromYear)
            }
        }
        // El nombre más específico manda ("Prius Plus" antes que "Prius")
        val longest = matches.maxOfOrNull { it.second } ?: return null
        val gens = matches.filter { it.second == longest }.map { it.first }.sortedBy { it.fromYear }
        if (year == null) return gens.last()
        return gens.lastOrNull { year >= it.fromYear && (it.toYear == null || year <= it.toYear) }
    }

    fun find(context: Context, brand: String?, model: String?, year: Int?) = find(all(context), brand, model, year)

    private fun brandKey(brand: String?): String = when (val n = CarDesigns.norm(brand)) {
        "mercedes", "mercedes benz", "mb" -> "mercedes-benz"
        "vw" -> "volkswagen"
        else -> n
    }

    internal fun cachedImage(design: FactoryDesign): ImageBitmap? = bitmaps.get(design.id)

    internal fun loadImage(context: Context, design: FactoryDesign): ImageBitmap? = cachedImage(design)
        ?: runCatching { context.assets.open(design.asset).use { BitmapFactory.decodeStream(it) } }.getOrNull()?.asImageBitmap()?.also { bitmaps.put(design.id, it) }
}

/** Foto de fábrica lista para proyectar, o null mientras carga o si no la hay. */
@Composable
internal fun rememberFactoryImage(design: FactoryDesign?): ImageBitmap? {
    val context = LocalContext.current
    var image by remember(design?.id) { mutableStateOf(design?.let { FactoryDesigns.cachedImage(it) }) }
    LaunchedEffect(design?.id) { if (design != null && image == null) image = withContext(Dispatchers.IO) { FactoryDesigns.loadImage(context, design) } }
    return image
}
