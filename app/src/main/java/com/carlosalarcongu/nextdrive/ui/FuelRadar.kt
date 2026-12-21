package com.carlosalarcongu.nextdrive.ui

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Resumen de precios del radar para el combustible elegido. */
data class RadarSummary(val count: Int, val cheapest: GasStationData?, val average: Double?, val savingPerTank: Double?)

/**
 * Lógica del radar de repostaje, separada de la pantalla para poder probarla:
 * lectura del JSON oficial del Ministerio, distancias, filtrado, orden y caché diaria.
 */
object FuelRadar {

    const val API_URL = "https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/"
    const val MAX_RADIUS_KM = 60.0
    val FUELS = listOf("Gasolina 95", "Gasolina 98", "Diésel", "Eléctrico")

    /** Precio publicado ("1,459", "1.459", "" o ausente) en euros, o null si no hay. */
    fun parsePrice(raw: String?): Double? = raw?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 0.3..5.0 }

    private fun parseCoord(raw: String?): Double? = raw?.trim()?.replace(',', '.')?.toDoubleOrNull()

    /** Distancia en metros entre dos coordenadas (fórmula del semiverseno). */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return (2 * r * asin(sqrt(a))).toFloat()
    }

    /**
     * Estaciones a menos de [maxKm] de la posición. Una estación con datos incompletos se
     * descarta sin estropear las demás. Lanza excepción solo si el JSON no es del Ministerio.
     */
    fun parseStations(json: String, refLat: Double, refLon: Double, maxKm: Double = MAX_RADIUS_KM): List<GasStationData> {
        val array: JSONArray = JSONObject(json).getJSONArray("ListaEESSPrecio")
        val degWindow = maxKm / 100.0 + 0.05 // filtro rápido antes de calcular la distancia
        val out = ArrayList<GasStationData>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val lat = parseCoord(item.optString("Latitud")) ?: continue
            val lon = parseCoord(item.optString("Longitud (WGS84)")) ?: continue
            if (kotlin.math.abs(lat - refLat) > degWindow || kotlin.math.abs(lon - refLon) > degWindow * 1.4) continue
            val dist = distanceMeters(refLat, refLon, lat, lon)
            if (dist > maxKm * 1000) continue
            val p95 = parsePrice(item.optString("Precio Gasolina 95 E5"))
            val p98 = parsePrice(item.optString("Precio Gasolina 98 E5"))
            val pDiesel = parsePrice(item.optString("Precio Gasoleo A"))
            if (p95 == null && p98 == null && pDiesel == null) continue
            val brand = item.optString("Rótulo").trim().ifEmpty { "Gasolinera" }
            out += GasStationData(
                name = brand, brand = brand, lat = lat, lon = lon,
                price95 = p95 ?: 0.0, price98 = p98 ?: 0.0, priceDiesel = pDiesel ?: 0.0, priceElectric = 0.0,
                distanceMeters = dist,
                address = listOf(item.optString("Dirección"), item.optString("Municipio")).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", "),
                schedule = item.optString("Horario").trim()
            )
        }
        return out
    }

    fun priceFor(s: GasStationData, fuel: String): Double = when (fuel) {
        "Eléctrico" -> s.priceElectric
        "Gasolina 98" -> s.price98
        "Diésel" -> s.priceDiesel
        else -> s.price95
    }

    /** Estaciones dentro del radio que venden ese combustible, de más barata a más cara (y más cercana si empatan). */
    fun visible(stations: List<GasStationData>, fuel: String, radiusKm: Float): List<GasStationData> =
        stations.filter { it.distanceMeters <= radiusKm * 1000f && priceFor(it, fuel) > 0.0 }
            .sortedWith(compareBy({ priceFor(it, fuel) }, { it.distanceMeters }))

    /** Barata, media y ahorro de llenar un depósito de [tankLiters] en la más barata frente a la media. */
    fun summary(visible: List<GasStationData>, fuel: String, tankLiters: Double = 50.0): RadarSummary {
        if (visible.isEmpty()) return RadarSummary(0, null, null, null)
        val prices = visible.map { priceFor(it, fuel) }
        val avg = prices.average()
        val cheapest = visible.minWith(compareBy({ priceFor(it, fuel) }, { it.distanceMeters }))
        return RadarSummary(visible.size, cheapest, avg, ((avg - priceFor(cheapest, fuel)) * tankLiters).coerceAtLeast(0.0))
    }

    /** Los precios se publican a diario: la copia guardada vale para el mismo día. */
    fun isCacheFresh(cachedDay: String?, today: String, cacheFile: File): Boolean =
        cachedDay == today && cacheFile.exists() && cacheFile.length() > 0
}
