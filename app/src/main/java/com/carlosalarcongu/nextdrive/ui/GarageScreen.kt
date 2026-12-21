package com.carlosalarcongu.nextdrive.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.core.Animatable
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.graphics.StrokeJoin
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

    Box(Modifier.fillMaxSize()) {
        GarageFirstPerson(
            vehicles = vehicles,
            selectedId = selectedVehicleId,
            modifier = Modifier.fillMaxSize(),
            onOpen = { v ->
                if (selectedVehicleId != null) selectedVehicleId = if (selectedVehicleId == v.id) null else v.id
                else onVehicleClick(v.id)
            },
            onSelect = { v -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); selectedVehicleId = v.id },
            onQuickRefuel = { onNavigateToAddRepostaje(it.id) },
            onQuickKm = { quickKmVehicle = it },
            onAdd = onNavigateToAddVehicle,
            onSettings = onNavigateToSettings,
            onCancelSelection = { selectedVehicleId = null },
            onEditSelected = { v -> onNavigateToEditVehicle(v.id); selectedVehicleId = null },
            onDeleteSelected = { v -> viewModel.softDeleteVehicle(v); triggerVibration(context, prefs); selectedVehicleId = null }
        )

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

/**
 * Cámara en primera persona dentro del garaje. Los vehículos están aparcados en **U**: el primero
 * preside el fondo, de perfil, y los demás forman los dos brazos (izquierda y derecha) hasta la
 * entrada. Al abrir, la cámara está centrada en la boca de la U y se ven todos; arrastrando o con
 * las flechas del panel se acerca a cada uno. Los brazos crecen con el número de vehículos.
 */
internal object GarageCamera {
    const val EYE_HEIGHT = 2.9f
    /** Profundidad de la pareja de plazas más cercana a la entrada. */
    const val FIRST_SLOT_Z = 7.0f
    const val SLOT_SPACING = 2.5f
    /** Hueco entre el último coche de los brazos y el que preside el fondo. */
    const val BACK_GAP = 3.0f
    const val CAR_X = 2.2f
    const val WALL_X = 4.9f
    const val CEILING = 4.1f
    /** Desplazamiento lateral de la vista al acercarse a un coche de los brazos. */
    const val LOOK_X = 1.15f
    const val NEAR = 1.0f
    const val PARK_ANGLE = 48f

    /** Filas de los brazos (cuentan la plaza libre, que es la de índice [vehicleCount]). */
    fun rows(vehicleCount: Int) = (vehicleCount + 1) / 2
    /** -1 brazo izquierdo, 0 fondo de la U, 1 brazo derecho. */
    fun side(index: Int) = if (index == 0) 0 else if (index % 2 == 1) -1 else 1
    fun backZ(vehicleCount: Int) = if (vehicleCount == 0) 6.5f else FIRST_SLOT_Z + (rows(vehicleCount) - 1) * SLOT_SPACING + BACK_GAP
    fun slotZ(index: Int, vehicleCount: Int): Float =
        if (index == 0) backZ(vehicleCount) else backZ(vehicleCount) - BACK_GAP - ((index - 1) / 2) * SLOT_SPACING
    fun slotX(index: Int) = side(index) * CAR_X
    fun backWallZ(vehicleCount: Int) = backZ(vehicleCount) + 1.6f
    /** Posición de cámara que deja la plaza [index] delante. La vista general es siempre 0. */
    fun walkTo(index: Int, vehicleCount: Int) =
        (slotZ(index, vehicleCount) - if (index == 0) 5.6f else 4.8f).coerceAtLeast(0f)
    fun lookAt(index: Int) = side(index) * LOOK_X
    fun maxWalk(vehicleCount: Int) = (0 until vehicleCount).maxOfOrNull { walkTo(it, vehicleCount) } ?: 0f
}

/**
 * Entrada al abrir la app: los coches pasan junto a la cámara, recorren el pasillo y giran hacia su
 * plaza, del fondo hacia la entrada. Solo se ve una vez por apertura.
 */
