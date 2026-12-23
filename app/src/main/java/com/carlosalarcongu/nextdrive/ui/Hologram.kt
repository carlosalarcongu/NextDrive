package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.clickable
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.ui.graphics.drawscope.translate

internal val HoloCyan = Color(0xFF35E6FF)
internal val HoloBackground = Color(0xFF02060C)

/** Origen del color del holograma. */
private enum class HoloTint(val label: String) { CIAN("Cian"), COCHE("Color del coche"), TEMA("Color del tema") }

/**
 * Proyección holográfica del vehículo: el coche (su foto o, si no tiene, una silueta
 * vectorial) fijo sobre un proyector, con líneas de barrido y datos en un HUD. De vez en cuando
 * sufre una interferencia (no con "Reducir animaciones"). Se gira arrastrando el dedo y doble toque lo recentra.
 */
@Composable
fun HologramScreen(vehicleId: Long, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit) {
    val vehicle by viewModel.getVehicleById(vehicleId).collectAsState(initial = null)
    val expenses by viewModel.getExpensesForVehicle(vehicleId).collectAsState(initial = emptyList())
    val prefs = LocalUserPrefs.current
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val feedback = rememberFeedback()

    // Sin elegir otra cosa, el holograma lleva el color del vehículo (y lo sigue si se cambia)
    var pickedTint by rememberSaveable { mutableStateOf<String?>(null) }
    val themePrimary = MaterialTheme.colorScheme.primary
    val carColor = remember(vehicle?.colorHex) { parseHoloColor(vehicle?.colorHex) }
    val tintKey = pickedTint ?: (if (carColor != null) HoloTint.COCHE else HoloTint.CIAN).name
    val tint = when (HoloTint.valueOf(tintKey)) {
        HoloTint.CIAN -> HoloCyan
        HoloTint.COCHE -> carColor ?: HoloCyan
        HoloTint.TEMA -> brightenForHologram(themePrimary)
    }

    // Aviso de "proyección iniciada" una única vez
    LaunchedEffect(Unit) { feedback(FeedbackType.PING) }

    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.radialGradient(listOf(tint.copy(alpha = 0.10f).compositeOver(HoloBackground), HoloBackground), radius = 1600f)
        )
    ) {
        val v = vehicle
        if (v == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SpeedometerLoader() }
        } else {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                // Cabecera fija: el botón de cerrar siempre a mano aunque se desplace el contenido
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { feedback(FeedbackType.SELECT); onNavigateBack() }) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar holograma", tint = tint)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("PROYECCIÓN HOLOGRÁFICA", color = tint.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 3.sp)
                        Text(
                            holoDisplayName(v).uppercase(), color = Color.White, fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!v.licensePlate.isNullOrBlank()) {
                        Text(
                            v.licensePlate.uppercase(), color = tint, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                            modifier = Modifier.border(1.dp, tint.copy(alpha = 0.6f), MaterialTheme.shapes.extraSmall).padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                }

                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                var look by remember { mutableStateOf<HoloLook?>(null) }
                VehicleHologram(vehicle = v, tint = tint, modifier = Modifier.fillMaxWidth().height(400.dp), look = look)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoloSide.entries.forEach { side ->
                        OutlinedButton(onClick = { feedback(FeedbackType.SELECT); look = HoloLook(side, (look?.times ?: 0) + 1) }, border = BorderStroke(1.dp, tint.copy(alpha = 0.6f)), contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(side.label, color = Color.White, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }

                Text(
                    "Arrastra para girar 360° · Pellizca para ampliar",
                    color = tint.copy(alpha = 0.55f), fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )

                Text(
                    "Las partes que no salen en la foto son una reconstrucción 3D aproximada.",
                    color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, lineHeight = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
                )

                RealDesignPanel(v, tint, onCorners = { viewModel.updateVehicle(v.copy(cornerPhotos = it)) }) { uri -> viewModel.updateVehicle(v.copy(imageUri = uri)) }

                Spacer(Modifier.height(16.dp))
                HoloStatsGrid(vehicle = v, expenses = expenses, prefs = prefs, tint = tint, reduceMotion = reduceMotion)

                // Selector de color del holograma
                Spacer(Modifier.height(20.dp))
                Text("FRECUENCIA DE PROYECCIÓN", color = tint.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HoloTint.entries.forEach { option ->
                        val optionColor = when (option) {
                            HoloTint.CIAN -> HoloCyan
                            HoloTint.COCHE -> carColor ?: HoloCyan
                            HoloTint.TEMA -> brightenForHologram(themePrimary)
                        }
                        val selected = option.name == tintKey
                        Row(
                            modifier = Modifier.weight(1f)
                                .clip(MaterialTheme.shapes.small)
                                .border(if (selected) 2.dp else 1.dp, optionColor.copy(alpha = if (selected) 1f else 0.4f), MaterialTheme.shapes.small)
                                .background(optionColor.copy(alpha = if (selected) 0.16f else 0.04f))
                                .selectable(selected = selected, role = Role.RadioButton) { feedback(FeedbackType.SELECT); pickedTint = option.name }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(optionColor))
                            Spacer(Modifier.width(6.dp))
                            Text(option.label, color = Color.White, fontSize = 12.sp, maxLines = 2, lineHeight = 14.sp)
                        }
                    }
                }
                if (HoloTint.valueOf(tintKey) == HoloTint.COCHE && carColor == null) {
                    Text(
                        "Este vehículo no tiene color guardado: edítalo para asignarle uno.",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}

/**
 * Origen del diseño proyectado. Con foto: el coche real recortado (su diseño exacto). Sin
 * foto: una silueta orientativa de su generación, e invita a hacer la foto.
 */
@Composable
private fun RealDesignPanel(v: Vehicle, tint: Color, onCorners: (String?) -> Unit, onPhoto: (String?) -> Unit) {
    val context = LocalContext.current
    val corners = remember(v.cornerPhotos) { CornerPhotos.parse(v.cornerPhotos) }
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) CornerPhotosDialog(corners, remember(v.brand, v.model, v.modelYear) { CarDesigns.designFor(v.brand, v.model, v.modelYear) }, v.id, onDone = { asking = false; onCorners(it.toJson()) }, onClose = { asking = false })
    var pendingCamera by remember { mutableStateOf<Uri?>(null) }
    fun keep(uri: Uri) { HoloCutout.keepVehiclePhoto(context, uri, v.id)?.let(onPhoto) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) pendingCamera?.let { keep(it) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { keep(it) } }
    val hasPhoto = v.mainPhoto != null; val moto = remember(v.brand, v.model) { CarCatalog.bodyStyleFor(v.brand, v.model) == BodyStyle.MOTO }
    val factory = remember(v.brand, v.model, v.modelYear, hasPhoto) { if (hasPhoto) null else FactoryDesigns.find(context, v.brand, v.model, v.modelYear) }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .border(1.dp, tint.copy(alpha = 0.35f), MaterialTheme.shapes.small).padding(12.dp)
    ) {
        Text(
            if (corners.complete) "DISEÑO REAL · CALCULADO CON 4 FOTOS" else if (hasPhoto) "DISEÑO REAL · PROYECTADO DESDE SU FOTO" else if (factory != null) "DISEÑO DE FÁBRICA" else "SILUETA ORIENTATIVA",
            color = tint, fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold
        )
        Text(
            if (corners.complete) "Cada lado del holograma sale de la foto hecha desde su esquina."
            else if (hasPhoto) "El coche se recorta de la foto en el propio móvil. Para un mejor resultado: foto lateral, coche entero y fondo despejado."
            else if (factory != null) "Es una foto real de este modelo y generación. El color, las llantas y el acabado pueden variar: para ver el tuyo exacto, hazle una foto lateral."
            else "Aún no hay una foto libre de este modelo. Haz una foto lateral de tu coche para proyectar su diseño exacto de fábrica, con sus llantas, faros y molduras.",
            color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
        )
        if (factory != null) {
            factory.note?.let { Text(it, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp)) }
            Text(
                "Foto: ${factory.author} · ${factory.license} · recortada y en grises", color = tint.copy(alpha = 0.85f), fontSize = 11.sp,
                modifier = Modifier.clickable(onClickLabel = "Ver foto original") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(factory.sourceUrl))) }
                }.padding(vertical = 6.dp)
            )
            remember(factory) { FactoryViews.of(context, factory) }.forEach { view ->
                Text(
                    tr(view.side.label) + ": ${view.author} · ${view.license}", color = tint.copy(alpha = 0.85f), fontSize = 11.sp,
                    modifier = Modifier.clickable(onClickLabel = tr("Ver foto original")) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(view.sourceUrl))) } }.padding(vertical = 6.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val uri = runCatching { HoloCutout.newCameraUri(context) }.getOrNull() ?: return@OutlinedButton
                    pendingCamera = uri
                    runCatching { camera.launch(uri) }
                },
                border = BorderStroke(1.dp, tint.copy(alpha = 0.6f)), modifier = Modifier.weight(1f)
            ) { Icon(Icons.Default.PhotoCamera, null, tint = tint, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (hasPhoto) "Nueva foto" else "Hacer foto", color = Color.White) }
            OutlinedButton(
                onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                border = BorderStroke(1.dp, tint.copy(alpha = 0.6f)), modifier = Modifier.weight(1f)
            ) { Icon(Icons.Default.PhotoLibrary, null, tint = tint, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Galería", color = Color.White) }
        }
        // Una moto es casi plana: con una foto de costado basta
        if (!moto) androidx.compose.material3.FilledTonalButton(onClick = { asking = true }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) {
            Icon(Icons.Default.ViewInAr, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (corners.complete) "Cambiar las 4 fotos" else "Holograma con 4 fotos")
        }
        if (corners.photos.isNotEmpty()) TextButton(onClick = { onCorners(null) }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Quitar las 4 fotos", color = Color(0xFFFF8A80)) }
        if (!v.imageUri.isNullOrBlank()) TextButton(onClick = { onPhoto(null) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Default.Delete, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Quitar foto", color = Color(0xFFFF8A80))
        }
    }
}

// ----------------------------------------------------------------------------- Escenario

/** Petición de ver el holograma desde un lado; [times] cambia al repetirla. */
internal data class HoloLook(val side: HoloSide, val times: Int)

/** Acabado del holograma (preferencia `holoStyle`). */
enum class HoloStyle(val label: String, val hint: String) {
    CLASICO("Clásico", "Líneas de barrido y contornos"), CONTORNOS("Contornos", "Solo el trazo luminoso"), SOLIDO("Sólido", "Nítido, sin líneas de barrido");
    companion object { fun of(key: String) = entries.firstOrNull { it.name == key } ?: CLASICO }
}

/**
 * Escena holográfica de un vehículo (proyector + coche). Se usa a pantalla completa
 * ([interactive] = giro con el dedo, ampliación con dos y mira HUD) y en miniatura
 * en el garaje ([interactive] = false: sin gestos, pero con relieve al inclinar el móvil). [reflect] = se refleja
 * en el suelo; [mirrored] = quien lo coloca lo dibuja del revés, así que el relieve se mueve al contrario;
 * [bay] = la plaza de garaje que lo rodea; [tip] = grados que se le mira de más desde arriba.
 *
 * El coche es 3D: cerca de su ángulo original se ve la foto con relieve y, al girar más, la maqueta de luz.
 */
@Composable
internal fun VehicleHologram(vehicle: Vehicle, tint: Color, modifier: Modifier = Modifier, interactive: Boolean = true, showStage: Boolean = true, scanIn: Boolean = true, reflect: Boolean = false, mirrored: Boolean = false, bay: HoloBay? = null, tip: Float = 0f, look: HoloLook? = null) {
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val style = HoloStyle.of(LocalUserPrefs.current.holoStyle)
    val design = remember(vehicle.brand, vehicle.model, vehicle.modelYear) { CarDesigns.designFor(vehicle.brand, vehicle.model, vehicle.modelYear) }
    val moto = design.body == BodyStyle.MOTO
    val ownPhoto = vehicle.mainPhoto; val hasPhoto = ownPhoto != null
    val corners = remember(vehicle.cornerPhotos) { CornerPhotos.parse(vehicle.cornerPhotos) }
    // Sin foto propia: el diseño de fábrica de su generación, si la app incluye una foto libre de ella
    val factory = remember(vehicle.brand, vehicle.model, vehicle.modelYear, hasPhoto) {
        if (hasPhoto) null else FactoryDesigns.find(context, vehicle.brand, vehicle.model, vehicle.modelYear)
    }
    val layers = rememberHoloLayers(ownPhoto, factory)
    val corner = corners.cornerOf(ownPhoto)
    val drawing = !hasPhoto && factory == null
    val single = rememberHoloScene(design, layers, factory, drawing, corner)
    // Al girarlo a mano se usan también las demás fotos que haya: las otras esquinas o la delantera y la trasera del modelo
    val shots = remember(interactive, corners, ownPhoto, factory) {
        if (!interactive) emptyList()
        else if (hasPhoto) Corner.entries.filter { it != corner }.mapNotNull { c -> corners[c]?.let { HoloShotSource(it, c.yaw, Corner.DOUBT, false) } }
        else FactoryViews.of(context, factory).map { HoloShotSource(it.key, it.yaw, 12, true) }
    }
    val scene = rememberFullScene(design, layers, factory, corner, shots, single)
    val painter = remember { HoloPainter() }
    val tilt = HoloTilt.remember(enabled = !interactive && !reduceMotion)
    // La foto teñida se prepara antes de que haga falta, para que el primer giro no dé un tirón
    if (scene?.relief != null && layers != null && (interactive || !reduceMotion || tip != 0f)) LaunchedEffect(scene, tint, style) { withContext(Dispatchers.Default) { painter.ink(layers, tint, style); scene.shots.forEach { painter.ink(it.layers, tint, style) } } }

    // Giro y ampliación a mano; al soltar sigue girando un poco y frena
    val scope = rememberCoroutineScope()
    val angle = remember { Animatable(0f) }
    val zoom = remember { Animatable(1f) }
    // Sin tocarlo da la vuelta despacio; al tocarlo se para y espera un poco antes de seguir
    val hand = remember { Hand() }
    if (interactive && showStage && !reduceMotion && scene != null) LaunchedEffect(scene) {
        var last = 0L; var calm = 0f
        while (true) withInfiniteAnimationFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f); last = now
            calm = if (hand.down || hand.parked || angle.isRunning) 0f else calm + dt
            val push = ((calm - IDLE_WAIT) / 1.5f).coerceIn(0f, 1f)
            hand.step = HoloTurn.idleSpeed(scene.view(angle.value).weight) * push * dt
        }.let { if (hand.step > 0f) angle.snapTo(angle.value + hand.step) }
    }

    // Ir a la delantera, al costado o a la trasera, y quedarse ahí hasta que se toque
    if (look != null) LaunchedEffect(look, scene) {
        val s = scene ?: return@LaunchedEffect
        hand.parked = true
        val goal = angle.value + HoloTurn.wrap(s.turnTo(look.side.yaw) - angle.value)
        if (reduceMotion) angle.snapTo(goal) else angle.animateTo(goal, tween(900, easing = FastOutSlowInEasing))
    }

    // Barrido de aparición al abrir
    val reveal = remember { Animatable(if (reduceMotion || !scanIn) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduceMotion && scanIn) reveal.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }

    // El holograma está quieto. De vez en cuando sufre una interferencia: unas franjas se desplazan un
    // instante DENTRO de su propio recuadro, así que nunca cambia de tamaño, posición ni proporciones
    var glitch by remember { mutableStateOf<HoloGlitch?>(null) }
    LaunchedEffect(reduceMotion) {
        glitch = null
        if (reduceMotion) return@LaunchedEffect
        while (true) {
            delay((3500L..11000L).random())
            repeat((2..4).random()) { glitch = HoloGlitch.random(); delay((40L..90L).random()); glitch = null; delay((30L..70L).random()) }
        }
    }
    // Tiempo del proyector (motas de luz, anillos y haz de lectura): solo se anima a pantalla completa
    val clock = if (interactive && showStage && !reduceMotion) rememberInfiniteTransition(label = "proyector").animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "t") else null

    val gestures = if (!interactive) Modifier else Modifier
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false); hand.down = true; hand.parked = false
                try { do { val e = awaitPointerEvent(PointerEventPass.Final) } while (e.changes.any { it.pressed }) } finally { hand.down = false }
            }
        }
        .pointerInput(Unit) {
            val tracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onDragEnd = { if (!reduceMotion) { val v = tracker.calculateVelocity().x * DRAG_DEGREES; scope.launch { angle.animateDecay(v, exponentialDecay(frictionMultiplier = 1.4f)) } } },
                onHorizontalDrag = { change, amount ->
                    change.consume(); tracker.addPosition(change.uptimeMillis, change.position)
                    scope.launch { angle.snapTo(angle.value + amount * DRAG_DEGREES) }
                }
            )
        }
        .pointerInput(Unit) {
            // Dos dedos amplían; con uno, la página se sigue desplazando
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.count { it.pressed } > 1) {
                        val z = (zoom.value * e.calculateZoom()).coerceIn(1f, 2.6f)
                        scope.launch { zoom.snapTo(z) }; e.changes.forEach { it.consume() }
                    }
                } while (e.changes.any { it.pressed })
            }
        }
        .pointerInput(Unit) {
            detectTapGestures(onDoubleTap = {
                scope.launch { val home = HoloTurn.home(angle.value); if (reduceMotion) angle.snapTo(home) else angle.animateTo(home, spring(0.7f, Spring.StiffnessLow)); angle.snapTo(0f) }
                scope.launch { if (reduceMotion) zoom.snapTo(1f) else zoom.animateTo(1f) }
            })
        }

    fun GraphicsLayerScope.pose() { scaleX = zoom.value; scaleY = zoom.value }
    fun turn() = angle.value + if (mirrored) -tilt.value.x else tilt.value.x
    /** Dónde cae la foto dentro del hueco, si la hay. */
    fun DrawScope.photoRect() = layers?.let { holoRect(size, it.image.width, it.image.height, moto, factory != null) }
    fun DrawScope.vehicle(power: Float = 1f) {
        val r = photoRect()
        // En su postura original la foto se pinta tal cual, a toda resolución
        val still = turn() == 0f && tilt.value == Offset.Zero && tip == 0f && r != null
        if (scene != null && !still) drawHolo3D(scene, layers, r, turn(), tilt.value.y + tip, tint, style, painter, moto, power)
        else if (layers != null && r != null) holoInks(layers, tint, style) { image, filter, a -> drawImage(image, dstOffset = r.offset(), dstSize = r.extent(), colorFilter = filter, alpha = a * power, filterQuality = FilterQuality.Medium) }
    }

    Box(
        modifier = modifier
            .then(gestures)
            .then(if (interactive) Modifier.clipToBounds() else Modifier)
            .semantics {
                contentDescription = "Holograma de ${holoDisplayName(vehicle)} (${design.body.label})" +
                    (if (layers?.isCutout == true && hasPhoto) ", proyectado desde su foto" else if (factory != null) ", diseño de fábrica" else if (drawing) ", silueta orientativa" else "") +
                    if (interactive) ". Arrastra horizontalmente para girarlo." else ""
            }
    ) {
        // Suelo con rejilla en perspectiva, proyector y cono de luz
        if (showStage) Canvas(Modifier.matchParentSize()) { drawProjector(tint, clock?.value) }

        // El objeto ocupa la parte alta del escenario (proporcional, para servir a pantalla completa y en miniatura)
        val place = Modifier.align(OBJECT_PLACE).fillMaxWidth(0.86f).fillMaxHeight(0.53f)

        // La plaza, en el suelo: por debajo de todo lo demás. Espera a la foto y a la maqueta, que dicen por dónde va
        if (bay != null && (if (drawing) scene != null else layers != null && (scene != null || moto))) Canvas(place) {
            HoloBay.around(scene, layers, photoRect(), size, moto, tip)?.let { drawBay(it, bay, reveal.value) }
        }

        // Luz que desborda la silueta y reflejo: van detrás y sin recortar
        Canvas(place.graphicsLayer { pose() }) {
            val r = photoRect()
            val girth = scene?.girth(turn()) ?: 1f
            if (reflect && layers?.isCutout == true && r != null) scale(1f, -0.55f, pivot = Offset(r.center.x, r.bottom)) { vehicle(0.16f) }
            // Cada uno con su luz: la foto, el halo de su silueta; la maqueta, uno suave que vale para cualquier ángulo
            val photo = scene?.view(turn())
            val near = if (drawing) 0f else photo?.weight ?: 1f
            val other = photo?.shot
            if (near > 0f && other != null) shotRect(scene, layers, r, turn(), tilt.value.y + tip, painter, moto, other, photo.mirrored).let { q ->
                scale(if (photo.mirrored) -1f else 1f, 1f, pivot = q.center) { drawHoloGlow(other.layers, q, tint, reveal.value * near) }
            } else if (near > 0f && layers?.glow != null && r != null) scale(if (photo?.mirrored == true) -girth else girth, 1f, pivot = r.center) { drawHoloGlow(layers, r, tint, reveal.value * near) }
            if (near < 1f) {
                val c = r?.center ?: Offset(size.width / 2, size.height / 2 + size.width * 0.06f); val rx = size.width * 0.56f * girth.coerceAtMost(1f)
                scale(1f, 0.5f, pivot = c) { drawCircle(Brush.radialGradient(0f to tint.copy(alpha = 0.30f * reveal.value * (1 - near)), 0.55f to tint.copy(alpha = 0.16f * reveal.value * (1 - near)), 1f to Color.Transparent, center = c, radius = rx), radius = rx, center = c) }
            }
        }

        // Visto desde arriba, el morro y las ruedas asoman fuera del hueco: el lienzo crece para no cortarlos
        val spare = if (tip == 0f) 0f else 0.16f
        Canvas(
            place.layout { m, c ->
                val dx = (c.maxWidth * spare / 2).roundToInt(); val dy = (c.maxHeight * spare).roundToInt()
                val p = m.measure(Constraints.fixed(c.maxWidth + dx * 2, c.maxHeight + dy * 2))
                layout(c.maxWidth, c.maxHeight) { p.place(-dx, -dy) }
            }.graphicsLayer {
                pose(); alpha = 0.95f
                // Capa propia: las líneas de barrido recortan/iluminan solo el holograma, no el fondo
                compositingStrategy = CompositingStrategy.Offscreen
            }
        ) {
            val dx = size.width * (spare / 2) / (1 + spare); val dy = size.height * spare / (1 + spare * 2)
            inset(dx, dy) {
                // Revela el holograma de arriba abajo al abrir
                clipRect(-dx, -dy, size.width + dx, if (reveal.value < 1f) size.height * reveal.value else size.height + dy) {
                    drawGlitched(glitch, tint) {
                        vehicle()
                        if (style == HoloStyle.CLASICO) inset(-dx, -dy) { drawScanlines() }
                        clock?.let { drawReadBeam(it.value, tint) }
                    }
                }
                if (reveal.value < 1f) {
                    val y = size.height * reveal.value
                    drawLine(Color.White, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    drawLine(tint.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), strokeWidth = 5.dp.toPx())
                }
            }
        }

        // Esquinas de mira tipo HUD
        if (interactive) Canvas(Modifier.matchParentSize().padding(20.dp)) { drawHudCorners(tint) }
    }
}

