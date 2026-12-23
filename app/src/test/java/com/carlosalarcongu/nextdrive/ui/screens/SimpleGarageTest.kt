package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.*
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/** El garaje sencillo (fichas con botones grandes) y lo que el garaje 3D cuenta a un lector de pantalla. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp")
class SimpleGarageTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel
    private val simple = UserPrefs(useVibration = false, reduceMotion = true, garageSimple = true)
    private val scene = simple.copy(garageSimple = false)
    private val calls = mutableListOf<String>()

    @Before fun setUp() {
        Locale.setDefault(Locale("es", "ES")); dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao)
        PrefsStore.prefs(appContext).edit().clear().commit()
    }
    @After fun tearDown() { PrefsStore.prefs(appContext).edit().clear().commit() }

    private fun cars() {
        dao.insertVehicle(vehicle(1, model = "Prius+", brand = "Toyota", colorHex = "#00E5FF").copy(year = 2010, licensePlate = "1234abc", currentKm = 187_500, isFavorite = true))
        dao.insertVehicle(vehicle(2, model = "Model 3", brand = "Tesla", colorHex = "#FF5252").copy(year = 2021, fuelType = "Eléctrico", parkingLat = 43.4, parkingLon = -3.8))
    }

    private fun show(prefs: UserPrefs, theme: String = "LIGHT", lang: String = "es") = compose.setContent {
        NextDriveTheme(themeMode = theme, fontSizeStr = prefs.fontSize, highContrast = prefs.highContrast, reduceMotion = true, liquidGlass = false) {
            CompositionLocalProvider(LocalUserPrefs provides prefs, LocalAppLanguage provides lang) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    GarageScreen(vm, { calls += "añadir" }, { calls += "editar $it" }, { calls += "repostar $it" }, { calls += "abrir $it" }, { calls += "ajustes" })
                }
            }
        }
    }
    private fun waitTag(tag: String) = compose.waitUntil(8000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun screenshot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory } ?: return
        repeat(6) { Thread.sleep(120); compose.waitForIdle() }
        val view = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).first().window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888); view.draw(Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ------------------------------------------------------------------ Vista sencilla

    @Test fun `el garaje sencillo hace lo mismo que el 3D con botones a la vista`() {
        cars(); show(simple); waitTag("ficha-2")
        compose.onNodeWithTag("plaza-1").assertDoesNotExist()
        compose.onNodeWithText("2 vehículos").assertExists(); compose.onNodeWithText("187.500 km").assertExists(); compose.onNodeWithText("1234ABC").assertExists()
        compose.onNodeWithText("Aparcamiento guardado").assertExists()
        screenshot("sencillo_claro")

        compose.onNodeWithText("Toyota Prius+").performClick()
        compose.onNodeWithContentDescription("Repostar: Toyota Prius+").assertHeightIsAtLeast(56.dp).performClick()
        compose.onNodeWithContentDescription("Recargar: Tesla Model 3").performClick()
        compose.onNodeWithText("Añadir vehículo").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Ajustes").performClick()
        assertEquals(listOf("abrir 1", "repostar 1", "repostar 2", "añadir", "ajustes"), calls)

        compose.onNodeWithContentDescription("Kilómetros: Toyota Prius+").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("500"); compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllVehiclesSync().first { it.id == 1L }.currentKm == 188_000 }
    }

    @Test fun `el menu de cada ficha cambia el principal, edita y borra`() {
        cars(); show(simple); waitTag("ficha-2")
        fun menu(option: String) { compose.onNodeWithContentDescription("Más opciones: Tesla Model 3").assertHeightIsAtLeast(48.dp).performClick(); compose.onNodeWithText(option).performClick() }
        menu("Poner como principal"); awaitUntil { dao.getAllVehiclesSync().single { it.isFavorite }.id == 2L }
        menu("Editar"); assertEquals("editar 2", calls.last())
        menu("Borrar"); awaitUntil { dao.getAllVehiclesSync().first { it.id == 2L }.isDeleted }
        compose.waitUntil(8000) { compose.onAllNodesWithTag("ficha-2").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("1 vehículo").assertExists()
    }

    @Test fun `vacio invita a anadir`() {
        show(simple); compose.waitUntil(8000) { compose.onAllNodesWithText("Tu garaje está vacío").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Añadir vehículo").performClick(); assertEquals(listOf("añadir"), calls)
    }

    @Test fun `en ingles no queda nada en espanol`() {
        cars(); show(simple, lang = "en"); waitTag("ficha-2")
        listOf("Garage", "2 vehicles", "Main car", "Parking saved", "Add vehicle").forEach { compose.onNodeWithText(it).assertExists() }
    }

    @Test @Config(qualifiers = "w320dp-h640dp") fun `con pantalla pequena, letra enorme y alto contraste los textos salen enteros`() {
        dao.insertVehicle(vehicle(1, model = "Grand Cherokee", brand = "Jeep").copy(nickname = "El todoterreno grande de la familia Fernández", currentKm = 1_234_567, licensePlate = "1234BCD", isFavorite = true))
        show(simple.copy(fontSize = "ENORME", highContrast = true), theme = "DARK"); waitTag("ficha-1")
        screenshot("sencillo_enorme")
        val nodes = compose.onAllNodes(hasAnyAncestor(hasTestTag("ficha-1")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("textos: ${nodes.size}", nodes.size >= 6)
        nodes.forEach { n ->
            val out = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!(out)
            val l = out.single(); val text = l.layoutInput.text.text
            assertEquals("«$text» no se pinta entero", text.length, l.getLineEnd(l.lineCount - 1))
            // Un píxel de margen por los redondeos
            assertTrue("«$text» se sale", l.multiParagraph.height <= l.size.height + 1 && (0 until l.lineCount).all { l.getLineRight(it) <= l.size.width + 1 && !l.isLineEllipsized(it) })
        }
    }

    // ------------------------------------------------------------------ Garaje 3D con lector de pantalla

    private fun actions(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.CustomActions]

    @Test fun `cada coche del garaje 3D se lee una vez y ofrece sus acciones`() {
        cars(); show(scene); waitTag("plaza-2")
        val main = compose.onNodeWithTag("plaza-1").fetchSemanticsNode().config
        assertEquals(listOf("Plaza 1: Toyota Prius+"), main[SemanticsProperties.ContentDescription]); assertEquals("Principal, 187.500 km", main[SemanticsProperties.StateDescription])
        assertEquals(listOf("Repostar", "Actualizar kilómetros", "Quitar como principal", "Editar", "Borrar"), actions("plaza-1").map { it.label })
        assertEquals("Recargar", actions("plaza-2").first().label)
        // El dibujo y el rótulo repiten lo que ya dice la plaza
        compose.onAllNodes(hasContentDescription("Holograma de", substring = true) or hasText("TOYOTA PRIUS+")).fetchSemanticsNodes().let { n ->
            assertTrue(n.size >= 2); n.forEach { assertNotNull(it.config.getOrNull(SemanticsProperties.HideFromAccessibility)) }
        }
        compose.runOnIdle { actions("plaza-2").first().action(); actions("plaza-2")[3].action() }
        assertEquals(listOf("repostar 2", "editar 2"), calls)
        compose.runOnIdle { actions("plaza-2")[2].action() }; awaitUntil { dao.getAllVehiclesSync().single { it.isFavorite }.id == 2L }
    }

    @Test fun `la escena 3D ofrece ampliar y pasar a la vista sencilla sin gestos`() {
        cars(); show(scene); waitTag("plaza-2")
        val node = compose.onNodeWithContentDescription("Garaje en 3D. Vehículos: 2")
        fun run(label: String) { compose.runOnIdle { node.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == label }.action() }; compose.waitForIdle() }
        fun width() = compose.onNodeWithTag("plaza-1").fetchSemanticsNode().size.width
        val before = width()
        run("Ampliar"); assertTrue(width() > before * 1.3f)
        run("Ver todo el garaje"); assertEquals(before.toFloat(), width().toFloat(), 2f)
        run("Cambiar al garaje sencillo"); assertTrue(PrefsStore.load(appContext).garageSimple)
    }

    @Test fun `el garaje 3D con alto contraste y letra enorme`() {
        cars(); show(scene.copy(highContrast = true, fontSize = "ENORME"), theme = "DARK"); waitTag("plaza-2")
        screenshot("garaje3d_contraste")
        compose.onNodeWithContentDescription("Plaza siguiente").performClick()
        compose.onNode(hasAnyAncestor(hasTestTag("tarjeta-garaje")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertTextContains("Tesla Model 3")
    }

    // ------------------------------------------------------------------ Ajuste

    @Test fun `el garaje sencillo viene desactivado, viaja en la copia y se restablece`() {
        assertFalse(PrefsStore.load(appContext).garageSimple)
        PrefsStore.put(appContext, PrefKeys.GARAGE_SIMPLE, true)
        val saved = BackupSettings.read(appContext); PrefsStore.resetAppearance(appContext); assertFalse(PrefsStore.load(appContext).garageSimple)
        BackupSettings.write(appContext, saved); assertTrue(PrefsStore.load(appContext).garageSimple)
    }
}
