package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import java.text.Normalizer
import java.util.Calendar

/** Un día con lo que se apuntó en él. */
internal class RecentDay(val millis: Long, val items: List<Expense>) { val total = items.sumOf { it.totalCost } }

internal object RecentLogic {
    private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** Lo ya ocurrido, de lo más nuevo a lo más viejo, con los filtros aplicados. La búsqueda no distingue tildes. */
    fun latest(expenses: List<Expense>, vehicles: List<Vehicle>, now: Long, vehicleId: Long? = null, kind: InterventionKind? = null, query: String = ""): List<Expense> {
        val names = vehicles.associate { it.id to plain(holoDisplayName(it)) }
        val words = plain(query).split(' ').filter { it.isNotBlank() }
        return expenses.filter { e ->
            !e.isDeleted && e.dateMillis <= now && e.vehicleId in names && (vehicleId == null || e.vehicleId == vehicleId) && (kind == null || InterventionKind.of(e) == kind) &&
                (words.isEmpty() || plain(listOfNotNull(e.title, InterventionKind.of(e).label, e.workshop, e.comment).joinToString(" ")).plus(" ").plus(names[e.vehicleId]).let { text -> words.all { it in text } })
        }.sortedWith(compareByDescending<Expense> { it.dateMillis }.thenByDescending { it.id })
    }

    private fun dayStart(millis: Long) = Calendar.getInstance().apply { timeInMillis = millis; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    fun byDay(sorted: List<Expense>): List<RecentDay> = sorted.groupBy { dayStart(it.dateMillis) }.map { (d, l) -> RecentDay(d, l) }

    /** «Hoy», «Ayer» o null si hay que poner la fecha. */
    fun dayLabel(millis: Long, now: Long): String? = when (UpcomingEngine.daysBetween(now, millis)) { 0 -> "Hoy"; -1 -> "Ayer"; else -> null }

    /** El mismo gasto, hecho hoy. Los kilómetros, los tickets y el aviso eran de aquel día y no se copian. */
    fun repeat(e: Expense, now: Long): Expense = e.copy(
        id = 0, dateMillis = now, registeredKm = null, attachedDocumentsUris = null, isAttended = false,
        hasReminder = false, reminderType = null, reminderKm = null, reminderDateMillis = null, reminderTimePeriod = null, reminderTimeUnit = null
    )
}

/** Últimos registros de todo el garaje (o de un coche), por días, con búsqueda y filtros. */
@Composable
fun RecentScreen(vehicleId: Long?, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit, onEdit: (Expense) -> Unit) {
    val context = LocalContext.current; val prefs = LocalUserPrefs.current; val haptic = LocalHapticFeedback.current
    val stored by viewModel.expensesState.collectAsState()
    val vehicles by viewModel.allVehicles.collectAsState()
    val now = remember(stored) { System.currentTimeMillis() }
    var vehicle by rememberSaveable { mutableStateOf(vehicleId) }
    var kind by rememberSaveable { mutableStateOf<InterventionKind?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var acting by remember { mutableStateOf<Expense?>(null) }

    val all = remember(stored, vehicles, vehicle) { RecentLogic.latest(stored.orEmpty(), vehicles, now, vehicle) }
    val kinds = remember(all) { all.groupingBy { InterventionKind.of(it) }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val days = remember(all, kind, query) { RecentLogic.byDay(if (kind == null && query.isBlank()) all else RecentLogic.latest(all, vehicles, now, null, kind, query)) }
    val names = remember(vehicles) { vehicles.associate { it.id to holoDisplayName(it) } }

    Box(Modifier.fillMaxSize()) {
        Scaffold(topBar = { NdTopBar("ÚLTIMOS REGISTROS", onBack = onNavigateBack) }) { padding ->
            if (stored == null) { Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { SpeedometerLoader() }; return@Scaffold }
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "filtros") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            query, { query = it.take(60) }, placeholder = { Text("Buscar por nombre, taller, nota o coche") }, singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, tr("Borrar búsqueda")) } }), modifier = Modifier.fillMaxWidth()
                        )
                        if (vehicles.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = vehicle == null, onClick = { vehicle = null; kind = null }, label = { Text("Todos los vehículos") })
                            vehicles.forEach { v -> FilterChip(selected = vehicle == v.id, onClick = { vehicle = v.id; kind = null }, label = { Text(holoDisplayName(v), maxLines = 1) }) }
                        }
                        if (kinds.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            kinds.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = if (kind == k) null else k }, leadingIcon = { Icon(k.icon(), null, Modifier.size(18.dp)) }, label = { Text(k.label) }) }
                        }
                    }
                }
                if (days.isEmpty()) item(key = "vacio") {
                    EmptyState(Icons.Default.History, if (all.isEmpty()) "Aún no hay registros" else "Nada con esos filtros", if (all.isEmpty()) "Lo que apuntes en cualquier coche aparecerá aquí, lo más nuevo primero." else "Prueba con otra palabra o quita algún filtro.")
                }
                days.forEach { day ->
                    item(key = "dia-${day.millis}") {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp).semantics { heading() }) {
                            Text(RecentLogic.dayLabel(day.millis, now) ?: formatDate(day.millis, prefs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(formatMoney(day.total, prefs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(day.items, key = { it.id }) { e ->
                        Box(Modifier.animateItem()) {
                            ExpenseRow(e, false, 0f, { onEdit(e) }, { haptic.performHapticFeedback(HapticFeedbackType.LongPress); acting = e }, vehicleName = names[e.vehicleId].takeIf { vehicle == null && vehicles.size > 1 }, showDate = false)
                        }
                    }
                }
            }
        }
        // Se conserva mientras el panel baja, y si se abre otro antes de que acabe manda el nuevo
        val shown = remember { arrayOfNulls<Expense>(1) }; acting?.let { shown[0] = it }
        QuickPanel(acting != null, shown[0]?.title ?: "", { acting = null }) {
            val e = acting ?: shown[0] ?: return@QuickPanel
            ActionRow("Editar", icon = Icons.Default.Edit) { acting = null; onEdit(e) }
            ActionRow("Repetir hoy", "Crea otro igual con la fecha de hoy, sin tickets ni kilómetros", Icons.Default.ContentCopy, showChevron = false) { acting = null; viewModel.addExpense(RecentLogic.repeat(e, System.currentTimeMillis())); triggerVibration(context, prefs) }
            ActionRow("Enviar a la papelera", icon = Icons.Default.Delete, tint = MaterialTheme.colorScheme.error, showChevron = false) { acting = null; viewModel.softDeleteExpenseById(e.id) }
        }
    }
}
