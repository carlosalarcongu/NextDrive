package com.carlosalarcongu.nextdrive

import com.carlosalarcongu.nextdrive.ui.LocaleHelper
import android.content.res.Configuration
import android.content.Context
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.carlosalarcongu.nextdrive.ui.I18n
import com.carlosalarcongu.nextdrive.ui.LocalAppLanguage
import com.carlosalarcongu.nextdrive.ui.Text
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import com.carlosalarcongu.nextdrive.ui.theme.LiquidGlassBackground
import com.carlosalarcongu.nextdrive.ui.theme.LocalIsDarkTheme
import com.carlosalarcongu.nextdrive.ui.theme.LocalLiquidGlass
import com.carlosalarcongu.nextdrive.ui.theme.LocalGlassLight
import com.carlosalarcongu.nextdrive.ui.theme.LocalRacing
import com.carlosalarcongu.nextdrive.ui.theme.RacingBackground
import com.carlosalarcongu.nextdrive.ui.theme.rememberGlassLight
import com.carlosalarcongu.nextdrive.ui.GlassNavigationBar
import com.carlosalarcongu.nextdrive.ui.GlassNavItem
import com.carlosalarcongu.nextdrive.ui.GlassNavHeight
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.carlosalarcongu.nextdrive.data.Expense
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.widget.Widgets
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme

sealed class AppScreen {
    object Garage : AppScreen()
    object FuelPrices : AppScreen()
    object StatisticsGlobal : AppScreen()
    object Upcoming : AppScreen()
    object Settings : AppScreen()
    object UserGuide : AppScreen()
    data class Legal(val terms: Boolean) : AppScreen()
    object Forecast : AppScreen()
    /** Registro de fotos de un coche. */
    data class Photos(val vehicleId: Long) : AppScreen()
    /** Últimos registros; vehicleId null = de todo el garaje. */
    data class Recent(val vehicleId: Long? = null) : AppScreen()
    /** Calculadora de combustible y recarga. */
    data class Calculator(val vehicleId: Long? = null) : AppScreen()
    /** «¿Y si…?»: cómo cambiaría el gasto del año. */
    data class Cases(val vehicleId: Long? = null) : AppScreen()

    data class AddEditVehicle(val vehicleId: Long? = null) : AppScreen()
    data class Dashboard(val vehicleId: Long) : AppScreen()
    data class AddRepostaje(val vehicleId: Long, val expenseId: Long? = null) : AppScreen()
    /** Revisión, reparación, avería, ITV, control o trámite. kindKey null = elegir el tipo. */
    data class AddIntervention(val vehicleId: Long, val kindKey: String? = null, val expenseId: Long? = null, val prefillTitle: String? = null) : AppScreen()
    data class DocumentPanel(val vehicleId: Long) : AppScreen()
    data class ServiceIntervals(val vehicleId: Long) : AppScreen()
    data class Hologram(val vehicleId: Long) : AppScreen()
}

class MainActivity : ComponentActivity() {
    // El idioma elegido también se aplica a los recursos (diálogos del sistema, fechas, sentido RTL)
    override fun attachBaseContext(newBase: Context) {
        val lang = I18n.resolve(PrefsStore.load(newBase).language, newBase)
        I18n.setLanguage(lang)
        super.attachBaseContext(LocaleHelper.wrap(newBase, lang))
    }

