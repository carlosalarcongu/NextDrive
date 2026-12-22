package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.sqrt

/** Formas de ver el historial de gastos (preferencia `historyView`). */
enum class HistoryView(val label: String, val icon: ImageVector) {
    LISTA("Lista", Icons.Default.ViewList), COSTE("Por coste", Icons.Default.PhotoSizeSelectLarge),
    CALENDARIO("Calendario", Icons.Default.CalendarMonth), BARRAS("Barras", Icons.Default.StackedBarChart);
    companion object { fun of(key: String) = entries.firstOrNull { it.name == key } ?: LISTA }
}

/** Una barra: un tipo de gasto y sus registros, del más antiguo (abajo) al más reciente. */
internal class KindBar(val kind: InterventionKind, val items: List<Expense>) { val total = items.sumOf { it.totalCost } }

internal object HistoryLogic {
    fun bars(expenses: List<Expense>): List<KindBar> = expenses.filter { it.totalCost > 0 }.groupBy { InterventionKind.of(it) }
        .map { (k, l) -> KindBar(k, l.sortedBy { it.dateMillis }) }.sortedByDescending { it.total }

    /** Tamaño relativo (0..1) de un gasto: el área crece con el importe, así que el lado va con la raíz. */
    fun weight(cost: Double, max: Double): Float = if (max <= 0) 0f else sqrt((cost / max).coerceIn(0.0, 1.0)).toFloat()

    /** Registro que hay a [fraction] de altura (0 = base) de una barra. */
    fun segmentAt(bar: KindBar, fraction: Float): Expense? {
        if (fraction !in 0f..1f) return null
        var acc = 0.0
        for (e in bar.items) { acc += e.totalCost; if (fraction * bar.total <= acc) return e }
        return bar.items.lastOrNull()
    }

    fun byDay(expenses: List<Expense>, year: Int, month: Int): Map<Int, List<Expense>> {
        val c = Calendar.getInstance()
        return expenses.filter { c.timeInMillis = it.dateMillis; c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == month }
            .groupBy { c.timeInMillis = it.dateMillis; c.get(Calendar.DAY_OF_MONTH) }
    }
}

private const val HISTORY_PAGE = 30

@Composable
private fun kindColor(e: Expense): Color = LocalCategoryColors.current.forCategory(e.category)

