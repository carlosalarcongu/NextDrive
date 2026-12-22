package com.carlosalarcongu.nextdrive.ui

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos

/** Zona del mapa, en grados. */
data class GeoBox(val north: Double, val east: Double, val south: Double, val west: Double) {
    companion object {
        fun around(lat: Double, lon: Double, km: Double): GeoBox {
            val dLat = km / 111.2; val dLon = km / (111.2 * cos(Math.toRadians(lat)).coerceAtLeast(0.1))
            return GeoBox(lat + dLat, lon + dLon, lat - dLat, lon - dLon)
        }
    }
}

/** Un punto del mapa de recarga: una estación ([id] no nulo) o un grupo que se abre al acercarse. */
data class ChargeMarker(val id: String?, val name: String, val lat: Double, val lon: Double, val status: String?, val chargers: Int) {
    val isCluster: Boolean get() = id == null
}

/** Estación de recarga con sus datos públicos. [pricePerKwh] y [maxKw] son null si el operador no los publica. */
data class ChargeStation(
    val id: String, val name: String, val operator: String, val address: String, val lat: Double, val lon: Double,
    val total: Int, val available: Int, val connectors: List<String>, val maxKw: Double?, val pricePerKwh: Double?,
    val open24h: Boolean, val distanceMeters: Float
)

/**
 * Puntos de recarga eléctrica reales. La fuente es **REVE**, el mapa oficial del Ministerio para la
 * Transición Ecológica y Red Eléctrica (mapareve.es), con disponibilidad en vivo y el precio que
 * publica cada operador. Si no responde, se usa el registro del Geoportal de gasolineras, que solo
 * sitúa los puntos. Se pide únicamente la zona visible.
 */
object ChargingRadar {
    const val REVE = "https://www.mapareve.es/api/public/v1"
    const val GEOPORTAL = "https://geoportalgasolineras.es/geoportal/rest/busquedaPostesElectricosMapaRipree"
    const val PAGE = 10
    /** Mitad del lado de la búsqueda del listado: crece hasta reunir bastantes estaciones. */
    val LIST_KM = listOf(1.0, 3.0, 8.0, 20.0)

    /** REVE rechaza zonas grandes para el zoom pedido: se pide como mucho el que admite ese tamaño. */
    fun zoomFor(box: GeoBox, mapZoom: Double): Int {
        val km = maxOf(box.north - box.south, (box.east - box.west) * cos(Math.toRadians(box.north))) * 111.2
        val max = when { km <= 4.5 -> 17; km <= 11 -> 16; km <= 22 -> 14; km <= 55 -> 12; km <= 130 -> 10; km <= 400 -> 8; else -> 6 }
        return mapZoom.toInt().coerceIn(5, max)
    }

    fun boxBody(b: GeoBox, zoom: Int): String = JSONObject()
        .put("latitude_ne", b.north).put("longitude_ne", b.east).put("latitude_sw", b.south).put("longitude_sw", b.west).put("zoom", zoom).toString()

