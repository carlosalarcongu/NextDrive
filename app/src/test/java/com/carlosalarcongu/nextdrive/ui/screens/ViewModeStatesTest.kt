package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.carlosalarcongu.nextdrive.AppScreen
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.testutil.*
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Situaciones menos habituales de las vista inteligente y del tema Racing: animación, sin coches, eléctrico y árabe. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "es-rES-w400dp-h860dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ViewModeStatesTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var db: AppDatabase
    private lateinit var vm: NextDriveViewModel
    private val day = 86_400_000L
    private val opened = mutableListOf<AppScreen>()

    @Before fun setUp() { I18n.ensureLoaded(appContext); db = inMemoryDb(); vm = NextDriveViewModel(db.nextDriveDao()) }
    @After fun tearDown() { I18n.setLanguage("es"); db.close() }

    private fun show(racing: Boolean, still: Boolean = true, rtl: Boolean = false, scale: String = "MEDIANO", content: @Composable () -> Unit) = compose.setContent {
        NextDriveTheme(themeMode = "DARK", reduceMotion = still, liquidGlass = true, racing = racing, fontSizeStr = scale) {
            CompositionLocalProvider(LocalAppLanguage provides I18n.current, LocalUserPrefs provides UserPrefs(useVibration = false, reduceMotion = still, smartView = true, palette = if (racing) "RACING" else "OCEANO"), androidx.compose.material3.LocalContentColor provides androidx.compose.ui.graphics.Color.White, LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Box { if (racing) RacingBackground() else LiquidGlassBackground(androidx.compose.ui.graphics.Color(0xFF070A10), listOf(androidx.compose.ui.graphics.Color.Blue, androidx.compose.ui.graphics.Color.Magenta, androidx.compose.ui.graphics.Color.Cyan), still, true); content() }
            }
        }
    }
    private fun shot(name: String): Bitmap {
        val v = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).first().window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory }?.let { d -> File(d, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }
    private fun has(t: String) = compose.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()

    @Test fun `la salida enciende las cinco luces, se apagan y la pista arranca`() {
        db.nextDriveDao().insertVehicle(vehicle(1, "Golf", "Volkswagen", colorHex = "#FFD400").copy(year = 2016))
        compose.mainClock.autoAdvance = false
        show(racing = true, still = false) { SmartScreen(vm) { opened += it } }
        val end = System.currentTimeMillis() + 8000
        while (!has("Volkswagen Golf".uppercase()) && System.currentTimeMillis() < end) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeByFrame() }
        repeat(10) { Thread.sleep(80); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeByFrame() }
        compose.mainClock.advanceTimeBy(1700); val red = shot("racing_luces")
        var waited = 0; while (!has("¡GAS, GAS, GAS!") && waited < 3000) { compose.mainClock.advanceTimeBy(50); waited += 50 }
        assertTrue("sale", has("¡GAS, GAS, GAS!")); compose.mainClock.advanceTimeBy(900); val go = shot("racing_salida")
        assertFalse(red.sameAs(go))
        compose.mainClock.advanceTimeBy(6000); assertFalse("acaba sola", has("¡GAS, GAS, GAS!"))
    }

    @Test fun `sin coches invitan a anadir uno`() {
        show(racing = true) { SmartScreen(vm) { opened += it } }
        compose.waitUntil(8000) { has("Añadir vehículo") }; compose.onNodeWithText("Añadir vehículo").performClick()
        assertTrue(opened.single() is AppScreen.AddEditVehicle); shot("racing_vacio")
    }

    @Test fun `la vista inteligente sin coches tambien`() {
        show(racing = false) { SmartScreen(vm) { opened += it } }
        compose.waitUntil(8000) { has("Añadir vehículo") }; compose.onNodeWithText("Añadir vehículo").performClick()
        assertTrue(opened.single() is AppScreen.AddEditVehicle); shot("inteligente_vacio")
    }

    @Test fun `electrico aparcado, en arabe, de derecha a izquierda y con letra grande`() {
        I18n.setLanguage("ar")
        db.nextDriveDao().insertVehicle(vehicle(1, "Model 3", "Tesla").copy(fuelType = "Eléctrico", parkingLat = 40.0, parkingLon = -3.0, parkingTimeMillis = System.currentTimeMillis() + 30 * 60_000L))
        show(racing = false, rtl = true, scale = "MUY_GRANDE") { SmartScreen(vm) { opened += it } }
        val park = I18n.tr("Ir al coche"); compose.waitUntil(8000) { has(park) }
        compose.onNodeWithText(I18n.tr("Recargar")).assertExists(); compose.onNodeWithText("Ir al coche").assertDoesNotExist(); Thread.sleep(300); compose.waitForIdle(); shot("inteligente_ar")
        compose.onNodeWithText(I18n.tr("Ya lo he cogido")).performScrollTo().performClick()
        compose.waitUntil(8000) { !has(park) }
    }

    @Test fun `racing en arabe con electrico`() {
        I18n.setLanguage("ar")
        db.nextDriveDao().insertVehicle(vehicle(1, "Model 3", "Tesla").copy(fuelType = "Eléctrico"))
        show(racing = true, rtl = true, scale = "MUY_GRANDE") { SmartScreen(vm) { opened += it } }
        compose.waitUntil(8000) { has("TESLA MODEL 3") }; Thread.sleep(300); compose.waitForIdle(); shot("racing_ar")
    }

    @Test fun `lo de todas las semanas se apunta de un toque y se puede deshacer`() {
        val dao = db.nextDriveDao(); val now = System.currentTimeMillis(); dao.insertVehicle(vehicle(1))
        for (i in 1..3) dao.insertExpense(expense(i.toLong(), 1, 3.0, "Otros", now - 7 * i * day).copy(title = "Zona azul", iconName = "Parking"))
        show(racing = false) { Box { SmartScreen(vm) { opened += it }; UndoBar(vm) } }
        compose.waitUntil(8000) { has("Repetir: Zona azul") }; compose.onNodeWithText("Repetir: Zona azul").performScrollTo().performClick()
        compose.waitUntil(8000) { !has("Repetir: Zona azul") }
        assertEquals(4, runBlocking { dao.getExpensesForVehicle(1).first() }.size)
        compose.waitUntil(8000) { has("DESHACER") }; compose.onNodeWithText("DESHACER").performClick()
        compose.waitUntil(8000) { has("Repetir: Zona azul") }
    }
}
