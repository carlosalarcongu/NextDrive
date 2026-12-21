package com.carlosalarcongu.nextdrive.data

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.testutil.expense
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode

/** Consultas, papelera, borrado en cascada y sustitución atómica de datos. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class NextDriveDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: NextDriveDao

    @Before fun setUp() { db = inMemoryDb(); dao = db.nextDriveDao() }
    @After fun tearDown() { db.close() }

    @Test fun `el garaje oculta los borrados y pone favoritos primero`() = runBlocking {
        dao.insertVehicle(vehicle(1, "Ibiza"))
        dao.insertVehicle(vehicle(2, "Leon").copy(isFavorite = true))
        dao.insertVehicle(vehicle(3, "Arona", deleted = true))
        assertEquals(listOf("Leon", "Ibiza"), dao.getAllVehicles().first().map { it.model })
        assertEquals(listOf("Arona"), dao.getDeletedVehicles().first().map { it.model })
    }

    @Test fun `gastos por vehiculo ordenados del mas reciente y sin borrados`() = runBlocking {
        dao.insertVehicle(vehicle(1))
        dao.insertExpense(expense(10, 1, dateMillis = 1000))
        dao.insertExpense(expense(11, 1, dateMillis = 3000))
        dao.insertExpense(expense(12, 1, dateMillis = 2000, deleted = true))
        assertEquals(listOf(11L, 10L), dao.getExpensesForVehicle(1).first().map { it.id })
        assertEquals(listOf(12L), dao.getDeletedExpenses().first().map { it.id })
    }

    @Test fun `borrado suave multiple manda los gastos a la papelera`() = runBlocking {
        dao.insertVehicle(vehicle(1))
        dao.insertExpense(expense(10, 1)); dao.insertExpense(expense(11, 1))
        dao.softDeleteExpensesByIds(listOf(10, 11))
        assertTrue(dao.getExpensesForVehicle(1).first().isEmpty())
        assertEquals(2, dao.getDeletedExpenses().first().size)
    }

    @Test fun `borrar un vehiculo elimina en cascada sus gastos, carpetas, documentos e intervalos`() {
        dao.insertVehicle(vehicle(1)); dao.insertVehicle(vehicle(2))
        dao.insertExpense(expense(10, 1)); dao.insertExpense(expense(20, 2))
        dao.insertFolder(DocumentFolder(id = 5, vehicleId = 1, name = "Seguro"))
        dao.insertDocument(Document(id = 7, vehicleId = 1, folderId = 5, name = "Póliza", uriString = "content://x", mimeType = "application/pdf"))
        dao.insertServiceInterval(ServiceInterval(vehicleId = 1, serviceName = "Aceite con filtro", defaultKm = 15000, defaultMonths = 12))
        dao.deleteVehicle(vehicle(1))
        assertEquals(listOf(20L), dao.getAllExpensesSync().map { it.id })
        assertTrue(dao.getAllFoldersSync().isEmpty())
        assertTrue(dao.getAllDocumentsSync().isEmpty())
        assertTrue(dao.getAllServiceIntervalsSync().isEmpty())
    }

    @Test fun `un gasto de un vehiculo inexistente se rechaza`() {
        assertThrows(SQLiteConstraintException::class.java) { dao.insertExpense(expense(1, vehicleId = 999)) }
    }

    @Test fun `replaceAllData sustituye todo`() {
        dao.insertVehicle(vehicle(1, "Viejo")); dao.insertExpense(expense(10, 1))
        dao.replaceAllData(
            vehicles = listOf(vehicle(5, "Nuevo")), expenses = listOf(expense(50, 5)), documents = emptyList(),
            folders = listOf(DocumentFolder(id = 3, vehicleId = 5, name = "ITV")),
            intervals = listOf(ServiceInterval(id = 4, vehicleId = 5, serviceName = "Bujías", defaultKm = 60000, defaultMonths = 48))
        )
        assertEquals(listOf("Nuevo"), dao.getAllVehiclesSync().map { it.model })
        assertEquals(listOf(50L), dao.getAllExpensesSync().map { it.id })
        assertEquals(1, dao.getAllFoldersSync().size)
        assertEquals(1, dao.getAllServiceIntervalsSync().size)
    }

    @Test fun `si replaceAllData falla a mitad no se pierde nada`() {
        dao.insertVehicle(vehicle(1, "Mío")); dao.insertExpense(expense(10, 1))
        // El gasto apunta a un vehículo que no existe: la inserción falla tras haber borrado todo
        assertThrows(SQLiteConstraintException::class.java) {
            dao.replaceAllData(listOf(vehicle(5)), listOf(expense(50, 999)), emptyList(), emptyList(), emptyList())
        }
        assertEquals("Los datos anteriores deben seguir ahí", listOf("Mío"), dao.getAllVehiclesSync().map { it.model })
        assertEquals(listOf(10L), dao.getAllExpensesSync().map { it.id })
    }
}
