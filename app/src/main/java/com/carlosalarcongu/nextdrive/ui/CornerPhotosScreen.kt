package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

/**
 * Pide las cuatro fotos del coche, una por esquina, con un monigote que indica dónde ponerse. Al tenerlas comprueba que
 * sean del mismo coche y, si alguna no encaja, dice cuál y con cuál. [onDone] recibe las fotos ya copiadas en la app.
 */
@Composable
internal fun CornerPhotosDialog(
    initial: CornerPhotos, design: CarDesign, vehicleId: Long, onDone: (CornerPhotos) -> Unit, onClose: () -> Unit,
    inspect: suspend (Context, Corner, String, CarDesign) -> CornerShot = CornerInspector::inspect
) = Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { CornerPhotosForm(initial, design, vehicleId, onDone, onClose, inspect) }
}

@Composable
internal fun CornerPhotosForm(
    initial: CornerPhotos, design: CarDesign, vehicleId: Long, onDone: (CornerPhotos) -> Unit, onClose: () -> Unit,
    inspect: suspend (Context, Corner, String, CarDesign) -> CornerShot
) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val feedback = rememberFeedback()
    // Todo se guarda como texto: mientras la cámara está abierta Android puede cerrar la app
    var json by rememberSaveable { mutableStateOf(initial.toJson()) }
    val photos = remember(json) { CornerPhotos.parse(json) }
    var step by rememberSaveable { mutableStateOf((initial.missing.firstOrNull() ?: Corner.FRONT_LEFT).name) }
    val corner = Corner.valueOf(step)
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(0) } // cuántas lleva miradas, contando desde 1; 0 = parado
    var issues by remember { mutableStateOf<List<CornerIssue>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Las acciones leen el estado en el momento: pueden llegar (de la cámara, de la galería) cuando la pantalla ya ha cambiado
    fun current() = CornerPhotos.parse(json)
    fun drop(uri: String?) { if (uri != null && uri !in initial.photos.values) scope.launch(Dispatchers.IO) { PrivateFiles.fileOf(context, uri)?.delete() } }
    fun close() { current().photos.values.forEach(::drop); onClose() }
    fun keep(source: Uri) {
        val at = Corner.valueOf(step)
        scope.launch {
            val saved = withContext(Dispatchers.IO) { HoloCutout.keepVehiclePhoto(context, source, vehicleId) }
            if (saved == null) { error = "No se ha podido leer la imagen."; feedback(FeedbackType.ERROR); return@launch }
            val before = current(); drop(before[at]); error = null; issues = null
            val next = before.with(at, saved); json = next.toJson(); feedback(FeedbackType.SUCCESS)
            // La siguiente que falte, dando la vuelta al coche
            next.missing.let { left -> (left.firstOrNull { it.ordinal > at.ordinal } ?: left.firstOrNull())?.let { step = it.name } }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> pendingCamera?.let { if (ok) keep(Uri.parse(it)) }; pendingCamera = null }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) keep(uri) }
    fun check() {
        val photos = current()
        error = null; issues = null; checking = 1
        scope.launch {
            val shots = LinkedHashMap<Corner, CornerShot>()
            for (c in Corner.entries) { checking = c.ordinal + 1; shots[c] = runCatching { inspect(context, c, photos[c]!!, design) }.getOrDefault(CornerShot(false)) }
            checking = 0
            val found = CornerCheck.issues(shots)
            if (shots.values.none { it.found }) { error = "No se ha podido recortar el coche en ninguna foto. Hace falta tener Google Play Services al día y, la primera vez, conexión."; feedback(FeedbackType.ERROR) }
            else if (found.isEmpty()) { feedback(FeedbackType.SUCCESS); onDone(photos) }
            else { issues = found; feedback(FeedbackType.WARNING); step = found.first().a.name }
        }
    }
    androidx.activity.compose.BackHandler { close() }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Holograma con 4 fotos", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = ::close) { Icon(Icons.Default.Close, contentDescription = tr("Cerrar")) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CornerPlan(photos, corner, Modifier.fillMaxWidth().height(260.dp))
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(corner.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(tr(corner.place).replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodyMedium)
                Text("Ponte donde está el monigote, a unos 4 pasos, con el móvil a la altura del pecho. Que salga el coche entero y ningún otro pegado.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val uri = runCatching { HoloCutout.newCameraUri(context) }.getOrNull()
                    if (uri == null) error = "No se puede usar la cámara." else { pendingCamera = uri.toString(); runCatching { camera.launch(uri) }.onFailure { error = "No hay ninguna app de cámara disponible." } }
                }, enabled = checking == 0, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (photos[corner] == null) "Hacer foto" else "Repetir foto") }
                OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = checking == 0, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(Icons.Default.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Galería")
                }
            }
            // Las cuatro, en el orden en que se rodea el coche
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Corner.entries.forEach { c -> CornerSlot(c, photos[c], c == corner, issues?.any { it.a == c } == true, Modifier.weight(1f)) { step = c.name } }
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                error?.let { StatusLine(false, it) }
                if (checking > 0) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Comprobando la foto $checking de 4…", style = MaterialTheme.typography.bodyMedium) }
                issues?.let { list ->
                    Text("Hay fotos que no encajan", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    list.forEach { StatusLine(false, it.text()) }
                    Text("Repite la señalada o sigue con ellas si están bien: la comprobación puede equivocarse con sombras o reflejos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val left = photos.missing.size
            Button(onClick = ::check, enabled = left == 0 && checking == 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (left == 0) "Calcular el holograma" else if (left == 1) "Falta 1 foto" else "Faltan $left fotos")
            }
            if (issues != null && left == 0) TextButton(onClick = { onDone(current()) }, modifier = Modifier.fillMaxWidth()) { Text("Usarlas de todas formas") }
        }
    }
}

