package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.clickable
import android.content.Intent
import android.content.Context
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

internal val HoloCyan = Color(0xFF35E6FF)
internal val HoloBackground = Color(0xFF02060C)

/** Origen del color del holograma. */
private enum class HoloTint(val label: String) { CIAN("Cian"), COCHE("Color del coche"), TEMA("Color del tema") }

/**
 * Proyección holográfica del vehículo: el coche (su foto o, si no tiene, una silueta
 * vectorial) flota sobre un proyector con barrido de líneas, parpadeo y datos en un HUD.
 * Se gira arrastrando el dedo, se inclina al mover el móvil y doble toque lo recentra.
 * Con "Reducir animaciones" se muestra estático.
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
                VehicleHologram(vehicle = v, tint = tint, modifier = Modifier.fillMaxWidth().height(380.dp))

                Text(
                    if (reduceMotion) "Doble toque para recentrar" else "Arrastra para girar · Inclina el móvil · Doble toque para recentrar",
                    color = tint.copy(alpha = 0.55f), fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )

                RealDesignPanel(v, tint) { uri -> viewModel.updateVehicle(v.copy(imageUri = uri)) }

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
private fun RealDesignPanel(v: Vehicle, tint: Color, onPhoto: (String?) -> Unit) {
    val context = LocalContext.current
    var pendingCamera by remember { mutableStateOf<Uri?>(null) }
    fun keep(uri: Uri) { HoloCutout.keepVehiclePhoto(context, uri, v.id)?.let(onPhoto) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) pendingCamera?.let { keep(it) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { keep(it) } }
    val hasPhoto = !v.imageUri.isNullOrBlank()
    val factory = remember(v.brand, v.model, v.year, hasPhoto) { if (hasPhoto) null else FactoryDesigns.find(context, v.brand, v.model, v.year) }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .border(1.dp, tint.copy(alpha = 0.35f), MaterialTheme.shapes.small).padding(12.dp)
    ) {
        Text(
            if (hasPhoto) "DISEÑO REAL · PROYECTADO DESDE SU FOTO" else if (factory != null) "DISEÑO DE FÁBRICA" else "SILUETA ORIENTATIVA",
            color = tint, fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold
        )
        Text(
            if (hasPhoto) "El coche se recorta de la foto en el propio móvil. Para un mejor resultado: foto lateral, coche entero y fondo despejado."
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
        if (hasPhoto) TextButton(onClick = { onPhoto(null) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Icon(Icons.Default.Delete, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Quitar foto", color = Color(0xFFFF8A80))
        }
    }
}

// ----------------------------------------------------------------------------- Escenario

/**
 * Escena holográfica de un vehículo (proyector + coche). Se usa a pantalla completa
 * ([interactive] = giro con el dedo, inclinación con el sensor y mira HUD) y en miniatura
 * en el garaje ([interactive] = false: solo flota y emite, sin sensores ni gestos).
 */
