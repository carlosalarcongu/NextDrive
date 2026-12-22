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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import com.carlosalarcongu.nextdrive.ui.theme.LiquidGlassBackground
import com.carlosalarcongu.nextdrive.ui.theme.LocalIsDarkTheme
import com.carlosalarcongu.nextdrive.ui.theme.LocalLiquidGlass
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
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = AppDatabase.getDatabase(this)
        val viewModel: NextDriveViewModel by viewModels { NextDriveViewModelFactory(database.nextDriveDao()) }
        val sharedPrefs = PrefsStore.prefs(this)
        ensureNotificationChannels(this)
        if (savedInstanceState == null) widgetTarget = Widgets.targetOf(intent)
        if (savedInstanceState == null) GarageIntro.pending = widgetTarget == null // los coches entran a aparcar al abrir la app
        enableEdgeToEdge()
        // Las alarmas de los recordatorios siguen siempre a lo guardado
        lifecycleScope.launch(Dispatchers.IO) {
            combine(database.nextDriveDao().getAllExpensesSyncFlow(), database.nextDriveDao().getAllVehicles()) { e, v -> e to v }
                .collect { (e, v) -> ReminderAlarms.sync(applicationContext, e, v); Widgets.refresh(applicationContext) }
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
                CompositionLocalProvider(LocalUserPrefs provides userPrefs) {
                    var backStack by remember { mutableStateOf(listOf<AppScreen>(AppScreen.Garage)) }
                    val currentScreen = backStack.last()
                    // Un widget abre directamente su pantalla, con el garaje detrás
                    LaunchedEffect(widgetTarget) { widgetTarget?.let { backStack = listOf(AppScreen.Garage, it); widgetTarget = null } }

                    val navigateTo: (AppScreen) -> Unit = { screen -> backStack = backStack + screen }
                    val navigateBack: () -> Unit = { if (backStack.size > 1) backStack = backStack.dropLast(1) else finish() }

                    BackHandler(enabled = backStack.size > 1) { navigateBack() }

                    val glass = LocalLiquidGlass.current
                    val hazeState = remember { HazeState() }
                    val mainScreens = listOf(AppScreen.Garage, AppScreen.FuelPrices, AppScreen.StatisticsGlobal, AppScreen.Upcoming)
                    val showNav = mainScreens.any { it::class == currentScreen::class }
                    // El garaje y el holograma ocupan la pantalla entera y son oscuros con cualquier tema
                    val darkScene = currentScreen is AppScreen.Garage || currentScreen is AppScreen.Hologram
                    val darkTheme = LocalIsDarkTheme.current
                    val view = LocalView.current
                    LaunchedEffect(darkScene, darkTheme, userPrefs) {
                        WindowCompat.getInsetsController(window, view).apply {
                            isAppearanceLightStatusBars = !darkScene && !darkTheme
                            isAppearanceLightNavigationBars = !darkScene && !darkTheme
                        }
                    }
                    val navSpace = if (showNav && glass) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + GlassNavHeight + GlassNavMargin * 2 else 0.dp
                    CompositionLocalProvider(LocalBottomSpace provides navSpace) {
                    // Todo lo que hay detrás del menú (fondo incluido) es lo que el cristal desenfoca
                    Box(Modifier.fillMaxSize().then(if (glass) Modifier.haze(hazeState) else Modifier)) {
                    if (glass) {
                        val dark = LocalIsDarkTheme.current
                        val scheme = MaterialTheme.colorScheme
                        LiquidGlassBackground(
                            base = if (dark) Color(0xFF070A10) else Color(0xFFF3F5FA),
                            colors = listOf(scheme.primary, scheme.tertiary, scheme.secondary),
                            reduceMotion = userPrefs.reduceMotion, dark = dark
                        )
                    }
                    Scaffold(
                        containerColor = if (glass) Color.Transparent else MaterialTheme.colorScheme.background,
                        bottomBar = {
                            // Con cristal, la barra flota sobre el contenido (más abajo)
                            if (showNav && !glass) {
                                NavigationBar {
                                    NavigationBarItem(icon = { Icon(Icons.Default.DirectionsCar, "Garaje") }, label = { Text("Garaje", maxLines=1) }, selected = currentScreen is AppScreen.Garage, onClick = { navigateTo(AppScreen.Garage) })
                                    NavigationBarItem(icon = { Icon(Icons.Default.LocalGasStation, "Gas") }, label = { Text("Precios", maxLines=1) }, selected = currentScreen is AppScreen.FuelPrices, onClick = { navigateTo(AppScreen.FuelPrices) })
                                    NavigationBarItem(icon = { Icon(Icons.Default.BarChart, "Stats") }, label = { Text("Gráficas", maxLines=1) }, selected = currentScreen is AppScreen.StatisticsGlobal, onClick = { navigateTo(AppScreen.StatisticsGlobal) })
                                    NavigationBarItem(icon = { Icon(Icons.Default.EventNote, "Próximos") }, label = { Text("Próximos", maxLines=1) }, selected = currentScreen is AppScreen.Upcoming, onClick = { navigateTo(AppScreen.Upcoming) })
                                }
                            }
                        }
                    ) { innerPadding ->
                        val area = when {
                            currentScreen is AppScreen.Hologram -> Modifier
                            // Las pestañas llegan a los bordes y cada una respeta la barra de estado a su manera
                            showNav -> if (glass) Modifier else Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                            else -> Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()
                        }
                        Box(modifier = Modifier.fillMaxSize().then(area)) {
                            when (val screen = currentScreen) {
                                is AppScreen.Garage -> GarageScreen(
                                    viewModel = viewModel,
                                    onNavigateToAddVehicle = { navigateTo(AppScreen.AddEditVehicle()) },
                                    onNavigateToEditVehicle = { id -> navigateTo(AppScreen.AddEditVehicle(id)) },
                                    onNavigateToAddRepostaje = { id -> navigateTo(AppScreen.AddRepostaje(id)) },
                                    onVehicleClick = { navigateTo(AppScreen.Dashboard(it)) },
                                    onNavigateToSettings = { navigateTo(AppScreen.Settings) }
                                )
                                is AppScreen.FuelPrices -> FuelPricesScreen(onNavigateToSettings = { navigateTo(AppScreen.Settings) })

                                is AppScreen.StatisticsGlobal -> StatisticsPanelScreen(
                                    vehicleId = null, viewModel = viewModel, onNavigateBack = navigateBack,
                                    onNavigateToForecast = { navigateTo(AppScreen.Forecast) }, onNavigateToSettings = { navigateTo(AppScreen.Settings) }
                                )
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
                                is AppScreen.AddEditVehicle -> AddVehicleScreen(screen.vehicleId, viewModel, navigateBack)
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
                                    onUpdateDashboardOrder = { newOrder -> PrefsStore.put(this@MainActivity, PrefKeys.DASHBOARD_ORDER, newOrder) }
                                )
                                is AppScreen.AddRepostaje -> AddRepostajeScreen(screen.vehicleId, screen.expenseId, viewModel, navigateBack)
                                is AppScreen.AddIntervention -> InterventionScreen(
                                    vehicleId = screen.vehicleId, expenseId = screen.expenseId,
                                    initialKind = InterventionKind.byKey(screen.kindKey), prefillTitle = screen.prefillTitle,
                                    viewModel = viewModel, onNavigateBack = navigateBack,
                                    onPickRefuel = { backStack = backStack.dropLast(1) + AppScreen.AddRepostaje(screen.vehicleId) }
                                )
                                is AppScreen.DocumentPanel -> DocumentPanelScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.ServiceIntervals -> ServiceIntervalsScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.Hologram -> HologramScreen(screen.vehicleId, viewModel, navigateBack)
                            }
                        }
                    }
                    }
                    }
                    if (showNav && glass) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            GlassNavigationBar(
                                hazeState = hazeState, overDark = darkScene || darkTheme,
                                items = listOf(
                                    GlassNavItem("Garaje", Icons.Default.DirectionsCar, currentScreen is AppScreen.Garage) { navigateTo(AppScreen.Garage) },
                                    GlassNavItem("Precios", Icons.Default.LocalGasStation, currentScreen is AppScreen.FuelPrices) { navigateTo(AppScreen.FuelPrices) },
                                    GlassNavItem("Gráficas", Icons.Default.BarChart, currentScreen is AppScreen.StatisticsGlobal) { navigateTo(AppScreen.StatisticsGlobal) },
                                    GlassNavItem("Próximos", Icons.Default.EventNote, currentScreen is AppScreen.Upcoming) { navigateTo(AppScreen.Upcoming) }
                                )
                            )
                        }
                    }
                }
            }
            }
        }
    }
}