    private var widgetTarget by mutableStateOf<AppScreen?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Widgets.targetOf(intent)?.let { widgetTarget = it }
    }

    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); HoloImages.trim(level) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = AppDatabase.getDatabase(this)
        val viewModel: NextDriveViewModel by viewModels { NextDriveViewModelFactory(database.nextDriveDao()) }
        val sharedPrefs = PrefsStore.prefs(this)
        PrefsStore.migrate(this)
        ensureNotificationChannels(this)
        if (savedInstanceState == null) widgetTarget = Widgets.targetOf(intent)
        if (savedInstanceState == null) GarageIntro.pending = widgetTarget == null // los coches entran a aparcar al abrir la app
        enableEdgeToEdge()
        // Las alarmas de los recordatorios siguen siempre a lo guardado
        lifecycleScope.launch(Dispatchers.IO) {
            combine(database.nextDriveDao().getAllExpensesSyncFlow(), database.nextDriveDao().getAllVehicles()) { e, v -> e to v }
                .collect { (e, v) -> ReminderAlarms.sync(applicationContext, e, v); Widgets.refresh(applicationContext); BackupReminder.sync(applicationContext, v.isNotEmpty()) }
        }

        // Los documentos y adjuntos se copian a la app en cuanto se guardan
        lifecycleScope.launch(Dispatchers.IO) {
            val dao = database.nextDriveDao()
            Charging.markOldOnce(applicationContext, dao)
            PrivateFiles.tidy(applicationContext, dao)
            combine(dao.getAllExpensesSyncFlow(), dao.getAllDocumentsFlow()) { _, _ -> }.conflate().collect { PrivateFiles.adopt(applicationContext, dao) }
        }

        setContent {
            // Todas las preferencias se leen de PrefsStore y se refrescan solas al cambiar
            var userPrefs by remember { mutableStateOf(PrefsStore.load(sharedPrefs)) }
            DisposableEffect(Unit) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, _ -> userPrefs = PrefsStore.load(sp) }
                sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }

            // Idioma de la interfaz: se aplica antes de pintar nada y el árabe se dibuja de derecha a izquierda
            val context = LocalContext.current
            val appLanguage = remember(userPrefs.language) {
                I18n.ensureLoaded(context)
                I18n.resolve(userPrefs.language, context).also { lang ->
                    I18n.setLanguage(lang)
                    // Al cambiarlo en Ajustes se actualizan también los recursos sin reiniciar la pantalla
                    val cfg = Configuration(resources.configuration)
                    cfg.setLocale(I18n.localeFor(lang))
                    @Suppress("DEPRECATION") resources.updateConfiguration(cfg, resources.displayMetrics)
                }
            }

            CompositionLocalProvider(
                LocalAppLanguage provides appLanguage,
                LocalLayoutDirection provides if (I18n.isRtl(appLanguage)) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
            NextDriveTheme(
                themeMode = userPrefs.themeMode,
                palette = userPrefs.palette,
                fontSizeStr = userPrefs.fontSize,
                cardStyle = userPrefs.cardStyle,
                highContrast = userPrefs.highContrast,
                boldText = userPrefs.boldText,
                reduceMotion = userPrefs.reduceMotion,
                liquidGlass = userPrefs.liquidGlass
            ) {
                val glassLight = rememberGlassLight(enabled = LocalLiquidGlass.current && !userPrefs.reduceMotion)
                CompositionLocalProvider(LocalUserPrefs provides userPrefs, LocalGlassLight provides glassLight) {
                    // Con las dos vistas activas se pasa de una a otra con un botón; Ajustes decide con cuál se empieza
                    var smartNow by rememberSaveable(userPrefs.startSmart, userPrefs.smartView, userPrefs.garageView) { mutableStateOf(userPrefs.startSmart) }
                    val smart = userPrefs.smartView && (smartNow || !userPrefs.hasGarage)
                    val racing = LocalRacing.current
                    val nav = rememberNavigator()
                    val currentScreen = nav.current.screen
                    // Un widget abre directamente su pantalla, con el garaje detrás
                    LaunchedEffect(widgetTarget) { widgetTarget?.let { nav.open(it); widgetTarget = null } }
                    BackHandler(enabled = nav.canGoBack) { nav.back() }

                    val glass = LocalLiquidGlass.current
                    val hazeState = remember { HazeState() }
                    // La vista inteligente es una sola pantalla: el menú solo aparece fuera de ella, y con lo propio de cada sitio
                    fun hasBar(s: AppScreen) = Navigator.isTab(s) && !(smart && s == AppScreen.Garage)
                    val showNav = hasBar(currentScreen)
                    // El garaje 3D y el holograma ocupan la pantalla entera y son oscuros con cualquier tema
                    val darkScene = (currentScreen is AppScreen.Garage && !smart && !userPrefs.garageSimple) || currentScreen is AppScreen.Hologram
                    val darkTheme = LocalIsDarkTheme.current
                    val view = LocalView.current
                    LaunchedEffect(darkScene, darkTheme, userPrefs) {
                        WindowCompat.getInsetsController(window, view).apply {
                            isAppearanceLightStatusBars = !darkScene && !darkTheme
                            isAppearanceLightNavigationBars = !darkScene && !darkTheme
                        }
                    }
                    val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val density = LocalDensity.current
                    var barHeight by remember { mutableStateOf(0.dp) }
                    val tabSpace = if (glass) systemBottom + GlassNavHeight + GlassNavMargin * 2 else maxOf(barHeight, systemBottom + 80.dp)

                    val barShown = remember { MutableTransitionState(showNav) }.apply { targetState = showNav }
                    val barVisible = barShown.currentState || barShown.targetState

                    // Todo lo que hay detrás del menú (fondo incluido) es lo que el cristal desenfoca; sin menú no hay nada que desenfocar
                    Box(Modifier.fillMaxSize().then(if (glass && barVisible) Modifier.haze(hazeState) else Modifier)) {
                    if (glass) {
                        val scheme = MaterialTheme.colorScheme
                        LiquidGlassBackground(
                            base = if (darkTheme) Color(0xFF070A10) else Color(0xFFF3F5FA),
                            colors = listOf(scheme.primary, scheme.tertiary, scheme.secondary),
                            reduceMotion = userPrefs.reduceMotion, dark = darkTheme, paused = darkScene
                        )
                    }
                    if (racing && !userPrefs.highContrast) RacingBackground()
                    Scaffold(containerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { inner ->
                        Box(Modifier.fillMaxSize().padding(inner)) { NavHost(nav) { entry ->
                        // Lo que pida una pantalla que ya se está cerrando no cuenta
                        val navigateTo: (AppScreen) -> Unit = { if (nav.current.id == entry.id) nav.go(it) }
                        val navigateBack: () -> Unit = { if (nav.current.id == entry.id && !nav.back()) finish() }
                        val editExpense: (Expense) -> Unit = { e ->
                            navigateTo(if (e.category == "Repostaje") AppScreen.AddRepostaje(e.vehicleId, e.id) else AppScreen.AddIntervention(e.vehicleId, null, e.id))
                        }
                        val isTab = Navigator.isTab(entry.screen); val bar = hasBar(entry.screen)
                        val area = when {
                            entry.screen is AppScreen.Hologram -> Modifier
                            // Las pestañas llegan a los bordes y cada una respeta la barra de estado a su manera
                            isTab -> if (glass || !bar) Modifier else Modifier.padding(bottom = tabSpace)
                            else -> Modifier.windowInsetsPadding(WindowInsets.systemBars).imePadding()
                        }
                        CompositionLocalProvider(LocalBottomSpace provides if (!isTab) 0.dp else if (!bar) systemBottom else if (glass) tabSpace else 0.dp) {
                        Box(modifier = Modifier.fillMaxSize().then(area)) {
                            when (val screen = entry.screen) {
                                is AppScreen.Garage -> Crossfade(smart, animationSpec = tween(if (userPrefs.reduceMotion) 0 else 240), label = "vista") { inSmart -> if (inSmart) SmartScreen(viewModel, onGarage = if (userPrefs.hasGarage) ({ smartNow = false }) else null, go = navigateTo)
                                else GarageScreen(
                                    viewModel = viewModel,
                                    onNavigateToAddVehicle = { navigateTo(AppScreen.AddEditVehicle()) },
                                    onNavigateToEditVehicle = { id -> navigateTo(AppScreen.AddEditVehicle(id)) },
                                    onNavigateToAddRepostaje = { id -> navigateTo(AppScreen.AddRepostaje(id)) },
                                    onVehicleClick = { navigateTo(AppScreen.Dashboard(it)) },
                                    onNavigateToSettings = { navigateTo(AppScreen.Settings) },
                                    onNavigateToRecent = { navigateTo(AppScreen.Recent()) },
                                    onOpenExpense = editExpense,
                                    onSmartView = if (userPrefs.smartView) ({ smartNow = true }) else null
                                ) }
                                is AppScreen.FuelPrices -> FuelPricesScreen(onNavigateToSettings = { navigateTo(AppScreen.Settings) })

                                is AppScreen.StatisticsGlobal -> StatisticsPanelScreen(
                                    vehicleId = null, viewModel = viewModel, onNavigateBack = navigateBack,
                                    onNavigateToForecast = { navigateTo(AppScreen.Forecast) }, onNavigateToSettings = { navigateTo(AppScreen.Settings) },
                                    onNavigateToCalculator = { navigateTo(AppScreen.Calculator()) }, onNavigateToCases = { navigateTo(AppScreen.Cases(it)) }
                                )
                                is AppScreen.Recent -> RecentScreen(screen.vehicleId, viewModel, navigateBack, editExpense)
                                is AppScreen.Cases -> CasesScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.Calculator -> CalculatorScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.Forecast -> ForecastScreen(viewModel = viewModel, onNavigateBack = navigateBack)

                                is AppScreen.Upcoming -> UpcomingScreen(
                                    viewModel = viewModel,
                                    onEdit = { vId, eId, cat ->
                                        if (cat == "Repostaje") navigateTo(AppScreen.AddRepostaje(vId, eId)) else navigateTo(AppScreen.AddIntervention(vId, null, eId))
                                    },
                                    onNavigateToSettings = { navigateTo(AppScreen.Settings) }
                                )
                                is AppScreen.Settings -> SettingsScreen(
                                    viewModel = viewModel,
                                    onUpdatePref = { key, value -> PrefsStore.put(this@MainActivity, key, value) },
                                    onResetAppearance = { PrefsStore.resetAppearance(this@MainActivity) },
                                    onNavigateToUserGuide = { navigateTo(AppScreen.UserGuide) },
                                    onNavigateBack = navigateBack,
                                    onNavigateToLegal = { terms -> navigateTo(AppScreen.Legal(terms)) }
                                )
                                is AppScreen.UserGuide -> UserGuideScreen(navigateBack)
                                is AppScreen.Legal -> LegalScreen(screen.terms, navigateBack)
                                is AppScreen.AddEditVehicle -> AddVehicleScreen(screen.vehicleId, viewModel, onNavigateBack = navigateBack)
                                is AppScreen.Dashboard -> VehicleDashboardScreen(
                                    vehicleId = screen.vehicleId, viewModel = viewModel, onNavigateBack = navigateBack,
                                    onNavigateToEdit = { vId -> navigateTo(AppScreen.AddEditVehicle(vId)) },
                                    onNavigateToDocuments = { vId -> navigateTo(AppScreen.DocumentPanel(vId)) },
                                    // kind: clave de InterventionKind ("Gasolinera" = repostaje) o null para elegir
                                    onNavigateToAdd = { vId, kind ->
                                        if (kind == InterventionKind.REPOSTAJE.key) navigateTo(AppScreen.AddRepostaje(vId)) else navigateTo(AppScreen.AddIntervention(vId, kind))
                                    },
                                    onNavigateToEditExpense = { vId, cat, eId ->
                                        if (cat == "Repostaje") navigateTo(AppScreen.AddRepostaje(vId, eId)) else navigateTo(AppScreen.AddIntervention(vId, null, eId))
                                    },
                                    onNavigateToSettingsIntervals = { vId -> navigateTo(AppScreen.ServiceIntervals(vId)) },
                                    onNavigateToHologram = { vId -> navigateTo(AppScreen.Hologram(vId)) },
                                    onUpdateDashboardOrder = { newOrder -> PrefsStore.put(this@MainActivity, PrefKeys.DASHBOARD_ORDER, newOrder) },
                                    onNavigateToRecent = { vId -> navigateTo(AppScreen.Recent(vId)) },
                                    onNavigateToCalculator = { vId -> navigateTo(AppScreen.Calculator(vId)) },
                                    onNavigateToPhotos = { vId -> navigateTo(AppScreen.Photos(vId)) }
                                )
                                is AppScreen.AddRepostaje -> AddRepostajeScreen(screen.vehicleId, screen.expenseId, viewModel, navigateBack)
                                is AppScreen.AddIntervention -> InterventionScreen(
                                    vehicleId = screen.vehicleId, expenseId = screen.expenseId,
                                    initialKind = InterventionKind.byKey(screen.kindKey), prefillTitle = screen.prefillTitle,
                                    viewModel = viewModel, onNavigateBack = navigateBack,
                                    onPickRefuel = { if (nav.current.id == entry.id) nav.replace(AppScreen.AddRepostaje(screen.vehicleId)) }
                                )
                                is AppScreen.Photos -> PhotosScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.DocumentPanel -> DocumentPanelScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.ServiceIntervals -> ServiceIntervalsScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.Hologram -> HologramScreen(screen.vehicleId, viewModel, navigateBack)
                            }
                        }
                        }
                        } }
                    }
                    }

                    // Menú inferior: se esconde hacia abajo al entrar en una pantalla y vuelve al salir
                    val tabs = if (smart) smartDock(nav, viewModel) else listOf(
                        GlassNavItem(if (racing) "Boxes" else "Garaje", if (racing) Icons.Default.SportsScore else Icons.Default.DirectionsCar, nav.tab == AppScreen.Garage) { nav.go(AppScreen.Garage) },
                        GlassNavItem("Precios", Icons.Default.LocalGasStation, nav.tab == AppScreen.FuelPrices) { nav.go(AppScreen.FuelPrices) },
                        GlassNavItem(if (racing) "Telemetría" else "Gráficas", Icons.Default.BarChart, nav.tab == AppScreen.StatisticsGlobal) { nav.go(AppScreen.StatisticsGlobal) },
                        GlassNavItem(if (racing) "Estrategia" else "Próximos", Icons.Default.EventNote, nav.tab == AppScreen.Upcoming) { nav.go(AppScreen.Upcoming) }
                    )
                    val still = userPrefs.reduceMotion
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        AnimatedVisibility(
                            barShown, enter = if (still) EnterTransition.None else slideInVertically(tween(260)) { it } + fadeIn(tween(200)),
                            exit = if (still) ExitTransition.None else slideOutVertically(tween(200)) { it } + fadeOut(tween(160))
                        ) {
                            if (glass) GlassNavigationBar(hazeState = hazeState, overDark = darkScene || darkTheme, items = tabs)
                            else if (racing) RacingNavigationBar(tabs.map { t -> t.copy(onClick = { if (showNav) t.onClick() }) }, Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } })
                            else NavigationBar(Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } }) {
                                tabs.forEach { t -> NavigationBarItem(icon = { Icon(t.icon, null) }, label = { Text(t.label, maxLines = 1) }, selected = t.selected, onClick = { if (showNav) t.onClick() }) }
                            }
                        }
                        UndoBar(viewModel, Modifier.padding(bottom = if (showNav) tabSpace else systemBottom))
                    }
                }
            }
            }
        }
    }
}