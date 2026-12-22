package com.carlosalarcongu.nextdrive.ui

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import java.util.Locale
import kotlin.math.roundToInt

private fun TripBy.icon(electric: Boolean): ImageVector = when (this) {
    TripBy.DISTANCIA -> Icons.Default.Route; TripBy.COSTE -> Icons.Default.Payments
    TripBy.VOLUMEN -> if (electric) Icons.Default.Bolt else Icons.Default.WaterDrop
    TripBy.CARGA -> if (electric) Icons.Default.BatteryChargingFull else Icons.Default.LocalGasStation
}

/** Número para un campo editable: sin ceros de más y con punto decimal. */
internal fun fieldText(v: Double, decimals: Int): String = String.format(Locale.US, "%.${decimals}f", v).let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it }

/**
 * Calculadora de combustible y recarga: se parte de una distancia, un importe, un volumen o un
 * porcentaje de depósito/batería y salen todos los demás, también por persona. Arranca con el
 * consumo real y el último precio pagado de cada coche; todo se puede cambiar.
 */
@Composable
fun CalculatorScreen(vehicleId: Long?, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit) {
    val context = LocalContext.current; val prefs = LocalUserPrefs.current
    val storedVehicles by viewModel.vehiclesState.collectAsState()
    val storedExpenses by viewModel.expensesState.collectAsState()
    // El coche desde el que se abre va primero, para que se vea sin desplazar la fila
    val vehicles = remember(storedVehicles) { storedVehicles.orEmpty().sortedByDescending { it.id == vehicleId } }; val expenses = storedExpenses.orEmpty()

    var picked by rememberSaveable { mutableStateOf(vehicleId) }
    val vehicle = vehicles.firstOrNull { it.id == picked } ?: vehicles.firstOrNull()
    var electricChoice by rememberSaveable { mutableStateOf(false) }
    val plugIn = Charging.isPlugIn(vehicle)
    val electric = if (plugIn) electricChoice else Charging.isElectric(vehicle)

    var by by rememberSaveable { mutableStateOf(TripBy.DISTANCIA) }
    // Cada modo recuerda lo suyo: al volver a «Distancia» sigue el viaje que se había puesto
    var distance by rememberSaveable { mutableStateOf("100") }
    var budget by rememberSaveable { mutableStateOf("30") }
    var volume by rememberSaveable { mutableStateOf("20") }
    var charge by rememberSaveable { mutableStateOf("50") }
    var people by rememberSaveable { mutableIntStateOf(1) }
    var roundTrip by rememberSaveable { mutableStateOf(false) }
    var extras by rememberSaveable { mutableStateOf("") }

    val liters = prefs.isGallons && !electric // los kWh no se convierten a galones
    val unit = if (electric) "kWh" else prefs.volUnit
    fun volumeIn(v: Double) = if (liters) unitToLiters(v, prefs) else v
    fun volumeOut(v: Double) = if (liters) litersToUnit(v, prefs) else v
    val perDistance = if (prefs.isMiles) KM_PER_MILE else 1.0

    // Datos del coche en la unidad elegida; se rellenan al cambiar de coche y el usuario los puede corregir
    val defaults = remember(vehicle, storedExpenses, electric) { vehicle?.let { TripCalculator.defaults(it, expenses, electric) } ?: TripDefaults(if (electric) 16.5 else 6.5, false, if (electric) 0.20 else 1.55, false, if (electric) 55.0 else 50.0) }
    val base = "${vehicle?.id}-$electric-${storedExpenses != null}-$unit-${prefs.distUnit}"
    val per100Default = fieldText(volumeOut(defaults.per100) * perDistance, 1)
    val priceDefault = fieldText(if (liters) literPriceToUnit(defaults.price, prefs) else defaults.price, 3)
    val capacityDefault = defaults.capacity?.let { fieldText(volumeOut(it), 1) } ?: ""
    var per100 by rememberSaveable(base) { mutableStateOf(per100Default) }
    var price by rememberSaveable(base) { mutableStateOf(priceDefault) }
    var capacity by rememberSaveable(base) { mutableStateOf(capacityDefault) }

    fun input(value: Double, by: TripBy, d: TripDefaults) = TripInput(
        by, value, d.per100, d.price, d.capacity, people, roundTrip, extras.toDecimalOrNull() ?: 0.0, if (electric) null else TripCalculator.co2PerLiter(vehicle?.fuelType)
    )
    val text = when (by) { TripBy.DISTANCIA -> distance; TripBy.COSTE -> budget; TripBy.VOLUMEN -> volume; TripBy.CARGA -> charge }
    fun setText(t: String) { val clean = t.decimalInput().take(8); when (by) { TripBy.DISTANCIA -> distance = clean; TripBy.COSTE -> budget = clean; TripBy.VOLUMEN -> volume = clean; TripBy.CARGA -> charge = clean } }
    val current = TripDefaults(
        // Lo que no se ha tocado se usa exacto, sin el redondeo del campo
        if (per100 == per100Default) defaults.per100 else (per100.toDecimalOrNull() ?: 0.0).let { volumeIn(it) / perDistance }, false,
        if (price == priceDefault) defaults.price else (price.toDecimalOrNull() ?: 0.0).let { if (liters) unitPriceToLiter(it, prefs) else it }, false,
        if (capacity == capacityDefault) defaults.capacity else capacity.toDecimalOrNull()?.takeIf { it > 0 }?.let(::volumeIn)
    )
    val result = text.toDecimalOrNull()?.let { n ->
        TripCalculator.solve(input(when (by) { TripBy.DISTANCIA -> n * perDistance; TripBy.VOLUMEN -> volumeIn(n); else -> n }, by, current))
    }

    val accent = LocalCategoryColors.current.fuel
    fun volumeLabel(v: Double) = "${formatNumber(volumeOut(v), 1)} $unit"
    fun distanceLabel(km: Double) = formatDistance(km.roundToInt(), prefs)

    fun share(r: TripResult) {
        val lines = listOfNotNull(
            vehicle?.let { holoDisplayName(it) }, "${I18n.tr("Distancia")}: ${distanceLabel(r.km)}", "${I18n.tr(if (electric) "Energía" else "Combustible")}: ${volumeLabel(r.volume)}",
            "${I18n.tr("Coste total")}: ${formatMoney(r.total, prefs)}", if (people > 1) "${I18n.tr("Por persona")} ($people): ${formatMoney(r.perPerson, prefs)}" else null
        )
        runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n")).setType("text/plain"), null)) }
    }

    Scaffold(topBar = {
        NdTopBar("CALCULADORA", onBack = onNavigateBack, actions = { if (result != null) FloatingAction(Icons.Default.Share, "Compartir") { share(result) } })
    }) { padding ->
        if (storedVehicles == null) { Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { SpeedometerLoader() }; return@Scaffold }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (vehicles.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vehicles.forEach { v -> FilterChip(selected = v.id == vehicle?.id, onClick = { picked = v.id }, label = { Text(holoDisplayName(v), maxLines = 1) }) }
            }
            if (plugIn) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !electric, onClick = { electricChoice = false }, modifier = Modifier.weight(1f), leadingIcon = { Icon(Icons.Default.LocalGasStation, null) }, label = { Text("Combustible") })
                FilterChip(selected = electric, onClick = { electricChoice = true }, modifier = Modifier.weight(1f), leadingIcon = { Icon(Icons.Default.EvStation, null) }, label = { Text("Electricidad") })
            }

            TileGrid(TripBy.entries, 4) { mode, m -> ItemTile(if (mode == TripBy.VOLUMEN && electric) "Energía" else mode.label, mode.icon(electric), mode == by, accent, m) { by = mode } }

            ExpenseHero(
                color = accent, icon = by.icon(electric), vehicleName = vehicle?.let { holoDisplayName(it) } ?: "",
                title = when (by) { TripBy.DISTANCIA -> "¿Cuánto me cuesta el viaje?"; TripBy.COSTE -> "¿Hasta dónde llego con este dinero?"; TripBy.VOLUMEN -> if (electric) "¿Cuánto dan de sí estos kWh?" else "¿Cuánto da de sí este combustible?"; TripBy.CARGA -> if (electric) "¿Cuánto dura esta batería?" else "¿Cuánto dura este depósito?" },
                amount = text, amountLabel = when (by) { TripBy.DISTANCIA -> "Distancia (${prefs.distUnit})"; TripBy.COSTE -> "Presupuesto (${prefs.currencySymbol})"; TripBy.VOLUMEN -> if (electric) "Energía (kWh)" else "Cantidad (${prefs.volUnit})"; TripBy.CARGA -> if (electric) "Carga de la batería (%)" else "Nivel del depósito (%)" },
                onAmount = ::setText
            ) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (by) { TripBy.DISTANCIA -> listOf(50, 100, 300, 600); TripBy.COSTE -> listOf(10, 20, 50, 70); TripBy.VOLUMEN -> listOf(5, 10, 20, 40); TripBy.CARGA -> listOf(25, 50, 75, 100) }.forEach { n ->
                        Surface(onClick = { setText(n.toString()) }, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = if (text == n.toString()) 0.4f else 0.2f), contentColor = Color.White, modifier = Modifier.weight(1f)) {
                            Text(if (by == TripBy.CARGA) "$n %" else "$n", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(vertical = 10.dp))
                        }
                    }
                }
            }

            if (result == null) Text(if (by == TripBy.CARGA && current.capacity == null) "Pon la capacidad abajo para calcular por carga" else "Rellena la cantidad, el consumo y el precio para ver el resultado", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else TripResults(result, people, electric, accent, ::volumeLabel, ::distanceLabel)

            // Personas y tipo de viaje
            FormSection("El viaje", Icons.Default.Groups, accent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Personas", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text("El coste se reparte entre todos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { people-- }, enabled = people > 1) { Icon(Icons.Default.Remove, tr("Una persona menos")) }
                    Text("$people", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp).testTag("personas"))
                    FilledTonalIconButton(onClick = { people++ }, enabled = people < 9) { Icon(Icons.Default.Add, tr("Una persona más")) }
                }
                if (by == TripBy.DISTANCIA) FilterChip(selected = roundTrip, onClick = { roundTrip = !roundTrip }, leadingIcon = { Icon(Icons.Default.SyncAlt, null, Modifier.size(18.dp)) }, label = { Text("Ida y vuelta") })
                OutlinedTextField(extras, { extras = it.decimalInput().take(8) }, label = { Text("Peajes, aparcamiento…") }, suffix = { Text(prefs.currencySymbol) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            }

            // El mismo viaje con los demás coches
            if (vehicles.size > 1 && result != null && result.km > 0) CompareCars(vehicles, vehicle, result, storedExpenses) { v, ev ->
                TripCalculator.solve(TripInput(TripBy.DISTANCIA, result.km, 0.0, 0.0).let { i -> val d = if (v.id == vehicle?.id) current else TripCalculator.defaults(v, expenses, ev); i.copy(per100 = d.per100, price = d.price) })?.energyCost
            }

            FormSection("Datos del coche", Icons.Default.Tune, accent) {
                NumberField(per100, { per100 = it }, "Consumo", "$unit/100 ${prefs.distUnit}", if (per100 != per100Default) "Cambiado a mano" else if (defaults.realPer100) "Tu media real, según tus registros" else "Valor orientativo: anota los kilómetros al repostar para usar el tuyo")
                NumberField(price, { price = it }, "Precio", "${prefs.currencySymbol}/$unit", if (price != priceDefault) "Cambiado a mano" else if (defaults.realPrice) "Lo último que pagaste" else "Valor orientativo")
                NumberField(capacity, { capacity = it }, if (electric) "Batería" else "Depósito", unit, if (capacity != capacityDefault) "Cambiado a mano" else "Capacidad aproximada")
                if (per100 != per100Default || price != priceDefault || capacity != capacityDefault) TextButton(onClick = { per100 = per100Default; price = priceDefault; capacity = capacityDefault }) { Text("Restablecer") }
            }
            Text("Es una estimación: el gasto real depende de la conducción, el tráfico, la carga y el tiempo.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
internal fun NumberField(value: String, onValue: (String) -> Unit, label: String, unit: String, note: String? = null) = OutlinedTextField(
    value, { onValue(it.decimalInput().take(8)) }, label = { Text(label) }, suffix = { Text(unit) }, supportingText = note?.let { { Text(it) } }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
)

/** El mismo resultado visto por coste, volumen, carga, personas, distancia y emisiones. */
@Composable
private fun TripResults(r: TripResult, people: Int, electric: Boolean, accent: Color, volumeLabel: (Double) -> String, distanceLabel: (Double) -> String) {
    val prefs = LocalUserPrefs.current
    val spec = if (LocalReduceMotion.current) snap<Float>() else tween(350)
    // Las cifras ruedan hasta su valor en vez de saltar
    @Composable fun rolling(v: Double) = animateFloatAsState(v.toFloat(), spec, label = "cifra").value.toDouble()
    Card(Modifier.fillMaxWidth().testTag("resultado"), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LevelGauge(r.percent, accent, electric)
                Column(Modifier.weight(1f)) {
                    Text(if (people > 1) "Por persona" else "Coste total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(rolling(if (people > 1) r.perPerson else r.total), prefs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (people > 1) Text("${formatMoney(r.total, prefs)} entre $people personas", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val cells = listOfNotNull(
                Triple("Distancia", distanceLabel(rolling(r.km)), Icons.Default.Route),
                Triple(if (electric) "Energía" else "Combustible", volumeLabel(rolling(r.volume)), if (electric) Icons.Default.Bolt else Icons.Default.WaterDrop),
                r.percent?.let { Triple(if (electric) "De la batería" else "Del depósito", "${formatNumber(rolling(it))} %", if (electric) Icons.Default.BatteryChargingFull else Icons.Default.LocalGasStation) },
                r.stops?.let { Triple(if (electric) "Paradas a cargar" else "Paradas a repostar", formatNumber(it), Icons.Default.PinDrop) },
                r.costPerKm?.let { Triple("Coste por ${prefs.distUnit}", formatUnitPrice(it, prefs, prefs.distUnit), Icons.Default.Payments) },
                r.co2?.let { Triple("CO₂ aproximado", "${formatNumber(rolling(it), 1)} kg", Icons.Default.Cloud) }
            )
            TileGrid(cells, 2) { (label, value, icon), m ->
                Row(m.clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = 0.10f)).padding(12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp))
                    Column {
                        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                }
            }
        }
    }
}

