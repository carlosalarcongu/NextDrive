package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.appContext
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h820dp")
class VehicleFormTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao) }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NextDriveTheme(reduceMotion = true) {
            CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) { content() }
        }
    }

    private fun screenshot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") } ?: return
        runCatching {
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun text(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text
    private fun photo(name: String, color: Int): Uri {
        val f = File(appContext.cacheDir, name)
        f.outputStream().use { Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(f)
    }
    private fun pick(uri: Uri) { shadowOf(compose.activity).let { it.receiveResult(it.nextStartedActivityForResult.intent, android.app.Activity.RESULT_OK, android.content.Intent().setData(uri)) } }

    @Test fun `marca y modelo se eligen de la lista sin escribir nada`() {
        show { AddVehicleScreen(null, vm) {} }
        compose.onNodeWithTag("marca-flecha", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Abarth").assertExists(); compose.onNodeWithText("Toyota").performScrollTo().performClick()
        assertEquals("Toyota", text("marca"))
        // Al elegir la marca salen ya sus modelos
        compose.onNodeWithTag("modelo-lista").assertExists(); screenshot("modelos")
        compose.onNodeWithText("Yaris").performScrollTo().performClick()
        assertEquals("Yaris", text("modelo"))
        // Con un modelo puesto, al desplegar siguen saliendo todos y no solo el suyo
        compose.onNodeWithTag("modelo-flecha", useUnmergedTree = true).performClick()
        compose.onNodeWithText("RAV4").assertExists(); compose.onNodeWithText("Corolla").performScrollTo().performClick()
        assertEquals("Corolla", text("modelo"))
        // Cambiar de marca vacía el modelo, que ya no sería suyo
        compose.onNodeWithTag("marca-flecha", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Volvo").performScrollTo().performClick()
        assertEquals("", text("modelo")); compose.onNodeWithText("XC40").assertExists()
    }

    @Test fun `sin marca el modelo pide elegirla antes`() {
        show { AddVehicleScreen(null, vm) {} }
        compose.onNodeWithTag("modelo-flecha", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText("Elige antes la marca").assertExists()
    }

    @Test fun `un solo campo alterna el año de fabricacion y el de adquisicion y guarda los dos`() {
        show { AddVehicleScreen(null, vm) {} }
        compose.onNodeWithTag("marca").performScrollTo().performTextInput("Toyota"); compose.onNodeWithTag("modelo").performTextInput("Yaris")
        compose.onNodeWithText("Año de fabricación").performScrollTo()
        compose.onNodeWithTag("anio-flecha", useUnmergedTree = true).performClick(); compose.onNodeWithText("2016").performScrollTo().performClick()
        compose.onNodeWithText("Adquisición").performScrollTo().performClick()
        compose.onNodeWithText("Año de adquisición").assertExists(); compose.onNodeWithText("Fabricado en 2016").assertExists()
        compose.onNodeWithTag("anio").performTextInput("2010"); compose.onNodeWithText("La adquisición es anterior a la fabricación").assertExists()
        compose.onNodeWithTag("anio").performTextReplacement("2020"); compose.onNodeWithText("Fabricado en 2016").assertExists()
        screenshot("anios")
        compose.onNodeWithText("GUARDAR VEHÍCULO").performScrollTo().performClick()
        awaitUntil { dao.getAllVehiclesSync().singleOrNull()?.let { it.year == 2016 && it.purchaseYear == 2020 } == true }
    }

    @Test fun `escanear el permiso rellena el formulario`() {
        val read = RegistrationData("1234BBC", "Volkswagen", "Golf", "WVWZZZAUZFW123456", 2015, 2019, "Diésel", 110, 1598)
        show { AddVehicleScreen(null, vm, registrationScanner = { _, _ -> read }) {} }
        compose.onNodeWithText("Escanear permiso de circulación").assertExists()
        compose.onAllNodesWithText("Galería").onFirst().performClick(); pick(photo("permiso.png", -1))
        compose.waitUntil(5000) { compose.onAllNodesWithText("Datos rellenados", substring = true).fetchSemanticsNodes().isNotEmpty() }
        screenshot("permiso")
        assertEquals("Volkswagen", text("marca")); assertEquals("Golf", text("modelo")); assertEquals("2015", text("anio"))
        compose.onNodeWithText("GUARDAR VEHÍCULO").performScrollTo().performClick()
        awaitUntil { dao.getAllVehiclesSync().isNotEmpty() }
        val v = dao.getAllVehiclesSync().single()
        assertEquals(listOf("1234BBC", "WVWZZZAUZFW123456", 2015, 2019, "Diésel", 110, "1.6", true), listOf(v.licensePlate, v.vin, v.year, v.purchaseYear, v.fuelType, v.horsepower, v.engineName, v.isSecondHand))
    }

    @Test fun `un permiso ilegible lo dice y no toca nada`() {
        show { AddVehicleScreen(null, vm, registrationScanner = { _, _ -> RegistrationData() }) {} }
        compose.onAllNodesWithText("Galería").onFirst().performClick(); pick(photo("nada.png", -1))
        compose.waitUntil(5000) { compose.onAllNodesWithText("No se ha reconocido ningún dato", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("", text("marca"))
    }

    // ------------------------------------------------------------------ Cuatro fotos

    private val golf = CarDesigns.designFor("Volkswagen", "Golf", 2016)
    private fun ok(c: Corner) = CornerShot(true, Paint3(35f, 10f, -45f), 1.8f, c.lowSide * 0.12f, if (c.front) 0f else 0.03f, (0xFFFL shl c.ordinal * 13), null, 0.8f)

    @Test fun `pide las cuatro esquinas una a una y avisa de la que no encaja`() {
        var done: CornerPhotos? = null; var odd: Corner? = Corner.REAR_RIGHT
        show { CornerPhotosForm(CornerPhotos(), golf, 1, { done = it }, {}, { _, c, _, _ -> if (c == odd) ok(c).copy(paint = Paint3(90f, 0f, 0f)) else ok(c) }) }
        compose.onNodeWithTag("esquina-FRONT_LEFT").assertIsSelected(); compose.onNodeWithText("Faltan 4 fotos").assertIsNotEnabled(); screenshot("esquinas0")
        Corner.entries.forEachIndexed { i, c ->
            compose.onNodeWithText("Galería").performClick(); pick(photo("e$i.png", 0xFF224488.toInt()))
            runCatching { compose.waitUntil(5000) { compose.onNodeWithTag("esquina-${c.name}").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription) == "Hecha" } }
                .onFailure { throw AssertionError("$i " + compose.onRoot().printToString(8), it) }
            Corner.entries.getOrNull(i + 1)?.let { compose.onNodeWithTag("esquina-${it.name}").assertIsSelected() }
            if (i == 1) screenshot("esquinas1")
        }
        compose.onNodeWithText("Calcular el holograma").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Hay fotos que no encajan").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("«Trasera derecha» no encaja con", substring = true).performScrollTo().assertExists(); screenshot("esquinas2")
        assertNull("no se da por buena", done); compose.onNodeWithTag("esquina-REAR_RIGHT").assertIsSelected(); compose.onNodeWithText("Usarlas de todas formas").assertExists()
        odd = null
        compose.onNodeWithText("Calcular el holograma").performClick()
        compose.waitUntil(5000) { done != null }
        assertTrue(done!!.complete); done!!.photos.values.forEach { assertTrue(it, File(Uri.parse(it).path!!).length() > 0) }
    }

    @Test fun `cancelar borra las fotos a medias y respeta las que ya habia`() {
        val before = runBlocking { HoloCutout.keepVehiclePhoto(appContext, photo("a.png", -1), 1)!! }
        var closed = false
        show { CornerPhotosForm(CornerPhotos().with(Corner.FRONT_LEFT, before), golf, 1, {}, { closed = true }, { _, c, _, _ -> ok(c) }) }
        compose.onNodeWithTag("esquina-FRONT_RIGHT").assertIsSelected()
        val dir = File(appContext.filesDir, "vehicles"); val n0 = dir.list()!!.size
        compose.onNodeWithText("Galería").performClick(); pick(photo("b.png", -1))
        compose.waitUntil(5000) { compose.onAllNodesWithText("Faltan 2 fotos").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Cerrar").performClick()
        assertTrue(closed); awaitUntil { dir.list()!!.size == n0 }; assertTrue(File(Uri.parse(before).path!!).exists())
    }

    @Test fun `sin poder recortar se explica por que`() {
        val all = Corner.entries.fold(CornerPhotos()) { p, c -> p.with(c, photo("${c.name}.png", -1).toString()) }
        show { CornerPhotosForm(all, golf, 1, {}, {}, { _, _, _, _ -> CornerShot(false) }) }
        compose.onNodeWithText("Calcular el holograma").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Google Play Services", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }
}
