package com.carlosalarcongu.nextdrive.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.AppScreen
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalRacing
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import com.carlosalarcongu.nextdrive.ui.theme.liquidRim
import java.util.Calendar

internal fun SmartKind.icon(electric: Boolean = false): ImageVector = when (this) {
    SmartKind.ADD_VEHICLE -> Icons.Default.DirectionsCar; SmartKind.GO_TO_CAR -> Icons.AutoMirrored.Filled.DirectionsWalk; SmartKind.RELEASE -> Icons.Default.CarRental
    SmartKind.DUE -> Icons.Default.NotificationsActive; SmartKind.REFUEL -> if (electric) Icons.Default.EvStation else Icons.Default.LocalGasStation
    SmartKind.REPEAT -> Icons.Default.Repeat; SmartKind.UPDATE_KM -> Icons.Default.Speed; SmartKind.PARK -> Icons.Default.LocalParking; SmartKind.ADD -> Icons.Default.Add
    SmartKind.PRICES -> Icons.Default.Sell; SmartKind.CALCULATOR -> Icons.Default.Calculate; SmartKind.RECENT -> Icons.Default.History; SmartKind.STATS -> Icons.Default.BarChart
}

@Composable
private fun SmartKind.color(): Color = LocalCategoryColors.current.let { c ->
    when (this) {
        SmartKind.REFUEL, SmartKind.PRICES -> c.fuel; SmartKind.DUE -> c.breakdown; SmartKind.GO_TO_CAR, SmartKind.PARK, SmartKind.RELEASE -> c.paperwork
        SmartKind.REPEAT, SmartKind.ADD, SmartKind.UPDATE_KM -> c.maintenance; else -> MaterialTheme.colorScheme.primary
    }
}

/**
 * Vista inteligente: una sola pantalla sin menús. Arriba, el coche del que toca hablar; debajo, lo que
 * conviene hacer ahora y por qué, y los accesos rápidos más probables. El resto está en «Todo».
 * [onGarage] vuelve a la vista de garaje, si también está activada.
 */
