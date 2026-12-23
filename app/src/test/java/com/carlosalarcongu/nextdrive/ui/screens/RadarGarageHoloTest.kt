package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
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

    @Test fun `la recarga electrica muestra puntos reales con precio y disponibilidad`() {
        val list = ChargingRadar.parseStations(javaClass.classLoader!!.getResource("reve/locations.json")!!.readText(), 40.4168, -3.7038)
        show { androidx.compose.foundation.layout.Column { ChargeHeader(list, false, 15) {}; GasStationCard(list[2].asStation(), "Eléctrico"); GasStationCard(list[0].asStation(), "Eléctrico") } }
        compose.onNodeWithText("Los 3 puntos de recarga más cercanos").assertExists()
        compose.onNodeWithText("1 de 2 libres", substring = true).assertExists()
        compose.onNodeWithText("El operador no publica el precio").assertExists()
        screenshot("recarga")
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
    fun `el garaje aparca cada coche en su plaza con la de añadir aparte`() {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(year = 2016, licensePlate = "1234ABC"))
        dao.insertVehicle(vehicle(2, model = "Clase G", brand = "Mercedes-Benz", colorHex = "#FFB300").copy(year = 2019))
        var add = false
        show { GarageScreen(vm, onNavigateToAddVehicle = { add = true }, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("VOLKSWAGEN GOLF").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("GARAJE").assertExists()
        compose.onNodeWithText("2 VEHÍCULOS · 2 PLAZAS OCUPADAS").assertExists()
        compose.onNodeWithTag("plaza-1").assertExists()
        compose.onNodeWithTag("plaza-2").assertExists()
        compose.onNodeWithText("P-01").assertDoesNotExist() // el número está pintado en el suelo
        compose.onNodeWithTag("plaza-nueva").assertExists()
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
        listOf("plaza-1", "plaza-2", "plaza-3", "plaza-4", "plaza-5").forEach { compose.onNodeWithTag(it).assertExists() }
        screenshot("garaje5")
        repeat(4) { compose.onNodeWithContentDescription("Plaza siguiente").performClick() }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.onNodeWithText("SEAT León").assertExists()
        compose.onNodeWithContentDescription("Plaza siguiente").assertIsNotEnabled()
        screenshot("garaje5_fondo")
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `con muchos coches se mira desde arriba y se ven todos`() {
        listOf("Prius+" to "Toyota", "T-Roc" to "Volkswagen", "RAV4" to "Toyota", "A5" to "Audi", "Yaris" to "Toyota", "XC40" to "Volvo", "Model 3" to "Tesla", "Golf" to "Volkswagen", "Civic" to "Honda", "Serie 3" to "BMW", "Q5" to "Audi")
            .forEachIndexed { i, (m, b) -> dao.insertVehicle(vehicle(i + 1L, model = m, brand = b, colorHex = listOf("#00E5FF", "#FF5252", "#69F0AE", "#FFD740", "#E040FB")[i % 5]).copy(year = 2010)) }
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithTag("plaza-11").fetchSemanticsNodes().isNotEmpty() }
        val root = compose.onRoot().fetchSemanticsNode().size
        (1..11).forEach { n ->
            val b = compose.onNodeWithTag("plaza-$n").fetchSemanticsNode().boundsInRoot
            assertTrue("plaza $n fuera: $b", b.top > 40 && b.bottom < root.height && b.center.x in 0f..root.width.toFloat())
        }
        repeat(16) { Thread.sleep(250); compose.waitForIdle() }
        screenshot("garaje11")
    }

    @Test fun `la camara sube con cada coche y ninguno tapa al de detras`() {
        val w = 400f; val h = 660f
        fun pr(count: Int, cam: Float = 0f) = Projector(w, h, cam, GarageView.of(w, h, count, cam))
        assertEquals(GarageCamera.EYE_HEIGHT, pr(1).eye, 1e-3f)
        (2..25).forEach { n -> assertTrue("$n", pr(n).eye > pr(n - 1).eye - 1e-3f) }
        for (n in 3..12) {
            val p = pr(n)
            for (i in 1 until n - 2) {
                val behind = GarageCamera.slotZ(i, n); val front = GarageCamera.slotZ(i + 2, n) // el siguiente del mismo brazo
                val hidden = (p.y(0f, behind) - p.y(1.5f, front)) / (p.scale(behind) * 1.5f)
                assertTrue("con $n, el $i se tapa $hidden", hidden < if (n < 5) 0.6f else 0.45f)
            }
            // Caben todos: el del fondo bajo el rótulo y la plaza de añadir con su botón
            assertTrue("$n arriba", p.y(1.6f, GarageCamera.backZ(n)) > h * 0.1f); assertTrue("$n abajo", AddBay.rect(p, n, 150f).bottom < h * 0.88f)
        }
        // Al acercarse a un coche, la cámara baja
        assertTrue(pr(9, 4f).eye < pr(9).eye * 0.6f)
    }

    @Test fun `con cualquier numero de vehiculos el garaje queda centrado y la plaza de añadir no cuenta`() {
        for (n in 1..12) {
            val at = (0 until n).map { GarageCamera.slotX(it, n) to GarageCamera.slotZ(it, n) }
            assertEquals("$n vehículos descentrados", 0f, at.sumOf { it.first.toDouble() }.toFloat(), 1e-3f)
            at.forEach { (x, z) -> assertTrue("$n sin pareja en $x,$z", at.any { it.first == -x && it.second == z }) }
            assertEquals("$n en la misma plaza", n, at.toSet().size)
            assertTrue("$n: la de añadir va delante de todos", at.all { it.second > GarageCamera.addZ(n) + AddBay.HALF_DEPTH })
        }
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `el arrastre es directo - hacia abajo se acerca y hacia arriba se ve desde mas atras`() {
        fiveCars()
        fun width() = compose.onNodeWithTag("plaza-1").fetchSemanticsNode().size.width
        val w0 = width()
        compose.onRoot().performTouchInput { swipe(Offset(centerX, height * .4f), Offset(centerX, height * .6f), 400) }
        val near = width()
        assertTrue("dedo hacia abajo: $near > $w0", near > w0 * 1.1f)
        compose.onRoot().performTouchInput { swipe(Offset(centerX, height * .6f), Offset(centerX, height * .4f), 400) }
        assertTrue("dedo hacia arriba: ${width()} < $near", width() < near * 0.95f)
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `la plaza de añadir es comoda de tocar y su boton no se sale`() {
        for (n in listOf(1, 2, 4)) dao.insertVehicle(vehicle(n.toLong(), model = listOf("Golf", "Polo", "", "T-Roc")[n - 1], brand = "Volkswagen").copy(year = 2018))
        var added = 0
        compose.setContent { NextDriveTheme(reduceMotion = true) { CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) {
            GarageScreen(vm, onNavigateToAddVehicle = { added++ }, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {})
        } } }
        compose.waitUntil(5000) { compose.onAllNodesWithTag("plaza-3").fetchSemanticsNodes().isNotEmpty() }
        val bay = compose.onNodeWithTag("plaza-nueva").fetchSemanticsNode().boundsInRoot; val root = compose.onRoot().fetchSemanticsNode().size
        assertEquals("centrada", root.width / 2f, bay.center.x, 2f); assertTrue("alto ${bay.height}", bay.height >= 48f * compose.density.density - 1f)
        compose.onNodeWithTag("plaza-nueva").performTouchInput { click(center) }
        assertEquals(1, added)
        repeat(12) { Thread.sleep(250); compose.waitForIdle() }
        screenshot("garaje3")
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `dos vehiculos y ninguno`() {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(year = 2018)); dao.insertVehicle(vehicle(2, model = "Clio", brand = "Renault").copy(year = 2018))
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithTag("plaza-2").fetchSemanticsNodes().isNotEmpty() }
        val root = compose.onRoot().fetchSemanticsNode().size.width; val a = compose.onNodeWithTag("plaza-1").fetchSemanticsNode().boundsInRoot; val b = compose.onNodeWithTag("plaza-2").fetchSemanticsNode().boundsInRoot
        assertEquals(root.toFloat(), a.center.x + b.center.x, 4f); assertEquals(a.bottom, b.bottom, 2f)
        repeat(12) { Thread.sleep(250); compose.waitForIdle() }
        screenshot("garaje2")
        dao.getAllVehiclesSync().forEach { dao.updateVehicle(it.copy(isDeleted = true)) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Tu garaje está vacío").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("plaza-nueva").assertExists()
        screenshot("garaje0")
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
        dao.insertVehicle(vehicle(1, model = "Niva", brand = "Lada").copy(year = 1985))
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
    fun `los botones llevan el holograma a la delantera, al lateral y a la trasera`() = sides("Audi", "A3", 2015, "vista")

    /** Aquí las dos fotos de más están hechas desde el otro costado que la principal. */
    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `las vistas tambien valen si se hicieron desde el otro costado`() = sides("BMW", "X5", 2020, "vista_otro")

    private fun sides(brand: String, model: String, year: Int, shot: String) {
        dao.insertVehicle(vehicle(1, model = model, brand = brand).copy(year = year))
        show { HologramScreen(1L, vm) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("DISEÑO DE FÁBRICA").fetchSemanticsNodes().isNotEmpty() }
        repeat(16) { Thread.sleep(250); compose.waitForIdle() } // las otras fotos se colocan en segundo plano
        for (side in listOf("Trasera", "Lateral", "Delantera")) {
            compose.onNodeWithText(side).assertHeightIsAtLeast(48.dp).performClick()
            repeat(6) { Thread.sleep(100); compose.waitForIdle() }
            screenshot("${shot}_$side")
        }
        compose.onNodeWithText("Trasera: ", substring = true).performScrollTo().assertHasClickAction()
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `garaje con los disenos de fabrica`() {
        listOf(Triple("KTM", "125 Duke", 2017), Triple("Renault", "5", 2025), Triple("Volkswagen", "T-Roc", 2020), Triple("Mercedes-Benz", "Clase CLA", 2020), Triple("Toyota", "Prius+", 2010))
            .forEachIndexed { i, (b, m, y) -> dao.insertVehicle(vehicle(i + 1L, model = m, brand = b, colorHex = listOf("#FF7A00", "#FFD740", "#69F0AE", "#E040FB", "#00E5FF")[i]).copy(year = y)) }
        show { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("diseño de fábrica", substring = true).fetchSemanticsNodes().size == 5 }
        repeat(12) { Thread.sleep(250); compose.waitForIdle() } // las maquetas, que dicen por dónde va cada plaza, llegan después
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
            assertEquals(GarageCamera.slotX(i, count), end.x, 1e-3f); assertEquals(GarageCamera.slotZ(i, count), end.z, 1e-3f)
            assertEquals(GarageCamera.side(i, count) * -GarageCamera.PARK_ANGLE, end.angle, 1e-3f); assertEquals(1f, end.alpha, 0f)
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
        compose.onNodeWithTag("plaza-3").assertDoesNotExist()
        for (k in 1..5) { screenshot("intro$k"); compose.mainClock.advanceTimeBy(420) }
        assertFalse("no se repite al volver al garaje", GarageIntro.pending)
        compose.mainClock.advanceTimeBy(4000)
        listOf("plaza-1", "plaza-2", "plaza-3").forEach { compose.onNodeWithTag(it).assertExists() }
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `un toque en el garaje salta la entrada`() {
        introGarage(UserPrefs(useVibration = false, parkingAnim = "LENTA"))
        compose.onNodeWithTag("plaza-3").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(centerX, height * 0.7f)) }
        compose.mainClock.advanceTimeBy(100)
        listOf("plaza-1", "plaza-2", "plaza-3").forEach { compose.onNodeWithTag(it).assertExists() }
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `la animacion de aparcar se puede quitar en ajustes`() {
        introGarage(UserPrefs(useVibration = false, parkingAnim = "NO"))
        listOf("plaza-1", "plaza-2", "plaza-3").forEach { compose.onNodeWithTag(it).assertExists() }
    }

    // ------------------------------------------------------------------ Selección y recorrido del garaje

    private fun fiveCars(onOpen: (Long) -> Unit = {}, prefs: UserPrefs = UserPrefs(useVibration = false)) {
        listOf("SEAT" to "León", "BMW" to "Serie 3", "Toyota" to "RAV4", "Peugeot" to "208", "Tesla" to "Model 3")
            .forEachIndexed { i, (b, m) -> dao.insertVehicle(vehicle(i + 1L, model = m, brand = b, colorHex = listOf("#00E5FF", "#FF5252", "#69F0AE", "#FFD740", "#E040FB")[i]).copy(year = 2020)) }
        compose.setContent { NextDriveTheme(reduceMotion = true) { CompositionLocalProvider(LocalUserPrefs provides prefs) {
            GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = onOpen, onNavigateToSettings = {})
        } } }
        compose.waitUntil(5000) { compose.onAllNodesWithTag("plaza-5").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `tocar un coche abre ese coche y no el de al lado`() {
        val opened = mutableListOf<Long>()
        fiveCars({ opened += it })
        // El orden del garaje es del más nuevo (id 5, al fondo) al más antiguo
        for (bay in 1..5) compose.onNodeWithTag("plaza-$bay").performTouchInput { click(center) }
        assertEquals(listOf(5L, 4L, 3L, 2L, 1L), opened)
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `seleccionar el coche del medio lo marca a el solo`() {
        fiveCars()
        compose.onNodeWithTag("plaza-1").performTouchInput { longClick(center) }
        compose.onNodeWithTag("plaza-1").assertIsSelected()
        (2..5).forEach { compose.onNodeWithTag("plaza-$it").assertIsNotSelected() }
        screenshot("garaje_sel")
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `el garaje se desliza, se amplia con dos dedos y se reduce`() {
        fiveCars()
        fun width() = compose.onNodeWithTag("plaza-1").fetchSemanticsNode().size.width
        fun x() = compose.onNodeWithTag("plaza-1").fetchSemanticsNode().positionInRoot.x
        val w0 = width(); val x0 = x()
        compose.onRoot().performTouchInput { swipe(Offset(centerX, height * .7f), Offset(centerX - 150f, height * .7f), 200) }
        assertTrue("deslizar a la izquierda mueve la escena", x() < x0 - 40)
        screenshot("garaje_desliza")
        // Tocar el rótulo vuelve a la vista inicial
        compose.onNodeWithText("GARAJE").performClick()
        assertEquals(x0, x(), 2f)
        compose.onRoot().performTouchInput { pinch(Offset(centerX - 40f, height * .38f), Offset(centerX - 160f, height * .38f), Offset(centerX + 40f, height * .38f), Offset(centerX + 160f, height * .38f), 300) }
        assertTrue("pellizcar amplía: ${width()} > $w0", width() > w0 * 1.8f)
        screenshot("garaje_zoom")
        listOf("Ampliar", "Reducir", "Ver todo el garaje").forEach { compose.onNodeWithContentDescription(it).assertDoesNotExist() }
        repeat(3) { compose.onRoot().performTouchInput { pinch(Offset(centerX - 160f, height * .38f), Offset(centerX - 40f, height * .38f), Offset(centerX + 160f, height * .38f), Offset(centerX + 40f, height * .38f), 300) } }
        assertTrue(width() < w0)
        screenshot("garaje_lejos")
    }

    @Test @Config(qualifiers = "w400dp-h820dp")
    fun `el garaje lleva el nombre de su dueño`() {
        fiveCars(prefs = UserPrefs(useVibration = false, ownerName = "Alfonso"))
        compose.onNodeWithText("GARAJE DE ALFONSO").assertExists()
    }

    @Test fun `entre coches solapados gana el centro mas cercano`() {
        val back = GarageHit.Target(0, 200f, 340f, 25f, 2.4f); val left = GarageHit.Target(1, 120f, 360f, 40f, 1.65f)
        assertEquals(0, GarageHit.pick(listOf(back, left), 190f, 325f)); assertEquals(1, GarageHit.pick(listOf(back, left), 125f, 335f))
        assertNull(GarageHit.pick(listOf(back, left), 390f, 700f))
    }
}
