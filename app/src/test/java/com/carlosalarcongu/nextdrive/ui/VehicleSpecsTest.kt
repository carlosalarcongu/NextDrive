package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Vehicle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleSpecsTest {
    private fun v(brand: String, model: String, year: Int, fuel: String) = Vehicle(brand = brand, model = model, year = year, fuelType = fuel)
    private fun sheet(v: Vehicle) = VehicleSpecsEngine.sheetFor(v).flatMap { it.items }.associate { it.key to it.value }

    @Test fun `aceite segun la norma de cada fabricante`() {
        assertEquals("5W-30 · VW 504.00 / 507.00", sheet(v("Volkswagen", "Golf", 2016, "Diésel"))["oil"])
        assertEquals("0W-20 · VW 508.00", sheet(v("SEAT", "León", 2021, "Gasolina"))["oil"])
        assertEquals("5W-30 · BMW Longlife-04", sheet(v("BMW", "Serie 3", 2015, "Diésel"))["oil"])
        assertEquals("5W-30 · MB 229.52", sheet(v("Mercedes-Benz", "Clase C", 2019, "Diésel"))["oil"])
        assertEquals("0W-20 · API SP / ILSAC GF-6", sheet(v("Toyota", "Corolla", 2020, "Híbrido"))["oil"])
        assertEquals("5W-30 · Renault RN17", sheet(v("Dacia", "Sandero", 2022, "Gasolina"))["oil"])
        assertEquals("0W-20 · PSA B71 2010", sheet(v("Peugeot", "208", 2020, "Gasolina"))["oil"])
        assertEquals("un Opel anterior a Stellantis usa la norma GM", "5W-30 · GM dexos2", sheet(v("Opel", "Astra", 2015, "Gasolina"))["oil"])
        assertEquals("0W-20 · PSA B71 2010", sheet(v("Opel", "Corsa", 2021, "Gasolina"))["oil"])
    }

    @Test fun `un electrico no lleva aceite de motor ni deposito`() {
        val s = sheet(v("Tesla", "Model 3", 2022, "Eléctrico"))
        assertNull(s["oil"]); assertNull(s["tank"]); assertNull(s["spark"])
        assertEquals("DOT 3", s["brake_fluid"])
        assertTrue(s["battery"]!!.contains("auxiliar"))
    }

    @Test fun `presiones razonables y mas altas a plena carga`() {
        listOf(
            v("Fiat", "500", 2015, "Gasolina"), v("Volkswagen", "Golf", 2018, "Gasolina"), v("BMW", "X5", 2020, "Diésel"),
            v("Renault", "Kangoo", 2019, "Diésel"), v("Toyota", "Hilux", 2018, "Diésel"), v("Tesla", "Model Y", 2023, "Eléctrico")
        ).forEach { car ->
            val d = CarDesigns.designFor(car.brand, car.model, car.year)
            val (normal, loaded) = VehicleSpecsEngine.tirePressure(d, car.fuelType)
            listOf(normal.first, normal.second).forEach { assertTrue("${car.model}: $it", it in 1.9..3.6) }
            assertTrue(loaded.first > normal.first && loaded.second > normal.second)
        }
        val small = VehicleSpecsEngine.tirePressure(CarDesigns.designFor("Fiat", "500", 2015), "Gasolina").first.first
        val van = VehicleSpecsEngine.tirePressure(CarDesigns.designFor("Renault", "Kangoo", 2019), "Diésel").first.second
        assertTrue(van > small)
    }

    @Test fun `AdBlue solo en diesel modernos y bujias solo en gasolina`() {
        assertEquals("Sí · depósito de ~12–20 L", sheet(v("Peugeot", "3008", 2019, "Diésel"))["adblue"])
        assertNull(sheet(v("Peugeot", "3008", 2012, "Diésel"))["adblue"])
        assertNull(sheet(v("Peugeot", "3008", 2019, "Gasolina"))["adblue"])
        assertEquals(null, sheet(v("Peugeot", "3008", 2019, "Diésel"))["spark"])
    }

    @Test fun `el usuario corrige un valor y puede restablecerlo`() {
        val car = v("Volkswagen", "Golf", 2018, "Gasolina")
        val edited = VehicleSpecsEngine.withOverride(car, "tire_front", "2.5 bar")
        val item = VehicleSpecsEngine.sheetFor(edited).flatMap { it.items }.first { it.key == "tire_front" }
        assertEquals("2.5 bar", item.value); assertTrue(item.custom)
        val reset = VehicleSpecsEngine.withOverride(edited, "tire_front", " ")
        assertNull(reset.specsJson)
        assertFalse(VehicleSpecsEngine.sheetFor(reset).flatMap { it.items }.first { it.key == "tire_front" }.custom)
        assertEquals(VehicleSpecs(), VehicleSpecs.parse("{roto"))
    }

    @Test fun `todas las marcas del catalogo tienen ficha completa`() {
        CarCatalog.brands.forEach { (brand, models) ->
            models.forEach { m ->
                val s = sheet(v(brand, m.name, 2020, "Gasolina"))
                listOf("tire_size", "tire_front", "tire_rear", "brake_fluid", "coolant", "battery").forEach { k -> assertTrue("$brand ${m.name} sin $k", !s[k].isNullOrBlank()) }
            }
        }
    }

    @Test fun `luces segun la epoca - bombillas en los antiguos y LED en los nuevos`() {
        val old = sheet(v("Renault", "Clio", 1992, "Gasolina")); val mid = sheet(v("SEAT", "León", 2007, "Diésel")); val new = sheet(v("Volkswagen", "Golf", 2023, "Gasolina"))
        assertEquals("H4", old["light_low"]); assertEquals("H4 (la misma que las cortas)", old["light_high"]); assertNull("sin luz diurna antes de 2011", old["light_day"])
        assertEquals("H7", mid["light_low"]); assertEquals("PY21W (ámbar)", mid["light_turn"]); assertEquals("W5W", mid["light_position"])
        assertTrue(new["light_low"]!!.startsWith("LED"))
        val all = listOf("light_low", "light_high", "light_position", "light_fog_front", "light_fog_rear", "light_turn", "light_turn_side", "light_tail", "light_brake", "light_reverse", "light_plate", "light_cabin")
        for (s in listOf(old, mid, new)) assertTrue(all.all { !s[it].isNullOrBlank() })
        assertTrue(sheet(v("BMW", "Serie 5", 2008, "Diésel"))["light_low"]!!.contains("xenón"))
    }

    @Test fun `frenos segun tamaño, epoca y tipo`() {
        val small = sheet(v("Fiat", "Panda", 2012, "Gasolina")); val big = sheet(v("BMW", "X5", 2020, "Diésel")); val ev = sheet(v("Tesla", "Model 3", 2022, "Eléctrico")); val moto = sheet(v("KTM", "125 Duke", 2020, "Gasolina"))
        assertEquals("Tambores", small["brake_rear"]); assertTrue(big["brake_rear"]!!.startsWith("Discos")); assertTrue(big["brake_hand"]!!.startsWith("Eléctrico")); assertEquals("De palanca, por cable", small["brake_hand"])
        assertTrue("en un eléctrico las pastillas duran más", ev["brake_pads_front"]!!.contains("motor eléctrico"))
        assertEquals("Disco", moto["brake_front"]); assertNull(moto["brake_hand"]); assertNull(moto["light_fog_rear"]); assertNotNull(moto["light_low"])
        assertNull(sheet(v("Opel", "Corsa", 1995, "Gasolina"))["brake_aids"])
        assertEquals(listOf("Neumáticos", "Luces", "Frenos", "Motor", "Líquidos y clima", "Electricidad"), VehicleSpecsEngine.sheetFor(v("SEAT", "Ibiza", 2015, "Diésel")).map { it.title })
    }

    @Test fun `ninguna clave se repite - cada correccion va a su dato`() {
        for (car in listOf(v("SEAT", "Ibiza", 2015, "Diésel"), v("KTM", "125 Duke", 2020, "Gasolina"))) VehicleSpecsEngine.sheetFor(car).flatMap { it.items }.map { it.key }.let { assertEquals(it.size, it.toSet().size) }
    }
}
