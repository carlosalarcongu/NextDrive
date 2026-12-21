package com.carlosalarcongu.nextdrive.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReceiptParserTest {

    private val now = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 20, 18, 0, 0) }.timeInMillis

    private fun dateOf(millis: Long?): Triple<Int, Int, Int>? = millis?.let {
        val c = Calendar.getInstance().apply { timeInMillis = it }
        Triple(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR))
    }

    @Test
    fun `ticket clasico de gasolinera con etiquetas en la misma fila`() {
        val r = ReceiptParser.parseText(
            """
            REPSOL
            E.S. AVDA. DE LA PAZ, 12
            CIF: B12345678
            FECHA: 12/03/2025 HORA: 14:32
            SURTIDOR: 3
            PRODUCTO: GASOLINA 95 E5
            LITROS: 35,42
            PRECIO/L: 1,589 €
            IMPORTE: 56,28 €
            BASE IMPONIBLE 46,51
            IVA 21% 9,77
            TARJETA ****1234
            """.trimIndent(), now
        )
        assertEquals(56.28, r.total!!, 0.001)
        assertEquals(35.42, r.liters!!, 0.001)
        assertEquals(1.589, r.pricePerLiter!!, 0.0001)
        assertTrue("litros × precio cuadra con el total", r.consistent)
        assertEquals(Triple(12, 3, 2025), dateOf(r.dateMillis))
        assertEquals("Repsol", r.station)
        assertEquals("Gasolina", r.fuelType)
        assertTrue(r.isFuelReceipt)
    }

    @Test
    fun `el OCR separa etiqueta y valor en filas distintas`() {
        val r = ReceiptParser.parse(
            listOf("CEPSA", "Estación de Servicio Los Pinos", "15-02-25 09:05", "Diesel Star", "Litros", "42,10", "Precio", "1,459", "Total", "61,42 EUR"),
            now
        )
        assertEquals(61.42, r.total!!, 0.001)
        assertEquals(42.10, r.liters!!, 0.001)
        assertEquals(1.459, r.pricePerLiter!!, 0.0001)
        assertTrue(r.consistent)
        assertEquals(Triple(15, 2, 2025), dateOf(r.dateMillis))
        assertEquals("Cepsa", r.station)
        assertEquals("Diésel", r.fuelType)
    }

    @Test
    fun `tolera errores tipicos del OCR`() {
        // "O" en lugar de 0, espacio dentro del número, euro pegado, acentos
        val r = ReceiptParser.parseText(
            """
            PLENOIL
            GASÓLEO A
            35,4O L x 1,4O9€/L
            TOTAL 49, 88€
            02/03/2025
            """.trimIndent(), now
        )
        assertEquals(49.88, r.total!!, 0.001)
        assertEquals(35.40, r.liters!!, 0.001)
        assertEquals(1.409, r.pricePerLiter!!, 0.0001)
        assertTrue(r.consistent)
        assertEquals("Plenoil", r.station)
        assertEquals("Diésel", r.fuelType)
    }

    @Test
    fun `el total no se confunde con base, IVA ni cambio`() {
        val r = ReceiptParser.parseText(
            """
            BALLENOIL
            SIN PLOMO 95
            LITROS 30,00
            PVP 1,500
            BASE 37,19
            IVA 7,81
            TOTAL 45,00
            EFECTIVO ENTREGADO 50,00
            CAMBIO 5,00
            """.trimIndent(), now
        )
        assertEquals(45.00, r.total!!, 0.001)
        assertTrue(r.consistent)
    }

    @Test
    fun `con dos datos calcula el tercero`() {
        val r = ReceiptParser.parseText("GALP\n10/01/2025\nGASOLINA 95\nLITROS 40,00\nTOTAL 62,00", now)
        assertEquals(62.00, r.total!!, 0.001)
        assertEquals(40.00, r.liters!!, 0.001)
        assertEquals(1.55, r.pricePerLiter!!, 0.0001)
        assertEquals("precio", r.derivedField)
        assertFalse("un dato calculado no cuenta como cuadre", r.consistent)
    }

    @Test
    fun `ticket de taller sin litros solo da importe, fecha y nombre`() {
        val r = ReceiptParser.parseText(
            """
            TALLERES HERMANOS GARCIA
            NIF B87654321
            FACTURA SIMPLIFICADA
            Fecha 05/03/2025
            Cambio aceite y filtro 89,90
            Mano de obra 30,00
            BASE IMPONIBLE 99,09
            IVA 21% 20,81
            TOTAL 119,90 €
            """.trimIndent(), now
        )
        assertEquals(119.90, r.total!!, 0.001)
        assertNull(r.liters)
        assertNull(r.pricePerLiter)
        assertFalse(r.isFuelReceipt)
        assertEquals("Talleres Hermanos Garcia", r.station)
        assertEquals(Triple(5, 3, 2025), dateOf(r.dateMillis))
    }

    @Test
    fun `descarta fechas imposibles o futuras`() {
        val r = ReceiptParser.parseText("SHELL\n31/02/2025\n25/12/2026\n18/03/2025\nTOTAL 20,00", now)
        assertEquals(Triple(18, 3, 2025), dateOf(r.dateMillis))
    }

    @Test
    fun `texto que no es un ticket devuelve un resultado vacio`() {
        assertTrue(ReceiptParser.parseText("Hola qué tal\nesto no es un ticket", now).isEmpty)
        assertTrue(ReceiptParser.parse(emptyList(), now).isEmpty)
    }

    @Test
    fun `la marca de la gasolinera se detecta aunque no este en la primera fila`() {
        val r = ReceiptParser.parseText("FACTURA SIMPLIFICADA\nE.S. Km 23\nbp\nGasoil 25,00 L\n1,600 €/L\nTOTAL 40,00", now)
        assertEquals("BP", r.station)
        assertNotNull(r.liters)
        assertTrue(r.consistent)
    }
}
