package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.predefinedServices
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/** Formatos de importes, distancias, fechas y entrada numérica. */
class FormatTest {
    private lateinit var oldLocale: Locale
    private lateinit var oldTz: TimeZone
    private val euros = UserPrefs()
    private val usa = UserPrefs(unitDist = "Millas", unitCurr = "Dólares ($)", unitVol = "Galones")

    @Before fun setUp() {
        oldLocale = Locale.getDefault(); oldTz = TimeZone.getDefault()
        Locale.setDefault(Locale.forLanguageTag("es-ES"))
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After fun tearDown() { Locale.setDefault(oldLocale); TimeZone.setDefault(oldTz) }

    @Test fun `importe en euros con coma decimal y simbolo detras`() {
        assertEquals("12,50 €", formatMoney(12.5, euros))
        assertEquals("1.234.567,89 €", formatMoney(1234567.891, euros))
        assertEquals("0,00 €", formatMoney(0.0, euros))
    }

    @Test fun `importe en dolares con simbolo delante`() {
        Locale.setDefault(Locale.US)
        assertEquals("$12.50", formatMoney(12.5, usa))
    }

    @Test fun `precio unitario con tres decimales y unidad`() {
        assertEquals("1,659 €/L", formatUnitPrice(1.659, euros))
        Locale.setDefault(Locale.US)
        assertEquals("3.100 $/gal", formatUnitPrice(3.1, usa))
    }

    @Test fun `distancia con la unidad elegida y nulos como cero`() {
        assertEquals("12.500 km", formatDistance(12500, euros))
        assertEquals("0 km", formatDistance(null, euros))
        assertEquals("80 mi", formatDistance(80, usa))
    }

    @Test fun `metros cortos y largos en sistema metrico e imperial`() {
        assertEquals("500 m", formatMeters(500f, euros))
        assertEquals("1,5 km", formatMeters(1500f, euros))
        assertEquals("328 ft", formatMeters(100f, usa))
        assertEquals("2,0 mi", formatMeters(3218.688f, usa))
    }

    @Test fun `fecha segun el formato elegido`() {
        val millis = 1_700_000_000_000L // 14/11/2023 22:13 UTC
        assertEquals("14/11/2023", formatDate(millis, euros.copy(dateFormat = "dd/mm/yyyy")))
        assertEquals("11/14/2023", formatDate(millis, euros.copy(dateFormat = "mm/dd/yyyy")))
        assertEquals("14/11/23", formatDate(millis, euros.copy(dateFormat = "dd/mm/yy")))
        assertTrue("El formato del sistema debe incluir el año", formatDate(millis, euros).contains("2023"))
    }

    @Test fun `entrada decimal acepta coma o punto y limpia el resto`() {
        assertEquals("12.53", "12,5.3".decimalInput())
        assertEquals("1.2", "abc1,2".decimalInput())
        assertEquals("", "€€".decimalInput())
        assertEquals(1234.5, " 1 234,5 ".toDecimalOrNull()!!, 0.0)
        assertEquals(3.0, "3".toDecimalOrNull()!!, 0.0)
        assertNull("abc".toDecimalOrNull())
        assertNull("".toDecimalOrNull())
    }

    @Test fun `todas las categorias y servicios predefinidos tienen traduccion`() {
        listOf("Repostaje", "Mantenimiento", "Avería", "Trámites", "Pieza", "Consumible").forEach {
            assertNotNull("Falta traducción de la categoría $it", categoryLabelRes(it))
        }
        assertNull(categoryLabelRes("Inventada"))
        val missing = predefinedServices.map { it.name }.filter { serviceLabelRes(it) == null }
        assertTrue("Servicios sin traducción: $missing", missing.isEmpty())
    }

    @Test fun `unidades derivadas de las preferencias`() {
        assertEquals("€", euros.currencySymbol); assertEquals("km", euros.distUnit); assertEquals("L", euros.volUnit)
        assertEquals("$", usa.currencySymbol); assertEquals("mi", usa.distUnit); assertEquals("gal", usa.volUnit)
        assertTrue(usa.isMiles && usa.isGallons)
    }
}