internal object GarageIntro {
    var pending = false
    const val DRIVE_MS = 1700

    /** Posición y giro de un coche durante la maniobra. */
    data class Pose(val x: Float, val z: Float, val angle: Float, val alpha: Float)

    fun speed(pref: String): Float = when (pref) { "LENTA" -> 0.6f; "RAPIDA" -> 2.2f; else -> 1f }
    /** Separación entre salidas: con muchos coches salen más seguidos para no alargar la espera. */
    fun gap(count: Int): Int = if (count <= 1) 0 else minOf(750, 3000 / (count - 1))
    fun total(count: Int): Int = DRIVE_MS + gap(count) * (count - 1).coerceAtLeast(0)
    /** Avance (0..1) del coche [index] a los [ms] de empezar. */
    fun progress(index: Int, count: Int, ms: Float): Float {
        val order = (0 until count).sortedByDescending { GarageCamera.slotZ(it, count) }.indexOf(index)
        return ((ms - order * gap(count)) / DRIVE_MS).coerceIn(0f, 1f)
    }
    private fun smooth(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    fun pose(index: Int, count: Int, p: Float): Pose {
        val side = GarageCamera.side(index)
        val end = side * -GarageCamera.PARK_ANGLE
        val along = 1f - (1f - p) * (1f - p) * (1f - p) // entra rápido y frena
        val turn = smooth(p, 0.45f, 1f)
        // De camino va casi de espaldas; se abre un poco al lado contrario y gira hacia la plaza
        val travel = if (side > 0) -74f else 74f
        val swing = -side * 0.55f * smooth(p, 0.1f, 0.45f)
        return Pose(
            x = swing * (1f - turn) + GarageCamera.slotX(index) * turn,
            z = 2.7f + (GarageCamera.slotZ(index, count) - 2.7f) * along,
            angle = travel + (end - travel) * turn,
            alpha = smooth(p, 0f, 0.12f)
        )
    }
}

/** Proyección en perspectiva de un punto del garaje (metros) a la pantalla (píxeles). */
private class Projector(val w: Float, val h: Float, val camZ: Float, val camX: Float = 0f) {
    val vpX = w / 2f
    val vpY = h * 0.34f
    val f = minOf(w * 0.82f, h * 0.60f)
    fun depth(z: Float) = (z - camZ).coerceAtLeast(GarageCamera.NEAR)
    fun x(x: Float, z: Float) = vpX + (x - camX) * f / depth(z)
    fun y(y: Float, z: Float) = vpY + (GarageCamera.EYE_HEIGHT - y) * f / depth(z)
    fun pt(x: Float, y: Float, z: Float) = Offset(x(x, z), y(y, z))
    fun scale(z: Float) = f / depth(z)
}

/** Paredes, techo con fluorescentes, suelo y líneas de las plazas en espiga. */
private fun DrawScope.drawGarageRoom(count: Int, camZ: Float, camX: Float, accent: Color) {
    val pr = Projector(size.width, size.height, camZ, camX)
    val zNear = camZ + GarageCamera.NEAR
    val zBack = GarageCamera.backWallZ(count)
    val W = GarageCamera.WALL_X; val C = GarageCamera.CEILING
    fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }

    drawRect(GarageFloorDark)
    // Techo
    drawPath(quad(pr.pt(-W, C, zNear), pr.pt(W, C, zNear), pr.pt(W, C, zBack), pr.pt(-W, C, zBack)), Color(0xFF14181D))
    // Paredes laterales
    drawPath(quad(pr.pt(-W, 0f, zNear), pr.pt(-W, C, zNear), pr.pt(-W, C, zBack), pr.pt(-W, 0f, zBack)), Brush.horizontalGradient(listOf(GarageWallLow, GarageWall), startX = 0f, endX = pr.x(-W, zBack)))
    drawPath(quad(pr.pt(W, 0f, zNear), pr.pt(W, C, zNear), pr.pt(W, C, zBack), pr.pt(W, 0f, zBack)), Brush.horizontalGradient(listOf(GarageWall, GarageWallLow), startX = pr.x(W, zBack), endX = size.width))
    // Suelo
    drawPath(quad(pr.pt(-W, 0f, zNear), pr.pt(W, 0f, zNear), pr.pt(W, 0f, zBack), pr.pt(-W, 0f, zBack)), Brush.verticalGradient(listOf(GarageFloor, Color(0xFF1B2026)), startY = pr.y(0f, zBack), endY = size.height))
    // Pared del fondo con el portón
    drawPath(quad(pr.pt(-W, 0f, zBack), pr.pt(-W, C, zBack), pr.pt(W, C, zBack), pr.pt(W, 0f, zBack)), GarageWall)
    val doorL = pr.x(-2.2f, zBack); val doorR = pr.x(2.2f, zBack); val doorT = pr.y(2.4f, zBack); val doorB = pr.y(0f, zBack)
    drawRect(Color(0xFF2A3038), topLeft = Offset(doorL, doorT), size = Size(doorR - doorL, doorB - doorT))
    val slats = 7
    for (i in 1 until slats) { val yy = doorT + (doorB - doorT) * i / slats; drawLine(Color.Black.copy(alpha = 0.35f), Offset(doorL, yy), Offset(doorR, yy), strokeWidth = 1.5f) }

