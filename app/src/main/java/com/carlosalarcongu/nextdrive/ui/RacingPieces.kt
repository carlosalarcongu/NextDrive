package com.carlosalarcongu.nextdrive.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.ServiceInterval
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import com.carlosalarcongu.nextdrive.ui.theme.Racing
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/** Paralelogramo inclinado hacia delante, como los rótulos de una retransmisión. */
internal val SlantShape = GenericShape { size, direction ->
    val k = minOf(size.height * 0.28f, size.width * 0.2f)
    if (direction == LayoutDirection.Ltr) { moveTo(k, 0f); lineTo(size.width, 0f); lineTo(size.width - k, size.height); lineTo(0f, size.height) }
    else { moveTo(0f, 0f); lineTo(size.width - k, 0f); lineTo(size.width, size.height); lineTo(k, size.height) }
    close()
}

private val Pace.color: Color get() = when (this) { Pace.BEST -> Racing.Purple; Pace.BETTER -> Racing.Green; Pace.WORSE -> Racing.Yellow }
private val Pace.label: String get() = when (this) { Pace.BEST -> "Récord"; Pace.BETTER -> "Mejora"; Pace.WORSE -> "Más lenta" }

// ----------------------------------------------------------------------------- Parrilla

/**
 * Pista en perspectiva con el coche y el semáforo: se encienden las cinco luces, se apagan y sale disparada
 * la pista (el coche no se mueve). Tocar el semáforo repite la salida; [auto] la da sola la primera vez.
 * [header] va encima, bajo la barra de estado si [edge]; [onStep] pasa al coche siguiente o al anterior.
 */
@Composable
internal fun RaceHero(v: Vehicle, position: Int?, modifier: Modifier = Modifier, auto: Boolean = false, edge: Boolean = false, onStep: ((Int) -> Unit)? = null, onOpen: () -> Unit, header: @Composable RowScope.() -> Unit = {}) {
    val still = LocalReduceMotion.current; val feedback = rememberFeedback()
    // La salida se da una vez al abrir la vista, no cada vez que se vuelve a ella
    var starts by rememberSaveable { mutableIntStateOf(0) }
    var done by rememberSaveable { mutableIntStateOf(if (auto) -1 else 0) }
    var lit by remember { mutableIntStateOf(0) }
    var go by remember { mutableStateOf(false) }
    val road = remember { Animatable(0f) }
    LaunchedEffect(starts, still) {
        if (still || done == starts) return@LaunchedEffect
        go = false; road.snapTo(0f)
        for (i in 1..5) { lit = i; if (starts > 0) feedback(FeedbackType.CLICK); delay(420) }
        delay((250L..900L).random()) // en una salida de verdad nunca se sabe cuándo
        lit = 0; go = true; done = starts
        if (starts > 0) feedback(FeedbackType.SUCCESS)
        road.animateTo(46f, tween(3600, easing = CubicBezierEasing(0.22f, 0.0f, 0.2f, 1f)))
        go = false
    }
    val step by rememberUpdatedState(onStep)
    val top = if (edge) WindowInsets.statusBars.asPaddingValues().calculateTopPadding() else 0.dp
    // Con letra grande la cabecera crece y el semáforo baja con ella
    val density = LocalDensity.current
    var head by remember { mutableStateOf(if (edge) 62.dp else 0.dp) }

    Box(
        modifier.fillMaxWidth().height(top + head + 310.dp).then(if (onStep == null) Modifier else Modifier.pointerInput(Unit) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -48.dp.toPx()) step?.invoke(1) else if (dx > 48.dp.toPx()) step?.invoke(-1) }) { change, amount -> change.consume(); dx += amount }
        })
    ) {
        Canvas(Modifier.matchParentSize()) { drawTrack(road.value, speed = if (go) (1f - road.value / 46f) else 0f) }
        if (edge) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = top + 10.dp).onSizeChanged { head = with(density) { it.height.toDp() } + 12.dp }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = header)
        // Semáforo
        Column(Modifier.align(Alignment.TopCenter).padding(top = top + head + 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.background(Color(0xFF050506), MaterialTheme.shapes.small).border(1.dp, Racing.Line, MaterialTheme.shapes.small)
                    .clickable(enabled = !still && lit == 0, onClickLabel = tr("Repetir la salida"), role = Role.Button) { starts++ }
                    .semantics { contentDescription = I18n.tr("Semáforo de salida") }.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (i in 1..5) Canvas(Modifier.size(26.dp)) {
                    val on = i <= lit; val c = if (go) Racing.Green else if (on) Racing.Red else Color(0xFF26262B)
                    if (on || go) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.8f), Color.Transparent), radius = size.width), radius = size.width)
                    drawCircle(c); drawCircle(Color.White.copy(alpha = if (on || go) 0.5f else 0.08f), size.width * 0.16f, Offset(size.width * 0.38f, size.height * 0.34f))
                }
            }
            if (go) Text("¡GAS, GAS, GAS!", color = Racing.Green, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        }
        val name = holoDisplayName(v)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.86f).height(250.dp).clickable(onClickLabel = tr("Abrir el panel de $name"), role = Role.Button, onClick = onOpen).testTag("coche"), contentAlignment = Alignment.TopCenter) {
            key(v.id) { VehicleHologram(v, parseHoloColor(v.colorHex) ?: Racing.White, Modifier.fillMaxSize(), interactive = false, showStage = false, scanIn = false, reflect = true) }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (position != null) Box(Modifier.background(Racing.Red, SlantShape).padding(horizontal = 18.dp, vertical = 8.dp)) { Text("P$position", color = Color.White, style = MaterialTheme.typography.titleLarge) }
            Column(Modifier.weight(1f).background(Color(0xE60E0E11), SlantShape).padding(horizontal = 18.dp, vertical = 5.dp)) {
                Text(name.uppercase(), color = Racing.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(v.licensePlate, v.horsepower?.let { "$it CV" }, v.modelYear?.toString(), fuelTypeLabel(v.fuelType).takeIf { !v.fuelType.isNullOrBlank() }).joinToString(" · "), color = Racing.Grey, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onStep != null) Box(Modifier.background(Racing.Panel, SlantShape).clickable(role = Role.Button) { onStep(1) }.semantics { contentDescription = I18n.tr("Siguiente coche") }.padding(horizontal = 16.dp, vertical = 12.dp)) { Icon(Icons.Default.SkipNext, null, tint = Racing.White) }
        }
    }
}

