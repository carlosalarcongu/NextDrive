package com.carlosalarcongu.nextdrive.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.ui.theme.CategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalRacing
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsPanelScreen(
    vehicleId: Long?,
    viewModel: NextDriveViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToForecast: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCalculator: () -> Unit = {},
    onNavigateToCases: (Long?) -> Unit = {}
) {
    val prefs = LocalUserPrefs.current
    val storedExpenses by viewModel.expensesState.collectAsState()
    val storedVehicles by viewModel.vehiclesState.collectAsState()
    val allExpenses = storedExpenses.orEmpty(); val allVehicles = storedVehicles.orEmpty()
    val activeVehicles = remember(allVehicles) { allVehicles.filter { !it.isDeleted } }

    var period by rememberSaveable { mutableStateOf(StatsPeriod.Y1) }
    var selectedVehicle by rememberSaveable { mutableStateOf(vehicleId) }
    val now = remember(allExpenses) { System.currentTimeMillis() }

    val relevant = remember(allExpenses, allVehicles, selectedVehicle) { StatsEngine.relevantExpenses(allExpenses, allVehicles, now, selectedVehicle) }
    val inPeriod = remember(relevant, period) { StatsEngine.inPeriod(relevant, period, now) }
    val kpis = remember(inPeriod, period) { StatsEngine.kpis(inPeriod, period, now) }
    val buckets = remember(inPeriod, period) { StatsEngine.buckets(inPeriod, period, now) }
    val shares = remember(inPeriod) { StatsEngine.categoryShares(inPeriod) }
    val prices = remember(inPeriod) { StatsEngine.fuelPriceSeries(inPeriod) }
    val consumption = remember(inPeriod) { StatsEngine.consumptionSeries(inPeriod) }
    val chargePrices = remember(inPeriod) { StatsEngine.chargePriceSeries(inPeriod) }
    val chargeConsumption = remember(inPeriod) { StatsEngine.chargeConsumptionSeries(inPeriod) }
    val places = remember(inPeriod) { StatsEngine.chargePlaces(inPeriod) }
    val hasCharges = remember(inPeriod) { inPeriod.any(Charging::isCharge) }
    val hasFuel = remember(inPeriod) { inPeriod.any { it.category == "Repostaje" && !Charging.isCharge(it) } }
    val years = remember(relevant) { StatsEngine.yearComparison(relevant, now) }
    val perVehicle = remember(inPeriod, allVehicles) { StatsEngine.vehicleTotals(inPeriod, allVehicles) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        if (vehicleId != null) NdTopBar("ESTADÍSTICAS DEL VEHÍCULO", onBack = onNavigateBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp + LocalBottomSpace.current),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Filtros y ajustes, en una sola fila sobre las gráficas
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatsPeriod.entries.forEach { p ->
                        FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                    }
                    if (vehicleId == null && activeVehicles.size > 1) VehicleFilter(activeVehicles, selectedVehicle) { selectedVehicle = it }
                }
                if (vehicleId == null) { Spacer(Modifier.width(10.dp)); SettingsAction(onNavigateToSettings) }
            }

            if (storedExpenses == null || storedVehicles == null) Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { SpeedometerLoader() }
            else if (inPeriod.isEmpty()) {
                EmptyStats(if (relevant.isEmpty()) "Aún no hay gastos registrados. Añade un repostaje o un mantenimiento para ver tus gráficas." else "No hay gastos en este periodo. Prueba con un periodo más largo.")
                if (activeVehicles.isNotEmpty()) CasesCard { onNavigateToCases(selectedVehicle) }
            } else {
                KpiGrid(kpis, hasFuel || !hasCharges, hasCharges, prefs)
                CasesCard { onNavigateToCases(selectedVehicle) }

                if (LocalRacing.current) {
                    // Las vueltas son de un coche; con varios a la vez se comparan en la clasificación
                    val racer = activeVehicles.firstOrNull { it.id == selectedVehicle } ?: activeVehicles.singleOrNull()
                    if (racer == null) RaceStandings(remember(allExpenses, activeVehicles) { RacingEngine.standings(activeVehicles, allExpenses, now) }, null) { selectedVehicle = it }
                    else Charging.isElectric(racer).let { ev -> RaceLaps(remember(inPeriod, racer.id) { RacingEngine.laps(inPeriod.filter { it.vehicleId == racer.id }, ev) }) { if (ev) formatChargeConsumption(it, prefs) else formatConsumption(it, prefs) } }
                }

                ChartCard(
                    title = "Gasto por ${if (buckets.firstOrNull()?.label?.length == 4) "año" else "mes"}",
                    subtitle = "Media ${formatMoney(buckets.map { it.total }.average(), prefs)} por periodo",
                    table = { BucketTable(buckets, prefs) }
                ) { StackedSpendChart(buckets, prefs) }

                ChartCard(title = "Reparto del gasto", subtitle = "${shares.size} categorías · ${formatMoney(kpis.total, prefs)}", table = { ShareTable(shares, prefs) }) {
                    ShareBars(shares, prefs)
                }

                if (prices.size >= 2) {
                    val delta = prices.last().y - prices.first().y
                    ChartCard(
                        title = "Precio del combustible",
                        subtitle = "Pagado en tus repostajes · ${if (delta >= 0) "+" else "−"}${formatUnitPrice(kotlin.math.abs(delta), prefs)} desde el primero",
                        table = { PointTable(prices, "Precio", prefs) { formatUnitPrice(it, prefs) } }
                    ) { LineChart(prices, LocalCategoryColors.current.fuel, prefs, valueFormat = { formatUnitPrice(it, prefs) }, decimals = 3) }
                }

                // Con solo recargas, la tarjeta de litros no pinta nada
                if (hasFuel || !hasCharges) ChartCard(
                    title = "Consumo real",
                    subtitle = kpis.averageConsumption?.let { "Media ${formatConsumption(it, prefs)} entre repostajes" } ?: "${if (prefs.isGallons) "Galones" else "Litros"} cada 100 ${prefs.distUnit}",
                    table = if (consumption.isNotEmpty()) ({ PointTable(consumption, "Consumo", prefs) { "${formatNumber(consumptionToUnit(it, prefs), 1)} ${prefs.volUnit}/100" } }) else null
                ) {
                    if (consumption.size >= 2) LineChart(consumption, LocalCategoryColors.current.paperwork, prefs, valueFormat = { "${formatNumber(consumptionToUnit(it, prefs), 1)} ${prefs.volUnit}/100" }, decimals = 1, average = kpis.averageConsumption)
                    else HintBox("Anota los kilómetros del odómetro al repostar (o escanea el ticket y añádelos) y aquí verás cuánto consume de verdad tu coche.")
                }

                if (hasCharges) {
                    ChartCard(
                        title = "Consumo eléctrico",
                        subtitle = kpis.chargeConsumption?.let { "Media ${formatChargeConsumption(it, prefs)}, con lo que se pierde al cargar" } ?: "kWh cada 100 ${prefs.distUnit}",
                        table = if (chargeConsumption.isNotEmpty()) ({ PointTable(chargeConsumption, "Consumo", prefs) { formatChargeConsumption(it, prefs) } }) else null
                    ) {
                        if (chargeConsumption.size >= 2) LineChart(chargeConsumption, LocalCategoryColors.current.paperwork, prefs, valueFormat = { formatChargeConsumption(it, prefs) }, decimals = 1, average = kpis.chargeConsumption)
                        else HintBox("Anota los kilómetros del odómetro al recargar y aquí verás cuántos kWh gasta de verdad tu coche.")
                    }
                    if (chargePrices.size >= 2) ChartCard(
                        title = "Precio del kWh", subtitle = kpis.chargePrice?.let { "Media ${formatUnitPrice(it, prefs, "kWh")}, contando las recargas gratis" },
                        table = { PointTable(chargePrices, "Precio", prefs) { formatUnitPrice(it, prefs, "kWh") } }
                    ) { LineChart(chargePrices, LocalCategoryColors.current.fuel, prefs, valueFormat = { formatUnitPrice(it, prefs, "kWh") }, decimals = 3) }
                    if (places.isNotEmpty()) ChartCard(title = "Dónde recargas", subtitle = "Lo que te cuesta el kWh en cada sitio", table = { PlaceTable(places, kpis.chargeConsumption, prefs) }) {
                        PlaceBars(places, kpis.chargeConsumption, prefs)
                    }
                }

                if (years.current.any { it > 0 } || years.previous.any { it > 0 }) {
                    val cur = years.current.lastOrNull() ?: 0.0
                    val prevSame = years.previous.getOrNull(years.current.lastIndex) ?: 0.0
                    ChartCard(
                        title = "Acumulado del año",
                        subtitle = if (prevSame > 0) "${years.currentYear}: ${formatMoney(cur, prefs)} · ${pct(cur, prevSame)} que a estas alturas de ${years.currentYear - 1}" else "${years.currentYear}: ${formatMoney(cur, prefs)} hasta hoy",
                        table = { YearTable(years, prefs) }
                    ) { YearChart(years, prefs) }
                }

                if (selectedVehicle == null && perVehicle.size > 1) {
                    ChartCard(title = "Gasto por vehículo", subtitle = "En el periodo elegido", table = { VehicleTable(perVehicle, prefs) }) {
                        VehicleBars(perVehicle, prefs)
                    }
                }
            }

            OutlinedButton(onClick = onNavigateToCalculator, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Calculate, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Calculadora de viaje y consumo", fontWeight = FontWeight.Bold)
            }
            Button(onClick = onNavigateToForecast, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Insights, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Ver estimación de gasto anual", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun pct(cur: Double, prev: Double): String {
    val p = (cur - prev) / prev * 100
    return if (kotlin.math.abs(p) < 1) "igual" else "${formatNumber(kotlin.math.abs(p), 0)} % ${if (p > 0) "más" else "menos"}"
}