/** Grados que gira el holograma por píxel arrastrado. */
private const val DRAG_DEGREES = 0.3f
/** Proporción ancho/alto del hueco del coche. */
private const val CAR_ASPECT = 2.3f
/** Segundos sin tocar el holograma antes de que vuelva a girar solo. */
private const val IDLE_WAIT = 2.5f
/** Lo que hace el dedo sobre el holograma; no hace falta recomponer cuando cambia. */
/** [parked] = se ha pedido un lado concreto: no gira solo hasta que se toque. */
private class Hand { var down = false; var parked = false; var step = 0f }
private val OBJECT_PLACE = BiasAlignment(0f, -0.447f)

/** Dónde cae la imagen: las de fábrica se apoyan en el suelo del hueco (una moto ocupa menos); las fotos, centradas y enteras. */
internal fun holoRect(area: Size, w: Int, h: Int, moto: Boolean, factory: Boolean): Rect {
    if (!factory) {
        val k = minOf(area.width / w, area.height / h)
        return Rect(Offset((area.width - w * k) / 2, (area.height - h * k) / 2), Size(w * k, h * k))
    }
    val slot = area.width / CAR_ASPECT; val floor = (area.height + slot) / 2
    val k = minOf(area.width * 0.96f / w, slot * (if (moto) 0.78f else 1f) / h)
    return Rect(Offset((area.width - w * k) / 2, floor - h * k), Size(w * k, h * k))
}

