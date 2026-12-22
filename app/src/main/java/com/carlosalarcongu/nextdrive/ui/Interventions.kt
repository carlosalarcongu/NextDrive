package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.ServiceDef
import com.carlosalarcongu.nextdrive.data.predefinedServices
import com.google.gson.Gson
import java.util.Calendar

/**
 * Tipos de intervención. Cada uno se guarda con la categoría de gasto que usan las estadísticas
 * (Repostaje, Mantenimiento, Avería, Trámites, Otros) y su clave en [Expense.iconName].
 */
enum class InterventionKind(
    val key: String,
    val label: String,
    val category: String,
    val hint: String,
    /** Elementos que se pueden marcar (servicios, sistemas, comprobaciones…). */
    val items: List<String> = emptyList(),
    val multiItems: Boolean = true,
    val costRequired: Boolean = true,
    val kmRequired: Boolean = true,
    /** Aviso por defecto: km y meses (0 = sin aviso). */
    val remindKm: Int = 0,
    val remindMonths: Int = 0,
    val placeLabel: String? = null
) {
    REPOSTAJE("Gasolinera", "Repostaje", "Repostaje", "Combustible o recarga"),
    REVISION(
        "Revisión", "Revisión", "Mantenimiento", "Aceite, filtros, mantenimiento periódico",
        items = listOf(
            "Mantenimiento periódico", "Aceite con filtro", "Filtro de aire del motor", "Filtro de aire de cabina",
            "Filtro de combustible", "Bujías", "Líquido de frenos", "Anticongelante", "Pastillas de freno",
            "Discos y pastillas", "Ruedas", "Correa de distribución", "Correa de accesorios", "Limpiaparabrisas",
            "Líquidos generales", "Batería", "Alineación y equilibrado", "Otro servicio"
        ),
        placeLabel = "Taller"
    ),
    REPARACION(
        "Reparación", "Reparación", "Mantenimiento", "Arreglos en taller, chapa, piezas",
        items = listOf(
            "Motor", "Caja de cambios", "Embrague", "Suspensión", "Frenos", "Dirección", "Eléctrico",
            "Climatización", "Escape", "Reparación corporal", "Lunas", "Reparación neumáticos", "Otro"
        ),
        placeLabel = "Taller"
    ),
    AVERIA(
        "Avería", "Avería", "Avería", "Fallo inesperado, grúa, asistencia",
        items = listOf(
            "Motor", "Batería / arranque", "Eléctrico", "Pinchazo", "Frenos", "Transmisión",
            "Refrigeración / temperatura", "Testigo en el cuadro", "Accidente", "Otro"
        ),
        multiItems = false, placeLabel = "Taller o asistencia"
    ),
    ITV(
        "ITV", "ITV", "Trámites", "Inspección técnica: resultado y próxima",
        multiItems = false, placeLabel = "Estación ITV"
    ),
    CONTROL(
        "Control", "Control", "Mantenimiento", "Revisión rápida que haces tú: presión, niveles, luces",
        items = listOf(
            "Presión de neumáticos", "Desgaste de neumáticos", "Nivel de aceite", "Refrigerante",
            "Líquido de frenos", "Limpiaparabrisas", "Luces", "Batería", "Escobillas", "AdBlue"
        ),
        costRequired = false, remindMonths = 1
    ),
    SEGURO("Seguro", "Seguro", "Trámites", "Póliza y renovación", kmRequired = false, remindMonths = 12, placeLabel = "Compañía"),
    IMPUESTO("Impuesto", "Impuesto de circulación", "Trámites", "IVTM del ayuntamiento", kmRequired = false, remindMonths = 12, placeLabel = "Ayuntamiento"),
    MULTA("Multa", "Multa", "Trámites", "Sanción y plazo de pago", kmRequired = false, placeLabel = "Organismo"),
    PEAJE("Peaje", "Peaje", "Otros", "Autopistas", kmRequired = false, placeLabel = "Autopista"),
    PARKING("Parking", "Aparcamiento", "Otros", "Parking, zona azul, garaje", kmRequired = false, placeLabel = "Lugar"),
    LAVADO("Lavado", "Lavado", "Otros", "Lavado y limpieza", kmRequired = false, placeLabel = "Lugar"),
    OTRO("Otro", "Otro gasto", "Otros", "Accesorios y cualquier otro gasto", kmRequired = false);

    companion object {
        /** Tipos en el orden en que se ofrecen al añadir. */
        val selectable = entries.toList()

        fun byKey(key: String?): InterventionKind? = entries.firstOrNull { it.key == key }

        /** Tipo de un gasto guardado, incluidos los creados con versiones anteriores de la app. */
        fun of(e: Expense): InterventionKind = byKey(e.iconName) ?: when (e.category) {
            "Repostaje" -> REPOSTAJE
            "Avería" -> AVERIA
            "Trámites" -> when {
                e.title.contains("ITV", ignoreCase = true) -> ITV
                e.title.contains("seguro", ignoreCase = true) -> SEGURO
                e.title.contains("impuesto", ignoreCase = true) || e.title.contains("IVTM", ignoreCase = true) -> IMPUESTO
                e.title.contains("multa", ignoreCase = true) -> MULTA
                else -> OTRO
            }
            "Mantenimiento" -> if (e.iconName == "Reparación") REPARACION else REVISION
            else -> OTRO
        }
    }
}

