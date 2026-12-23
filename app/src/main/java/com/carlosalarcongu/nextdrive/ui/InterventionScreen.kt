package com.carlosalarcongu.nextdrive.ui

import android.app.DatePickerDialog
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.ServiceDef
import java.util.Calendar
import java.util.Locale

/** Icono de cada tipo de intervención. */
fun InterventionKind.icon(): ImageVector = when (this) {
    InterventionKind.REPOSTAJE -> Icons.Default.LocalGasStation
    InterventionKind.REVISION -> Icons.Default.Handyman
    InterventionKind.REPARACION -> Icons.Default.Build
    InterventionKind.AVERIA -> Icons.Default.CarCrash
    InterventionKind.ITV -> Icons.Default.FactCheck
    InterventionKind.CONTROL -> Icons.Default.Checklist
    InterventionKind.SEGURO -> Icons.Default.Shield
    InterventionKind.IMPUESTO -> Icons.Default.AccountBalance
    InterventionKind.MULTA -> Icons.Default.Gavel
    InterventionKind.PEAJE -> Icons.Default.Toll
    InterventionKind.PARKING -> Icons.Default.LocalParking
    InterventionKind.LAVADO -> Icons.Default.LocalCarWash
    InterventionKind.OTRO -> Icons.Default.Receipt
}

/** Selector de tipo de intervención (todas salvo el repostaje, que tiene su propio formulario). */
@Composable
fun InterventionKindGrid(onPick: (InterventionKind) -> Unit, modifier: Modifier = Modifier, includeRefuel: Boolean = false, electric: Boolean = false) {
    val kinds = InterventionKind.selectable.filter { includeRefuel || it != InterventionKind.REPOSTAJE }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), modifier = modifier, contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // El repostaje es lo más frecuente: ocupa toda la fila
        items(kinds, span = { k -> GridItemSpan(if (k == InterventionKind.REPOSTAJE) maxLineSpan else 1) }) { k ->
            KindTile(k, LocalCategoryColors.current.forCategory(k.category), wide = k == InterventionKind.REPOSTAJE, electric = electric && k == InterventionKind.REPOSTAJE) { onPick(k) }
        }
    }
}