@Composable
private fun CornerSlot(corner: Corner, uri: String?, selected: Boolean, wrong: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumb by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) { if (uri != null) thumb = withContext(Dispatchers.IO) { HoloCutout.loadScaled(context, uri, 240) } }
    val status = com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors.current; val shape = RoundedCornerShape(10.dp)
    val edge = if (wrong) status.warn else if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val name = tr(corner.label); val state = tr(if (wrong) "No encaja" else if (uri != null) "Hecha" else "Pendiente")
    Column(modifier.selectable(selected, role = Role.RadioButton, onClick = onClick).testTag("esquina-${corner.name}").semantics(mergeDescendants = true) { contentDescription = name; stateDescription = state }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(58.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).border(if (selected || wrong) 2.dp else 1.dp, edge, shape), contentAlignment = Alignment.Center) {
            thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            if (uri == null) Text("${corner.ordinal + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (!wrong) Icon(Icons.Default.CheckCircle, null, tint = status.ok, modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).background(Color.White, androidx.compose.foundation.shape.CircleShape))
        }
        Text(corner.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Plano desde arriba: el coche con el morro hacia arriba, el monigote en la esquina que toca y lo que abarca su foto. */
@Composable
private fun CornerPlan(photos: CornerPhotos, corner: Corner, modifier: Modifier) {
    val primary = MaterialTheme.colorScheme.primary; val ink = MaterialTheme.colorScheme.onSurface; val done = com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors.current.ok
    val text = tr("Plano: colócate") + " " + tr(corner.place)
    // El plano no se refleja en árabe: la izquierda del coche es siempre la izquierda
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).testTag("plano").semantics { contentDescription = text }) {
            Canvas(Modifier.fillMaxSize()) {
                val unit = size.height / 13f // píxeles por medio metro, más o menos
                val c = Offset(size.width / 2, size.height * 0.5f)
                fun spot(k: Corner) = c + Offset(k.dx * minOf(size.width * 0.33f, unit * 6.2f), k.dy * unit * 4.1f)
                // Lo que abarca la foto desde ahí
                val at = spot(corner); val to = c - at; val len = hypot(to.x, to.y); val dir = to / len; val side = Offset(-dir.y, dir.x)
                val far = at + dir * len * 1.35f
                drawPath(Path().apply { moveTo(at.x, at.y); (far + side * len * 0.62f).let { lineTo(it.x, it.y) }; (far - side * len * 0.62f).let { lineTo(it.x, it.y) }; close() },
                    Brush.radialGradient(listOf(primary.copy(alpha = 0.38f), primary.copy(alpha = 0.02f)), center = at, radius = len * 1.4f))
                planCar(c, unit, ink)
                Corner.entries.filter { it != corner }.forEach { k ->
                    val p = spot(k); val ready = photos[k] != null
                    if (ready) drawCircle(done, unit * 0.62f, p) else drawCircle(ink.copy(alpha = 0.35f), unit * 0.62f, p, style = Stroke(1.5.dp.toPx()))
                    if (ready) drawPath(Path().apply { moveTo(p.x - unit * 0.28f, p.y); lineTo(p.x - unit * 0.06f, p.y + unit * 0.22f); lineTo(p.x + unit * 0.3f, p.y - unit * 0.22f) }, Color.White, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
                person(at, unit, primary, lookRight = corner.dx < 0)
            }
            Text("DELANTE", style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
            Text("DETRÁS", style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
        }
    }
}

private fun DrawScope.planCar(c: Offset, u: Float, ink: Color) {
    val w = u * 3.7f; val l = u * 8.2f; val line = Stroke(1.6.dp.toPx())
    val top = c.y - l / 2; val left = c.x - w / 2
    for (y in listOf(top + l * 0.17f, top + l * 0.69f)) for (x in listOf(left - u * 0.16f, left + w - u * 0.24f)) drawRoundRect(ink.copy(alpha = 0.75f), Offset(x, y), Size(u * 0.4f, l * 0.14f), CornerRadius(u * 0.15f))
    val body = Path().apply {
        moveTo(left + w * 0.2f, top + l * 0.015f); quadraticTo(c.x, top - l * 0.02f, left + w * 0.8f, top + l * 0.015f); quadraticTo(left + w * 0.98f, top + l * 0.04f, left + w, top + l * 0.16f)
        lineTo(left + w * 0.99f, top + l * 0.9f); quadraticTo(left + w * 0.96f, top + l, left + w * 0.8f, top + l); lineTo(left + w * 0.2f, top + l); quadraticTo(left + w * 0.04f, top + l, left + w * 0.01f, top + l * 0.9f)
        lineTo(left, top + l * 0.16f); quadraticTo(left + w * 0.02f, top + l * 0.04f, left + w * 0.2f, top + l * 0.015f); close()
    }
    drawPath(body, lerpInk(ink)); drawPath(body, ink.copy(alpha = 0.8f), style = line)
    fun glass(y0: Float, y1: Float, a: Float, b: Float) = drawPath(Path().apply { moveTo(c.x - w * a, top + l * y0); lineTo(c.x + w * a, top + l * y0); lineTo(c.x + w * b, top + l * y1); lineTo(c.x - w * b, top + l * y1); close() }, ink.copy(alpha = 0.45f))
    glass(0.28f, 0.40f, 0.42f, 0.34f); glass(0.90f, 0.79f, 0.38f, 0.33f)
    drawRoundRect(ink.copy(alpha = 0.6f), Offset(c.x - w * 0.34f, top + l * 0.40f), Size(w * 0.68f, l * 0.39f), CornerRadius(u * 0.3f), style = Stroke(1.dp.toPx()))
    // Faros blancos delante y pilotos rojos detrás: se ve de un vistazo dónde está el morro
    for (s in listOf(-1, 1)) { drawCircle(Color(0xFFFFF3C4), u * 0.3f, Offset(c.x + s * w * 0.36f, top + l * 0.045f)); drawRoundRect(Color(0xFFE53935), Offset(c.x + s * w * 0.36f - u * 0.4f, top + l * 0.962f), Size(u * 0.8f, u * 0.28f), CornerRadius(u * 0.1f)) }
}
private fun lerpInk(ink: Color) = androidx.compose.ui.graphics.lerp(ink, Color(0xFF7FA6B8), 0.75f).copy(alpha = 0.55f)

/** Monigote de pie sujetando el móvil hacia el coche. */
private fun DrawScope.person(p: Offset, u: Float, color: Color, lookRight: Boolean) {
    val s = if (lookRight) 1f else -1f; val w = u * 0.3f
    drawCircle(color.copy(alpha = 0.22f), u * 1.9f, p)
    fun limb(a: Offset, b: Offset) = drawLine(color, p + a * u, p + b * u, w, StrokeCap.Round)
    drawCircle(color, u * 0.42f, p + Offset(0f, -1.12f) * u)
    limb(Offset(0f, -0.6f), Offset(0f, 0.35f))
    limb(Offset(0f, 0.35f), Offset(-0.38f, 1.25f)); limb(Offset(0f, 0.35f), Offset(0.38f, 1.25f))
    limb(Offset(0f, -0.45f), Offset(s * 0.42f, -0.1f)); limb(Offset(s * 0.42f, -0.1f), Offset(s * 0.85f, -0.5f))
    drawRoundRect(color, p + Offset(s * 0.95f - 0.16f, -0.95f) * u, Size(u * 0.32f, u * 0.62f), CornerRadius(u * 0.08f))
}
