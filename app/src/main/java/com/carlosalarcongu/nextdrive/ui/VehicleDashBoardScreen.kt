package com.carlosalarcongu.nextdrive.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Document
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalRacing
import kotlinx.coroutines.launch
import java.util.Calendar

enum class DashboardModule(val label: String) {
    IMAGE("Imagen del Vehículo"), SUMMARY("Resumen"), RECENT("Últimos registros"), INFO_PARKING("Aparcamiento"), SPECS("Ficha técnica"),
    DOCS("Documentos"), INTERVALS("Programaciones"), EXPENSES("Historial de Gastos");

    companion object {
        /** Orden guardado; los módulos que no existían en la versión que lo guardó entran en su sitio natural. */
        fun order(saved: String): List<DashboardModule> {
            val list = saved.split(",").mapNotNull { k -> entries.firstOrNull { it.name == k } }.distinct().toMutableList()
            if (list.isEmpty()) return entries.toList()
            entries.filter { it !in list }.forEach { m -> list.add((list.indexOfLast { it.ordinal < m.ordinal } + 1), m) }
            return list
        }
    }
}

private enum class Panel { ADD, PARK, KM }

@Composable
fun VehicleDashboardScreen(
    vehicleId: Long, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit,
    onNavigateToEdit: (Long) -> Unit, onNavigateToDocuments: (Long) -> Unit,
    onNavigateToAdd: (Long, String?) -> Unit, onNavigateToEditExpense: (Long, String, Long) -> Unit,
    onNavigateToSettingsIntervals: (Long) -> Unit,
    onNavigateToHologram: (Long) -> Unit,
    onUpdateDashboardOrder: (String) -> Unit,
    onNavigateToRecent: (Long) -> Unit = {},
    onNavigateToCalculator: (Long) -> Unit = {},
    onNavigateToPhotos: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val vehicle by viewModel.getVehicleById(vehicleId).collectAsState(initial = null)
    val expenses by viewModel.getExpensesForVehicle(vehicleId).collectAsState(initial = emptyList())
    val documents by viewModel.getDocumentsForVehicle(vehicleId).collectAsState(initial = emptyList())
    val intervals by viewModel.getServiceIntervalsForVehicle(vehicleId).collectAsState(initial = emptyList())
    val photos by viewModel.getPhotosForVehicle(vehicleId).collectAsState(initial = emptyList())
    val racing = LocalRacing.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var panel by remember { mutableStateOf<Panel?>(null) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var organizing by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    var locating by remember { mutableStateOf(false) }
    var historyView by remember(prefs.historyView) { mutableStateOf(HistoryView.of(prefs.historyView)) }
    val latest = remember(expenses) { System.currentTimeMillis().let { now -> expenses.filter { it.dateMillis <= now } }.take(3) }
    var order by remember { mutableStateOf(DashboardModule.order(prefs.dashboardOrder)) }

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) panel = Panel.PARK else Toast.makeText(context, I18n.tr("Permiso GPS denegado"), Toast.LENGTH_SHORT).show()
    }
    val v = vehicle
    if (v == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SpeedometerLoader() }; return }
    BackHandler(enabled = selectedIds.isNotEmpty() || organizing) { selectedIds = emptySet(); organizing = false }

    fun tick() = performFeedback(context, prefs, FeedbackType.SELECT)
    fun startParking() { tick(); if (Parking.hasLocationPermission(context)) panel = Panel.PARK else askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
    fun toggle(e: Expense) { selectedIds = if (e.id in selectedIds) selectedIds - e.id else selectedIds + e.id }
    fun move(index: Int, by: Int) {
        order = order.toMutableList().apply { add(index + by, removeAt(index)) }
        onUpdateDashboardOrder(order.joinToString(",") { it.name }); tick()
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                when {
                    selectedIds.isNotEmpty() -> NdTopBar(
                        title = if (selectedIds.size == 1) "1 seleccionado" else "${selectedIds.size} seleccionados",
                        navigationIcon = { FloatingAction(Icons.Default.Close, "Cancelar") { selectedIds = emptySet() } },
                        actions = {
                            FloatingAction(Icons.Default.Delete, "Borrar", tint = MaterialTheme.colorScheme.error) {
                                viewModel.softDeleteMultipleExpenses(selectedIds.toList()); triggerVibration(context, prefs); selectedIds = emptySet()
                            }
                        }
                    )
                    organizing -> NdTopBar(title = "ORGANIZAR PANEL", navigationIcon = { FloatingAction(Icons.Default.Check, "Guardar", tint = MaterialTheme.colorScheme.primary) { organizing = false; tick() } })
                    else -> NdTopBar(
                        title = v.nickname?.takeIf { it.isNotBlank() } ?: v.model, onBack = onNavigateBack,
                        actions = {
                            FloatingAction(Icons.Default.DashboardCustomize, "Organizar") { organizing = true; tick() }
                            FloatingAction(Icons.Default.Edit, "Editar Coche") { onNavigateToEdit(vehicleId) }
                        }
                    )
                }
            },
            floatingActionButton = {
                if (selectedIds.isEmpty() && !organizing) ExtendedFloatingActionButton(
                    onClick = { panel = Panel.ADD; tick() }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary
                ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Añadir", fontWeight = FontWeight.Bold) }
            }
        ) { padding ->
            LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (organizing) {
                    item { Text("Usa las flechas para reordenar las secciones de tu panel.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    itemsIndexed(order, key = { _, m -> m.name }) { index, module ->
                        Card(Modifier.fillMaxWidth().animateItem()) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(module.label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                IconButton(onClick = { move(index, -1) }, enabled = index > 0) { Icon(Icons.Default.KeyboardArrowUp, tr("Subir")) }
                                IconButton(onClick = { move(index, 1) }, enabled = index < order.size - 1) { Icon(Icons.Default.KeyboardArrowDown, tr("Bajar")) }
                            }
                        }
                    }
                    return@LazyColumn
                }
                order.forEach { module ->
                    if (module == DashboardModule.RECENT && latest.isEmpty()) return@forEach
                    item(key = module.name) {
                        when (module) {
                            DashboardModule.IMAGE -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box {
                                    val open = { tick(); onNavigateToHologram(vehicleId) }
                                    if (racing) RaceHero(v, rememberRacePosition(v, viewModel), Modifier.clip(MaterialTheme.shapes.large), onOpen = open)
                                    else VehicleHero(v, onHologram = open, onKm = { tick(); panel = Panel.KM })
                                    PhotosChip(photos.size, Modifier.align(Alignment.TopStart).padding(6.dp)) { tick(); onNavigateToPhotos(vehicleId) }
                                }
                                val c = LocalCategoryColors.current
                                Row(Modifier.fillMaxWidth()) {
                                    QuickAction(if (Charging.isElectric(v)) "Recargar" else "Repostar", if (Charging.isElectric(v)) Icons.Default.EvStation else Icons.Default.LocalGasStation, c.fuel, Modifier.weight(1f)) { tick(); onNavigateToAdd(vehicleId, InterventionKind.REPOSTAJE.key) }
                                    QuickAction("Kilómetros", Icons.Default.Speed, MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { tick(); panel = Panel.KM }
                                    QuickAction("Aparcar", Icons.Default.LocalParking, c.forCategory("Trámites"), Modifier.weight(1f)) { startParking() }
                                    QuickAction("Calcular", Icons.Default.Calculate, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f)) { tick(); onNavigateToCalculator(vehicleId) }
                                    QuickAction("Papeles", Icons.Default.Folder, c.forCategory("Otros"), Modifier.weight(1f)) { tick(); onNavigateToDocuments(vehicleId) }
                                }
                            }
                            DashboardModule.SUMMARY -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                SummaryModule(v, expenses, intervals)
                                if (racing) RaceDetails(v, listOf(v), expenses, intervals, remember(expenses) { System.currentTimeMillis() }, quiet = true)
                            }
                            DashboardModule.RECENT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Últimos registros", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { tick(); onNavigateToRecent(vehicleId) }) { Text("Ver todos") }
                                }
                                latest.forEach { e -> ExpenseRow(e, false, 0f, { onNavigateToEditExpense(vehicleId, e.category, e.id) }, { onNavigateToRecent(vehicleId) }) }
                            }
                            DashboardModule.INFO_PARKING -> ParkingModule(v, locating, onPark = ::startParking) { viewModel.updateVehicle(Parking.release(context, v)); triggerVibration(context, prefs) }
                            DashboardModule.SPECS -> VehicleSpecsCard(v, onSave = { viewModel.updateVehicle(it) })
                            DashboardModule.DOCS -> DocsModule(documents, expenses, onAll = { onNavigateToDocuments(vehicleId) }) { viewing = it }
                            DashboardModule.INTERVALS -> Card(onClick = { onNavigateToSettingsIntervals(vehicleId) }, modifier = Modifier.fillMaxWidth()) {
                                ActionRow("Personalizar atenciones", "Cada cuánto toca cada mantenimiento", Icons.Default.SettingsSuggest) { onNavigateToSettingsIntervals(vehicleId) }
                            }
                            DashboardModule.EXPENSES -> ExpenseHistory(
                                expenses, historyView, selectedIds, onView = { historyView = it; PrefsStore.put(context, PrefKeys.HISTORY_VIEW, it.name); tick() },
                                onClick = { e -> if (selectedIds.isNotEmpty()) { toggle(e); tick() } else onNavigateToEditExpense(vehicleId, e.category, e.id) },
                                onLongClick = { e -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); toggle(e) }
                            )
                        }
                    }
                }
            }
        }

        QuickPanel(panel == Panel.ADD, "¿Qué quieres apuntar?", { panel = null }) {
            val recent = remember(expenses) { expenses.take(30).groupingBy { InterventionKind.of(it) }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
            AddMenu(recent, electric = Charging.isElectric(v)) { k -> panel = null; tick(); onNavigateToAdd(vehicleId, k.key) }
        }
        QuickPanel(panel == Panel.KM, "Actualizar kilómetros", { panel = null }) {
            KmForm(v) { km -> viewModel.updateVehicle(v.copy(currentKm = km)); triggerVibration(context, prefs); panel = null }
        }
        QuickPanel(panel == Panel.PARK, "He aparcado aquí", { panel = null }) {
            ParkingForm { minutes ->
                panel = null; locating = true
                scope.launch {
                    val loc = Parking.locate(context); locating = false
                    val message = if (loc == null) "No se pudo obtener la ubicación GPS" else Parking.park(context, v, loc.latitude, loc.longitude, minutes).let { (parked, m) -> viewModel.updateVehicle(parked); triggerVibration(context, prefs); m }
                    Toast.makeText(context, I18n.tr(message), Toast.LENGTH_LONG).show()
                }
            }
        }
        viewing?.let { AttachmentViewer(it) { viewing = null } }
    }
}