private fun Rect.offset() = IntOffset(left.roundToInt(), top.roundToInt())
private fun Rect.extent() = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1))

// ----------------------------------------------------------------------------- Dibujo

/** Convierte la imagen a luminancia teñida; las zonas oscuras se vuelven transparentes. */
internal fun hologramMatrix(tint: Color): ColorMatrix {
    val lr = 0.299f; val lg = 0.587f; val lb = 0.114f
    val boost = 1.25f
    return ColorMatrix(
        floatArrayOf(
            lr * tint.red * boost, lg * tint.red * boost, lb * tint.red * boost, 0f, 20f,
            lr * tint.green * boost, lg * tint.green * boost, lb * tint.green * boost, 0f, 20f,
            lr * tint.blue * boost, lg * tint.blue * boost, lb * tint.blue * boost, 0f, 20f,
            lr * 1.1f, lg * 1.1f, lb * 1.1f, 0f, 10f
        )
    )
}

/** Para el coche recortado: conserva su silueta exacta (canal alfa) y lo tiñe por luminancia. */
internal fun cutoutMatrix(tint: Color, lift: Float = 34f, opacity: Float = 0.92f): ColorMatrix {
    val lr = 0.299f; val lg = 0.587f; val lb = 0.114f
    val boost = 1.2f
    return ColorMatrix(
        floatArrayOf(
            lr * tint.red * boost, lg * tint.red * boost, lb * tint.red * boost, 0f, lift * tint.red,
            lr * tint.green * boost, lg * tint.green * boost, lb * tint.green * boost, 0f, lift * tint.green,
            lr * tint.blue * boost, lg * tint.blue * boost, lb * tint.blue * boost, 0f, lift * tint.blue,
            0f, 0f, 0f, opacity, 0f
        )
    )
}

