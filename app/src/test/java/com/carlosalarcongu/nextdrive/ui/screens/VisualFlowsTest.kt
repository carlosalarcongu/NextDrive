package com.carlosalarcongu.nextdrive.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** GPS saliente de las gasolineras y formularios visuales de gastos. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h820dp")
class VisualFlowsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel
    private val station = GasStationData("REPSOL CENTRO", "REPSOL", 43.46, -3.80, 1.589, 0.0, 0.0, 0.0, 2300f)

    @Before fun setUp() { dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao) }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NextDriveTheme(reduceMotion = true) { CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) { content() } }
    }

    private fun screenshot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory } ?: return
        compose.waitForIdle()
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun `tocar una gasolinera saca el GPS y Poner rumbo lanza la navegacion`() {
        var selected by mutableStateOf<GasStationData?>(null)
        var went: GasStationData? = null
        show {
            Box(Modifier.fillMaxSize()) {
                GasStationCard(station, "Gasolina 95", selected = selected == station) { selected = station }
                RoutePopup(selected, "Gasolina 95", onGo = { went = it }, onClose = { selected = null }, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
        compose.onNodeWithText("Poner rumbo").assertDoesNotExist()
        compose.onAllNodesWithText("REPSOL CENTRO")[0].performClick()
        compose.onNodeWithText("Poner rumbo").assertIsDisplayed()
        assertNull("la primera pulsación no abre el mapa", went)
        screenshot("gps")
        compose.onNodeWithText("Poner rumbo").performClick()
        assertEquals(station, went)
        compose.onNodeWithContentDescription("Cerrar").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Poner rumbo").assertDoesNotExist()
    }

    @Test fun `el rumbo abre Google Maps en modo navegacion y tiene alternativas`() {
        val intents = navigationIntents(station)
        assertEquals("google.navigation:q=43.46,-3.8&mode=d", intents[0].dataString)
        assertEquals("com.google.android.apps.maps", intents[0].`package`)
        assertTrue(intents[1].dataString!!.startsWith("geo:"))
        assertTrue(intents[2].dataString!!.startsWith("https://www.google.com/maps/dir/"))
        navigateToStation(compose.activity, station)
        val started: Intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(intents[0].dataString, started.dataString)
    }

    @Test fun `los botones de importe rapido calculan los litros con el precio`() {
        dao.insertVehicle(vehicle(1))
        show { AddRepostajeScreen(1, null, vm, onNavigateBack = {}) }
        compose.onNodeWithText("Precio por litro (€/L)").performScrollTo().performTextInput("1.6")
        compose.onNodeWithText("50 €").performScrollTo().performClick()
        compose.onNodeWithText("Cantidad (litros)").assertTextContains("31.25")
        compose.onNodeWithText("% del depósito", substring = true).assertExists()
        screenshot("repostaje")
        compose.onNodeWithText("Ayer").performScrollTo().performClick()
        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllExpensesSync().isNotEmpty() }
        val e = dao.getAllExpensesSync().single()
        assertEquals(50.0, e.totalCost, 1e-9); assertEquals(31.25, e.liters!!, 1e-9)
        assertTrue(System.currentTimeMillis() - e.dateMillis in 80_000_000L..100_000_000L)
    }

    @Test fun `un boton de importe no se acumula al pulsar otro`() {
        dao.insertVehicle(vehicle(1))
        show { AddRepostajeScreen(1, null, vm, onNavigateBack = {}) }
        compose.onNodeWithText("Precio por litro (€/L)").performScrollTo().performTextInput("2")
        compose.onNodeWithText("50 €").performScrollTo().performClick()
        compose.onNodeWithText("20 €").performClick()
        compose.onNodeWithText("Cantidad (litros)").assertTextContains("10.00")
        compose.onNodeWithText("Precio por litro (€/L)").assertTextContains("2")
    }

    @Test fun `mosaico de tipos de gasto`() {
        dao.insertVehicle(vehicle(1))
        show { InterventionScreen(1, null, null, null, vm, onNavigateBack = {}, onPickRefuel = {}) }
        compose.onNodeWithText("Repostaje").assertIsDisplayed()
        screenshot("gasto_tipos")
    }

    @Test fun `formulario de revision con piezas ilustradas`() {
        dao.insertVehicle(vehicle(1))
        show { InterventionScreen(1, null, InterventionKind.REVISION, null, vm, onNavigateBack = {}, onPickRefuel = {}) }
        compose.onNodeWithText("Importe (€)*").performTextInput("120")
        screenshot("gasto_revision")
        compose.onNodeWithText("¿Qué se ha hecho?").performScrollTo()
        screenshot("gasto_revision2")
    }

    @Test fun `editar un vehiculo conserva favorito, aparcamiento y ficha tecnica`() {
        val original = vehicle(7, model = "125 Duke", brand = "KTM").copy(year = 2017, isFavorite = true, parkingLat = 43.0, parkingLon = -3.0, specsJson = "{\"a\":1}")
        dao.insertVehicle(original)
        show { AddVehicleScreen(vehicleId = 7, viewModel = vm, onNavigateBack = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("KTM").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("ACTUALIZAR VEHÍCULO").performScrollTo().performClick()
        awaitUntil { dao.getAllVehiclesSync().single().type == "Moto" }
        val v = dao.getAllVehiclesSync().single()
        assertTrue(v.isFavorite); assertEquals(43.0, v.parkingLat!!, 1e-9); assertEquals(original.specsJson, v.specsJson)
    }

    private fun withPhoto(): String {
        val f = File(compose.activity.filesDir, "coche.png")
        f.outputStream().use { Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return android.net.Uri.fromFile(f).toString()
    }

    private fun editForm() {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(year = 2016, imageUri = withPhoto()))
        show { AddVehicleScreen(vehicleId = 1, viewModel = vm, onNavigateBack = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Quitar foto").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun save() = compose.onNodeWithText("ACTUALIZAR VEHÍCULO").performScrollTo().performClick()

    @Test fun `quitar la foto devuelve el holograma de fabrica`() {
        editForm()
        compose.onNodeWithText("Quitar foto").performClick()
        compose.onNodeWithText("Quitar foto").assertDoesNotExist()
        compose.onNodeWithContentDescription("Holograma de Volkswagen Golf (Compacto), diseño de fábrica", substring = true).assertExists()
        compose.onNodeWithText("Añadir foto").assertExists()
        screenshot("editar_vehiculo")
        save(); awaitUntil { dao.getAllVehiclesSync().single().imageUri == null }
    }

    @Test fun `al cambiar de modelo el holograma se actualiza y deja la foto del anterior`() {
        editForm()
        compose.onNodeWithText("Golf").performTextReplacement("Polo")
        compose.onNodeWithContentDescription("Holograma de Volkswagen Polo (Compacto)", substring = true).assertExists()
        save(); awaitUntil { dao.getAllVehiclesSync().single().model == "Polo" }
        assertNull(dao.getAllVehiclesSync().single().imageUri)
    }

    @Test fun `se puede conservar la foto aunque cambie el modelo`() {
        editForm()
        compose.onNodeWithText("Golf").performTextReplacement("Golf GTI")
        compose.onNodeWithText("Conservar mi foto").performScrollTo().performClick()
        save(); awaitUntil { dao.getAllVehiclesSync().single().model == "Golf GTI" }
        assertNotNull(dao.getAllVehiclesSync().single().imageUri)
    }

    @Test fun `la vista holografica permite quitar la foto`() {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(year = 2016, imageUri = withPhoto()))
        show { HologramScreen(1L, vm) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Quitar foto").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Quitar foto").performScrollTo().performClick()
        awaitUntil { dao.getAllVehiclesSync().single().imageUri == null }
        compose.waitUntil(5000) { compose.onAllNodesWithText("DISEÑO DE FÁBRICA").fetchSemanticsNodes().isNotEmpty() }
    }
}
