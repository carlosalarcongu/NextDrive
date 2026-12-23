package com.carlosalarcongu.nextdrive.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Expense
import java.util.Locale

/** Convierte lo escrito por el usuario ("1,589", "56.3 ") en número, o null. */
internal fun parseUserDecimal(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRepostajeScreen(vehicleId: Long, expenseId: Long? = null, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit, scanner: suspend (android.content.Context, android.net.Uri) -> ScanResult = ReceiptScanner::scan) {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val expenseToEdit by if (expenseId != null) viewModel.getExpenseById(expenseId).collectAsState(null) else remember { mutableStateOf(null) }
    val vehicle by viewModel.getVehicleById(vehicleId).collectAsState(null)
    var isInitialized by remember { mutableStateOf(false) }

    var title by remember { mutableStateOf("Repostaje") }
    var pricePerLiter by remember { mutableStateOf("") }
    var liters by remember { mutableStateOf("") }
    var totalCost by remember { mutableStateOf("") }
    var odometer by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var attachments by remember { mutableStateOf(listOf<String>()) }

    // Recarga o combustible: lo decide el coche; en un híbrido enchufable, quien apunta
    val past by viewModel.getExpensesForVehicle(vehicleId).collectAsState(emptyList())
    var chargeChoice by remember { mutableStateOf<Boolean?>(null) }
    val charge = chargeChoice ?: expenseToEdit?.let(Charging::isCharge) ?: Charging.isElectric(vehicle)
    val plugIn = Charging.isPlugIn(vehicle)
    var placeChoice by remember { mutableStateOf<ChargePlace?>(null) }
    val place = placeChoice ?: if (expenseToEdit != null) Charging.placeOf(expenseToEdit!!) else past.firstOrNull(Charging::isCharge)?.let(Charging::placeOf) ?: ChargePlace.HOME
    // Precio puesto por la app (el de la última vez en ese sitio): se cambia solo mientras nadie lo toque
    var suggestedPrice by remember { mutableStateOf("") }
    val gallons = prefs.isGallons && !charge // los kWh son kWh en todas partes

    fun volumeText(l: Double?): String = l?.let { if (gallons) "%.2f".format(Locale.US, litersToUnit(it, prefs)) else it.toString() } ?: ""
    fun priceText(p: Double?): String = p?.let { if (gallons) "%.3f".format(Locale.US, literPriceToUnit(it, prefs)) else it.toString() } ?: ""

    LaunchedEffect(expenseToEdit) {
        val e = expenseToEdit
        if (e != null && !isInitialized) {
            title = e.title
            // `charge` todavía puede ser de antes de cargar el registro: se mira en él
            val asIs = Charging.isCharge(e)
            pricePerLiter = if (asIs) e.pricePerLiter?.toString() ?: "" else priceText(e.pricePerLiter)
            liters = if (asIs) e.liters?.toString() ?: "" else volumeText(e.liters)
            totalCost = e.totalCost.toString()
            odometer = kmInput(e.registeredKm, prefs)
            dateMillis = e.dateMillis
            attachments = e.attachedDocumentsUris?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            isInitialized = true
        }
    }

    LaunchedEffect(charge) {
        if (expenseId == null && title in listOf("Repostaje", "Recarga")) title = if (charge) "Recarga" else "Repostaje"
    }
    fun switchTo(electric: Boolean) {
        if (electric == charge) return
        chargeChoice = electric; liters = ""; pricePerLiter = ""; suggestedPrice = "" // litros y kWh no se convierten entre sí
    }

    fun applyScan(r: ScanResult) {
        val d = r.data
        if (plugIn && d.isFuelReceipt) switchTo(d.isCharge)
        val electric = if (plugIn && d.isFuelReceipt) d.isCharge else charge
        // Un tique de gasolina en un eléctrico (o al revés) solo sirve para el importe y la fecha
        if (d.isCharge == electric) {
            d.liters?.let { liters = "%.2f".format(Locale.US, if (electric) it else litersToUnit(it, prefs)) }
            d.pricePerLiter?.let { pricePerLiter = "%.3f".format(Locale.US, if (electric) it else literPriceToUnit(it, prefs)) }
            if (electric && !d.isEmpty) placeChoice = ChargePlace.PUBLIC
        }
        d.total?.let { totalCost = "%.2f".format(Locale.US, it) }
        d.dateMillis?.let { dateMillis = it }
        val name = listOfNotNull(if (electric) "Recarga" else "Repostaje", d.station).joinToString(" ")
        if (!d.isEmpty) title = if (d.fuelProduct != null) "$name · ${d.fuelProduct}" else name
        r.savedImageUri?.let { attachments = attachments + it }
    }

    // Lógica omnidireccional: con dos valores cualesquiera se calcula el tercero
    fun onPrice(text: String) {
        pricePerLiter = text.replace(",", ".")
        val p = parseUserDecimal(pricePerLiter); val l = parseUserDecimal(liters); val t = parseUserDecimal(totalCost)
        if (p != null && l != null) totalCost = "%.2f".format(Locale.US, p * l)
        else if (p != null && t != null && p > 0) liters = "%.2f".format(Locale.US, t / p)
    }
    fun onLiters(text: String) {
        liters = text.replace(",", ".")
        val l = parseUserDecimal(liters); val p = parseUserDecimal(pricePerLiter); val t = parseUserDecimal(totalCost)
        if (l != null && p != null) totalCost = "%.2f".format(Locale.US, p * l)
        else if (l != null && t != null && l > 0) pricePerLiter = "%.3f".format(Locale.US, t / l)
    }
    fun onTotal(text: String) {
        totalCost = text.replace(",", ".")
        val t = parseUserDecimal(totalCost); val l = parseUserDecimal(liters); val p = parseUserDecimal(pricePerLiter)
        if (t != null && l != null && l > 0) pricePerLiter = "%.3f".format(Locale.US, t / l)
        else if (t != null && p != null && p > 0) liters = "%.2f".format(Locale.US, t / p)
    }
    // Botón de importe rápido: el precio por litro manda; si no lo hay, solo se fija el total
    fun quickAmount(euros: Int) {
        totalCost = "%.2f".format(Locale.US, euros.toDouble())
        val p = parseUserDecimal(pricePerLiter)
        if (p != null && p > 0) liters = "%.2f".format(Locale.US, euros / p)
        else parseUserDecimal(liters)?.takeIf { it > 0 }?.let { pricePerLiter = "%.3f".format(Locale.US, euros / it) }
    }

    fun save() {
        val t = parseUserDecimal(totalCost)
        val km = parseKm(odometer, prefs, expenseToEdit?.registeredKm)
        when {
            title.isBlank() || t == null || t < 0 || (t == 0.0 && !(charge && (parseUserDecimal(liters) ?: 0.0) > 0)) -> Toast.makeText(context, I18n.tr("Indica al menos el coste total"), Toast.LENGTH_SHORT).show()
            else -> {
                // Al editar se conservan el resto de campos del gasto (comentarios, grupo…)
                val base = expenseToEdit ?: Expense(vehicleId = vehicleId, title = "", dateMillis = dateMillis, totalCost = t, category = "Repostaje", iconName = "Gasolinera")
                val exp = base.copy(
                    id = expenseId ?: 0, title = title.trim(), dateMillis = dateMillis, totalCost = t,
                    // Un valor sin tocar se guarda tal cual estaba, sin error de redondeo
                    pricePerLiter = if (expenseToEdit != null && pricePerLiter == priceText(expenseToEdit?.pricePerLiter)) expenseToEdit?.pricePerLiter else parseUserDecimal(pricePerLiter)?.let { if (charge) it else unitPriceToLiter(it, prefs) },
                    liters = if (expenseToEdit != null && liters == volumeText(expenseToEdit?.liters)) expenseToEdit?.liters else parseUserDecimal(liters)?.let { if (charge) it else unitToLiters(it, prefs) },
                    registeredKm = km,
                    details = if (charge) Charging.details(place) else base.details?.takeIf { !Charging.isCharge(base) },
                    attachedDocumentsUris = attachments.joinToString(",").ifBlank { null }
                )
                if (expenseId == null) viewModel.addExpense(exp) else viewModel.updateExpense(exp)
                // El odómetro del repostaje actualiza los km del vehículo si son más recientes
                val v = vehicle
                if (km != null && v != null && km > (v.currentKm ?: 0)) viewModel.updateVehicle(v.copy(currentKm = km))
                onNavigateBack()
            }
        }
    }

    LaunchedEffect(charge, place, past) {
        if (expenseId != null || pricePerLiter != suggestedPrice) return@LaunchedEffect
        val next = if (charge && place != null) Charging.lastPrice(past, place)?.toString() ?: "" else ""
        if (next == suggestedPrice) return@LaunchedEffect
        suggestedPrice = next
        // El total calculado con la tarifa anterior ya no vale
        if (next.isNotEmpty()) onPrice(next) else { pricePerLiter = ""; if (liters.isNotBlank()) totalCost = "" }
    }

    val accent = LocalCategoryColors.current.fuel
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    val docLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { runCatching { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }; attachments = attachments + it.toString() }
    }
    // Capacidad aproximada del depósito según el modelo ("45 L"); desconocida en motos y eléctricos
    val tank = remember(vehicle) {
        vehicle?.let { v -> VehicleSpecsEngine.fuelTank(CarDesigns.designFor(v.brand, v.model, v.modelYear), v.fuelType)?.filter(Char::isDigit)?.toIntOrNull() }
    }

    Scaffold(
        bottomBar = { SaveBar(parseUserDecimal(totalCost)?.let { formatMoney(it, prefs) }, accent, ::save) },
        topBar = { NdTopBar(if (charge) "RECARGA" else "REPOSTAJE", onBack = onNavigateBack) }
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExpenseHero(
                color = accent, icon = if (charge) Icons.Default.EvStation else Icons.Default.LocalGasStation, title = if (charge) "Recarga" else "Repostaje", vehicleName = vehicle?.let { holoDisplayName(it) } ?: "",
                amount = totalCost, amountLabel = "Coste total (${prefs.currencySymbol})", onAmount = ::onTotal
            ) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (if (charge) listOf(5, 10, 20, 30) else listOf(20, 30, 50, 70)).forEach { euros ->
                        Surface(
                            onClick = { quickAmount(euros) }, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.2f), contentColor = Color.White,
                            modifier = Modifier.weight(1f)
                        ) { Text(if (prefs.currencySymbol == "$") "$$euros" else "$euros €", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(vertical = 10.dp)) }
                    }
                }
            }

            if (plugIn) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !charge, onClick = { switchTo(false) }, modifier = Modifier.weight(1f), leadingIcon = { Icon(Icons.Default.LocalGasStation, null) }, label = { Text("Combustible") })
                FilterChip(selected = charge, onClick = { switchTo(true) }, modifier = Modifier.weight(1f), leadingIcon = { Icon(Icons.Default.EvStation, null) }, label = { Text("Electricidad") })
            }

            ReceiptScanCard(onResult = ::applyScan, scanner = scanner)

            FormSection(if (charge) "Electricidad" else "Combustible", if (charge) Icons.Default.EvStation else Icons.Default.LocalGasStation, accent) {
                if (charge) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChargePlace.entries.forEach { p ->
                        FilterChip(selected = place == p, onClick = { placeChoice = p }, modifier = Modifier.weight(1f), label = { Text(p.label, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TankGauge((parseUserDecimal(liters) ?: 0.0).let { if (charge) it else unitToLiters(it, prefs) }, tank.takeIf { !charge }, accent, battery = charge)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = liters, onValueChange = ::onLiters, label = { Text(if (charge) "Energía (kWh)" else if (prefs.isGallons) "Cantidad (galones)" else "Cantidad (litros)") }, leadingIcon = { Icon(if (charge) Icons.Default.Bolt else Icons.Default.WaterDrop, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pricePerLiter, onValueChange = ::onPrice, label = { Text(if (charge) "Precio del kWh" else if (prefs.isGallons) "Precio por galón" else "Precio por litro") }, suffix = { Text("${prefs.currencySymbol}/${if (charge) "kWh" else prefs.volUnit}") }, leadingIcon = { Icon(Icons.Default.Euro, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Text(if (charge) "Con dos datos cualesquiera se calcula el tercero. Si fue gratis, pon 0 en el total." else "Con dos datos cualesquiera se calcula el tercero", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            FormSection("Cuándo y dónde", Icons.Default.Place, accent) {
                DateStrip(dateMillis, prefs, allowFuture = false) { dateMillis = it }
                OutlinedTextField(
                    value = odometer, onValueChange = { odometer = it.filter { c -> c.isDigit() }.take(7) },
                    label = { Text("Odómetro (${prefs.distUnit})") }, leadingIcon = { Icon(Icons.Default.Speed, null) },
                    placeholder = { vehicle?.currentKm?.let { Text(kmInput(it, prefs)) } },
                    supportingText = { Text("Para calcular el consumo") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre (Ej: Repostaje Repsol)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }

            AttachmentsSection(attachments, accent, onAdd = { docLauncher.launch(arrayOf("application/pdf", "image/*")) }, onOpen = { viewing = it }) { attachments = attachments - it }
        }
    }
    viewing?.let { AttachmentViewer(it) { viewing = null } }
}
