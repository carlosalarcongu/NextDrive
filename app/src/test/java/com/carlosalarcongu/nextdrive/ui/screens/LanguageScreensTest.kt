package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Las pantallas reales cambian de idioma al completo, y el árabe se dibuja de derecha a izquierda. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h820dp")
class LanguageScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao) }
    @After fun tearDown() { I18n.setLanguage("es") }

    private fun show(lang: String, content: @Composable () -> Unit) = compose.setContent {
        I18n.setLanguage(lang)
        CompositionLocalProvider(
            LocalAppLanguage provides lang,
            LocalLayoutDirection provides if (I18n.isRtl(lang)) LayoutDirection.Rtl else LayoutDirection.Ltr
        ) {
            NextDriveTheme(themeMode = "DARK", reduceMotion = true, liquidGlass = true) {
                CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) { content() }
            }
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

    private fun garage(lang: String) {
        dao.insertVehicle(vehicle(1, model = "Golf", brand = "Volkswagen").copy(year = 2016))
        show(lang) { GarageScreen(vm, onNavigateToAddVehicle = {}, onNavigateToEditVehicle = {}, onNavigateToAddRepostaje = {}, onVehicleClick = {}, onNavigateToSettings = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Volkswagen Golf").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `el garaje en ingles`() {
        garage("en")
        compose.onNodeWithText("GARAGE").assertExists()
        compose.onNodeWithContentDescription("Settings").assertExists()
        compose.onNodeWithText("1 VEHICLE · 1 BAY TAKEN").assertExists()
        compose.onNodeWithTag("plaza-nueva").assert(hasContentDescription("Add vehicle", substring = true) or hasText("Add vehicle", substring = true) or hasAnyDescendant(hasText("Add vehicle"))).assertExists()
        compose.onNodeWithText("HATCHBACK · 2016 · PETROL").assertExists()
        screenshot("idioma_en_garaje")
    }

    @Test fun `el garaje en arabe y de derecha a izquierda`() {
        garage("ar")
        compose.onNodeWithContentDescription("الإعدادات").assertExists()
        compose.onNodeWithTag("plaza-nueva").assert(hasContentDescription("إضافة مركبة", substring = true) or hasText("إضافة مركبة", substring = true) or hasAnyDescendant(hasText("إضافة مركبة"))).assertExists()
        screenshot("idioma_ar_garaje")
    }

    @Test fun `el formulario de intervenciones en frances`() {
        dao.insertVehicle(vehicle(1, model = "León", brand = "SEAT"))
        show("fr") { InterventionScreen(1, null, null, null, vm, onNavigateBack = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Que voulez-vous enregistrer ?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("NOUVELLE INTERVENTION").assertExists()
        compose.onNodeWithText("Contrôle technique").assertExists()
        screenshot("idioma_fr_intervencion")
    }

    @Test fun `los ajustes en italiano con el selector de idioma`() {
        show("it") { SettingsScreen(vm, onUpdatePref = { _, _ -> }, onResetAppearance = {}, onNavigateToUserGuide = {}, onNavigateBack = {}) }
        compose.onNodeWithText("IMPOSTAZIONI").assertExists()
        compose.onNodeWithText("Lingua").performScrollTo().assertExists()
        compose.onNodeWithText("LINGUA E FORMATO").assertExists()
        screenshot("idioma_it_ajustes")
    }
}
