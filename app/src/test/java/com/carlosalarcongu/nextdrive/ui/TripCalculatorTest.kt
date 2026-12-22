package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.testutil.vehicle
import org.junit.Assert.*
import org.junit.Test

class TripCalculatorTest {
    private fun input(by: TripBy, value: Double) = TripInput(by, value, per100 = 6.0, price = 1.5, capacity = 50.0)

    @Test fun `por distancia salen volumen, coste, deposito y reparto`() {
        val r = TripCalculator.solve(input(TripBy.DISTANCIA, 300.0).copy(people = 4, roundTrip = true, extras = 10.0, co2PerUnit = 2.3))!!
        assertEquals(600.0, r.km, 1e-6); assertEquals(36.0, r.volume, 1e-6); assertEquals(54.0, r.energyCost, 1e-6)
        assertEquals(64.0, r.total, 1e-6); assertEquals(16.0, r.perPerson, 1e-6)
        assertEquals(72.0, r.percent!!, 1e-6); assertEquals(0, r.stops); assertEquals(82.8, r.co2!!, 1e-6); assertEquals(64.0 / 600, r.costPerKm!!, 1e-9)
    }

    @Test fun `los cuatro modos dan el mismo viaje`() {
        val d = TripCalculator.solve(input(TripBy.DISTANCIA, 500.0))!!
        for (o in listOf(input(TripBy.COSTE, d.total), input(TripBy.VOLUMEN, d.volume), input(TripBy.CARGA, d.percent!!))) {
            val r = TripCalculator.solve(o)!!
            assertEquals(o.by.name, d.km, r.km, 1e-6); assertEquals(o.by.name, d.total, r.total, 1e-6)
        }
    }

    @Test fun `el presupuesto descuenta los extras y nunca sale negativo`() {
        assertEquals(20.0, TripCalculator.solve(input(TripBy.COSTE, 40.0).copy(extras = 10.0))!!.volume, 1e-6)
        assertEquals(0.0, TripCalculator.solve(input(TripBy.COSTE, 5.0).copy(extras = 10.0))!!.km, 1e-6)
    }

    @Test fun `ida y vuelta solo afecta a la distancia`() =
        assertEquals(20.0, TripCalculator.solve(input(TripBy.VOLUMEN, 20.0).copy(roundTrip = true))!!.volume, 1e-6)

    @Test fun `paradas saliendo con el deposito lleno`() {
        fun stops(km: Double) = TripCalculator.solve(input(TripBy.DISTANCIA, km))!!.stops
        assertEquals(0, stops(0.0)); assertEquals(0, stops(50 / 6.0 * 100)); assertEquals(1, stops(900.0)); assertEquals(2, stops(1700.0))
    }

    @Test fun `datos imposibles no dan resultado`() {
        assertNull(TripCalculator.solve(input(TripBy.DISTANCIA, 100.0).copy(per100 = 0.0)))
        assertNull(TripCalculator.solve(input(TripBy.CARGA, 50.0).copy(capacity = null)))
        assertNull(TripCalculator.solve(input(TripBy.COSTE, 50.0).copy(price = 0.0)))
        assertNull(TripCalculator.solve(input(TripBy.DISTANCIA, -1.0)))
    }

    private fun fuel(id: Long, km: Int, l: Double, price: Double, day: Int, kwh: Boolean = false) = Expense(id = id, vehicleId = 1, title = "R", dateMillis = day * 86_400_000L, totalCost = l * price, category = "Repostaje",
        registeredKm = km, liters = l, pricePerLiter = price, details = if (kwh) Charging.details(null) else null)

    @Test fun `parte del consumo real y del ultimo precio`() {
        val v = vehicle(1).copy(year = 2018)
        val d = TripCalculator.defaults(v, listOf(fuel(1, 1000, 30.0, 1.4, 1), fuel(2, 1500, 25.0, 1.6, 9), fuel(3, 2000, 25.0, 1.5, 5)), false, now = 100 * 86_400_000L)
        assertTrue(d.realPer100 && d.realPrice); assertEquals(5.0, d.per100, 1e-6); assertEquals(1.6, d.price, 1e-6)
        assertTrue("depósito ${d.capacity}", d.capacity!! in 30.0..70.0)
    }

    @Test fun `sin registros usa valores orientativos y no mezcla litros con kWh`() {
        val v = vehicle(1).copy(fuelType = Charging.PLUG_IN_HYBRID, year = 2022)
        val d = TripCalculator.defaults(v, listOf(fuel(1, 1000, 8.0, 0.15, 1, true), fuel(2, 1040, 8.0, 0.15, 2, true)), false, now = 100 * 86_400_000L)
        assertFalse(d.realPer100); assertFalse(d.realPrice); assertTrue(d.per100 in 3.0..8.0)
        assertEquals(0.15, TripCalculator.defaults(v, listOf(fuel(1, 1000, 8.0, 0.15, 1, true)), true, now = 100 * 86_400_000L).price, 1e-6)
    }
}