/** La posición de [v] entre tus coches por lo que cuesta cada kilómetro; null si no hay con quién compararlo. */
@Composable
internal fun rememberRacePosition(v: Vehicle, viewModel: NextDriveViewModel): Int? {
    val cars by viewModel.allVehicles.collectAsState(); val expenses by viewModel.allExpenses.collectAsState()
    return remember(v.id, cars, expenses) { if (cars.size < 2) null else RacingEngine.standings(cars, expenses, System.currentTimeMillis()).indexOfFirst { it.vehicle.id == v.id }.takeIf { it >= 0 }?.plus(1) }
}

/** Recta de meta: cielo nocturno, gradas con luces, asfalto, pianos y línea discontinua. [run] = metros recorridos. */
private fun DrawScope.drawTrack(run: Float, speed: Float) {
    val w = size.width; val h = size.height; val horizon = h * 0.50f; val cx = w / 2
    drawRect(Brush.verticalGradient(listOf(Color(0xFF08080B), Color(0xFF1B0A10), Color(0xFF3A0D14)), endY = horizon), size = Size(w, horizon))
    // Gradas y focos
    val stand = Path().apply { moveTo(0f, h * 0.36f); lineTo(cx * 0.82f, horizon); lineTo(0f, horizon); close(); moveTo(w, h * 0.36f); lineTo(cx * 1.18f, horizon); lineTo(w, horizon); close() }
    drawPath(stand, Color(0xFF141418))
    for (i in 0..5) for (s in listOf(-1, 1)) {
        val k = i / 6f; val x = if (s < 0) cx * 0.8f * k else w - cx * 0.8f * k; val y = h * 0.36f + (horizon - h * 0.36f) * k
        val r = 13.dp.toPx() * (1 - k * 0.8f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
    }
    drawRect(Color(0xFF0C0D0C), Offset(0f, horizon), Size(w, h - horizon))
    // Profundidad z ≥ 1: y = horizonte + alto / z
    val depth = h - horizon
    fun y(z: Float) = horizon + depth / z
    fun x(side: Float, z: Float) = cx + side * w * 0.72f / z
    fun strip(a: Float, b: Float, z0: Float, z1: Float, color: Color) = drawPath(Path().apply { moveTo(x(a, z0), y(z0)); lineTo(x(b, z0), y(z0)); lineTo(x(b, z1), y(z1)); lineTo(x(a, z1), y(z1)); close() }, color)
    drawPath(Path().apply { moveTo(x(-1f, 40f), y(40f)); lineTo(x(1f, 40f), y(40f)); lineTo(x(1f, 1f), h); lineTo(x(-1f, 1f), h); close() }, Brush.verticalGradient(listOf(Color(0xFF26262B), Color(0xFF17171A)), horizon, h))
    // Pianos y discontinua, que son los que dan la velocidad
    val shift = run % 1f
    for (i in 0 until 26) {
        val z0 = (i - shift + 1f).coerceAtLeast(1f); val z1 = i - shift + 2f; if (z1 <= 1f) continue
        val red = (i + run.toInt()) % 2 == 0
        for (s in listOf(-1f, 1f)) strip(s, s * 1.14f, z0, z1, if (red) Racing.Red else Racing.White)
        if (red) strip(-0.018f, 0.018f, z0, z1, Color.White.copy(alpha = 0.75f))
    }
    // Cajón de salida, que se queda atrás al arrancar
    val box = 1.7f - run
    if (box > 1.02f) { strip(-0.62f, 0.62f, box, box + 0.05f, Color.White); strip(-0.62f, -0.58f, box, box + 0.7f, Color.White); strip(0.58f, 0.62f, box, box + 0.7f, Color.White) }
    // Estelas
    if (speed > 0.02f) for (i in 0 until 26) {
        val a = i * 2.399f; val p = (i * 0.618f + run * 0.55f) % 1f; val d = Offset(cos(a), sin(a)); val from = w * (0.18f + p * 0.7f); val c = Offset(cx, horizon)
        drawLine(Color.White.copy(alpha = 0.38f * speed * p), c + d * from, c + d * (from + w * 0.16f * speed), (0.8f + p * 1.6f).dp.toPx(), StrokeCap.Round)
    }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Racing.Carbon), startY = h * 0.86f, endY = h))
}

