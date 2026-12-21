package com.carlosalarcongu.nextdrive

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme

sealed class AppScreen {
    object Garage : AppScreen()
    object FuelPrices : AppScreen()
    object StatisticsGlobal : AppScreen()
    object Upcoming : AppScreen()
    object Settings : AppScreen()
    object UserGuide : AppScreen()
    object Forecast : AppScreen()

    data class AddEditVehicle(val vehicleId: Long? = null) : AppScreen()
    data class Dashboard(val vehicleId: Long) : AppScreen()
    data class AddRepostaje(val vehicleId: Long, val expenseId: Long? = null) : AppScreen()
    data class AddMantenimiento(val vehicleId: Long, val expenseId: Long? = null, val prefillTitle: String? = null) : AppScreen()
    data class AddAveria(val vehicleId: Long, val expenseId: Long? = null) : AppScreen()
    data class AddTramite(val vehicleId: Long, val expenseId: Long? = null) : AppScreen()
    data class DocumentPanel(val vehicleId: Long) : AppScreen()
    data class ServiceIntervals(val vehicleId: Long) : AppScreen()
    data class Hologram(val vehicleId: Long) : AppScreen()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = AppDatabase.getDatabase(this)
        val viewModel: NextDriveViewModel by viewModels { NextDriveViewModelFactory(database.nextDriveDao()) }
        val sharedPrefs = PrefsStore.prefs(this)
        ensureNotificationChannels(this)

        setContent {
            // Todas las preferencias se leen de PrefsStore y se refrescan solas al cambiar
            var userPrefs by remember { mutableStateOf(PrefsStore.load(sharedPrefs)) }
            DisposableEffect(Unit) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, _ -> userPrefs = PrefsStore.load(sp) }
                sharedPrefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { sharedPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }

