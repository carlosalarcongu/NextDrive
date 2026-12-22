package com.carlosalarcongu.nextdrive.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.DocumentFolder
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.expense
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode
import java.util.Calendar

/** Exportar/importar (el antiguo crash), papelera y previsión de gasto. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class NextDriveViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { db = inMemoryDb(); dao = db.nextDriveDao(); vm = NextDriveViewModel(dao) }
    @After fun tearDown() { db.close() }

    private val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun export(): String = com.google.gson.Gson().toJson(BackupArchive.snapshot(dao))

    /** Por el camino de la app: abrir, comprobar y restaurar un JSON de una versión anterior. */
    private fun import(json: String): Boolean {
        val file = java.io.File(context.cacheDir, "copia.json").apply { writeText(json) }
        vm.openBackup(context, android.net.Uri.fromFile(file))
        awaitUntil { vm.backup.value !is BackupState.Working }
        val ready = vm.backup.value as? BackupState.Ready ?: return false.also { vm.closeBackup() }
        vm.restoreBackup(context, ready.plan)
        awaitUntil { vm.backup.value !is BackupState.Working }
        return (vm.backup.value == BackupState.Restored).also { vm.closeBackup() }
    }

    @Test fun `exportar e importar recupera vehiculos, gastos y carpetas`() {
        dao.insertVehicle(vehicle(1, "León")); dao.insertExpense(expense(10, 1, cost = 80.0))
        dao.insertFolder(DocumentFolder(id = 2, vehicleId = 1, name = "Seguro"))
        val json = export()
        dao.deleteAllVehicles()
        assertTrue(import(json))
        assertEquals(listOf("León"), dao.getAllVehiclesSync().map { it.model })
        assertEquals(80.0, dao.getAllExpensesSync().single().totalCost, 0.0)
        assertEquals(listOf("Seguro"), dao.getAllFoldersSync().map { it.name })
    }

    @Test fun `un JSON roto no cierra la app ni borra los datos`() {
        dao.insertVehicle(vehicle(1, "Mío"))
        assertFalse(import("esto no es json {"))
        assertFalse(import("[1,2,3]"))
        assertFalse(import("{}"))
        assertEquals(listOf("Mío"), dao.getAllVehiclesSync().map { it.model })
    }

    @Test fun `una copia con campos ausentes se importa reparada`() {
        assertTrue(import("""{"vehicles":[{"id":3}],"expenses":[{"id":1,"vehicleId":3,"totalCost":9.5}],"documents":[]}"""))
        assertEquals("Vehículo", dao.getAllVehiclesSync().single().model)
        assertEquals("Gasto", dao.getAllExpensesSync().single().title)
    }

    @Test fun `papelera de vehiculos borrar y restaurar`() {
        dao.insertVehicle(vehicle(1))
        vm.softDeleteVehicle(vehicle(1))
        awaitUntil { dao.getAllVehiclesSync().single().isDeleted }
        vm.restoreVehicle(vehicle(1, deleted = true))
        awaitUntil { !dao.getAllVehiclesSync().single().isDeleted }
    }

    @Test fun `borrar todos los datos deja la base vacia`() {
        dao.insertVehicle(vehicle(1)); dao.insertExpense(expense(10, 1))
        vm.deleteAllData()
        awaitUntil { dao.getAllVehiclesSync().isEmpty() && dao.getAllExpensesSync().isEmpty() }
    }

    @Test fun `prevision anual separa lo gastado y lo proyectado`() {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val lastYear = Calendar.getInstance().apply { set(year - 1, Calendar.JUNE, 1) }.timeInMillis
        val thisYear = System.currentTimeMillis() - 1000
        val exps = listOf(expense(1, 1, cost = 300.0, dateMillis = lastYear), expense(2, 1, cost = 100.0, dateMillis = thisYear), expense(3, 2, cost = 999.0, dateMillis = thisYear))
        val result = vm.calculateForecast(exps, selectedVehicleIds = setOf(1L))
        assertEquals(listOf(year, year - 1), result.map { it.year })
        val past = result.first { it.year == year - 1 }
        assertEquals(300.0, past.actualSpent, 0.0); assertEquals(0.0, past.projectedExtra, 0.0)
        val current = result.first { it.year == year }
        assertEquals("El vehículo 2 no debe contar", 100.0, current.actualSpent, 0.0)
        assertEquals(current.actualSpent + current.projectedExtra, current.totalEstimated, 1e-9)
        assertTrue(current.projectedExtra >= 0.0)
        assertTrue(vm.calculateForecast(emptyList(), emptySet()).isEmpty())
    }
}
