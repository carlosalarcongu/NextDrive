package com.carlosalarcongu.nextdrive.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.carlosalarcongu.nextdrive.AppScreen
import com.carlosalarcongu.nextdrive.ui.theme.LocalRacing
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion

/** Una pantalla abierta. [id] la distingue de otra igual y es la llave con la que se guarda su estado. */
data class NavEntry(val id: Int, val screen: AppScreen)

/**
 * Pantallas abiertas. Debajo siempre está el garaje; las otras pestañas se ponen encima y se
 * sustituyen entre sí, así que «atrás» desde cualquier pestaña vuelve al garaje y desde el garaje sale.
 */
class Navigator(entries: List<NavEntry> = listOf(HOME)) {
    var entries by mutableStateOf(entries.ifEmpty { listOf(HOME) }); private set
    /** Sentido de la última navegación, para animarla hacia el lado correcto. */
    var forward = true; private set
    private var nextId = maxOf(FIRST_ID, (entries.maxOfOrNull { it.id } ?: 0) + 1)

    val current: NavEntry get() = entries.last()
    /** Pestaña que queda debajo de lo que haya abierto. */
    val tab: AppScreen get() = entries.last { isTab(it.screen) }.screen
    val canGoBack: Boolean get() = entries.size > 1

    fun go(screen: AppScreen) {
        if (current.screen == screen) return // doble toque
        forward = true
        entries = when {
            screen == AppScreen.Garage -> listOf(HOME)
            isTab(screen) -> listOf(HOME, NavEntry(TABS.indexOf(screen), screen))
            else -> entries + NavEntry(nextId++, screen)
        }
    }

    fun back(): Boolean { if (!canGoBack) return false; forward = false; entries = entries.dropLast(1); return true }

    /** Cambia la pantalla actual por otra, sin dejarla detrás. */
    fun replace(screen: AppScreen) { forward = true; entries = entries.dropLast(1).ifEmpty { listOf(HOME) } + NavEntry(nextId++, screen) }

    /** Entrada directa (widget): la pantalla pedida, con el garaje detrás. */
    fun open(screen: AppScreen) { forward = true; entries = listOf(HOME); go(screen) }

    companion object {
        val TABS = listOf(AppScreen.Garage, AppScreen.FuelPrices, AppScreen.StatisticsGlobal, AppScreen.Upcoming)
        /** Las pestañas usan su posición como id, así su estado sobrevive al ir y volver. */
        const val FIRST_ID = 10
        private val HOME = NavEntry(0, AppScreen.Garage)
        fun isTab(s: AppScreen) = s in TABS

        val Saver = listSaver<Navigator, String>(
            save = { nav -> nav.entries.map { "${it.id}|${encode(it.screen)}" } },
            restore = { saved -> Navigator(saved.mapNotNull { s -> decode(s.substringAfter('|'))?.let { NavEntry(s.substringBefore('|').toInt(), it) } }) }
        )

        /** Texto de una pantalla, para recuperarla si Android cierra la app en segundo plano. */
        internal fun encode(s: AppScreen): String = when (s) {
            AppScreen.Garage -> "garage"; AppScreen.FuelPrices -> "prices"; AppScreen.StatisticsGlobal -> "stats"; AppScreen.Upcoming -> "upcoming"
            AppScreen.Settings -> "settings"; AppScreen.UserGuide -> "guide"; AppScreen.Forecast -> "forecast"
            is AppScreen.Legal -> "legal|${s.terms}"
            is AppScreen.Recent -> "recent|${s.vehicleId ?: ""}"
            is AppScreen.Calculator -> "calc|${s.vehicleId ?: ""}"
            is AppScreen.Cases -> "cases|${s.vehicleId ?: ""}"
            is AppScreen.AddEditVehicle -> "vehicle|${s.vehicleId ?: ""}"
            is AppScreen.Dashboard -> "dashboard|${s.vehicleId}"
            is AppScreen.AddRepostaje -> "refuel|${s.vehicleId}|${s.expenseId ?: ""}"
            // El título, que puede llevar cualquier carácter, va el último
            is AppScreen.AddIntervention -> "job|${s.vehicleId}|${s.kindKey ?: ""}|${s.expenseId ?: ""}|${s.prefillTitle ?: ""}"
            is AppScreen.Photos -> "photos|${s.vehicleId}"
            is AppScreen.DocumentPanel -> "documents|${s.vehicleId}"
            is AppScreen.ServiceIntervals -> "intervals|${s.vehicleId}"
            is AppScreen.Hologram -> "hologram|${s.vehicleId}"
        }

        internal fun decode(text: String): AppScreen? {
            val p = text.split("|", limit = 5)
            fun id(i: Int) = p.getOrNull(i)?.toLongOrNull()
            fun str(i: Int) = p.getOrNull(i)?.takeIf { it.isNotEmpty() }
            return when (p[0]) {
                "garage" -> AppScreen.Garage; "prices" -> AppScreen.FuelPrices; "stats" -> AppScreen.StatisticsGlobal; "upcoming" -> AppScreen.Upcoming
                "settings" -> AppScreen.Settings; "guide" -> AppScreen.UserGuide; "forecast" -> AppScreen.Forecast
                "legal" -> AppScreen.Legal(p.getOrNull(1) == "true")
                "recent" -> AppScreen.Recent(id(1)); "calc" -> AppScreen.Calculator(id(1)); "cases" -> AppScreen.Cases(id(1)); "vehicle" -> AppScreen.AddEditVehicle(id(1))
                "dashboard" -> id(1)?.let { AppScreen.Dashboard(it) }
                "refuel" -> id(1)?.let { AppScreen.AddRepostaje(it, id(2)) }
                "job" -> id(1)?.let { AppScreen.AddIntervention(it, str(2), id(3), str(4)) }
                "photos" -> id(1)?.let { AppScreen.Photos(it) }
                "documents" -> id(1)?.let { AppScreen.DocumentPanel(it) }
                "intervals" -> id(1)?.let { AppScreen.ServiceIntervals(it) }
                "hologram" -> id(1)?.let { AppScreen.Hologram(it) }
                else -> null
            }
        }
    }
}