/** Historial con el selector de vista encima. */
@Composable
internal fun ExpenseHistory(
    expenses: List<Expense>, view: HistoryView, selectedIds: Set<Long>, onView: (HistoryView) -> Unit,
    onClick: (Expense) -> Unit, onLongClick: (Expense) -> Unit, modifier: Modifier = Modifier
) {
    val prefs = LocalUserPrefs.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Historial de gastos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (expenses.isNotEmpty()) Text("${expenses.size} registros · ${formatMoney(expenses.sumOf { it.totalCost }, prefs)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ViewSwitch(HistoryView.entries.map { Triple(it.name, "", it.icon) }, view.name, Modifier.fillMaxWidth(), describe = { k -> HistoryView.of(k).label }) { onView(HistoryView.of(it)) }
        if (expenses.isEmpty()) {
            Text("Aún no hay gastos. Pulsa + para apuntar el primero.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
            return@Column
        }
        // El historial va entero dentro de una sola tarjeta de la página: se pinta por tandas para no cargar años de golpe
        var limit by rememberSaveable(view) { mutableIntStateOf(HISTORY_PAGE) }
        when (view) {
            HistoryView.LISTA -> {
                val fmt = remember { SimpleDateFormat("LLLL yyyy", currentLocale()) }
                val months = remember(expenses) { expenses.sortedByDescending { it.dateMillis }.groupBy { fmt.format(Date(it.dateMillis)) }.toList() }
                var room = limit
                for ((month, list) in months) {
                    if (room <= 0) break
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Text(month.replaceFirstChar { it.titlecase(currentLocale()) }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(formatMoney(list.sumOf { it.totalCost }, prefs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    list.take(room).forEach { e -> ExpenseRow(e, e.id in selectedIds, 0f, { onClick(e) }, { onLongClick(e) }) }
                    room -= list.size
                }
            }
            HistoryView.COSTE -> {
                val max = expenses.maxOf { it.totalCost }
                remember(expenses) { expenses.sortedByDescending { it.totalCost } }.take(limit).forEach { e -> ExpenseRow(e, e.id in selectedIds, HistoryLogic.weight(e.totalCost, max), { onClick(e) }, { onLongClick(e) }) }
            }
            HistoryView.CALENDARIO -> ExpenseCalendar(expenses, selectedIds, onClick, onLongClick)
            HistoryView.BARRAS -> KindBars(remember(expenses) { HistoryLogic.bars(expenses) }, onClick)
        }
        if ((view == HistoryView.LISTA || view == HistoryView.COSTE) && expenses.size > limit) FilledTonalButton(onClick = { limit += HISTORY_PAGE * 2 }, modifier = Modifier.fillMaxWidth()) { Text("Ver más (${expenses.size - limit})") }
    }
}

/** Un gasto. [weight] 0 = fila normal; hasta 1 crece en alto, letra y color según lo que costó. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExpenseRow(e: Expense, selected: Boolean, weight: Float, onClick: () -> Unit, onLongClick: () -> Unit, vehicleName: String? = null, showDate: Boolean = true) {
    val prefs = LocalUserPrefs.current
    val color = kindColor(e); val kind = InterventionKind.of(e); val charge = Charging.isCharge(e); val shape = RoundedCornerShape(18.dp)
    val icon = (40 + 26 * weight).dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = (64 + 112 * weight).dp).clip(shape).testTag("gasto-${e.id}")
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else color.copy(alpha = 0.12f + 0.2f * weight))
            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else color.copy(alpha = 0.3f), shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = tr("Seleccionar")).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(icon).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else color), contentAlignment = Alignment.Center) {
            Icon(if (selected) Icons.Default.Check else if (charge) Icons.Default.EvStation else kind.icon(), null, tint = Color.White, modifier = Modifier.size(icon * 0.55f))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, fontWeight = FontWeight.Bold, fontSize = (16 + 6 * weight).sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = (19 + 7 * weight).sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(vehicleName, (if (charge) "Recarga" else kind.label).takeIf { it != e.title }, Charging.placeOf(e)?.label, e.liters?.takeIf { charge }?.let { "${formatNumber(it, 1)} kWh" }, formatDate(e.dateMillis, prefs).takeIf { showDate }, e.registeredKm?.let { formatDistance(it, prefs).replace(" ", "\u00A0") }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (!e.attachedDocumentsUris.isNullOrBlank()) { Spacer(Modifier.width(4.dp)); Icon(Icons.Default.AttachFile, tr("Con adjuntos"), Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(formatMoney(e.totalCost, prefs), fontWeight = FontWeight.Bold, fontSize = (17 + 11 * weight).sp, maxLines = 1)
    }
}

/** Mes con el gasto de cada día; al tocar un día salen sus registros. */
@Composable
private fun ExpenseCalendar(expenses: List<Expense>, selectedIds: Set<Long>, onClick: (Expense) -> Unit, onLongClick: (Expense) -> Unit) {
    val prefs = LocalUserPrefs.current; val locale = currentLocale()
    // Se abre en el mes del último gasto
    var month by remember { mutableStateOf(Calendar.getInstance().apply { timeInMillis = expenses.maxOf { it.dateMillis }; set(Calendar.DAY_OF_MONTH, 1) }) }
    var day by remember { mutableStateOf<Int?>(null) }
    val byDay = remember(expenses, month) { HistoryLogic.byDay(expenses, month.get(Calendar.YEAR), month.get(Calendar.MONTH)) }
    val max = byDay.values.maxOfOrNull { l -> l.sumOf { it.totalCost } } ?: 0.0
    fun go(n: Int) { month = (month.clone() as Calendar).apply { add(Calendar.MONTH, n) }; day = null }
    Card(shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { go(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("Mes anterior")) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(SimpleDateFormat("LLLL yyyy", locale).format(month.time).replaceFirstChar { it.titlecase(locale) }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(formatMoney(byDay.values.flatten().sumOf { it.totalCost }, prefs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { go(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("Mes siguiente")) }
            }
            val first = month.firstDayOfWeek; val week = DateFormatSymbols.getInstance(locale).shortWeekdays
            Row { repeat(7) { i -> Text(week[(first - 1 + i) % 7 + 1].trimEnd('.').take(3), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f)) } }
            val lead = (month.get(Calendar.DAY_OF_WEEK) - first + 7) % 7; val days = month.getActualMaximum(Calendar.DAY_OF_MONTH)
            for (row in 0 until (lead + days + 6) / 7) Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val d = row * 7 + col - lead + 1
                    if (d !in 1..days) Spacer(Modifier.weight(1f)) else {
                        val list = byDay[d].orEmpty(); val total = list.sumOf { it.totalCost }; val on = day == d
                        val color = list.maxByOrNull { it.totalCost }?.let { kindColor(it) } ?: Color.Transparent
                        Column(
                            Modifier.weight(1f).height(54.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (list.isEmpty()) Color.Transparent else color.copy(alpha = 0.18f + 0.4f * HistoryLogic.weight(total, max)))
                                .then(if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
                                .clickable(enabled = list.isNotEmpty()) { day = if (on) null else d },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                        ) {
                            Text(formatNumber(d), fontWeight = if (list.isEmpty()) FontWeight.Normal else FontWeight.Bold)
                            if (list.isNotEmpty()) Text(formatNumber(Math.round(total)) + prefs.currencySymbol, fontSize = 10.sp, maxLines = 1, lineHeight = 11.sp)
                        }
                    }
                }
            }
        }
    }
    val shown = day?.let { byDay[it].orEmpty() } ?: byDay.toSortedMap().values.flatten()
    if (shown.isEmpty()) Text("Sin gastos este mes", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    shown.forEach { e -> ExpenseRow(e, e.id in selectedIds, 0f, { onClick(e) }, { onLongClick(e) }) }
}

/** Una barra por tipo de gasto, dividida en un tramo por registro. Se toca un tramo para ver cuál es. */
@Composable
private fun KindBars(bars: List<KindBar>, onOpen: (Expense) -> Unit) {
    if (bars.isEmpty()) { Text("Ningún registro tiene importe todavía", color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val prefs = LocalUserPrefs.current; val density = LocalDensity.current
    var picked by remember(bars) { mutableStateOf<Expense?>(null) }
    val max = bars.maxOf { it.total }; val chart = 220.dp
    val axis = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f); val ink = MaterialTheme.colorScheme.onSurface
    Card(shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                bars.forEach { bar ->
                    val color = LocalCategoryColors.current.forCategory(bar.kind.category)
                    val description = tr(bar.kind.label) + ": " + formatMoney(bar.total, prefs) + ", " + tr("${bar.items.size} registros")
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
                        Text(formatMoney(bar.total, prefs), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        Canvas(
                            Modifier.width(48.dp).height(chart).testTag("barra-${bar.kind.name}").semantics { contentDescription = description }
                                .pointerInput(bar) {
                                    detectTapGestures { at ->
                                        val h = (size.height * (bar.total / max)).toFloat().coerceAtLeast(6 * density.density)
                                        // Una barra baja también se puede tocar por encima: abre su último registro
                                        val hit = HistoryLogic.segmentAt(bar, ((size.height - at.y) / h).coerceIn(0f, 1f))
                                        if (hit != null && hit == picked) onOpen(hit) else picked = hit
                                    }
                                }
                        ) {
                            val h = (size.height * (bar.total / max)).toFloat().coerceAtLeast(6.dp.toPx())
                            var y = size.height
                            val r = CornerRadius(4.dp.toPx())
                            bar.items.forEach { e ->
                                val seg = (h * (e.totalCost / bar.total)).toFloat()
                                val gap = if (seg > 5.dp.toPx()) 2.dp.toPx() else if (seg > 2.dp.toPx()) 1f else 0f
                                val top = Offset(0f, y - seg + gap); val s = Size(size.width, (seg - gap).coerceAtLeast(0.5f))
                                val on = picked == e
                                drawRoundRect(if (picked == null || on) color else color.copy(alpha = 0.35f), top, s, r)
                                if (on) drawRoundRect(ink, top, s, r, style = Stroke(2.dp.toPx()))
                                y -= seg
                            }
                            drawLine(axis, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                        }
                        Spacer(Modifier.height(6.dp))
                        Icon(bar.kind.icon(), null, Modifier.size(20.dp), tint = color)
                        Text(bar.kind.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, lineHeight = 13.sp)
                    }
                }
            }
            if (picked == null) Text("Cada tramo es un gasto: tócalo para ver cuál es", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
    }
    picked?.let { e -> ExpenseRow(e, false, 0f, { onOpen(e) }, {}) }
}