// ----------------------------------------------------------------------------- Radio y cuadro

@Composable
internal fun RaceRadio(call: RadioCall) {
    val color = if (call.urgent) Racing.Yellow else Racing.White
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(if (call.urgent) Color(0xFF2A2405) else Racing.Panel).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.testTag("radio").height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(if (call.urgent) Racing.Yellow else Racing.Red))
        Icon(if (call.urgent) Icons.Default.Campaign else Icons.Default.Headset, null, tint = color, modifier = Modifier.padding(14.dp).size(26.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp).padding(end = 14.dp)) {
            Text("RADIO DEL EQUIPO", color = Racing.Grey, style = MaterialTheme.typography.labelSmall)
            Text(call.text, color = color, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Cuentavueltas: la aguja es lo que llevas gastado desde el último repostaje; la zona roja, parar ya. */
@Composable
internal fun RaceCluster(v: Vehicle, pit: PitWindow?, electric: Boolean) {
    val prefs = LocalUserPrefs.current; val still = LocalReduceMotion.current
    val needle = remember(v.id) { Animatable(if (still) pit?.fraction ?: 0f else 0f) }
    var swept by rememberSaveable(v.id) { mutableStateOf(false) }
    LaunchedEffect(pit?.fraction, still, v.id) {
        val to = pit?.fraction ?: 0f
        if (still) { needle.snapTo(to); return@LaunchedEffect }
        // Al dar el contacto la aguja sube a tope y vuelve
        if (!swept) { needle.animateTo(1f, tween(650, easing = FastOutSlowInEasing)); swept = true }
        needle.animateTo(to, spring(0.62f, 90f))
    }
    val measurer = rememberTextMeasurer()
    val digits = TextStyle(color = Racing.White, fontSize = 15.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic)
    val value = when { pit == null -> "--"; pit.kmLeft != null -> formatNumber(kmToUnit(pit.kmLeft, prefs)); else -> formatNumber(pit.daysLeft ?: 0) }
    val unit = when { pit == null -> if (electric) "Recarga cuando quieras" else "Reposta dos veces para calibrar"; pit.kmLeft != null -> "${prefs.distUnit} para el pit stop"; else -> "días para el pit stop" }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(Brush.verticalGradient(listOf(Color(0xFF1D1D22), Color(0xFF0D0D10)))).border(1.dp, Racing.Line, MaterialTheme.shapes.large).semantics(mergeDescendants = true) {}.testTag("cuadro").padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Luces de cambio
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val n = 15; val gap = size.width / n; val lit = (needle.value * n + 0.01f).toInt()
            for (i in 0 until n) {
                val c = if (i < 6) Racing.Green else if (i < 11) Racing.Yellow else Racing.Red; val at = Offset(gap * (i + 0.5f), size.height / 2)
                if (i < lit) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.6f), Color.Transparent), at, 11.dp.toPx()), 11.dp.toPx(), at)
                drawCircle(if (i < lit) c else Color(0xFF2B2B31), 5.dp.toPx(), at)
            }
        }
        Box(Modifier.padding(top = 10.dp).widthIn(max = 330.dp).fillMaxWidth().aspectRatio(1.28f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val r = size.width / 2 * 0.96f; val c = Offset(size.width / 2, r + size.width * 0.02f); val from = 160f; val sweep = 220f
                fun p(deg: Float, rr: Float) = Math.toRadians(deg.toDouble()).let { Offset(c.x + rr * cos(it).toFloat(), c.y + rr * sin(it).toFloat()) }
                val box = Size(r * 2, r * 2); val at = Offset(c.x - r, c.y - r)
                drawCircle(Brush.radialGradient(listOf(Color(0xFF232329), Color(0xFF0A0A0C)), c, r), r, c)
                drawArc(Racing.White.copy(alpha = 0.85f), from, sweep * 0.8f, false, at, box, style = Stroke(3.dp.toPx()))
                drawArc(Racing.Yellow, from + sweep * 0.7f, sweep * 0.15f, false, Offset(at.x + 6.dp.toPx(), at.y + 6.dp.toPx()), Size(box.width - 12.dp.toPx(), box.height - 12.dp.toPx()), style = Stroke(5.dp.toPx()))
                drawArc(Racing.Red, from + sweep * 0.85f, sweep * 0.15f, false, Offset(at.x + 6.dp.toPx(), at.y + 6.dp.toPx()), Size(box.width - 12.dp.toPx(), box.height - 12.dp.toPx()), style = Stroke(12.dp.toPx()))
                for (i in 0..50) {
                    val deg = from + sweep * i / 50; val big = i % 5 == 0
                    drawLine(if (i >= 43) Racing.White else Racing.White.copy(alpha = if (big) 1f else 0.5f), p(deg, r * 0.985f), p(deg, r * if (big) 0.88f else 0.935f), if (big) 3.dp.toPx() else 1.2.dp.toPx())
                    if (big) { val t = measurer.measure((i / 5).toString(), digits.copy(color = if (i >= 45) Racing.Red else Racing.White)); val o = p(deg, r * 0.77f); drawText(t, topLeft = Offset(o.x - t.size.width / 2, o.y - t.size.height / 2)) }
                }
                // Estela y aguja
                val deg = sweep * needle.value
                drawArc(Brush.sweepGradient(listOf(Racing.Red.copy(alpha = 0.05f), Racing.Red.copy(alpha = 0.38f)), c), from, deg, false, Offset(c.x - r * 0.62f, c.y - r * 0.62f), Size(r * 1.24f, r * 1.24f), style = Stroke(r * 0.12f))
                rotate(from + deg, c) {
                    val n = Path().apply { moveTo(c.x + r * 0.90f, c.y); lineTo(c.x + r * 0.46f, c.y - 4.5.dp.toPx()); lineTo(c.x + r * 0.46f, c.y + 4.5.dp.toPx()); close() }
                    drawPath(n, Racing.Red.copy(alpha = 0.35f), style = Stroke(7.dp.toPx())); drawPath(n, Racing.Red)
                }
                drawCircle(Brush.verticalGradient(listOf(Color(0xFF1B1B20), Color(0xFF070708)), c.y - r * 0.47f, c.y + r * 0.47f), r * 0.47f, c); drawCircle(Racing.Line, r * 0.47f, c, style = Stroke(1.5.dp.toPx()))
            }
            Column(Modifier.fillMaxWidth(0.42f).offset(y = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, color = Racing.White, style = MaterialTheme.typography.headlineLarge, maxLines = 1)
                Text(unit, color = Racing.Grey, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 3)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (electric) "×10 % de la batería" else "×10 % del depósito usado", color = Racing.Grey, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            Text(v.currentKm?.let { formatDistance(it, prefs) } ?: "-- ${prefs.distUnit}", color = Racing.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.background(Color.Black).border(1.dp, Racing.Line).padding(horizontal = 10.dp, vertical = 4.dp))
        }
    }
}