/** Cabecera: el holograma grande del coche con su nombre, matrícula y kilómetros. */
@Composable
internal fun VehicleHero(v: Vehicle, onHologram: () -> Unit, onKm: () -> Unit) {
    val prefs = LocalUserPrefs.current; val shape = RoundedCornerShape(26.dp)
    val tint = remember(v.colorHex) { parseHoloColor(v.colorHex) ?: HoloCyan }
    Box(Modifier.fillMaxWidth().height(290.dp).clip(shape).background(HoloBackground).border(1.dp, tint.copy(alpha = 0.35f), shape).clickable(onClickLabel = tr("Abrir vista holográfica"), onClick = onHologram)) {
        VehicleHologram(v, tint, Modifier.fillMaxSize().padding(bottom = 52.dp), interactive = false)
        Row(Modifier.align(Alignment.TopEnd).padding(12.dp).background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ViewInAr, null, tint = tint, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Holograma", color = Color.White, style = MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))).padding(16.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(v.brand, v.model).joinToString(" "), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(v.licensePlate, v.modelYear?.toString(), fuelTypeLabel(v.fuelType).takeIf { !v.fuelType.isNullOrBlank() }, v.horsepower?.let { "$it CV" }).joinToString(" · "), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(onClick = onKm, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f), contentColor = Color.White) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDistance(v.currentKm ?: 0, prefs), fontWeight = FontWeight.Bold); Spacer(Modifier.width(6.dp)); Icon(Icons.Default.Edit, tr("Actualizar kilómetros"), Modifier.size(14.dp))
                }
            }
        }
    }
}