@Composable
fun rememberNavigator(): Navigator = rememberSaveable(saver = Navigator.Saver) { Navigator() }

/**
 * Pinta la pantalla actual y anima el paso de una a otra: las pestañas se funden, las demás se
 * deslizan un poco hacia el lado en que se navega y el holograma se acerca. Cada pantalla abierta
 * conserva su estado (desplazamiento, filtros…) mientras siga en la pila.
 */
@Composable
fun NavHost(nav: Navigator, content: @Composable (NavEntry) -> Unit) {
    val holder = rememberSaveableStateHolder()
    val reduceMotion = LocalReduceMotion.current
    val racing = LocalRacing.current
    val towards = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1

    // Al cerrar una pantalla se olvida lo que guardaba
    val alive = remember { HashSet<Int>() }
    LaunchedEffect(nav.entries) {
        val ids = nav.entries.map { it.id }.toSet()
        (alive - ids).filter { it >= Navigator.FIRST_ID }.forEach { holder.removeState(it) }
        alive.clear(); alive.addAll(ids)
    }

    AnimatedContent(
        targetState = nav.current, contentKey = { it.id }, label = "pantalla", modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val from = initialState.screen; val to = targetState.screen; val dir = if (nav.forward) towards else -towards
            val transition = when {
                reduceMotion -> EnterTransition.None togetherWith ExitTransition.None
                !racing && Navigator.isTab(from) && Navigator.isTab(to) -> fadeIn(tween(200, 60)) togetherWith fadeOut(tween(90))
                // En Racing las pantallas pasan de lado a lado, como un coche por la recta
                racing -> (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * it } + fadeIn(tween(120))) togetherWith (slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { -dir * it } + fadeOut(tween(200)))
                to is AppScreen.Hologram -> (fadeIn(tween(260, 40)) + scaleIn(tween(320, easing = FastOutSlowInEasing), 0.92f)) togetherWith fadeOut(tween(120))
                from is AppScreen.Hologram -> fadeIn(tween(220, 60)) togetherWith (fadeOut(tween(140)) + scaleOut(tween(200), 0.94f))
                else -> (fadeIn(tween(200, 60)) + slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { dir * it / 10 }) togetherWith
                    (fadeOut(tween(100)) + slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -dir * it / 10 })
            }
            transition using null
        }
    ) { entry ->
        Box(Modifier.fillMaxSize()) {
            holder.SaveableStateProvider(entry.id) { content(entry) }
            // La pantalla que se va ya no responde: un toque de más no puede guardar dos veces
            if (entry.id != nav.current.id) Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
            })
        }
    }
}