/** Solo lo más claro del coche (cromados, faros, reflejos), en blanco: lo oscuro queda transparente. */
internal val highlightMatrix = ColorMatrix(
    floatArrayOf(
        0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, 0f, 255f, 0f, 0f, 0f, 0f, 255f,
        0.299f * 1.5f, 0.587f * 1.5f, 0.114f * 1.5f, 0f, -235f
    )
)

/** Las tintas del holograma sobre la foto, en orden: cuerpo teñido, brillos y líneas de su diseño encendidas. */
internal inline fun holoInks(layers: HoloLayers, tint: Color, style: HoloStyle, draw: (ImageBitmap, ColorFilter, Float) -> Unit) {
    if (!layers.isCutout) { draw(layers.image, ColorFilter.colorMatrix(hologramMatrix(tint)), 1f); return }
    val (lift, body) = when (style) { HoloStyle.CLASICO -> 34f to 0.92f; HoloStyle.CONTORNOS -> 14f to 0.30f; HoloStyle.SOLIDO -> 22f to 1f }
    draw(layers.image, ColorFilter.colorMatrix(cutoutMatrix(tint, lift, body)), 1f)
    if (style != HoloStyle.CONTORNOS) draw(layers.image, ColorFilter.colorMatrix(highlightMatrix), 0.55f)
    layers.edges?.let {
        val power = when (style) { HoloStyle.CLASICO -> 0.55f; HoloStyle.CONTORNOS -> 1f; HoloStyle.SOLIDO -> 0.22f }
        draw(it, ColorFilter.tint(lerp(tint, Color.White, if (style == HoloStyle.CONTORNOS) 0.2f else 0.45f)), power)
    }
}

