package com.carlosalarcongu.nextdrive.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.ui.theme.*
import org.junit.Assert.*
import org.junit.Test

/** Escalado de letra, formas de tarjeta y colores de categoría. */
class ThemeLogicTest {
    @Test fun `escala de letra para cada tamano y valor por defecto`() {
        assertEquals(0.85f, fontScaleFor("PEQUEÑO"))
        assertEquals(1.0f, fontScaleFor("MEDIANO"))
        assertEquals(1.15f, fontScaleFor("GRANDE"))
        assertEquals(1.3f, fontScaleFor("MUY_GRANDE"))
        assertEquals(1.5f, fontScaleFor("ENORME"))
        assertEquals("Valor desconocido = mediano", 1.0f, fontScaleFor("???"))
    }

    @Test fun `la tipografia escala todos los estilos`() {
        val big = scaledTypography(1.5f, bold = false)
        assertEquals(24.sp, big.bodyLarge.fontSize)        // 16 * 1.5
        assertEquals(36.sp, big.headlineSmall.fontSize)    // 24 * 1.5
        assertEquals(big.bodyLarge.lineHeight, (24 * 1.5).sp)
        // Estilos que antes no se escalaban
        assertEquals(Typography.bodySmall.fontSize * 1.5f, big.bodySmall.fontSize)
        assertEquals(Typography.labelMedium.fontSize * 1.5f, big.labelMedium.fontSize)
    }

    @Test fun `texto en negrita aumenta el grosor sin cambiar el tamano`() {
        val normal = scaledTypography(1f, bold = false)
        val bold = scaledTypography(1f, bold = true)
        assertEquals(normal.bodyLarge.fontSize, bold.bodyLarge.fontSize)
        assertTrue(bold.bodyLarge.fontWeight!!.weight > normal.bodyLarge.fontWeight!!.weight)
        assertTrue(bold.headlineSmall.fontWeight!!.weight >= FontWeight.Bold.weight)
    }

    @Test fun `estilos de tarjeta distintos y suave por defecto`() {
        val sharp = shapesFor("AFILADO"); val soft = shapesFor("SUAVE"); val round = shapesFor("REDONDEADO")
        assertNotEquals(sharp.medium, soft.medium)
        assertNotEquals(soft.medium, round.medium)
        assertEquals(soft, shapesFor("desconocido"))
    }

    @Test fun `colores de categoria agrupan piezas y consumibles con mantenimiento`() {
        val c = CategoryColors(Color.Green, Color.Yellow, Color.Red, Color.Blue, Color.Gray)
        assertEquals(Color.Green, c.forCategory("Repostaje"))
        assertEquals(Color.Yellow, c.forCategory("Mantenimiento"))
        assertEquals(Color.Yellow, c.forCategory("Pieza"))
        assertEquals(Color.Yellow, c.forCategory("Consumible"))
        assertEquals(Color.Red, c.forCategory("Avería"))
        assertEquals(Color.Blue, c.forCategory("Trámites"))
        assertEquals(Color.Gray, c.forCategory("Otra"))
    }

    @Test fun `las paletas antiguas conservan su clave`() {
        assertTrue(PaletteKeys.containsAll(listOf("VAMPIRIC", "FRUTAL", "MONOCROMÁTICO")))
        assertEquals(7, PaletteKeys.size)
    }
}
