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
}
