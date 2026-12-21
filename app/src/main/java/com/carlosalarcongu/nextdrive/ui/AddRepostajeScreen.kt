package com.carlosalarcongu.nextdrive.ui

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Expense
import java.util.Calendar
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

    LaunchedEffect(expenseToEdit) {
        val e = expenseToEdit
        if (e != null && !isInitialized) {
            title = e.title
            pricePerLiter = e.pricePerLiter?.toString() ?: ""
            liters = e.liters?.toString() ?: ""
            totalCost = e.totalCost.toString()
            odometer = e.registeredKm?.toString() ?: ""
            dateMillis = e.dateMillis
            attachments = e.attachedDocumentsUris?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            isInitialized = true
        }
    }

    fun applyScan(r: ScanResult) {
        val d = r.data
        d.liters?.let { liters = "%.2f".format(Locale.US, it) }
        d.pricePerLiter?.let { pricePerLiter = "%.3f".format(Locale.US, it) }
        d.total?.let { totalCost = "%.2f".format(Locale.US, it) }
        d.dateMillis?.let { dateMillis = it }
        val name = listOfNotNull("Repostaje", d.station).joinToString(" ")
        title = if (d.fuelProduct != null) "$name · ${d.fuelProduct}" else name
        r.savedImageUri?.let { attachments = attachments + it }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("REPOSTAJE") }, navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } }, windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)) }) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ReceiptScanCard(onResult = ::applyScan, scanner = scanner)

            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre (Ej: Repostaje Repsol)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = formatDate(dateMillis, prefs), onValueChange = {}, readOnly = true,
                    label = { Text("Fecha") },
                    trailingIcon = {
                        IconButton(onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
                            DatePickerDialog(context, { _, y, m, d ->
                                cal.set(y, m, d); dateMillis = cal.timeInMillis.coerceAtMost(System.currentTimeMillis())
                            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
                                datePicker.maxDate = System.currentTimeMillis()
                            }.show()
                        }) { Icon(Icons.Default.CalendarMonth, "Cambiar fecha") }
                    },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = odometer, onValueChange = { odometer = it.filter { c -> c.isDigit() }.take(7) },
                    label = { Text("Odómetro (${prefs.distUnit})") },
                    placeholder = { vehicle?.currentKm?.let { Text("$it") } },
                    supportingText = { Text("Para calcular el consumo") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Lógica omnidireccional: con dos valores cualesquiera se calcula el tercero
            OutlinedTextField(value = pricePerLiter, onValueChange = {
                pricePerLiter = it.replace(",", ".")
                val p = parseUserDecimal(pricePerLiter); val l = parseUserDecimal(liters); val t = parseUserDecimal(totalCost)
                if (p != null && l != null) totalCost = "%.2f".format(Locale.US, p * l)
                else if (p != null && t != null && p > 0) liters = "%.2f".format(Locale.US, t / p)
            }, label = { Text("Precio por litro (€/L)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())

            OutlinedTextField(value = liters, onValueChange = {
                liters = it.replace(",", ".")
                val l = parseUserDecimal(liters); val p = parseUserDecimal(pricePerLiter); val t = parseUserDecimal(totalCost)
                if (l != null && p != null) totalCost = "%.2f".format(Locale.US, p * l)
                else if (l != null && t != null && l > 0) pricePerLiter = "%.3f".format(Locale.US, t / l)
            }, label = { Text("Cantidad (litros)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())

            OutlinedTextField(value = totalCost, onValueChange = {
                totalCost = it.replace(",", ".")
                val t = parseUserDecimal(totalCost); val l = parseUserDecimal(liters); val p = parseUserDecimal(pricePerLiter)
                if (t != null && l != null && l > 0) pricePerLiter = "%.3f".format(Locale.US, t / l)
                else if (t != null && p != null && p > 0) liters = "%.2f".format(Locale.US, t / p)
            }, label = { Text("Coste total (€)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())

            if (attachments.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AttachFile, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachments.size == 1) "Ticket adjunto" else "${attachments.size} adjuntos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { attachments = emptyList() }) { Text("Quitar") }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = {
                val t = parseUserDecimal(totalCost)
                val km = odometer.toIntOrNull()
                when {
                    title.isBlank() || t == null || t <= 0 -> Toast.makeText(context, "Indica al menos el coste total", Toast.LENGTH_SHORT).show()
                    else -> {
                        // Al editar se conservan el resto de campos del gasto (comentarios, grupo…)
                        val base = expenseToEdit ?: Expense(vehicleId = vehicleId, title = "", dateMillis = dateMillis, totalCost = t, category = "Repostaje", iconName = "Gasolinera")
                        val exp = base.copy(
                            id = expenseId ?: 0, title = title.trim(), dateMillis = dateMillis, totalCost = t,
                            pricePerLiter = parseUserDecimal(pricePerLiter), liters = parseUserDecimal(liters), registeredKm = km,
                            attachedDocumentsUris = attachments.joinToString(",").ifBlank { null }
                        )
                        if (expenseId == null) viewModel.addExpense(exp) else viewModel.updateExpense(exp)
                        // El odómetro del repostaje actualiza los km del vehículo si son más recientes
                        val v = vehicle
                        if (km != null && v != null && km > (v.currentKm ?: 0)) viewModel.updateVehicle(v.copy(currentKm = km))
                        onNavigateBack()
                    }
                }
            }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("GUARDAR") }
        }
    }
}
