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
import org.junit.Assert.assertFalse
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
        compose.onNodeWithText("Fuente: 2025-03-20").assertExists()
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
        compose.onNodeWithText("Listado").assertExists()
        compose.onNodeWithContentDescription("Refrescar").assertExists()
        compose.onNodeWithContentDescription("Ajustes").assertExists()
        compose.onNodeWithText("ESTACIONES CERCANAS").assertDoesNotExist()
    }

    // ------------------------------------------------------------------ Garaje

    @Test @Config(qualifiers = "w400dp-h820dp")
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
        // El más reciente queda delante; avanzar por el pasillo pasa el panel al siguiente
        compose.onNodeWithText("TODOTERRENO · 2019 · GASOLINA").assertExists()
        compose.onNodeWithContentDescription("Plaza siguiente").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("COMPACTO · 2016 · GASOLINA").assertExists()
        compose.onNodeWithText("Añadir vehículo").performClick()
        assertTrue(add)
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `el pasillo crece con el numero de vehiculos y se puede recorrer`() {
        val cars = listOf("SEAT" to "León", "BMW" to "Serie 3", "Toyota" to "RAV4", "Peugeot" to "208", "Tesla" to "Model 3")
        cars.forEachIndexed { i, (b, m) -> dao.insertVehicle(vehicle(i + 1L, model = m, brand = b, colorHex = listOf("#00E5FF", "#FF5252", "#69F0AE", "#FFD740", "#E040FB")[i]).copy(year = 2020)) }
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("5 VEHÍCULOS · 5 PLAZAS OCUPADAS").fetchSemanticsNodes().isNotEmpty() }
        listOf("P-01", "P-02", "P-03", "P-04", "P-05", "P-06").forEach { compose.onNodeWithText(it).assertExists() }
        screenshot("garaje5")
        repeat(4) { compose.onNodeWithContentDescription("Plaza siguiente").performClick() }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.onNodeWithText("SEAT León").assertExists()
        compose.onNodeWithContentDescription("Plaza siguiente").assertIsNotEnabled()
        screenshot("garaje5_fondo")
    }

    @Test fun `las acciones rapidas de la plaza siguen funcionando`() {
        dao.insertVehicle(vehicle(1))
        var refuel: Long? = null
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = { refuel = it }, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Repostaje rápido").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Repostaje rápido").performClick()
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
        dao.insertVehicle(vehicle(1, model = "Dokker", brand = "Dacia").copy(year = 2015))
        show { HologramScreen(1L, vm) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("SILUETA ORIENTATIVA").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Haz una foto lateral de tu coche", substring = true).assertExists()
        compose.onNodeWithText("Hacer foto").assertExists()
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `un modelo con foto libre proyecta su diseno de fabrica y cita al autor`() {
        dao.insertVehicle(vehicle(1, model = "Prius+", brand = "Toyota").copy(year = 2010))
        show { HologramScreen(1L, vm) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("DISEÑO DE FÁBRICA").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("recortada y en grises", substring = true).assertExists()
        compose.onNodeWithContentDescription("diseño de fábrica", substring = true).assertExists()
        compose.onNodeWithText("SILUETA ORIENTATIVA").assertDoesNotExist()
        Thread.sleep(300)
        screenshot("holo_prius")
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `garaje con los disenos de fabrica`() {
        listOf(Triple("KTM", "125 Duke", 2017), Triple("Renault", "5", 2025), Triple("Volkswagen", "T-Roc", 2020), Triple("Mercedes-Benz", "Clase CLA", 2020), Triple("Toyota", "Prius+", 2010))
            .forEachIndexed { i, (b, m, y) -> dao.insertVehicle(vehicle(i + 1L, model = m, brand = b, colorHex = listOf("#FF7A00", "#FFD740", "#69F0AE", "#E040FB", "#00E5FF")[i]).copy(year = y)) }
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("diseño de fábrica", substring = true).fetchSemanticsNodes().size == 5 }
        Thread.sleep(500)
        screenshot("garaje_real")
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

    @Test fun `cada coche acaba la maniobra exactamente en su plaza y de mas lejos a mas cerca`() {
        for (count in 1..8) for (i in 0 until count) {
            val end = GarageIntro.pose(i, count, 1f)
            assertEquals(GarageCamera.slotX(i), end.x, 1e-3f); assertEquals(GarageCamera.slotZ(i, count), end.z, 1e-3f)
            assertEquals(GarageCamera.side(i) * -GarageCamera.PARK_ANGLE, end.angle, 1e-3f); assertEquals(1f, end.alpha, 0f)
            assertEquals(1f, GarageIntro.progress(i, count, GarageIntro.total(count).toFloat()), 1e-3f)
        }
        assertTrue(GarageIntro.progress(0, 5, 500f) > GarageIntro.progress(4, 5, 500f))
        assertTrue("la espera está acotada", GarageIntro.total(30) <= 4800)
    }

    private fun introGarage(prefs: UserPrefs) {
        listOf("Prius+" to "Toyota", "Golf" to "Volkswagen", "León" to "SEAT").forEachIndexed { i, (m, b) -> dao.insertVehicle(vehicle(i + 1L, model = m, brand = b).copy(year = 2016)) }
        GarageIntro.pending = true
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NextDriveTheme(reduceMotion = false) { CompositionLocalProvider(LocalUserPrefs provides prefs) {
                GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {})
            } }
        }
        repeat(60) { compose.mainClock.advanceTimeBy(16); Thread.sleep(15); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `al abrir la app los coches entran a aparcar`() {
        introGarage(UserPrefs(useVibration = false))
        compose.onNodeWithText("P-03").assertDoesNotExist()
        for (k in 1..5) { screenshot("intro$k"); compose.mainClock.advanceTimeBy(420) }
        assertFalse("no se repite al volver al garaje", GarageIntro.pending)
        compose.mainClock.advanceTimeBy(4000)
        listOf("P-01", "P-02", "P-03").forEach { compose.onNodeWithText(it).assertExists() }
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `un toque en el garaje salta la entrada`() {
        introGarage(UserPrefs(useVibration = false, parkingAnim = "LENTA"))
        compose.onNodeWithText("P-03").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, height * 0.7f)) }
        compose.mainClock.advanceTimeBy(100)
        listOf("P-01", "P-02", "P-03").forEach { compose.onNodeWithText(it).assertExists() }
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `la animacion de aparcar se puede quitar en ajustes`() {
        introGarage(UserPrefs(useVibration = false, parkingAnim = "NO"))
        listOf("P-01", "P-02", "P-03").forEach { compose.onNodeWithText(it).assertExists() }
    }
}
