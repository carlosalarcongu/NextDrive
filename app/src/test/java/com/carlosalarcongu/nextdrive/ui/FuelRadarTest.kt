package com.carlosalarcongu.nextdrive.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.ConscryptMode
import org.junit.rules.TemporaryFolder
import org.json.JSONException

/** Radar de repostaje: lectura de los datos oficiales, distancias, filtros, orden y caché. */
@RunWith(AndroidJUnit4::class) // org.json viene de Android: se ejecuta con Robolectric
@ConscryptMode(ConscryptMode.Mode.OFF)
class FuelRadarTest {
    @get:Rule val tmp = TemporaryFolder()

    // Centro de Santander
    private val lat = 43.4623; private val lon = -3.8100

    /** Estación en el formato real del Ministerio (comas decimales, claves con tildes). */
    private fun station(rotulo: String, la: String, lo: String, p95: String = "", p98: String = "", diesel: String = "", dir: String = "CALLE MAYOR, 1", mun: String = "Santander") = """
        {"Rótulo":"$rotulo","Latitud":"$la","Longitud (WGS84)":"$lo","Precio Gasolina 95 E5":"$p95","Precio Gasolina 98 E5":"$p98","Precio Gasoleo A":"$diesel","Dirección":"$dir","Municipio":"$mun","Horario":"L-D: 24H"}
    """.trimIndent()

    private fun json(vararg stations: String) = """{"Fecha":"20/03/2025 9:00:00","ListaEESSPrecio":[${stations.joinToString(",")}],"ResultadoConsulta":"OK"}"""

    private val sample = json(
        station("REPSOL", "43,462300", "-3,810000", p95 = "1,589", diesel = "1,459"),            // 0 m
        station("BALLENOIL", "43,470000", "-3,800000", p95 = "1,479", p98 = "1,629", diesel = "1,389"), // ~1,1 km
        station("CEPSA", "43,500000", "-3,850000", p95 = "1,479"),                                // ~5,2 km
        station("SIN PRECIOS", "43,463000", "-3,811000"),                                       // no vende nada: fuera
        station("COORD ROTA", "", "-3,81"),                                                     // sin latitud: fuera
        station("MADRID", "40,416800", "-3,703800", p95 = "1,399")                             // 340 km: fuera
    )

    @Test fun `precios en formato oficial`() {
        assertEquals(1.459, FuelRadar.parsePrice("1,459")!!, 1e-9)
        assertEquals(1.459, FuelRadar.parsePrice(" 1.459 ")!!, 1e-9)
        assertNull(FuelRadar.parsePrice(""))
        assertNull(FuelRadar.parsePrice(null))
        assertNull("precio absurdo", FuelRadar.parsePrice("0,000"))
        assertNull(FuelRadar.parsePrice("abc"))
    }

    @Test fun `distancias reales`() {
        // Un grado de latitud son ~111,2 km
        assertEquals(111_195f, FuelRadar.distanceMeters(43.0, -3.8, 44.0, -3.8), 300f)
        // Madrid (Sol) - Barcelona (Pl. Catalunya): ~505 km
        assertEquals(505_000f, FuelRadar.distanceMeters(40.4168, -3.7038, 41.3870, 2.1700), 5_000f)
        assertEquals(0f, FuelRadar.distanceMeters(lat, lon, lat, lon), 0.01f)
    }

    @Test fun `lee el JSON oficial y descarta lo que no sirve`() {
        val list = FuelRadar.parseStations(sample, lat, lon)
        assertEquals(listOf("REPSOL", "BALLENOIL", "CEPSA"), list.map { it.name })
        val ballenoil = list[1]
        assertEquals(1.479, ballenoil.price95, 1e-9)
        assertEquals(1.629, ballenoil.price98, 1e-9)
        assertEquals(1.389, ballenoil.priceDiesel, 1e-9)
        assertEquals("CALLE MAYOR, 1, Santander", ballenoil.address)
        assertEquals("L-D: 24H", ballenoil.schedule)
        assertEquals(1_100f, ballenoil.distanceMeters, 150f)
        assertEquals(0.0, list[2].priceDiesel, 0.0) // sin diésel: 0 = no disponible
    }

    @Test fun `no hay cargadores inventados`() {
        val list = FuelRadar.parseStations(sample, lat, lon)
        assertTrue(list.none { it.priceElectric > 0 })
        assertTrue(FuelRadar.visible(list, "Eléctrico", 60f).isEmpty())
    }

