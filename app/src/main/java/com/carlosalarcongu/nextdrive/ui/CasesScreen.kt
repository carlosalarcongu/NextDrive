package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors
import kotlin.math.abs
import kotlin.math.roundToInt

/** Los cambios que se pueden probar, solos o juntos. */
private enum class CaseKind(val label: String, val icon: ImageVector) {
    VIAJE("Hago un viaje", Icons.Default.Route),
    PRECIO("Cambia el precio", Icons.Default.LocalGasStation),
    AVERIA("Tengo averías", Icons.Default.CarCrash),
    KM("Conduzco más o menos", Icons.Default.Speed),
    CONSUMO("Consumo más o menos", Icons.Default.Eco),
    FIJOS("Suben los demás gastos", Icons.Default.Build),
    ELECTRICO("Fuera eléctrico", Icons.Default.EvStation)
}

/** Tamaños de avería con importes orientativos, que se pueden cambiar. */
private enum class BreakdownSize(val label: String, val cost: Int) { LEVE("Leve", 150), MEDIA("Media", 500), GRAVE("Grave", 1500), MUY_GRAVE("Muy grave", 3500) }

/** Cada cuánto se repite la avería. */
private enum class BreakdownMode(val label: String) { UNA("Una este año"), MESES("Cada ciertos meses"), KM("Cada cierta distancia") }

/**
 * «¿Y si…?»: parte de un año normal del coche (sus kilómetros, su consumo y lo pagado en 12 meses) y enseña
 * cómo quedaría con uno o varios cambios. No guarda nada: es solo para probar.
 */
