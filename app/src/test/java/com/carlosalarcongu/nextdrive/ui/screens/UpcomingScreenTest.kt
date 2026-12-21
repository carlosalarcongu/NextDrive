package com.carlosalarcongu.nextdrive.ui.screens

import android.app.AlarmManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w400dp-h820dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpcomingScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel
    private val day = 86_400_000L
    private val now = System.currentTimeMillis()

    @Before fun setUp() {
        dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao)
        dao.insertVehicle(vehicle(1, model = "Prius+", brand = "Toyota"))
        dao.insertExpense(Expense(id = 1, vehicleId = 1, title = "Repostaje", dateMillis = now - 12 * day, totalCost = 50.0, category = "Repostaje", iconName = "Gasolinera"))
        dao.insertExpense(Expense(id = 2, vehicleId = 1, title = "Repostaje", dateMillis = now - 2 * day, totalCost = 50.0, category = "Repostaje", iconName = "Gasolinera"))
        dao.insertExpense(Expense(id = 3, vehicleId = 1, title = "Seguro", dateMillis = now - 30 * day, totalCost = 300.0, category = "Trámites", iconName = "Seguro", hasReminder = true, reminderDateMillis = now + 5 * day))
    }

    private fun show() {
        compose.setContent { NextDriveTheme(reduceMotion = true) { UpcomingScreen(vm, onEdit = { _, _, _ -> }, onNavigateToSettings = {}) } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("ESTIMACIÓN").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun shot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory } ?: return
        compose.runOnIdle {
            val v = compose.activity.window.decorView
            val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(b)); File(dir, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun `la estimacion y el recordatorio conviven en las tarjetas`() {
        show(); shot("prox_tarjetas")
        compose.onNodeWithText("Sueles repostar cada 10 días").assertExists()
        compose.onNodeWithText("Toca para fijarlo como recordatorio").assertHasClickAction()
        compose.onAllNodesWithText("MARCAR ATENDIDO").assertCountEquals(1)
    }

    // El formulario se prueba sin su ventana: en Robolectric un diálogo con campo de texto nunca llega a reposo
    @Test fun `una estimacion se ajusta y pasa a ser recordatorio`() {
        val e = UpcomingEngine.estimates(dao.getAllVehiclesSync(), dao.getAllExpensesSync(), emptyList(), now).single()
        compose.setContent { NextDriveTheme(reduceMotion = true) { ReminderForm(e, vehicle(1), now, onDismiss = {}, onRemove = null) { d, km -> vm.setReminder(e.source, d, km) } } }
        shot("prox_fijar")
        compose.onNodeWithText("+7 días").performClick()
        compose.onNodeWithText("Avisar a los km (opcional)").performTextInput("105000")
        compose.onNodeWithText("FIJAR").performClick()
        awaitUntil { dao.getAllExpensesSync().first { it.id == 2L }.hasReminder }
        val saved = dao.getAllExpensesSync().first { it.id == 2L }
        assertEquals(15, UpcomingEngine.daysBetween(now, saved.reminderDateMillis!!)); assertEquals(105_000, saved.reminderKm)
        val all = UpcomingEngine.all(dao.getAllVehiclesSync(), dao.getAllExpensesSync(), emptyList(), now)
        assertEquals(2, all.size); assertTrue(all.none { it.estimated })
    }

    @Test fun `el selector alterna entre tarjetas y calendario`() {
        show()
        compose.onNodeWithText("Calendario").performClick()
        compose.onNodeWithContentDescription("Mes siguiente").assertExists()
        shot("prox_calendario")
        compose.onNodeWithText("MARCAR ATENDIDO").assertDoesNotExist()
        compose.onNodeWithContentDescription("Mes siguiente").performClick()
        compose.onNodeWithText("Tarjetas").performClick()
        compose.onNodeWithText("MARCAR ATENDIDO").assertExists()
    }

    @Test fun `las alarmas siguen a los recordatorios guardados`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarms = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        ReminderAlarms.sync(context, dao.getAllExpensesSync(), dao.getAllVehiclesSync())
        assertEquals(ReminderAlarms.triggerAt(now + 5 * day), alarms.scheduledAlarms.single().triggerAtTime)
        ReminderAlarms.sync(context, dao.getAllExpensesSync().map { it.copy(isAttended = true) }, dao.getAllVehiclesSync())
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }
}