@Composable
fun SmartScreen(viewModel: NextDriveViewModel, onGarage: (() -> Unit)? = null, go: (AppScreen) -> Unit) {
    val racing = LocalRacing.current
    val context = LocalContext.current; val prefs = LocalUserPrefs.current; val scope = rememberCoroutineScope()
    val vehicles by viewModel.vehiclesState.collectAsState(); val expenses by viewModel.expensesState.collectAsState()
    val intervals by viewModel.allServiceIntervals.collectAsState()
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    var panel by rememberSaveable { mutableStateOf<HomePanel?>(null) }
    var locating by remember { mutableStateOf(false) }
    // «Ahora» cambia mientras la app está abierta: se vuelve a pensar cada minuto
    val now by produceState(System.currentTimeMillis(), expenses, vehicles) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(60_000) } }

    val cars = vehicles; val records = expenses
    if (cars == null || records == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SpeedometerLoader() }; return }
    val state = remember(cars, records, intervals, now, chosen) { SmartEngine.state(cars, records, intervals, now, chosen) }
    val v = state.vehicle; val electric = Charging.isElectric(v)

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) panel = HomePanel.PARK else Toast.makeText(context, I18n.tr("Permiso GPS denegado"), Toast.LENGTH_SHORT).show()
    }
    fun run(a: SmartAction) {
        performFeedback(context, prefs, FeedbackType.SELECT)
        if (a.kind == SmartKind.ADD_VEHICLE) return go(AppScreen.AddEditVehicle())
        val car = v ?: return
        when (a.kind) {
            SmartKind.GO_TO_CAR -> walkToCar(context, car)
            SmartKind.RELEASE -> viewModel.updateVehicle(Parking.release(context, car))
            SmartKind.DUE -> a.event?.let { go(AppScreen.AddIntervention(car.id, it.kind.key, prefillTitle = it.title)) }
            SmartKind.REFUEL -> go(AppScreen.AddRepostaje(car.id))
            SmartKind.REPEAT -> a.expense?.let(viewModel::repeatExpense)
            SmartKind.UPDATE_KM -> panel = HomePanel.KM
            SmartKind.PARK -> if (Parking.hasLocationPermission(context)) panel = HomePanel.PARK else askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            SmartKind.ADD -> go(AppScreen.AddIntervention(car.id))
            SmartKind.PRICES -> go(AppScreen.FuelPrices)
            SmartKind.CALCULATOR -> go(AppScreen.Calculator(car.id))
            SmartKind.RECENT -> go(AppScreen.Recent(car.id))
            SmartKind.STATS -> go(AppScreen.StatisticsGlobal)
            SmartKind.ADD_VEHICLE -> Unit
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(if (racing && v != null) Modifier else Modifier.statusBarsPadding().padding(top = 10.dp)).padding(bottom = 16.dp + LocalBottomSpace.current),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val buttons: @Composable () -> Unit = {
                if (onGarage != null) FloatingAction(Icons.Default.Garage, "Vista de garaje", onClick = onGarage)
                FloatingAction(Icons.Default.Apps, "Todo") { panel = HomePanel.ALL }
            }
            val summary = if (state.now.isEmpty()) "Todo en orden, no hay nada pendiente" else if (state.now.size == 1) "Una cosa para ahora" else "${state.now.size} cosas para ahora"
            val hello = prefs.ownerName.trim().let { n -> SmartEngine.greeting(now).let { if (n.isEmpty()) it else "$it, $n" } }
            val greeting: @Composable RowScope.() -> Unit = {
                Column(Modifier.weight(1f)) {
                    Text(hello, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                buttons()
            }
            if (racing && v != null) RaceHero(
                v, rememberRacePosition(v, viewModel), auto = true, edge = true, onOpen = { go(AppScreen.Dashboard(v.id)) }, header = greeting,
                onStep = if (cars.size < 2) null else ({ by -> chosen = cars[(cars.indexOfFirst { it.id == v.id } + by + cars.size) % cars.size].id })
            ) else {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = greeting)
                if (v != null) Box(Modifier.padding(horizontal = 16.dp)) { CarHero(v, cars, records, now, onOpen = { go(AppScreen.Dashboard(v.id)) }, onPick = { chosen = it }) }
            }

            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

            if (locating) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Buscando tu posición…") }

            state.now.forEachIndexed { i, a -> key(a.kind, a.title) { NowCard(a, first = i == 0, electric) { run(a) } } }

            if (state.shortcuts.isNotEmpty()) TileGrid(state.shortcuts, 3) { a, m -> ShortcutTile(a, electric, m) { run(a) } }

                if (racing && v != null) RaceDetails(v, cars, records, intervals, now, quiet = state.now.isEmpty())
            }
        }
        HomePanels(panel, { panel = it }, v, viewModel, scope, { locating = it }, onGarage, go)
    }
}

