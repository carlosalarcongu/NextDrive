package com.carlosalarcongu.nextdrive.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.graphics.SolidColor
import com.carlosalarcongu.nextdrive.ui.theme.fontScaleFor
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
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
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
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
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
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
import androidx.compose.material.icons.filled.EvStation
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GarageScreen(
    viewModel: NextDriveViewModel,
    onNavigateToAddVehicle: () -> Unit,
    onNavigateToEditVehicle: (Long) -> Unit,
    onNavigateToAddRepostaje: (Long) -> Unit,
    onVehicleClick: (Long) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToRecent: () -> Unit = {},
    /** Pasa a la vista inteligente; null si no está activada. */
    onSmartView: (() -> Unit)? = null,
    onOpenExpense: (Expense) -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val distUnitLabel = prefs.distUnit.uppercase()

    // null = la base de datos aún no ha respondido: no es lo mismo que un garaje vacío
    val stored by viewModel.vehiclesState.collectAsState()
    val vehicles = remember(stored, prefs.garageOrder) { GarageOrder.of(prefs.garageOrder).sort(stored.orEmpty()) }
    val recent by viewModel.recentExpenses.collectAsState()
    val haptic = LocalHapticFeedback.current

    var quickKmVehicle by remember { mutableStateOf<Vehicle?>(null) }
    var quickKmTab by remember { mutableStateOf("SUMAR") }
    var quickKmInput by remember { mutableStateOf("") }

    var selectedVehicleId by remember { mutableStateOf<Long?>(null) }
    BackHandler(enabled = selectedVehicleId != null) { selectedVehicleId = null }

    fun edit(v: Vehicle) { onNavigateToEditVehicle(v.id); selectedVehicleId = null }
    fun delete(v: Vehicle) { viewModel.softDeleteVehicle(v); triggerVibration(context, prefs); selectedVehicleId = null }
    fun toggleMain(v: Vehicle) {
        viewModel.setMainVehicle(if (v.isFavorite) null else v.id); triggerVibration(context, prefs); selectedVehicleId = null
        // Con otro orden, marcarlo como principal no se notaría
        if (!v.isFavorite && prefs.garageOrder != GarageOrder.PRINCIPAL.name) PrefsStore.put(context, PrefKeys.GARAGE_ORDER, GarageOrder.PRINCIPAL.name)
    }

    Box(Modifier.fillMaxSize()) {
        if (prefs.garageSimple) SimpleGarage(
            vehicles = vehicles, loading = stored == null, recent = if (prefs.garageRecents) recent else emptyList(),
            onOpen = { onVehicleClick(it.id) }, onQuickRefuel = { onNavigateToAddRepostaje(it.id) }, onQuickKm = { quickKmVehicle = it },
            onAdd = onNavigateToAddVehicle, onSettings = onNavigateToSettings, onRecent = onNavigateToRecent, onSmartView = onSmartView, onOpenExpense = onOpenExpense,
            onEdit = ::edit, onDelete = ::delete, onMain = ::toggleMain
        ) else GarageFirstPerson(
            vehicles = vehicles,
            loading = stored == null,
            recent = if (prefs.garageRecents) recent else emptyList(),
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
            onRecent = onNavigateToRecent,
            onSmartView = onSmartView,
            onOpenExpense = onOpenExpense,
            onCancelSelection = { selectedVehicleId = null },
            onSimpleView = { selectedVehicleId = null; PrefsStore.put(context, PrefKeys.GARAGE_SIMPLE, true) },
            onEditSelected = ::edit, onDeleteSelected = ::delete, onMainSelected = ::toggleMain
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
                        val input = unitToKm(quickKmInput.toIntOrNull() ?: 0, prefs)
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

internal val GarageFloorDark = Color(0xFF0E1114)
private val GarageText = Color(0xFFE8ECEF)

/**
 * Cámara en primera persona dentro del garaje. Los vehículos están aparcados en **U** y siempre
 * simétricos: si son impares, el primero preside el fondo, de perfil, y los demás forman los dos brazos;
 * si son pares, van todos por parejas. La plaza para añadir otro queda en medio, a la entrada, y no
 * cuenta para colocar los demás. Al abrir, la cámara está centrada en la boca de la U y se ven todos; arrastrando o con
 * las flechas del panel se acerca a cada uno. Los brazos crecen con el número de vehículos y la cámara
 * sube con ellos ([GarageView]), para que los de delante no tapen a los de detrás.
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
    /** El techo está tan alto que no se ve: las paredes se pierden en la oscuridad. */
    const val CEILING = 30f
    /** Centro de la plaza de añadir, delante de los brazos y en medio del pasillo. */
    const val ADD_Z = 5.1f
    /** Desplazamiento lateral de la vista al acercarse a un coche de los brazos. */
    const val LOOK_X = 1.15f
    const val NEAR = 1.0f
    const val PARK_ANGLE = 48f

    /** Si hay un coche presidiendo el fondo; con un número par no lo hay y todos van por parejas. */
    fun hasHead(vehicleCount: Int) = vehicleCount % 2 == 1
    /** Filas de los brazos. */
    fun rows(vehicleCount: Int) = vehicleCount / 2
    /** -1 brazo izquierdo, 0 fondo de la U, 1 brazo derecho. */
    fun side(index: Int, vehicleCount: Int) = if (hasHead(vehicleCount)) (if (index == 0) 0 else if (index % 2 == 1) -1 else 1) else if (index % 2 == 0) -1 else 1
    fun backZ(vehicleCount: Int) = when {
        vehicleCount == 0 -> 6.5f
        vehicleCount == 1 -> 8.6f
        else -> FIRST_SLOT_Z + (rows(vehicleCount) - 1) * SLOT_SPACING + if (hasHead(vehicleCount)) BACK_GAP else 0f
    }
    fun slotZ(index: Int, vehicleCount: Int): Float =
        if (!hasHead(vehicleCount)) backZ(vehicleCount) - (index / 2) * SLOT_SPACING
        else if (index == 0) backZ(vehicleCount) else backZ(vehicleCount) - BACK_GAP - ((index - 1) / 2) * SLOT_SPACING
    fun slotX(index: Int, vehicleCount: Int) = side(index, vehicleCount) * CAR_X
    fun addZ(vehicleCount: Int) = if (vehicleCount == 0) backZ(0) else ADD_Z
    fun backWallZ(vehicleCount: Int) = backZ(vehicleCount) + if (vehicleCount > 0 && !hasHead(vehicleCount)) 3f else 1.6f
    /** Posición de cámara que deja la plaza [index] delante. La vista general es siempre 0. */
    fun walkTo(index: Int, vehicleCount: Int) =
        (slotZ(index, vehicleCount) - if (side(index, vehicleCount) == 0) 5.6f else 4.8f).coerceAtLeast(0f)
    fun lookAt(index: Int, vehicleCount: Int) = side(index, vehicleCount) * LOOK_X
    /** Hasta dónde se puede deslizar la vista a los lados y ampliar o reducir. */
    const val MAX_LOOK = 2.9f
    const val MIN_ZOOM = 0.65f
    const val MAX_ZOOM = 3.5f
    /** Altura de los ojos en la vista general: a pie de garaje con un coche y más arriba con cada uno que llega. */
    fun overviewEye(vehicleCount: Int) = (EYE_HEIGHT + 0.85f * (vehicleCount - 1)).coerceAtMost((FIRST_SLOT_Z + SLOT_SPACING / 2 * vehicleCount) * 0.52f).coerceAtLeast(EYE_HEIGHT)
    /** Grados que se inclina hacia quien mira el coche de la plaza [index]: desde arriba se le ve el techo. */
    fun tip(index: Int, vehicleCount: Int): Float {
        val eye = overviewEye(vehicleCount)
        val down = kotlin.math.atan2(eye - 0.7f, slotZ(index, vehicleCount) + GarageView.dolly(vehicleCount)) / HoloCamera.RAD
        return ((down - 16f) * 0.6f).coerceIn(0f, 14f) * ((eye - EYE_HEIGHT) / 1.5f).coerceAtMost(1f)
    }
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
        val side = GarageCamera.side(index, count)
        val end = side * -GarageCamera.PARK_ANGLE
        val along = 1f - (1f - p) * (1f - p) * (1f - p) // entra rápido y frena
        val turn = smooth(p, 0.45f, 1f)
        // De camino va casi de espaldas; se abre un poco al lado contrario y gira hacia la plaza
        val travel = if (side > 0) -74f else 74f
        val swing = -side * 0.55f * smooth(p, 0.1f, 0.45f)
        return Pose(
            x = swing * (1f - turn) + GarageCamera.slotX(index, count) * turn,
            z = 2.7f + (GarageCamera.slotZ(index, count) - 2.7f) * along,
            angle = travel + (end - travel) * turn,
            alpha = smooth(p, 0f, 0.12f)
        )
    }
}

/**
 * Desde dónde se mira el garaje. En la vista general la cámara sube ([eye]) y se aleja ([back]) con el número de vehículos,
 * con el encuadre justo para que quepan todos; al acercarse a uno baja casi hasta la altura de una persona.
 */
internal class GarageView(val eye: Float, val back: Float, val focal: Float, val horizon: Float) {
    companion object {
        private const val MIDDLE = 0.49f
        /** Lo que ocupa como mucho, de alto, el garaje entero. */
        private const val SPAN = 0.68f
        /** Metros recorridos desde la entrada hasta que la cámara termina de bajar. */
        private const val DESCENT = 2.2f
        fun dolly(count: Int) = ((GarageCamera.backZ(count) - 10f) * 0.35f).coerceAtLeast(0f)

        fun of(w: Float, h: Float, count: Int, camZ: Float, wide: Float = 1f): GarageView {
            val high = GarageCamera.overviewEye(count); val low = GarageCamera.EYE_HEIGHT + ((high - GarageCamera.EYE_HEIGHT) * 0.25f).coerceAtMost(1.2f)
            val back = dolly(count); val near = GarageCamera.FIRST_SLOT_Z; val base = minOf(w * 0.82f, h * 0.60f) * wide
            // Del techo del coche del fondo a la línea de la plaza de añadir, que es la más cercana
            val top = (high - 2.2f) / (GarageCamera.backZ(count) + back); val bottom = high / (GarageCamera.addZ(count) - 0.8f + back)
            val focal = (base * (near + back) / near).coerceAtMost(h * SPAN / (bottom - top))
            val t = (camZ / DESCENT).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
            fun mix(a: Float, b: Float) = a + (b - a) * t
            return GarageView(mix(high, low), mix(back, 0f), mix(focal, base), mix(h * MIDDLE - (top + bottom) / 2 * focal, h * 0.34f - (low - GarageCamera.EYE_HEIGHT) * base / 6f))
        }
    }
}

/** Proyección en perspectiva de un punto del garaje (metros) a la pantalla (píxeles). */
internal class Projector(val w: Float, val h: Float, val camZ: Float, val view: GarageView, val camX: Float = 0f, val zoom: Float = 1f, val panY: Float = 0f) {
    val vpX = w / 2f
    // Al reducir, el garaje encoge hacia el centro y no hacia el horizonte, que puede quedar muy arriba
    val vpY = view.horizon + panY + (1f - zoom).coerceAtLeast(0f) * (h * 0.49f - view.horizon)
    val f = view.focal * zoom
    val eye get() = view.eye
    /** Hasta qué altura (metros) hay que dibujar las paredes: lo más alto que se llega a ver al fondo. */
    fun visibleTop(zBack: Float) = (view.eye + vpY.coerceAtLeast(0f) * depth(zBack) / f + 0.5f).coerceIn(3f, GarageCamera.CEILING)
    fun depth(z: Float) = (z - camZ + view.back).coerceAtLeast(GarageCamera.NEAR)
    fun x(x: Float, z: Float) = vpX + (x - camX) * f / depth(z)
    fun y(y: Float, z: Float) = vpY + (view.eye - y) * f / depth(z)
    fun pt(x: Float, y: Float, z: Float) = Offset(x(x, z), y(y, z))
    fun scale(z: Float) = f / depth(z)
}

/**
 * Qué coche se ha tocado. Los recuadros de los hologramas son mucho más anchos que los coches y se
 * solapan (el de la izquierda tapaba al del fondo), así que se compara el punto con la silueta de
 * cada coche y gana aquel de cuyo centro está más cerca, en proporción a su tamaño en pantalla.
 */
internal object GarageHit {
    class Target(val index: Int, val x: Float, val floorY: Float, val scale: Float, val halfWidth: Float)
    private const val CENTER = 0.7f
    private const val HALF_HEIGHT = 1.05f

    /** Media anchura visible en metros: el del fondo está de perfil; los de los brazos, girados. */
    fun halfWidth(side: Int, moto: Boolean) = (if (side == 0) 2.4f else 1.65f) * if (moto) 0.6f else 1f

    fun pick(targets: List<Target>, x: Float, y: Float): Int? = targets.map { t ->
        val dx = (x - t.x) / (t.halfWidth * t.scale); val dy = (y - (t.floorY - CENTER * t.scale)) / (HALF_HEIGHT * t.scale)
        t.index to dx * dx + dy * dy
    }.filter { it.second <= 1.35f }.minByOrNull { it.second }?.first
}

/** Color y número de la plaza [index]. */
internal fun GarageStyle.bay(index: Int, count: Int, alpha: Float = 1f, stretch: Float = 1f) =
    HoloBay(if (numbers) "P-%02d".format(java.util.Locale.US, index + 1) else null, theme.bay.copy(alpha = alpha), flip = GarageCamera.side(index, count) > 0, stretch = stretch)

/** La plaza de añadir: de cara y en medio del pasillo. Crece un poco si se ve pequeña, para que el botón quepa dentro. */
internal object AddBay {
    const val HALF_DEPTH = 0.45f
    fun halfWidth(scale: Float, minPx: Float) = (minPx / 2 / scale).coerceIn(1.35f, 3.2f)
    /** Recuadro del botón: lo que ocupa la plaza en pantalla. */
    fun rect(pr: Projector, count: Int, minPx: Float): Rect {
        val z = GarageCamera.addZ(count); val l = halfWidth(pr.scale(z), minPx)
        return Rect(pr.x(-l, z), pr.y(0f, z + HALF_DEPTH), pr.x(l, z), pr.y(0f, z - HALF_DEPTH))
    }
    fun shape(pr: Projector, count: Int, minPx: Float): HoloBay.Shape {
        val z = GarageCamera.addZ(count); val l = halfWidth(pr.scale(z), minPx); val d = HALF_DEPTH
        return HoloBay.Shape(listOf(pr.pt(-l, 0f, z - d), pr.pt(l, 0f, z - d), pr.pt(l, 0f, z + d), pr.pt(-l, 0f, z + d)), pr.scale(z))
    }
    fun visible(camZ: Float, count: Int) = GarageCamera.addZ(count) - camZ > GarageCamera.NEAR + HALF_DEPTH + 0.4f
}

/** Paredes y suelo con el aspecto elegido. El techo queda tan alto que no se ve: arriba solo hay penumbra. */
internal fun DrawScope.drawGarageRoom(count: Int, pr: Projector, accent: Color, selected: Int? = null, style: GarageStyle = GarageStyle()) {
    val camZ = pr.camZ
    val zNear = camZ + GarageCamera.NEAR
    val zBack = GarageCamera.backWallZ(count)
    val W = GarageCamera.WALL_X; val C = pr.visibleTop(zBack)
    val t = style.theme; val lamp = style.lamp()
    fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }

    drawRect(t.ground)
    // Paredes laterales
    drawPath(quad(pr.pt(-W, 0f, zNear), pr.pt(-W, GarageCamera.CEILING, zNear), pr.pt(-W, GarageCamera.CEILING, zBack), pr.pt(-W, 0f, zBack)), Brush.horizontalGradient(listOf(t.wallLow, t.wall), startX = 0f, endX = pr.x(-W, zBack)))
    drawPath(quad(pr.pt(W, 0f, zNear), pr.pt(W, GarageCamera.CEILING, zNear), pr.pt(W, GarageCamera.CEILING, zBack), pr.pt(W, 0f, zBack)), Brush.horizontalGradient(listOf(t.wall, t.wallLow), startX = pr.x(W, zBack), endX = size.width))
    drawWallDecor(pr, t, accent, zNear, zBack, C)
    // Suelo
    val floor = quad(pr.pt(-W, 0f, zNear), pr.pt(W, 0f, zNear), pr.pt(W, 0f, zBack), pr.pt(-W, 0f, zBack))
    drawPath(floor, Brush.verticalGradient(listOf(t.floorFar, t.floor), startY = pr.y(0f, zBack), endY = size.height))
    if (style.floor == GarageFloorStyle.DAMERO) {
        val tile = W * 2 / 7f; val tiles = Path()
        for (row in (zNear / tile).toInt()..(zBack / tile).toInt()) for (col in 0 until 7) if ((row + col) % 2 == 0) {
            val z0 = (row * tile).coerceAtLeast(zNear); val z1 = ((row + 1) * tile).coerceAtMost(zBack); if (z1 <= z0) continue
            val x0 = -W + col * tile
            tiles.addPath(quad(pr.pt(x0, 0f, z0), pr.pt(x0 + tile, 0f, z0), pr.pt(x0 + tile, 0f, z1), pr.pt(x0, 0f, z1)))
        }
        drawPath(tiles, lerp(t.floorFar, Color.White, 0.10f).copy(alpha = 0.55f))
    }
    // Pared del fondo con el portón
    drawPath(quad(pr.pt(-W, 0f, zBack), pr.pt(-W, C, zBack), pr.pt(W, C, zBack), pr.pt(W, 0f, zBack)), t.wall)
    val doorL = pr.x(-2.2f, zBack); val doorR = pr.x(2.2f, zBack); val doorT = pr.y(2.4f, zBack); val doorB = pr.y(0f, zBack)
    drawRect(t.door, topLeft = Offset(doorL, doorT), size = Size(doorR - doorL, doorB - doorT))
    val slats = 7
    for (i in 1 until slats) { val yy = doorT + (doorB - doorT) * i / slats; drawLine(Color.Black.copy(alpha = 0.35f), Offset(doorL, yy), Offset(doorR, yy), strokeWidth = 1.5f) }
    // La luz que cae de lo alto baña el centro de la pared del fondo
    clipPath(quad(pr.pt(-W, 0f, zBack), pr.pt(-W, C, zBack), pr.pt(W, C, zBack), pr.pt(W, 0f, zBack))) {
        drawRect(Brush.radialGradient(listOf(lamp.copy(alpha = 0.12f), Color.Transparent), center = pr.pt(0f, 2.6f, zBack), radius = pr.scale(zBack) * W))
    }

    // Juntas del suelo y pilares entre plazas, que dan la sensación de profundidad
    var z = GarageCamera.FIRST_SLOT_Z - GarageCamera.SLOT_SPACING / 2
    while (z < zBack) {
        if (z > zNear) {
            drawLine(Color.Black.copy(alpha = 0.25f), pr.pt(-W, 0f, z), pr.pt(W, 0f, z), strokeWidth = 1f)
            // Pilares con franjas de peligro abajo
            listOf(-W, W).forEach { px ->
                val inner = if (px < 0) px + 0.35f else px - 0.35f
                val p1 = pr.pt(px, 0f, z); val p2 = pr.pt(inner, C, z)
                drawRect(t.pillar, topLeft = Offset(minOf(p1.x, p2.x), p2.y), size = Size(abs(p2.x - p1.x), p1.y - p2.y))
                val stripeTop = pr.y(0.6f, z)
                drawRect(t.bay.copy(alpha = 0.75f), topLeft = Offset(minOf(p1.x, p2.x), stripeTop), size = Size(abs(p2.x - p1.x), p1.y - stripeTop))
                val dark = 4
                for (k in 0 until dark) { val yy = stripeTop + (p1.y - stripeTop) * (k + 0.5f) / dark; drawLine(Color.Black.copy(alpha = 0.7f), Offset(minOf(p1.x, p2.x), yy), Offset(maxOf(p1.x, p2.x), yy - (p1.y - stripeTop) / dark * 0.6f), strokeWidth = (p1.y - stripeTop) / dark * 0.35f) }
            }
        }
        z += GarageCamera.SLOT_SPACING
    }
    // Las paredes suben hasta perderse de vista
    val dark = pr.y(6.5f, zBack).coerceAtLeast(0f); val lit = pr.y(2.2f, zBack).coerceAtLeast(dark + 1f)
    drawRect(Brush.verticalGradient(0f to t.ground, (dark / lit * 0.6f).coerceIn(0.01f, 0.9f) to t.ground.copy(alpha = 0.82f), 1f to Color.Transparent, startY = 0f, endY = lit), size = Size(size.width, lit))
    // Charcos de luz en el pasillo; un suelo pulido brilla más
    val glow = if (style.floor == GarageFloorStyle.PULIDO) 0.20f else 0.08f
    var lz = GarageCamera.FIRST_SLOT_Z
    while (lz < zBack) {
        if (lz > zNear + 0.9f) {
            val c = pr.pt(0f, 0f, lz); val rx = pr.scale(lz) * 2.6f; val ry = (pr.y(0f, lz - 1.1f) - pr.y(0f, lz + 1.1f)) / 2
            if (ry > 1f) scale(1f, ry / rx, pivot = c) { drawCircle(Brush.radialGradient(listOf(lamp.copy(alpha = glow), Color.Transparent), center = c, radius = rx), radius = rx, center = c) }
        }
        lz += GarageCamera.SLOT_SPACING
    }
    // Guía luminosa del suelo en forma de U
    val zU = GarageCamera.backZ(count) - if (GarageCamera.hasHead(count)) 2.3f else 0f // sin pisar la plaza del fondo
    val uStart = maxOf(zNear + 0.2f, if (camZ < 1f) GarageCamera.ADD_Z + AddBay.HALF_DEPTH + 0.25f else 0f)
    if (count > 0 && zU > uStart) {
        val u = Path().apply {
            val a = pr.pt(-1.05f, 0f, uStart); val b = pr.pt(-1.05f, 0f, zU); val c = pr.pt(1.05f, 0f, zU); val d = pr.pt(1.05f, 0f, uStart)
            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y)
        }
        drawPath(u, accent.copy(alpha = 0.07f), style = Stroke(width = 12.dp.toPx(), join = StrokeJoin.Round))
        drawPath(u, accent.copy(alpha = 0.16f), style = Stroke(width = 5.dp.toPx(), join = StrokeJoin.Round))
        drawPath(u, accent.copy(alpha = 0.75f), style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round))
    }
    // Proyector bajo cada coche. Su plaza la pinta el holograma, que sabe por dónde pisa
    for (index in 0 until count) {
        val zc = GarageCamera.slotZ(index, count)
        if (zc <= zNear + 0.5f) continue
        val c = pr.pt(GarageCamera.slotX(index, count), 0f, zc)
        val rx = pr.scale(zc) * (if (GarageCamera.side(index, count) == 0) 2.4f else 1.7f); val ry = pr.scale(zc) * 0.4f
        drawOval(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent), center = c, radius = rx), topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2, ry * 2))
        // El seleccionado se marca con un anillo en el suelo, solo bajo él: no pisa a los vecinos
        if (index == selected) {
            val sx = rx * 1.08f; val sy = pr.scale(zc) * 0.85f
            drawOval(Color.White.copy(alpha = 0.18f), topLeft = Offset(c.x - sx, c.y - sy), size = Size(sx * 2, sy * 2))
            drawOval(Color.White, topLeft = Offset(c.x - sx, c.y - sy), size = Size(sx * 2, sy * 2), style = Stroke(3.dp.toPx()))
        }
    }
}