/** Resultado de la ITV. */
enum class ItvResult(val label: String) { FAVORABLE("Favorable"), DESFAVORABLE("Desfavorable"), NEGATIVA("Negativa") }

/** Datos propios de cada tipo, guardados como JSON en [Expense.details]. */
data class InterventionDetails(
    val items: List<String> = emptyList(),
    val itvResult: String? = null,
    val towTruck: Boolean = false,
    val resolved: Boolean = true,
    val underWarranty: Boolean = false,
    val reference: String? = null,
    /** Solo en recargas eléctricas: ver [Charging]. */
    val energy: String? = null,
    val place: String? = null
) {
    fun toJson(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()
        fun parse(json: String?): InterventionDetails =
            json?.let { runCatching { gson.fromJson(it, InterventionDetails::class.java) }.getOrNull() }
                ?.let { it.copy(items = it.items ?: emptyList()) } // Gson puede dejar null en campos no nulos
                ?: InterventionDetails()
    }
}

object Interventions {

    /** Título por defecto a partir del tipo y lo marcado. */
    fun defaultTitle(kind: InterventionKind, d: InterventionDetails): String = when (kind) {
        InterventionKind.ITV -> "ITV" + (d.itvResult?.let { r -> ItvResult.entries.firstOrNull { it.name == r }?.let { " · ${it.label}" } } ?: "")
        InterventionKind.CONTROL -> "Control" + if (d.items.isNotEmpty()) ": " + d.items.joinToString(", ") { it.lowercase() } else ""
        else -> when (d.items.size) {
            0 -> kind.label
            1 -> if (kind == InterventionKind.REVISION) d.items[0] else "${kind.label}: ${d.items[0].lowercase()}"
            else -> "${kind.label}: " + d.items.take(3).joinToString(", ") { it.lowercase() } + if (d.items.size > 3) "…" else ""
        }
    }

    /**
     * Fecha de la siguiente ITV de un turismo en España: la primera a los 4 años de la matriculación,
     * cada 2 años hasta los 10 y cada año después. Si es desfavorable, hay 2 meses para volver.
     */
    fun nextItvMillis(inspectionMillis: Long, vehicleYear: Int?, result: ItvResult, vehicleType: String = "Turismo"): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = inspectionMillis }
        if (result != ItvResult.FAVORABLE) { cal.add(Calendar.MONTH, 2); return cal.timeInMillis }
        val age = vehicleYear?.let { cal.get(Calendar.YEAR) - it } ?: 10
        val years = when (vehicleType) {
            "Moto", "Motocicleta" -> if (age < 10) 2 else 1
            "Furgoneta", "Camión" -> if (age < 10) 1 else 1
            else -> if (age < 10) 2 else 1
        }
        cal.add(Calendar.YEAR, years)
        return cal.timeInMillis
    }

    /**
     * Aviso por defecto: el más exigente de los elementos marcados según los intervalos del vehículo
     * (personalizados o predefinidos); si no hay, el del tipo.
     */
    fun defaultReminder(kind: InterventionKind, items: List<String>, custom: Map<String, ServiceDef> = emptyMap()): Pair<Int, Int> {
        val defs = items.mapNotNull { name -> custom[name] ?: predefinedServices.firstOrNull { it.name == name } }
        val km = defs.map { it.defaultKm }.filter { it > 0 }.minOrNull() ?: kind.remindKm
        val months = defs.map { it.defaultMonths }.filter { it > 0 }.minOrNull() ?: kind.remindMonths
        return km to months
    }

    /** Coste total: el importe escrito o, si se desglosa, mano de obra + piezas. */
    fun totalCost(typed: Double?, labor: Double?, parts: Double?): Double? =
        if (labor != null || parts != null) (labor ?: 0.0) + (parts ?: 0.0) else typed

    /** Validación del formulario; devuelve el mensaje de error o null si se puede guardar. */
    fun validate(kind: InterventionKind, title: String, cost: Double?, km: Int?, itvResult: String?): String? = when {
        title.isBlank() -> "Pon un nombre al registro"
        kind == InterventionKind.ITV && itvResult == null -> "Indica el resultado de la ITV"
        kind.costRequired && cost == null -> "Indica el importe"
        cost != null && cost < 0 -> "El importe no puede ser negativo"
        kind.kmRequired && km == null -> "Indica los kilómetros"
        else -> null
    }
}