@Composable
fun CasesScreen(vehicleId: Long?, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit) {
    val prefs = LocalUserPrefs.current
    val storedVehicles by viewModel.vehiclesState.collectAsState()
    val storedExpenses by viewModel.expensesState.collectAsState()
    val vehicles = remember(storedVehicles) { storedVehicles.orEmpty().sortedByDescending { it.id == vehicleId } }
    var picked by rememberSaveable { mutableStateOf(vehicleId) }
    val vehicle = vehicles.firstOrNull { it.id == picked } ?: vehicles.firstOrNull()

    Scaffold(topBar = { NdTopBar("¿Y SI…?", onBack = onNavigateBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (storedVehicles == null || storedExpenses == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SpeedometerLoader() }
            else if (vehicle == null) Text("Añade un vehículo para probar casos.", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                if (vehicles.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vehicles.forEach { v -> FilterChip(selected = v.id == vehicle.id, onClick = { picked = v.id }, label = { Text(holoDisplayName(v)) }) }
                }
                val base = remember(vehicle, storedExpenses) { CaseCalculator.base(vehicle, storedExpenses.orEmpty(), System.currentTimeMillis()) }
                // Al cambiar de coche o de unidades, los campos vuelven a los valores de partida
                key(vehicle.id, prefs.distUnit, prefs.volUnit) { CasesForm(base, prefs) }
            }
        }
    }
}

@Composable
private fun CasesForm(base: CaseBase, prefs: UserPrefs) {
    val perDistance = if (prefs.isMiles) KM_PER_MILE else 1.0
    fun price(perLiter: Double) = fieldText(literPriceToUnit(perLiter, prefs), 3)
    val c = LocalCategoryColors.current
    fun color(k: CaseKind): Color = when (k) {
        CaseKind.AVERIA -> c.breakdown; CaseKind.FIJOS -> c.maintenance; else -> c.fuel
    }

    var chosen by rememberSaveable { mutableStateOf("VIAJE") }
    val kinds = CaseKind.entries.filter { it != CaseKind.ELECTRICO || base.fuel != null }
    val active = kinds.filter { it.name in chosen.split(",") }
    fun toggle(k: CaseKind) { chosen = (if (k in active) active - k else active + k).joinToString(",") { it.name } }

    var tripKm by rememberSaveable { mutableStateOf("300") }
    var roundTrip by rememberSaveable { mutableStateOf(true) }
    var trips by rememberSaveable { mutableStateOf("1") }
    var tripExtras by rememberSaveable { mutableStateOf("") }
    val fuelNow = base.fuel?.let { price(it.price) } ?: ""
    val powerNow = base.electricity?.let { fieldText(it.price, 3) } ?: ""
    var fuelPrice by rememberSaveable { mutableStateOf(base.fuel?.let { price(it.price * 1.1) } ?: "") }
    var powerPrice by rememberSaveable { mutableStateOf(base.electricity?.let { fieldText(it.price * 1.1, 3) } ?: "") }
    var breakdownCost by rememberSaveable { mutableStateOf(BreakdownSize.MEDIA.cost.toString()) }
    var mode by rememberSaveable { mutableStateOf(BreakdownMode.UNA) }
    var everyMonths by rememberSaveable { mutableStateOf("24") }
    var everyKm by rememberSaveable { mutableStateOf("20000") }
    val kmNow = base.kmPerYear / perDistance
    fun distance(change: Int) = (kmNow * (100 + change) / 100).roundToInt().toString()
    var km by rememberSaveable { mutableStateOf(distance(25)) }
    var consumption by rememberSaveable { mutableIntStateOf(-10) }
    var upkeep by rememberSaveable { mutableIntStateOf(10) }
    var evUse by rememberSaveable { mutableStateOf(fieldText(17 * perDistance, 1)) }
    var evPrice by rememberSaveable { mutableStateOf("0.2") }

    fun number(t: String) = t.toDecimalOrNull() ?: 0.0
    /** Un campo de precio vacío o sin tocar no cambia nada. */
    fun typedPrice(text: String, now: String) = if (text == now) null else text.toDecimalOrNull()
    fun input(which: Collection<CaseKind>): CaseInput = which.fold(CaseInput()) { i, k ->
        when (k) {
            CaseKind.VIAJE -> i.copy(tripKm = number(tripKm) * perDistance * (if (roundTrip) 2 else 1), trips = number(trips).toInt(), tripExtras = number(tripExtras))
            CaseKind.PRECIO -> i.copy(fuelPrice = typedPrice(fuelPrice, fuelNow)?.let { unitPriceToLiter(it, prefs) }, electricityPrice = typedPrice(powerPrice, powerNow))
            CaseKind.AVERIA -> i.copy(breakdownCost = number(breakdownCost), breakdowns = when (mode) {
                BreakdownMode.UNA -> BreakdownRate.Once; BreakdownMode.MESES -> BreakdownRate.Months(number(everyMonths)); BreakdownMode.KM -> BreakdownRate.Km(number(everyKm) * perDistance)
            })
            CaseKind.KM -> i.copy(kmPerYear = km.toDecimalOrNull()?.let { it * perDistance })
            CaseKind.CONSUMO -> i.copy(consumption = 1 + consumption / 100.0)
            CaseKind.FIJOS -> i.copy(upkeep = 1 + upkeep / 100.0)
            // Con un campo a medio rellenar no se compara: parecería que cargar sale gratis
            CaseKind.ELECTRICO -> { val use = number(evUse); val cost = evPrice.toDecimalOrNull(); if (use > 0 && cost != null) i.copy(swapToElectric = EnergyUse(use / perDistance, cost)) else i }
        }
    }
    val now = remember(base) { CaseCalculator.solve(base) }
    val then = CaseCalculator.solve(base, input(active))

    CaseSummary(now, then, prefs)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Elige uno o varios cambios", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        TileGrid(kinds, 3) { k, m -> ItemTile(k.label, k.icon, k in active, color(k), m) { toggle(k) } }

        active.forEach { k ->
            key(k) {
                FormSection(k.label, k.icon, color(k)) {
                    when (k) {
                        CaseKind.VIAJE -> {
                            NumberField(tripKm, { tripKm = it }, "Distancia", prefs.distUnit)
                            FilterChip(selected = roundTrip, onClick = { roundTrip = !roundTrip }, leadingIcon = { Icon(Icons.Default.SyncAlt, null, Modifier.size(18.dp)) }, label = { Text("Ida y vuelta") })
                            NumberField(trips, { trips = it.filter(Char::isDigit).take(3) }, "Veces al año", "×")
                            NumberField(tripExtras, { tripExtras = it }, "Peajes, hotel… de cada viaje", prefs.currencySymbol)
                        }
                        CaseKind.PRECIO -> {
                            base.fuel?.let { f ->
                                NumberField(fuelPrice, { fuelPrice = it }, "Precio del combustible (nuevo)", "${prefs.currencySymbol}/${prefs.volUnit}", "Ahora: ${formatUnitPrice(f.price, prefs)}")
                                PercentChips(listOf(-20, -10, 10, 20, 50), { fuelPrice == price(f.price * (100 + it) / 100) }) { fuelPrice = price(f.price * (100 + it) / 100) }
                            }
                            base.electricity?.let { e ->
                                NumberField(powerPrice, { powerPrice = it }, "Precio de la electricidad (nuevo)", "${prefs.currencySymbol}/kWh", "Ahora: ${formatUnitPrice(e.price, prefs, "kWh")}")
                                PercentChips(listOf(-20, -10, 10, 20, 50), { powerPrice == fieldText(e.price * (100 + it) / 100, 3) }) { powerPrice = fieldText(e.price * (100 + it) / 100, 3) }
                            }
                        }
                        CaseKind.AVERIA -> {
                            ChipFlow(BreakdownSize.entries, { it.label }, { breakdownCost == it.cost.toString() }) { breakdownCost = it.cost.toString() }
                            NumberField(breakdownCost, { breakdownCost = it }, "Coste de cada avería", prefs.currencySymbol, "Importes orientativos: cámbialo por el tuyo")
                            ChipFlow(BreakdownMode.entries, { it.label }, { mode == it }) { mode = it }
                            if (mode == BreakdownMode.MESES) NumberField(everyMonths, { everyMonths = it }, "Una avería cada", tr("meses"))
                            if (mode == BreakdownMode.KM) NumberField(everyKm, { everyKm = it }, "Una avería cada", prefs.distUnit)
                            if (mode != BreakdownMode.UNA) Note("Se reparte: ${formatNumber(CaseCalculator.breakdownsPerYear(input(listOf(k)).breakdowns, then.km), 1)} averías al año de media.")
                        }
                        CaseKind.KM -> {
                            NumberField(km, { km = it }, "Distancia al año", prefs.distUnit, "Ahora: ${formatDistance(base.kmPerYear.roundToInt(), prefs)}")
                            PercentChips(listOf(-50, -25, 25, 50, 100), { km == distance(it) }) { km = distance(it) }
                        }
                        CaseKind.CONSUMO -> {
                            PercentChips(listOf(-20, -10, 10, 20, 30), { consumption == it }) { consumption = it }
                            Note("Menos si conduces suave o llevas bien las ruedas; más con prisas, ciudad o baca.")
                        }
                        CaseKind.FIJOS -> {
                            PercentChips(listOf(-10, 5, 10, 20, 50), { upkeep == it }) { upkeep = it }
                            Note(
                                if (now.of(CategoryGroup.MANTENIMIENTO) + now.of(CategoryGroup.TRAMITES) > 0) "Cambia el mantenimiento y los trámites (seguro, impuesto, ITV…) de los últimos 12 meses."
                                else "No hay mantenimientos ni trámites en los últimos 12 meses: registra el seguro, el impuesto o el taller y aquí se notará."
                            )
                        }
                        CaseKind.ELECTRICO -> {
                            NumberField(evUse, { evUse = it }, "Consumo", "kWh/100 ${prefs.distUnit}", "Valor orientativo")
                            NumberField(evPrice, { evPrice = it }, "Precio", "${prefs.currencySymbol}/kWh", "En casa suele ser más barato que en la calle")
                            Note("Solo cambia la energía: no cuenta lo que costaría cambiar de coche.")
                        }
                    }
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("caso-${k.name}"), verticalAlignment = Alignment.CenterVertically) {
                        Text("Esto solo", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text("${signedMoney(CaseCalculator.impact(base, input(listOf(k))), prefs)} al año", fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    }
                }
            }
        }

        if (active.isNotEmpty()) CaseTable(now, then, prefs)
        CaseStart(base, now, prefs)
        Spacer(Modifier.height(16.dp))
    }
}

/** «+12,00 €», «−12,00 €» o «0,00 €». */
private fun signedMoney(v: Double, prefs: UserPrefs): String = (if (v >= 0.005) "+" else if (v <= -0.005) "−" else "") + formatMoney(abs(v), prefs)

/** El resultado, siempre a la vista mientras se cambian los datos. */
@Composable
private fun CaseSummary(now: CaseResult, then: CaseResult, prefs: UserPrefs) {
    val status = LocalStatusColors.current
    val diff = then.total - now.total
    val same = abs(diff) < 0.005
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("resumen-casos"), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (same) Icons.AutoMirrored.Filled.TrendingFlat else if (diff > 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown, null,
                    tint = if (same) MaterialTheme.colorScheme.onSurfaceVariant else if (diff > 0) status.bad else status.ok, modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(if (same) "Tu año no cambia" else "${signedMoney(diff, prefs)} al año", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (!same) Text("${signedMoney(diff / 12, prefs)} al mes", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val max = maxOf(now.total, then.total)
            CaseBar("Ahora", now, max, prefs)
            CaseBar("Con los cambios", then, max, prefs)
        }
    }
}

@Composable
private fun CaseBar(label: String, r: CaseResult, max: Double, prefs: UserPrefs) = Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val colors = LocalCategoryColors.current
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(formatMoney(r.total, prefs), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
    Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))) {
        if (max > 0 && r.total > 0) Row(Modifier.fillMaxWidth((r.total / max).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            CategoryGroup.entries.forEach { g -> val v = r.of(g); if (v > 0) Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(groupColor(colors, g))) }
        }
    }
}

