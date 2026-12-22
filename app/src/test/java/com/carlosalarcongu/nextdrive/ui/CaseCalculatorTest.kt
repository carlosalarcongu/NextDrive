package com.carlosalarcongu.nextdrive.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.testutil.expense
import com.carlosalarcongu.nextdrive.testutil.vehicle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** «¿Y si…?»: las cuentas de cada caso y de dónde salen los valores de partida. */
@RunWith(AndroidJUnit4::class)
class CaseCalculatorTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L
    // 10.000 km a 6 L/100 y 1,50 €/L = 900 €; más 300 € de mantenimiento y 400 € de seguro
    private val base = CaseBase(10_000.0, EnergyUse(6.0, 1.5), null, mapOf(CategoryGroup.MANTENIMIENTO to 300.0, CategoryGroup.TRAMITES to 400.0))

    private fun impact(i: CaseInput, b: CaseBase = base) = CaseCalculator.impact(b, i)

    @Test fun `un año normal suma la energia y los demas gastos`() {
        val r = CaseCalculator.solve(base)
        assertEquals(1600.0, r.total, 1e-6); assertEquals(900.0, r.of(CategoryGroup.REPOSTAJE), 1e-6); assertEquals(0.16, r.costPerKm!!, 1e-9)
        assertEquals(0.0, impact(CaseInput()), 1e-9)
    }

    @Test fun `un viaje suma su combustible y sus extras cada vez`() {
        // 600 km = 36 L = 54 €, más 40 € de peajes, dos veces
        assertEquals(188.0, impact(CaseInput(tripKm = 600.0, trips = 2, tripExtras = 40.0)), 1e-6)
        assertEquals(11_200.0, CaseCalculator.solve(base, CaseInput(tripKm = 600.0, trips = 2)).km, 1e-6)
        assertEquals(0.0, impact(CaseInput(tripKm = 600.0, trips = 0, tripExtras = 40.0)), 1e-6)
    }

    @Test fun `otro precio del litro solo cambia el combustible`() {
        assertEquals(300.0, impact(CaseInput(fuelPrice = 2.0)), 1e-6)
        assertEquals(-300.0, impact(CaseInput(fuelPrice = 1.0)), 1e-6)
        assertEquals("la luz no afecta a un gasolina", 0.0, impact(CaseInput(electricityPrice = 9.0)), 1e-9)
    }

    @Test fun `las averias se reparten segun cada cuanto pasan`() {
        assertEquals(500.0, impact(CaseInput(breakdownCost = 500.0)), 1e-6)
        assertEquals(250.0, impact(CaseInput(breakdownCost = 500.0, breakdowns = BreakdownRate.Months(24.0))), 1e-6)
        assertEquals(1000.0, impact(CaseInput(breakdownCost = 500.0, breakdowns = BreakdownRate.Months(6.0))), 1e-6)
        assertEquals(250.0, impact(CaseInput(breakdownCost = 500.0, breakdowns = BreakdownRate.Km(20_000.0))), 1e-6)
        // Un campo a medio escribir no da infinito
        assertEquals(0.0, impact(CaseInput(breakdownCost = 500.0, breakdowns = BreakdownRate.Months(0.0))), 1e-9)
        assertEquals(0.0, impact(CaseInput(breakdownCost = 500.0, breakdowns = BreakdownRate.Km(0.0))), 1e-9)
    }

    @Test fun `mas km, otro consumo y otros gastos`() {
        assertEquals(450.0, impact(CaseInput(kmPerYear = 15_000.0)), 1e-6)
        assertEquals(-90.0, impact(CaseInput(consumption = 0.9)), 1e-6)
        assertEquals(70.0, impact(CaseInput(upkeep = 1.1)), 1e-6)
        assertEquals(0.0, CaseCalculator.solve(base, CaseInput(kmPerYear = 0.0)).of(CategoryGroup.REPOSTAJE), 1e-9)
        assertNull(CaseCalculator.solve(base, CaseInput(kmPerYear = 0.0)).costPerKm)
    }

    @Test fun `pasarse a electrico cambia toda la energia`() {
        // 10.000 km a 17 kWh/100 y 0,20 € = 340 €
        assertEquals(340.0 - 900.0, impact(CaseInput(swapToElectric = EnergyUse(17.0, 0.2))), 1e-6)
    }

    @Test fun `los cambios juntos se influyen entre si`() {
        // El viaje se paga al precio nuevo: 11.000 km a 6 L/100 y 2 €
        val r = CaseCalculator.solve(base, CaseInput(tripKm = 1000.0, fuelPrice = 2.0, breakdownCost = 100.0))
        assertEquals(1320.0, r.of(CategoryGroup.REPOSTAJE), 1e-6); assertEquals(1320.0 + 700 + 100, r.total, 1e-6)
    }

    private fun fuel(id: Long, ago: Int, km: Int) = Expense(id = id, vehicleId = 1, title = "Repostaje", dateMillis = now - ago * day, totalCost = 60.0, category = "Repostaje", iconName = "Gasolinera", registeredKm = km, liters = 40.0, pricePerLiter = 1.5)

    @Test fun `el punto de partida sale de los registros del coche`() {
        val list = listOf(
            fuel(1, 200, 10_000), fuel(2, 100, 12_000), fuel(3, 0, 14_000),
            expense(4, 1, 300.0, dateMillis = now - 30 * day), expense(5, 1, 120.0, "Avería", now - 40 * day), expense(6, 1, 80.0, "Trámites", now - 50 * day),
            expense(7, 1, 999.0, dateMillis = now - 400 * day), expense(8, 1, 999.0, dateMillis = now + 5 * day), expense(9, 2, 999.0, dateMillis = now - day), expense(10, 1, 999.0, dateMillis = now - day, deleted = true)
        )
        val b = CaseCalculator.base(vehicle(1), list, now)
        assertEquals(4000 / 200.0 * 365, b.kmPerYear, 1e-6); assertTrue(b.realKm)
        assertEquals(2.0, b.fuel!!.per100, 1e-6); assertEquals(1.5, b.fuel!!.price, 1e-9); assertTrue(b.realEnergy); assertNull(b.electricity)
        // Ni lo de hace más de un año, ni lo futuro, ni lo borrado, ni lo de otro coche
        assertEquals(mapOf(CategoryGroup.MANTENIMIENTO to 300.0, CategoryGroup.AVERIA to 120.0, CategoryGroup.TRAMITES to 80.0), b.others)
        assertEquals(12, b.months)
    }

    @Test fun `sin registros parte de valores orientativos y lo dice`() {
        val b = CaseCalculator.base(vehicle(1), emptyList(), now)
        assertEquals(CaseCalculator.REFERENCE_KM, b.kmPerYear, 0.0); assertFalse(b.realKm); assertFalse(b.realEnergy); assertEquals(0, b.months); assertTrue(CaseCalculator.solve(b).total > 0)
        val ev = CaseCalculator.base(vehicle(2).copy(fuelType = "Eléctrico"), emptyList(), now)
        assertNull(ev.fuel); assertNotNull(ev.electricity)
        // En un enchufable sin recargas apuntadas no se inventa la electricidad
        val phev = CaseCalculator.base(vehicle(3).copy(fuelType = Charging.PLUG_IN_HYBRID), emptyList(), now)
        assertNotNull(phev.fuel); assertNull(phev.electricity)
    }
}