    fun parseMarkers(json: String): List<ChargeMarker> {
        val arr = JSONArray(json)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val loc = o.optJSONObject("location")
            val lat = o.optDouble("latitude"); val lon = o.optDouble("longitude")
            if (lat.isNaN() || lon.isNaN()) return@mapNotNull null
            ChargeMarker(loc?.text("id"), loc?.text("name").orEmpty(), lat, lon, loc?.text("status"), o.optInt("total_evse", 1).coerceAtLeast(1))
        }
    }

    fun parseStation(o: JSONObject, refLat: Double, refLon: Double): ChargeStation? {
        val id = o.text("id") ?: return null
        val c = o.optJSONObject("coordinates") ?: return null
        val lat = c.optString("latitude").toDoubleOrNull() ?: return null; val lon = c.optString("longitude").toDoubleOrNull() ?: return null
        val evses = o.optJSONArray("evses").objects()
        val connectors = evses.flatMap { it.optJSONArray("connectors").objects() }
        val prices = connectors.flatMap { it.optJSONArray("tariffs").objects() }.flatMap { it.optJSONObject("tariff")?.optJSONArray("elements").objects() }
            .flatMap { it.optJSONArray("price_components").objects() }
            .filter { it.optString("type") == "ENERGY" }.map { it.optDouble("price") }.filter { it in 0.01..3.0 }
        return ChargeStation(
            id = id, name = stationName(o.text("name"), o.text("address")), operator = o.optJSONObject("owner")?.text("name").orEmpty(),
            address = listOfNotNull(o.text("address"), o.text("postal_code")).joinToString(", "), lat = lat, lon = lon,
            total = evses.size.coerceAtLeast(o.optInt("total_evse")), available = evses.count { it.optString("status") == "AVAILABLE" },
            connectors = connectors.mapNotNull { connectorName(it.text("standard")) }.distinct(),
            maxKw = connectors.maxOfOrNull { it.optDouble("max_electric_power", 0.0) }?.takeIf { it > 0 }?.div(1000.0),
            pricePerKwh = prices.minOrNull(), open24h = o.optJSONObject("opening_times")?.optBoolean("twentyfourseven") == true,
            distanceMeters = FuelRadar.distanceMeters(refLat, refLon, lat, lon)
        )
    }

    fun parseStations(json: String, refLat: Double, refLon: Double): List<ChargeStation> =
        JSONObject(json).optJSONArray("data").objects().mapNotNull { parseStation(it, refLat, refLon) }

    /** Registro del geoportal (una provincia entera): solo posición, recortada a la zona. */
    fun parseGeoportal(json: String, box: GeoBox): List<ChargeMarker> =
        JSONObject(json).optJSONObject("postesElectricos")?.optJSONArray("listaPostesElectricos").objects().mapNotNull { o ->
            val lat = o.optDouble("coordenadaY_dec"); val lon = o.optDouble("coordenadaX_dec")
            if (lat.isNaN() || lat !in box.south..box.north || lon !in box.west..box.east) null
            else ChargeMarker("geo_" + o.optLong("id"), "Punto de recarga", lat, lon, null, 1)
        }

    /** Puntos de la zona visible del mapa. */
    fun markers(box: GeoBox, mapZoom: Double, post: (String, String) -> String, cache: RadarCache? = null): List<ChargeMarker> {
        val live = runCatching { parseMarkers(post("$REVE/markers", boxBody(box, zoomFor(box, mapZoom)))) }
        if (live.isSuccess) return live.getOrThrow()
        val lat = (box.north + box.south) / 2; val lon = (box.east + box.west) / 2
        val prov = FuelRadar.provincesNear(lat, lon, max = 1).first()
        val json = cache?.fresh("ev_$prov") ?: runCatching { post(GEOPORTAL, FuelRadar.geoportalBody(prov, 1)).also { cache?.store("ev_$prov", it) } }.getOrElse { cache?.any("ev_$prov") ?: throw live.exceptionOrNull()!! }
        // Sin agrupar serían miles en el mapa: los más cercanos al centro
        return parseGeoportal(json, box).sortedBy { FuelRadar.distanceMeters(lat, lon, it.lat, it.lon) }.take(150)
    }

    /** Estaciones más cercanas, con precio y potencia. Amplía la zona hasta juntar suficientes. */
    fun nearest(lat: Double, lon: Double, radiusKm: Double, post: (String, String) -> String, want: Int = 12, maxPages: Int = 4): List<ChargeStation> {
        val sizes = LIST_KM.filter { it < radiusKm } + radiusKm.coerceAtMost(20.0)
        for ((i, km) in sizes.withIndex()) {
            val body = boxBody(GeoBox.around(lat, lon, km), 12)
            val first = JSONObject(post("$REVE/locations?page=1&per_page=$PAGE", body))
            val total = first.optJSONObject("pagination")?.optInt("total_count") ?: 0
            if (total < want && i < sizes.lastIndex) continue
            val pages = minOf(maxPages, first.optJSONObject("pagination")?.optInt("total_pages") ?: 1)
            val rest = (2..pages).map { post("$REVE/locations?page=$it&per_page=$PAGE", body) }
            return (listOf(first.toString()) + rest).flatMap { parseStations(it, lat, lon) }.distinctBy { it.id }
                .filter { it.distanceMeters <= radiusKm * 1000 }.sortedBy { it.distanceMeters }
        }
        return emptyList()
    }

    fun station(id: String, refLat: Double, refLon: Double, get: (String) -> String): ChargeStation? = parseStation(JSONObject(get("$REVE/locations/$id")), refLat, refLon)

    /** Algunos operadores ponen un código como nombre: entonces dice más la dirección. */
    private fun stationName(name: String?, address: String?): String =
        name?.takeIf { n -> n.any { it.isLetter() } } ?: address ?: name ?: "Punto de recarga"

    fun connectorName(standard: String?): String? = when (standard) {
        null -> null
        "IEC_62196_T2" -> "Tipo 2"
        "IEC_62196_T2_COMBO" -> "CCS2"
        "IEC_62196_T1" -> "Tipo 1"
        "IEC_62196_T1_COMBO" -> "CCS1"
        "CHADEMO" -> "CHAdeMO"
        else -> when { standard.startsWith("DOMESTIC") -> "Schuko"; standard.startsWith("TESLA") -> "Tesla"; else -> standard.replace('_', ' ') }
    }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }
    private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
}
