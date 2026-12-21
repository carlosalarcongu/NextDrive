package com.carlosalarcongu.nextdrive.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarDesignTest {

    @Test
    fun `todos los modelos del catalogo tienen generaciones validas`() {
        val problems = mutableListOf<String>()
        CarCatalog.brands.forEach { (brand, models) ->
            models.forEach { m ->
                val gens = CarDesigns.generationsFor(brand, m.name)
                if (gens.isEmpty()) problems += "$brand ${m.name}: sin generaciones"
                gens.forEach { g ->
                    val id = "$brand ${m.name} ${g.code ?: g.fromYear}"
                    if (g.fromYear !in 1945..2026) problems += "$id: año ${g.fromYear}"
                    if (g.lengthM !in 2.4f..5.8f) problems += "$id: largo ${g.lengthM}"
                    if (g.heightM !in 1.05f..2.10f) problems += "$id: alto ${g.heightM}"
                    if (g.wheelbaseM !in 1.7f..3.9f || g.wheelbaseM > g.lengthM * 0.82f) problems += "$id: batalla ${g.wheelbaseM}"
                    g.faceliftYear?.let { r -> if (r <= g.fromYear || (g.toYear != null && r > g.toYear!!)) problems += "$id: restyling $r fuera de la generación" }
                    val unknown = g.traits - setOf("3p", "fb", "cs", "mid", "rear", "long", "box", "round", "pop", "rr", "sp", "wing", "sw", "lb")
                    if (unknown.isNotEmpty()) problems += "$id: rasgos desconocidos $unknown"
                }
                gens.zipWithNext().forEach { (a, b) -> if (b.fromYear <= a.fromYear) problems += "$brand ${m.name}: generaciones desordenadas" }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `la geometria de cada generacion es coherente`() {
        val problems = mutableListOf<String>()
        CarCatalog.brands.forEach { (brand, models) ->
            models.forEach { m ->
                CarDesigns.generationsFor(brand, m.name).forEach { gen ->
                    listOfNotNull(gen.fromYear, gen.faceliftYear).forEach { year ->
                        val d = CarDesigns.designFor(brand, m.name, year)
                        val g = CarDesigns.geometry(d)
                        val id = "$brand ${m.name} $year"
                        val xs = g.body.map { it.x }; val ys = g.body.map { it.y }
                        if (xs.min() < -0.01f || xs.max() > d.lengthM + 0.01f) problems += "$id: carrocería fuera de largo"
                        if (ys.min() < 0.05f || ys.max() > d.heightM + 0.05f) problems += "$id: carrocería fuera de alto"
                        g.wheels.forEach { w -> if (w.x - g.wheelRadius < -0.15f || w.x + g.wheelRadius > d.lengthM + 0.1f) problems += "$id: rueda fuera" }
                        if (g.wheels[1].x - g.wheels[0].x < 2 * g.wheelRadius + 0.3f) problems += "$id: ruedas solapadas"
                        g.windows.forEach { win ->
                            if (win.any { it.x < -0.01f || it.x > d.lengthM || it.y > d.heightM || it.y < g.beltLine.first.y - 0.01f }) problems += "$id: ventanilla fuera del habitáculo"
                            val wx = win.map { it.x }
                            if (wx.max() - wx.min() < 0.12f) problems += "$id: ventanilla degenerada"
                        }
                    }
                }
            }
        }
        assertTrue(problems.take(40).joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `el año elige la generacion y el restyling`() {
        val golf2015 = CarDesigns.designFor("Volkswagen", "Golf", 2015)
        assertEquals("VII", golf2015.generation?.code)
        assertFalse(golf2015.isFacelift)
        val golf2018 = CarDesigns.designFor("Volkswagen", "Golf", 2018)
        assertEquals("VII", golf2018.generation?.code)
        assertTrue(golf2018.isFacelift)
        assertEquals("VIII", CarDesigns.designFor("Volkswagen", "Golf", 2021).generation?.code)
        assertEquals("I", CarDesigns.designFor("Volkswagen", "Golf", 1976).generation?.code)
        assertEquals("sin año, la generación actual", "VIII", CarDesigns.designFor("Volkswagen", "Golf", null).generation?.code)
        assertEquals("Golf VII (2012–2019) · restyling 2017", golf2018.generationLabel)
    }

    @Test
    fun `la carroceria puede cambiar entre generaciones`() {
        assertEquals(BodyStyle.COUPE, CarDesigns.designFor("Ford", "Puma", 1999).body)
        assertEquals(BodyStyle.SUV, CarDesigns.designFor("Ford", "Puma", 2021).body)
        assertEquals(BodyStyle.MPV, CarDesigns.designFor("Peugeot", "3008", 2012).body)
        assertEquals(BodyStyle.SUV, CarDesigns.designFor("Peugeot", "3008", 2018).body)
        assertEquals(BodyStyle.HATCHBACK, CarDesigns.designFor("DS Automobiles", "DS 3", 2014).body)
    }

    @Test
    fun `los faros siguen la epoca y los rasgos del modelo`() {
        assertEquals(LightStyle.ROUND, CarDesigns.designFor("Porsche", "911", 2020).headlights)
        assertEquals(LightStyle.POPUP, CarDesigns.designFor("Mazda", "MX-5", 1990).headlights)
        assertEquals(LightStyle.SWEPT, CarDesigns.designFor("Mazda", "MX-5", 2000).headlights)
        assertEquals(LightStyle.RECT, CarDesigns.designFor("BMW", "Serie 3", 1993).headlights)
        assertEquals(LightStyle.SLIM, CarDesigns.designFor("BMW", "Serie 3", 2020).headlights)
    }

    @Test
    fun `cada generacion tiene un dibujo distinto`() {
        val g7 = CarDesigns.geometry(CarDesigns.designFor("Volkswagen", "Golf", 2014))
        val g1 = CarDesigns.geometry(CarDesigns.designFor("Volkswagen", "Golf", 1978))
        assertNotEquals(g7.body, g1.body)
        val rav3p = CarDesigns.designFor("Toyota", "RAV4", 1996)
        assertTrue(rav3p.threeDoor)
        assertNotNull(CarDesigns.geometry(rav3p).spareWheel)
        assertNull(CarDesigns.geometry(CarDesigns.designFor("Toyota", "RAV4", 2021)).spareWheel)
    }

    @Test
    fun `variantes por nombre y modelos desconocidos`() {
        val touring = CarDesigns.designFor("BMW", "Serie 3 Touring", 2016)
        assertEquals(BodyStyle.ESTATE, touring.body)
        assertEquals("F30", touring.generation?.code)
        assertEquals("Golf GTI usa la generación del Golf", "VII", CarDesigns.designFor("Volkswagen", "Golf GTI", 2016).generation?.code)
        val unknown = CarDesigns.designFor("Marca rara", "Modelo X9", 2010)
        assertNull(unknown.generation)
        assertTrue(CarDesigns.geometry(unknown).body.size > 6)
        assertNull(CarDesigns.designFor("SEAT", "", 2010).generation)
    }

    @Test fun `Golf, Polo y A3 no se dibujan igual`() {
        val golf = CarDesigns.designFor("Volkswagen", "Golf", 2016)
        val polo = CarDesigns.designFor("Volkswagen", "Polo", 2019)
        val a3 = CarDesigns.designFor("Audi", "A3", 2017)
        val geos = listOf(golf, polo, a3).map { CarDesigns.geometry(it) }
        assertEquals("llantas distintas", 3, geos.map { it.signature!!.wheel }.toSet().size)
        assertEquals("perfiles distintos", 3, geos.map { it.body }.toSet().size)
        // Rasgos de marca: Audi lleva caderas marcadas y luz diurna en L; VW, el pilar C grueso
        assertTrue(geos[2].haunches.isNotEmpty() && geos[2].drlLeg != null)
        assertTrue(geos[0].haunches.isEmpty())
        assertEquals(CPillar.THICK, geos[0].signature!!.language.cPillar)
        assertEquals(CPillar.HOFMEISTER, CarDesigns.geometry(CarDesigns.designFor("BMW", "Serie 3", 2020)).signature!!.language.cPillar)
    }

    @Test fun `dentro de cada marca no hay dos modelos con el mismo dibujo`() {
        val problems = CarCatalog.brands.mapNotNull { (brand, models) ->
            val drawings = models.map { m ->
                val g = CarDesigns.geometry(CarDesigns.designFor(brand, m.name, 2020))
                m.name to Triple(g.body.map { Math.round(it.x * 100) to Math.round(it.y * 100) }, g.signature!!.wheel, g.windows.size)
            }
            val dupes = drawings.groupBy { it.second }.filter { it.value.size > 1 }.map { it.value.map { p -> p.first } }
            if (dupes.isEmpty()) null else "$brand: $dupes"
        }
        assertTrue("mismos dibujos: $problems", problems.isEmpty())
    }

    @Test fun `la firma es estable para el mismo coche`() {
        val a = CarSignatures.signatureFor(CarDesigns.designFor("SEAT", "León", 2018))
        val b = CarSignatures.signatureFor(CarDesigns.designFor("SEAT", "León", 2018))
        assertEquals(a, b)
        val other = CarSignatures.signatureFor(CarDesigns.designFor("SEAT", "León", 2005))
        assertTrue("otra generación, otra firma", a.fingerprint != other.fingerprint)
    }
}