    // Juntas del suelo y pilares entre plazas, que dan la sensación de profundidad
    var z = GarageCamera.FIRST_SLOT_Z - GarageCamera.SLOT_SPACING / 2
    while (z < zBack) {
        if (z > zNear) {
            drawLine(Color.Black.copy(alpha = 0.25f), pr.pt(-W, 0f, z), pr.pt(W, 0f, z), strokeWidth = 1f)
            // Pilares con franjas de peligro abajo
            listOf(-W, W).forEach { px ->
                val inner = if (px < 0) px + 0.35f else px - 0.35f
                val p1 = pr.pt(px, 0f, z); val p2 = pr.pt(inner, C, z)
                drawRect(Color(0xFF353C44), topLeft = Offset(minOf(p1.x, p2.x), p2.y), size = Size(abs(p2.x - p1.x), p1.y - p2.y))
                val stripeTop = pr.y(0.6f, z)
                drawRect(BayYellow.copy(alpha = 0.75f), topLeft = Offset(minOf(p1.x, p2.x), stripeTop), size = Size(abs(p2.x - p1.x), p1.y - stripeTop))
                val dark = 4
                for (k in 0 until dark) { val yy = stripeTop + (p1.y - stripeTop) * (k + 0.5f) / dark; drawLine(Color.Black.copy(alpha = 0.7f), Offset(minOf(p1.x, p2.x), yy), Offset(maxOf(p1.x, p2.x), yy - (p1.y - stripeTop) / dark * 0.6f), strokeWidth = (p1.y - stripeTop) / dark * 0.35f) }
            }
        }
        z += GarageCamera.SLOT_SPACING
    }
    // Fluorescentes del techo en dos hileras, sobre los brazos de la U
    var lz = GarageCamera.FIRST_SLOT_Z
    while (lz < zBack) {
        if (lz > zNear + 0.9f) listOf(-1.9f, 1.9f).forEach { lx ->
            val near = lz - 0.8f; val far = lz + 0.8f
            drawPath(quad(pr.pt(lx - 0.12f, C, near), pr.pt(lx + 0.12f, C, near), pr.pt(lx + 0.12f, C, far), pr.pt(lx - 0.12f, C, far)), Color(0xFFF4FAFF).copy(alpha = 0.9f))
        }
        lz += GarageCamera.SLOT_SPACING
    }
    // Guía luminosa del suelo en forma de U
    val zU = GarageCamera.backZ(count) - 1.5f
    val uStart = zNear + 0.2f
    if (count > 0 && zU > uStart) {
        val u = Path().apply {
            val a = pr.pt(-1.05f, 0f, uStart); val b = pr.pt(-1.05f, 0f, zU); val c = pr.pt(1.05f, 0f, zU); val d = pr.pt(1.05f, 0f, uStart)
            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y)
        }
        drawPath(u, accent.copy(alpha = 0.16f), style = Stroke(width = 5.dp.toPx(), join = StrokeJoin.Round))
        drawPath(u, accent.copy(alpha = 0.7f), style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round))
    }
    // Plazas: líneas amarillas y proyector bajo cada coche
    for (index in 0..count) {
        val free = index == count
        val effect = if (free) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null
        val color = BayYellow.copy(alpha = if (free) 0.5f else 0.8f)
        val zc = GarageCamera.slotZ(index, count)
        val stroke = (pr.scale(zc) * 0.07f).coerceIn(1.5f, 7f)
        if (index == 0) {
            val zf = zc - 1.15f; val zr = zc + 1.2f
            listOf(-2.55f, 2.55f).forEach { lx -> if (zf > zNear) drawLine(color, pr.pt(lx, 0f, zf), pr.pt(lx, 0f, zr), strokeWidth = stroke, pathEffect = effect) }
            if (zf > zNear) drawLine(color, pr.pt(-2.55f, 0f, zr), pr.pt(2.55f, 0f, zr), strokeWidth = stroke, pathEffect = effect)
        } else {
            val side = GarageCamera.side(index)
            listOf(-1.4f, 1.4f).forEach { dz ->
                val zi = zc + dz - 0.7f
                if (zi > zNear) drawLine(color, pr.pt(side * 1.35f, 0f, zi), pr.pt(side * W, 0f, zc + dz + 0.7f), strokeWidth = stroke, pathEffect = effect)
            }
        }
        if (!free && zc > zNear + 0.5f) {
            val c = pr.pt(GarageCamera.slotX(index), 0f, zc)
            val rx = pr.scale(zc) * (if (index == 0) 2.4f else 1.7f); val ry = pr.scale(zc) * 0.4f
            drawOval(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent), center = c, radius = rx), topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2, ry * 2))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GarageFirstPerson(
    vehicles: List<Vehicle>,
    selectedId: Long?,
    modifier: Modifier = Modifier,
    onOpen: (Vehicle) -> Unit,
    onSelect: (Vehicle) -> Unit,
    onQuickRefuel: (Vehicle) -> Unit,
    onQuickKm: (Vehicle) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onCancelSelection: () -> Unit,
    onEditSelected: (Vehicle) -> Unit,
    onDeleteSelected: (Vehicle) -> Unit
) {
    val count = vehicles.size
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val camZ = remember { Animatable(0f) }
    val camX = remember { Animatable(0f) }
    var focus by remember { mutableIntStateOf(0) }
    // Vista general: cámara centrada en la boca de la U, con todos los coches a la vista
    var overview by remember { mutableStateOf(true) }
    LaunchedEffect(count) {
        focus = focus.coerceIn(0, (count - 1).coerceAtLeast(0))
        camZ.snapTo(camZ.value.coerceIn(0f, GarageCamera.maxWalk(count)))
    }
    fun moveCamera(z: Float, x: Float) {
        scope.launch { if (reduceMotion) camZ.snapTo(z) else camZ.animateTo(z, tween(700, easing = FastOutSlowInEasing)) }
        scope.launch { if (reduceMotion) camX.snapTo(x) else camX.animateTo(x, tween(700, easing = FastOutSlowInEasing)) }
    }
    fun goTo(index: Int) { focus = index; overview = false; moveCamera(GarageCamera.walkTo(index, count), GarageCamera.lookAt(index)) }
    fun goOverview() { overview = true; focus = 0; moveCamera(0f, 0f) }

    // Entrada de los coches al abrir la app (milisegundos de la maniobra; al acabar, infinito)
    val parkingAnim = LocalUserPrefs.current.parkingAnim
    val playIntro = remember { GarageIntro.pending && !reduceMotion && parkingAnim != "NO" }
    val introMs = remember { Animatable(0f) }
    var introDone by remember { mutableStateOf(!playIntro) }
    LaunchedEffect(count > 0) {
        if (count == 0) return@LaunchedEffect
        GarageIntro.pending = false
        if (!introDone) {
            val total = GarageIntro.total(count)
            introMs.animateTo(total.toFloat(), tween((total / GarageIntro.speed(parkingAnim)).toInt(), easing = LinearEasing))
            introDone = true
        }
    }

    // La escena 3D tiene coordenadas absolutas: no se refleja en árabe (solo su panel inferior)
    val outerDirection = LocalLayoutDirection.current
    val bottomSpace = LocalBottomSpace.current
    Column(modifier.background(GarageFloorDark)) {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().clipToBounds()
                .pointerInput(count) {
                    // Arrastrar hacia arriba = avanzar por el pasillo
                    detectVerticalDragGestures(
                        onDragEnd = {
                            // Junto a la entrada se vuelve a la vista general; si no, al coche más cercano
                            if (count > 0) {
                                if (camZ.value < 0.5f) goOverview()
                                else goTo(vehicles.indices.minBy { abs(GarageCamera.walkTo(it, count) - camZ.value) * 10 + it % 2 })
                            }
                        }
                    ) { change, dy ->
                        change.consume()
                        scope.launch { camZ.snapTo((camZ.value - dy / size.height * 9f).coerceIn(0f, GarageCamera.maxWalk(count))) }
                    }
                }
                .semantics { contentDescription = "Garaje en primera persona con $count vehículos. Arrastra hacia arriba para avanzar." }
        ) {
            val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            val cam = camZ.value
            val cx = camX.value
            val pr = Projector(wPx, hPx, cam, cx)
            val accent = vehicles.getOrNull(focus)?.let { parseHoloColor(it.colorHex) } ?: HoloCyan
            Canvas(Modifier.fillMaxSize()) { drawGarageRoom(count, cam, cx, accent) }

            // Rótulo luminoso del garaje, colgado del techo a la entrada
            Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp, start = 64.dp, end = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "GARAJE", color = HoloCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp, letterSpacing = 6.sp,
                    modifier = Modifier.border(1.dp, HoloCyan.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 12.dp, vertical = 2.dp)
                )
                Text(
                    if (count == 0) "SIN VEHÍCULOS" else "$count ${if (count == 1) "VEHÍCULO" else "VEHÍCULOS"} · $count ${if (count == 1) "PLAZA OCUPADA" else "PLAZAS OCUPADAS"}",
                    color = GarageText.copy(alpha = 0.8f), fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }

            // Plazas, de la más lejana a la más cercana (las cercanas tapan a las lejanas)
            // La plaza libre se dibuja la última: su botón no debe quedar tapado por un coche
            val slots = (0 until count).sortedByDescending { GarageCamera.slotZ(it, count) } + count
            slots.forEach { index ->
                val side = GarageCamera.side(index)
                val z = GarageCamera.slotZ(index, count)
                val depth = z - cam
                if (depth < GarageCamera.NEAR + 0.6f) return@forEach
                val sc = pr.scale(z)
                val center = pr.pt(GarageCamera.slotX(index), 0f, z)
                val fade = ((depth - 1.6f) / 1.2f).coerceIn(0f, 1f) * (1f - ((depth - 16f) / 12f).coerceIn(0f, 0.6f))
                // El nombre solo en el coche enfocado y en los cercanos: a lo lejos se amontonarían
                val showName = focus == index || depth < 7.2f
                // El rótulo de los brazos cuelga junto a la pared, para no tapar a los de detrás
                val signX = pr.x(side * 3.7f, z)
                if (index == count) {
                    FreeBay(index + 1, x = if (side == 0) center.x else signX, floorY = center.y, scale = sc, alpha = fade, labelAlpha = fade, maxX = wPx, onAdd = onAdd)
                } else {
                    val v = vehicles[index]
                    // Durante la entrada, el mismo coche recorre el pasillo hasta su plaza
                    val p = if (introDone) 1f else GarageIntro.progress(index, count, introMs.value)
                    val pose = if (p < 1f) GarageIntro.pose(index, count, p) else null
                    val at = pose?.let { pr.pt(it.x, 0f, it.z) } ?: center
                    key(v.id) { ParkedCar(
                        vehicle = v, bayNumber = index + 1, side = side, x = at.x, signX = signX, maxX = wPx, floorY = at.y,
                        scale = (pose?.let { pr.scale(it.z) } ?: sc) * (if (side == 0) 1.12f else 1f), alpha = pose?.alpha ?: fade,
                        angle = pose?.angle ?: (side * -GarageCamera.PARK_ANGLE), parked = pose == null, scanIn = !playIntro,
                        // De cerca, los rótulos de los vecinos del mismo brazo se pisarían con el del coche enfocado
                        labelAlpha = if (!overview && index != focus && side == GarageCamera.side(focus)) 0f else fade, showName = showName,
                        selected = selectedId == v.id, focused = focus == index,
                        onClick = { focus = index; onOpen(v) }, onLongClick = { focus = index; onSelect(v) }
                    ) }
                }
            }

            // Un toque durante la entrada la da por terminada
            if (!introDone && count > 0) Box(
                Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = tr("Saltar animación")) { introDone = true }
            )

            // Caja de control colgada del techo: abre los ajustes
            GarageControlBox(onSettings, Modifier.align(Alignment.TopEnd).padding(end = 10.dp))

            if (count == 0) {
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 24.dp + bottomSpace).background(Color.Black.copy(alpha = 0.55f), MaterialTheme.shapes.medium).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Tu garaje está vacío", color = GarageText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Añade tu primer vehículo para aparcarlo aquí en holograma.", color = GarageText.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            // Panel flotante con el vehículo que tienes delante
            (vehicles.firstOrNull { it.id == selectedId } ?: vehicles.getOrNull(focus))?.let { v ->
                Box(Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp + bottomSpace)) {
                    CompositionLocalProvider(LocalLayoutDirection provides outerDirection) {
                        if (selectedId == v.id) GarageSelectionBar(holoDisplayName(v), onCancelSelection, { onEditSelected(v) }, { onDeleteSelected(v) })
                        else GarageHud(
                            vehicle = v, index = focus, count = count, canGoBack = !overview,
                            onPrev = { if (focus == 0) goOverview() else goTo(focus - 1) }, onNext = { goTo((focus + 1).coerceAtMost(count - 1)) },
                            onOpen = { onOpen(v) }, onQuickKm = { onQuickKm(v) }, onQuickRefuel = { onQuickRefuel(v) }
                        )
                    }
                }
            }
        }
      }
    }
}

