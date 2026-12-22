package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.ServiceInterval
import com.carlosalarcongu.nextdrive.data.Vehicle
import java.util.Calendar

/** Lo que la vista inteligente puede ofrecer. [label] es el texto corto del acceso rápido. */
enum class SmartKind(val label: String) {
    ADD_VEHICLE("Añadir vehículo"), GO_TO_CAR("Ir al coche"), RELEASE("Ya lo he cogido"), DUE("Pendiente"), REFUEL("Repostar"), REPEAT("Repetir"),
    UPDATE_KM("Kilómetros"), PARK("Aparcar"), ADD("Anotar gasto"), PRICES("Precios"), CALCULATOR("Calculadora"), RECENT("Registros"), STATS("Gráficas")
}

/** Una propuesta: qué hacer, por qué se propone ahora y cuánto urge ([score]). */
data class SmartAction(val kind: SmartKind, val score: Int, val title: String = kind.label, val reason: String? = null, val event: UpcomingEvent? = null, val expense: Expense? = null)

/** [now] son las propuestas con motivo; [shortcuts], los accesos rápidos, lo más esperable primero. */
data class SmartState(val vehicle: Vehicle?, val now: List<SmartAction>, val shortcuts: List<SmartAction>)

/**
 * Decide qué es lo más probable que se quiera hacer en este momento, con lo que la app ya sabe:
 * dónde está el coche, qué vence, la rutina de repostajes, los gastos que se repiten cada semana,
 * hace cuánto no se apuntan kilómetros y qué día es. Todo en el móvil; lógica pura, sin Android.
 */
object SmartEngine {
    private const val DAY = 86_400_000L
    /** A partir de aquí la propuesta se explica en grande; por debajo es un acceso rápido. */
    const val HIGHLIGHT = 50
    private const val MAX_NOW = 3
    private const val MAX_SHORTCUTS = 6

    /** El coche del que se habla: el aparcado, el que tiene algo urgente, el principal o el último usado. */
    fun focus(vehicles: List<Vehicle>, expenses: List<Expense>, events: List<UpcomingEvent>, now: Long): Vehicle? =
        vehicles.filter { it.parkingLat != null }.maxByOrNull { it.parkingTimeMillis ?: 0L }
            ?: events.filter { !it.estimated && it.dateMillis != null && UpcomingEngine.daysBetween(now, it.dateMillis) <= 3 }.minByOrNull { it.dateMillis!! }?.let { e -> vehicles.firstOrNull { it.id == e.vehicleId } }
            ?: vehicles.firstOrNull { it.isFavorite }
            ?: expenses.filter { !it.isDeleted && it.dateMillis <= now }.sortedByDescending { it.dateMillis }.firstNotNullOfOrNull { e -> vehicles.firstOrNull { it.id == e.vehicleId } }
            ?: vehicles.firstOrNull()

    fun state(vehicles: List<Vehicle>, expenses: List<Expense>, intervals: List<ServiceInterval>, now: Long, chosen: Long? = null): SmartState {
        if (vehicles.isEmpty()) return SmartState(null, listOf(SmartAction(SmartKind.ADD_VEHICLE, 100, reason = "Empieza por tu coche o tu moto")), emptyList())
        val events = UpcomingEngine.all(vehicles, expenses, intervals, now)
        val v = vehicles.firstOrNull { it.id == chosen } ?: focus(vehicles, expenses, events, now)!!
        val own = expenses.filter { it.vehicleId == v.id && !it.isDeleted && it.dateMillis <= now }
        val mine = events.filter { it.vehicleId == v.id }
        val cal = Calendar.getInstance().apply { timeInMillis = now }

        val all = buildList {
            addAll(parking(v, now))
            mine.filter { it.kind != InterventionKind.REPOSTAJE }.mapNotNull { due(it, v, now) }.sortedByDescending { it.score }.take(2).let(::addAll)
            val refuel = refuel(v, mine, now); add(refuel)
            habit(own, now)?.let(::add)
            add(odometer(v, own, now))
            add(prices(v, refuel))
            add(SmartAction(SmartKind.ADD, 32))
            val leisure = cal.get(Calendar.DAY_OF_WEEK) in listOf(Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY)
            add(SmartAction(SmartKind.CALCULATOR, if (leisure) 34 else 20))
            add(SmartAction(SmartKind.RECENT, if (own.isEmpty()) 5 else 26))
            add(monthClose(own, cal))
        }.sortedByDescending { it.score }
        val now3 = all.filter { it.score >= HIGHLIGHT }.take(MAX_NOW)
        // El motivo solo se enseña en grande, y lo que ya sale arriba no se repite abajo
        return SmartState(v, now3, (all - now3.toSet()).filter { a -> a.kind != SmartKind.DUE && now3.none { it.kind == a.kind } }.distinctBy { it.kind }.take(MAX_SHORTCUTS))
    }