/** Entrada a la calculadora de casos. */
@Composable
private fun CasesCard(onClick: () -> Unit) = Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.QuestionMark, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("¿Y si…?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Un viaje, otro precio del litro, una avería… Mira cuánto cambiaría tu año.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ============================================================================ piezas comunes

@Composable
private fun VehicleFilter(vehicles: List<com.carlosalarcongu.nextdrive.data.Vehicle>, selected: Long?, onSelect: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val name = vehicles.firstOrNull { it.id == selected }?.let { it.nickname?.takeIf { n -> n.isNotBlank() } ?: it.model } ?: "Todos los vehículos"
    Box {
        FilterChip(selected = selected != null, onClick = { open = true }, label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Todos los vehículos") }, onClick = { onSelect(null); open = false })
            vehicles.forEach { v ->
                DropdownMenuItem(text = { Text(v.nickname?.takeIf { it.isNotBlank() } ?: listOfNotNull(v.brand, v.model).joinToString(" ")) }, onClick = { onSelect(v.id); open = false })
            }
        }
    }
}

@Composable
private fun EmptyStats(text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.BarChart, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun HintBox(text: String) {
    Box(Modifier.fillMaxWidth().height(120.dp).padding(8.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun KpiGrid(k: Kpis, fuel: Boolean, charges: Boolean, prefs: UserPrefs) {
    val tiles = listOf(
        "Gasto total" to formatMoney(k.total, prefs),
        "Media mensual" to formatMoney(k.monthlyAverage, prefs),
        "Coste por ${prefs.distUnit}" to (k.costPerKm?.let { formatUnitPrice(it, prefs, prefs.distUnit) } ?: "—"),
        "Consumo medio" to (k.averageConsumption?.let { "${formatNumber(consumptionToUnit(it, prefs), 1)} ${prefs.volUnit}/100" } ?: "—").takeIf { fuel },
        "Precio medio" to (k.averageFuelPrice?.let { formatUnitPrice(it, prefs) } ?: "—").takeIf { fuel },
        "Consumo eléctrico" to (k.chargeConsumption?.let { "${formatNumber(chargeConsumptionToUnit(it, prefs), 1)} kWh/100" } ?: "—").takeIf { charges },
        "Precio del kWh" to (k.chargePrice?.let { formatUnitPrice(it, prefs, "kWh") } ?: "—").takeIf { charges },
        "Registros" to formatNumber(k.records)
    ).mapNotNull { (label, value) -> value?.let { label to it } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    Card(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** Tarjeta de gráfica con alternancia gráfica / tabla (la tabla es la vista accesible). */
@Composable
private fun ChartCard(title: String, subtitle: String?, table: (@Composable () -> Unit)?, chart: @Composable () -> Unit) {
    var showTable by rememberSaveable(title) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (table != null) IconToggleButton(checked = showTable, onCheckedChange = { showTable = it }) {
                    Icon(if (showTable) Icons.Outlined.BarChart else Icons.Default.TableRows, if (showTable) "Ver gráfica de $title" else "Ver tabla de $title")
                }
            }
            Spacer(Modifier.height(12.dp))
            if (showTable && table != null) table() else chart()
        }
    }
}

@Composable
private fun Legend(items: List<Pair<String, Color>>) {
    FlowRowCompat(items) { (label, color) ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 14.dp, bottom = 4.dp)) {
            Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> FlowRowCompat(items: List<T>, content: @Composable (T) -> Unit) {
    FlowRow { items.forEach { content(it) } }
}

/** Línea con el dato seleccionado (sustituye al tooltip en pantallas táctiles). */
@Composable
private fun Readout(text: String?) {
    Text(
        text ?: "Toca la gráfica para ver el detalle",
        style = MaterialTheme.typography.labelMedium,
        color = if (text != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2, minLines = 2, modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun rememberGrowth(key: Any): Float {
    val reduce = LocalReduceMotion.current
    val anim = remember(key) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(key) { if (!reduce) anim.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    return anim.value
}

private data class ChartInk(val grid: Color, val axisText: Color, val surface: Color, val reference: Color)

@Composable
private fun chartInk() = ChartInk(
    grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    axisText = MaterialTheme.colorScheme.onSurfaceVariant,
    surface = MaterialTheme.colorScheme.surfaceContainerHighest,
    reference = MaterialTheme.colorScheme.onSurfaceVariant
)

/** Escala "bonita": máximo redondeado y paso limpio (1, 2, 2.5, 5 × 10ⁿ). */
internal fun niceScale(maxValue: Double, ticks: Int = 4): Pair<Double, Double> {
    if (maxValue <= 0) return 1.0 to 0.25
    val raw = maxValue / ticks
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= raw }
    return ceil(maxValue / step) * step to step
}

private fun axisLabel(v: Double, decimals: Int = 0): String =
    if (decimals == 0 && v >= 10000) "${formatNumber(v / 1000, 0)}K" else formatNumber(v, decimals)

private fun DrawScope.yGrid(tm: TextMeasurer, ink: ChartInk, top: Float, bottom: Float, left: Float, right: Float, max: Double, step: Double, minV: Double = 0.0, decimals: Int = 0) {
    var v = minV
    val style = TextStyle(color = ink.axisText, fontSize = 10.sp)
    while (v <= max + step / 1000) {
        val y = bottom - ((v - minV) / (max - minV)).toFloat() * (bottom - top)
        drawLine(ink.grid, Offset(left, y), Offset(right, y), strokeWidth = 1f)
        val layout = tm.measure(axisLabel(v, decimals), style)
        drawText(layout, topLeft = Offset(left - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f))
        v += step
    }
}

private fun DrawScope.referenceLine(tm: TextMeasurer, ink: ChartInk, y: Float, left: Float, right: Float, label: String, labelAtStart: Boolean = false) {
    drawLine(ink.reference, Offset(left, y), Offset(right, y), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
    val layout = tm.measure(label, TextStyle(color = ink.axisText, fontSize = 10.sp, fontWeight = FontWeight.Medium))
    val x = if (labelAtStart) left + 4.dp.toPx() else right - layout.size.width
    drawRect(ink.surface, topLeft = Offset(x - 4.dp.toPx(), y - layout.size.height - 2.dp.toPx()), size = Size(layout.size.width + 4.dp.toPx(), layout.size.height.toFloat()))
    drawText(layout, topLeft = Offset(x, y - layout.size.height - 2.dp.toPx()))
}

/** Barra con el extremo de datos redondeado (4 dp) y la base recta. */
private fun DrawScope.roundedTopBar(color: Color, left: Float, top: Float, width: Float, height: Float, roundTop: Boolean) {
    if (height <= 0f) return
    val r = if (roundTop) minOf(4.dp.toPx(), height, width / 2) else 0f
    val path = Path().apply {
        addRoundRect(RoundRect(left, top, left + width, top + height, topLeftCornerRadius = CornerRadius(r), topRightCornerRadius = CornerRadius(r), bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero))
    }
    drawPath(path, color)
}

// ============================================================================ gasto por mes (columnas apiladas)

@Composable
private fun StackedSpendChart(buckets: List<PeriodBucket>, prefs: UserPrefs) {
    val colors = LocalCategoryColors.current
    val ink = chartInk()
    val tm = rememberTextMeasurer()
    val growth = rememberGrowth(buckets)
    var selected by remember(buckets) { mutableStateOf<Int?>(null) }
    val groups = CategoryGroup.entries.filter { g -> buckets.any { (it.byGroup[g] ?: 0.0) > 0 } }
    val (maxV, step) = niceScale(buckets.maxOfOrNull { it.total } ?: 0.0)
    val average = buckets.map { it.total }.average()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (groups.size >= 2) Legend(groups.map { it.label to groupColor(colors, it) })
        Readout(selected?.let { i ->
            val b = buckets[i]
            "${b.label}${yearSuffix(b)} · ${formatMoney(b.total, prefs)}" + b.byGroup.entries.sortedBy { it.key.ordinal }.filter { it.value > 0 }.joinToString("") { " · ${it.key.label} ${formatMoney(it.value, prefs)}" }
        })
        Canvas(
            Modifier.fillMaxWidth().height(220.dp)
                .semantics { contentDescription = "Gráfica de columnas del gasto por periodo. Máximo ${formatMoney(buckets.maxOf { it.total }, prefs)}, media ${formatMoney(average, prefs)}. Usa la vista de tabla para ver cada valor." }
                .pointerInput(buckets) {
                    detectTapGestures { pos ->
                        val left = 44.dp.toPx(); val slot = (size.width - left) / buckets.size
                        val i = ((pos.x - left) / slot).toInt()
                        selected = if (i in buckets.indices && i != selected) i else null
                    }
                }
        ) {
            val left = 44.dp.toPx(); val top = 8.dp.toPx(); val bottom = size.height - 20.dp.toPx(); val right = size.width
            yGrid(tm, ink, top, bottom, left, right, maxV, step)
            val slot = (right - left) / buckets.size
            val barW = minOf(24.dp.toPx(), slot * 0.62f)
            val gap = 2.dp.toPx()
            val labelEvery = ceil(buckets.size / 8.0).toInt().coerceAtLeast(1)
            buckets.forEachIndexed { i, b ->
                val cx = left + slot * i + slot / 2
                if (selected == i) drawRect(ink.grid.copy(alpha = 0.35f), topLeft = Offset(cx - slot / 2, top), size = Size(slot, bottom - top))
                var y = bottom
                val present = CategoryGroup.entries.filter { (b.byGroup[it] ?: 0.0) > 0 }
                present.forEachIndexed { idx, g ->
                    val h = ((b.byGroup[g] ?: 0.0) / maxV * (bottom - top) * growth).toFloat()
                    val segTop = y - h
                    val isLast = idx == present.lastIndex
                    roundedTopBar(groupColor(colors, g), cx - barW / 2, segTop + if (isLast) 0f else gap, barW, (h - if (isLast) 0f else gap).coerceAtLeast(0f), roundTop = isLast)
                    y = segTop
                }
                if (i % labelEvery == 0 || i == buckets.lastIndex) {
                    val layout = tm.measure(b.label, TextStyle(color = ink.axisText, fontSize = 10.sp, fontWeight = if (selected == i) FontWeight.Bold else FontWeight.Normal))
                    drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, bottom + 4.dp.toPx()))
                }
            }
            drawLine(ink.axisText.copy(alpha = 0.5f), Offset(left, bottom), Offset(right, bottom), strokeWidth = 1f)
            if (buckets.size > 1 && average > 0) {
                val ay = bottom - (average / maxV).toFloat() * (bottom - top)
                referenceLine(tm, ink, ay, left, right, "media ${axisLabel(average)} ${prefs.currencySymbol}")
            }
        }
    }
}

private fun yearSuffix(b: PeriodBucket): String =
    if (b.label.length == 4) "" else " ${Calendar.getInstance().apply { timeInMillis = b.startMillis }.get(Calendar.YEAR)}"

internal fun groupColor(c: CategoryColors, g: CategoryGroup): Color = when (g) {
    CategoryGroup.AVERIA -> c.breakdown
    CategoryGroup.REPOSTAJE -> c.fuel
    CategoryGroup.MANTENIMIENTO -> c.maintenance
    CategoryGroup.TRAMITES -> c.paperwork
    CategoryGroup.OTROS -> c.other
}

@Composable
private fun BucketTable(buckets: List<PeriodBucket>, prefs: UserPrefs) {
    val groups = CategoryGroup.entries.filter { g -> buckets.any { (it.byGroup[g] ?: 0.0) > 0 } }
    DataTable(
        header = listOf("Periodo") + groups.map { it.label } + "Total",
        rows = buckets.map { b -> listOf("${b.label}${yearSuffix(b)}") + groups.map { g -> b.byGroup[g]?.let { formatMoney(it, prefs) } ?: "—" } + formatMoney(b.total, prefs) }
    )
}

// ============================================================================ recarga por sitio

/** Coste del kWh en cada sitio y, si se sabe el consumo, lo que cuestan 100 km cargando ahí. */
@Composable
private fun PlaceBars(places: List<ChargePlaceTotal>, kwh100: Double?, prefs: UserPrefs) {
    val color = LocalCategoryColors.current.fuel; val growth = rememberGrowth(places); val ink = chartInk()
    val max = places.maxOf { it.price }.coerceAtLeast(0.01)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        places.forEach { p ->
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(p.place.icon, null, Modifier.size(18.dp), tint = ink.axisText); Spacer(Modifier.width(6.dp))
                    Text(p.place.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(if (p.cost <= 0) "Gratis" else formatUnitPrice(p.price, prefs, "kWh"), fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(12.dp).background(ink.grid.copy(alpha = 0.35f), RoundedCornerShape(4.dp))) {
                    Box(Modifier.fillMaxWidth((p.price / max).toFloat().coerceIn(0f, 1f) * growth).fillMaxHeight().background(color, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
                }
                Text(
                    listOfNotNull("${formatNumber(p.kWh, 0)} kWh", formatMoney(p.cost, prefs), kwh100?.let { "${formatMoney(chargeConsumptionToUnit(it, prefs) * p.price, prefs)} cada 100 ${prefs.distUnit}" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlaceTable(places: List<ChargePlaceTotal>, kwh100: Double?, prefs: UserPrefs) = DataTable(
    header = listOf("Lugar", "Recargas", "kWh", "Precio", "Cada 100 ${prefs.distUnit}"),
    rows = places.map { p -> listOf(p.place.label, formatNumber(p.sessions), formatNumber(p.kWh, 1), formatUnitPrice(p.price, prefs, "kWh"), kwh100?.let { formatMoney(chargeConsumptionToUnit(it, prefs) * p.price, prefs) } ?: "—") }
)

// ============================================================================ reparto (barras horizontales)

@Composable
private fun ShareBars(shares: List<CategoryShare>, prefs: UserPrefs) {
    val colors = LocalCategoryColors.current
    val growth = rememberGrowth(shares)
    val max = shares.maxOfOrNull { it.amount } ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        shares.sortedByDescending { it.amount }.forEach { s ->
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "${s.group.label}: ${formatMoney(s.amount, prefs)}, ${formatNumber(s.fraction * 100, 0)} por ciento" }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(groupColor(colors, s.group), RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(8.dp))
                    Text(s.group.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${formatNumber(s.fraction * 100, 0)} %", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val w = maxWidth * (s.amount / max * growth).toFloat().coerceIn(0.01f, 1f)
                        Box(Modifier.width(w).height(14.dp).background(groupColor(colors, s.group), RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatMoney(s.amount, prefs), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 76.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun ShareTable(shares: List<CategoryShare>, prefs: UserPrefs) = DataTable(
    header = listOf("Categoría", "Importe", "%"),
    rows = shares.sortedByDescending { it.amount }.map { listOf(it.group.label, formatMoney(it.amount, prefs), "${formatNumber(it.fraction * 100, 1)} %") }
)

// ============================================================================ líneas (precio, consumo)

@Composable
private fun LineChart(points: List<SeriesPoint>, color: Color, prefs: UserPrefs, valueFormat: (Double) -> String, decimals: Int, average: Double? = null) {
    val ink = chartInk()
    val tm = rememberTextMeasurer()
    val growth = rememberGrowth(points)
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val lo = points.minOf { it.y }; val hi = points.maxOf { it.y }
    val pad = ((hi - lo) * 0.15).coerceAtLeast(if (decimals >= 3) 0.02 else 0.5)
    val (spanMax, step) = niceScale(hi + pad - (lo - pad))
    val minV = floor((lo - pad) / step) * step
    val maxV = (minV + spanMax).let { if (it < hi) it + step else it }
    val x0 = points.first().x; val x1 = points.last().x.coerceAtLeast(x0 + 1)
    val iMin = points.indexOfFirst { it.y == lo }; val iMax = points.indexOfFirst { it.y == hi }
    val surfaceRing = MaterialTheme.colorScheme.surfaceContainerHighest

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Readout(selected?.let { "${formatDate(points[it].x, prefs)} · ${valueFormat(points[it].y)}" })
        Canvas(
            Modifier.fillMaxWidth().height(190.dp)
                .semantics { contentDescription = "Gráfica de línea con ${points.size} puntos. Mínimo ${valueFormat(lo)}, máximo ${valueFormat(hi)}, último ${valueFormat(points.last().y)}." }
                .pointerInput(points) {
                    val left = 48.dp.toPx()
                    fun nearest(x: Float): Int {
                        val t = ((x - left) / (size.width - left - 8.dp.toPx())).coerceIn(0f, 1f)
                        val target = x0 + (t * (x1 - x0)).toLong()
                        return points.indices.minBy { kotlin.math.abs(points[it].x - target) }
                    }
                    detectTapGestures { selected = nearest(it.x).takeIf { i -> i != selected } }
                }
                .pointerInput(points) {
                    val left = 48.dp.toPx()
                    detectHorizontalDragGestures { change, _ ->
                        val t = ((change.position.x - left) / (size.width - left - 8.dp.toPx())).coerceIn(0f, 1f)
                        val target = x0 + (t * (x1 - x0)).toLong()
                        selected = points.indices.minBy { kotlin.math.abs(points[it].x - target) }
                    }
                }
        ) {
            val left = 48.dp.toPx(); val top = 8.dp.toPx(); val bottom = size.height - 20.dp.toPx(); val right = size.width - 8.dp.toPx()
            yGrid(tm, ink, top, bottom, left, right + 8.dp.toPx(), maxV, step, minV, decimals = if (decimals >= 3) 2 else decimals)
            fun px(p: SeriesPoint) = Offset(left + ((p.x - x0).toFloat() / (x1 - x0)) * (right - left), bottom - ((p.y - minV) / (maxV - minV)).toFloat() * (bottom - top))
            average?.let { referenceLine(tm, ink, bottom - ((it - minV) / (maxV - minV)).toFloat() * (bottom - top), left, right + 8.dp.toPx(), "media ${formatNumber(it, decimals)}", labelAtStart = true) }

            val visible = (points.size * growth).toInt().coerceIn(1, points.size)
            val path = Path()
            points.take(visible).forEachIndexed { i, p -> val o = px(p); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
            // Área suave (~10 %) bajo la línea
            val area = Path().apply { addPath(path); val last = px(points[visible - 1]); lineTo(last.x, bottom); lineTo(px(points[0]).x, bottom); close() }
            drawPath(area, color.copy(alpha = 0.10f))
            drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

            // Etiquetas selectivas: mínimo, máximo y último
            val style = TextStyle(color = ink.axisText, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            // Prioridad: último, máximo, mínimo; una etiqueta que se solaparía con otra se omite
            val placed = mutableListOf<androidx.compose.ui.geometry.Rect>()
            listOf(points.lastIndex, iMax, iMin).distinct().filter { it < visible }.forEach { i ->
                val o = px(points[i])
                drawCircle(surfaceRing, 6.dp.toPx(), o); drawCircle(color, 4.dp.toPx(), o)
                val layout = tm.measure(formatNumber(points[i].y, decimals), style)
                val above = i == iMax || (i != iMin && o.y > top + 24.dp.toPx())
                val lx = (o.x - layout.size.width / 2f).coerceIn(left, size.width - layout.size.width)
                val ly = (if (above) o.y - layout.size.height - 6.dp.toPx() else o.y + 6.dp.toPx()).coerceIn(0f, bottom - layout.size.height)
                val rect = androidx.compose.ui.geometry.Rect(lx - 4.dp.toPx(), ly, lx + layout.size.width + 4.dp.toPx(), ly + layout.size.height)
                if (placed.none { it.overlaps(rect) }) { placed += rect; drawText(layout, topLeft = Offset(lx, ly)) }
            }
            // Eje temporal: primera y última fecha
            val first = tm.measure(formatDate(x0, prefs), TextStyle(color = ink.axisText, fontSize = 10.sp))
            val last = tm.measure(formatDate(points.last().x, prefs), TextStyle(color = ink.axisText, fontSize = 10.sp))
            drawText(first, topLeft = Offset(left, bottom + 4.dp.toPx()))
            drawText(last, topLeft = Offset(size.width - last.size.width, bottom + 4.dp.toPx()))
            // Cruceta de selección
            selected?.let { i ->
                val o = px(points[i])
                drawLine(ink.axisText.copy(alpha = 0.6f), Offset(o.x, top), Offset(o.x, bottom), strokeWidth = 1f)
                drawCircle(surfaceRing, 7.dp.toPx(), o); drawCircle(color, 5.dp.toPx(), o)
            }
        }
    }
}

@Composable
private fun PointTable(points: List<SeriesPoint>, label: String, prefs: UserPrefs, format: (Double) -> String) =
    DataTable(header = listOf("Fecha", label), rows = points.reversed().map { listOf(formatDate(it.x, prefs), format(it.y)) })

// ============================================================================ acumulado del año

@Composable
private fun YearChart(y: YearComparison, prefs: UserPrefs) {
    val ink = chartInk()
    val tm = rememberTextMeasurer()
    val growth = rememberGrowth(y)
    val current = MaterialTheme.colorScheme.primary
    val previous = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val surfaceRing = MaterialTheme.colorScheme.surfaceContainerHighest
    var selected by remember(y) { mutableStateOf<Int?>(null) }
    val (maxV, step) = niceScale(maxOf(y.current.maxOrNull() ?: 0.0, y.previous.maxOrNull() ?: 0.0))
    val months = StatsEngine.monthLabels

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Legend(listOf("${y.currentYear}" to current, "${y.currentYear - 1}" to previous))
        Readout(selected?.let { m ->
            val c = y.current.getOrNull(m); val p = y.previous.getOrNull(m)
            "Hasta ${months[m]} · ${y.currentYear}: ${c?.let { formatMoney(it, prefs) } ?: "—"} · ${y.currentYear - 1}: ${p?.let { formatMoney(it, prefs) } ?: "—"}"
        })
        Canvas(
            Modifier.fillMaxWidth().height(200.dp)
                .semantics { contentDescription = "Gasto acumulado de ${y.currentYear} frente a ${y.currentYear - 1}, mes a mes." }
                .pointerInput(y) {
                    detectTapGestures { pos ->
                        val left = 44.dp.toPx(); val w = size.width - left - 28.dp.toPx()
                        val m = ((pos.x - left) / w * 11).let { kotlin.math.round(it).toInt() }.coerceIn(0, 11)
                        selected = m.takeIf { it != selected }
                    }
                }
        ) {
            val left = 44.dp.toPx(); val top = 8.dp.toPx(); val bottom = size.height - 20.dp.toPx(); val right = size.width - 28.dp.toPx()
            yGrid(tm, ink, top, bottom, left, size.width, maxV, step)
            fun px(m: Int, v: Double) = Offset(left + m / 11f * (right - left), bottom - (v / maxV).toFloat() * (bottom - top) * growth)
            fun line(values: List<Double>, color: Color, label: String) {
                if (values.isEmpty()) return
                val path = Path()
                values.forEachIndexed { m, v -> val o = px(m, v); if (m == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val end = px(values.lastIndex, values.last())
                drawCircle(surfaceRing, 6.dp.toPx(), end); drawCircle(color, 4.dp.toPx(), end)
                val layout = tm.measure(label, TextStyle(color = ink.axisText, fontSize = 10.sp, fontWeight = FontWeight.Medium))
                drawText(layout, topLeft = Offset((end.x + 6.dp.toPx()).coerceAtMost(size.width - layout.size.width), end.y - layout.size.height / 2f))
            }
            line(y.previous, previous, "${(y.currentYear - 1) % 100}")
            line(y.current, current, "${y.currentYear % 100}")
            listOf(0, 3, 6, 9, 11).forEach { m ->
                val layout = tm.measure(months[m], TextStyle(color = ink.axisText, fontSize = 10.sp))
                drawText(layout, topLeft = Offset(px(m, 0.0).x - layout.size.width / 2f, bottom + 4.dp.toPx()))
            }
            selected?.let { m ->
                val x = px(m, 0.0).x
                drawLine(ink.axisText.copy(alpha = 0.6f), Offset(x, top), Offset(x, bottom), strokeWidth = 1f)
            }
        }
    }
}

@Composable
private fun YearTable(y: YearComparison, prefs: UserPrefs) = DataTable(
    header = listOf("Hasta", "${y.currentYear}", "${y.currentYear - 1}"),
    rows = StatsEngine.monthLabels.indices.map { m ->
        listOf(StatsEngine.monthLabels[m], y.current.getOrNull(m)?.let { formatMoney(it, prefs) } ?: "—", y.previous.getOrNull(m)?.let { formatMoney(it, prefs) } ?: "—")
    }
)

// ============================================================================ por vehículo

@Composable
private fun VehicleBars(list: List<VehicleTotal>, prefs: UserPrefs) {
    val color = MaterialTheme.colorScheme.primary
    val growth = rememberGrowth(list)
    val max = list.maxOf { it.total }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.forEach { v ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(v.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    v.costPerKm?.let { Text(formatUnitPrice(it, prefs, prefs.distUnit), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BoxWithConstraints(Modifier.weight(1f)) {
                        Box(Modifier.width(maxWidth * (v.total / max * growth).toFloat().coerceIn(0.01f, 1f)).height(14.dp).background(color, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatMoney(v.total, prefs), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 76.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun VehicleTable(list: List<VehicleTotal>, prefs: UserPrefs) = DataTable(
    header = listOf("Vehículo", "Gasto", "Por ${prefs.distUnit}"),
    rows = list.map { listOf(it.name, formatMoney(it.total, prefs), it.costPerKm?.let { c -> formatUnitPrice(c, prefs, prefs.distUnit) } ?: "—") }
)

// ============================================================================ tabla

@Composable
private fun DataTable(header: List<String>, rows: List<List<String>>) {
    Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        val colWidth = if (header.size <= 3) 110.dp else 92.dp
        Row(Modifier.padding(vertical = 6.dp)) {
            header.forEach { Text(it, Modifier.width(colWidth), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        HorizontalDivider()
        rows.forEach { r ->
            Row(Modifier.padding(vertical = 6.dp)) { r.forEach { Text(it, Modifier.width(colWidth), style = MaterialTheme.typography.bodySmall) } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
}
