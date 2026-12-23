package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Vehicle
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sign
import com.carlosalarcongu.nextdrive.ui.Corner.*

class CornerPhotosTest {
    private val red = Paint3(42f, 58f, 40f); private val blue = Paint3(35f, 10f, -45f); private val white = Paint3(88f, 0f, 2f); private val black = Paint3(14f, 0f, 0f); private val grey = Paint3(60f, 0f, 1f)
    private fun shot(c: Corner, paint: Paint3 = blue, plate: String? = null) = CornerShot(true, paint, 1.8f, c.lowSide * 0.12f, if (c.front) 0f else 0.03f, 1L shl (c.ordinal * 9) or (0xFFL shl c.ordinal * 12), plate, 0.8f)
    private fun four(change: (Corner, CornerShot) -> CornerShot = { _, s -> s }) = Corner.entries.associateWith { change(it, shot(it)) }

    @Test fun `cuatro fotos del mismo coche encajan`() {
        assertEquals(emptyList<CornerIssue>(), CornerCheck.issues(four()))
        assertEquals("sombra en una de ellas", emptyList<CornerIssue>(), CornerCheck.issues(four { c, s -> if (c == REAR_LEFT) s.copy(paint = Paint3(20f, 8f, -32f)) else s }))
        assertEquals("un coche rojo", emptyList<CornerIssue>(), CornerCheck.issues(four { c, s -> s.copy(paint = red, red = if (c.front) 0.5f else 0.1f) }))
    }

    @Test fun `señala la foto de otro coche y con cual no encaja`() {
        val i = CornerCheck.issues(four { c, s -> if (c == REAR_RIGHT) s.copy(paint = white) else s }).single()
        assertEquals(REAR_RIGHT, i.a); assertNotNull(i.b); assertEquals(CornerCheck.PAINT, i.reason)
        assertEquals("«Trasera derecha» no encaja con «Delantera izquierda»: el color del coche es distinto.", CornerIssue(REAR_RIGHT, FRONT_LEFT, CornerCheck.PAINT).text { it })
        val plate = CornerCheck.issues(four { c, s -> s.copy(plate = if (c == FRONT_LEFT) "9999ZZZ" else if (c == FRONT_RIGHT) null else "1234BBC") }).single()
        assertEquals(FRONT_LEFT, plate.a); assertEquals(CornerCheck.PLATE, plate.reason)
    }

    @Test fun `foto repetida, sin coche, del otro lado o cambiada`() {
        val same = CornerCheck.issues(four { c, s -> if (c == REAR_LEFT) s.copy(print = shot(REAR_RIGHT).print, slope = 0f) else s })
        assertEquals(CornerIssue(REAR_LEFT, REAR_RIGHT, CornerCheck.SAME), same.first())
        assertEquals(listOf(CornerIssue(FRONT_RIGHT, null, CornerCheck.NO_CAR)), CornerCheck.issues(four { c, s -> if (c == FRONT_RIGHT) CornerShot(false) else s }))
        assertEquals(listOf(CornerIssue(FRONT_LEFT, null, CornerCheck.SIDE)), CornerCheck.issues(four { c, s -> if (c == FRONT_LEFT) s.copy(slope = 0.12f) else s }))
        assertEquals(CornerCheck.SWAPPED, CornerCheck.issues(four { c, s -> s.copy(red = if (c.front) 0.03f else 0f) }).single().reason)
        assertEquals(CornerCheck.ANGLE, CornerCheck.issues(four { c, s -> if (c == REAR_LEFT) s.copy(match = 0.1f) else s }).single().reason)
    }

    @Test fun `colores que se confunden con la luz y colores que no`() {
        assertTrue(CornerCheck.samePaint(grey, Paint3(82f, -1f, 3f))); assertFalse(CornerCheck.samePaint(white, black)); assertFalse(CornerCheck.samePaint(red, blue)); assertFalse(CornerCheck.samePaint(red, grey))
        CornerCheck.lab(200, 20, 20).let { assertTrue(it.chroma > 60 && it.hue in 20f..50f) }; CornerCheck.lab(255, 255, 255).let { assertEquals(100f, it.l, 0.5f); assertTrue(it.chroma < 1) }
    }

    @Test fun `el lado que pisa mas abajo sale de la maqueta en cada esquina`() {
        val mesh = HoloMeshes.of(CarDesigns.designFor("Volkswagen", "Golf", 2016))
        for (c in Corner.entries) assertEquals(c.name, c.lowSide.toFloat(), sign(HoloReliefs.Projected(mesh, HoloCamera(c.yaw, 8f, mesh)).slope), 0f)
    }

    @Test fun `se guardan, se releen y dan la foto principal`() {
        val p = CornerPhotos().with(REAR_LEFT, "file:///a").with(FRONT_LEFT, "file:///b")
        assertEquals(p, CornerPhotos.parse(p.toJson())); assertEquals(listOf(FRONT_RIGHT, REAR_RIGHT), p.missing); assertNull(CornerPhotos().toJson())
        assertEquals(CornerPhotos(), CornerPhotos.parse("{roto")); assertEquals(CornerPhotos(), CornerPhotos.parse("{}")); assertEquals(FRONT_LEFT, p.cornerOf("file:///b"))
        val v = Vehicle(model = "Golf", cornerPhotos = p.toJson())
        assertEquals("file:///b", v.mainPhoto); assertEquals("file:///c", v.copy(imageUri = "file:///c").mainPhoto); assertNull(Vehicle(model = "Golf").mainPhoto)
    }

    @Test fun `años de fabricacion y adquisicion`() {
        assertNull(YearRules.problem("2015", "2019", 2026)); assertNull(YearRules.problem("20", "2019", 2026)); assertNull("se matricula a final de año", YearRules.problem("2019", "2018", 2026))
        assertNotNull(YearRules.problem("2019", "2010", 2026)); assertNotNull(YearRules.problem("2050", "", 2026)); assertNotNull(YearRules.problem("", "1700", 2026))
        val used = Vehicle(model = "Golf", purchaseYear = 2019)
        assertEquals(2019, used.modelYear); assertNull("de segunda mano no se sabe cuándo se matriculó", used.registrationYear); assertEquals(2019, used.copy(isSecondHand = false).registrationYear); assertEquals(2012, used.copy(year = 2012).modelYear)
    }

    @Test fun `sugerencias enteras al desplegar y filtradas al escribir`() {
        val brands = VehicleNames.brands
        assertEquals(brands, VehicleNames.suggestions(brands, "Toyota", false)); assertEquals(listOf("Toyota"), VehicleNames.suggestions(brands, "toyo", true)); assertEquals(listOf("Citroën"), VehicleNames.suggestions(brands, "citroen", true))
        assertEquals("Citroën", VehicleNames.brandKey("citroen")); assertTrue("Golf" in VehicleNames.modelsOf("volkswagen")); assertTrue(VehicleNames.modelsOf("Lada").isEmpty())
    }
}
