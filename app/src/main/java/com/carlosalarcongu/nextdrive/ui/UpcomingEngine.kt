package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.ServiceDef
import com.carlosalarcongu.nextdrive.data.ServiceInterval
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.data.predefinedServices
import java.util.Calendar

/**
 * Algo que toca próximamente: un recordatorio fijado por el usuario o una estimación
 * ([estimated]) calculada a partir de su historial. Siempre parte de un registro ([source]).
 */
data class UpcomingEvent(
    val source: Expense,
    val title: String,
    val kind: InterventionKind,
    val dateMillis: Long?,
    val km: Int?,
    val estimated: Boolean,
    /** Por qué se espera en esa fecha (solo estimaciones). */
    val basis: String? = null
) {
    val vehicleId: Long get() = source.vehicleId
    val key: String get() = (if (estimated) "e" else "r") + source.id
}

/** Predicción de cuándo se repetirán repostajes, mantenimientos y trámites. Lógica pura, sin Android. */
object UpcomingEngine {
    private const val DAY = 86_400_000L

    fun reminders(expenses: List<Expense>): List<UpcomingEvent> = expenses
        .filter { it.hasReminder && !it.isDeleted && !it.isAttended }
        .map { UpcomingEvent(it, it.title, InterventionKind.of(it), it.reminderDateMillis, it.reminderKm, estimated = false) }

    /** Recordatorios y estimaciones juntos, del más próximo al más lejano (sin fecha, al final). */
    fun all(vehicles: List<Vehicle>, expenses: List<Expense>, intervals: List<ServiceInterval>, now: Long): List<UpcomingEvent> {
        val ids = vehicles.filter { !it.isDeleted }.map { it.id }.toSet()
        return (reminders(expenses).filter { it.vehicleId in ids } + estimates(vehicles, expenses, intervals, now))
            .sortedBy { it.dateMillis ?: Long.MAX_VALUE }
    }

    /** Kilómetros diarios según las lecturas del odómetro; null si no hay dos semanas de datos. */
    fun kmPerDay(vehicle: Vehicle, expenses: List<Expense>, now: Long): Double? {
        val points = expenses.filter { (it.registeredKm ?: 0) > 0 && it.dateMillis <= now }.map { it.dateMillis to it.registeredKm!! }.sortedBy { it.first }.toMutableList()
        val current = vehicle.currentKm ?: 0
        if (points.isNotEmpty() && current > points.last().second) points += now to current
        if (points.size < 2) return null
        val days = (points.last().first - points.first().first) / DAY.toDouble()
        val km = points.last().second - points.first().second
        return if (days >= 14 && km > 0) (km / days).coerceAtMost(1000.0) else null
    }

    fun estimates(vehicles: List<Vehicle>, expenses: List<Expense>, intervals: List<ServiceInterval>, now: Long): List<UpcomingEvent> =
        vehicles.filter { !it.isDeleted }.flatMap { v ->
            val own = expenses.filter { it.vehicleId == v.id && !it.isDeleted && it.dateMillis <= now }
            val defs = predefinedServices.associateBy { it.name } +
                intervals.filter { it.vehicleId == v.id }.associate { it.serviceName to ServiceDef(it.serviceName, it.defaultKm, it.defaultMonths) }
            listOfNotNull(nextRefuel(own, now)) + nextServices(v, own, defs, kmPerDay(v, own, now))
        }

    /** Próximo repostaje: último + separación habitual (mediana). Si se dejó de repostar, no se inventa nada. Las recargas no se predicen: enchufar el coche es rutina. */
    private fun nextRefuel(own: List<Expense>, now: Long): UpcomingEvent? {
        val refuels = own.filter { InterventionKind.of(it) == InterventionKind.REPOSTAJE && !Charging.isCharge(it) }.sortedBy { it.dateMillis }
        if (refuels.size < 2 || refuels.any { it.isActive() }) return null
        val gap = median(refuels.zipWithNext { a, b -> (b.dateMillis - a.dateMillis) / DAY.toDouble() }.filter { it >= 0.5 }) ?: return null
        val last = refuels.last()
        if (now - last.dateMillis > maxOf(60.0, gap * 4) * DAY) return null
        val kmGap = median(refuels.filter { it.registeredKm != null }.zipWithNext { a, b -> (b.registeredKm!! - a.registeredKm!!).toDouble() }.filter { it > 0 })
        return UpcomingEvent(
            last, "Repostaje", InterventionKind.REPOSTAJE,
            // Si ya se ha pasado la fecha habitual, toca en cualquier momento: hoy
            dateMillis = maxOf(last.dateMillis + (gap * DAY).toLong(), now),
            km = if (kmGap != null && last.registeredKm != null) last.registeredKm + kmGap.toInt() else null,
            estimated = true, basis = "Sueles repostar cada ${Math.round(gap).coerceAtLeast(1)} días"
        )
    }

    private class Due(val name: String, val source: Expense, val date: Long, val km: Int?, val basis: String)