/** Depósito o batería: lo que se gasta de uno lleno (tope en el 100 %). */
@Composable
private fun LevelGauge(percent: Double?, color: Color, electric: Boolean) {
    if (percent == null) Icon(if (electric) Icons.Default.EvStation else Icons.Default.LocalGasStation, null, tint = color, modifier = Modifier.size(72.dp))
    else TankGauge(percent, 100, color, battery = electric, label = if (percent > 100) "Más de un lleno" else null)
}

@Composable
private fun CompareCars(vehicles: List<Vehicle>, current: Vehicle?, r: TripResult, key: Any?, cost: (Vehicle, Boolean) -> Double?) {
    val prefs = LocalUserPrefs.current
    val rows = remember(vehicles, current, r, key) { vehicles.mapNotNull { v -> cost(v, Charging.isElectric(v))?.let { v to it } }.sortedBy { it.second } }
    val max = rows.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: return
    FormSection("El mismo viaje con tus coches", Icons.Default.DirectionsCar, MaterialTheme.colorScheme.primary) {
        rows.forEach { (v, c) ->
            val mine = v.id == current?.id
            Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(holoDisplayName(v), fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(formatMoney(c, prefs), fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))) {
                    Box(Modifier.fillMaxWidth((c / max).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = if (mine) 1f else 0.45f)))
                }
            }
        }
        Text("Solo combustible o electricidad, sin peajes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