/**
 * Formulario único para revisiones, reparaciones, averías, ITV, controles y trámites.
 * Muestra solo los campos que tienen sentido para el tipo elegido.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InterventionScreen(
    vehicleId: Long,
    expenseId: Long? = null,
    initialKind: InterventionKind? = null,
    prefillTitle: String? = null,
    viewModel: NextDriveViewModel,
    onNavigateBack: () -> Unit,
    onPickRefuel: () -> Unit = {},
    scanner: suspend (android.content.Context, android.net.Uri) -> ScanResult = ReceiptScanner::scan
) {
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val expenseToEdit by if (expenseId != null) viewModel.getExpenseById(expenseId).collectAsState(null) else remember { mutableStateOf(null) }
    val vehicle by viewModel.getVehicleById(vehicleId).collectAsState(null)
    val customIntervals by viewModel.getServiceIntervalsForVehicle(vehicleId).collectAsState(initial = emptyList())
    val custom = remember(customIntervals) { customIntervals.associate { it.serviceName to ServiceDef(it.serviceName, it.defaultKm, it.defaultMonths) } }

    // Un servicio pendiente ("Aceite con filtro") abre directamente una revisión con ese servicio marcado
    val prefillKind = prefillTitle?.let { t -> if (InterventionKind.REVISION.items.any { it.equals(t, true) }) InterventionKind.REVISION else null }
    var kind by remember { mutableStateOf(initialKind ?: prefillKind) }
    var title by remember { mutableStateOf("") }
    var titleEdited by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf(prefillTitle?.let { t -> InterventionKind.REVISION.items.filter { it.equals(t, true) } } ?: emptyList()) }
    var itvResult by remember { mutableStateOf<String?>(null) }
    var towTruck by remember { mutableStateOf(false) }
    var resolved by remember { mutableStateOf(true) }
    var warranty by remember { mutableStateOf(false) }
    var reference by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var cost by remember { mutableStateOf("") }
    var itemized by remember { mutableStateOf(false) }
    var labor by remember { mutableStateOf("") }
    var parts by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var uris by remember { mutableStateOf(listOf<String>()) }
    var remind by remember { mutableStateOf(false) }
    var remindKm by remember { mutableStateOf("") }
    var remindMonths by remember { mutableStateOf("") }
    var initDone by remember { mutableStateOf(false) }
    var reminderTouched by remember { mutableStateOf(false) }

    LaunchedEffect(vehicle, expenseToEdit) {
        if (initDone || vehicle == null || (expenseId != null && expenseToEdit == null)) return@LaunchedEffect
        val e = expenseToEdit
        if (e != null) {
            val d = InterventionDetails.parse(e.details)
            kind = InterventionKind.of(e)
            title = e.title; titleEdited = true
            items = d.items; itvResult = d.itvResult; towTruck = d.towTruck; resolved = d.resolved; warranty = d.underWarranty
            reference = d.reference ?: ""
            place = e.workshop ?: ""
            km = kmInput(e.registeredKm, prefs)
            dateMillis = e.dateMillis
            cost = if (e.totalCost != 0.0 || kind?.costRequired == true) "%.2f".format(Locale.US, e.totalCost) else ""
            itemized = e.isItemized
            labor = e.laborCost?.let { "%.2f".format(Locale.US, it) } ?: ""
            parts = e.partsCost?.let { "%.2f".format(Locale.US, it) } ?: ""
            notes = e.comment ?: ""
            uris = e.attachedDocumentsUris?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            remind = e.hasReminder; reminderTouched = true
            remindKm = e.reminderKm?.let { kmInput((it - (e.registeredKm ?: 0)).coerceAtLeast(0), prefs) } ?: ""
            remindMonths = e.reminderTimePeriod?.toString() ?: ""
        } else {
            km = kmInput(vehicle?.currentKm, prefs)
        }
        initDone = true
    }

    // Título y aviso sugeridos mientras el usuario no los toque
    LaunchedEffect(kind, items, itvResult) {
        val k = kind ?: return@LaunchedEffect
        val d = InterventionDetails(items = items, itvResult = itvResult)
        if (!titleEdited) title = Interventions.defaultTitle(k, d)
        if (!reminderTouched) {
            if (k == InterventionKind.ITV) {
                remind = itvResult != null
                remindKm = ""
                remindMonths = itvResult?.let { r ->
                    val next = Interventions.nextItvMillis(dateMillis, vehicle?.registrationYear, ItvResult.valueOf(r), vehicle?.type ?: "Turismo")
                    monthsBetween(dateMillis, next).toString()
                } ?: ""
            } else {
                val (rk, rm) = Interventions.defaultReminder(k, items, custom)
                remindKm = if (rk > 0) kmInput(rk, prefs) else ""
                remindMonths = if (rm > 0) rm.toString() else ""
                remind = k in setOf(InterventionKind.SEGURO, InterventionKind.IMPUESTO) || (k == InterventionKind.REVISION && items.isNotEmpty())
            }
        }
    }

    val docLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            uris = uris + it.toString()
        }
    }

    val k = kind
    val accent = LocalCategoryColors.current.forCategory(k?.category ?: "Otros")
    val shownTotal = if (itemized) Interventions.totalCost(null, parseUserDecimal(labor), parseUserDecimal(parts)) else parseUserDecimal(cost)

    fun save() {
        if (k == null) return
        // Los km solo se guardan si el tipo los muestra (un seguro o una multa no los llevan)
        val kmVal = parseKm(km, prefs, expenseToEdit?.registeredKm ?: vehicle?.currentKm)?.takeIf { k.kmRequired || k == InterventionKind.CONTROL }
        val typed = parseUserDecimal(cost)
        val total = if (itemized) Interventions.totalCost(null, parseUserDecimal(labor), parseUserDecimal(parts))
            else typed ?: if (!k.costRequired || (k == InterventionKind.REPARACION && warranty)) 0.0 else null
        val error = Interventions.validate(k, title, total, kmVal, itvResult)
        if (error != null) { Toast.makeText(context, I18n.tr(error), Toast.LENGTH_SHORT).show(); return }
        val rKm = parseKm(remindKm, prefs, expenseToEdit?.let { e -> e.reminderKm?.minus(e.registeredKm ?: 0) })?.takeIf { remind && it > 0 && kmVal != null && k.kmRequired }
        val rMonths = remindMonths.toIntOrNull()?.takeIf { remind && it > 0 }
        // La fecha fijada desde Próximos se conserva si aquí no se toca el aviso
        val kept = expenseToEdit?.takeIf { remind && it.hasReminder && it.dateMillis == dateMillis && remindMonths == (it.reminderTimePeriod?.toString() ?: "") }?.reminderDateMillis
        val targetDate = kept ?: rMonths?.let { Calendar.getInstance().apply { timeInMillis = dateMillis; add(Calendar.MONTH, it) }.timeInMillis }
        // Una avería sin reparar queda como pendiente desde ya
        val pendingNow = k == InterventionKind.AVERIA && !resolved
        val details = InterventionDetails(items, itvResult, towTruck, resolved, warranty, reference.ifBlank { null })
        val base = expenseToEdit ?: Expense(vehicleId = vehicleId, title = "", dateMillis = dateMillis, totalCost = 0.0, category = k.category)
        val exp = base.copy(
            id = expenseId ?: 0, title = title.trim(), dateMillis = dateMillis, totalCost = total ?: 0.0,
            category = k.category, iconName = k.key, workshop = place.ifBlank { null },
            comment = notes.ifBlank { null }, registeredKm = kmVal,
            isItemized = itemized, laborCost = if (itemized) parseUserDecimal(labor) else null, partsCost = if (itemized) parseUserDecimal(parts) else null,
            attachedDocumentsUris = uris.joinToString(",").ifBlank { null },
            hasReminder = rKm != null || targetDate != null || pendingNow,
            reminderType = if (rKm != null || targetDate != null) "AMBOS" else null,
            reminderKm = rKm?.let { kmVal!! + it },
            reminderDateMillis = targetDate ?: if (pendingNow) System.currentTimeMillis() else null,
            reminderTimePeriod = rMonths,
            details = details.toJson()
        )
        if (expenseId == null) viewModel.addExpense(exp) else viewModel.updateExpense(exp)
        val v = vehicle
        if (kmVal != null && v != null && kmVal > (v.currentKm ?: 0)) viewModel.updateVehicle(v.copy(currentKm = kmVal))
        onNavigateBack()
    }

    Scaffold(bottomBar = { if (k != null) SaveBar(shownTotal?.let { formatMoney(it, prefs) }, accent, ::save) }, topBar = {
        NdTopBar(
            title = k?.label?.uppercase() ?: "NUEVA INTERVENCIÓN",
            onBack = { if (k != null && expenseId == null && initialKind == null && prefillKind == null) kind = null else onNavigateBack() },
            actions = {
                if (expenseId != null) FloatingAction(Icons.Default.Delete, "Borrar", tint = MaterialTheme.colorScheme.error) { expenseToEdit?.let { viewModel.softDeleteExpense(it) }; onNavigateBack() }
            }
        )
    }) { padding ->
        if (k == null) {
            Column(Modifier.padding(padding).fillMaxSize()) {
                Text("¿Qué quieres registrar?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
                InterventionKindGrid(onPick = { if (it == InterventionKind.REPOSTAJE) onPickRefuel() else kind = it }, includeRefuel = true, electric = Charging.isElectric(vehicle), modifier = Modifier.weight(1f))
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExpenseHero(
                color = accent, icon = k.icon(), title = k.label, vehicleName = vehicle?.let { holoDisplayName(it) } ?: "",
                amount = if (itemized) formatMoney(shownTotal ?: 0.0, prefs) else cost,
                amountLabel = "Importe (${prefs.currencySymbol})" + if (k.costRequired && !(k == InterventionKind.REPARACION && warranty)) "*" else "",
                onAmount = if (itemized) null else { v -> cost = v },
                supporting = if (itemized) "Mano de obra y piezas" else if (!k.costRequired) "Opcional" else null,
                onChangeKind = if (expenseId == null && initialKind == null) { { kind = null } } else null
            )

            ReceiptScanCard(fuelMode = false, scanner = scanner, onResult = { r ->
                r.data.total?.let { cost = "%.2f".format(Locale.US, it); itemized = false }
                r.data.dateMillis?.let { dateMillis = it }
                r.data.station?.let { if (place.isBlank()) place = it }
                r.savedImageUri?.let { uris = uris + it }
            })

            if (k == InterventionKind.ITV) FormSection("Resultado", Icons.Default.FactCheck, accent) {
                ItvResultPicker(itvResult) { itvResult = it.name }
                itvResult?.let { r ->
                    val next = Interventions.nextItvMillis(dateMillis, vehicle?.registrationYear, ItvResult.valueOf(r), vehicle?.type ?: "Turismo")
                    Text(
                        (if (r == ItvResult.FAVORABLE.name) "Próxima ITV: " else "Debes volver antes del ") + formatDate(next, prefs),
                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = accent
                    )
                }
            }

            if (k.items.isNotEmpty()) FormSection(
                when (k) { InterventionKind.REVISION -> "¿Qué se ha hecho?"; InterventionKind.REPARACION -> "¿Qué se ha reparado?"; InterventionKind.AVERIA -> "¿Qué ha fallado?"; else -> "¿Qué has comprobado?" },
                k.icon(), accent
            ) {
                TileGrid(k.items, 3) { item, m ->
                    val on = item in items
                    ItemTile(serviceLabel(item), serviceIcon(item), on, accent, m) { items = if (on) items - item else if (k.multiItems) items + item else listOf(item) }
                }
            }

            if (k == InterventionKind.AVERIA || k == InterventionKind.REPARACION) FormSection("Situación", Icons.Default.Info, accent) {
                if (k == InterventionKind.AVERIA) {
                    SwitchRow("Hizo falta grúa o asistencia", checked = towTruck, icon = Icons.Default.LocalShipping) { towTruck = it }
                    SwitchRow("Ya está reparada", subtitle = if (resolved) null else "Quedará pendiente en Próximos", checked = resolved, icon = Icons.Default.CheckCircle) { resolved = it }
                }
                SwitchRow("En garantía", checked = warranty, icon = Icons.Default.VerifiedUser) { warranty = it }
            }

            FormSection("Cuándo y dónde", Icons.Default.Place, accent) {
                DateStrip(dateMillis, prefs, allowFuture = true) { dateMillis = it }
                if (k.kmRequired || k == InterventionKind.CONTROL) OutlinedTextField(
                    value = km, onValueChange = { km = it.filter(Char::isDigit).take(7) },
                    label = { Text((if (prefs.isMiles) "Millas" else "Kilómetros") + if (k.kmRequired) "*" else "") }, leadingIcon = { Icon(Icons.Default.Speed, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (k.placeLabel != null) OutlinedTextField(
                    value = place, onValueChange = { place = it }, label = { Text(k.placeLabel) }, leadingIcon = { Icon(Icons.Default.Storefront, null) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }

            // Taller: el importe de la cabecera pasa a ser la suma de mano de obra y piezas
            if (k == InterventionKind.REVISION || k == InterventionKind.REPARACION || k == InterventionKind.AVERIA) FormSection("Desglose", Icons.Default.Calculate, accent) {
                SwitchRow("Desglosar mano de obra y piezas", checked = itemized, icon = Icons.Default.Build) { itemized = it }
                if (itemized) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(labor, { labor = it }, label = { Text("Mano de obra (${prefs.currencySymbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(parts, { parts = it }, label = { Text("Piezas (${prefs.currencySymbol})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                }
            }

            FormSection("Detalles", Icons.Default.EditNote, accent) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it; titleEdited = true },
                    label = { Text("Nombre del registro") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (k in setOf(InterventionKind.SEGURO, InterventionKind.MULTA)) OutlinedTextField(
                    value = reference, onValueChange = { reference = it },
                    label = { Text(if (k == InterventionKind.SEGURO) "Nº de póliza" else "Nº de expediente") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(notes, { notes = it }, label = { Text(if (k == InterventionKind.AVERIA) "Qué pasó (síntomas, diagnóstico)" else "Observaciones") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
            }

            AttachmentsSection(uris, accent, onAdd = { docLauncher.launch(arrayOf("application/pdf", "image/*")) }, onOpen = { viewing = it }) { uris = uris - it }

            FormSection("Recordatorio", Icons.Default.NotificationsActive, accent) {
                SwitchRow(
                    if (k == InterventionKind.ITV) "Avisar de la próxima ITV" else if (k == InterventionKind.SEGURO || k == InterventionKind.IMPUESTO) "Avisar de la renovación" else "Avisar de la próxima vez",
                    checked = remind, icon = Icons.Default.NotificationsActive
                ) { remind = it; reminderTouched = true }
                if (remind) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (k.kmRequired) OutlinedTextField(
                        remindKm, { remindKm = it.filter(Char::isDigit); reminderTouched = true },
                        label = { Text("Dentro de (${prefs.distUnit})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        remindMonths, { remindMonths = it.filter(Char::isDigit); reminderTouched = true },
                        label = { Text("Dentro de (meses)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
    viewing?.let { AttachmentViewer(it) { viewing = null } }
}

private fun monthsBetween(from: Long, to: Long): Int {
    val a = Calendar.getInstance().apply { timeInMillis = from }
    val b = Calendar.getInstance().apply { timeInMillis = to }
    return (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 12 + (b.get(Calendar.MONTH) - a.get(Calendar.MONTH))
}
