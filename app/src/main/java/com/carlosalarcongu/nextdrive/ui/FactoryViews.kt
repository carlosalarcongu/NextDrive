package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.graphics.BitmapFactory

/** Lados desde los que se puede pedir ver el holograma y el giro al que corresponden (0 = de perfil, mirando a la derecha). */
internal enum class HoloSide(val label: String, val yaw: Float) { FRONT("Delantera", -62f), SIDE("Lateral", 0f), REAR("Trasera", 62f) }

/** Foto libre de la delantera o la trasera de un diseño de fábrica, con su autor. [yaw] = giro aproximado desde el que se hizo. */
internal data class FactoryView(val design: String, val side: HoloSide, val yaw: Float, val author: String, val license: String, val licenseUrl: String, val sourceUrl: String) {
    val asset: String get() = "holo/${design}_${if (side == HoloSide.FRONT) "f" else "r"}.webp"
    val key: String get() = "$PREFIX$asset"
    companion object { const val PREFIX = "vista:" }
}

/** Índice de vistas adicionales (`assets/holo/views.tsv`). Los diseños que no salen usan la reconstrucción 3D para ese lado. */
internal object FactoryViews {
    @Volatile private var loaded: Map<String, List<FactoryView>>? = null

    fun all(context: Context): Map<String, List<FactoryView>> = loaded ?: synchronized(this) {
        loaded ?: runCatching { context.assets.open("holo/views.tsv").bufferedReader().use { parse(it.readText()) } }.getOrDefault(emptyList()).groupBy { it.design }.also { loaded = it }
    }
    fun of(context: Context, design: FactoryDesign?): List<FactoryView> = design?.let { all(context)[it.id] }.orEmpty()

    internal fun parse(tsv: String): List<FactoryView> = tsv.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
        val c = line.split('\t'); require(c.size == 7) { "Línea con ${c.size} columnas: $line" }
        FactoryView(c[0], if (c[1] == "F") HoloSide.FRONT else HoloSide.REAR, c[2].toFloat(), c[3], c[4], c[5], c[6])
    }.toList()

    fun loadLayers(context: Context, key: String): HoloLayers? = HoloImages.get(key)
        ?: runCatching { context.assets.open(key.removePrefix(FactoryView.PREFIX)).use { BitmapFactory.decodeStream(it) } }.getOrNull()?.let(HoloImages::layers)?.also { HoloImages.put(key, it) }
}
