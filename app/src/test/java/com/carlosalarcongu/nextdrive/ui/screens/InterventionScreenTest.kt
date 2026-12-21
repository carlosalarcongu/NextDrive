package com.carlosalarcongu.nextdrive.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.Calendar

@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(qualifiers = "w400dp-h2000dp")
class InterventionScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel
    private var back = false
    private var refuel = false

    @Before fun setUp() {
        dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao)
        dao.insertVehicle(vehicle(1).copy(year = Calendar.getInstance().get(Calendar.YEAR) - 6, currentKm = 80_000))
    }

    private fun show(kind: InterventionKind? = null, expenseId: Long? = null, prefill: String? = null) = compose.setContent {
        NextDriveTheme(reduceMotion = true) {
            CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) {
                InterventionScreen(1, expenseId, kind, prefill, vm, onNavigateBack = { back = true }, onPickRefuel = { refuel = true })
            }
        }
    }

    private fun waitText(t: String) = compose.waitUntil(5000) { compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `sin tipo se elige que registrar y el repostaje va a su formulario`() {
        show()
        waitText("¿Qué quieres registrar?")
        listOf("Revisión", "Reparación", "Avería", "ITV", "Control", "Seguro", "Multa").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Repostaje").performClick()
        assertTrue(refuel)
    }

    @Test fun `ITV favorable calcula la proxima y guarda el aviso`() {
        show(InterventionKind.ITV)
        waitText("Resultado")
        compose.onNodeWithText("Favorable").performClick()
        waitText("Próxima ITV:")
        compose.onNodeWithText("Importe (€)*").performTextInput("45,50")
        compose.onNodeWithText("Estación ITV").performTextInput("ITV Santander")
        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllExpensesSync().isNotEmpty() }
        val e = dao.getAllExpensesSync().single()
        assertEquals("ITV · Favorable", e.title)
        assertEquals("Trámites", e.category); assertEquals("ITV", e.iconName)
        assertEquals(45.5, e.totalCost, 1e-9)
        assertEquals("ITV Santander", e.workshop)
        assertTrue(e.hasReminder); assertEquals(24, e.reminderTimePeriod)
        assertEquals("FAVORABLE", InterventionDetails.parse(e.details).itvResult)
    }

    @Test fun `la ITV sin resultado no se guarda`() {
        show(InterventionKind.ITV)
        waitText("Resultado")
        compose.onNodeWithText("Importe (€)*").performTextInput("45")
        compose.onNodeWithText("GUARDAR").performClick()
        compose.waitForIdle()
        assertTrue(dao.getAllExpensesSync().isEmpty()); assertFalse(back)
    }

    @Test fun `revision con varios servicios, desglose y kilometros`() {
        show(InterventionKind.REVISION)
        waitText("¿Qué se ha hecho?")
        compose.onNodeWithText("Aceite con filtro").performClick()
        compose.onNodeWithText("Filtro de aire del motor").performClick()
        compose.onNodeWithText("Desglosar mano de obra y piezas").performClick()
        compose.onNodeWithText("Mano de obra (€)").performTextInput("60")
        compose.onNodeWithText("Piezas (€)").performTextInput("75,5")
        compose.onNodeWithText("Kilómetros*").performTextClearance()
        compose.onNodeWithText("Kilómetros*").performTextInput("81000")
        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllExpensesSync().isNotEmpty() }
        val e = dao.getAllExpensesSync().single()
        assertEquals("Revisión: aceite con filtro, filtro de aire del motor", e.title)
        assertEquals(135.5, e.totalCost, 1e-9); assertTrue(e.isItemized)
        assertEquals(60.0, e.laborCost!!, 1e-9)
        assertEquals(96_000, e.reminderKm) // 81.000 + 15.000 del aceite
        awaitUntil { dao.getAllVehiclesSync().single().currentKm == 81_000 }
    }

    @Test fun `averia sin reparar queda pendiente`() {
        show(InterventionKind.AVERIA)
        waitText("¿Qué ha fallado?")
        compose.onNodeWithText("Batería / arranque").performClick()
        compose.onNodeWithText("Hizo falta grúa o asistencia").performClick()
        compose.onNodeWithText("Ya está reparada").performClick()
        compose.onNodeWithText("Importe (€)*").performTextInput("0")
        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllExpensesSync().isNotEmpty() }
        val e = dao.getAllExpensesSync().single()
        assertEquals("Avería: batería / arranque", e.title)
        val d = InterventionDetails.parse(e.details)
        assertTrue(d.towTruck); assertFalse(d.resolved)
        assertTrue(e.hasReminder); assertNotNull(e.reminderDateMillis)
    }

    @Test fun `el seguro no pide kilometros y avisa de la renovacion`() {
        show(InterventionKind.SEGURO)
        waitText("Nº de póliza")
        compose.onNodeWithText("Kilómetros", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Avisar de la renovación").assertExists()
        compose.onNodeWithText("Importe (€)*").performTextInput("380")
        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllExpensesSync().isNotEmpty() }
        val e = dao.getAllExpensesSync().single()
        assertNull(e.registeredKm); assertEquals(12, e.reminderTimePeriod); assertNull(e.reminderKm)
    }

    @Test fun `un servicio pendiente abre la revision con ese servicio marcado`() {
        show(prefill = "Aceite con filtro")
        waitText("¿Qué se ha hecho?")
        compose.onNode(hasText("Aceite con filtro") and isSelected()).assertExists()
    }

    @Test fun `editar un registro antiguo carga sus datos`() {
        dao.insertExpense(Expense(id = 7, vehicleId = 1, title = "Seguro Mapfre", dateMillis = 1_700_000_000_000, totalCost = 410.0, category = "Trámites", iconName = "Multa/Tasas"))
        show(expenseId = 7)
        waitText("SEGURO")
        compose.onNodeWithText("Seguro Mapfre").assertExists()
        compose.onNodeWithText("410.00").assertExists()
        compose.onNodeWithContentDescription("Borrar").performClick()
        awaitUntil { dao.getAllExpensesSync().isEmpty() }
    }
}
