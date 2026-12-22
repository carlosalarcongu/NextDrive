package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle

/** Cuánto se ha gastado del tramo habitual entre dos repostajes. [fraction] 1 = hay que parar ya. */
data class PitWindow(val fraction: Float, val kmLeft: Int?, val daysLeft: Int?)

/** Ritmo de una vuelta con los colores de los cronos: récord (morado), mejora (verde) o peor (amarillo). */
enum class Pace { BEST, BETTER, WORSE }

/** Una «vuelta» es el tramo entre dos repostajes; su tiempo es el consumo. */
data class Lap(val number: Int, val value: Double, val pace: Pace, val gap: Double)

data class Standing(val vehicle: Vehicle, val costPerKm: Double?, val gap: Double?)

/** Mensaje del ingeniero de pista. */
data class RadioCall(val text: String, val urgent: Boolean = false)

/** Lee los datos de siempre como los leería un muro de boxes. Lógica pura, sin Android. */
object RacingEngine {
    private const val DAY = 86_400_000.0

    fun pit(v: Vehicle, events: List<UpcomingEvent>, now: Long): PitWindow? {
        val e = events.firstOrNull { it.vehicleId == v.id && it.estimated && it.kind == InterventionKind.REPOSTAJE } ?: return null
        val from = e.source.dateMillis; val to = e.dateMillis ?: return null
        val days = UpcomingEngine.daysBetween(now, to).coerceAtLeast(0)
        val byDays = if (to <= now) 1f else ((now - from) / DAY / ((to - from) / DAY)).toFloat()
        val start = e.source.registeredKm; val km = v.currentKm
        // Los kilómetros mandan si se han actualizado desde el último repostaje; si no, el calendario
        if (start != null && km != null && e.km != null && e.km > start && km > start) return PitWindow(((km - start) / (e.km - start).toFloat()).coerceIn(0f, 1f), (e.km - km).coerceAtLeast(0), days)
        return PitWindow(byDays.coerceIn(0f, 1f), null, days)
    }

    fun laps(own: List<Expense>, electric: Boolean): List<Lap> {
        val series = (if (electric) StatsEngine.chargeConsumptionSeries(own) else StatsEngine.consumptionSeries(own)).map { it.y }
        val best = series.minOrNull() ?: return emptyList()
        val bestAt = series.indexOf(best)
        return series.mapIndexed { i, y -> Lap(i + 1, y, if (i == bestAt) Pace.BEST else if (i > 0 && y < series[i - 1]) Pace.BETTER else Pace.WORSE, y - best) }
    }

    /** Clasificación por coste de cada kilómetro; sin datos se sale desde el final de la parrilla. */
    fun standings(vehicles: List<Vehicle>, expenses: List<Expense>, now: Long): List<Standing> {
        val cost = StatsEngine.vehicleTotals(StatsEngine.relevantExpenses(expenses, vehicles, now), vehicles).associate { it.vehicleId to it.costPerKm }
        val leader = cost.values.filterNotNull().minOrNull()
        return vehicles.map { v -> Standing(v, cost[v.id], cost[v.id]?.let { it - leader!! }) }.sortedWith(compareBy(nullsLast()) { it.costPerKm })
    }

    fun radio(v: Vehicle, pit: PitWindow?, laps: List<Lap>, events: List<UpcomingEvent>, now: Long, consumption: (Double) -> String): RadioCall {
        val next = events.filter { it.vehicleId == v.id && it.kind != InterventionKind.REPOSTAJE && it.dateMillis != null }
            .map { it to UpcomingEngine.daysBetween(now, it.dateMillis!!) }.filter { (e, d) -> !(e.estimated && d < -60) }.minByOrNull { it.second }
        val last = laps.lastOrNull()
        return when {
            next != null && next.second <= 0 -> RadioCall("Box, box: ${next.first.title}, sin más vueltas", true)
            pit != null && pit.fraction >= 0.9f -> RadioCall("Box, box: toca repostar", true)
            next != null && next.second <= 14 -> RadioCall("Prepara la parada: ${next.first.title} en ${next.second} días")
            last != null && laps.size >= 2 && last.pace == Pace.BEST -> RadioCall("¡Vuelta rápida! Tu mejor consumo: ${consumption(last.value)}")
            last != null && last.gap > 0 -> RadioCall("Pierdes ${consumption(last.gap)} respecto a tu mejor vuelta. Suave con el gas")
            else -> RadioCall("Ritmo limpio. Seguimos en pista")
        }
    }
}
