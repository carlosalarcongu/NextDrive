package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class StatsEngineTest {

    private fun at(y: Int, m: Int, d: Int = 15): Long = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis
    private val now = at(2025, 6, 20)
    private val car = Vehicle(id = 1, model = "Ibiza")
    private val van = Vehicle(id = 2, model = "Berlingo", nickname = "La furgo")

    private fun fuel(id: Long, date: Long, liters: Double, price: Double, km: Int?, vehicleId: Long = 1) =
        Expense(id = id, vehicleId = vehicleId, title = "Repostaje", dateMillis = date, totalCost = liters * price, category = "Repostaje", liters = liters, pricePerLiter = price, registeredKm = km)

    private fun other(id: Long, date: Long, cost: Double, cat: String, vehicleId: Long = 1, deleted: Boolean = false) =
        Expense(id = id, vehicleId = vehicleId, title = cat, dateMillis = date, totalCost = cost, category = cat, isDeleted = deleted)

    @Test
    fun `solo cuentan gastos vigentes, pasados y de vehiculos activos`() {
        val gone = Vehicle(id = 3, model = "Viejo", isDeleted = true)
        val list = listOf(
            other(1, at(2025, 5), 100.0, "Mantenimiento"),
            other(2, at(2025, 5), 50.0, "Mantenimiento", deleted = true),
            other(3, at(2025, 9), 70.0, "Trámites"), // programado (futuro)
            other(4, at(2025, 5), 80.0, "Avería", vehicleId = 3)
        )
        val r = StatsEngine.relevantExpenses(list, listOf(car, gone), now)
        assertEquals(listOf(1L), r.map { it.id })
    }

    @Test
    fun `las barras mensuales incluyen los meses sin gasto y agrupan categorias`() {
        val list = listOf(other(1, at(2025, 2), 100.0, "Pieza"), other(2, at(2025, 2), 20.0, "Consumible"), other(3, at(2025, 6), 60.0, "Repostaje"))
        val b = StatsEngine.buckets(list, StatsPeriod.M6, now)
        assertEquals(listOf("ene", "feb", "mar", "abr", "may", "jun"), b.map { it.label })
        assertEquals(120.0, b[1].byGroup[CategoryGroup.MANTENIMIENTO]!!, 0.001)
        assertEquals(0.0, b[2].total, 0.001)
        assertEquals(60.0, b[5].byGroup[CategoryGroup.REPOSTAJE]!!, 0.001)
    }

    @Test
    fun `con mas de dos años de historial agrupa por años`() {
        val list = listOf(other(1, at(2021, 3), 300.0, "Avería"), other(2, at(2025, 1), 200.0, "Trámites"))
        val b = StatsEngine.buckets(list, StatsPeriod.ALL, now)
        assertEquals(listOf("2021", "2022", "2023", "2024", "2025"), b.map { it.label })
        assertEquals(300.0, b.first().total, 0.001)
    }

    @Test
    fun `el consumo se calcula con los litros entre repostajes consecutivos`() {
        val list = listOf(
            fuel(1, at(2025, 3, 1), 40.0, 1.5, 10_000),
            fuel(2, at(2025, 3, 20), 30.0, 1.5, 10_500), // 30 L / 500 km = 6.0
            fuel(3, at(2025, 4, 10), 35.0, 1.6, 11_000), // 35 L / 500 km = 7.0
            fuel(4, at(2025, 4, 12), 20.0, 1.6, 11_005), // tramo de 5 km: se descarta
            fuel(5, at(2025, 5, 1), 30.0, 1.6, null)     // sin odómetro: se ignora
        )
        val c = StatsEngine.consumptionSeries(list)
        assertEquals(2, c.size)
        assertEquals(6.0, c[0].y, 1e-9)
        assertEquals(7.0, c[1].y, 1e-9)
        val k = StatsEngine.kpis(list, StatsPeriod.ALL, now)
        assertEquals(6.5, k.averageConsumption!!, 0.001)
        assertEquals(1005, StatsEngine.kmDriven(list))
    }

    @Test
    fun `el consumo no mezcla vehiculos`() {
        val list = listOf(fuel(1, at(2025, 3, 1), 40.0, 1.5, 10_000, 1), fuel(2, at(2025, 3, 5), 30.0, 1.5, 50_000, 2), fuel(3, at(2025, 3, 9), 50.0, 1.5, 10_800, 1))
        val c = StatsEngine.consumptionSeries(list)
        assertEquals(1, c.size)
        assertEquals(6.25, c[0].y, 1e-9)
    }

    @Test
    fun `indicadores de coste por km y media mensual`() {
        val list = listOf(fuel(1, at(2025, 1, 10), 50.0, 1.5, 20_000), other(2, at(2025, 3), 225.0, "Mantenimiento").copy(registeredKm = 21_000))
        val k = StatsEngine.kpis(list, StatsPeriod.M6, now)
        assertEquals(300.0, k.total, 0.001)
        assertEquals(50.0, k.monthlyAverage, 0.001)
        assertEquals(0.3, k.costPerKm!!, 0.0001)
        assertEquals(1.5, k.averageFuelPrice!!, 0.0001)
        assertNull("sin dos repostajes con odómetro no hay consumo", k.averageConsumption)
    }

    @Test
    fun `el precio por litro se deduce si falta y descarta valores absurdos`() {
        assertEquals(1.6, StatsEngine.unitPrice(Expense(vehicleId = 1, title = "", dateMillis = 0, totalCost = 64.0, category = "Repostaje", liters = 40.0))!!, 0.0001)
        assertNull(StatsEngine.unitPrice(Expense(vehicleId = 1, title = "", dateMillis = 0, totalCost = 64.0, category = "Repostaje", pricePerLiter = 64.0)))
    }

    @Test
    fun `reparto en orden fijo de categorias y fracciones que suman 1`() {
        val list = listOf(other(1, at(2025, 5), 75.0, "Repostaje"), other(2, at(2025, 5), 25.0, "Avería"))
        val s = StatsEngine.categoryShares(list)
        assertEquals(listOf(CategoryGroup.AVERIA, CategoryGroup.REPOSTAJE), s.map { it.group })
        assertEquals(1.0, s.sumOf { it.fraction }, 0.0001)
    }

    @Test
    fun `acumulado del año frente al anterior`() {
        val list = listOf(other(1, at(2024, 2), 100.0, "Trámites"), other(2, at(2024, 11), 50.0, "Trámites"), other(3, at(2025, 1), 30.0, "Avería"), other(4, at(2025, 6), 20.0, "Avería"))
        val y = StatsEngine.yearComparison(list, now)
        assertEquals(2025, y.currentYear)
        assertEquals(6, y.current.size) // hasta junio
        assertEquals(50.0, y.current.last(), 0.001)
        assertEquals(12, y.previous.size)
        assertEquals(100.0, y.previous[5], 0.001)
        assertEquals(150.0, y.previous.last(), 0.001)
    }

    @Test
    fun `gasto por vehiculo ordenado y con su apodo`() {
        val list = listOf(other(1, at(2025, 5), 40.0, "Avería", 1), other(2, at(2025, 5), 90.0, "Avería", 2))
        val v = StatsEngine.vehicleTotals(list, listOf(car, van))
        assertEquals(listOf("La furgo", "Ibiza"), v.map { it.name })
    }

    @Test
    fun `escala de ejes con pasos limpios`() {
        assertEquals(400.0 to 100.0, niceScale(370.0))
        assertEquals(1.0 to 0.25, niceScale(0.0))
        val (max, step) = niceScale(1234.0)
        assertTrue(max >= 1234.0 && (step == 250.0 || step == 500.0))
    }
}