/** El coche proyectado de frente y sin relieve: así lo pinta el widget. */
internal fun DrawScope.drawHoloLayers(layers: HoloLayers, r: Rect, tint: Color, style: HoloStyle) = holoInks(layers, tint, style) { image, filter, alpha ->
    drawImage(image, dstOffset = r.offset(), dstSize = r.extent(), colorFilter = filter, alpha = alpha, filterQuality = FilterQuality.Medium)
}

private fun DrawScope.drawHoloGlow(layers: HoloLayers, r: Rect, tint: Color, power: Float) {
    val g = layers.glow ?: return
    val px = r.width * HoloImages.GLOW_PAD; val py = r.height * HoloImages.GLOW_PAD
    drawImage(g, dstOffset = Rect(r.left - px, r.top - py, r.right + px, r.bottom + py).offset(), dstSize = IntSize((r.width + px * 2).roundToInt(), (r.height + py * 2).roundToInt()),
        colorFilter = ColorFilter.tint(tint), alpha = 0.42f * power, filterQuality = FilterQuality.Medium)
}

/** Una interferencia: franjas (posición y alto en fracción de la altura) y cuánto se desplaza cada una. */
internal class HoloGlitch(val bands: List<Band>) {
    class Band(val top: Float, val height: Float, val shift: Float)
    companion object {
        fun random(): HoloGlitch = HoloGlitch(List((2..5).random()) {
            Band(Random.nextFloat() * 0.92f, 0.02f + Random.nextFloat() * 0.07f, (Random.nextFloat() - 0.5f) * 0.09f)
        })
    }
}