@Composable
fun VehicleHologram(vehicle: Vehicle, tint: Color, modifier: Modifier = Modifier, interactive: Boolean = true, showStage: Boolean = true, scanIn: Boolean = true) {
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val image = rememberHoloImage(vehicle.imageUri)
    val bitmap = image?.bitmap
    val design = remember(vehicle.brand, vehicle.model, vehicle.year) { CarDesigns.designFor(vehicle.brand, vehicle.model, vehicle.year) }
    val bodyStyle = design.body
    // Sin foto propia: el diseño de fábrica de su generación, si la app incluye una foto libre de ella
    val factory = remember(vehicle.brand, vehicle.model, vehicle.year, vehicle.imageUri) {
        if (vehicle.imageUri.isNullOrBlank()) FactoryDesigns.find(context, vehicle.brand, vehicle.model, vehicle.year) else null
    }
    val factoryImage = rememberFactoryImage(factory)

    // Giro manual (arrastre) y auto-balanceo suave cuando no se toca
    var dragAngle by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val infinite = rememberInfiniteTransition(label = "holo")
    val time by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "time")
    val scan by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "scan")

    // Barrido de aparición al abrir
    val reveal = remember { Animatable(if (reduceMotion || !scanIn) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduceMotion && scanIn) reveal.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }

    // Parpadeo ocasional de "interferencia"
    var glitch by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) { glitch = 0f; return@LaunchedEffect }
        while (true) {
            delay((2500L..6000L).random())
            repeat(3) { glitch = (4..14).random().toFloat(); delay(55); glitch = 0f; delay(45) }
        }
    }

    val tilt = rememberDeviceTilt(enabled = interactive && !reduceMotion)

    val sway = if (reduceMotion || isDragging) 0f else sin(time * 2f * PI.toFloat()) * 18f
    val bob = if (reduceMotion) 0f else sin(time * 4f * PI.toFloat()) * 6f
    val flicker = if (reduceMotion) 0.92f else 0.86f + 0.08f * abs(sin(time * 38f * PI.toFloat()))

    val gestures = if (!interactive) Modifier else Modifier
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { isDragging = true },
                onDragEnd = { isDragging = false },
                onDragCancel = { isDragging = false },
                onHorizontalDrag = { change, amount -> change.consume(); dragAngle = (dragAngle + amount * 0.45f) % 360f }
            )
        }
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { dragAngle = 0f }) }

    BoxWithConstraints(
        modifier = modifier
            .then(gestures)
            .semantics {
                contentDescription = "Holograma de ${holoDisplayName(vehicle)} (${bodyStyle.label})" +
                    (if (image?.isCutout == true) ", proyectado desde su foto" else if (factory != null) ", diseño de fábrica" else if (bitmap == null) ", silueta orientativa" else "") +
                    if (interactive) ". Arrastra horizontalmente para girarlo." else ""
            },
        contentAlignment = Alignment.Center
    ) {
        val stageHeight = maxHeight
        // Suelo con rejilla en perspectiva, proyector y cono de luz
        if (showStage) Canvas(Modifier.fillMaxSize()) { drawProjector(tint, time, reduceMotion) }

        // Objeto holográfico (proporcional al escenario para servir a pantalla completa y en miniatura)
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .height(stageHeight * 0.53f)
                .offset(y = -stageHeight * 0.105f)
                .graphicsLayer {
                    rotationY = dragAngle + sway + tilt.x * 16f
                    rotationX = 8f + tilt.y * 10f
                    translationY = bob * density
                    translationX = glitch * density
                    cameraDistance = 14f * density
                    alpha = flicker
                    // Capa propia: las líneas de barrido recortan/iluminan solo el holograma, no el fondo
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    // Revela el holograma de arriba abajo al abrir
                    clipRect(bottom = size.height * reveal.value) { this@drawWithContent.drawContent() }
                    if (reveal.value < 1f) {
                        val y = size.height * reveal.value
                        drawLine(Color.White, Offset(0f, y), Offset(size.width, y), strokeWidth = 3f)
                        drawLine(tint.copy(alpha = 0.5f), Offset(0f, y), Offset(size.width, y), strokeWidth = 14f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(if (image.isCutout) cutoutMatrix(tint) else hologramMatrix(tint)),
                    modifier = Modifier.fillMaxSize()
                )
            } else if (factory != null) {
                // Apoyado en el suelo del escenario; una moto ocupa menos que un coche
                if (factoryImage != null) Box(Modifier.fillMaxWidth().aspectRatio(2.3f), contentAlignment = Alignment.BottomCenter) {
                    Image(
                        bitmap = factoryImage, contentDescription = null, contentScale = ContentScale.Fit, alignment = Alignment.BottomCenter,
                        colorFilter = ColorFilter.colorMatrix(cutoutMatrix(tint)),
                        modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(if (bodyStyle == BodyStyle.MOTO) 0.78f else 1f).padding(bottom = 2.dp)
                    )
                }
            } else {
                // Sin foto: silueta orientativa de su generación (no es el diseño exacto)
                Canvas(Modifier.fillMaxWidth().aspectRatio(2.3f)) {
                    if (bodyStyle == BodyStyle.MOTO) drawHoloMoto(tint) else drawHoloCar(design, tint, time, reduceMotion, HoloBackground)
                }
            }
            // Líneas de barrido sobre el objeto
            Canvas(Modifier.fillMaxSize()) { drawScanlines(tint, if (reduceMotion) -1f else scan) }
        }

        // Esquinas de mira tipo HUD
        if (interactive) Canvas(Modifier.fillMaxSize().padding(20.dp)) { drawHudCorners(tint) }
    }
}

