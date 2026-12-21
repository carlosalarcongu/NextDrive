package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import java.util.Calendar

/**
 * Cálculos de la página de gráficas. Todo es puro (sin Android) y recibe "ahora" como
 * parámetro para poder probarlo con fechas fijas.
 */

/** Periodo de análisis. [months] = null significa "todo el historial". */
enum class StatsPeriod(val label: String, val months: Int?) {
    M3("3 meses", 3), M6("6 meses", 6), Y1("1 año", 12), ALL("Todo", null)
}

/** Grupos de categoría en el orden de apilado validado para daltonismo. */
enum class CategoryGroup(val label: String) {
    AVERIA("Avería"), REPOSTAJE("Repostaje"), MANTENIMIENTO("Mantenimiento"), TRAMITES("Trámites"), OTROS("Otros");

    companion object {
        fun of(category: String): CategoryGroup = when (category) {
            "Avería" -> AVERIA
            "Repostaje" -> REPOSTAJE
            "Mantenimiento", "Pieza", "Consumible" -> MANTENIMIENTO
            "Trámites" -> TRAMITES
            else -> OTROS
        }
    }
}

data class Kpis(
    val total: Double,
    val monthlyAverage: Double,
    val costPerKm: Double?,
    val averageConsumption: Double?,
    val averageFuelPrice: Double?,
    val records: Int
)

/** Una barra del gráfico mensual: etiqueta del periodo y gasto por grupo. */
data class PeriodBucket(val label: String, val startMillis: Long, val byGroup: Map<CategoryGroup, Double>) {
    val total: Double get() = byGroup.values.sum()
}

data class CategoryShare(val group: CategoryGroup, val amount: Double, val fraction: Double)

data class SeriesPoint(val x: Long, val y: Double)

data class VehicleTotal(val vehicleId: Long, val name: String, val total: Double, val costPerKm: Double?)

/** Curvas de gasto acumulado mes a mes (índice 0 = enero). */
data class YearComparison(val currentYear: Int, val current: List<Double>, val previous: List<Double>)

object StatsEngine {

    /** Gastos que cuentan: no borrados, de vehículos no borrados y ya ocurridos (no programados). */
    fun relevantExpenses(expenses: List<Expense>, vehicles: List<Vehicle>, now: Long, vehicleId: Long? = null): List<Expense> {
        val activeIds = vehicles.filter { !it.isDeleted }.map { it.id }.toSet()
        return expenses.filter {
            !it.isDeleted && it.vehicleId in activeIds && it.dateMillis <= now && (vehicleId == null || it.vehicleId == vehicleId)
        }
    }