/** Pinta [content] y, si hay interferencia, repinta sus franjas desplazadas y recortadas al propio recuadro. */
private fun DrawScope.drawGlitched(glitch: HoloGlitch?, tint: Color, content: DrawScope.() -> Unit) {
    if (glitch == null) { content(); return }
    clipRect {
        val bands = glitch.bands.sortedBy { it.top }
        var y = 0f
        for (b in bands) {
            val top = (b.top * size.height).coerceAtLeast(y); val bottom = ((b.top + b.height) * size.height).coerceAtMost(size.height)
            if (bottom <= top) continue
            if (top > y) clipRect(top = y, bottom = top) { content() }
            clipRect(top = top, bottom = bottom) {
                translate(left = b.shift * size.width) { content() }
                drawRect(tint.copy(alpha = 0.25f), topLeft = Offset(0f, top), size = Size(size.width, bottom - top), blendMode = BlendMode.SrcAtop)
            }
            y = bottom
        }
        if (y < size.height) clipRect(top = y) { content() }
    }
}

/** Escenario del proyector. [t] (0..1, en bucle) mueve anillos y motas de luz; null = quieto. */
private fun DrawScope.drawProjector(tint: Color, t: Float?) {
    val w = size.width
    val h = size.height
    val baseY = h * 0.86f
    val cx = w / 2f
    val hair = 0.6.dp.toPx()

    // Rejilla del suelo en perspectiva: se apaga hacia el horizonte y hacia los lados
    val horizon = h * 0.62f
    val fade = Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.22f)), startY = horizon, endY = h)
    for (i in -10..10) drawLine(fade, Offset(cx + i * w * 0.02f, horizon), Offset(cx + i * w * 0.14f, h), strokeWidth = hair)
    for (j in 1..8) {
        val k = j / 8f
        val y = horizon + (h - horizon) * k * k
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.22f * k + 0.03f), Color.Transparent)), Offset(0f, y), Offset(w, y), strokeWidth = hair)
    }

    // Cono de luz: un haz ancho y otro interior más intenso
    fun cone(foot: Float, mouth: Float, power: Float) = drawPath(
        Path().apply { moveTo(cx - w * foot, baseY); lineTo(cx + w * foot, baseY); lineTo(cx + w * mouth, h * 0.10f); lineTo(cx - w * mouth, h * 0.10f); close() },
        Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.05f * power), tint.copy(alpha = 0.24f * power)), startY = h * 0.10f, endY = baseY)
    )
    cone(0.12f, 0.46f, 1f); cone(0.05f, 0.22f, 0.7f)

    // Motas de luz que suben por el haz
    if (t != null) for (i in 0 until 22) {
        val seed = i * 0.6180340f % 1f; val p = (t * (1 + i % 3) + seed) % 1f
        val spread = 0.10f + 0.34f * p
        val x = cx + (i * 0.7548777f % 1f * 2f - 1f) * w * spread; val y = baseY - (baseY - h * 0.14f) * p
        drawCircle(lerp(tint, Color.White, 0.5f).copy(alpha = 0.55f * sin(p * Math.PI).toFloat()), radius = (0.7f + i % 3 * 0.5f).dp.toPx(), center = Offset(x, y))
    }

    // Base del proyector con anillos
    fun ring(rx: Float, color: Color, stroke: Float?) {
        val ry = rx * 0.18f; val at = Offset(cx - rx, baseY - ry); val s = Size(rx * 2, ry * 2)
        if (stroke == null) drawOval(color, at, s) else drawOval(color, at, s, style = Stroke(stroke))
    }
    drawOval(Brush.radialGradient(listOf(tint.copy(alpha = 0.6f), Color.Transparent), center = Offset(cx, baseY), radius = w * 0.32f), topLeft = Offset(cx - w * 0.32f, baseY - w * 0.065f), size = Size(w * 0.64f, w * 0.13f))
    if (t != null) repeat(2) { val p = (t * 2 + it * 0.5f) % 1f; ring(w * (0.14f + 0.2f * p), tint.copy(alpha = 0.5f * (1f - p)), 1.dp.toPx()) }
    ring(w * 0.2f, tint.copy(alpha = 0.5f), 0.7.dp.toPx())
    ring(w * 0.14f, tint.copy(alpha = 0.95f), 1.6.dp.toPx())
    ring(w * 0.11f, Color(0xFF0B1A24), null)
    ring(w * 0.05f, lerp(tint, Color.White, 0.6f).copy(alpha = 0.55f), null)
}