/** Lo que importa de un vistazo: lo próximo, el gasto del mes, el consumo y el coste por kilómetro. */
@Composable
private fun SummaryModule(v: Vehicle, expenses: List<Expense>, intervals: List<com.carlosalarcongu.nextdrive.data.ServiceInterval>) {
    val prefs = LocalUserPrefs.current; val now = remember(expenses) { System.currentTimeMillis() }
    val next = remember(v, expenses, intervals) { UpcomingEngine.all(listOf(v), expenses, intervals, now).filter { it.dateMillis != null }.minByOrNull { it.dateMillis!! } }
    val monthStart = remember(now) { Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis }
    val past = expenses.filter { it.dateMillis <= now }
    val kpis = remember(expenses) { StatsEngine.kpis(past, StatsPeriod.ALL, now) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        next?.let { e ->
            val days = UpcomingEngine.daysBetween(now, e.dateMillis!!)
            val color = LocalCategoryColors.current.forCategory(e.kind.category)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.16f)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(e.kind.icon(), null, tint = color, modifier = Modifier.size(30.dp)); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (e.estimated) "Lo próximo (estimado)" else "Lo próximo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(e.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(when { days < 0 -> "Pendiente"; days == 0 -> "Hoy"; days == 1 -> "Mañana"; else -> "En $days días" }, fontWeight = FontWeight.Bold)
                    Text(formatDate(e.dateMillis, prefs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Este mes", formatMoney(past.filter { it.dateMillis >= monthStart }.sumOf { it.totalCost }, prefs), Icons.Default.CalendarMonth, Modifier.weight(1f))
            StatTile("Consumo medio", kpis.averageConsumption?.let { formatConsumption(it, prefs) } ?: kpis.chargeConsumption?.let { formatChargeConsumption(it, prefs) } ?: "—", if (Charging.isElectric(v)) Icons.Default.Bolt else Icons.Default.WaterDrop, Modifier.weight(1f))
        }
        // Un híbrido enchufable gasta de las dos cosas
        if (kpis.averageConsumption != null && kpis.chargeConsumption != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Consumo eléctrico", formatChargeConsumption(kpis.chargeConsumption, prefs), Icons.Default.Bolt, Modifier.weight(1f))
            StatTile("Precio del kWh", kpis.chargePrice?.let { formatUnitPrice(it, prefs, "kWh") } ?: "—", Icons.Default.EvStation, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Coste por ${prefs.distUnit}", kpis.costPerKm?.let { formatUnitPrice(it, prefs, prefs.distUnit) } ?: "—", Icons.Default.Route, Modifier.weight(1f))
            StatTile("Total gastado", formatMoney(kpis.total, prefs), Icons.Default.Savings, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ParkingModule(v: Vehicle, locating: Boolean, onPark: () -> Unit, onRelease: () -> Unit) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val parked = v.parkingLat != null && v.parkingLon != null
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { Icon(Icons.Default.LocalParking, null, tint = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (locating) "Buscando tu posición…" else if (parked) "Vehículo Aparcado" else "¿Dónde lo has dejado?", fontWeight = FontWeight.Bold)
                    if (parked) v.parkingTimeMillis?.let { t ->
                        val over = t < System.currentTimeMillis()
                        Text(if (over) "El tique caducó a las ${formatTime(t)}" else "Ticket hasta las ${formatTime(t)}", style = MaterialTheme.typography.bodySmall, color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Text("Guarda la posición y, si quieres, un aviso antes de que caduque el tique", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (locating) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            }
            if (parked) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRelease, modifier = Modifier.weight(1f)) { Text("Liberar") }
                Button(onClick = { walkToCar(context, v) }, modifier = Modifier.weight(1f)) { Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null); Spacer(Modifier.width(8.dp)); Text("Ir al coche") }
            } else FilledTonalButton(onClick = onPark, enabled = !locating, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.LocationOn, null); Spacer(Modifier.width(8.dp)); Text("He aparcado aquí") }
        }
    }
}

/** Ruta a pie con Google Maps o, si no está, con la app de mapas que haya. */
internal fun walkToCar(context: Context, v: Vehicle) {
    val at = "${v.parkingLat},${v.parkingLon}"
    val maps = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$at&mode=w")).setPackage("com.google.android.apps.maps")
    runCatching { context.startActivity(maps) }.recoverCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$at?q=$at"))) }
        .onFailure { Toast.makeText(context, I18n.tr("No hay ninguna app de mapas"), Toast.LENGTH_SHORT).show() }
}

/** Los últimos papeles y tickets, en grande y deslizables. */
@Composable
private fun DocsModule(documents: List<Document>, expenses: List<Expense>, onAll: () -> Unit, onOpen: (Attachment) -> Unit) {
    val tickets = expenses.flatMap { attachmentsOf(it) }
    val total = documents.size + tickets.size
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Documentos y tickets", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onAll) { Text(if (total == 0) "Añadir" else "Ver todos ($total)") }
        }
        if (total == 0) Text("Guarda aquí el permiso, el seguro o la ITV. Los tickets que escanees también aparecerán.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else AttachmentStrip((documents.map { it.asAttachment() } + tickets).take(12), onOpen, big = true)
    }
}

internal fun Document.asAttachment() = Attachment(uriString, name, mimeType)
