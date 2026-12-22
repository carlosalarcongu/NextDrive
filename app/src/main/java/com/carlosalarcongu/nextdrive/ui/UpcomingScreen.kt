package com.carlosalarcongu.nextdrive.ui

import android.Manifest
import android.app.DatePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/** Las estimaciones se pintan a media opacidad hasta que se fijan como recordatorio. */
internal const val ESTIMATE_ALPHA = 0.5f

/**
 * Próximos eventos, en tarjetas o en calendario: los recordatorios fijados y, translúcidas, las
 * estimaciones de cuándo se repetirá cada cosa. Al tocar una se ajusta y se fija.
 */
@Composable
fun UpcomingScreen(viewModel: NextDriveViewModel, onEdit: (Long, Long, String) -> Unit, onNavigateToSettings: () -> Unit) {
    val context = LocalContext.current
    val stored by viewModel.expensesState.collectAsState()
    val expenses = stored.orEmpty()
    val vehicles by viewModel.allVehicles.collectAsState()
    val intervals by viewModel.allServiceIntervals.collectAsState()
    val now = remember(expenses) { System.currentTimeMillis() }
    val events = remember(expenses, vehicles, intervals) { UpcomingEngine.all(vehicles, expenses, intervals, now) }
    val names = remember(vehicles) { vehicles.associateBy { it.id } }

    var view by rememberSaveable { mutableStateOf("TARJETAS") }
    var monthOffset by rememberSaveable { mutableIntStateOf(0) }
    var selectedDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<UpcomingEvent?>(null) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val month = remember(monthOffset, now) { Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, monthOffset) } }
    val byDay = remember(events, month) {
        events.filter { it.dateMillis != null }.groupBy { Calendar.getInstance().apply { timeInMillis = it.dateMillis!! } .let { c -> if (c.get(Calendar.YEAR) == month.get(Calendar.YEAR) && c.get(Calendar.MONTH) == month.get(Calendar.MONTH)) c.get(Calendar.DAY_OF_MONTH) else 0 } } - 0
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + LocalBottomSpace.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "selector") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ViewSwitch(
                    listOf(Triple("TARJETAS", "Tarjetas", Icons.Default.ViewAgenda), Triple("CALENDARIO", "Calendario", Icons.Default.CalendarMonth)),
                    view, Modifier.weight(1f)
                ) { view = it }
                Spacer(Modifier.width(10.dp))
                SettingsAction(onNavigateToSettings)
            }
        }
        if (view == "CALENDARIO") {
            item(key = "mes") {
                MonthCalendar(month, byDay, now, selectedDay, onMonth = { monthOffset += it; selectedDay = null }) { selectedDay = if (selectedDay == it) null else it }
            }
            val shown = selectedDay?.let { byDay[it].orEmpty() }
                // En el mes actual también se recuerda lo vencido y lo que solo tiene kilómetros
                ?: ((if (monthOffset == 0) events.filter { e -> e.dateMillis == null || (e.dateMillis < month.timeInMillis && byDay.values.none { e in it }) } else emptyList()) + byDay.toSortedMap().values.flatten())
            if (shown.isEmpty()) item(key = "vacio") { EmptyUpcoming(if (selectedDay != null) "Nada previsto para este día." else "Nada previsto para este mes.") }
            else items(shown, key = { it.key }) { e -> EventRow(e, names[e.vehicleId], now) { editing = e } }
        } else {
            if (stored == null) item(key = "cargando") { Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { SpeedometerLoader() } }
            else if (events.isEmpty()) item(key = "vacio") { EmptyUpcoming("Nada a la vista. Registra repostajes y mantenimientos y aquí verás cuándo se repetirán.") }
            else items(events, key = { it.key }) { e ->
                EventCard(
                    e, names[e.vehicleId], now, onOpen = { editing = e },
                    onEdit = { if (e.kind == InterventionKind.REPOSTAJE) editing = e else onEdit(e.vehicleId, e.source.id, e.source.category) },
                    onAttend = { viewModel.markExpenseAsAttended(e.source) }
                )
            }
        }
    }

    editing?.let { e ->
        ReminderDialog(
            e, names[e.vehicleId], now, onDismiss = { editing = null },
            onRemove = if (e.estimated) null else ({ viewModel.clearReminder(e.source); editing = null })
        ) { date, km ->
            viewModel.setReminder(e.source, date, km)
            if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission(context)) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            editing = null
        }
    }
}

