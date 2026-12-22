package com.carlosalarcongu.nextdrive.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NextDriveDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertVehicle(vehicle: Vehicle): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertAllVehicles(vehicles: List<Vehicle>)
    @Update fun updateVehicle(vehicle: Vehicle)
    @Delete fun deleteVehicle(vehicle: Vehicle) // Borrado Permanente (Hard Delete)

    // Filtramos para que no salgan los borrados en el garaje normal
    @Query("SELECT * FROM vehicles WHERE isDeleted = 0 ORDER BY isFavorite DESC, id DESC") fun getAllVehicles(): Flow<List<Vehicle>>
    @Query("SELECT * FROM vehicles") fun getAllVehiclesSync(): List<Vehicle>
    @Query("SELECT * FROM vehicles WHERE id = :id LIMIT 1") fun getVehicleById(id: Long): Flow<Vehicle>
    @Query("SELECT * FROM vehicles WHERE isDeleted = 1 ORDER BY id DESC") fun getDeletedVehicles(): Flow<List<Vehicle>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertExpense(expense: Expense): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertAllExpenses(expenses: List<Expense>)
    @Update fun updateExpense(expense: Expense)
    @Delete fun deleteExpense(expense: Expense) // Borrado Permanente (Hard Delete)

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1") fun getExpenseById(id: Long): Flow<Expense>
    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY dateMillis DESC") fun getAllExpensesSync(): List<Expense>
    /** Con la papelera incluida (copias de seguridad y limpieza de archivos). */
    @Query("SELECT * FROM expenses ORDER BY dateMillis DESC") fun getAllExpensesWithTrashSync(): List<Expense>
    @Query("UPDATE expenses SET attachedDocumentsUris = :fresh WHERE id = :id AND attachedDocumentsUris = :old") fun replaceExpenseAttachments(id: Long, old: String, fresh: String): Int
    @Query("UPDATE expenses SET details = :details WHERE id = :id") fun setExpenseDetails(id: Long, details: String?)
    @Query("SELECT * FROM expenses WHERE vehicleId = :vehicleId AND isDeleted = 0 ORDER BY dateMillis DESC") fun getExpensesForVehicle(vehicleId: Long): Flow<List<Expense>>
    @Query("SELECT * FROM expenses WHERE isDeleted = 0 GROUP BY title ORDER BY dateMillis DESC") fun getUniqueExpensesHistory(): Flow<List<Expense>>

    @Query("SELECT * FROM expenses WHERE isDeleted = 1 ORDER BY dateMillis DESC") fun getDeletedExpenses(): Flow<List<Expense>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertDocument(document: Document): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertAllDocuments(documents: List<Document>)
    @Update fun updateDocument(document: Document)
    @Delete fun deleteDocument(document: Document)
    @Query("SELECT * FROM documents ORDER BY id DESC") fun getAllDocumentsSync(): List<Document>
    @Query("SELECT * FROM documents") fun getAllDocumentsFlow(): Flow<List<Document>>
    @Query("UPDATE documents SET uriString = :fresh WHERE id = :id AND uriString = :old") fun replaceDocumentUri(id: Long, old: String, fresh: String): Int
    @Query("SELECT * FROM documents WHERE vehicleId = :vehicleId ORDER BY id DESC") fun getDocumentsForVehicle(vehicleId: Long): Flow<List<Document>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertFolder(folder: DocumentFolder): Long
    @Delete fun deleteFolder(folder: DocumentFolder)
    @Query("SELECT * FROM document_folders WHERE vehicleId = :vehicleId ORDER BY name ASC") fun getFoldersForVehicle(vehicleId: Long): Flow<List<DocumentFolder>>

    @Query("DELETE FROM vehicles") fun deleteAllVehicles()
    @Query("DELETE FROM expenses") fun deleteAllExpenses()
    @Query("DELETE FROM documents") fun deleteAllDocuments()
    @Query("DELETE FROM document_folders") fun deleteAllFolders()
    @Query("DELETE FROM service_intervals") fun deleteAllServiceIntervals()
    @Query("SELECT * FROM document_folders") fun getAllFoldersSync(): List<DocumentFolder>
    @Query("SELECT * FROM service_intervals") fun getAllServiceIntervalsSync(): List<ServiceInterval>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertAllFolders(folders: List<DocumentFolder>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertAllServiceIntervals(intervals: List<ServiceInterval>)

    /**
     * Sustituye todos los datos por los de una copia de seguridad en UNA transacción:
     * si algo falla, se deshace todo y los datos anteriores quedan intactos.
     */
    @Transaction
    fun replaceAllData(
        vehicles: List<Vehicle>, expenses: List<Expense>, documents: List<Document>,
        folders: List<DocumentFolder>, intervals: List<ServiceInterval>
    ) {
        deleteAllDocuments()
        deleteAllFolders()
        deleteAllServiceIntervals()
        deleteAllExpenses()
        deleteAllVehicles()
        insertAllVehicles(vehicles)
        insertAllExpenses(expenses)
        insertAllFolders(folders)
        insertAllDocuments(documents)
        insertAllServiceIntervals(intervals)
    }

    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY dateMillis DESC")
    fun getAllExpensesSyncFlow(): Flow<List<Expense>>

    @Query("DELETE FROM expenses WHERE id IN (:ids)")
    fun deleteExpensesByIds(ids: List<Long>)

    // SOFT DELETE MULTIPLE
    @Query("UPDATE expenses SET isDeleted = 1 WHERE id IN (:ids)")
    fun softDeleteExpensesByIds(ids: List<Long>)

    @Query("UPDATE expenses SET isDeleted = 0 WHERE id IN (:ids)")
    fun restoreExpensesByIds(ids: List<Long>)

    /** Lo último apuntado de los coches que no están en la papelera; lo programado a futuro no cuenta. */
    @Query("SELECT e.* FROM expenses e JOIN vehicles v ON v.id = e.vehicleId WHERE e.isDeleted = 0 AND v.isDeleted = 0 AND e.dateMillis <= CAST(strftime('%s','now') AS INTEGER) * 1000 + 60000 ORDER BY e.dateMillis DESC, e.id DESC LIMIT :limit")
    fun getRecentExpenses(limit: Int): Flow<List<Expense>>

    /** El vehículo principal preside el garaje; solo hay uno. null = ninguno. */
    @Query("UPDATE vehicles SET isFavorite = CASE WHEN id = :id THEN 1 ELSE 0 END WHERE isFavorite = 1 OR id = :id")
    fun setMainVehicle(id: Long?)

    // INTERVALOS PERSONALIZADOS
    @Query("SELECT * FROM service_intervals WHERE vehicleId = :vehicleId") fun getServiceIntervalsForVehicle(vehicleId: Long): Flow<List<ServiceInterval>>
    @Query("SELECT * FROM service_intervals") fun getAllServiceIntervals(): Flow<List<ServiceInterval>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun insertServiceInterval(interval: ServiceInterval): Long
    @Update fun updateServiceInterval(interval: ServiceInterval)
}