/** Haz de lectura: una vez por ciclo, una banda de luz recorre el coche sin moverlo. */
private fun DrawScope.drawReadBeam(t: Float, tint: Color) {
    val p = (t - 0.55f) / 0.3f
    if (p !in 0f..1f) return
    val band = size.width * 0.22f; val x = -band + (size.width + band * 2) * p
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, lerp(tint, Color.White, 0.6f).copy(alpha = 0.55f), Color.Transparent), startX = x - band / 2, endX = x + band / 2),
        topLeft = Offset(x - band / 2, 0f), size = Size(band, size.height), blendMode = BlendMode.SrcAtop)
}

/** Líneas de barrido: un degradado que se repite, en una sola pasada en vez de una línea cada tres puntos. */
private fun DrawScope.drawScanlines() {
    val step = 2.6.dp.toPx()
    drawRect(
        Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.34f), 0.34f to Color.Black.copy(alpha = 0.34f), 0.42f to Color.Transparent, 1f to Color.Transparent, startY = 0f, endY = step, tileMode = TileMode.Repeated),
        blendMode = BlendMode.DstOut
    )
}

private fun DrawScope.drawHudCorners(tint: Color) {
    val len = 22.dp.toPx()
    val c = tint.copy(alpha = 0.6f)
    val sw = 1.4.dp.toPx()
    val r = Rect(Offset.Zero, size)
    drawLine(c, r.topLeft, r.topLeft + Offset(len, 0f), sw); drawLine(c, r.topLeft, r.topLeft + Offset(0f, len), sw)
    drawLine(c, r.topRight, r.topRight - Offset(len, 0f), sw); drawLine(c, r.topRight, r.topRight + Offset(0f, len), sw)
    drawLine(c, r.bottomLeft, r.bottomLeft + Offset(len, 0f), sw); drawLine(c, r.bottomLeft, r.bottomLeft - Offset(0f, len), sw)
    drawLine(c, r.bottomRight, r.bottomRight - Offset(len, 0f), sw); drawLine(c, r.bottomRight, r.bottomRight - Offset(0f, len), sw)
}