    @Test fun `una estacion mal formada no estropea las demas`() {
        val broken = json(station("BUENA", "43,4623", "-3,81", p95 = "1,5"), """{"Rótulo":"ROTA"}""", "null", station("OTRA", "43,47", "-3,80", diesel = "1,4"))
        assertEquals(listOf("BUENA", "OTRA"), FuelRadar.parseStations(broken, lat, lon).map { it.name })
    }

    @Test(expected = JSONException::class)
    fun `una respuesta que no es del Ministerio da error`() {
        FuelRadar.parseStations("<html>Servicio no disponible</html>", lat, lon)
    }

    @Test fun `filtra por combustible y radio, y ordena por precio y luego distancia`() {
        val list = FuelRadar.parseStations(sample, lat, lon)
        // 95: Ballenoil y Cepsa empatan a 1,479 → primero la más cercana
        assertEquals(listOf("BALLENOIL", "CEPSA", "REPSOL"), FuelRadar.visible(list, "Gasolina 95", 60f).map { it.name })
        assertEquals(listOf("BALLENOIL", "REPSOL"), FuelRadar.visible(list, "Gasolina 95", 2f).map { it.name })
        assertEquals(listOf("BALLENOIL"), FuelRadar.visible(list, "Gasolina 98", 60f).map { it.name })
        assertEquals(listOf("BALLENOIL", "REPSOL"), FuelRadar.visible(list, "Diésel", 60f).map { it.name })
    }

    @Test fun `resumen con la mas barata y el ahorro por deposito`() {
        val list = FuelRadar.parseStations(sample, lat, lon)
        val s = FuelRadar.summary(FuelRadar.visible(list, "Gasolina 95", 60f), "Gasolina 95")
        assertEquals(3, s.count)
        assertEquals("BALLENOIL", s.cheapest!!.name)
        val avg = (1.589 + 1.479 + 1.479) / 3
        assertEquals(avg, s.average!!, 1e-9)
        assertEquals((avg - 1.479) * 50, s.savingPerTank!!, 1e-9)
        val empty = FuelRadar.summary(emptyList(), "Diésel")
        assertNull(empty.cheapest); assertEquals(0, empty.count)
    }

    @Test fun `la estacion fuera del radio maximo no se carga`() {
        val far = json(station("LEJOS", "44,10", "-3,81", p95 = "1,3")) // ~71 km
        assertTrue(FuelRadar.parseStations(far, lat, lon).isEmpty())
        assertEquals(1, FuelRadar.parseStations(far, lat, lon, maxKm = 80.0).size)
    }

    @Test fun `la cache solo vale para el mismo dia y si el fichero existe`() {
        val file = tmp.newFile("precios.json")
        assertFalse("fichero vacío", FuelRadar.isCacheFresh("2025-03-20", "2025-03-20", file))
        file.writeText(sample)
        assertTrue(FuelRadar.isCacheFresh("2025-03-20", "2025-03-20", file))
        assertFalse(FuelRadar.isCacheFresh("2025-03-19", "2025-03-20", file))
        assertFalse(FuelRadar.isCacheFresh(null, "2025-03-20", file))
        file.delete()
        assertFalse(FuelRadar.isCacheFresh("2025-03-20", "2025-03-20", file))
    }

    @Test fun `rendimiento con el listado completo de España`() {
        // ~12.000 estaciones como el listado real: debe procesarse en poco tiempo
        val many = json(*Array(12_000) { i -> station("E$i", "%.6f".format(36.0 + (i % 100) * 0.08).replace('.', ','), "%.6f".format(-9.0 + (i / 100) * 0.1).replace('.', ','), p95 = "1,5") })
        val start = System.nanoTime()
        val list = FuelRadar.parseStations(many, lat, lon)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("tardó $ms ms", ms < 3000)
        assertTrue(list.all { it.distanceMeters <= 60_000f })
    }

    // ------------------------------------------------------------------ Fuentes de datos

    /** Respuesta del geoportal en su formato real (un producto). */
    private fun geo(vararg st: Triple<Long, String, Double>, lat: Double = 43.4623, lon: Double = -3.81) = """{"bbox":{},"estaciones":[${
        st.joinToString(",") { (id, rotulo, precio) -> """{"id":null,"precio":$precio,"estacion":{"id":$id,"rotulo":"$rotulo","direccion":"CALLE $id","municipio":"Santander","horario":"L-D: 24H","coordenadaX_dec":${lon + id * 0.001},"coordenadaY_dec":$lat,"precio":null}}""" }
    }]}"""

