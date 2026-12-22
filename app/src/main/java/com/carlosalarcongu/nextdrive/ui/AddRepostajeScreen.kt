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

    fun volumeText(l: Double?): String = l?.let { if (prefs.isGallons) "%.2f".format(Locale.US, litersToUnit(it, prefs)) else it.toString() } ?: ""
    fun priceText(p: Double?): String = p?.let { if (prefs.isGallons) "%.3f".format(Locale.US, literPriceToUnit(it, prefs)) else it.toString() } ?: ""

    LaunchedEffect(expenseToEdit) {
        val e = expenseToEdit
        if (e != null && !isInitialized) {
            title = e.title
            pricePerLiter = priceText(e.pricePerLiter)
            liters = volumeText(e.liters)
            totalCost = e.totalCost.toString()
            odometer = kmInput(e.registeredKm, prefs)
            dateMillis = e.dateMillis
            attachments = e.attachedDocumentsUris?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            isInitialized = true
        }
    }

    fun applyScan(r: ScanResult) {
        val d = r.data
        d.liters?.let { liters = "%.2f".format(Locale.US, litersToUnit(it, prefs)) }
        d.pricePerLiter?.let { pricePerLiter = "%.3f".format(Locale.US, literPriceToUnit(it, prefs)) }
        d.total?.let { totalCost = "%.2f".format(Locale.US, it) }
        d.dateMillis?.let { dateMillis = it }
        val name = listOfNotNull("Repostaje", d.station).joinToString(" ")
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
            title.isBlank() || t == null || t <= 0 -> Toast.makeText(context, I18n.tr("Indica al menos el coste total"), Toast.LENGTH_SHORT).show()
            else -> {
                // Al editar se conservan el resto de campos del gasto (comentarios, grupo…)
                val base = expenseToEdit ?: Expense(vehicleId = vehicleId, title = "", dateMillis = dateMillis, totalCost = t, category = "Repostaje", iconName = "Gasolinera")
                val exp = base.copy(
                    id = expenseId ?: 0, title = title.trim(), dateMillis = dateMillis, totalCost = t,
                    // Un valor sin tocar se guarda tal cual estaba, sin error de redondeo
                    pricePerLiter = if (expenseToEdit != null && pricePerLiter == priceText(expenseToEdit?.pricePerLiter)) expenseToEdit?.pricePerLiter else parseUserDecimal(pricePerLiter)?.let { unitPriceToLiter(it, prefs) },
                    liters = if (expenseToEdit != null && liters == volumeText(expenseToEdit?.liters)) expenseToEdit?.liters else parseUserDecimal(liters)?.let { unitToLiters(it, prefs) },
                    registeredKm = km,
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

    val accent = LocalCategoryColors.current.fuel
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    val docLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { runCatching { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }; attachments = attachments + it.toString() }
    }
    // Capacidad aproximada del depósito según el modelo ("45 L"); desconocida en motos y eléctricos
    val tank = remember(vehicle) {
        vehicle?.let { v -> VehicleSpecsEngine.fuelTank(CarDesigns.designFor(v.brand, v.model, v.year), v.fuelType)?.filter(Char::isDigit)?.toIntOrNull() }
    }

    Scaffold(
        bottomBar = { SaveBar(parseUserDecimal(totalCost)?.let { formatMoney(it, prefs) }, accent, ::save) },
        topBar = { NdTopBar("REPOSTAJE", onBack = onNavigateBack) }
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExpenseHero(
                color = accent, icon = Icons.Default.LocalGasStation, title = "Repostaje", vehicleName = vehicle?.let { holoDisplayName(it) } ?: "",
                amount = totalCost, amountLabel = "Coste total (${prefs.currencySymbol})", onAmount = ::onTotal
            ) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20, 30, 50, 70).forEach { euros ->
                        Surface(
                            onClick = { quickAmount(euros) }, shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.2f), contentColor = Color.White,
                            modifier = Modifier.weight(1f)
                        ) { Text(if (prefs.currencySymbol == "$") "$$euros" else "$euros €", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(vertical = 10.dp)) }
                    }
                }
            }

            ReceiptScanCard(onResult = ::applyScan, scanner = scanner)

            FormSection("Combustible", Icons.Default.LocalGasStation, accent) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TankGauge(unitToLiters(parseUserDecimal(liters) ?: 0.0, prefs), tank, accent)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = liters, onValueChange = ::onLiters, label = { Text(if (prefs.isGallons) "Cantidad (galones)" else "Cantidad (litros)") }, leadingIcon = { Icon(Icons.Default.WaterDrop, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pricePerLiter, onValueChange = ::onPrice, label = { Text(if (prefs.isGallons) "Precio por galón" else "Precio por litro") }, suffix = { Text("${prefs.currencySymbol}/${prefs.volUnit}") }, leadingIcon = { Icon(Icons.Default.Euro, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Text("Con dos datos cualesquiera se calcula el tercero", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
