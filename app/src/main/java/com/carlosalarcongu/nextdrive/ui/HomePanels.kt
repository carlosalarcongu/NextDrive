package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.carlosalarcongu.nextdrive.AppScreen
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Paneles que se abren sobre la vista inteligente. */
internal enum class HomePanel { KM, PARK, ALL }

/** Kilómetros, aparcamiento y «todo lo demás», sin salir de la vista. */
@Composable
internal fun BoxScope.HomePanels(panel: HomePanel?, onPanel: (HomePanel?) -> Unit, vehicle: Vehicle?, viewModel: NextDriveViewModel, scope: CoroutineScope, onLocating: (Boolean) -> Unit, onGarage: (() -> Unit)?, go: (AppScreen) -> Unit) {
    val context = LocalContext.current; val prefs = LocalUserPrefs.current
    fun toast(m: String) = android.widget.Toast.makeText(context, I18n.tr(m), android.widget.Toast.LENGTH_SHORT).show()
    QuickPanel(panel == HomePanel.KM && vehicle != null, "Kilómetros", { onPanel(null) }) {
        val v = vehicle ?: return@QuickPanel
        KmForm(v) { km -> viewModel.updateVehicle(v.copy(currentKm = km)); triggerVibration(context, prefs); onPanel(null) }
    }
    QuickPanel(panel == HomePanel.PARK && vehicle != null, "Aparcar", { onPanel(null) }) {
        val v = vehicle ?: return@QuickPanel
        ParkingForm { minutes ->
            onPanel(null); onLocating(true)
            scope.launch {
                val loc = Parking.locate(context); onLocating(false)
                toast(if (loc == null) "No se pudo obtener la ubicación GPS" else Parking.park(context, v, loc.latitude, loc.longitude, minutes).let { (parked, m) -> viewModel.updateVehicle(parked); triggerVibration(context, prefs); m })
            }
        }
    }
    QuickPanel(panel == HomePanel.ALL, "Todo", { onPanel(null) }) {
        val c = LocalCategoryColors.current
        data class Entry(val label: String, val icon: ImageVector, val color: Color, val screen: AppScreen?)
        TileGrid(
            listOfNotNull(
                onGarage?.let { Entry("Garaje", Icons.Default.Garage, MaterialTheme.colorScheme.primary, null) }, Entry("Precios", Icons.Default.LocalGasStation, c.fuel, AppScreen.FuelPrices),
                Entry("Gráficas", Icons.Default.BarChart, c.maintenance, AppScreen.StatisticsGlobal), Entry("Próximos", Icons.Default.EventNote, c.paperwork, AppScreen.Upcoming),
                Entry("Registros", Icons.Default.History, c.other, AppScreen.Recent()), Entry("Calculadora", Icons.Default.Calculate, MaterialTheme.colorScheme.tertiary, AppScreen.Calculator(vehicle?.id)),
                Entry("Nuevo coche", Icons.Default.Add, c.breakdown, AppScreen.AddEditVehicle()), Entry("Ajustes", Icons.Default.Settings, c.other, AppScreen.Settings)
            ), 4
        ) { e, m -> QuickAction(e.label, e.icon, e.color, m) { onPanel(null); if (e.screen == null) onGarage?.invoke() else go(e.screen) } }
    }
}

/**
 * Lo que queda del menú en la vista inteligente: volver a ella y lo que se suele hacer desde cada sección.
 * No hay pestaña marcada porque no son secciones, sino acciones.
 */
@Composable
internal fun smartDock(nav: Navigator, viewModel: NextDriveViewModel): List<GlassNavItem> {
    val cars by viewModel.allVehicles.collectAsState(); val expenses by viewModel.allExpenses.collectAsState()
    val car = remember(cars, expenses) { SmartEngine.focus(cars, expenses, emptyList(), System.currentTimeMillis()) }
    val home = GlassNavItem("Inicio", Icons.Default.Home, false) { nav.go(AppScreen.Garage) }
    val refuel = car?.let { GlassNavItem(if (Charging.isElectric(it)) "Recargar" else "Repostar", if (Charging.isElectric(it)) Icons.Default.EvStation else Icons.Default.LocalGasStation, false) { nav.go(AppScreen.AddRepostaje(it.id)) } }
    val add = car?.let { GlassNavItem("Anotar", Icons.Default.Add, false) { nav.go(AppScreen.AddIntervention(it.id)) } }
    val calculate = GlassNavItem("Calcular", Icons.Default.Calculate, false) { nav.go(AppScreen.Calculator(car?.id)) }
    val recent = GlassNavItem("Registros", Icons.Default.History, false) { nav.go(AppScreen.Recent()) }
    return when (nav.tab) {
        AppScreen.FuelPrices -> listOfNotNull(home, refuel, calculate)
        AppScreen.StatisticsGlobal -> listOfNotNull(home, recent, GlassNavItem("Previsión", Icons.Default.Insights, false) { nav.go(AppScreen.Forecast) })
        else -> listOfNotNull(home, add, recent)
    }
}