/** Coche aparcado en su plaza: holograma girado en espiga y su rótulo encima. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ParkedCar(
    vehicle: Vehicle, bayNumber: Int, side: Int, x: Float, signX: Float, maxX: Float, floorY: Float, scale: Float, alpha: Float,
    angle: Float, parked: Boolean, scanIn: Boolean, labelAlpha: Float, showName: Boolean,
    selected: Boolean, focused: Boolean, onClick: () -> Unit, onLongClick: () -> Unit
) {
    val density = LocalDensity.current
    val tint = remember(vehicle.colorHex) { parseHoloColor(vehicle.colorHex) ?: HoloCyan }
    // Contenedor del holograma: con 5,7 m de ancho el coche (≈4,5 m) sale a escala; su suelo queda al 62 % de la altura
    val boxW = 5.7f * scale
    val boxH = boxW * 0.72f
    val selColor = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .offset { IntOffset((x - boxW / 2).roundToInt(), (floorY - boxH * 0.62f).roundToInt()) }
            .wrapContentSize(Alignment.TopStart, unbounded = true) // de cerca es más ancho que la pantalla
            .size(with(density) { boxW.toDp() }, with(density) { boxH.toDp() })
            .graphicsLayer {
                this.alpha = alpha
                rotationY = angle
                scaleX = if (side > 0) -1f else 1f // los de la derecha miran hacia el pasillo
                cameraDistance = 10f * density.density
            }
            .then(if (selected) Modifier.border(3.dp, selColor, MaterialTheme.shapes.medium) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onClickLabel = "Abrir panel", onLongClickLabel = "Seleccionar")
    ) {
        VehicleHologram(vehicle = vehicle, tint = tint, interactive = false, showStage = false, scanIn = scanIn, modifier = Modifier.fillMaxSize())
    }
    if (!parked) return
    // Rótulo colgado sobre la plaza
    val fontPx = (scale * 0.26f).coerceIn(9f * density.density, 15f * density.density)
    val signY = floorY - scale * 2.35f
    val signW = if (showName) 150f * density.density else fontPx * 5f
    Column(
        Modifier
            .offset { IntOffset((signX - signW / 2).coerceIn(4f, (maxX - signW - 4f).coerceAtLeast(4f)).roundToInt(), signY.roundToInt()) }
            .width(with(density) { signW.toDp() })
            .graphicsLayer { this.alpha = labelAlpha }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "P-%02d".format(bayNumber), color = BayYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            fontSize = with(density) { fontPx.toSp() },
            modifier = Modifier.border(1.5.dp, if (focused) HoloCyan else BayYellow, MaterialTheme.shapes.extraSmall).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 5.dp)
        )
        if (showName) Text(
            holoDisplayName(vehicle).uppercase(), color = GarageText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            fontSize = with(density) { (fontPx * 0.85f).toSp() }, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
    if (selected) {
        Icon(
            Icons.Default.CheckCircle, contentDescription = "Seleccionado", tint = selColor,
            modifier = Modifier.offset { IntOffset((x - 14 * density.density).roundToInt(), (floorY - scale * 0.2f).roundToInt()) }.size(28.dp)
        )
    }
}

/** Plaza libre: líneas discontinuas, su número y el botón para aparcar otro vehículo. */
@Composable
private fun FreeBay(bayNumber: Int, x: Float, floorY: Float, scale: Float, alpha: Float, labelAlpha: Float, maxX: Float, onAdd: () -> Unit) {
    val density = LocalDensity.current
    val fontPx = (scale * 0.26f).coerceIn(12f * density.density, 15f * density.density)
    val signW = 156f * density.density
    Column(
        Modifier
            .offset { IntOffset((x - signW / 2).coerceIn(4f, (maxX - signW - 4f).coerceAtLeast(4f)).roundToInt(), (floorY - scale * 0.75f).roundToInt()) }
            .width(156.dp)
            .graphicsLayer { this.alpha = maxOf(labelAlpha, 0.35f * alpha) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "P-%02d".format(bayNumber), color = BayYellow.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            fontSize = with(density) { fontPx.toSp() },
            modifier = Modifier.border(1.5.dp, BayYellow.copy(alpha = 0.7f), MaterialTheme.shapes.extraSmall).padding(horizontal = 5.dp)
        )
        Text("PLAZA LIBRE", color = GarageText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = with(density) { (fontPx * 0.85f).toSp() })
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = onAdd, border = BorderStroke(1.dp, HoloCyan.copy(alpha = 0.7f)), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
            Text("Añadir vehículo", color = GarageText, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Caja de mandos del garaje, suspendida del techo por dos cables, con el botón de ajustes. */
@Composable
private fun GarageControlBox(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp
    Column(
        modifier.drawBehind {
            listOf(0.28f, 0.72f).forEach { fx -> drawLine(Color(0xFF59636D), Offset(size.width * fx, 0f), Offset(size.width * fx, top.toPx()), strokeWidth = 2.dp.toPx()) }
        }.padding(top = top).size(48.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF3A424B), Color(0xFF20262C))), RoundedCornerShape(8.dp))
            .border(1.dp, HoloCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) { Icon(Icons.Default.Settings, contentDescription = tr("Ajustes"), tint = HoloCyan, modifier = Modifier.size(28.dp)) }
}

/** Acciones del vehículo seleccionado con una pulsación larga; ocupa el sitio del panel. */
@Composable
private fun GarageSelectionBar(name: String, onCancel: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xE61E252D), RoundedCornerShape(22.dp)).border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp)).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = tr("Cancelar"), tint = GarageText) }
        Column(Modifier.weight(1f)) {
            Text("1 seleccionado", color = GarageText.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
            Text(name, color = GarageText, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = tr("Editar"), tint = GarageText) }
        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = tr("Borrar"), tint = Color(0xFFFF6B6B)) }
    }
}

