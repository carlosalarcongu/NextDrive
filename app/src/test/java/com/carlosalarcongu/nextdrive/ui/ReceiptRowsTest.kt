package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.ui.ReceiptScanner.OcrPiece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reconstrucción de las líneas del ticket a partir de los trozos que devuelve el OCR. */
class ReceiptRowsTest {

    @Test fun `etiqueta y valor en bloques separados vuelven a la misma fila`() {
        val rows = ReceiptScanner.rebuildRows(listOf(
            OcrPiece("REPSOL", 10, 40, 100),
            OcrPiece("35,42", 62, 88, 400), OcrPiece("LITROS", 60, 90, 20),
            OcrPiece("1,589 €", 112, 138, 400), OcrPiece("PRECIO/L", 110, 140, 20),
            OcrPiece("56,28 €", 163, 190, 400), OcrPiece("TOTAL", 160, 190, 20)
        ))
        assertEquals(listOf("REPSOL", "LITROS 35,42", "PRECIO/L 1,589 €", "TOTAL 56,28 €"), rows)
        val r = ReceiptParser.parse(rows)
        assertTrue(r.consistent)
    }

    @Test fun `una foto algo torcida sigue agrupando bien`() {
        val rows = ReceiptScanner.rebuildRows(listOf(
            OcrPiece("TOTAL", 100, 130, 10), OcrPiece("20,00", 108, 138, 300), // 8 px de inclinación
            OcrPiece("IVA", 150, 180, 10), OcrPiece("3,47", 158, 188, 300)
        ))
        assertEquals(listOf("TOTAL 20,00", "IVA 3,47"), rows)
    }

    @Test fun `trozos vacios se ignoran y una foto sin texto da filas vacias`() {
        assertEquals(emptyList<String>(), ReceiptScanner.rebuildRows(listOf(OcrPiece("  ", 0, 10, 0))))
        assertEquals(emptyList<String>(), ReceiptScanner.rebuildRows(emptyList()))
    }
}