/** Inclinación del móvil (-1..1 en cada eje) suavizada, a partir del sensor de gravedad o acelerómetro. */
@Composable
private fun rememberDeviceTilt(enabled: Boolean): Offset {
    val context = LocalContext.current
    var tilt by remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(enabled) {
        if (!enabled) { tilt = Offset.Zero; return@DisposableEffect onDispose { } }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || sensor == null) return@DisposableEffect onDispose { }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val tx = (-event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                // En vertical el eje Y ronda la gravedad completa: se mide la desviación respecto a ~60º
                val ty = ((event.values[1] / SensorManager.GRAVITY_EARTH) - 0.85f).coerceIn(-1f, 1f)
                tilt = Offset(tilt.x + (tx - tilt.x) * 0.12f, tilt.y + (ty - tilt.y) * 0.12f)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener) }
    }
    return tilt
}

/** Imagen que se proyecta: el coche recortado de su foto o, mientras tanto / si no se puede, la foto entera. */
internal class HoloImage(val bitmap: ImageBitmap, val isCutout: Boolean)

@Composable
private fun rememberHoloImage(imageUri: String?): HoloImage? {
    val context = LocalContext.current
    var image by remember(imageUri) { mutableStateOf<HoloImage?>(null) }
    LaunchedEffect(imageUri) {
        if (imageUri.isNullOrBlank()) { image = null; return@LaunchedEffect }
        val cached = withContext(Dispatchers.IO) { runCatching { HoloCutout.cached(context, imageUri) }.getOrNull() }
        if (cached != null) { image = HoloImage(cached.asImageBitmap(), true); return@LaunchedEffect }
        withContext(Dispatchers.IO) { HoloCutout.loadScaled(context, imageUri) }?.let { image = HoloImage(it.asImageBitmap(), false) }
        HoloCutout.cutout(context, imageUri)?.let { image = HoloImage(it.asImageBitmap(), true) }
    }
    return image
}

// ----------------------------------------------------------------------------- Dibujo