    @Test fun `provincias cercanas en vez del listado nacional`() {
        val santander = FuelRadar.provincesNear(lat, lon)
        assertEquals("39", santander.first())
        assertTrue(santander.containsAll(listOf("48", "01", "09")))
        assertTrue(santander.size <= 6)
        assertEquals("Tenerife solo descarga Canarias", listOf("38", "35"), FuelRadar.provincesNear(28.46, -16.25))
        assertEquals("28", FuelRadar.provincesNear(40.42, -3.70).first())
    }

    @Test fun `el geoportal une los precios de cada producto por estacion`() {
        val list = FuelRadar.parseGeoportal(mapOf(
            "Gasolina 95" to geo(Triple(1, "BEROIL", 1.229), Triple(2, "REPSOL", 1.539)),
            "Diésel" to geo(Triple(1, "BEROIL", 1.379)),
            "Gasolina 98" to """{"estaciones":[{"precio":null,"estacion":{"id":2}}]}"""
        ), lat, lon)
        assertEquals(2, list.size)
        val beroil = list.first { it.name == "BEROIL" }
        assertEquals(1.229, beroil.price95, 1e-9); assertEquals(1.379, beroil.priceDiesel, 1e-9); assertEquals(0.0, beroil.price98, 0.0)
        assertEquals("CALLE 1, Santander", beroil.address)
        assertEquals(0.0, list.first { it.name == "REPSOL" }.priceDiesel, 0.0)
    }

    @Test fun `se usa el REST oficial cuando responde`() {
        val gets = mutableListOf<String>()
        val r = FuelRadar.fetch(lat, lon, get = { gets += it; if (it.endsWith("/39")) sample else json() }, post = { _, _ -> error("no debería usarse") })
        assertTrue(gets.first().startsWith("https://energia.serviciosmin.gob.es/"))
        assertTrue(gets.first().endsWith("FiltroProvincia/39"))
        assertEquals(setOf(FuelRadar.Source.REST), r.sources)
        assertTrue(r.stations.map { it.name }.containsAll(listOf("REPSOL", "BALLENOIL", "CEPSA")))
    }

    @Test fun `si el REST llega vacio o falla se pasa al geoportal`() {
        val posts = mutableListOf<String>()
        val r = FuelRadar.fetch(lat, lon,
            get = { if (it.endsWith("/39")) json() else throw java.io.IOException("503") },
            post = { url, body -> posts += body; assertEquals(FuelRadar.GEOPORTAL_URL, url); if (body.contains("\"39\"") && body.contains(":1}")) geo(Triple(7, "EASYGAS", 1.299)) else """{"estaciones":[]}""" })
        assertTrue(posts.any { it == FuelRadar.geoportalBody("39", 4) })
        assertEquals(setOf(FuelRadar.Source.GEOPORTAL), r.sources)
        assertEquals(listOf("EASYGAS"), r.stations.map { it.name })
    }

    @Test fun `sin conexion se usa la ultima copia y sin copia hay error`() {
        val dir = tmp.newFolder("radar")
        var clock = 0L
        val cache = RadarCache(dir, now = { clock })
        FuelRadar.fetch(lat, lon, get = { if (it.endsWith("/39")) sample else json() }, post = { _, _ -> "{}" }, cache = cache)
        clock = 24 * 3600 * 1000L // un día después y sin red
        val offline = FuelRadar.fetch(lat, lon, get = { throw java.io.IOException("sin red") }, post = { _, _ -> throw java.io.IOException("sin red") }, cache = cache)
        assertTrue(FuelRadar.Source.CACHE in offline.sources)
        assertTrue(offline.stations.any { it.name == "REPSOL" })
        try {
            FuelRadar.fetch(lat, lon, get = { throw java.io.IOException("sin red") }, post = { _, _ -> throw java.io.IOException("sin red") }, cache = RadarCache(tmp.newFolder("vacia")))
            org.junit.Assert.fail("debía fallar")
        } catch (e: java.io.IOException) { assertEquals("sin red", e.message) }
    }

    @Test fun `la cache reutiliza la respuesta durante una hora`() {
        var clock = 1_000_000L
        val cache = RadarCache(tmp.newFolder("c"), now = { clock })
        var calls = 0
        repeat(2) { FuelRadar.fetch(lat, lon, get = { calls++; if (it.endsWith("/39")) sample else json(station("X", "43,46", "-3,81", p95 = "1,4")) }, post = { _, _ -> "{}" }, cache = cache) }
        val perFetch = FuelRadar.provincesNear(lat, lon).size
        assertEquals("la segunda vez no descarga", perFetch, calls)
        clock += 61 * 60 * 1000L
        FuelRadar.fetch(lat, lon, get = { calls++; sample }, post = { _, _ -> "{}" }, cache = cache)
        assertEquals(perFetch * 2, calls)
    }
}
