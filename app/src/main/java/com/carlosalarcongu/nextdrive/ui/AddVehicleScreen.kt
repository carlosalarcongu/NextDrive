package com.carlosalarcongu.nextdrive.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.carlosalarcongu.nextdrive.data.Vehicle
import java.io.File
import java.io.FileOutputStream

// Marcas y modelos: los 10 más típicos de cada marca, definidos en CarCatalog
val carDatabaseMock: Map<String, List<String>> = CarCatalog.modelNames

val vehicleColors = listOf(
    "#F5F5F5", "#0A0A0A", "#8B0000", "#B71C1C", "#FFC107", "#1976D2", "#388E3C", "#808080", "#FFFFFF"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddVehicleScreen(vehicleId: Long? = null, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val vehicleToEdit by if (vehicleId != null) viewModel.getVehicleById(vehicleId).collectAsState(null) else remember { mutableStateOf(null) }
    var isInitialized by remember { mutableStateOf(false) }

    var nickname by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var engineName by remember { mutableStateOf("") }
    var horsepower by remember { mutableStateOf("") }
    var expandedBrand by remember { mutableStateOf(false) }
    var expandedModel by remember { mutableStateOf(false) }

    var licensePlate by remember { mutableStateOf("") }
    var vin by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var currentKm by remember { mutableStateOf("") }
    var acquisitionCost by remember { mutableStateOf("") }
    var fuelType by remember { mutableStateOf("Gasolina") }
    var showCustomFuelDialog by remember { mutableStateOf(false) }
    var customFuelText by remember { mutableStateOf("") }
    var isDailyUse by remember { mutableStateOf(true) }
    var isSecondHand by remember { mutableStateOf(true) }
    var selectedColorHex by remember { mutableStateOf<String?>(null) }

    // Ruta de la imagen cargada (Uri o File path)
    var customImageUri by remember { mutableStateOf<String?>(null) }

    // MODIFICADO: LAUNCHER ESPECÍFICO PARA GALERÍA DE FOTOS (PickVisualMedia)
    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { selectedUri ->
            // COPIAR IMAGEN A CARPETA INTERNA PARA PERSISTENCIA
            val timestamp = System.currentTimeMillis()
            val internalFile = File(context.filesDir, "vehicle_image_$timestamp.jpg")

            try {
                context.contentResolver.openInputStream(selectedUri)?.use { inputStream ->
                    FileOutputStream(internalFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                // Guardamos la ruta del archivo interno
                customImageUri = Uri.fromFile(internalFile).toString()
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(context, I18n.tr("Error al procesar la imagen"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(vehicleToEdit) {
        if (vehicleToEdit != null && !isInitialized) {
            nickname = vehicleToEdit!!.nickname ?: ""
            brand = vehicleToEdit!!.brand ?: ""
            model = vehicleToEdit!!.model
            engineName = vehicleToEdit!!.engineName ?: ""
            horsepower = vehicleToEdit!!.horsepower?.toString() ?: ""
            licensePlate = vehicleToEdit!!.licensePlate ?: ""
            vin = vehicleToEdit!!.vin ?: ""
            year = vehicleToEdit!!.year?.toString() ?: ""
            currentKm = kmInput(vehicleToEdit!!.currentKm, prefs)
            fuelType = vehicleToEdit!!.fuelType ?: "Gasolina"
            acquisitionCost = vehicleToEdit!!.acquisitionCost?.toString() ?: ""
            isDailyUse = vehicleToEdit!!.isDailyUse
            isSecondHand = vehicleToEdit!!.isSecondHand
            selectedColorHex = vehicleToEdit!!.colorHex
            customImageUri = vehicleToEdit!!.imageUri
            isInitialized = true
        }
    }

    // Una foto del coche anterior no vale para otro modelo: al cambiarlo, el holograma pasa al nuevo diseño
    var keepPhoto by remember { mutableStateOf(false) }
    val stored = vehicleToEdit
    val photoOutdated = isInitialized && stored != null && !keepPhoto && customImageUri != null && customImageUri == stored.imageUri &&
        !(brand.trim().equals(stored.brand.orEmpty().trim(), ignoreCase = true) && model.trim().equals(stored.model.trim(), ignoreCase = true))
    val photoUri = if (photoOutdated) null else customImageUri

    val filteredBrands = carDatabaseMock.keys.filter { it.contains(brand, ignoreCase = true) }
    val availableModels = carDatabaseMock[brand] ?: emptyList()
    val filteredModels = availableModels.filter { it.contains(model, ignoreCase = true) }

    Scaffold(
        topBar = { NdTopBar(if (vehicleId == null) "AÑADIR VEHÍCULO" else "EDITAR VEHÍCULO", onBack = onNavigateBack) }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {

            // HOLOGRAMA EN VIVO: se actualiza con cada cambio de foto, marca, modelo, año o color
            val pickPhoto = { imageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            val hasDesign = photoUri != null || model.isNotBlank()
            // Foto y color en un solo recuadro: cómo se verá el coche, su foto y su pintura
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(210.dp).background(HoloBackground).clickable(onClickLabel = tr("Añadir foto"), onClick = pickPhoto),
                    contentAlignment = Alignment.Center
                ) {
                    val tint = parseHoloColor(selectedColorHex) ?: HoloCyan
                    if (hasDesign) VehicleHologram(
                        vehicle = Vehicle(brand = brand, model = model, year = year.toIntOrNull(), imageUri = photoUri),
                        tint = tint, interactive = false, modifier = Modifier.fillMaxSize()
                    ) else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(44.dp), tint = tint)
                        Spacer(Modifier.height(8.dp))
                        Text("Toca para añadir una foto, o elige marca y modelo", style = MaterialTheme.typography.bodyMedium, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (photoOutdated) {
                        Text("Has cambiado de modelo: el holograma pasa a ser el del nuevo y se quita la foto anterior.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { keepPhoto = true }) { Text("Conservar mi foto") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = pickPhoto, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.AddAPhoto, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (photoUri != null) "Cambiar foto" else "Añadir foto")
                        }
                        if (photoUri != null) OutlinedButton(onClick = { customImageUri = null }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Delete, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp)); Text("Quitar foto", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Text("Color del vehículo", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        vehicleColors.forEach { hex ->
                            val on = selectedColorHex == hex
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(hex)))
                                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape)
                                    .clickable { selectedColorHex = if (on) null else hex },
                                contentAlignment = Alignment.Center
                            ) { if (on) Icon(Icons.Default.Check, contentDescription = tr("Elegido"), tint = if (hex == "#F5F5F5") Color.Black else Color.White) }
                        }
                    }
                }
            }

            OutlinedTextField(value = nickname, onValueChange = { nickname = it }, label = { Text("Apodo del vehículo (Opcional)") }, modifier = Modifier.fillMaxWidth())

            ExposedDropdownMenuBox(expanded = expandedBrand, onExpandedChange = { expandedBrand = !expandedBrand }) {
                OutlinedTextField(value = brand, onValueChange = { brand = it; expandedBrand = true; if (!carDatabaseMock.containsKey(it)) model = "" }, label = { Text("Marca") }, modifier = Modifier.menuAnchor().fillMaxWidth(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedBrand) })
                if (filteredBrands.isNotEmpty() && brand.isNotBlank()) {
                    DropdownMenu(expanded = expandedBrand, onDismissRequest = { expandedBrand = false }, modifier = Modifier.exposedDropdownSize(), properties = PopupProperties(focusable = false)) {
                        filteredBrands.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = { brand = option; expandedBrand = false }) }
                    }
                }
            }

            ExposedDropdownMenuBox(expanded = expandedModel, onExpandedChange = { expandedModel = !expandedModel }) {
                OutlinedTextField(value = model, onValueChange = { model = it; expandedModel = true }, label = { Text("Modelo*") }, modifier = Modifier.menuAnchor().fillMaxWidth(), isError = model.isBlank(), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedModel) })
                // Con la marca elegida, al tocar el campo se ven sus modelos típicos aunque aún no se haya escrito nada
                if (filteredModels.isNotEmpty()) {
                    DropdownMenu(expanded = expandedModel, onDismissRequest = { expandedModel = false }, modifier = Modifier.exposedDropdownSize(), properties = PopupProperties(focusable = false)) {
                        filteredModels.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                trailingIcon = { Text(CarCatalog.bodyStyleFor(brand, option).label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                onClick = { model = option; expandedModel = false }
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = engineName, onValueChange = { engineName = it }, label = { Text("Motorización") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = horsepower, onValueChange = { horsepower = it.filter { char -> char.isDigit() } }, label = { Text("CV") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.5f))
            }

            GradientDivider()

            OutlinedTextField(
                value = licensePlate,
                onValueChange = { licensePlate = it.uppercase() },
                label = { Text("Matrícula") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter { char -> char.isDigit() }.take(4) },
                    label = { Text("Año") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = currentKm,
                    onValueChange = { currentKm = it.filter { char -> char.isDigit() } },
                    label = { Text("Odómetro (${prefs.distUnit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = vin,
                onValueChange = { vin = it.uppercase().take(17) },
                label = { Text("VIN (Número de bastidor)") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
            )

            OutlinedTextField(
                value = acquisitionCost,
                onValueChange = { acquisitionCost = it.filter { char -> char.isDigit() || char == '.' } },
                label = { Text("Coste de Adquisición (${prefs.currencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Tipo de Combustible:", style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.Start))
            val fuels = listOf("Gasolina", "Diésel", "Híbrido", Charging.PLUG_IN_HYBRID, "Eléctrico", "GLP", "Otros")
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fuels.forEach { fuel ->
                    FilterChip(
                        selected = fuelType == fuel || (fuel == "Otros" && !fuels.dropLast(1).contains(fuelType)),
                        onClick = { if (fuel == "Otros") showCustomFuelDialog = true else fuelType = fuel },
                        label = { Text(if (fuel == "Otros" && !fuels.dropLast(1).contains(fuelType)) fuelType else fuel) }
                    )
                }
            }

            if (showCustomFuelDialog) {
                AlertDialog(
                    onDismissRequest = { showCustomFuelDialog = false },
                    title = { Text("Otro Combustible") },
                    text = { OutlinedTextField(value = customFuelText, onValueChange = { customFuelText = it }, label = { Text("Especificar combustible") }) },
                    confirmButton = { TextButton(onClick = { if (customFuelText.isNotBlank()) fuelType = customFuelText; showCustomFuelDialog = false }) { Text("Aceptar") } },
                    dismissButton = { TextButton(onClick = { showCustomFuelDialog = false }) { Text("Cancelar") } }
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isDailyUse, onCheckedChange = { isDailyUse = it })
                Text("Vehículo de uso diario", style = MaterialTheme.typography.bodyMedium)
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isSecondHand, onCheckedChange = { isSecondHand = it })
                Text("Vehículo de segunda mano", style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (brand.isBlank() || model.isBlank()) {
                        Toast.makeText(context, I18n.tr("Marca y Modelo son obligatorios"), Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    // Al editar se conserva lo que este formulario no muestra (favorito, aparcamiento, ficha técnica…)
                    val base = vehicleToEdit?.takeIf { it.id == vehicleId } ?: Vehicle(model = model)
                    val isMoto = CarCatalog.bodyStyleFor(brand, model) == BodyStyle.MOTO
                    val vehicle = base.copy(
                        id = vehicleId ?: 0,
                        type = if (isMoto) "Moto" else if (base.type == "Moto") "Turismo" else base.type,
                        nickname = nickname.ifBlank { null },
                        brand = brand, model = model,
                        engineName = engineName.ifBlank { null },
                        horsepower = horsepower.toIntOrNull(),
                        licensePlate = licensePlate.ifBlank { null },
                        vin = vin.ifBlank { null },
                        year = year.toIntOrNull(),
                        currentKm = parseKm(currentKm, prefs, vehicleToEdit?.currentKm),
                        acquisitionCost = acquisitionCost.toDoubleOrNull(),
                        fuelType = fuelType,
                        isDailyUse = isDailyUse,
                        isSecondHand = isSecondHand,
                        colorHex = selectedColorHex,
                        imageUri = photoUri
                    )
                    if (vehicleId == null) viewModel.addVehicle(vehicle) else viewModel.updateVehicle(vehicle)
                    triggerVibration(context, prefs)
                    onNavigateBack()
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(if (vehicleId == null) Icons.Default.Add else Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (vehicleId == null) "GUARDAR VEHÍCULO" else "ACTUALIZAR VEHÍCULO", fontWeight = FontWeight.Bold)
            }
        }
    }
}