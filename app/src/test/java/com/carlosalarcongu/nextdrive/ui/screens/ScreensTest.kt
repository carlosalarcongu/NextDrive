package com.carlosalarcongu.nextdrive.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.expense
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Pantallas principales renderizadas y usadas como lo haría una persona. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { db = inMemoryDb(); dao = db.nextDriveDao(); vm = NextDriveViewModel(dao) }
    // La base en memoria no se cierra aquí: la pantalla sigue viva hasta que termina la regla de
    // Compose y cerrarla antes provocaba fallos intermitentes. Se libera sola al acabar el test.
    @After fun tearDown() {}

    /** Tema de la app con animaciones reducidas para que los tests sean deterministas. */
    private fun show(prefs: UserPrefs = UserPrefs(useVibration = false), content: @Composable () -> Unit) {
        compose.setContent {
            NextDriveTheme(reduceMotion = true) {
                CompositionLocalProvider(LocalUserPrefs provides prefs) { content() }
            }
        }
    }

    private fun waitForText(text: String) =
        compose.waitUntil(5000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    // ------------------------------------------------------------------ Garaje

    @Test fun `garaje vacio invita a anadir un vehiculo`() {
        var addClicked = false
        show { GarageScreen(vm, onNavigateToAddVehicle = { addClicked = true }, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.onNodeWithText("Tu garaje está vacío").assertIsDisplayed()
        compose.onNodeWithText("Añadir vehículo").performClick()
        assertTrue(addClicked)
    }

    @Test @Config(qualifiers = "w400dp-h1600dp")
    fun `garaje muestra cada vehiculo holografiado con su carroceria`() {
        dao.insertVehicle(vehicle(1, model = "RAV4", brand = "Toyota").copy(licensePlate = "1234ABC", year = 2021))
        dao.insertVehicle(vehicle(2, model = "Ibiza", brand = "SEAT", colorHex = "#B71C1C"))
        var opened: Long? = null
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = { opened = it }, onNavigateToSettings = {}) }
        waitForText("TOYOTA RAV4")
        compose.onNodeWithText("2 VEHÍCULOS · 2 PLAZAS OCUPADAS").assertExists()
        compose.onNodeWithTag("plaza-1").assertExists()
        compose.onNodeWithTag("plaza-2").assertExists()
        compose.onNodeWithText("PLAZA LIBRE").assertExists()
        // El panel inferior muestra el coche que tienes delante; las flechas pasan al siguiente
        compose.onNodeWithText("COMPACTO · GASOLINA").assertExists()
        compose.onNodeWithContentDescription("Plaza siguiente").performClick()
        compose.onNodeWithText("SUV · 2021 · GASOLINA").assertExists()
        compose.onNodeWithText("1234ABC").assertExists()
        compose.onNodeWithContentDescription("Holograma de Toyota RAV4 (SUV), diseño de fábrica", substring = true).assertExists()
        compose.onNodeWithText("TOYOTA RAV4").performClick()
        assertEquals(1L, opened)
    }

    @Test fun `pulsacion larga selecciona y permite borrar a la papelera`() {
        dao.insertVehicle(vehicle(1, model = "Ibiza"))
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        waitForText("SEAT IBIZA")
        compose.onNodeWithText("SEAT IBIZA").performTouchInput { longClick() }
        compose.onNodeWithText("1 seleccionado").assertExists()
        compose.onNodeWithContentDescription("Borrar").performClick()
        awaitUntil { dao.getAllVehiclesSync().single().isDeleted }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Tu garaje está vacío").fetchSemanticsNodes().isNotEmpty() }
    }

    // ------------------------------------------------------------------ Holograma

    @Test fun `vista holografica muestra datos y cambia de color`() {
        dao.insertVehicle(vehicle(1, model = "RAV4", brand = "Toyota").copy(horsepower = 218))
        dao.insertExpense(expense(10, 1, cost = 120.0))
        var closed = false
        show { HologramScreen(1L, vm) { closed = true } }
        waitForText("TOYOTA RAV4")
        compose.onNodeWithText("CARROCERÍA").assertExists()
        compose.onNodeWithText("218 CV").assertExists()
        compose.onNodeWithText("REGISTROS").assertExists()
        compose.onNodeWithText("Color del coche").performScrollTo().performClick()
        compose.onNodeWithText("Este vehículo no tiene color guardado: edítalo para asignarle uno.").assertExists()
        compose.onNodeWithContentDescription("Cerrar holograma").performClick()
        assertTrue(closed)
    }

    // ------------------------------------------------------------------ Ajustes

    @Test fun `ajustes envia cada cambio con su clave`() {
        val changes = mutableListOf<Pair<String, Any>>()
        show { SettingsScreen(vm, onUpdatePref = { k, v -> changes += k to v }, onResetAppearance = {}, onNavigateToUserGuide = {}, onNavigateBack = {}) }
        compose.onNodeWithText("Alto contraste").performScrollTo().performClick()
        compose.onNodeWithText("Océano").performScrollTo().performClick()
        compose.onNodeWithText("Tamaño de letra").performScrollTo().performClick()
        compose.onNodeWithText("Enorme").performClick()
        compose.onNodeWithText("Deslizador del mapa").performScrollTo().performClick()
        assertEquals(
            listOf(PrefKeys.HIGH_CONTRAST to true, PrefKeys.PALETTE to "OCEANO", PrefKeys.FONT_SIZE to "ENORME", PrefKeys.SHOW_FUEL_CONTROLS to false),
            changes
        )
    }

    @Test fun `restablecer apariencia pide confirmacion`() {
        var reset = 0
        show { SettingsScreen(vm, onUpdatePref = { _, _ -> }, onResetAppearance = { reset++ }, onNavigateToUserGuide = {}, onNavigateBack = {}) }
        compose.onNodeWithText("Restablecer apariencia").performScrollTo().performClick()
        assertEquals("No debe restablecer sin confirmar", 0, reset)
        compose.onNodeWithText("Restablecer").performClick()
        assertEquals(1, reset)
    }

    @Test fun `ajustes muestra la version de la app`() {
        show { SettingsScreen(vm, onUpdatePref = { _, _ -> }, onResetAppearance = {}, onNavigateToUserGuide = {}, onNavigateBack = {}) }
        compose.onNodeWithText("NextDrive ${com.carlosalarcongu.nextdrive.BuildConfig.VERSION_NAME}").performScrollTo().assertExists()
    }

    // ------------------------------------------------------------------ Formulario de vehículo

    @Test fun `alta de vehiculo con sugerencias del catalogo`() {
        var back = false
        show { AddVehicleScreen(null, vm) { back = true } }
        compose.onNodeWithText("Marca").performTextInput("Toyota")
        compose.onNodeWithText("Modelo*").performTextInput("RAV")
        compose.onNodeWithText("RAV4").performClick()
        compose.onNodeWithText("GUARDAR VEHÍCULO").performScrollTo().performClick()
        assertTrue(back)
        awaitUntil { dao.getAllVehiclesSync().any { it.brand == "Toyota" && it.model == "RAV4" } }
    }
}