    private fun parking(v: Vehicle, now: Long): List<SmartAction> {
        if (v.parkingLat == null) return listOf(SmartAction(SmartKind.PARK, 30))
        val until = v.parkingTimeMillis
        val go = when {
            until == null -> SmartAction(SmartKind.GO_TO_CAR, 90, reason = "Tienes guardado dónde lo aparcaste")
            until < now -> SmartAction(SmartKind.GO_TO_CAR, 130, reason = "El tique caducó a las ${formatTime(until)}")
            else -> SmartAction(SmartKind.GO_TO_CAR, if (until - now < 60 * 60_000L) 120 else 90, reason = "El tique vale hasta las ${formatTime(until)}")
        }
        return listOf(go, SmartAction(SmartKind.RELEASE, 45))
    }

    private fun due(e: UpcomingEvent, v: Vehicle, now: Long): SmartAction? {
        val days = e.dateMillis?.let { UpcomingEngine.daysBetween(now, it) }
        val kmLeft = e.km?.let { k -> v.currentKm?.let { k - it } }
        if (kmLeft != null && kmLeft <= 500 && (days == null || days > 14)) return SmartAction(SmartKind.DUE, 82, e.title, if (kmLeft <= 0) "Ya has llegado a los kilómetros" else "Te quedan pocos kilómetros", e)
        // Una estimación muy pasada suele ser algo que se hizo y no se apuntó: no se insiste
        if (days == null || days > 14 || (e.estimated && days < -60)) return null
        val reason = when { days < -1 -> "Tocaba hace ${-days} días"; days == -1 -> "Tocaba ayer"; days == 0 -> "Toca hoy"; days == 1 -> "Toca mañana"; else -> "Faltan $days días" }
        return SmartAction(SmartKind.DUE, (if (e.estimated) 88 else 98) - days.coerceAtLeast(0) * 2, e.title, reason, e)
    }

    private fun refuel(v: Vehicle, mine: List<UpcomingEvent>, now: Long): SmartAction {
        if (Charging.isElectric(v)) return SmartAction(SmartKind.REFUEL, 44, "Recargar")
        val e = mine.firstOrNull { it.kind == InterventionKind.REPOSTAJE && it.estimated } ?: return SmartAction(SmartKind.REFUEL, 44)
        val soon = e.dateMillis!! - now < DAY || (e.km != null && v.currentKm != null && v.currentKm >= e.km - 50)
        return if (soon) SmartAction(SmartKind.REFUEL, 85, "Toca repostar", e.basis) else SmartAction(SmartKind.REFUEL, 44)
    }

    private fun prices(v: Vehicle, refuel: SmartAction) = when {
        refuel.score >= HIGHLIGHT -> SmartAction(SmartKind.PRICES, 60, "Buscar la gasolinera más barata", "Antes de repostar")
        Charging.isElectric(v) -> SmartAction(SmartKind.PRICES, 28, "Puntos de recarga")
        else -> SmartAction(SmartKind.PRICES, 28)
    }

    /** Lo que se apunta el mismo día de la semana una y otra vez y hoy todavía no. */
    fun habit(own: List<Expense>, now: Long): SmartAction? {
        fun weekday(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.DAY_OF_WEEK)
        val recent = own.filter { now - it.dateMillis < 70 * DAY && InterventionKind.of(it) != InterventionKind.REPOSTAJE }
        return recent.filter { weekday(it.dateMillis) == weekday(now) }.groupBy { it.title.trim().lowercase() }.values
            // Tres semanas distintas, la última hace como mucho dos
            .filter { l -> l.map { UpcomingEngine.daysBetween(it.dateMillis, now) }.let { d -> 0 !in d && d.toSet().size >= 3 && d.min() <= 14 } }
            .maxByOrNull { it.size }?.maxByOrNull { it.dateMillis }
            ?.let { SmartAction(SmartKind.REPEAT, 80, "Repetir: ${it.title}", "Lo apuntas todas las semanas este día", expense = it) }
    }

    private fun odometer(v: Vehicle, own: List<Expense>, now: Long): SmartAction {
        if (v.currentKm == null) return SmartAction(SmartKind.UPDATE_KM, 72, "Pon los kilómetros", "Sin ellos no se pueden calcular consumos ni avisos")
        val days = own.filter { (it.registeredKm ?: 0) > 0 }.maxOfOrNull { it.dateMillis }?.let { UpcomingEngine.daysBetween(it, now) }
        return if (days != null && days > 30) SmartAction(SmartKind.UPDATE_KM, 58, "Actualiza los kilómetros", "La última lectura es de hace $days días") else SmartAction(SmartKind.UPDATE_KM, 38)
    }

    /** Los tres primeros días del mes interesa cómo cerró el anterior. */
    private fun monthClose(own: List<Expense>, today: Calendar): SmartAction {
        if (today.get(Calendar.DAY_OF_MONTH) > 3) return SmartAction(SmartKind.STATS, 22)
        val last = (today.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val any = own.any { e -> Calendar.getInstance().apply { timeInMillis = e.dateMillis }.let { it.get(Calendar.MONTH) == last.get(Calendar.MONTH) && it.get(Calendar.YEAR) == last.get(Calendar.YEAR) } }
        return if (any) SmartAction(SmartKind.STATS, 55, "Mira cómo cerró el mes", "Acaba de empezar uno nuevo") else SmartAction(SmartKind.STATS, 22)
    }

    /** Saludo según la hora. */
    fun greeting(now: Long): String = when (Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)) { in 6..12 -> "Buenos días"; in 13..20 -> "Buenas tardes"; else -> "Buenas noches" }
}