/** Convierte la imagen a luminancia teñida; las zonas oscuras se vuelven transparentes. */
private fun hologramMatrix(tint: Color): ColorMatrix {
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
private fun cutoutMatrix(tint: Color): ColorMatrix {
    val lr = 0.299f; val lg = 0.587f; val lb = 0.114f
    val boost = 1.15f
    return ColorMatrix(
        floatArrayOf(
            lr * tint.red * boost, lg * tint.red * boost, lb * tint.red * boost, 0f, 55f * tint.red,
            lr * tint.green * boost, lg * tint.green * boost, lb * tint.green * boost, 0f, 55f * tint.green,
            lr * tint.blue * boost, lg * tint.blue * boost, lb * tint.blue * boost, 0f, 55f * tint.blue,
            0f, 0f, 0f, 0.92f, 0f
        )
    )
}

private fun DrawScope.drawProjector(tint: Color, time: Float, reduceMotion: Boolean) {
    val w = size.width
    val h = size.height
    val baseY = h * 0.86f
    val cx = w / 2f

    // Rejilla del suelo en perspectiva
    val horizon = h * 0.62f
    val gridColor = tint.copy(alpha = 0.16f)
    for (i in -10..10) {
        val xBottom = cx + i * w * 0.14f
        drawLine(gridColor, Offset(cx + i * w * 0.02f, horizon), Offset(xBottom, h), strokeWidth = 1.2f)
    }
    val offset = if (reduceMotion) 0f else time * 4f % 1f
    for (j in 0..8) {
        val t = ((j + offset) / 8f)
        val y = horizon + (h - horizon) * t * t
        drawLine(gridColor.copy(alpha = 0.16f * t + 0.03f), Offset(0f, y), Offset(w, y), strokeWidth = 1.2f)
    }

    // Cono de luz
    val cone = Path().apply {
        moveTo(cx - w * 0.12f, baseY)
        lineTo(cx + w * 0.12f, baseY)
        lineTo(cx + w * 0.46f, h * 0.10f)
        lineTo(cx - w * 0.46f, h * 0.10f)
        close()
    }
    drawPath(cone, Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.05f), tint.copy(alpha = 0.22f)), startY = h * 0.10f, endY = baseY))

    // Base del proyector con anillos
    val pulse = if (reduceMotion) 0.5f else (sin(time * 8f * PI.toFloat()) + 1f) / 2f
    drawOval(Brush.radialGradient(listOf(tint.copy(alpha = 0.55f), Color.Transparent), center = Offset(cx, baseY), radius = w * 0.3f), topLeft = Offset(cx - w * 0.3f, baseY - w * 0.06f), size = Size(w * 0.6f, w * 0.12f))
    drawOval(tint.copy(alpha = 0.9f), topLeft = Offset(cx - w * 0.14f, baseY - w * 0.025f), size = Size(w * 0.28f, w * 0.05f), style = Stroke(width = 3f))
    drawOval(tint.copy(alpha = 0.35f + 0.3f * pulse), topLeft = Offset(cx - w * 0.2f, baseY - w * 0.036f), size = Size(w * 0.4f, w * 0.072f), style = Stroke(width = 1.5f))
    drawOval(Color(0xFF0B1A24), topLeft = Offset(cx - w * 0.11f, baseY - w * 0.018f), size = Size(w * 0.22f, w * 0.036f))

    // Partículas ascendentes
    if (!reduceMotion) {
        for (k in 0 until 18) {
            val seed = k * 0.618f
            val p = (time * (0.6f + (k % 5) * 0.12f) + seed) % 1f
            val x = cx + (((seed * 7.3f) % 1f) - 0.5f) * w * 0.5f * (0.4f + p)
            val y = baseY - p * (baseY - h * 0.12f)
            drawCircle(tint.copy(alpha = (1f - p) * 0.7f), radius = 2.2f, center = Offset(x, y))
        }
    }
}

private fun DrawScope.drawScanlines(tint: Color, scan: Float) {
    val step = 3.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawLine(Color.Black.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f, blendMode = BlendMode.DstOut)
        y += step
    }
    if (scan >= 0f) {
        val bandY = size.height * scan
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.35f), Color.Transparent), startY = bandY - 30f, endY = bandY + 30f),
            topLeft = Offset(0f, bandY - 30f), size = Size(size.width, 60f), blendMode = BlendMode.SrcAtop
        )
    }
}

private fun DrawScope.drawHudCorners(tint: Color) {
    val len = 22.dp.toPx()
    val c = tint.copy(alpha = 0.6f)
    val sw = 2f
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
        val design = CarDesigns.designFor(vehicle.brand, vehicle.model, vehicle.year)
        add("CARROCERÍA" to design.body.label)
        design.generation?.let { g ->
            add("GENERACIÓN" to listOfNotNull(g.code, g.yearsLabel).joinToString(" · ") + if (design.isFacelift) " (restyling)" else "")
        }
        add("MEDIDAS" to "${formatNumber(design.lengthM, 2)} × ${formatNumber(design.heightM, 2)} m" + if (design.generation == null) " (aprox.)" else "")
        add("COMBUSTIBLE" to fuelTypeLabel(vehicle.fuelType))
        vehicle.year?.let { add("AÑO" to it.toString()) }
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