/** Categoría por categoría, antes y después. Hace también de leyenda de las barras. */
@Composable
private fun CaseTable(now: CaseResult, then: CaseResult, prefs: UserPrefs) {
    val colors = LocalCategoryColors.current
    FormSection("Desglose del año", Icons.Default.TableChart, MaterialTheme.colorScheme.primary) {
        CategoryGroup.entries.filter { now.of(it) > 0 || then.of(it) > 0 }.forEach { g ->
            CaseRow(if (g == CategoryGroup.REPOSTAJE) "Combustible o electricidad" else g.label, groupColor(colors, g), formatMoney(now.of(g), prefs), formatMoney(then.of(g), prefs))
        }
        HorizontalDivider()
        CaseRow("Distancia", null, formatDistance(now.km.roundToInt(), prefs), formatDistance(then.km.roundToInt(), prefs))
        val a = now.costPerKm; val b = then.costPerKm
        if (a != null && b != null) CaseRow("Coste por ${prefs.distUnit}", null, formatUnitPrice(a, prefs, prefs.distUnit), formatUnitPrice(b, prefs, prefs.distUnit))
    }
}

@Composable
private fun CaseRow(label: String, dot: Color?, before: String, after: String) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
    if (dot != null) { Box(Modifier.size(12.dp).background(dot, CircleShape)); Spacer(Modifier.width(10.dp)) }
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Spacer(Modifier.width(8.dp))
    Column(horizontalAlignment = Alignment.End) {
        Text(after, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        if (before != after) Text("Ahora: $before", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** De dónde salen las cuentas, para saber cuánto fiarse. */
@Composable
private fun CaseStart(base: CaseBase, now: CaseResult, prefs: UserPrefs) = FormSection("Tu punto de partida", Icons.Default.Info, MaterialTheme.colorScheme.primary) {
    CaseFact("Distancia al año", formatDistance(base.kmPerYear.roundToInt(), prefs), if (base.realKm) "Según tu cuentakilómetros" else "Valor orientativo: hacen falta dos semanas de lecturas del cuentakilómetros")
    val energy = if (base.realEnergy) "Tu media real y lo último que pagaste" else "Con algún valor orientativo: anota litros, precio y kilómetros al repostar"
    base.fuel?.let { CaseFact("Combustible", "${formatConsumption(it.per100, prefs)} · ${formatUnitPrice(it.price, prefs)}", energy) }
    base.electricity?.let { CaseFact("Electricidad", "${formatChargeConsumption(it.per100, prefs)} · ${formatUnitPrice(it.price, prefs, "kWh")}", energy) }
    CaseFact("Los demás gastos", formatMoney(now.total - now.of(CategoryGroup.REPOSTAJE), prefs), if (base.months >= 12) "Lo pagado en los últimos 12 meses" else "Menos de un año de registros: el año completo puede salir más caro")
    Note("Es una estimación para comparar. No se guarda nada en tus registros.")
}

@Composable
private fun CaseFact(label: String, value: String, note: String) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipFlow(options: List<T>, label: (T) -> String, selected: (T) -> Boolean, onPick: (T) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { o -> FilterChip(selected = selected(o), onClick = { onPick(o) }, label = { Text(label(o)) }) }
}

@Composable
private fun PercentChips(options: List<Int>, selected: (Int) -> Boolean, onPick: (Int) -> Unit) = ChipFlow(options, { (if (it > 0) "+" else "−") + "${abs(it)} %" }, selected, onPick)
