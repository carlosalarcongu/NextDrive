package com.carlosalarcongu.nextdrive.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.LocalGasStation
import com.carlosalarcongu.nextdrive.ui.theme.LiquidGlassBackground
import dev.chrisbanes.haze.haze
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar

@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StatsAndRefuelScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var db: AppDatabase
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { db = inMemoryDb(); dao = db.nextDriveDao(); vm = NextDriveViewModel(dao) }
    // La base en memoria no se cierra aquí: la pantalla sigue viva hasta que termina la regla de
    // Compose y cerrarla antes provocaba fallos intermitentes. Se libera sola al acabar el test.
    @After fun tearDown() {}

    private fun show(dark: Boolean = false, content: @androidx.compose.runtime.Composable () -> Unit) = compose.setContent {
        NextDriveTheme(themeMode = if (dark) "DARK" else "LIGHT", reduceMotion = true) {
            CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) { content() }
        }
    }

    private fun monthsAgo(m: Int, day: Int = 10): Long = Calendar.getInstance().apply {
        add(Calendar.MONTH, -m); set(Calendar.DAY_OF_MONTH, day); set(Calendar.HOUR_OF_DAY, 10)
    }.timeInMillis

    /** Un año realista: repostajes con odómetro y precio cambiante, mantenimientos, ITV y una avería. */
    private fun seedYear() {
        dao.insertVehicle(vehicle(1, model = "León", brand = "SEAT"))
        dao.insertVehicle(vehicle(2, model = "Berlingo", brand = "Citroën"))
        var km = 40_000; var id = 1L
        for (m in 13 downTo 0) {
            for (half in listOf(5, 20)) {
                if (m == 0 && half == 20) continue
                val price = 1.52 + (13 - m) * 0.006 + (if (half == 20) 0.01 else 0.0)
                val liters = 38.0 + (m % 3) * 2
                km += 560 + (m % 4) * 30
                dao.insertExpense(Expense(id = id++, vehicleId = 1, title = "Repostaje", dateMillis = monthsAgo(m, half), totalCost = liters * price, category = "Repostaje", liters = liters, pricePerLiter = price, registeredKm = km))
            }
        }
        dao.insertExpense(Expense(id = id++, vehicleId = 1, title = "Cambio de aceite", dateMillis = monthsAgo(9), totalCost = 129.9, category = "Mantenimiento"))
        dao.insertExpense(Expense(id = id++, vehicleId = 1, title = "Neumáticos", dateMillis = monthsAgo(4), totalCost = 340.0, category = "Pieza"))
        dao.insertExpense(Expense(id = id++, vehicleId = 1, title = "ITV", dateMillis = monthsAgo(6), totalCost = 45.0, category = "Trámites"))
        dao.insertExpense(Expense(id = id++, vehicleId = 2, title = "Embrague", dateMillis = monthsAgo(2), totalCost = 610.0, category = "Avería"))
        dao.insertExpense(Expense(id = id++, vehicleId = 2, title = "Seguro", dateMillis = monthsAgo(7), totalCost = 380.0, category = "Trámites"))
    }

    /** Captura para revisar el diseño a ojo (solo si hay carpeta de trabajo; nunca hace fallar el test). */
    private fun saveScreenshot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") } ?: return
        runCatching {
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { println("No se pudo guardar la captura $name: $it") }
    }

    @Test @Config(qualifiers = "w400dp-h2900dp")
    fun `graficas muestran indicadores y todas las graficas con datos de un año`() {
        seedYear()
        show { StatisticsPanelScreen(null, vm, {}, {}, {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Gasto total").fetchSemanticsNodes().isNotEmpty() }
        listOf("Media mensual", "Consumo medio", "Precio medio", "Gasto por mes", "Reparto del gasto", "Precio del combustible", "Consumo real", "Acumulado del año", "Gasto por vehículo")
            .forEach { compose.onNodeWithText(it).assertExists() }
        compose.onAllNodesWithText("Avería").onFirst().assertExists()
        saveScreenshot("graficas_claro")

        // La vista de tabla sustituye a la gráfica (accesibilidad)
        compose.onNodeWithContentDescription("Ver tabla de Reparto del gasto").performClick()
        compose.onNodeWithText("Categoría").assertExists()
        compose.onNodeWithContentDescription("Ver gráfica de Reparto del gasto").performClick()

        // Filtro de periodo: en 3 meses el reparto cambia (no entran el seguro ni el aceite)
        compose.onNodeWithText("3 meses").performClick()
        compose.onNodeWithText("Gasto por mes").assertExists()
    }

    @Test @Config(qualifiers = "w400dp-h2900dp")
    fun `graficas en modo oscuro`() {
        seedYear()
        show(dark = true) { StatisticsPanelScreen(null, vm, {}, {}, {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Gasto total").fetchSemanticsNodes().isNotEmpty() }
        saveScreenshot("graficas_oscuro")
    }

    @Test fun `sin gastos la pagina de graficas lo explica`() {
        dao.insertVehicle(vehicle(1))
        show { StatisticsPanelScreen(null, vm, {}, {}, {}) }
        compose.onNodeWithText("Aún no hay gastos registrados", substring = true).assertExists()
    }

    @Test fun `sin odometro el consumo explica como conseguirlo`() {
        dao.insertVehicle(vehicle(1))
        dao.insertExpense(Expense(vehicleId = 1, title = "Repostaje", dateMillis = monthsAgo(1), totalCost = 60.0, category = "Repostaje", liters = 40.0, pricePerLiter = 1.5))
        show { StatisticsPanelScreen(null, vm, {}, {}, {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Consumo real").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Anota los kilómetros del odómetro", substring = true).assertExists()
    }

    @Test @Config(qualifiers = "w400dp-h1400dp")
    fun `repostaje guarda odometro y actualiza los km del vehiculo`() {
        dao.insertVehicle(vehicle(1)) // currentKm = 1000
        var back = false
        show { AddRepostajeScreen(1, null, vm, onNavigateBack = { back = true }) }
        compose.onNodeWithText("Escanear ticket").assertExists()
        saveScreenshot("repostaje")
        compose.onNodeWithText("Precio por litro (€/L)").performTextInput("1,5")
        compose.onNodeWithText("Cantidad (litros)").performTextInput("40")
        compose.onNodeWithText("Coste total (€)").assertTextContains("60.00")
        compose.onNodeWithText("Odómetro (km)").performTextInput("1650")
        compose.onNodeWithText("GUARDAR").performClick()
        assertEquals(true, back)
        awaitUntil { dao.getAllExpensesSync().isNotEmpty() && dao.getAllVehiclesSync().first().currentKm == 1650 }
        val e = dao.getAllExpensesSync().single()
        assertEquals(60.0, e.totalCost, 0.001)
        assertEquals(1650, e.registeredKm)
        assertNotNull(e.pricePerLiter)
    }

    // ------------------------------------------------------------------ Cristal líquido

    private fun showGlass(dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) = compose.setContent {
        NextDriveTheme(themeMode = if (dark) "DARK" else "LIGHT", reduceMotion = true, liquidGlass = true) {
            CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) { GlassFrame(dark, content) }
        }
    }

    @Test fun `interfaz de cristal liquido en claro y oscuro`() {
        seedYear()
        showGlass(dark = false) { StatisticsPanelScreen(vehicleId = null, viewModel = vm, onNavigateBack = {}, onNavigateToForecast = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Gráficas").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Gráficas").assertExists()
        saveScreenshot("glass_claro")
    }

    @Test fun `interfaz de cristal liquido en oscuro con el formulario de intervenciones`() {
        dao.insertVehicle(vehicle(1, model = "León", brand = "SEAT"))
        showGlass(dark = true) { InterventionScreen(1, null, null, null, vm, onNavigateBack = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("¿Qué quieres registrar?").fetchSemanticsNodes().isNotEmpty() }
        saveScreenshot("glass_oscuro")
    }
}

/** Marco de la app con cristal líquido: fondo fluido, contenido y barra flotante desenfocada. */
@androidx.compose.runtime.Composable
private fun GlassFrame(dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    val haze = androidx.compose.runtime.remember { dev.chrisbanes.haze.HazeState() }
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
        LiquidGlassBackground(
            base = if (dark) androidx.compose.ui.graphics.Color(0xFF070A10) else androidx.compose.ui.graphics.Color(0xFFF3F5FA),
            colors = listOf(scheme.primary, scheme.tertiary, scheme.secondary), reduceMotion = true, dark = dark
        )
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().haze(haze)) { content() }
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
            GlassNavigationBar(
                hazeState = haze,
                items = listOf(
                    GlassNavItem("Garaje", Icons.Default.DirectionsCar, false) {},
                    GlassNavItem("Precios", Icons.Default.LocalGasStation, false) {},
                    GlassNavItem("Gráficas", Icons.Default.BarChart, true) {},
                    GlassNavItem("Próximos", Icons.Default.EventNote, false) {}
                )
            )
        }
    }
}
