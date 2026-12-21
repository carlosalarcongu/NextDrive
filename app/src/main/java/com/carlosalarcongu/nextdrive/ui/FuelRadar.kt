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

    /** Servicio REST oficial (nuevo host desde 2026; el antiguo sedeaplicaciones.minetur.gob.es da 503). */
    const val REST_PROVINCE_URL = "https://energia.serviciosmin.gob.es/ServiciosRestCarburantes/PreciosCarburantes/EstacionesTerrestres/FiltroProvincia/"
    /** Geoportal oficial de gasolineras del Ministerio: respaldo cuando el REST falla o llega vacío. */
    const val GEOPORTAL_URL = "https://geoportalgasolineras.es/geoportal/rest/busquedaEstaciones"
    /** Productos en el geoportal: 95 E5, 98 E5 y gasóleo A. */
    val GEOPORTAL_PRODUCTS = linkedMapOf("Gasolina 95" to 1, "Gasolina 98" to 3, "Diésel" to 4)

    /** Código INE de cada provincia y coordenadas de su capital. */
    val PROVINCES: List<Triple<String, Double, Double>> = listOf(
        Triple("01", 42.85, -2.67), Triple("02", 38.99, -1.86), Triple("03", 38.35, -0.48), Triple("04", 36.84, -2.46),
        Triple("05", 40.66, -4.70), Triple("06", 38.88, -6.97), Triple("07", 39.57, 2.65), Triple("08", 41.39, 2.17),
        Triple("09", 42.34, -3.70), Triple("10", 39.47, -6.37), Triple("11", 36.53, -6.29), Triple("12", 39.99, -0.05),
        Triple("13", 38.99, -3.93), Triple("14", 37.89, -4.78), Triple("15", 43.36, -8.41), Triple("16", 40.07, -2.14),
        Triple("17", 41.98, 2.82), Triple("18", 37.18, -3.60), Triple("19", 40.63, -3.17), Triple("20", 43.32, -1.98),
        Triple("21", 37.26, -6.94), Triple("22", 42.14, -0.41), Triple("23", 37.78, -3.79), Triple("24", 42.60, -5.57),
        Triple("25", 41.62, 0.62), Triple("26", 42.47, -2.45), Triple("27", 43.01, -7.56), Triple("28", 40.42, -3.70),
        Triple("29", 36.72, -4.42), Triple("30", 37.99, -1.13), Triple("31", 42.81, -1.64), Triple("32", 42.34, -7.86),
        Triple("33", 43.36, -5.85), Triple("34", 42.01, -4.53), Triple("35", 28.12, -15.43), Triple("36", 42.43, -8.64),
        Triple("37", 40.97, -5.66), Triple("38", 28.46, -16.25), Triple("39", 43.46, -3.81), Triple("40", 40.95, -4.12),
        Triple("41", 37.39, -5.98), Triple("42", 41.76, -2.46), Triple("43", 41.12, 1.25), Triple("44", 40.34, -1.11),
        Triple("45", 39.86, -4.02), Triple("46", 39.47, -0.38), Triple("47", 41.65, -4.72), Triple("48", 43.26, -2.93),
        Triple("49", 41.50, -5.74), Triple("50", 41.65, -0.88), Triple("51", 35.89, -5.32), Triple("52", 35.29, -2.94)
    )

    /**
     * Provincias a descargar: la de capital más cercana siempre, y las vecinas cuya capital queda a
     * menos de radio + 110 km (una provincia rara vez se extiende más de eso desde su capital).
     * Descargar 2–5 provincias pesa unos cientos de KB, frente a los ~10 MB del listado nacional.
     */
    fun provincesNear(lat: Double, lon: Double, radiusKm: Double = MAX_RADIUS_KM, max: Int = 6): List<String> {
        val byDist = PROVINCES.map { it.first to distanceMeters(lat, lon, it.second, it.third) / 1000.0 }.sortedBy { it.second }
        return (listOf(byDist.first()) + byDist.drop(1).filter { it.second <= radiusKm + 110 }).take(max).map { it.first }
    }

    /** Cuerpo de la consulta al geoportal para una provincia y un producto. */
    fun geoportalBody(provinceId: String, productId: Int) = """{"tipoEstacion":"EESS","idProvincia":"$provinceId","idProducto":$productId}"""

    /**
     * Lee las respuestas del geoportal (una por producto) y las une por estación.
     * [byFuel]: combustible ("Gasolina 95"…) → JSON devuelto.
     */
    fun parseGeoportal(byFuel: Map<String, String>, refLat: Double, refLon: Double, maxKm: Double = MAX_RADIUS_KM): List<GasStationData> {
        data class Acc(val id: Long, val brand: String, val lat: Double, val lon: Double, val address: String, val schedule: String, val prices: MutableMap<String, Double> = mutableMapOf())
        val acc = LinkedHashMap<Long, Acc>()
        for ((fuel, json) in byFuel) {
            val arr = runCatching { JSONObject(json).optJSONArray("estaciones") }.getOrNull() ?: continue
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val st = item.optJSONObject("estacion") ?: continue
                val price = item.optDouble("precio", Double.NaN).takeIf { !it.isNaN() && it in 0.3..5.0 } ?: continue
                val lat = st.optDouble("coordenadaY_dec", Double.NaN); val lon = st.optDouble("coordenadaX_dec", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val id = st.optLong("id", -1L).takeIf { it >= 0 } ?: continue
                val a = acc.getOrPut(id) {
                    Acc(id, st.optString("rotulo").trim().ifEmpty { "Gasolinera" }, lat, lon,
                        listOf(st.optString("direccion"), st.optString("municipio")).map { it.trim() }.filter { it.isNotEmpty() && it != "null" }.joinToString(", "),
                        st.optString("horario").trim().takeIf { it != "null" } ?: "")
                }
                a.prices[fuel] = price
            }
        }
        return acc.values.mapNotNull { a ->
            val dist = distanceMeters(refLat, refLon, a.lat, a.lon)
            if (dist > maxKm * 1000) null else GasStationData(
                name = a.brand, brand = a.brand, lat = a.lat, lon = a.lon,
                price95 = a.prices["Gasolina 95"] ?: 0.0, price98 = a.prices["Gasolina 98"] ?: 0.0,
                priceDiesel = a.prices["Diésel"] ?: 0.0, priceElectric = 0.0,
                distanceMeters = dist, address = a.address, schedule = a.schedule
            )
        }
    }

    /** Fuente de la que salieron los precios, para mostrarla al usuario. */
    enum class Source(val label: String) { REST("Ministerio · servicio REST"), GEOPORTAL("Ministerio · Geoportal de gasolineras"), CACHE("copia guardada") }

    data class FetchResult(val stations: List<GasStationData>, val sources: Set<Source>)

    /**
     * Descarga los precios de las provincias cercanas. Para cada provincia prueba el REST oficial y,
     * si falla o llega vacío, el geoportal. [get] y [post] hacen la petición HTTP (inyectables en tests).
     * [cache] guarda/lee el JSON por clave; se usa si ninguna fuente responde.
     */
    fun fetch(
        lat: Double, lon: Double,
        get: (String) -> String,
        post: (String, String) -> String,
        cache: RadarCache? = null
    ): FetchResult {
        val out = LinkedHashMap<String, GasStationData>()
        val sources = mutableSetOf<Source>()
        var anyOk = false
        var lastError: Exception? = null
        fun add(list: List<GasStationData>) = list.forEach { s -> out.putIfAbsent("%.5f,%.5f".format(java.util.Locale.US, s.lat, s.lon), s) }
        for (prov in provincesNear(lat, lon)) {
            // 1) REST oficial
            val rest = runCatching {
                cache?.fresh("rest_$prov") ?: get(REST_PROVINCE_URL + prov).also { cache?.store("rest_$prov", it) }
            }
            val restStations = rest.mapCatching { parseStations(it, lat, lon) }
            if (restStations.isSuccess && rest.getOrNull()?.let { hasStations(it) } == true) {
                add(restStations.getOrThrow()); sources += Source.REST; anyOk = true; continue
            }
            // 2) Geoportal oficial, producto a producto
            val geo = LinkedHashMap<String, String>()
            for ((fuel, pid) in GEOPORTAL_PRODUCTS) {
                runCatching {
                    cache?.fresh("geo_${prov}_$pid") ?: post(GEOPORTAL_URL, geoportalBody(prov, pid)).also { cache?.store("geo_${prov}_$pid", it) }
                }.onSuccess { geo[fuel] = it }.onFailure { lastError = it as? Exception }
            }
            if (geo.isNotEmpty()) {
                add(parseGeoportal(geo, lat, lon)); sources += Source.GEOPORTAL; anyOk = true; continue
            }
            // 3) Sin conexión: última copia guardada, aunque sea de otro día
            val old = cache?.any("rest_$prov")?.takeIf { hasStations(it) }
            if (old != null) { add(runCatching { parseStations(old, lat, lon) }.getOrDefault(emptyList())); sources += Source.CACHE; anyOk = true }
            else {
                val oldGeo = GEOPORTAL_PRODUCTS.mapNotNull { (fuel, pid) -> cache?.any("geo_${prov}_$pid")?.let { fuel to it } }.toMap()
                if (oldGeo.isNotEmpty()) { add(parseGeoportal(oldGeo, lat, lon)); sources += Source.CACHE; anyOk = true }
            }
        }
        if (!anyOk) throw lastError ?: java.io.IOException("Sin respuesta de las fuentes de precios")
        return FetchResult(out.values.toList(), sources)
    }

    private fun hasStations(json: String): Boolean =
        runCatching { JSONObject(json).optJSONArray("ListaEESSPrecio")?.length() ?: 0 }.getOrDefault(0) > 0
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

/**
 * Caché en ficheros de las respuestas del radar. Una respuesta vale [maxAgeMs] (los precios se
 * actualizan cada media hora; por defecto se reutiliza una hora) y se conserva para usarla sin conexión.
 */
class RadarCache(private val dir: File, private val now: () -> Long = System::currentTimeMillis, private val maxAgeMs: Long = 60 * 60 * 1000L) {
    private fun file(key: String) = File(dir, "$key.json")
    fun fresh(key: String): String? = file(key).takeIf { it.exists() && it.length() > 0 && now() - it.lastModified() < maxAgeMs }?.readText()
    fun any(key: String): String? = file(key).takeIf { it.exists() && it.length() > 0 }?.readText()
    fun store(key: String, json: String) { runCatching { dir.mkdirs(); file(key).writeText(json); file(key).setLastModified(now()) } }
}