            NextDriveTheme(
                themeMode = userPrefs.themeMode,
                palette = userPrefs.palette,
                fontSizeStr = userPrefs.fontSize,
                cardStyle = userPrefs.cardStyle,
                highContrast = userPrefs.highContrast,
                boldText = userPrefs.boldText,
                reduceMotion = userPrefs.reduceMotion
            ) {
                CompositionLocalProvider(LocalUserPrefs provides userPrefs) {
                    var backStack by remember { mutableStateOf(listOf<AppScreen>(AppScreen.Garage)) }
                    val currentScreen = backStack.last()

                    val navigateTo: (AppScreen) -> Unit = { screen -> backStack = backStack + screen }
                    val navigateBack: () -> Unit = { if (backStack.size > 1) backStack = backStack.dropLast(1) else finish() }

                    BackHandler(enabled = backStack.size > 1) { navigateBack() }

                    Scaffold(
                        bottomBar = {
                            val mainScreens = listOf(AppScreen.Garage, AppScreen.FuelPrices, AppScreen.StatisticsGlobal, AppScreen.Upcoming)
                            if (mainScreens.any { it::class == currentScreen::class }) {
                                NavigationBar {
                                    NavigationBarItem(icon = { Icon(Icons.Default.DirectionsCar, "Garaje") }, label = { Text("Garaje", maxLines=1) }, selected = currentScreen is AppScreen.Garage, onClick = { navigateTo(AppScreen.Garage) })
                                    NavigationBarItem(icon = { Icon(Icons.Default.LocalGasStation, "Gas") }, label = { Text("Precios", maxLines=1) }, selected = currentScreen is AppScreen.FuelPrices, onClick = { navigateTo(AppScreen.FuelPrices) })
                                    NavigationBarItem(icon = { Icon(Icons.Default.BarChart, "Stats") }, label = { Text("Gráficas", maxLines=1) }, selected = currentScreen is AppScreen.StatisticsGlobal, onClick = { navigateTo(AppScreen.StatisticsGlobal) })
                                    NavigationBarItem(icon = { Icon(Icons.Default.EventNote, "Próximos") }, label = { Text("Próximos", maxLines=1) }, selected = currentScreen is AppScreen.Upcoming, onClick = { navigateTo(AppScreen.Upcoming) })
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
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
                                    onAttend = { vId, title -> navigateTo(AppScreen.AddMantenimiento(vId, null, title)) },
                                    onEdit = { vId, eId, cat ->
                                        when(cat) { "Repostaje" -> navigateTo(AppScreen.AddRepostaje(vId, eId)); "Trámites" -> navigateTo(AppScreen.AddTramite(vId, eId)); "Avería" -> navigateTo(AppScreen.AddAveria(vId, eId)); else -> navigateTo(AppScreen.AddMantenimiento(vId, eId)) }
                                    },
                                    onNavigateToSettings = { navigateTo(AppScreen.Settings) }
                                )
                                is AppScreen.Settings -> SettingsScreen(
                                    viewModel = viewModel,
                                    onUpdatePref = { key, value -> PrefsStore.put(this@MainActivity, key, value) },
                                    onResetAppearance = { PrefsStore.resetAppearance(this@MainActivity) },
                                    onNavigateToUserGuide = { navigateTo(AppScreen.UserGuide) },
                                    onNavigateBack = navigateBack
                                )
                                is AppScreen.UserGuide -> UserGuideScreen(navigateBack)
                                is AppScreen.AddEditVehicle -> AddVehicleScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.Dashboard -> VehicleDashboardScreen(
                                    vehicleId = screen.vehicleId, viewModel = viewModel, onNavigateBack = navigateBack,
                                    onNavigateToEdit = { vId -> navigateTo(AppScreen.AddEditVehicle(vId)) },
                                    onNavigateToDocuments = { vId -> navigateTo(AppScreen.DocumentPanel(vId)) },
                                    onNavigateToAdd = { vId, cat ->
                                        when(cat) { "Repostaje" -> navigateTo(AppScreen.AddRepostaje(vId)); "Avería" -> navigateTo(AppScreen.AddAveria(vId)); "Trámites" -> navigateTo(AppScreen.AddTramite(vId)); else -> navigateTo(AppScreen.AddMantenimiento(vId)) }
                                    },
                                    onNavigateToEditExpense = { vId, cat, eId ->
                                        when(cat) { "Repostaje" -> navigateTo(AppScreen.AddRepostaje(vId, eId)); "Avería" -> navigateTo(AppScreen.AddAveria(vId, eId)); "Trámites" -> navigateTo(AppScreen.AddTramite(vId, eId)); else -> navigateTo(AppScreen.AddMantenimiento(vId, eId)) }
                                    },
                                    onNavigateToSettingsIntervals = { vId -> navigateTo(AppScreen.ServiceIntervals(vId)) },
                                    onNavigateToHologram = { vId -> navigateTo(AppScreen.Hologram(vId)) },
                                    onUpdateDashboardOrder = { newOrder -> PrefsStore.put(this@MainActivity, PrefKeys.DASHBOARD_ORDER, newOrder) }
                                )
                                is AppScreen.AddRepostaje -> AddRepostajeScreen(screen.vehicleId, screen.expenseId, viewModel, navigateBack)
                                is AppScreen.AddMantenimiento -> AddMantenimientoScreen(screen.vehicleId, screen.expenseId, "Mantenimiento", screen.prefillTitle, viewModel, navigateBack)
                                is AppScreen.AddAveria -> AddMantenimientoScreen(screen.vehicleId, screen.expenseId, "Avería", null, viewModel, navigateBack)
                                is AppScreen.AddTramite -> AddTramiteScreen(screen.vehicleId, screen.expenseId, viewModel, navigateBack)
                                is AppScreen.DocumentPanel -> DocumentPanelScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.ServiceIntervals -> ServiceIntervalsScreen(screen.vehicleId, viewModel, navigateBack)
                                is AppScreen.Hologram -> HologramScreen(screen.vehicleId, viewModel, navigateBack)
                            }
                        }
                    }
                }
            }
        }
    }
}