    fun periodStart(period: StatsPeriod, now: Long): Long? = period.months?.let { months ->
        Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -(months - 1))
        }.timeInMillis
    }

    fun inPeriod(expenses: List<Expense>, period: StatsPeriod, now: Long): List<Expense> {
        val start = periodStart(period, now) ?: return expenses
        return expenses.filter { it.dateMillis >= start }
    }

    /** Precio por litro de un repostaje: el guardado o, si falta, total / litros. */
    fun unitPrice(e: Expense): Double? {
        val p = e.pricePerLiter?.takeIf { it > 0 } ?: e.liters?.takeIf { it > 0 }?.let { e.totalCost / it }
        return p?.takeIf { it in 0.2..5.0 }
    }

    fun kpis(periodExpenses: List<Expense>, period: StatsPeriod, now: Long): Kpis {
        val total = periodExpenses.sumOf { it.totalCost }
        val months = when (val m = period.months) {
            null -> periodExpenses.minOfOrNull { it.dateMillis }?.let { monthsBetween(it, now) } ?: 1
            else -> m
        }.coerceAtLeast(1)
        val km = kmDriven(periodExpenses)
        val consumption = consumptionSeries(periodExpenses).map { it.y }.takeIf { it.isNotEmpty() }?.average()
        val prices = periodExpenses.filter { it.category == "Repostaje" }.mapNotNull { unitPrice(it) }
        return Kpis(
            total = total,
            monthlyAverage = total / months,
            costPerKm = km?.takeIf { it > 0 }?.let { total / it },
            averageConsumption = consumption,
            averageFuelPrice = prices.takeIf { it.isNotEmpty() }?.average(),
            records = periodExpenses.size
        )
    }

    /** Kilómetros recorridos según las lecturas de odómetro de los gastos (por vehículo). */
    fun kmDriven(expenses: List<Expense>): Int? {
        val perVehicle = expenses.filter { (it.registeredKm ?: 0) > 0 }.groupBy { it.vehicleId }
            .mapNotNull { (_, list) ->
                val kms = list.mapNotNull { it.registeredKm }
                if (kms.size < 2) null else kms.max() - kms.min()
            }
        return perVehicle.takeIf { it.isNotEmpty() }?.sum()
    }

    /**
     * Barras del gráfico de gasto: por mes hasta 24 meses de historial; por año si hay más.
     * Siempre incluye los meses sin gasto para que el eje temporal sea continuo.
     */
    fun buckets(periodExpenses: List<Expense>, period: StatsPeriod, now: Long): List<PeriodBucket> {
        val start = periodStart(period, now) ?: periodExpenses.minOfOrNull { it.dateMillis } ?: return emptyList()
        val totalMonths = monthsBetween(start, now)
        val byYear = period == StatsPeriod.ALL && totalMonths > 24
        val cal = Calendar.getInstance()
        val keys = mutableListOf<Long>()
        cal.timeInMillis = start
        cal.set(Calendar.DAY_OF_MONTH, 1); cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        if (byYear) cal.set(Calendar.MONTH, Calendar.JANUARY)
        while (cal.timeInMillis <= now) {
            keys += cal.timeInMillis
            cal.add(if (byYear) Calendar.YEAR else Calendar.MONTH, 1)
        }
        val grouped = periodExpenses.groupBy { bucketKey(it.dateMillis, byYear) }
        return keys.map { key ->
            val list = grouped[key].orEmpty()
            val byGroup = list.groupBy { CategoryGroup.of(it.category) }.mapValues { (_, l) -> l.sumOf { it.totalCost } }
            PeriodBucket(bucketLabel(key, byYear), key, byGroup)
        }
    }

    fun categoryShares(periodExpenses: List<Expense>): List<CategoryShare> {
        val total = periodExpenses.sumOf { it.totalCost }
        if (total <= 0) return emptyList()
        return periodExpenses.groupBy { CategoryGroup.of(it.category) }
            .map { (g, l) -> l.sumOf { it.totalCost }.let { CategoryShare(g, it, it / total) } }
            .filter { it.amount > 0 }
            .sortedBy { it.group.ordinal } // orden fijo: el color sigue a la categoría, no al ranking
    }

    fun fuelPriceSeries(periodExpenses: List<Expense>): List<SeriesPoint> =
        periodExpenses.filter { it.category == "Repostaje" }
            .mapNotNull { e -> unitPrice(e)?.let { SeriesPoint(e.dateMillis, it) } }
            .sortedBy { it.x }

    /**
     * Consumo en L/100 km entre repostajes consecutivos del mismo vehículo con odómetro:
     * litros del repostaje / km desde el anterior. Descarta tramos imposibles (lecturas
     * erróneas o repostajes olvidados).
     */
    fun consumptionSeries(expenses: List<Expense>): List<SeriesPoint> =
        expenses.filter { it.category == "Repostaje" && (it.registeredKm ?: 0) > 0 && (it.liters ?: 0.0) > 0 }
            .groupBy { it.vehicleId }
            .flatMap { (_, list) ->
                list.sortedBy { it.registeredKm }.zipWithNext().mapNotNull { (prev, cur) ->
                    val dist = cur.registeredKm!! - prev.registeredKm!!
                    if (dist !in 20..2500) return@mapNotNull null
                    val l100 = cur.liters!! / dist * 100.0
                    if (l100 in 1.5..40.0) SeriesPoint(cur.dateMillis, l100) else null
                }
            }
            .sortedBy { it.x }

    fun yearComparison(relevant: List<Expense>, now: Long): YearComparison {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val year = cal.get(Calendar.YEAR)
        val currentMonth = cal.get(Calendar.MONTH)
        fun cumulative(y: Int, upTo: Int): List<Double> {
            val monthly = DoubleArray(12)
            relevant.forEach {
                cal.timeInMillis = it.dateMillis
                if (cal.get(Calendar.YEAR) == y) monthly[cal.get(Calendar.MONTH)] += it.totalCost
            }
            var acc = 0.0
            return (0..upTo).map { acc += monthly[it]; acc }
        }
        return YearComparison(year, cumulative(year, currentMonth), cumulative(year - 1, 11))
    }

    fun vehicleTotals(periodExpenses: List<Expense>, vehicles: List<Vehicle>): List<VehicleTotal> =
        periodExpenses.groupBy { it.vehicleId }.mapNotNull { (id, list) ->
            val v = vehicles.firstOrNull { it.id == id } ?: return@mapNotNull null
            val name = v.nickname?.takeIf { it.isNotBlank() } ?: listOfNotNull(v.brand?.takeIf { it.isNotBlank() }, v.model).joinToString(" ")
            val total = list.sumOf { it.totalCost }
            VehicleTotal(id, name, total, kmDriven(list)?.takeIf { it > 0 }?.let { total / it })
        }.sortedByDescending { it.total }

    // ------------------------------------------------------------------ utilidades de fecha

    internal fun monthsBetween(from: Long, to: Long): Int {
        val a = Calendar.getInstance().apply { timeInMillis = from }
        val b = Calendar.getInstance().apply { timeInMillis = to }
        return (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 12 + (b.get(Calendar.MONTH) - a.get(Calendar.MONTH)) + 1
    }

    private fun bucketKey(millis: Long, byYear: Boolean): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (byYear) set(Calendar.MONTH, Calendar.JANUARY)
    }.timeInMillis

    private val monthNames = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    private fun bucketLabel(key: Long, byYear: Boolean): String {
        val c = Calendar.getInstance().apply { timeInMillis = key }
        return if (byYear) c.get(Calendar.YEAR).toString() else monthNames[c.get(Calendar.MONTH)]
    }

    val monthLabels: List<String> get() = monthNames
}