/** El coche en holograma, con lo esencial. Deslizar cambia de coche; tocar abre su panel. */
@Composable
private fun CarHero(v: Vehicle, cars: List<Vehicle>, expenses: List<Expense>, now: Long, onOpen: () -> Unit, onPick: (Long) -> Unit) {
    val prefs = LocalUserPrefs.current; val still = LocalReduceMotion.current; val shape = RoundedCornerShape(30.dp)
    val index = cars.indexOfFirst { it.id == v.id }.coerceAtLeast(0)
    val current by rememberUpdatedState(index); val list by rememberUpdatedState(cars); val pick by rememberUpdatedState(onPick)
    val name = holoDisplayName(v)
    val month = remember(expenses, v.id, now) {
        val start = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        expenses.filter { it.vehicleId == v.id && !it.isDeleted && it.dateMillis in start..now }.sumOf { it.totalCost }
    }
    Box(
        Modifier.fillMaxWidth().height(264.dp).liquidRim(shape).clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF0B1822), Color(0xFF050A10))))
            .pointerInput(Unit) {
                var dx = 0f
                detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                    val by = if (dx < -48.dp.toPx()) 1 else if (dx > 48.dp.toPx()) -1 else 0
                    if (by != 0 && list.size > 1) pick(list[(current + by + list.size) % list.size].id)
                }) { change, amount -> change.consume(); dx += amount }
            }
            .clickable(onClickLabel = tr("Abrir el panel de $name"), role = Role.Button, onClick = onOpen).testTag("coche")
    ) {
        AnimatedContent(
            v.id to index, contentKey = { it.first }, label = "coche", modifier = Modifier.matchParentSize(),
            transitionSpec = {
                val dir = if (targetState.second >= initialState.second) 1 else -1
                (if (still) EnterTransition.None togetherWith ExitTransition.None else (fadeIn() + slideInHorizontally { dir * it / 3 }) togetherWith (fadeOut() + slideOutHorizontally { -dir * it / 3 })) using null
            }
        ) { (id, _) -> cars.firstOrNull { it.id == id }?.let { VehicleHologram(it, parseHoloColor(it.colorHex) ?: HoloCyan, Modifier.fillMaxSize(), interactive = false, scanIn = false) } }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))))
        Row(Modifier.align(Alignment.BottomStart).padding(18.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(v.currentKm?.let { formatDistance(it, prefs) }, if (month > 0) "${formatMoney(month, prefs)} este mes" else null).joinToString(" · "), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.8f))
        }
        // Un punto por coche: además de situar, permite cambiar sin deslizar
        if (cars.size > 1) Row(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) {
            cars.forEachIndexed { i, c ->
                Box(Modifier.size(width = 32.dp, height = 40.dp).clickable(role = Role.Button) { onPick(c.id) }.semantics { contentDescription = holoDisplayName(c) }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = if (i == index) 20.dp else 8.dp, height = 8.dp).background(Color.White.copy(alpha = if (i == index) 1f else 0.45f), CircleShape))
                }
            }
        }
    }
}

/** Una propuesta explicada. La primera lleva el color fuerte: es lo que se espera que hagas. */
@Composable
private fun NowCard(a: SmartAction, first: Boolean, electric: Boolean, onClick: () -> Unit) {
    val color = a.kind.color(); val shape: Shape = if (LocalRacing.current) MaterialTheme.shapes.large else RoundedCornerShape(26.dp)
    val icon = a.event?.kind?.icon() ?: a.kind.icon(electric)
    val fill = if (first) Modifier.background(categoryBrush(color)) else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
    val text = if (first) Color.White else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().liquidRim(shape, if (first) 0.7f else 1f).clip(shape).then(fill).clickable(role = Role.Button, onClick = onClick).testTag("ahora").heightIn(min = if (first) 92.dp else 72.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(if (first) 52.dp else 42.dp).background(if (first) Color.White.copy(alpha = 0.2f) else color.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) { Icon(icon, null, tint = if (first) Color.White else color, modifier = Modifier.size(if (first) 28.dp else 22.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(a.title, color = text, style = if (first) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            a.reason?.let { Text(it, color = text.copy(alpha = if (first) 0.9f else 0.75f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        Icon(if (a.kind == SmartKind.REPEAT) Icons.Default.Check else Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = text)
    }
}

@Composable
private fun ShortcutTile(a: SmartAction, electric: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape: Shape = if (LocalRacing.current) MaterialTheme.shapes.medium else RoundedCornerShape(24.dp)
    Column(
        modifier.liquidRim(shape).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(role = Role.Button, onClick = onClick).heightIn(min = 96.dp).padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(a.kind.icon(electric), null, tint = a.kind.color(), modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(8.dp))
        Text(a.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
