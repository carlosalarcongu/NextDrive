package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddRoad
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Vehicle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

fun getBrandLogoResId(context: Context, brand: String?): Int {
    if (brand.isNullOrBlank()) return 0
    val sanitized = brand.lowercase().replace(" ", "_").replace("-", "_")
    val logoName = "logo_$sanitized"
    var resId = context.resources.getIdentifier(logoName, "drawable", context.packageName)
    if (resId == 0) resId = context.resources.getIdentifier(sanitized, "drawable", context.packageName)
    return resId
}

// ARREGLO IMÁGENES: Ahora lee archivos locales directamente saltándose bloqueos de seguridad
@Composable
fun VehicleImageLoader(vehicle: Vehicle, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(vehicle.imageUri) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }

    LaunchedEffect(vehicle.imageUri) {
        if (!vehicle.imageUri.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try {
                    val uri = Uri.parse(vehicle.imageUri)
                    val inputStream = if (uri.scheme == "file") {
                        FileInputStream(File(uri.path!!))
                    } else {
                        context.contentResolver.openInputStream(uri)
                    }
                    bitmap = BitmapFactory.decodeStream(inputStream)?.asImageBitmap()
                } catch (e: Exception) { e.printStackTrace() }
            }
        } else {
            bitmap = null
        }
    }

    val brandLogoResId = getBrandLogoResId(context, vehicle.brand)

    if (bitmap != null) {
        Image(bitmap = bitmap!!, contentDescription = "Foto", modifier = modifier, contentScale = ContentScale.Crop)
    } else if (brandLogoResId != 0) {
        Image(painter = painterResource(id = brandLogoResId), contentDescription = "Logo", modifier = modifier.padding(16.dp), contentScale = ContentScale.Fit)
    } else {
        Icon(Icons.Rounded.DirectionsCar, contentDescription = null, modifier = modifier.padding(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GarageScreen(
    viewModel: NextDriveViewModel,
    onNavigateToAddVehicle: () -> Unit,
    onNavigateToEditVehicle: (Long) -> Unit,
    onNavigateToAddRepostaje: (Long) -> Unit,
    onVehicleClick: (Long) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val distUnitLabel = if (prefs.unitDist == "Millas") "MI" else "KM"

    val vehicles by viewModel.allVehicles.collectAsState()
    val haptic = LocalHapticFeedback.current

    var quickKmVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var quickKmTab by remember { mutableStateOf("SUMAR") }
    var quickKmInput by remember { mutableStateOf("") }

    var selectedVehicleId by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            Surface(shadowElevation = 4.dp) {
                if (selectedVehicleId != null) {
                    TopAppBar(
                        title = { Text("1 seleccionado") },
                        navigationIcon = { IconButton(onClick = { selectedVehicleId = null }) { Icon(Icons.Default.Close, "Cancelar") } },
                        actions = {
                            IconButton(onClick = { onNavigateToEditVehicle(selectedVehicleId!!); selectedVehicleId = null }) { Icon(Icons.Default.Edit, "Editar") }
                            IconButton(onClick = {
                                val v = vehicles.find { it.id == selectedVehicleId }
                                if (v != null) {
                                    viewModel.softDeleteVehicle(v)
                                    triggerVibration(context, prefs)
                                }
                                selectedVehicleId = null
                            }) { Icon(Icons.Default.Delete, "Borrar", tint = MaterialTheme.colorScheme.error) }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
                    )
                } else {
                    TopAppBar(
                        title = { Text("MI GARAJE", fontWeight = FontWeight.Bold) },
                        actions = {
                            IconButton(onClick = onNavigateToAddVehicle) { Icon(Icons.Default.Add, "Añadir") }
                            IconButton(onClick = onNavigateToSettings) { Icon(Icons.Default.Settings, "Ajustes") }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                        windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)
                    )
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues).background(GarageFloorDark),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item { GarageHeader(occupied = vehicles.size) }
            itemsIndexed(vehicles, key = { _, v -> v.id }) { index, vehicle ->
                GarageBay(
                    vehicle = vehicle,
                    bayNumber = index + 1,
                    selected = selectedVehicleId == vehicle.id,
                    onClick = {
                        if (selectedVehicleId != null) {
                            selectedVehicleId = if (selectedVehicleId == vehicle.id) null else vehicle.id
                        } else {
                            onVehicleClick(vehicle.id)
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedVehicleId = vehicle.id
                    },
                    onQuickRefuel = { onNavigateToAddRepostaje(vehicle.id) },
                    onQuickKm = { quickKmVehicle = vehicle }
                )
            }
            item { EmptyBay(bayNumber = vehicles.size + 1, isFirst = vehicles.isEmpty(), onAdd = onNavigateToAddVehicle) }
        }

        if (quickKmVehicle != null) {
            AlertDialog(
                onDismissRequest = { quickKmVehicle = null; quickKmInput = "" },
                title = { Text("Actualizar Odómetro") },
                text = {
                    Column {
                        TabRow(selectedTabIndex = if (quickKmTab == "SUMAR") 0 else 1) {
                            Tab(selected = quickKmTab == "SUMAR", onClick = { quickKmTab = "SUMAR" }, text = { Text("+ Sumar") })
                            Tab(selected = quickKmTab == "ESTABLECER", onClick = { quickKmTab = "ESTABLECER" }, text = { Text("Establecer") })
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedTextField(
                            value = quickKmInput,
                            onValueChange = { quickKmInput = it.filter { c -> c.isDigit() } },
                            label = { Text(if (quickKmTab == "SUMAR") "¿Cuántos $distUnitLabel has hecho?" else "Nuevo valor ($distUnitLabel)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val input = quickKmInput.toIntOrNull() ?: 0
                        if (input > 0) {
                            val newKm = if (quickKmTab == "SUMAR") (quickKmVehicle!!.currentKm ?: 0) + input else input
                            viewModel.updateVehicle(quickKmVehicle!!.copy(currentKm = newKm))
                            triggerVibration(context, prefs)
                            quickKmVehicle = null
                            quickKmInput = ""
                        }
                    }) { Text("GUARDAR") }
                },
                dismissButton = { TextButton(onClick = { quickKmVehicle = null; quickKmInput = "" }) { Text("CANCELAR") } }
            )
        }
    }
}

// ============================================================================ escena de garaje

private val GarageWall = Color(0xFF1C2127)
private val GarageWallLow = Color(0xFF262C33)
private val GarageFloor = Color(0xFF15191E)
internal val GarageFloorDark = Color(0xFF0E1114)
private val BayYellow = Color(0xFFF2C230)
private val GarageText = Color(0xFFE8ECEF)

/** Cabecera: portón del garaje con su rótulo luminoso. */
@Composable
private fun GarageHeader(occupied: Int) {
    Box(Modifier.fillMaxWidth().height(92.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF2A3038), GarageWall)))
            // Lamas del portón seccional
            val slat = size.height / 7f
            for (i in 1..6) drawLine(Color.Black.copy(alpha = 0.35f), Offset(0f, slat * i), Offset(size.width, slat * i), strokeWidth = 2f)
            for (i in 1..6) drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, slat * i + 2f), Offset(size.width, slat * i + 2f), strokeWidth = 1f)
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "GARAJE", color = HoloCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 8.sp,
                modifier = Modifier.border(1.dp, HoloCyan.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (occupied == 0) "SIN VEHÍCULOS" else "$occupied ${if (occupied == 1) "VEHÍCULO" else "VEHÍCULOS"} · $occupied ${if (occupied == 1) "PLAZA OCUPADA" else "PLAZAS OCUPADAS"}",
                color = GarageText.copy(alpha = 0.75f), fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp
            )
        }
    }
}

/** Pared, techo con fluorescente, suelo en perspectiva con líneas de plaza y columnas a los lados. */
private fun DrawScope.drawBay(bayNumberWidth: Float, lightOn: Boolean, accent: Color, dashed: Boolean) {
    val w = size.width; val h = size.height
    val floorTop = h * 0.56f
    // Pared de hormigón con paneles y zócalo
    drawRect(Brush.verticalGradient(listOf(GarageWall, GarageWallLow), endY = floorTop), size = Size(w, floorTop))
    val panel = w / 4f
    for (i in 1..3) drawLine(Color.Black.copy(alpha = 0.25f), Offset(panel * i, 0f), Offset(panel * i, floorTop), strokeWidth = 1.5f)
    drawLine(Color.Black.copy(alpha = 0.25f), Offset(0f, floorTop * 0.48f), Offset(w, floorTop * 0.48f), strokeWidth = 1.2f)
    drawRect(Color(0xFF30363E), topLeft = Offset(0f, floorTop - 10.dp.toPx()), size = Size(w, 10.dp.toPx()))
    // Fluorescente del techo y su luz sobre la pared
    val tubeW = w * 0.42f
    if (lightOn) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), endY = floorTop), topLeft = Offset((w - tubeW * 1.8f) / 2, 0f), size = Size(tubeW * 1.8f, floorTop))
    drawRoundRect(Color(0xFF3A4048), topLeft = Offset((w - tubeW) / 2 - 4f, 4.dp.toPx() - 3f), size = Size(tubeW + 8f, 6.dp.toPx() + 6f), cornerRadius = CornerRadius(6f))
    drawRoundRect(if (lightOn) Color(0xFFF4FAFF) else Color(0xFF59616B), topLeft = Offset((w - tubeW) / 2, 4.dp.toPx()), size = Size(tubeW, 6.dp.toPx()), cornerRadius = CornerRadius(6f))
    // Suelo
    drawRect(Brush.verticalGradient(listOf(GarageFloor, GarageFloorDark), startY = floorTop, endY = h), topLeft = Offset(0f, floorTop), size = Size(w, h - floorTop))
    if (lightOn) drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.06f), Color.Transparent), center = Offset(w / 2, floorTop + (h - floorTop) * 0.4f), radius = w * 0.45f), topLeft = Offset(w * 0.05f, floorTop), size = Size(w * 0.9f, (h - floorTop) * 0.9f))
    // Líneas amarillas de la plaza (en perspectiva) y tope de ruedas
    val backL = w * 0.17f; val backR = w * 0.83f; val frontL = w * 0.02f; val frontR = w * 0.98f
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(18f, 12f)) else null
    val lineColor = BayYellow.copy(alpha = if (dashed) 0.55f else 0.85f)
    drawLine(lineColor, Offset(backL, floorTop + 6f), Offset(frontL, h), strokeWidth = 5f, pathEffect = effect)
    drawLine(lineColor, Offset(backR, floorTop + 6f), Offset(frontR, h), strokeWidth = 5f, pathEffect = effect)
    drawLine(lineColor.copy(alpha = 0.6f), Offset(backL, floorTop + 6f), Offset(backR, floorTop + 6f), strokeWidth = 3f, pathEffect = effect)
    if (!dashed) drawRoundRect(Color(0xFF8E959D), topLeft = Offset(w * 0.40f, floorTop + 12f), size = Size(w * 0.20f, 6.dp.toPx()), cornerRadius = CornerRadius(4f))
    // Columnas con franjas de peligro
    val colW = 14.dp.toPx()
    listOf(0f, w - colW).forEach { x ->
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF3B424A), Color(0xFF2A3037)), startX = x, endX = x + colW), topLeft = Offset(x, 0f), size = Size(colW, h))
        val stripeTop = h - 46.dp.toPx()
        clipRect(left = x, top = stripeTop, right = x + colW, bottom = h) {
            var y = stripeTop - colW
            while (y < h) {
                drawPath(Path().apply { moveTo(x, y); lineTo(x + colW, y - colW * 0.6f); lineTo(x + colW, y - colW * 0.6f + 8f); lineTo(x, y + 8f); close() }, BayYellow)
                y += 16f
            }
        }
    }
    // Proyector en el suelo
    val cx = w / 2; val py = floorTop + (h - floorTop) * 0.62f
    drawOval(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent), center = Offset(cx, py), radius = w * 0.32f), topLeft = Offset(cx - w * 0.32f, py - w * 0.05f), size = Size(w * 0.64f, w * 0.10f))
    drawOval(accent.copy(alpha = 0.85f), topLeft = Offset(cx - w * 0.13f, py - w * 0.02f), size = Size(w * 0.26f, w * 0.04f), style = Stroke(width = 2.5f))
    drawOval(Color(0xFF0B1A24), topLeft = Offset(cx - w * 0.10f, py - w * 0.014f), size = Size(w * 0.20f, w * 0.028f))
}