/** Panel inferior con el coche que tienes delante: datos, acciones rápidas y paso a la plaza anterior/siguiente. */
@Composable
private fun GarageHud(
    vehicle: Vehicle, index: Int, count: Int, canGoBack: Boolean,
    onPrev: () -> Unit, onNext: () -> Unit, onOpen: () -> Unit, onQuickKm: () -> Unit, onQuickRefuel: () -> Unit
) {
    val prefs = LocalUserPrefs.current
    val tint = remember(vehicle.colorHex) { parseHoloColor(vehicle.colorHex) ?: HoloCyan }
    val bodyStyle = remember(vehicle.brand, vehicle.model, vehicle.year) { CarDesigns.designFor(vehicle.brand, vehicle.model, vehicle.year).body }
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xCC1E252D), Color(0xE0101418))), RoundedCornerShape(22.dp))
            .border(1.dp, Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f))), RoundedCornerShape(22.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrev, enabled = canGoBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Plaza anterior", tint = if (canGoBack) tint else GarageText.copy(alpha = 0.3f)) }
        Column(Modifier.weight(1f).clickable(onClickLabel = "Abrir panel", onClick = onOpen)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(holoDisplayName(vehicle), color = GarageText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (!vehicle.licensePlate.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        vehicle.licensePlate.uppercase(), color = Color(0xFF111111), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.background(Color(0xFFF1F1EC), MaterialTheme.shapes.extraSmall).border(1.dp, Color(0xFF1E3A8A), MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp)
                    )
                }
            }
            Text(
                listOfNotNull(bodyStyle.label, vehicle.year?.toString(), vehicle.fuelType?.takeIf { it.isNotBlank() }?.let { fuelTypeLabel(it) }).joinToString(" · ").uppercase(),
                color = tint.copy(alpha = 0.9f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                formatDistance(vehicle.currentKm, prefs).uppercase() + "  ·  PLAZA ${index + 1}/$count", color = GarageText.copy(alpha = 0.75f),
                fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, maxLines = 1
            )
        }
        if (vehicle.parkingLat != null) Icon(Icons.Default.LocalParking, contentDescription = "Aparcamiento guardado", tint = tint)
        IconButton(onClick = onQuickKm) { Icon(Icons.Default.AddRoad, contentDescription = "Actualizar kilómetros", tint = tint) }
        IconButton(onClick = onQuickRefuel) { Icon(Icons.Default.LocalGasStation, contentDescription = "Repostaje rápido", tint = tint) }
        IconButton(onClick = onNext, enabled = index < count - 1) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Plaza siguiente", tint = if (index < count - 1) tint else GarageText.copy(alpha = 0.3f)) }
    }
}
