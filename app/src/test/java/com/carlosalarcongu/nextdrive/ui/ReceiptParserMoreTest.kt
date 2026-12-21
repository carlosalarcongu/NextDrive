package com.carlosalarcongu.nextdrive.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Más tickets reales y trampas típicas del OCR para el lector de tickets. */
class ReceiptParserMoreTest {

    private val now = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 20, 18, 0, 0) }.timeInMillis
    private fun parse(text: String) = ReceiptParser.parseText(text.trimIndent(), now)
    private fun cal(millis: Long?) = Calendar.getInstance().apply { timeInMillis = millis!! }

    @Test fun `con productos de tienda el gasto es solo el combustible que cuadra`() {
        val r = parse("""
            GALP
            GASOLINA 95  40,00 L x 1,500 = 60,00
            CAFE CON LECHE 1,50
            AGUA 0,90
            TOTAL 62,40
        """)
        assertEquals(60.00, r.total!!, 0.001)
        assertEquals(40.00, r.liters!!, 0.001)
        assertTrue(r.consistent)
    }

    @Test fun `importe total con la palabra EUR delante del numero`() {
        val r = parse("""
            REPSOL
            SURTIDOR 4  EFITEC 95
            LITROS 30,21
            PRECIO 1,499 EUR/L
            IMPORTE TOTAL EUR 45,28
        """)
        assertEquals(45.28, r.total!!, 0.001)
        assertTrue(r.consistent)
        assertEquals("Gasolina", r.fuelType)
    }

    @Test fun `el simbolo del euro delante del total`() {
        val r = parse("SHELL\nDIESEL\n32,00 L\n1,628 €/L\nTOTAL € 52,10")
        assertEquals(52.10, r.total!!, 0.001)
        assertTrue(r.consistent)
    }

    @Test fun `litros con tres decimales`() {
        val r = parse("""
            MOEVE
            PRODUCTO: DIESEL E+
            CANTIDAD 45,678 L
            P.U. 1,399
            TOTAL 63,90
        """)
        assertEquals(45.678, r.liters!!, 0.0001)
        assertEquals(1.399, r.pricePerLiter!!, 0.0001)
        assertEquals(63.90, r.total!!, 0.001)
        assertTrue(r.consistent)
        assertEquals("Moeve", r.station)
        assertEquals("Diésel", r.fuelType)
    }

    @Test fun `precio antes que litros`() {
        val r = parse("PETROPRIX\n1,519 EUR/L\n32,91 L\nA PAGAR 49,99")
        assertEquals(1.519, r.pricePerLiter!!, 0.0001)
        assertEquals(32.91, r.liters!!, 0.001)
        assertTrue(r.consistent)
        assertEquals("Petroprix", r.station)
    }

    @Test fun `autogas GLP`() {
        val r = parse("AVIA\nAUTOGAS GLP\n30,00 L\n0,899 €/L\nTOTAL 26,97")
        assertEquals("GLP", r.fuelType)
        assertTrue(r.consistent)
    }

    @Test fun `un descuento no se toma como total`() {
        val r = parse("""
            CEPSA
            GASOLEO A 40,00 L
            PRECIO 1,378
            DESCUENTO CLUB -3,00
            TOTAL 52,12
        """)
        assertEquals(52.12, r.total!!, 0.001)
    }

    @Test fun `sin total impreso se calcula a partir de litros y precio`() {
        val r = parse("BP\n25,00 L\nPRECIO 1,600")
        assertEquals(40.00, r.total!!, 0.001)
        assertEquals("total", r.derivedField)
        assertFalse(r.consistent)
    }

    @Test fun `con total y precio calcula los litros`() {
        val r = parse("GALP\nGASOLINA 95\nPRECIO 1,550 €/L\nTOTAL 31,00")
        assertEquals(20.00, r.liters!!, 0.001)
        assertEquals("litros", r.derivedField)
    }

    @Test fun `el OCR lee T0TAL con un cero`() {
        val r = parse("CARREFOUR\nGASOLINA 95\nT0TAL 38,50")
        assertEquals(38.50, r.total!!, 0.001)
        assertEquals("Carrefour", r.station)
    }

    @Test fun `numeros de tarjeta, autorizacion y NIF no son importes`() {
        val r = parse("""
            REPSOL
            NIF A12345678
            TARJETA ****1234
            AUT: 123456
            OPERACION 000042
            TOTAL 20,00
        """)
        assertEquals(20.00, r.total!!, 0.001)
    }

    @Test fun `formatos de fecha habituales`() {
        assertEquals(12, cal(parse("SHELL\nFECHA 12.03.2025\nTOTAL 10,00").dateMillis).get(Calendar.DAY_OF_MONTH))
        assertEquals(2025, cal(parse("SHELL\n12/03/25 08:15\nTOTAL 10,00").dateMillis).get(Calendar.YEAR))
        val iso = cal(parse("SHELL\n2025-03-12 19:47\nTOTAL 10,00").dateMillis)
        assertEquals(12, iso.get(Calendar.DAY_OF_MONTH)); assertEquals(Calendar.MARCH, iso.get(Calendar.MONTH))
        assertEquals(19, iso.get(Calendar.HOUR_OF_DAY)); assertEquals(47, iso.get(Calendar.MINUTE))
    }

    @Test fun `la hora del ticket se conserva`() {
        val c = cal(parse("REPSOL\nFECHA: 12/03/2025 HORA: 07:05\nTOTAL 30,00").dateMillis)
        assertEquals(7, c.get(Calendar.HOUR_OF_DAY)); assertEquals(5, c.get(Calendar.MINUTE))
    }

    @Test fun `fechas de hace mas de cinco años se descartan`() {
        assertNull(parse("SHELL\n01/01/2015\nTOTAL 10,00").dateMillis)
    }

    @Test fun `un total imposible no se acepta`() {
        val r = parse("SHELL\nTOTAL 99999,99")
        assertNull(r.total)
    }

    @Test fun `la marca se reconoce sin confundirse con palabras parecidas`() {
        assertEquals("Shell", parse("E.S. SHELL LOS ROSALES\nTOTAL 10,00").station)
        assertEquals("Repsol", parse("estacion de servicio repsol\nTOTAL 10,00").station)
    }

    @Test fun `el resultado cuenta los datos encontrados`() {
        val r = parse("REPSOL\n12/03/2025\nLITROS 35,42\nPRECIO 1,589\nTOTAL 56,28")
        assertEquals(5, r.foundCount)
        assertTrue(r.isFuelReceipt)
    }

    @Test fun `normalizacion del texto`() {
        assertEquals("GASOLEO 35,40 € TOTAL", ReceiptParser.normalize("Gasóleo  35,4O€ total"))
        assertEquals("49,88", ReceiptParser.normalize("49, 88"))
    }
}