/** Ladrillo, paneles o tubos de neón en las paredes laterales. */
private fun DrawScope.drawWallDecor(pr: Projector, t: GarageTheme, accent: Color, zNear: Float, zBack: Float, C: Float) {
    if (t.decor == WallDecor.NONE) return
    val W = GarageCamera.WALL_X
    for (x in listOf(-W, W)) {
        fun Path.line(y0: Float, z0: Float, y1: Float, z1: Float) { val a = pr.pt(x, y0, z0); val b = pr.pt(x, y1, z1); moveTo(a.x, a.y); lineTo(b.x, b.y) }
        when (t.decor) {
            WallDecor.STRIPS -> for ((y, c) in listOf(2.75f to accent, 0.35f to t.lamp)) {
                val tube = Path().apply { line(y, zNear, y, zBack) }
                drawPath(tube, c.copy(alpha = 0.12f), style = Stroke(9.dp.toPx())); drawPath(tube, c.copy(alpha = 0.28f), style = Stroke(4.dp.toPx())); drawPath(tube, lerp(c, Color.White, 0.5f), style = Stroke(1.2.dp.toPx()))
            }
            WallDecor.BRICKS -> {
                val joints = Path(); val h = 0.41f; val rows = (C / h).toInt() + 1
                for (r in 1 until rows) joints.line(r * h, zNear, r * h, zBack)
                for (r in 0 until rows) { var z = kotlin.math.floor(zNear) + if (r % 2 == 0) 0f else 0.5f; while (z < zBack) { if (z > zNear) joints.line(r * h, z, (r + 1) * h, z); z += 1f } }
                drawPath(joints, Color.Black.copy(alpha = 0.30f), style = Stroke(1.dp.toPx()))
            }
            WallDecor.KERBS -> {
                // Piano rojo y blanco a lo largo del zócalo y franja de escudería
                val red = Path(); val white = Path(); var z = kotlin.math.floor(zNear); var i = z.toInt()
                while (z < zBack) {
                    val z0 = maxOf(z, zNear); val z1 = minOf(z + 1f, zBack)
                    val a = pr.pt(x, 0f, z0); val b = pr.pt(x, 0.45f, z0); val c = pr.pt(x, 0.45f, z1); val d = pr.pt(x, 0f, z1)
                    (if (i % 2 == 0) red else white).apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
                    z += 1f; i++
                }
                drawPath(red, Color(0xFFD50A1E)); drawPath(white, Color(0xFFE8E8E8))
                val band = Path().apply { line(2.1f, zNear, 2.1f, zBack) }
                drawPath(band, Color(0xFFD50A1E).copy(alpha = 0.8f), style = Stroke(3.dp.toPx())); drawPath(Path().apply { line(1.9f, zNear, 1.9f, zBack) }, Color.White.copy(alpha = 0.6f), style = Stroke(1.dp.toPx()))
            }
            else -> {
                val joints = Path()
                joints.line(1.35f, zNear, 1.35f, zBack); joints.line(2.9f, zNear, 2.9f, zBack)
                var z = kotlin.math.floor(zNear); while (z < zBack) { if (z > zNear) joints.line(0f, z, C, z); z += 2f }
                drawPath(joints, Color.Black.copy(alpha = 0.35f), style = Stroke(1.5.dp.toPx()))
                val trim = Path().apply { line(1.30f, zNear, 1.30f, zBack) }
                drawPath(trim, accent.copy(alpha = 0.45f), style = Stroke(1.dp.toPx()))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GarageFirstPerson(
    vehicles: List<Vehicle>,
    loading: Boolean,
    recent: List<Expense>,
    selectedId: Long?,
    modifier: Modifier = Modifier,
    onOpen: (Vehicle) -> Unit,
    onSelect: (Vehicle) -> Unit,
    onQuickRefuel: (Vehicle) -> Unit,
    onQuickKm: (Vehicle) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onRecent: () -> Unit,
    onSmartView: (() -> Unit)?,
    onOpenExpense: (Expense) -> Unit,
    onCancelSelection: () -> Unit,
    onSimpleView: () -> Unit,
    onEditSelected: (Vehicle) -> Unit,
    onDeleteSelected: (Vehicle) -> Unit,
    onMainSelected: (Vehicle) -> Unit
) {
    val count = vehicles.size
    val prefs = LocalUserPrefs.current
    val style = remember(prefs) { GarageStyle.of(prefs) }
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    // Al volver de otra pantalla, la cámara sigue donde se dejó
    val camZ = rememberSaveable(saver = CameraSaver) { Animatable(0f) }
    val camX = rememberSaveable(saver = CameraSaver) { Animatable(0f) }
    var focus by rememberSaveable { mutableIntStateOf(0) }
    // Vista general: cámara centrada en la boca de la U, con todos los coches a la vista
    var overview by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(count) {
        if (loading) return@LaunchedEffect
        focus = focus.coerceIn(0, (count - 1).coerceAtLeast(0))
        camZ.snapTo(camZ.value.coerceIn(0f, GarageCamera.maxWalk(count)))
    }
    // Ampliación con dos dedos y desplazamiento vertical de la vista ampliada
    val zoom = rememberSaveable(saver = CameraSaver) { Animatable(1f) }
    val panY = rememberSaveable(saver = CameraSaver) { Animatable(0f) }
    var frame by remember { mutableStateOf(Size.Zero) }
    fun panLimits(z: Float) = -(z - 1f).coerceAtLeast(0f) * frame.height * 0.8f to (z - 1f).coerceAtLeast(0f) * frame.height * 0.25f
    fun clampPan(v: Float, z: Float) = panLimits(z).let { (lo, hi) -> v.coerceIn(lo, hi) }
    fun projector() = Projector(frame.width, frame.height, camZ.value, GarageView.of(frame.width, frame.height, count, camZ.value), camX.value, zoom.value, panY.value)
    fun clampX(x: Float) = x.coerceIn(-GarageCamera.MAX_LOOK, GarageCamera.MAX_LOOK)
    fun clampZ(z: Float) = z.coerceIn(0f, GarageCamera.maxWalk(count))
    /** Profundidad de referencia: lo que se arrastra se mueve con el dedo a esa distancia. */
    fun refDepth() = (GarageCamera.slotZ(focus, count.coerceAtLeast(1)) - camZ.value + GarageView.dolly(count) * (1f - camZ.value / 2.2f).coerceAtLeast(0f)).coerceIn(3f, 20f)
    fun zoomTo(target: Float, at: Offset) {
        val pr = projector(); val z = target.coerceIn(GarageCamera.MIN_ZOOM, GarageCamera.MAX_ZOOM); val r = z / zoom.value
        // El punto entre los dedos se queda donde está
        val x = clampX(camX.value + (at.x - pr.vpX) / pr.f * refDepth() * (1f - 1f / r))
        val y = clampPan(at.y - pr.view.horizon - (at.y - pr.vpY) * r, z)
        scope.launch { zoom.snapTo(z); camX.snapTo(x); panY.snapTo(y) }
    }
    fun resetZoom() { scope.launch { if (reduceMotion) { zoom.snapTo(1f); panY.snapTo(0f) } else { launch { zoom.animateTo(1f, tween(500)) }; launch { panY.animateTo(0f, tween(500)) } } } }
    fun moveCamera(z: Float, x: Float) {
        resetZoom()
        scope.launch { if (reduceMotion) camZ.snapTo(z) else camZ.animateTo(z, tween(700, easing = FastOutSlowInEasing)) }
        scope.launch { if (reduceMotion) camX.snapTo(x) else camX.animateTo(x, tween(700, easing = FastOutSlowInEasing)) }
    }
    fun goTo(index: Int) { focus = index; overview = false; moveCamera(GarageCamera.walkTo(index, count), GarageCamera.lookAt(index, count)) }
    fun goOverview() { overview = true; focus = 0; moveCamera(0f, 0f) }
    /** Tras mover la vista a mano se queda donde está; solo cambia qué coche es «el que tienes delante». */
    fun settle() {
        if (count == 0) return
        overview = camZ.targetValue < 0.5f && abs(camX.targetValue) < 0.4f && zoom.targetValue < 1.05f
        val pr = projector()
        focus = if (overview) 0 else vehicles.indices.filter { GarageCamera.slotZ(it, count) - camZ.value > GarageCamera.NEAR + 0.6f }.minByOrNull {
            val z = GarageCamera.slotZ(it, count); val c = pr.pt(GarageCamera.slotX(it, count), 0.7f, z)
            (Offset(frame.width / 2, frame.height * 0.45f) - c).getDistance() / pr.scale(z).coerceAtLeast(1f).let { s -> kotlin.math.sqrt(s) }
        } ?: focus
    }

    // Entrada de los coches al abrir la app (milisegundos de la maniobra; al acabar, infinito)
    val parkingAnim = prefs.parkingAnim
    // Mientras entran no hay plazas que tocar: con un lector de pantalla se empieza ya aparcado
    val context = LocalContext.current
    val playIntro = remember { GarageIntro.pending && !usesScreenReader(context) && !reduceMotion && parkingAnim != "NO" }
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

    // Alto real de cada rótulo: un nombre largo ocupa varias líneas, que crecen hacia arriba
    val nameHeights = remember { HashMap<Long, Int>() }
    fun nameArea(pr: Projector, i: Int) = nameRect(pr, i, count, frame.width).let { it.copy(top = minOf(it.top, it.bottom - (nameHeights[vehicles[i].id] ?: 0))) }
    fun carAt(at: Offset): Int? {
        if (!introDone || frame == Size.Zero) return null
        val pr = projector()
        val visible = (0 until count).filter { GarageCamera.slotZ(it, count) - camZ.value >= GarageCamera.NEAR + 0.6f }
        // El nombre de un coche también vale para tocarlo
        visible.firstOrNull { i -> prefs.garageNames && showsName(i, focus, overview, camZ.value, count) && nameArea(pr, i).contains(at) }?.let { return it }
        return GarageHit.pick(visible.map { i ->
            val side = GarageCamera.side(i, count); val z = GarageCamera.slotZ(i, count); val c = pr.pt(GarageCamera.slotX(i, count), 0f, z)
            GarageHit.Target(i, c.x, c.y, pr.scale(z), GarageHit.halfWidth(side, CarCatalog.bodyStyleFor(vehicles[i].brand, vehicles[i].model) == BodyStyle.MOTO))
        }, at.x, at.y)
    }

    // La escena 3D tiene coordenadas absolutas: no se refleja en árabe (solo su panel inferior)
    val outerDirection = LocalLayoutDirection.current
    val bottomSpace = LocalBottomSpace.current
    Column(modifier.background(style.theme.ground)) {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().clipToBounds()
                .onSizeChanged { frame = Size(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(count, vehicles) {
                    detectTapGestures(
                        onTap = { at -> carAt(at)?.let { focus = it; onOpen(vehicles[it]) } },
                        onLongPress = { at -> carAt(at)?.let { focus = it; onSelect(vehicles[it]) } }
                    )
                }
                .pointerInput(count) {
                    // Un dedo: la escena va con él (hacia abajo se acerca, hacia arriba se ve desde más atrás). Dos dedos: ampliar y mover la vista
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val tracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                        var moved = false; var pinched = false; var travel = Offset.Zero
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.changes.none { it.pressed }) break
                            val fingers = e.changes.count { it.pressed && it.previousPressed }
                            val pan = e.calculatePan(); val pinch = e.calculateZoom()
                            if (!moved) {
                                if (e.changes.any { it.isConsumed }) { if (fingers <= 1) break }
                                travel += pan
                                moved = travel.getDistance() > viewConfiguration.touchSlop || (fingers > 1 && abs(pinch - 1f) > 0.01f)
                                if (!moved) continue
                            }
                            if (fingers > 1) { pinched = true; zoomTo(zoom.value * pinch, e.calculateCentroid()) }
                            else tracker.addPosition(e.changes[0].uptimeMillis, e.changes[0].position)
                            val x = clampX(camX.value - pan.x / projector().f * refDepth())
                            // Ampliado, el dedo mueve la vista; al llegar al borde sigue caminando
                            val y = clampPan(panY.value + pan.y, zoom.value); val rest = pan.y - (y - panY.value)
                            val z = if (fingers > 1) camZ.value else clampZ(camZ.value + rest / size.height * 9f)
                            scope.launch { camX.snapTo(x); panY.snapTo(y); camZ.snapTo(z) }
                            e.changes.forEach { it.consume() }
                        }
                        if (moved && !pinched && !reduceMotion) {
                            val v = tracker.calculateVelocity()
                            val decay = exponentialDecay<Float>(frictionMultiplier = 1.8f)
                            camX.updateBounds(-GarageCamera.MAX_LOOK, GarageCamera.MAX_LOOK); camZ.updateBounds(0f, GarageCamera.maxWalk(count))
                            val vx = -v.x / projector().f * refDepth(); val vz = if (zoom.value > 1.05f) 0f else v.y / size.height * 9f
                            scope.launch { camX.animateDecay(vx, decay); settle() }
                            scope.launch { camZ.animateDecay(vz, decay); settle() }
                        } else if (moved) scope.launch { settle() }
                    }
                }
                .semantics {
                    isTraversalGroup = true
                    contentDescription = I18n.tr("Garaje en 3D. Vehículos: $count")
                    // Lo que se hace arrastrando y pellizcando, también desde el menú de acciones del lector de pantalla
                    val middle = Offset(frame.width / 2, frame.height * 0.45f)
                    customActions = listOfNotNull(
                        spokenAction("Cambiar al garaje sencillo", onSimpleView),
                        if (count > 0) spokenAction("Ampliar") { zoomTo(zoom.value * 1.5f, middle) } else null,
                        if (count > 0) spokenAction("Reducir") { zoomTo(zoom.value / 1.5f, middle) } else null,
                        if (count > 0) spokenAction("Ver todo el garaje", ::goOverview) else null
                    )
                }
        ) {
            val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            val cam = camZ.value
            val cx = camX.value
            val pr = Projector(wPx, hPx, cam, GarageView.of(wPx, hPx, count, cam), cx, zoom.value, panY.value)
            // Al cambiar de coche o de ambiente, las luces viran de un color a otro
            val accent by animateColorAsState(style.accent(vehicles.getOrNull(focus)?.let { parseHoloColor(it.colorHex) }), if (reduceMotion) snap() else tween(500), label = "luz")
            val selectedIndex = vehicles.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 }
            Canvas(Modifier.fillMaxSize()) { drawGarageRoom(count, pr, accent, selectedIndex, style) }

            // Rótulo luminoso del garaje, colgado del techo a la entrada
            Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp, start = 64.dp, end = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val textScale = fontScaleFor(prefs.fontSize); val owner = prefs.ownerName.trim(); val sign = style.light.color ?: HoloCyan
                Text(
                    if (owner.isEmpty()) "GARAJE" else "GARAJE DE ${owner.uppercase()}", color = sign, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                    fontSize = (if (owner.length > 9) 14.sp else 18.sp) * textScale.coerceAtMost(1.2f), letterSpacing = if (owner.isEmpty()) 6.sp else 1.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    // Tocar el rótulo deshace la ampliación y vuelve a enseñar todas las plazas
                    modifier = Modifier.border(1.dp, sign.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall).background(Color.Black.copy(alpha = 0.5f))
                        .clickable(enabled = count > 0, onClickLabel = tr("Ver todo el garaje"), onClick = ::goOverview).padding(horizontal = 12.dp, vertical = 2.dp)
                )
                Text(
                    if (loading) "CARGANDO…" else if (count == 0) "SIN VEHÍCULOS" else "$count ${if (count == 1) "VEHÍCULO" else "VEHÍCULOS"} · $count ${if (count == 1) "PLAZA OCUPADA" else "PLAZAS OCUPADAS"}",
                    color = garageText(0.8f), fontFamily = FontFamily.Monospace, fontSize = 10.sp * textScale, lineHeight = 14.sp * textScale, letterSpacing = 1.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.background(Color.Black.copy(alpha = if (prefs.highContrast) 1f else 0.35f)).padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }

            // Plazas, de la más lejana a la más cercana (las cercanas tapan a las lejanas)
            val slots = remember(count) { (0 until count).sortedByDescending { GarageCamera.slotZ(it, count) } }
            if (!loading) slots.forEach { index ->
                val side = GarageCamera.side(index, count)
                val z = GarageCamera.slotZ(index, count)
                val depth = z - cam
                if (depth < GarageCamera.NEAR + 0.6f) return@forEach
                val sc = pr.scale(z)
                val center = pr.pt(GarageCamera.slotX(index, count), 0f, z)
                val fade = ((depth - 1.6f) / 1.2f).coerceIn(0f, 1f) * (1f - ((depth - 26f) / 14f).coerceIn(0f, 0.5f))
                val v = vehicles[index]
                // Durante la entrada, el mismo coche recorre el pasillo hasta su plaza
                val p = if (introDone) 1f else GarageIntro.progress(index, count, introMs.value)
                val pose = if (p < 1f) GarageIntro.pose(index, count, p) else null
                val at = pose?.let { pr.pt(it.x, 0f, it.z) } ?: center
                key(v.id) { ParkedCar(
                    vehicle = v, bayNumber = index + 1, side = side, x = at.x, floorY = at.y,
                    scale = (pose?.let { pr.scale(it.z) } ?: sc) * (if (side == 0) 1.12f else 1f), alpha = pose?.alpha ?: fade,
                    angle = pose?.angle ?: (side * -GarageCamera.PARK_ANGLE), parked = pose == null, scanIn = !playIntro, reflect = style.floor == GarageFloorStyle.PULIDO,
                    bay = style.bay(index, count, stretch = if (side == 0) 1f else 1.35f), tip = GarageCamera.tip(index, count),
                    nameAt = if (prefs.garageNames && showsName(index, focus, overview, cam, count)) nameRect(pr, index, count, wPx) else null, nameAlpha = fade, onNameHeight = { nameHeights[v.id] = it },
                    selected = selectedId == v.id,
                    actions = listOf(
                        spokenAction(if (Charging.isElectric(v)) "Recargar" else "Repostar") { onQuickRefuel(v) }, spokenAction("Actualizar kilómetros") { onQuickKm(v) },
                        spokenAction(if (v.isFavorite) "Quitar como principal" else "Poner como principal") { onMainSelected(v) },
                        spokenAction("Editar") { onEditSelected(v) }, spokenAction("Borrar") { onDeleteSelected(v) }
                    ),
                    onClick = { focus = index; onOpen(v) }, onLongClick = { focus = index; onSelect(v) }
                ) }
            }
            // La plaza de añadir se dibuja la última: ningún coche tapa su botón
            if (!loading && AddBay.visible(cam, count)) AddVehicleBay(pr, count, if (camZ.value > 0f) ((GarageCamera.addZ(count) - cam - 2f) / 1.2f).coerceIn(0f, 1f) else 1f, onAdd)

            // Un toque durante la entrada la da por terminada
            if (!introDone && count > 0) Box(
                Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = tr("Saltar animación")) { introDone = true }
            )

            // Caja de control colgada del techo: abre los ajustes
            GarageControlBox(onSettings, Modifier.align(Alignment.TopEnd).padding(end = 10.dp))

            // En la pared contraria, el paso a la vista inteligente
            if (onSmartView != null) SmartViewButton(onSmartView, Modifier.align(Alignment.TopStart).padding(start = 10.dp))

            if (loading) SpeedometerLoader(Modifier.align(Alignment.Center))
            else if (count == 0) {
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

            // Panel flotante con el vehículo que tienes delante y, si hay sitio en el suelo, lo último apuntado
            val showRecent = overview && introDone && selectedId == null && recent.isNotEmpty() && maxHeight >= 640.dp
            (vehicles.firstOrNull { it.id == selectedId } ?: vehicles.getOrNull(focus))?.let { v ->
                Column(Modifier.align(Alignment.BottomCenter).semantics { isTraversalGroup = true; traversalIndex = count + 2f }.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp + bottomSpace), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompositionLocalProvider(LocalLayoutDirection provides outerDirection) {
                        AnimatedVisibility(showRecent, enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(), exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically()) {
                            GarageRecent(recent, vehicles, accent, onRecent, onOpenExpense)
                        }
                        if (selectedId == v.id) GarageSelectionBar(holoDisplayName(v), v.isFavorite, onCancelSelection, { onMainSelected(v) }, { onEditSelected(v) }, { onDeleteSelected(v) })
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

/** Acción con nombre para el menú del lector de pantalla. */
private fun spokenAction(label: String, action: () -> Unit) = CustomAccessibilityAction(I18n.tr(label)) { action(); true }

private fun usesScreenReader(context: Context): Boolean =
    androidx.core.content.ContextCompat.getSystemService(context, android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

/** Texto claro sobre el garaje, atenuado salvo con alto contraste. */
@Composable
private fun garageText(alpha: Float = 1f): Color = if (LocalUserPrefs.current.highContrast) Color.White else GarageText.copy(alpha = alpha)

/** Fondo y borde de los paneles del garaje: negro opaco y borde blanco con alto contraste. */
@Composable
private fun Modifier.garagePanel(fill: Brush, edge: Brush): Modifier {
    val strong = LocalUserPrefs.current.highContrast; val shape = RoundedCornerShape(22.dp)
    return if (strong) background(Color.Black, shape).border(2.dp, Color.White, shape) else background(fill, shape).border(1.dp, edge, shape)
}

private val CameraSaver = Saver<Animatable<Float, AnimationVector1D>, Float>(save = { it.value }, restore = { Animatable(it) })

/** Los últimos registros de todos los coches, a un toque de abrirlos. */
@Composable
internal fun GarageRecent(recent: List<Expense>, vehicles: List<Vehicle>, accent: Color, onAll: () -> Unit, onOpen: (Expense) -> Unit) {
    val prefs = LocalUserPrefs.current
    val names = remember(vehicles) { vehicles.associate { it.id to holoDisplayName(it) } }
    Column(Modifier.fillMaxWidth().garagePanel(SolidColor(Color(0xCC12171C)), Brush.verticalGradient(listOf(accent.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f)))).padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Últimos registros", color = GarageText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onAll) { Text("Ver todos", color = accent) }
        }
        recent.take(3).forEach { e ->
            val color = lerp(LocalCategoryColors.current.forCategory(e.category), Color.White, 0.2f)
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = tr("Editar")) { onOpen(e) }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (Charging.isCharge(e)) Icons.Default.EvStation else InterventionKind.of(e).icon(), null, tint = color, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title, color = GarageText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(RecentLogic.dayLabel(e.dateMillis, System.currentTimeMillis()) ?: formatDate(e.dateMillis, prefs), names[e.vehicleId]).joinToString(" · "), color = garageText(0.7f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text(formatMoney(e.totalCost, prefs), color = GarageText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
        }
    }
}

/** El nombre se ve en el coche enfocado y, al acercarse, en los que quedan a mano. */
private fun showsName(index: Int, focus: Int, overview: Boolean, cam: Float, count: Int): Boolean =
    index == focus || (overview && count <= 3) || (!overview && GarageCamera.slotZ(index, count) - cam < 7.2f && GarageCamera.side(index, count) != GarageCamera.side(focus, count))

/** Recuadro del nombre, colgado sobre el coche y siempre dentro de la pantalla. */
private fun nameRect(pr: Projector, index: Int, count: Int, maxX: Float): Rect {
    val z = GarageCamera.slotZ(index, count); val sc = pr.scale(z); val side = GarageCamera.side(index, count)
    val w = minOf(maxX * 0.42f, 420f.coerceAtLeast(maxX * 0.36f)); val h = maxX * 0.055f
    val x = (pr.x(side * 2.9f, z) - w / 2).coerceIn(4f, (maxX - w - 4f).coerceAtLeast(4f))
    val y = pr.y(0f, z) - sc * 2.25f - if (side == 0 && count <= 3) h * 0.9f else 0f
    return Rect(x, y, x + w, y + h)
}

/** Coche aparcado en su plaza: holograma girado en espiga y su nombre encima. Los toques los reparte la escena. */
@Composable
private fun ParkedCar(
    vehicle: Vehicle, bayNumber: Int, side: Int, x: Float, floorY: Float, scale: Float, alpha: Float,
    angle: Float, parked: Boolean, scanIn: Boolean, reflect: Boolean, bay: HoloBay, tip: Float, nameAt: Rect?, nameAlpha: Float, onNameHeight: (Int) -> Unit,
    selected: Boolean, actions: List<CustomAccessibilityAction>, onClick: () -> Unit, onLongClick: () -> Unit
) {
    val density = LocalDensity.current; val prefs = LocalUserPrefs.current
    val tint = remember(vehicle.colorHex) { parseHoloColor(vehicle.colorHex) ?: HoloCyan }
    // Contenedor del holograma: con 5,7 m de ancho el coche (≈4,5 m) sale a escala; su suelo queda al 62 % de la altura.
    // Se compone a un tamaño fijo por tramos y la cámara solo lo escala: al moverse no hay que volver a medirlo ni pintarlo
    val boxW = 5.7f * scale
    val baseW = CarBox.baseFor(boxW); val baseH = baseW * CarBox.ASPECT
    Box(
        Modifier
            .offset { IntOffset((x - baseW / 2).roundToInt(), (floorY - baseH * CarBox.FLOOR).roundToInt()) }
            .wrapContentSize(Alignment.TopStart, unbounded = true) // de cerca es más ancho que la pantalla
            .size(with(density) { baseW.toDp() }, with(density) { baseH.toDp() })
            .graphicsLayer {
                val k = boxW / baseW
                this.alpha = alpha
                transformOrigin = TransformOrigin(0.5f, CarBox.FLOOR)
                rotationY = angle
                scaleX = if (side > 0) -k else k // los de la derecha miran hacia el pasillo
                scaleY = k
                cameraDistance = 10f * density.density / k
            }
    ) {
        VehicleHologram(vehicle = vehicle, tint = tint, interactive = false, showStage = false, scanIn = scanIn, reflect = reflect, mirrored = side > 0, bay = bay.takeIf { parked }, tip = tip,
            // Lo que dice el dibujo ya lo dice su plaza: así cada coche se lee una sola vez
            modifier = Modifier.fillMaxSize().semantics { hideFromAccessibility() })
    }
    if (!parked) return
    // Acciones para lectores de pantalla, ceñidas a la silueta del coche
    val half = GarageHit.halfWidth(side, false) * scale
    val name = holoDisplayName(vehicle)
    Box(
        Modifier.offset { IntOffset((x - half).roundToInt(), (floorY - scale * 1.6f).roundToInt()) }
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .size(with(density) { (half * 2).toDp() }, with(density) { (scale * 1.8f).toDp() })
            .testTag("plaza-$bayNumber")
            .semantics {
                contentDescription = I18n.tr("Plaza $bayNumber") + ": " + name
                stateDescription = listOfNotNull(if (vehicle.isFavorite) I18n.tr("Principal") else null, vehicle.currentKm?.let { formatDistance(it, prefs) }).joinToString(", ")
                this.selected = selected; role = androidx.compose.ui.semantics.Role.Button
                traversalIndex = bayNumber.toFloat(); customActions = actions // en orden de plaza, no de lejos a cerca
                onClick(I18n.tr("Abrir panel")) { onClick(); true }; onLongClick(I18n.tr("Seleccionar")) { onLongClick(); true }
            }
    )
    if (nameAt != null) Box(
        Modifier.offset { IntOffset(nameAt.left.roundToInt(), nameAt.top.roundToInt()) }
            .size(with(density) { nameAt.width.toDp() }, with(density) { nameAt.height.toDp() }).graphicsLayer { this.alpha = nameAlpha },
        contentAlignment = Alignment.BottomCenter
    ) {
        Text(
            name.uppercase(), color = GarageText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp * fontScaleFor(prefs.fontSize), lineHeight = 13.sp * fontScaleFor(prefs.fontSize),
            textAlign = TextAlign.Center, modifier = Modifier.semantics { hideFromAccessibility() }.wrapContentHeight(Alignment.Bottom, unbounded = true).onSizeChanged { onNameHeight(it.height) }.background(Color.Black.copy(alpha = if (prefs.highContrast) 1f else 0.45f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
    if (selected) Icon(
        Icons.Default.CheckCircle, contentDescription = null, tint = Color.White,
        modifier = Modifier.offset { IntOffset((x - 14 * density.density).roundToInt(), (floorY + scale * 0.05f).roundToInt()) }.size(28.dp).background(GarageFloorDark, CircleShape)
    )
}

/** Medidas del recuadro de un coche aparcado. */
internal object CarBox {
    const val ASPECT = 0.72f
    /** Altura del suelo dentro del recuadro. */
    const val FLOOR = 0.62f
    private const val STEP = 1.4f
    /** Ancho de composición para un ancho en pantalla: el escalón superior, para que nunca se vea borroso. */
    fun baseFor(width: Float): Float {
        if (width <= 0f) return 1f
        var base = 120f
        while (base < width) base *= STEP
        while (base / STEP >= width) base /= STEP
        return base
    }
}

/** Paso a la vista inteligente, colgado en la pared izquierda. */
@Composable
private fun SmartViewButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.padding(top = top).background(Color(0xCC20262C), shape).border(1.dp, HoloCyan.copy(alpha = 0.35f), shape)) {
        IconButton(onClick = onClick) { Icon(Icons.Default.AutoAwesome, contentDescription = tr("Vista inteligente"), tint = HoloCyan) }
    }
}

/** Plaza de añadir: apenas una línea discontinua en el suelo con el botón dentro. No cuenta como plaza del garaje. */
@Composable
private fun AddVehicleBay(pr: Projector, count: Int, alpha: Float, onAdd: () -> Unit) {
    val density = LocalDensity.current; val prefs = LocalUserPrefs.current; val strong = prefs.highContrast
    val fontScale = fontScaleFor(prefs.fontSize).coerceAtMost(1.3f)
    val minPx = with(density) { (150.dp * fontScale).toPx() }
    val area = AddBay.rect(pr, count, minPx); val line = garageText(0.28f)
    Canvas(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) { drawBay(AddBay.shape(pr, count, minPx), HoloBay(null, line), dashed = true) }
    // En pantallas pequeñas o con el garaje lejos la plaza es baja: la zona de toque no baja de 48 dp
    val h = maxOf(area.height, with(density) { 48.dp.toPx() })
    Box(
        Modifier.offset { IntOffset(area.left.roundToInt(), (area.center.y - h / 2).roundToInt()) }
            .size(with(density) { area.width.toDp() }, with(density) { h.toDp() }).graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(12.dp)).testTag("plaza-nueva")
            .semantics(mergeDescendants = true) { traversalIndex = count + 1f }
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onAdd),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Add, contentDescription = null, tint = garageText(0.7f), modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
            Text("Añadir vehículo", color = garageText(0.7f), fontSize = 12.sp * fontScale, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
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
private fun GarageSelectionBar(name: String, main: Boolean, onCancel: () -> Unit, onMain: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().garagePanel(SolidColor(Color(0xE61E252D)), SolidColor(MaterialTheme.colorScheme.primary)).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onCancel) { Icon(Icons.Default.Close, contentDescription = tr("Cancelar"), tint = GarageText) }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text("1 seleccionado", color = garageText(0.75f), style = MaterialTheme.typography.labelMedium)
            Text(name, color = GarageText, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onMain) { Icon(if (main) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = tr(if (main) "Quitar como principal" else "Poner como principal"), tint = Color(0xFFFFD54F)) }
        IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = tr("Editar"), tint = GarageText) }
        IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = tr("Borrar"), tint = Color(0xFFFF6B6B)) }
    }
}

/**
 * Panel inferior con el coche que tienes delante: datos, acciones rápidas y paso a la plaza anterior/siguiente.
 * Los textos nunca se recortan: ocupan las líneas que necesiten y las acciones van debajo si la pantalla es estrecha.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GarageHud(
    vehicle: Vehicle, index: Int, count: Int, canGoBack: Boolean,
    onPrev: () -> Unit, onNext: () -> Unit, onOpen: () -> Unit, onQuickKm: () -> Unit, onQuickRefuel: () -> Unit
) {
    val prefs = LocalUserPrefs.current
    val carTint = remember(vehicle.colorHex) { parseHoloColor(vehicle.colorHex) ?: HoloCyan }
    val tint = if (prefs.highContrast) Color.White else carTint
    val bodyStyle = remember(vehicle.brand, vehicle.model, vehicle.modelYear) { CarDesigns.designFor(vehicle.brand, vehicle.model, vehicle.modelYear).body }
    val electric = Charging.isElectric(vehicle)
    @Composable fun Buttons(modifier: Modifier) {
        HudAction("Kilómetros", tr("Actualizar kilómetros"), Icons.Default.AddRoad, tint, modifier, onQuickKm)
        HudAction(if (electric) "Recargar" else "Repostar", tr(if (electric) "Recarga rápida" else "Repostaje rápido"), if (electric) Icons.Default.EvStation else Icons.Default.LocalGasStation, tint, modifier, onQuickRefuel)
    }
    @Composable fun Actions(modifier: Modifier, stacked: Boolean = false) =
        if (stacked) Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) { Buttons(Modifier.fillMaxWidth()) }
        else Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Buttons(Modifier.weight(1f)) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().testTag("tarjeta-garaje")
            .garagePanel(Brush.verticalGradient(listOf(Color(0xCC1E252D), Color(0xE0101418))), Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f))))
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        val room = maxWidth / LocalDensity.current.fontScale // con letra grande cabe menos
        val wide = room >= 600.dp
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, enabled = canGoBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Plaza anterior"), tint = if (canGoBack) tint else GarageText.copy(alpha = 0.3f)) }
                // Al pasar de plaza con las flechas, el lector de pantalla dice qué coche ha quedado delante
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }.clickable(onClickLabel = tr("Abrir panel"), role = androidx.compose.ui.semantics.Role.Button, onClick = onOpen)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(holoDisplayName(vehicle), color = GarageText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        if (!vehicle.licensePlate.isNullOrBlank()) Text(
                            vehicle.licensePlate.uppercase(), color = Color(0xFF111111), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.background(Color(0xFFF1F1EC), MaterialTheme.shapes.extraSmall).border(1.dp, Color(0xFF1E3A8A), MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp)
                        )
                        if (vehicle.parkingLat != null) Icon(Icons.Default.LocalParking, contentDescription = tr("Aparcamiento guardado"), tint = tint, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        listOfNotNull(bodyStyle.label, vehicle.modelYear?.toString(), vehicle.fuelType?.takeIf { it.isNotBlank() }?.let { fuelTypeLabel(it) }).joinToString(" · ").uppercase(),
                        color = tint.copy(alpha = 0.9f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        formatDistance(vehicle.currentKm, prefs).uppercase() + "  ·  PLAZA ${index + 1}/$count", color = garageText(0.75f),
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall
                    )
                }
                if (wide) Actions(Modifier.width(320.dp))
                IconButton(onClick = onNext, enabled = index < count - 1) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Plaza siguiente"), tint = if (index < count - 1) tint else GarageText.copy(alpha = 0.3f)) }
            }
            if (!wide) Actions(Modifier.fillMaxWidth().padding(horizontal = 8.dp), stacked = room < 260.dp)
        }
    }
}

@Composable
private fun HudAction(label: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.14f)).then(if (LocalUserPrefs.current.highContrast) Modifier.border(1.dp, Color.White, RoundedCornerShape(16.dp)) else Modifier).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
        Text(label, color = GarageText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}
