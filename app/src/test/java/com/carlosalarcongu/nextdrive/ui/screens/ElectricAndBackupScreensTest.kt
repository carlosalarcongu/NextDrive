package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.Document
import com.carlosalarcongu.nextdrive.data.Expense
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
import java.util.Calendar
import java.util.Locale

/** Formulario de recarga, gráficas eléctricas y copia de seguridad desde Ajustes. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h820dp")
class ElectricAndBackupScreensTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var db: AppDatabase
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { Locale.setDefault(Locale("es", "ES")); db = inMemoryDb(); dao = db.nextDriveDao(); vm = NextDriveViewModel(dao) }
    // La base en memoria no se cierra: la pantalla aún puede tener consultas en curso y se descarta sola

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NextDriveTheme(reduceMotion = true, liquidGlass = false) { CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false, reduceMotion = true)) { content() } }
    }

    private fun screenshot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory } ?: return
        val view = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).first().window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888); view.draw(Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))
    private fun charge(id: Long, d: Int, kWh: Double, price: Double, km: Int, place: ChargePlace, v: Long = 1) = Expense(
        id = id, vehicleId = v, title = "Recarga", dateMillis = System.currentTimeMillis() - d * 86_400_000L, totalCost = kWh * price, category = "Repostaje", iconName = "Gasolinera",
        liters = kWh, pricePerLiter = price, registeredKm = km, details = Charging.details(place)
    )
    private fun refuelForm(id: Long? = null) = show { AddRepostajeScreen(1, id, vm, onNavigateBack = { done = true }) }
    private var done = false

    @Test fun `una recarga en casa propone la ultima tarifa y se guarda en kWh`() {
        dao.insertVehicle(vehicle(1, "Zoe").copy(fuelType = "Eléctrico")); dao.insertExpense(charge(1, 5, 20.0, 0.12, 1000, ChargePlace.HOME))
        refuelForm()
        compose.waitUntil(5000) { compose.onAllNodes(hasSetTextAction() and hasText("0.12")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("RECARGA").assertExists()
        field("Energía (kWh)").performScrollTo().performTextInput("30")
        compose.waitForIdle(); screenshot("recarga_form")
        compose.onNode(hasSetTextAction() and hasText("3.60")).assertExists()
        // En la calle no hay tarifa conocida: la de casa no puede quedarse puesta
        compose.onNodeWithText("Calle").performScrollTo().performClick(); compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction() and hasText("0.12")).assertCountEquals(0); compose.onAllNodes(hasSetTextAction() and hasText("3.60")).assertCountEquals(0)
        field("Precio del kWh").performScrollTo().performTextInput("0.5")
        compose.onNodeWithText("GUARDAR").performClick(); awaitUntil { dao.getAllExpensesSync().size == 2 }
        val e = dao.getAllExpensesSync().first { it.id != 1L }
        assertTrue(Charging.isCharge(e)); assertEquals(ChargePlace.PUBLIC, Charging.placeOf(e)); assertEquals(30.0, e.liters!!, 0.0); assertEquals(15.0, e.totalCost, 0.0); assertEquals("Recarga", e.title)
    }

    @Test fun `una recarga gratis se puede guardar y reabrir sin perder nada`() {
        dao.insertVehicle(vehicle(1, "Zoe").copy(fuelType = "Eléctrico")); dao.insertExpense(charge(1, 5, 20.0, 0.0, 1000, ChargePlace.WORK))
        val before = dao.getAllExpensesSync().single()
        refuelForm(1)
        compose.waitUntil(5000) { compose.onAllNodes(hasSetTextAction() and hasText("20.0")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("GUARDAR").performClick(); compose.waitUntil(5000) { done }; Thread.sleep(200)
        assertEquals(before, dao.getAllExpensesSync().single())
    }

    @Test fun `el hibrido enchufable elige entre combustible y electricidad`() {
        dao.insertVehicle(vehicle(1, "Golf GTE").copy(fuelType = Charging.PLUG_IN_HYBRID)); refuelForm()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Electricidad").fetchSemanticsNodes().isNotEmpty() }
        field("Cantidad (litros)").assertExists()
        compose.onNodeWithText("Electricidad").performScrollTo().performClick(); compose.waitForIdle()
        field("Energía (kWh)").assertExists(); compose.onNodeWithText("RECARGA").assertExists(); screenshot("recarga_phev")
    }

    @Test fun `un coche de gasolina sigue como siempre`() {
        dao.insertVehicle(vehicle(1, "León").copy(fuelType = "Gasolina")); refuelForm(); compose.waitForIdle()
        field("Cantidad (litros)").assertExists(); compose.onAllNodesWithText("Electricidad").assertCountEquals(0); compose.onAllNodesWithText("Calle").assertCountEquals(0)
    }

    @Test fun `graficas y panel de un electrico`() {
        val v = vehicle(1, "Zoe").copy(brand = "Renault", year = 2020, fuelType = "Eléctrico"); dao.insertVehicle(v)
        dao.insertAllExpenses((0..7).map { i -> charge(i + 1L, 60 - i * 7, 22.0 + i % 3 * 4, if (i % 3 == 2) 0.45 else 0.12, 10_000 + i * 150, if (i % 3 == 2) ChargePlace.PUBLIC else ChargePlace.HOME) })
        show { StatisticsPanelScreen(1, vm, {}, {}, {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Dónde recargas").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Consumo real").assertCountEquals(0); screenshot("ev_stats_1")
        compose.onNodeWithText("Dónde recargas").performScrollTo(); compose.onNodeWithText("Calle").performScrollTo(); compose.waitForIdle(); screenshot("ev_stats_2")
    }

    @Test fun `el panel del vehiculo electrico habla de recargas`() {
        dao.insertVehicle(vehicle(1, "Zoe").copy(brand = "Renault", year = 2020, fuelType = "Eléctrico")); dao.insertExpense(charge(1, 5, 20.0, 0.12, 1000, ChargePlace.HOME))
        show { VehicleDashboardScreen(1, vm, {}, {}, {}, { _, _ -> }, { _, _, _ -> }, {}, {}, {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Recargar").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Añadir").performClick(); compose.waitForIdle()
        compose.onNodeWithText("En casa, en la calle o en el trabajo").assertExists(); screenshot("ev_panel")
    }

    private fun settings() = show { SettingsScreen(vm, onUpdatePref = { _, _ -> }, onResetAppearance = {}, onNavigateToUserGuide = {}, onNavigateBack = {}) }

    @Test fun `la contraseña de la copia tiene que ser larga y coincidir`() {
        settings(); compose.onNodeWithText("Hacer copia completa").performScrollTo().performClick(); compose.waitForIdle()
        val go = compose.onNodeWithText("Elegir dónde guardarla"); go.assertIsEnabled()
        compose.onNodeWithText("Proteger con contraseña").performClick(); compose.waitForIdle(); go.assertIsNotEnabled()
        field("Contraseña (mínimo 8 caracteres)").performTextInput("garaje22"); field("Repite la contraseña").performTextInput("garaje33"); compose.waitForIdle()
        go.assertIsNotEnabled(); compose.onNodeWithText("No coinciden").assertExists(); screenshot("copia_form")
        field("Repite la contraseña").performTextReplacement("garaje22"); compose.waitForIdle(); go.assertIsEnabled()
    }

    @Test fun `una copia cifrada pide la contraseña, enseña lo que trae y se restaura`() {
        dao.insertVehicle(vehicle(1, "León")); val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File(context.cacheDir, "mia.nextdrive"); file.outputStream().use { BackupArchive.write(context, dao, it, "garaje22") }
        dao.insertVehicle(vehicle(2, "Sobrante"))
        settings(); vm.openBackup(context, Uri.fromFile(file))
        fun appears(t: String) = compose.waitUntil(15_000) { compose.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty() }
        appears("Abrir copia"); field("Contraseña").performTextInput("mal"); compose.onNodeWithText("Abrir copia").performClick()
        appears("Esa contraseña no abre la copia"); field("Contraseña").performTextInput("garaje22"); compose.onNodeWithText("Abrir copia").performClick()
        appears("Restaurar esta copia"); compose.onNodeWithText("Vehículos: 1").assertExists(); screenshot("copia_restaurar")
        compose.onNodeWithText("Restaurar esta copia").performClick(); appears("Datos restaurados")
        assertEquals(listOf("León"), dao.getAllVehiclesSync().map { it.model })
        compose.onNodeWithText("Entendido").performClick(); compose.waitForIdle(); assertEquals(BackupState.Idle, vm.backup.value)
    }
}
