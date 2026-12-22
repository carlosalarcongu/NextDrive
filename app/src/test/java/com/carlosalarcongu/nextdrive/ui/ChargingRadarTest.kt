package com.carlosalarcongu.nextdrive.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode
import java.io.IOException

/** Puntos de recarga, con respuestas reales guardadas de REVE y del geoportal (diciembre de 2026). */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ChargingRadarTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource("reve/$name")!!.readText()
    private val lat = 40.4168; private val lon = -3.7038

    @Test fun `lee estaciones y grupos del mapa`() {
        val m = ChargingRadar.parseMarkers(res("markers.json"))
        assertEquals(6, m.size); assertEquals(3, m.count { it.isCluster })
        val p = m.first(); assertEquals("Parking Princesa II. Madrid - Parkia", p.name); assertEquals("AVAILABLE", p.status); assertEquals(2, p.chargers)
    }

    @Test fun `la ficha trae precio, potencia, conectores y libres`() {
        val s = ChargingRadar.parseStations(res("locations.json"), lat, lon)
        assertEquals(3, s.size)
        val total = s[0]; assertEquals(listOf("CCS2", "CHAdeMO", "Tipo 2"), total.connectors); assertEquals(50.0, total.maxKw!!, 0.0); assertNull(total.pricePerKwh); assertEquals(3, total.available)
        val p = s[2]; assertEquals(0.39, p.pricePerKwh!!, 1e-9); assertEquals(1, p.available); assertEquals(2, p.total); assertEquals("Wenea Mobile Energy", p.operator); assertTrue(p.open24h)
        assertTrue(p.distanceMeters in 1000f..1400f)
        assertEquals("1 de 2 libres · hasta 7,4 kW · Tipo 2", chargeSummary(p).replace('.', ','))
    }

    @Test fun `el listado amplia la zona hasta reunir puntos y ordena por cercania`() {
        val asked = mutableListOf<String>()
        val list = ChargingRadar.nearest(lat, lon, 15.0, { url, body ->
            asked += body
            if (asked.size < 3) """{"data":[],"pagination":{"total_count":2,"total_pages":1}}""" else res("locations.json").replace("\"total_pages\": 138", "\"total_pages\": 1")
        })
        assertEquals(3, asked.size); assertEquals(3, list.size)
        assertEquals(list.sortedBy { it.distanceMeters }, list)
    }

    @Test fun `si REVE no responde el mapa usa el registro del geoportal`() {
        val soria = GeoBox.around(41.764, -2.464, 10.0)
        val m = ChargingRadar.markers(soria, 13.0, { url, _ -> if ("mapareve" in url) throw IOException("503") else res("geoportal_soria.json") })
        assertTrue(m.isNotEmpty()); assertTrue(m.all { !it.isCluster && it.lat in soria.south..soria.north })
        assertThrows(IOException::class.java) { ChargingRadar.markers(soria, 13.0, { _, _ -> throw IOException("sin red") }) }
    }

    @Test fun `el zoom pedido nunca supera el que admite la zona`() {
        assertEquals(17, ChargingRadar.zoomFor(GeoBox.around(lat, lon, 1.0), 19.0)); assertEquals(12, ChargingRadar.zoomFor(GeoBox.around(lat, lon, 25.0), 19.0))
        assertEquals(9, ChargingRadar.zoomFor(GeoBox.around(lat, lon, 25.0), 9.4))
    }
}
