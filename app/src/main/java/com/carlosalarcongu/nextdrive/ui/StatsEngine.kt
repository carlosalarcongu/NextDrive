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
    val records: Int,
    /** kWh/100 km y precio medio del kWh de las recargas eléctricas. */
    val chargeConsumption: Double? = null,
    val chargePrice: Double? = null
)

/** Lo cargado en un sitio. [price] es lo pagado por kWh de media, contando las recargas gratis. */
data class ChargePlaceTotal(val place: ChargePlace, val sessions: Int, val kWh: Double, val cost: Double) {
    val price: Double get() = cost / kWh
}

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

    /** Precio por litro (o por kWh en una recarga): el guardado o, si falta, total / cantidad. */
    fun unitPrice(e: Expense): Double? {
        val p = e.pricePerLiter?.takeIf { it > 0 } ?: e.liters?.takeIf { it > 0 }?.let { e.totalCost / it }
        return p?.takeIf { it in if (Charging.isCharge(e)) 0.01..3.0 else 0.2..5.0 }
    }

    fun kpis(periodExpenses: List<Expense>, period: StatsPeriod, now: Long): Kpis {
        val total = periodExpenses.sumOf { it.totalCost }
        val months = when (val m = period.months) {
            null -> periodExpenses.minOfOrNull { it.dateMillis }?.let { monthsBetween(it, now) } ?: 1
            else -> m
        }.coerceAtLeast(1)
        val km = kmDriven(periodExpenses)
        val consumption = consumptionSeries(periodExpenses).map { it.y }.takeIf { it.isNotEmpty() }?.average()
        val prices = periodExpenses.filter { it.category == "Repostaje" && !Charging.isCharge(it) }.mapNotNull { unitPrice(it) }
        val charged = periodExpenses.filter { Charging.isCharge(it) && (it.liters ?: 0.0) > 0 }
        return Kpis(
            total = total,
            monthlyAverage = total / months,
            costPerKm = km?.takeIf { it > 0 }?.let { total / it },
            averageConsumption = consumption,
            averageFuelPrice = prices.takeIf { it.isNotEmpty() }?.average(),
            records = periodExpenses.size,
            chargeConsumption = averageChargeConsumption(periodExpenses),
            chargePrice = charged.takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { it.totalCost } / l.sumOf { it.liters!! } }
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
        periodExpenses.filter { it.category == "Repostaje" && !Charging.isCharge(it) }
            .mapNotNull { e -> unitPrice(e)?.let { SeriesPoint(e.dateMillis, it) } }
            .sortedBy { it.x }

    /**
     * Consumo en L/100 km entre repostajes consecutivos del mismo vehículo con odómetro:
     * litros del repostaje / km desde el anterior. Descarta tramos imposibles (lecturas
     * erróneas o repostajes olvidados).
     */
    fun consumptionSeries(expenses: List<Expense>): List<SeriesPoint> =
        expenses.filter { it.category == "Repostaje" && !Charging.isCharge(it) && (it.registeredKm ?: 0) > 0 && (it.liters ?: 0.0) > 0 }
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

    // ------------------------------------------------------------------ recargas eléctricas

    fun chargePriceSeries(periodExpenses: List<Expense>): List<SeriesPoint> =
        periodExpenses.filter(Charging::isCharge).mapNotNull { e -> unitPrice(e)?.let { SeriesPoint(e.dateMillis, it) } }.sortedBy { it.x }

    private class ChargeLeg(val at: Long, val km: Int, val kWh: Double)

    /**
     * Tramos entre recargas con odómetro. A diferencia del depósito, el coche se enchufa a menudo y poco a poco:
     * lo cargado sin apuntar los kilómetros se suma al tramo siguiente en vez de perderse.
     */
    private fun chargeLegs(expenses: List<Expense>): List<ChargeLeg> =
        expenses.filter { Charging.isCharge(it) && (it.liters ?: 0.0) > 0 }.groupBy { it.vehicleId }.flatMap { (_, list) ->
            val legs = mutableListOf<ChargeLeg>()
            var from: Int? = null; var kWh = 0.0
            list.sortedBy { it.dateMillis }.forEach { e ->
                kWh += e.liters!!
                val km = e.registeredKm?.takeIf { it > 0 } ?: return@forEach
                val start = from
                if (start == null) { from = km; kWh = 0.0; return@forEach }
                val dist = km - start
                if (dist in 0 until 20) return@forEach // tramo muy corto: se junta con el siguiente
                if (dist in 20..2500 && kWh / dist * 100 in 3.0..80.0) legs += ChargeLeg(e.dateMillis, dist, kWh)
                from = km; kWh = 0.0
            }
            legs
        }.sortedBy { it.at }

    /** kWh cargados por cada 100 km. Incluye lo que se pierde al cargar, que también se paga. */
    fun chargeConsumptionSeries(expenses: List<Expense>): List<SeriesPoint> = chargeLegs(expenses).map { SeriesPoint(it.at, it.kWh / it.km * 100) }

    /** Media real: todos los kWh entre todos los km (la media de los tramos daría el mismo peso a uno corto). */
    fun averageChargeConsumption(expenses: List<Expense>): Double? =
        chargeLegs(expenses).takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { it.kWh } / l.sumOf { it.km } * 100 }

    /** Cuánto se carga y cuánto cuesta en cada sitio. Las recargas sin sitio apuntado no se reparten. */
    fun chargePlaces(expenses: List<Expense>): List<ChargePlaceTotal> =
        expenses.filter { Charging.isCharge(it) && (it.liters ?: 0.0) > 0 }
            .groupBy { Charging.placeOf(it) }
            .mapNotNull { (p, l) -> p?.let { ChargePlaceTotal(it, l.size, l.sumOf { e -> e.liters!! }, l.sumOf { e -> e.totalCost }) } }
            .sortedBy { it.place.ordinal }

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