// ----------------------------------------------------------------------------- Cronos y clasificación

@Composable
private fun BoardTitle(title: String, note: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.background(Racing.Red, SlantShape).padding(horizontal = 18.dp, vertical = 6.dp)) { Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() }) }
    Text(note, color = Racing.Grey, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp))
}

@Composable
internal fun RaceLaps(laps: List<Lap>, format: (Double) -> String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    BoardTitle("ÚLTIMAS VUELTAS", "De repostaje a repostaje, por consumo")
    if (laps.isEmpty()) { Text("Anota los kilómetros en cada repostaje y aquí saldrán tus vueltas.", color = Racing.Grey, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp)); return@Column }
    val worst = laps.maxOf { it.value }
    laps.takeLast(5).reversed().forEach { l ->
        Row(Modifier.fillMaxWidth().background(Racing.Panel).height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(l.pace.color))
            Text("V${l.number}", color = Racing.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 12.dp).width(44.dp))
            Column(Modifier.weight(1f).padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Color y palabra: que no dependa solo del color
                Text(l.pace.label, color = l.pace.color, style = MaterialTheme.typography.labelSmall)
                Box(Modifier.fillMaxWidth((l.value / worst).toFloat().coerceIn(0.05f, 1f)).height(4.dp).background(l.pace.color))
            }
            Column(Modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.End) {
                Text(format(l.value), color = Racing.White, style = MaterialTheme.typography.titleSmall)
                if (l.gap > 0) Text("+${format(l.gap)}", color = Racing.Grey, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
internal fun RaceStandings(list: List<Standing>, current: Long?, onPick: (Long) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val prefs = LocalUserPrefs.current
    BoardTitle("CLASIFICACIÓN", "Coste por ${prefs.distUnit}, con todo tu historial")
    list.forEachIndexed { i, s ->
        val on = s.vehicle.id == current
        Row(Modifier.fillMaxWidth().background(if (on) Color(0xFF2A1215) else Racing.Panel).clickable(role = Role.Button) { onPick(s.vehicle.id) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(46.dp).heightIn(min = 48.dp).background(if (i == 0 && s.costPerKm != null) Racing.Yellow else Color(0xFF26262C)), contentAlignment = Alignment.Center) { Text("${i + 1}", color = if (i == 0 && s.costPerKm != null) Color.Black else Racing.White, style = MaterialTheme.typography.titleMedium) }
            Box(Modifier.width(5.dp).height(28.dp).background(parseHoloColor(s.vehicle.colorHex) ?: HoloCyan))
            Text(holoDisplayName(s.vehicle).uppercase(), color = Racing.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            Text(when { s.costPerKm == null -> "SIN TIEMPO"; i == 0 -> formatUnitPrice(s.costPerKm, prefs, prefs.distUnit); else -> "+" + formatUnitPrice(s.gap ?: 0.0, prefs, prefs.distUnit) }, color = if (s.costPerKm == null) Racing.Grey else Racing.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 12.dp))
        }
    }
}

// ----------------------------------------------------------------------------- Menú

/** Menú inferior del tema Racing: rótulos inclinados sobre un piano rojo y blanco. */
@Composable
fun RacingNavigationBar(items: List<GlassNavItem>, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().background(Color(0xFF0A0A0C))) {
    Canvas(Modifier.fillMaxWidth().height(5.dp)) {
        val step = 18.dp.toPx(); var x = 0f; var i = 0
        while (x < size.width) { drawRect(if (i % 2 == 0) Racing.Red else Racing.White, Offset(x, 0f), Size(step, size.height)); x += step; i++ }
    }
    Row(Modifier.selectableGroup().navigationBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp).height(58.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEach { item ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(SlantShape).background(if (item.selected) Brush.verticalGradient(listOf(Racing.Red, Color(0xFFB00A17))) else Brush.verticalGradient(listOf(Color(0xFF1C1C21), Color(0xFF131316))))
                    .selectable(selected = item.selected, role = if (items.any { it.selected }) Role.Tab else Role.Button, onClick = item.onClick),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                val c = if (item.selected) Color.White else Racing.Grey
                Icon(item.icon, null, tint = c)
                Text(item.label, color = c, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Lo que el tema Racing añade a la vista de un coche: el ingeniero de pista (si no hay nada más urgente que decir) y el cuentavueltas. */
@Composable
internal fun RaceDetails(v: Vehicle, cars: List<Vehicle>, expenses: List<Expense>, intervals: List<ServiceInterval>, now: Long, quiet: Boolean) {
    val prefs = LocalUserPrefs.current; val electric = Charging.isElectric(v)
    val events = remember(v, cars, expenses, intervals) { UpcomingEngine.all(listOf(v), expenses.filter { it.vehicleId == v.id }, intervals, now) }
    val pit = remember(v, events) { RacingEngine.pit(v, events, now) }
    if (quiet) {
        val laps = remember(v.id, expenses) { RacingEngine.laps(expenses.filter { it.vehicleId == v.id && !it.isDeleted && it.dateMillis <= now }, electric) }
        RaceRadio(RacingEngine.radio(v, pit, laps, events, now) { if (electric) formatChargeConsumption(it, prefs) else formatConsumption(it, prefs) })
    }
    RaceCluster(v, pit, electric)
}
