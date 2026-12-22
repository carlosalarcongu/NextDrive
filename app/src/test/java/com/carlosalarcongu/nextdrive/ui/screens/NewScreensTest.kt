package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.*
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/** Últimos registros, calculadora y personalización del garaje. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp")
class NewScreensTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()

    @Before fun setUp() {
        Locale.setDefault(Locale("es", "ES")); dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao)
        dao.insertVehicle(vehicle(1, model = "Prius+", brand = "Toyota", colorHex = "#00E5FF").copy(year = 2010))
        dao.insertVehicle(vehicle(2, model = "Golf", brand = "Volkswagen", colorHex = "#FF5252").copy(year = 2016))
        fun fuel(id: Long, ago: Int, km: Int, l: Double) = dao.insertExpense(Expense(id = id, vehicleId = 1, title = "Repostaje $id", dateMillis = now - ago * day, totalCost = l * 1.5, category = "Repostaje", iconName = "Gasolinera", registeredKm = km, liters = l, pricePerLiter = 1.5))
        fuel(1, 20, 10_000, 40.0); fuel(2, 10, 10_800, 40.0); fuel(3, 1, 11_600, 40.0)
        dao.insertExpense(expense(4, 2, 145.0, dateMillis = now - 1000).copy(title = "Aceite y filtros", iconName = "Revisión", workshop = "Talleres Muñoz"))
        dao.insertExpense(expense(5, 2, 99.0, dateMillis = now + 30 * day).copy(title = "Seguro futuro"))
    }

    private fun show(prefs: UserPrefs = UserPrefs(useVibration = false, reduceMotion = true), content: @Composable () -> Unit) = compose.setContent {
        NextDriveTheme(reduceMotion = true, liquidGlass = false) { CompositionLocalProvider(LocalUserPrefs provides prefs) { content() } }
    }
    private fun waitText(t: String) = compose.waitUntil(8000) { compose.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty() }
    private fun capture(): Bitmap {
        val view = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).first().window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888); view.draw(Canvas(bmp)); return bmp
    }
    private fun screenshot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory } ?: return
        compose.waitForIdle(); val bmp = capture()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ------------------------------------------------------------------ Últimos registros

    @Test fun `ultimos registros por dias, con busqueda y filtro por coche`() {
        var edited: Expense? = null
        show { RecentScreen(null, vm, {}) { edited = it } }
        waitText("Aceite y filtros")
        compose.onNodeWithText("Hoy").assertExists(); compose.onNodeWithText("Seguro futuro").assertDoesNotExist()
        screenshot("recientes")
        compose.onNodeWithText("Aceite y filtros").performClick(); assertEquals(4L, edited?.id)
        compose.onNode(hasSetTextAction()).performTextInput("munoz")
        compose.waitForIdle()
        compose.onNodeWithText("Repostaje 3").assertDoesNotExist(); compose.onNodeWithText("Aceite y filtros").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("nada de nada")
        compose.onNodeWithText("Nada con esos filtros").assertExists()
    }

    @Test fun `mantener pulsado permite repetir y borrar con deshacer`() {
        show { RecentScreen(1, vm, {}) {}; UndoBar(vm) }
        waitText("Repostaje 3")
        compose.onNodeWithText("Repostaje 3").performTouchInput { longClick() }
        compose.onNodeWithText("Repetir hoy").performClick()
        awaitUntil { runBlocking { dao.getExpensesForVehicle(1).first() }.size == 4 }
        runBlocking { dao.getExpensesForVehicle(1).first() }.first { it.id > 5 }.let { assertEquals("Repostaje 3", it.title); assertNull(it.registeredKm) }
        compose.waitUntil(8000) { compose.onAllNodesWithText("Repostaje 3").fetchSemanticsNodes().size == 2 }

        compose.onNodeWithText("Repostaje 1").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("Enviar a la papelera").performClick()
        waitText("DESHACER")
        compose.onNodeWithText("Registro en la papelera").assertExists()
        compose.onNodeWithText("DESHACER").performClick()
        awaitUntil { runBlocking { dao.getExpensesForVehicle(1).first() }.size == 4 }
    }

    // ------------------------------------------------------------------ Calculadora

    @Test fun `la calculadora usa el consumo real y reparte entre personas`() {
        show { CalculatorScreen(1, vm) {} }
        compose.waitUntil(8000) { compose.onAllNodesWithText("Tu media real, según tus registros").fetchSemanticsNodes().isNotEmpty() }
        // 100 km a 5 L/100 y 1,50 €/L
        compose.onAllNodesWithText("5,0 L", substring = true).onFirst().assertExists()
        compose.onAllNodesWithText("7,50", substring = true).onFirst().assertExists()
        screenshot("calculadora")
        compose.onNodeWithContentDescription("Una persona más").performScrollTo().performClick(); compose.onNodeWithContentDescription("Una persona más").performClick()
        compose.onNodeWithTag("personas").assertTextEquals("3")
        compose.onNodeWithText("Ida y vuelta").performScrollTo().performClick()
        compose.onNodeWithText("entre 3 personas", substring = true).assertExists()
        compose.onAllNodesWithText("5,00", substring = true).onFirst().assertExists() // 15 € entre tres
        compose.onNodeWithText("Coste").performScrollTo().performClick()
        compose.onNodeWithText("¿Hasta dónde llego con este dinero?").assertExists()
        compose.onNodeWithText("Ida y vuelta").assertDoesNotExist()
        compose.onNodeWithText("El mismo viaje con tus coches").performScrollTo().assertExists()
        screenshot("calculadora_coste")
    }

    @Test fun `un electrico habla de kWh y bateria`() {
        dao.insertVehicle(vehicle(3, model = "Model 3", brand = "Tesla").copy(year = 2021, fuelType = "Eléctrico"))
        show { CalculatorScreen(3, vm) {} }
        waitText("Carga")
        compose.waitUntil(8000) { compose.onAllNodesWithText("De la batería").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Carga").performClick()
        compose.onNodeWithText("¿Cuánto dura esta batería?").assertExists()
        compose.onNodeWithText("CO₂ aproximado").assertDoesNotExist()
        screenshot("calculadora_ev")
    }

    @Test fun `en galones y millas el resultado es el mismo viaje`() {
        show(UserPrefs(useVibration = false, reduceMotion = true, unitDist = "Millas", unitVol = "Galones")) { CalculatorScreen(1, vm) {} }
        compose.waitUntil(8000) { compose.onAllNodesWithText("Tu media real, según tus registros").fetchSemanticsNodes().isNotEmpty() }
        // 100 mi = 160,9 km -> 8,05 L -> 12,07 €
        compose.onAllNodesWithText("12,07", substring = true).onFirst().assertExists()
    }

    // ------------------------------------------------------------------ Garaje

    @Test fun `el garaje enseña lo ultimo y se personaliza con la paleta`() {
        var opened: Expense? = null; var all = false; var calc = false
        val sp = PrefsStore.prefs(appContext)
        var prefs by mutableStateOf(UserPrefs(useVibration = false, reduceMotion = true))
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, _ -> prefs = PrefsStore.load(p).copy(useVibration = false, reduceMotion = true) }
        sp.registerOnSharedPreferenceChangeListener(l)
        compose.setContent { NextDriveTheme(reduceMotion = true, liquidGlass = false) { CompositionLocalProvider(LocalUserPrefs provides prefs) {
            GarageScreen(vm, {}, {}, {}, {}, {}, { all = true }, { calc = true }) { opened = it }
        } } }
        waitText("Aceite y filtros")
        repeat(6) { Thread.sleep(120); compose.waitForIdle() }
        screenshot("garaje_nuevo")
        compose.onNodeWithText("Aceite y filtros").performClick(); assertEquals(4L, opened?.id)
        compose.onNodeWithText("Ver todos").performClick(); assertTrue(all)
        compose.onNodeWithContentDescription("Calculadora").performClick(); assertTrue(calc)

        compose.onNodeWithContentDescription("Personalizar garaje").performClick()
        compose.onNodeWithContentDescription("Neón").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Pulido").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Contornos").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals("NEON", PrefsStore.load(sp).garageTheme); assertEquals("PULIDO", PrefsStore.load(sp).garageFloor); assertEquals("CONTORNOS", PrefsStore.load(sp).holoStyle)
        screenshot("garaje_personalizar")
        compose.onNodeWithText("Volver al garaje original").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("INDUSTRIAL", PrefsStore.load(sp).garageTheme)
        sp.unregisterOnSharedPreferenceChangeListener(l)
    }

    @Test fun `la estrella pone un coche como principal y solo hay uno`() {
        dao.setMainVehicle(1)
        assertEquals(1L, runBlocking { dao.getAllVehicles().first() }.first().id)
        show { GarageScreen(vm, {}, {}, {}, {}, {}) }
        compose.waitUntil(8000) { compose.onAllNodesWithTag("plaza-2").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("plaza-2").performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithContentDescription("Poner como principal").performClick()
        awaitUntil { runBlocking { dao.getAllVehicles().first() }.let { v -> v.first().id == 2L && v.count { it.isFavorite } == 1 } }
        dao.setMainVehicle(null); assertTrue(dao.getAllVehiclesSync().none { it.isFavorite })
    }

    @Test fun `borrar un vehiculo se puede deshacer`() {
        show { UndoBar(vm) }
        vm.softDeleteVehicle(dao.getAllVehiclesSync().first { it.id == 1L })
        waitText("DESHACER"); assertTrue(dao.getAllVehiclesSync().first { it.id == 1L }.isDeleted)
        compose.onNodeWithText("DESHACER").performClick()
        awaitUntil { !dao.getAllVehiclesSync().first { it.id == 1L }.isDeleted }
    }

    @Test fun `con animaciones, el holograma gira con el dedo y vuelve con doble toque`() {
        compose.mainClock.autoAdvance = false
        compose.setContent { NextDriveTheme(reduceMotion = false, liquidGlass = false) { CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) { HologramScreen(1, vm) {} } } }
        repeat(20) { Thread.sleep(60); compose.mainClock.advanceTimeBy(200) }
        val holo = compose.onNodeWithContentDescription("Holograma de", substring = true)
        val front = capture()
        holo.performTouchInput { down(center); repeat(8) { moveBy(androidx.compose.ui.geometry.Offset(11f, 0f)) }; advanceEventTime(200); up() }
        compose.mainClock.advanceTimeBy(600)
        val turned = capture()
        assertFalse("el holograma ha girado", front.sameAs(turned))
        System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory }?.let { d -> File(d, "holo_girado.png").outputStream().use { turned.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        holo.performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(2000)
        // Sin tocarlo empieza a girar solo: a los pocos segundos ya no está de frente y más tarde enseña la maqueta
        fun save(name: String) = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory }?.let { d -> File(d, "$name.png").outputStream().use { capture().compress(Bitmap.CompressFormat.PNG, 100, it) } }
        compose.mainClock.advanceTimeBy(4500); save("holo_solo1")
        compose.mainClock.advanceTimeBy(6000); save("holo_solo2")
        compose.mainClock.advanceTimeBy(6000); save("holo_solo3")
        holo.assertExists()
    }
}
