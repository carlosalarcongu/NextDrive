package com.carlosalarcongu.nextdrive.ui

import org.junit.Assert.*
import org.junit.Test

class CarCatalogTest {
    @Test
    fun `cada marca tiene como mucho 10 modelos y sin repetir`() {
        CarCatalog.brands.forEach { (brand, models) ->
            assertTrue("$brand tiene ${models.size}", models.size in 5..10)
            assertEquals("$brand repite modelos", models.size, models.map { it.name }.toSet().size)
        }
    }

    @Test
    fun `las marcas con historia suficiente tienen exactamente 10`() {
        val short = CarCatalog.brands.filterValues { it.size < 10 }.keys
        assertEquals(setOf("Cupra", "DS Automobiles", "Polestar", "Smart", "Tesla"), short)
    }

    @Test
    fun `carroceria desde el catalogo sin importar mayusculas ni acentos`() {
        assertEquals(BodyStyle.SUV, CarCatalog.bodyStyleFor("Toyota", "rav4"))
        assertEquals(BodyStyle.OFFROAD, CarCatalog.bodyStyleFor("land rover", "Defender 110"))
        assertEquals(BodyStyle.SEDAN, CarCatalog.bodyStyleFor("SEAT", "cordoba"))
        assertEquals(BodyStyle.HATCHBACK, CarCatalog.bodyStyleFor("Volkswagen", "Golf GTI"))
        assertEquals(BodyStyle.PICKUP, CarCatalog.bodyStyleFor("Tesla", "Cybertruck"))
    }

    @Test
    fun `modelos fuera del catalogo se deducen por el nombre`() {
        assertEquals(BodyStyle.SUV, CarCatalog.bodyStyleFor("BMW", "X6"))
        assertEquals(BodyStyle.CONVERTIBLE, CarCatalog.bodyStyleFor("Opel", "Astra Cabrio"))
        assertEquals(BodyStyle.ESTATE, CarCatalog.bodyStyleFor("Audi", "A4 Avant"))
        assertEquals(BodyStyle.HATCHBACK, CarCatalog.bodyStyleFor(null, "Desconocido"))
        assertEquals(BodyStyle.HATCHBACK, CarCatalog.bodyStyleFor("Seat", ""))
        // Palabras sueltas: "GTI" no es coupé, "Swift" no es familiar, "Sportsvan" no es furgoneta
        assertEquals(BodyStyle.HATCHBACK, CarCatalog.bodyStyleFor("Volkswagen", "Golf GTI"))
        assertEquals(BodyStyle.HATCHBACK, CarCatalog.bodyStyleFor("Suzuki", "Swift Sport"))
        assertEquals(BodyStyle.HATCHBACK, CarCatalog.bodyStyleFor("Volkswagen", "Golf Sportsvan"))
        assertEquals(BodyStyle.ESTATE, CarCatalog.bodyStyleFor("Volkswagen", "Golf Variant"))
        assertEquals(BodyStyle.VAN, CarCatalog.bodyStyleFor("Mercedes-Benz", "Vito"))
    }

    @Test
    fun `cada modelo del catalogo se reconoce con su propia carroceria`() {
        CarCatalog.brands.forEach { (brand, models) ->
            models.forEach { m -> assertEquals("$brand ${m.name}", m.body, CarCatalog.bodyStyleFor(brand, m.name)) }
        }
    }

    @Test
    fun `el formulario sugiere exactamente los modelos del catalogo`() {
        assertEquals(CarCatalog.modelNames, carDatabaseMock)
        assertEquals(42, carDatabaseMock.size) // 41 marcas de coches y KTM
    }
}