// ----------------------------------------------------------------------------- HUD de datos

@Composable
private fun HoloStatsGrid(vehicle: Vehicle, expenses: List<Expense>, prefs: UserPrefs, tint: Color, reduceMotion: Boolean) {
    val now = System.currentTimeMillis()
    val past = expenses.filter { !it.isDeleted && it.dateMillis <= now }
    val total = past.sumOf { it.totalCost }
    val last = past.maxByOrNull { it.dateMillis }

    val stats = buildList {
        add("ODÓMETRO" to formatDistance(vehicle.currentKm, prefs))
        val design = CarDesigns.designFor(vehicle.brand, vehicle.model, vehicle.modelYear)
        add("CARROCERÍA" to design.body.label)
        design.generation?.let { g ->
            add("GENERACIÓN" to listOfNotNull(g.code, g.yearsLabel).joinToString(" · ") + if (design.isFacelift) " (restyling)" else "")
        }
        add("MEDIDAS" to "${formatNumber(design.lengthM, 2)} × ${formatNumber(design.heightM, 2)} m" + if (design.generation == null) " (aprox.)" else "")
        add("COMBUSTIBLE" to fuelTypeLabel(vehicle.fuelType))
        vehicle.year?.let { add("AÑO" to it.toString()) }
        vehicle.purchaseYear?.let { add("ADQUIRIDO" to it.toString()) }
        vehicle.horsepower?.let { add("POTENCIA" to "$it CV") }
        vehicle.engineName?.takeIf { it.isNotBlank() }?.let { add("MOTOR" to it) }
        add("GASTO REGISTRADO" to formatMoney(total, prefs))
        add("REGISTROS" to past.size.toString())
        last?.let { add("ÚLTIMO" to "${categoryLabel(it.category)} · ${formatDate(it.dateMillis, prefs)}") }
        add("APARCAMIENTO" to if (vehicle.parkingLat != null) "Ubicación guardada" else "Sin registrar")
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { col, (label, value) ->
                    HoloStat(label, value, tint, delayMs = if (reduceMotion) 0 else 900 + (row * 2 + col) * 110, modifier = Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HoloStat(label: String, value: String, tint: Color, delayMs: Int, modifier: Modifier = Modifier) {
    val appear = remember { Animatable(if (delayMs == 0) 1f else 0f) }
    LaunchedEffect(Unit) { if (delayMs > 0) { delay(delayMs.toLong()); appear.animateTo(1f, tween(350)) } }
    Column(
        modifier = modifier
            .graphicsLayer { alpha = appear.value; translationX = (1f - appear.value) * 24f * density }
            .border(1.dp, tint.copy(alpha = 0.35f), MaterialTheme.shapes.extraSmall)
            .background(tint.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {}
    ) {
        Text(label, color = tint.copy(alpha = 0.75f), fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.5.sp, maxLines = 1)
        Text(value, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ----------------------------------------------------------------------------- Utilidades

internal fun holoDisplayName(v: Vehicle): String =
    v.nickname?.takeIf { it.isNotBlank() } ?: listOfNotNull(v.brand?.takeIf { it.isNotBlank() }, v.model).joinToString(" ")

internal fun parseHoloColor(hex: String?): Color? = try {
    if (hex.isNullOrBlank()) null else brightenForHologram(Color(android.graphics.Color.parseColor(hex)))
} catch (e: Exception) { null }

/** Un holograma necesita un color luminoso: aclara los colores oscuros (negro, azul marino...). */
private fun brightenForHologram(c: Color): Color {
    val lum = c.luminance()
    return if (lum >= 0.35f) c else lerp(c, Color.White, (0.35f - lum) / 0.35f * 0.7f + 0.15f)
}