/** Plaza de garaje con el vehículo holografiado aparcado sobre su proyector. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GarageBay(
    vehicle: Vehicle,
    bayNumber: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQuickRefuel: () -> Unit,
    onQuickKm: () -> Unit
) {
    val prefs = LocalUserPrefs.current
    val tint = remember(vehicle.colorHex) { parseHoloColor(vehicle.colorHex) ?: HoloCyan }
    val bodyStyle = remember(vehicle.brand, vehicle.model, vehicle.year) { CarDesigns.designFor(vehicle.brand, vehicle.model, vehicle.year).body }
    val selColor = MaterialTheme.colorScheme.primary

    Column(
        Modifier.fillMaxWidth()
            .then(if (selected) Modifier.border(3.dp, selColor) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onClickLabel = "Abrir panel", onLongClickLabel = "Seleccionar")
    ) {
        Box(Modifier.fillMaxWidth().height(250.dp)) {
            Canvas(Modifier.fillMaxSize()) { drawBay(0f, lightOn = true, accent = tint, dashed = false) }
            // El coche, aparcado sobre el proyector del suelo
            VehicleHologram(
                vehicle = vehicle, tint = tint, interactive = false, showStage = false,
                modifier = Modifier.fillMaxWidth().height(230.dp).align(Alignment.BottomCenter).padding(horizontal = 18.dp).offset(y = 26.dp)
            )
            // Rótulo de la plaza en la pared
            Text(
                "P-%02d".format(bayNumber), color = BayYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 22.dp)
                    .border(1.5.dp, BayYellow, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 1.dp)
            )
            // Identificación del vehículo
            Column(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 50.dp).fillMaxWidth(0.72f)) {
                Text(
                    holoDisplayName(vehicle).uppercase(), color = GarageText, fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(bodyStyle.label, vehicle.year?.toString(), vehicle.fuelType?.takeIf { it.isNotBlank() }?.let { fuelTypeLabel(it) }).joinToString(" · ").uppercase(),
                    color = tint.copy(alpha = 0.9f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp
                )
            }
            // Matrícula en una placa colgada en la pared
            if (!vehicle.licensePlate.isNullOrBlank()) {
                Text(
                    vehicle.licensePlate.uppercase(), color = Color(0xFF111111), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 24.dp, top = 22.dp)
                        .background(Color(0xFFF1F1EC), MaterialTheme.shapes.extraSmall)
                        .border(1.dp, Color(0xFF1E3A8A), MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            if (selected) {
                Icon(
                    Icons.Default.CheckCircle, contentDescription = "Seleccionado", tint = selColor,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 12.dp).size(28.dp)
                )
            }
        }

        // Panel de control de la plaza
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1A1F25)).padding(start = 24.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("ODÓMETRO", color = tint.copy(alpha = 0.75f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.5.sp)
                Text(formatDistance(vehicle.currentKm, prefs).uppercase(), color = GarageText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            if (vehicle.parkingLat != null) {
                Icon(Icons.Default.LocalParking, contentDescription = "Aparcamiento guardado", tint = tint, modifier = Modifier.padding(end = 4.dp))
            }
            IconButton(onClick = onQuickKm) { Icon(Icons.Default.AddRoad, contentDescription = "Actualizar kilómetros", tint = tint) }
            IconButton(onClick = onQuickRefuel) { Icon(Icons.Default.LocalGasStation, contentDescription = "Repostaje rápido", tint = tint) }
        }
    }
}

/** Plaza libre al fondo del garaje: ahí se aparca el siguiente vehículo. */
@Composable
private fun EmptyBay(bayNumber: Int, isFirst: Boolean, onAdd: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(if (isFirst) 300.dp else 210.dp)) {
        Canvas(Modifier.fillMaxSize()) { drawBay(0f, lightOn = isFirst, accent = HoloCyan.copy(alpha = 0.4f), dashed = true) }
        Text(
            "P-%02d".format(bayNumber), color = BayYellow.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 22.dp)
                .border(1.5.dp, BayYellow.copy(alpha = 0.7f), MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 1.dp)
        )
        Column(Modifier.align(Alignment.Center).padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (isFirst) "Tu garaje está vacío" else "PLAZA LIBRE", color = GarageText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (isFirst) Text(
                "Añade tu primer vehículo para aparcarlo aquí en holograma.", color = GarageText.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 40.dp, vertical = 4.dp), textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onAdd, border = BorderStroke(1.dp, HoloCyan.copy(alpha = 0.7f))) {
                Icon(Icons.Default.Add, contentDescription = null, tint = HoloCyan); Spacer(Modifier.width(6.dp)); Text("Añadir vehículo", color = GarageText)
            }
        }
    }
}
