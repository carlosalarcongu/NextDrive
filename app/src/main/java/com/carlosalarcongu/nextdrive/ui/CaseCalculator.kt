package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle

/** Lo que gasta un coche en energía: L o kWh cada 100 km y precio de cada uno. */
data class EnergyUse(val per100: Double, val price: Double) {
    fun cost(km: Double) = km * per100 / 100 * price
}

/** Un año normal del coche, en km, litros y kWh. Es el punto de partida de todos los casos. */
data class CaseBase(
    val kmPerYear: Double,
    /** Un híbrido enchufable puede llevar las dos; un eléctrico, solo [electricity]. */
    val fuel: EnergyUse?, val electricity: EnergyUse?,
    /** Lo pagado en los últimos 12 meses, sin combustible ni electricidad. */
    val others: Map<CategoryGroup, Double> = emptyMap(),
    /** Qué sale de los registros del usuario y qué es orientativo. */
    val realKm: Boolean = false, val realEnergy: Boolean = false,
    /** Meses con registros, hasta 12: con menos, los demás gastos se quedan cortos. */
    val months: Int = 12
)

/** Los cambios que se prueban. Lo que se deja a null (o a su valor inicial) se queda como en [CaseBase]. */
data class CaseInput(
    val kmPerYear: Double? = null,
    /** Km de cada viaje (con la vuelta), veces al año y otros gastos de cada uno. */
    val tripKm: Double = 0.0, val trips: Int = 1, val tripExtras: Double = 0.0,
    val fuelPrice: Double? = null, val electricityPrice: Double? = null,
    /** 0,9 = gastar un 10 % menos. */
    val consumption: Double = 1.0,
    val breakdownCost: Double = 0.0, val breakdowns: BreakdownRate = BreakdownRate.Once,
    /** Lo que suben el mantenimiento, el seguro y los impuestos: 1,1 = un 10 % más. */
    val upkeep: Double = 1.0,
    /** El mismo uso con un coche eléctrico. */
    val swapToElectric: EnergyUse? = null
)

/** Cada cuánto se avería. */
sealed interface BreakdownRate {
    data object Once : BreakdownRate
    data class Months(val every: Double) : BreakdownRate
    data class Km(val every: Double) : BreakdownRate
}

data class CaseResult(val byGroup: Map<CategoryGroup, Double>, val km: Double) {
    val total: Double get() = byGroup.values.sum()
    val costPerKm: Double? get() = if (km > 0) total / km else null
    fun of(g: CategoryGroup) = byGroup[g] ?: 0.0
}

/** «¿Y si…?»: cuánto costaría el año con uno o varios cambios a la vez. Pura, sin Android. */
object CaseCalculator {
    const val REFERENCE_KM = 12_000.0
    private const val DAY = 86_400_000L

    fun base(v: Vehicle, expenses: List<Expense>, now: Long): CaseBase {
        val mine = expenses.filter { it.vehicleId == v.id && !it.isDeleted && it.dateMillis <= now }
        val electricCar = Charging.isElectric(v)
        val fuel = if (electricCar) null else TripCalculator.defaults(v, expenses, false, now)
        // En un enchufable, la electricidad solo cuenta si hay recargas apuntadas de las que sacar el consumo
        val power = if (electricCar || Charging.isPlugIn(v)) TripCalculator.defaults(v, expenses, true, now).takeIf { electricCar || it.realPer100 } else null
        val perDay = UpcomingEngine.kmPerDay(v, mine, now)
        val others = mine.filter { it.dateMillis > now - 365 * DAY && it.category != "Repostaje" }
            .groupBy { CategoryGroup.of(it.category) }.mapValues { (_, l) -> l.sumOf { it.totalCost } }
        val days = mine.minOfOrNull { it.dateMillis }?.let { (now - it) / DAY } ?: 0
        return CaseBase(
            kmPerYear = perDay?.let { it * 365 } ?: REFERENCE_KM,
            fuel = fuel?.let { EnergyUse(it.per100, it.price) }, electricity = power?.let { EnergyUse(it.per100, it.price) }, others = others,
            realKm = perDay != null, realEnergy = listOfNotNull(fuel, power).all { it.realPer100 && it.realPrice }, months = (days / 30).toInt().coerceIn(0, 12)
        )
    }

    /** Averías al año, en media, para lo que se conduce. */
    fun breakdownsPerYear(rate: BreakdownRate, km: Double): Double = when (rate) {
        BreakdownRate.Once -> 1.0
        is BreakdownRate.Months -> if (rate.every > 0) 12 / rate.every else 0.0
        is BreakdownRate.Km -> if (rate.every > 0) km / rate.every else 0.0
    }

    fun solve(b: CaseBase, i: CaseInput = CaseInput()): CaseResult {
        val trips = i.trips.coerceAtLeast(0)
        val km = (i.kmPerYear ?: b.kmPerYear).coerceAtLeast(0.0) + i.tripKm.coerceAtLeast(0.0) * trips
        fun changed(e: EnergyUse?, price: Double?) = e?.let { EnergyUse(it.per100 * i.consumption, price ?: it.price).cost(km) } ?: 0.0
        val energy = i.swapToElectric?.cost(km) ?: (changed(b.fuel, i.fuelPrice) + changed(b.electricity, i.electricityPrice))
        val all = CategoryGroup.entries.associateWith { g ->
            val usual = b.others[g] ?: 0.0
            when (g) {
                CategoryGroup.REPOSTAJE -> energy
                CategoryGroup.AVERIA -> usual + i.breakdownCost.coerceAtLeast(0.0) * breakdownsPerYear(i.breakdowns, km)
                CategoryGroup.MANTENIMIENTO, CategoryGroup.TRAMITES -> usual * i.upkeep
                CategoryGroup.OTROS -> usual + i.tripExtras.coerceAtLeast(0.0) * trips
            }
        }
        return CaseResult(all.filterValues { it != 0.0 }, km)
    }

    /** Lo que cambia el año con [i] respecto a uno normal. */
    fun impact(b: CaseBase, i: CaseInput): Double = solve(b, i).total - solve(b).total
}