@Composable
private fun EmptyUpcoming(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp))
}

private fun daysText(days: Int, estimated: Boolean): String = when {
    days < 0 && estimated -> "YA TOCARÍA"
    days < 0 -> if (days == -1) "VENCIDO AYER" else "VENCIDO HACE ${-days} DÍAS"
    days == 0 -> "HOY"
    days == 1 -> "MAÑANA"
    else -> "FALTAN $days DÍAS"
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.2f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(text, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun InterventionKind.color(): Color = LocalCategoryColors.current.forCategory(category)

@Composable
private fun EventIcon(e: UpcomingEvent, size: Int) {
    val color = e.kind.color()
    Box(Modifier.size(size.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
        Icon(e.kind.icon(), contentDescription = null, tint = color, modifier = Modifier.size((size * 0.55f).dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventCard(e: UpcomingEvent, vehicle: Vehicle?, now: Long, onOpen: () -> Unit, onEdit: () -> Unit, onAttend: () -> Unit) {
    val prefs = LocalUserPrefs.current
    val status = LocalStatusColors.current
    Card(
        onClick = onOpen, modifier = Modifier.fillMaxWidth().alpha(if (e.estimated) ESTIMATE_ALPHA else 1f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EventIcon(e, 40)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(vehicle?.let { holoDisplayName(it) } ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (e.estimated) StatusChip("ESTIMACIÓN", MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                e.dateMillis?.let {
                    val days = UpcomingEngine.daysBetween(now, it)
                    StatusChip(daysText(days, e.estimated), if (days < 0) status.bad else if (days <= 15) status.warn else status.ok)
                }
                e.km?.let { km ->
                    val left = km - (vehicle?.currentKm ?: 0)
                    StatusChip(if (left < 0) "TE HAS PASADO POR ${formatDistance(-left, prefs).uppercase()}" else "FALTAN ${formatDistance(left, prefs).uppercase()}", if (left < 0) status.bad else if (left <= 1000) status.warn else status.ok)
                }
            }
            val whenText = listOfNotNull(e.dateMillis?.let { formatDate(it, prefs) }, e.km?.let { formatDistance(it, prefs) }).joinToString(" · ")
            Text(whenText, style = MaterialTheme.typography.bodyMedium)
            if (e.estimated) {
                e.basis?.let { Text(basisText(it, prefs), style = MaterialTheme.typography.bodySmall) }
                Text("Toca para fijarlo como recordatorio", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onEdit) { Icon(Icons.Default.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("MODIFICAR") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onAttend) { Icon(Icons.Default.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("MARCAR ATENDIDO") }
                }
            }
        }
    }
}

/** Evento en una línea, para la lista bajo el calendario. */
@Composable
private fun EventRow(e: UpcomingEvent, vehicle: Vehicle?, now: Long, onClick: () -> Unit) {
    val prefs = LocalUserPrefs.current
    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth().alpha(if (e.estimated) ESTIMATE_ALPHA else 1f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            EventIcon(e, 36)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(vehicle?.let { holoDisplayName(it) } ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(e.dateMillis?.let { formatDate(it, prefs) } ?: formatDistance(e.km, prefs), style = MaterialTheme.typography.labelLarge)
                Text(
                    if (e.estimated) "ESTIMACIÓN" else e.dateMillis?.let { daysText(UpcomingEngine.daysBetween(now, it), false) } ?: "POR KM",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Mes con un punto por evento; los estimados, translúcidos. */
@Composable
private fun MonthCalendar(month: Calendar, byDay: Map<Int, List<UpcomingEvent>>, now: Long, selected: Int?, onMonth: (Int) -> Unit, onDay: (Int) -> Unit) {
    val locale = currentLocale()
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val isThisMonth = today.get(Calendar.YEAR) == month.get(Calendar.YEAR) && today.get(Calendar.MONTH) == month.get(Calendar.MONTH)
    val first = month.firstDayOfWeek
    val lead = (month.get(Calendar.DAY_OF_WEEK) - first + 7) % 7
    val days = month.getActualMaximum(Calendar.DAY_OF_MONTH)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onMonth(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Mes anterior")) }
                Text(
                    SimpleDateFormat("LLLL yyyy", locale).format(Date(month.timeInMillis)).replaceFirstChar { it.titlecase(locale) },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onMonth(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Mes siguiente")) }
            }
            val week = DateFormatSymbols.getInstance(locale).shortWeekdays
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { i ->
                    Text(week[(first - 1 + i) % 7 + 1].trimEnd('.').take(3), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
            for (row in 0 until (lead + days + 6) / 7) Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val day = row * 7 + col - lead + 1
                    if (day !in 1..days) Spacer(Modifier.weight(1f)) else {
                        val list = byDay[day].orEmpty()
                        val on = selected == day
                        val description = "$day · " + if (list.size == 1) "1 evento" else "${list.size} eventos"
                        Column(
                            Modifier.weight(1f).height(48.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .then(if (isThisMonth && day == today.get(Calendar.DAY_OF_MONTH)) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
                                .clickable { onDay(day) }.semantics { contentDescription = I18n.tr(description) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                        ) {
                            Text(formatNumber(day), color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontWeight = if (list.isNotEmpty()) FontWeight.Bold else FontWeight.Normal)
                            Row(Modifier.height(8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                                list.take(3).forEach { e ->
                                    Box(Modifier.size(7.dp).alpha(if (e.estimated) ESTIMATE_ALPHA else 1f).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.onPrimary else e.kind.color()))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderDialog(e: UpcomingEvent, vehicle: Vehicle?, now: Long, onDismiss: () -> Unit, onRemove: (() -> Unit)?, onSave: (Long, Int?) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) { ReminderForm(e, vehicle, now, onDismiss, onRemove, onSave) }
    }
}

/** El motor razona en kilómetros; el ritmo diario se enseña en la unidad elegida. */
private fun basisText(basis: String, prefs: UserPrefs): String =
    if (!prefs.isMiles) basis else Regex("(\\d+) km al día").replace(basis) { "${kmToUnit(it.groupValues[1].toInt(), prefs).coerceAtLeast(1)} mi al día" }

/** Ajusta fecha y kilómetros de un evento y lo fija como recordatorio. */
@Composable
internal fun ReminderForm(e: UpcomingEvent, vehicle: Vehicle?, now: Long, onDismiss: () -> Unit, onRemove: (() -> Unit)?, onSave: (Long, Int?) -> Unit) {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val tomorrow = remember { Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis }
    var date by remember { mutableLongStateOf(maxOf(e.dateMillis ?: tomorrow, tomorrow)) }
    var km by remember { mutableStateOf(kmInput(e.km, prefs)) }
    fun shift(field: Int, n: Int) { date = maxOf(Calendar.getInstance().apply { timeInMillis = date; add(field, n) }.timeInMillis, tomorrow) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Default.NotificationAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(e.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(listOfNotNull(vehicle?.let { holoDisplayName(it) }, e.basis?.let { basisText(it, prefs) }).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(
            onClick = {
                val c = Calendar.getInstance().apply { timeInMillis = date }
                DatePickerDialog(context, { _, y, m, d -> c.set(y, m, d); date = c.timeInMillis }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
                    .apply { datePicker.minDate = tomorrow }.show()
            },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp)); Text(formatDate(date, prefs), style = MaterialTheme.typography.titleMedium) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = { shift(Calendar.DAY_OF_YEAR, -7) }, label = { Text("−7 días") })
            AssistChip(onClick = { shift(Calendar.DAY_OF_YEAR, 7) }, label = { Text("+7 días") })
            AssistChip(onClick = { shift(Calendar.MONTH, 1) }, label = { Text("+1 mes") })
        }
        OutlinedTextField(
            km, { km = it.filter(Char::isDigit).take(7) }, label = { Text(if (prefs.isMiles) "Avisar a las millas (opcional)" else "Avisar a los km (opcional)") }, singleLine = true,
            suffix = { Text(prefs.distUnit) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
        )
        if (onRemove != null) TextButton(onClick = onRemove) { Text("Quitar recordatorio", color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text("CANCELAR") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onSave(date, parseKm(km, prefs, e.km)?.takeIf { it > 0 }) }) { Text(if (e.estimated) "FIJAR" else "GUARDAR") }
        }
    }
}