    private fun nextServices(v: Vehicle, own: List<Expense>, defs: Map<String, ServiceDef>, kmPerDay: Double?): List<UpcomingEvent> {
        val byKey = LinkedHashMap<String, MutableList<Expense>>()
        own.sortedByDescending { it.dateMillis }.forEach { e -> keysOf(e, defs).forEach { byKey.getOrPut(it) { mutableListOf() } += e } }

        val due = byKey.mapNotNull { (key, history) ->
            // Con un recordatorio ya fijado para esto, la estimación sobra
            if (history.any { it.isActive() }) return@mapNotNull null
            dueFor(key, history, v, defs[key], kmPerDay)
        }
        // Una revisión con varios elementos es un solo aviso: el del que antes toque
        return due.groupBy { it.source.id }.map { (_, same) ->
            val first = same.minBy { it.date }
            UpcomingEvent(
                first.source, if (same.size == 1) first.name else first.source.title, InterventionKind.of(first.source),
                first.date, same.mapNotNull { it.km }.minOrNull(), estimated = true, basis = first.basis
            )
        }
    }

    /** Qué se repite de este registro. Averías, reparaciones, multas, peajes y parking no son predecibles. */
    private fun keysOf(e: Expense, defs: Map<String, ServiceDef>): List<String> = when (val kind = InterventionKind.of(e)) {
        InterventionKind.REVISION -> {
            val items = InterventionDetails.parse(e.details).items.filter { it in defs }
            items.ifEmpty { listOf(defs.keys.firstOrNull { it.equals(e.title.trim(), ignoreCase = true) } ?: e.title.trim()) }
        }
        InterventionKind.ITV, InterventionKind.SEGURO, InterventionKind.IMPUESTO, InterventionKind.CONTROL, InterventionKind.LAVADO -> listOf(kind.label)
        InterventionKind.OTRO -> listOf(e.title.trim())
        else -> emptyList()
    }

    private fun dueFor(key: String, history: List<Expense>, v: Vehicle, def: ServiceDef?, kmPerDay: Double?): Due? {
        val last = history.first()
        val kind = InterventionKind.of(last)
        // "Marcado atendido" significa que se hizo cuando tocaba: se cuenta desde entonces
        val attended = last.isAttended && last.hasReminder
        val from = if (attended) maxOf(last.dateMillis, last.reminderDateMillis ?: 0L) else last.dateMillis
        val fromKm = if (attended) last.reminderKm ?: last.registeredKm else last.registeredKm

        when (kind) {
            InterventionKind.ITV -> {
                val result = InterventionDetails.parse(last.details).itvResult?.let { r -> ItvResult.entries.firstOrNull { it.name == r } } ?: ItvResult.FAVORABLE
                return Due(key, last, Interventions.nextItvMillis(from, v.registrationYear, if (attended) ItvResult.FAVORABLE else result, v.type), null, "Según la última inspección")
            }
            InterventionKind.SEGURO, InterventionKind.IMPUESTO -> return Due(key, last, plusMonths(from, 12), null, "Se renueva cada año")
            InterventionKind.CONTROL -> return Due(key, last, plusMonths(from, kind.remindMonths), null, "Conviene repasarlo cada mes")
            else -> Unit
        }
        if (kind == InterventionKind.REVISION && def != null && (def.defaultMonths > 0 || def.defaultKm > 0)) {
            val byTime = if (def.defaultMonths > 0) plusMonths(from, def.defaultMonths) else null
            val byKm = if (def.defaultKm > 0 && kmPerDay != null) from + (def.defaultKm / kmPerDay * DAY).toLong() else null
            val date = listOfNotNull(byTime, byKm).minOrNull() ?: return null
            val basis = when {
                byKm != null && byKm == date -> "Por tu ritmo de ${Math.round(kmPerDay!!).coerceAtLeast(1)} km al día"
                else -> "Se recomienda cada ${def.defaultMonths} meses"
            }
            return Due(key, last, date, if (def.defaultKm > 0 && fromKm != null) fromKm + def.defaultKm else null, basis)
        }
        // Sin intervalo conocido: solo si ya se ha repetido, con su separación habitual
        val gap = median(history.map { it.dateMillis }.sorted().zipWithNext { a, b -> (b - a) / DAY.toDouble() }.filter { it >= 1 }) ?: return null
        return Due(key, last, from + (gap * DAY).toLong(), null, "Lo repites cada ${Math.round(gap)} días")
    }

    private fun Expense.isActive() = hasReminder && !isAttended && !isDeleted

    private fun plusMonths(from: Long, months: Int): Long = Calendar.getInstance().apply { timeInMillis = from; add(Calendar.MONTH, months) }.timeInMillis

    private fun median(values: List<Double>): Double? = values.sorted().let { s ->
        when { s.isEmpty() -> null; s.size % 2 == 1 -> s[s.size / 2]; else -> (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }
    }

    /** Días naturales entre dos instantes (negativo si [to] ya pasó). */
    fun daysBetween(from: Long, to: Long): Int {
        fun midnight(t: Long) = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        return Math.round((midnight(to) - midnight(from)) / DAY.toDouble()).toInt()
    }
}
