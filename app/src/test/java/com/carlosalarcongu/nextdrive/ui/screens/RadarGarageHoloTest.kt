package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
import java.io.File

/** Radar en pantalla, garaje con plazas, y holograma con el diseño real a partir de la foto. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RadarGarageHoloTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao) }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NextDriveTheme(reduceMotion = true) {
            CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) { content() }
        }
    }

    private fun station(name: String, p95: Double, km: Float) = GasStationData(name, name, 43.0, -3.8, p95, 0.0, 0.0, 0.0, km * 1000f)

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

    // ------------------------------------------------------------------ Radar

    @Test fun `el resumen del radar muestra la mas barata, la media y el ahorro`() {
        val list = listOf(station("BALLENOIL", 1.479, 1.1f), station("REPSOL", 1.589, 0.2f), station("CEPSA", 1.529, 4f))
        val visible = FuelRadar.visible(list, "Gasolina 95", 10f)
        show { RadarSummaryCard(FuelRadar.summary(visible, "Gasolina 95"), "Gasolina 95", "2025-03-20", 10) }
        compose.onNodeWithText("3 estaciones en 10 km").assertExists()
        compose.onNodeWithText("Más barata: BALLENOIL", substring = true).assertExists()
        compose.onNodeWithText("Media de la zona", substring = true).assertExists()
        compose.onNodeWithText("por depósito de 50 L frente a la media", substring = true).assertExists()
        compose.onNodeWithText("Precios oficiales del 2025-03-20").assertExists()
    }

    @Test fun `el radar explica que no hay precios oficiales de recarga electrica`() {
        show { RadarSummaryCard(FuelRadar.summary(emptyList(), "Eléctrico"), "Eléctrico", null, 20) }
        compose.onNodeWithText("no publica precios de recarga eléctrica", substring = true).assertExists()
    }

    @Test fun `sin estaciones en el radio sugiere ampliarlo`() {
        show { RadarSummaryCard(FuelRadar.summary(emptyList(), "Diésel"), "Diésel", null, 5) }
        compose.onNodeWithText("Ninguna estación vende Diésel en 5 km. Amplía el radio.").assertExists()
    }

    @Test fun `sin permiso de ubicacion el radar lo pide en vez de quedarse cargando`() {
        show { FuelPricesScreen(onNavigateToSettings = {}) }
        compose.onNodeWithText("Activa la ubicación").assertExists()
        compose.onNodeWithText("Permitir ubicación").assertExists()
        compose.onNodeWithText("ESTACIONES CERCANAS").assertExists()
    }

    // ------------------------------------------------------------------ Garaje

    @Test @Config(qualifiers = "w400dp-h1500dp")
    fun `el garaje aparca cada coche en su plaza con una plaza libre al final`() {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(year = 2016, licensePlate = "1234ABC"))
        dao.insertVehicle(vehicle(2, model = "Clase G", brand = "Mercedes-Benz", colorHex = "#FFB300").copy(year = 2019))
        var add = false
        show { GarageScreen(vm, onNavigateToAddVehicle = { add = true }, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("VOLKSWAGEN GOLF").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("GARAJE").assertExists()
        compose.onNodeWithText("2 VEHÍCULOS · 2 PLAZAS OCUPADAS").assertExists()
        compose.onNodeWithText("P-01").assertExists()
        compose.onNodeWithText("P-02").assertExists()
        compose.onNodeWithText("P-03").assertExists()
        compose.onNodeWithText("PLAZA LIBRE").assertExists()
        screenshot("garaje")
        compose.onNodeWithText("Añadir vehículo").performScrollTo().performClick()
        assertTrue(add)
    }

    @Test fun `las acciones rapidas de la plaza siguen funcionando`() {
        dao.insertVehicle(vehicle(1))
        var refuel: Long? = null
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = { refuel = it }, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Repostaje rápido").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Repostaje rápido").performScrollTo().performClick()
        assertEquals(1L, refuel)
        compose.onNodeWithContentDescription("Actualizar kilómetros").performClick()
        compose.onNodeWithText("Actualizar Odómetro").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("250")
        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllVehiclesSync().single().currentKm == 1250 }
    }

    // ------------------------------------------------------------------ Diseño real desde la foto

    /** Foto de prueba: un "coche" (rectángulo oscuro) sobre fondo claro. */
    private fun fakeCarPhoto(): File {
        val bmp = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply { drawColor(android.graphics.Color.WHITE); drawRect(60f, 70f, 340f, 160f, Paint().apply { color = android.graphics.Color.DKGRAY }) }
        return File(appContext.cacheDir, "coche.png").apply { outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test fun `sin foto la vista holografica avisa de que la silueta es orientativa`() {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(year = 2016))
        show { HologramScreen(1L, vm) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("SILUETA ORIENTATIVA").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Haz una foto lateral de tu coche", substring = true).assertExists()
        compose.onNodeWithText("Hacer foto").assertExists()
    }

    @Test fun `con foto se proyecta el diseño real del coche`() {
        val photo = fakeCarPhoto()
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(imageUri = Uri.fromFile(photo).toString()))
        show { HologramScreen(1L, vm) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("DISEÑO REAL · PROYECTADO DESDE SU FOTO").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nueva foto").assertExists()
    }

    @Test fun `elegir una foto en la vista holografica la guarda en el coche`() {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen"))
        val photo = fakeCarPhoto()
        show { HologramScreen(1L, vm) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Galería").fetchSemanticsNodes().isNotEmpty() }
        // El selector devuelve una foto de la galería (aquí, un fichero local)
        compose.onNodeWithText("Galería").performScrollTo().performClick()
        val shadow = shadowOf(compose.activity)
        shadow.receiveResult(shadow.nextStartedActivityForResult.intent, android.app.Activity.RESULT_OK, android.content.Intent().setData(Uri.fromFile(photo)))
        awaitUntil { dao.getAllVehiclesSync().single().imageUri != null }
        val saved = Uri.parse(dao.getAllVehiclesSync().single().imageUri)
        assertTrue("la foto se copia dentro de la app", saved.path!!.contains("/vehicles/vehiculo_1_"))
        assertTrue(File(saved.path!!).length() > 0)
    }

    @Test fun `recorte del coche, ajuste a sus bordes y sin recorte posible`() {
        // Caja de contenido de una máscara
        val mask = Array(10) { y -> IntArray(20) { x -> if (x in 4..15 && y in 3..7) 255 else 0 } }
        assertEquals(listOf(4, 3, 15, 7), HoloCutout.contentBounds(20, 10, 24) { x, y -> mask[y][x] })
        assertNull(HoloCutout.contentBounds(5, 5, 24) { _, _ -> 0 })

        // Bitmap transparente con un coche opaco: se recorta a su tamaño
        val bmp = Bitmap.createBitmap(100, 60, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawRect(10f, 20f, 90f, 50f, Paint().apply { color = android.graphics.Color.RED })
        val trimmed = HoloCutout.trimToContent(bmp)!!
        assertEquals(80, trimmed.width); assertEquals(30, trimmed.height)
        // Casi vacío: no es un coche, se usa la foto completa
        val speck = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { setPixel(5, 5, android.graphics.Color.RED) }
        assertNull(HoloCutout.trimToContent(speck))

        // Sin Google Play services (como aquí) el recorte no falla: devuelve null y se usa la foto
        val uri = Uri.fromFile(fakeCarPhoto()).toString()
        assertNull(runBlocking { HoloCutout.cutout(appContext, uri) })
        assertNotNull(HoloCutout.loadScaled(appContext, uri))
        assertNull(HoloCutout.cached(appContext, uri))
    }
}
