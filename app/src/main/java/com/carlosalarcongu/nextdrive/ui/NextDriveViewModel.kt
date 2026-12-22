package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.carlosalarcongu.nextdrive.data.Document
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.data.Vehicle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.carlosalarcongu.nextdrive.data.DocumentFolder
import com.carlosalarcongu.nextdrive.data.ServiceInterval


/** En qué punto está la copia de seguridad que se hace o se restaura. */
sealed interface BackupState {
    data object Idle : BackupState
    data class Working(val message: String) : BackupState
    data class Exported(val report: ExportReport) : BackupState
    data class NeedsPassword(val source: Uri, val wrong: Boolean) : BackupState
    data class Ready(val plan: RestorePlan) : BackupState
    data object Restored : BackupState
    data class Failed(val message: String) : BackupState
}

class NextDriveViewModel(private val dao: NextDriveDao) : ViewModel() {

    /** null mientras la base de datos no ha respondido, para no confundir «cargando» con «vacío». */
    val expensesState: StateFlow<List<Expense>?> = dao.getAllExpensesSyncFlow().loadable()
    val vehiclesState: StateFlow<List<Vehicle>?> = dao.getAllVehicles().loadable()
    val allExpenses: StateFlow<List<Expense>> = expensesState.map { it.orEmpty() }.stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = emptyList())
    val allVehicles: StateFlow<List<Vehicle>> = vehiclesState.map { it.orEmpty() }.stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = emptyList())
    /** Los últimos registros para el garaje, sin traer todo el historial a memoria. */
    val recentExpenses: StateFlow<List<Expense>> = dao.getRecentExpenses(3).stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = emptyList())

    private fun <T> Flow<List<T>>.loadable(): StateFlow<List<T>?> = map<List<T>, List<T>?> { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Una consulta por vehículo y pantalla: si cada recomposición creara un Flow nuevo, volvería a consultar la base de datos
    private val flows = HashMap<String, Flow<*>>()
    @Suppress("UNCHECKED_CAST")
    private fun <T> once(key: String, create: () -> Flow<T>): Flow<T> = flows.getOrPut(key, create) as Flow<T>

    // DESHACER
    /** Lo último que se mandó a la papelera, mientras se puede recuperar de un toque. */
    class Undo(val message: String, internal val restore: () -> Unit)
    private val _undo = MutableStateFlow<Undo?>(null)
    val undo: StateFlow<Undo?> = _undo.asStateFlow()
    fun undoLast() { val u = _undo.value ?: return; _undo.value = null; viewModelScope.launch(Dispatchers.IO) { u.restore() } }
    fun dismissUndo(u: Undo) { _undo.compareAndSet(u, null) }

    // PAPELERA
    val deletedVehicles: StateFlow<List<Vehicle>> = dao.getDeletedVehicles().stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = emptyList())
    val deletedExpenses: StateFlow<List<Expense>> = dao.getDeletedExpenses().stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = emptyList())

    fun addVehicle(vehicle: Vehicle) = viewModelScope.launch(Dispatchers.IO) { dao.insertVehicle(vehicle) }
    fun updateVehicle(vehicle: Vehicle) = viewModelScope.launch(Dispatchers.IO) { dao.updateVehicle(vehicle) }

    // Ahora mandamos a la papelera en lugar de destruir
    fun softDeleteVehicle(vehicle: Vehicle) = viewModelScope.launch(Dispatchers.IO) {
        dao.updateVehicle(vehicle.copy(isDeleted = true))
        _undo.value = Undo("Vehículo en la papelera") { dao.updateVehicle(vehicle) }
    }
    fun setMainVehicle(id: Long?) = viewModelScope.launch(Dispatchers.IO) { dao.setMainVehicle(id) }
    fun restoreVehicle(vehicle: Vehicle) = viewModelScope.launch(Dispatchers.IO) { dao.updateVehicle(vehicle.copy(isDeleted = false)) }
    fun hardDeleteVehicle(vehicle: Vehicle) = viewModelScope.launch(Dispatchers.IO) { dao.deleteVehicle(vehicle) }

    fun getVehicleById(id: Long): Flow<Vehicle> = once("v$id") { dao.getVehicleById(id) }

    // Gastos Múltiples a la Papelera
    fun softDeleteMultipleExpenses(ids: List<Long>) = viewModelScope.launch(Dispatchers.IO) {
        dao.softDeleteExpensesByIds(ids)
        _undo.value = Undo(if (ids.size == 1) "Registro en la papelera" else "${ids.size} registros en la papelera") { dao.restoreExpensesByIds(ids) }
    }
    fun softDeleteExpenseById(id: Long) = softDeleteMultipleExpenses(listOf(id))

    fun addExpense(expense: Expense) = viewModelScope.launch(Dispatchers.IO) { dao.insertExpense(expense) }
    /** Apunta hoy el mismo gasto, con opción de deshacerlo. */
    fun repeatExpense(expense: Expense) = viewModelScope.launch(Dispatchers.IO) {
        val id = dao.insertExpense(RecentLogic.repeat(expense, System.currentTimeMillis()))
        _undo.value = Undo("Apuntado hoy: ${expense.title}") { dao.softDeleteExpensesByIds(listOf(id)) }
    }
    fun updateExpense(expense: Expense) = viewModelScope.launch(Dispatchers.IO) { dao.updateExpense(expense) }

    // Papelera individual de Gastos
    fun softDeleteExpense(expense: Expense) = softDeleteMultipleExpenses(listOf(expense.id))
    fun restoreExpense(expense: Expense) = viewModelScope.launch(Dispatchers.IO) { dao.updateExpense(expense.copy(isDeleted = false)) }
    fun hardDeleteExpense(expense: Expense) = viewModelScope.launch(Dispatchers.IO) { dao.deleteExpense(expense) }

    // Función rápida para Atender desde Próximos
    fun markExpenseAsAttended(expense: Expense) = viewModelScope.launch(Dispatchers.IO) {
        dao.updateExpense(expense.copy(isAttended = true))
    }

    val allServiceIntervals: StateFlow<List<ServiceInterval>> = dao.getAllServiceIntervals().stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5000), initialValue = emptyList())

    /** Fija o cambia el recordatorio de un registro (también convierte en firme una estimación). */
    fun setReminder(expense: Expense, dateMillis: Long, km: Int?) = viewModelScope.launch(Dispatchers.IO) {
        dao.updateExpense(expense.copy(hasReminder = true, isAttended = false, reminderType = "AMBOS", reminderDateMillis = dateMillis, reminderKm = km, reminderTimePeriod = null))
    }
    fun clearReminder(expense: Expense) = viewModelScope.launch(Dispatchers.IO) {
        dao.updateExpense(expense.copy(hasReminder = false, reminderType = null, reminderDateMillis = null, reminderKm = null, reminderTimePeriod = null))
    }

    fun getExpenseById(id: Long): Flow<Expense> = once("e$id") { dao.getExpenseById(id) }
    fun getExpensesForVehicle(vehicleId: Long): Flow<List<Expense>> = once("ev$vehicleId") { dao.getExpensesForVehicle(vehicleId) }
    fun getUniqueExpensesHistory(): Flow<List<Expense>> = dao.getUniqueExpensesHistory()

    fun addDocument(document: Document) = viewModelScope.launch(Dispatchers.IO) { dao.insertDocument(document) }
    fun deleteDocument(document: Document) = viewModelScope.launch(Dispatchers.IO) { dao.deleteDocument(document) }
    /** Los papeles del coche, sin las fotos de su registro, que se guardan en la misma tabla. */
    fun getDocumentsForVehicle(vehicleId: Long): Flow<List<Document>> = once("d$vehicleId") { dao.getDocumentsForVehicle(vehicleId).map { l -> l.filterNot(PhotoLog::isPhoto) } }
    /** El registro de fotos, la más reciente primero. */
    fun getPhotosForVehicle(vehicleId: Long): Flow<List<Document>> = once("f$vehicleId") { dao.getDocumentsForVehicle(vehicleId).map { l -> l.filter(PhotoLog::isPhoto).sortedByDescending(PhotoLog::takenAt) } }
    fun deletePhoto(photo: Document) = viewModelScope.launch(Dispatchers.IO) {
        dao.deleteDocument(photo) // el archivo se borra solo al día siguiente, así que se puede deshacer
        _undo.value = Undo("Foto borrada") { dao.insertDocument(photo) }
    }

    fun deleteAllData() = viewModelScope.launch(Dispatchers.IO) {
        dao.deleteAllDocuments()
        dao.deleteAllExpenses()
        dao.deleteAllVehicles()
    }

    fun emptyTrash() = viewModelScope.launch(Dispatchers.IO) {
        val vels = deletedVehicles.value
        val exps = deletedExpenses.value
        vels.forEach { dao.deleteVehicle(it) }
        exps.forEach { dao.deleteExpense(it) }
    }

    // --- COPIA DE SEGURIDAD ---
    // Vive en el ViewModel: girar la pantalla o salir de Ajustes no corta una copia a medias
    private val _backup = MutableStateFlow<BackupState>(BackupState.Idle)
    val backup: StateFlow<BackupState> = _backup.asStateFlow()

    fun exportBackup(context: Context, target: Uri, password: String?) {
        val app = context.applicationContext
        if (_backup.value is BackupState.Working) return
        _backup.value = BackupState.Working("Preparando la copia…")
        viewModelScope.launch(Dispatchers.IO) {
            _backup.value = try {
                val out = app.contentResolver.openOutputStream(target, "wt") ?: throw java.io.IOException("Sin acceso")
                val report = out.use { BackupArchive.write(app, dao, it, password) }
                PrefsStore.put(app, PrefKeys.LAST_BACKUP, System.currentTimeMillis())
                BackupReminder.sync(app, dao.getAllVehiclesSync().isNotEmpty())
                BackupState.Exported(report)
            } catch (e: Exception) {
                e.printStackTrace()
                // Un archivo a medias parecería una copia buena
                runCatching { android.provider.DocumentsContract.deleteDocument(app.contentResolver, target) }
                BackupState.Failed("No se pudo guardar la copia")
            }
        }
    }

    /** Lee y comprueba una copia; los datos no se tocan hasta [restoreBackup]. */
    fun openBackup(context: Context, source: Uri, password: String? = null) {
        val app = context.applicationContext
        if (_backup.value is BackupState.Working) return
        _backup.value = BackupState.Working("Comprobando la copia…")
        viewModelScope.launch(Dispatchers.IO) {
            _backup.value = when (val r = BackupArchive.read(app, { app.contentResolver.openInputStream(source)!! }, password)) {
                is BackupArchive.Read.Ready -> BackupState.Ready(r.plan)
                BackupArchive.Read.NeedsPassword -> BackupState.NeedsPassword(source, false)
                BackupArchive.Read.WrongPassword -> BackupState.NeedsPassword(source, true)
                BackupArchive.Read.Invalid -> BackupState.Failed("El archivo está dañado o no es una copia de NextDrive")
            }
        }
    }

    fun restoreBackup(context: Context, plan: RestorePlan) {
        val app = context.applicationContext
        _backup.value = BackupState.Working("Restaurando…")
        viewModelScope.launch(Dispatchers.IO) {
            _backup.value = if (BackupArchive.apply(app, dao, plan)) BackupState.Restored else BackupState.Failed("No se pudo restaurar. Tus datos siguen como estaban.")
        }
    }

    fun closeBackup() {
        val s = _backup.value
        if (s is BackupState.Working) return
        if (s is BackupState.Ready) viewModelScope.launch(Dispatchers.IO) { s.plan.discard() }
        _backup.value = BackupState.Idle
    }

    // --- INTERVALOS PERSONALIZADOS ---
    fun getServiceIntervalsForVehicle(vehicleId: Long): Flow<List<ServiceInterval>> = once("s$vehicleId") { dao.getServiceIntervalsForVehicle(vehicleId) }
    fun saveServiceInterval(interval: ServiceInterval) = viewModelScope.launch(Dispatchers.IO) {
        if (interval.id == 0L) dao.insertServiceInterval(interval) else dao.updateServiceInterval(interval)
    }

    fun updateDocument(document: Document) = viewModelScope.launch(Dispatchers.IO) { dao.updateDocument(document) }
    fun addFolder(folder: DocumentFolder) = viewModelScope.launch(Dispatchers.IO) { dao.insertFolder(folder) }
    fun deleteFolder(folder: DocumentFolder) = viewModelScope.launch(Dispatchers.IO) { dao.deleteFolder(folder) }
    fun getFoldersForVehicle(vehicleId: Long): Flow<List<DocumentFolder>> = once("f$vehicleId") { dao.getFoldersForVehicle(vehicleId) }
    /**
     * Calcula la previsión de gasto por años.
     * @param selectedVehicleIds Set con los IDs de los coches a incluir. Si está vacío, incluye todos.
     */
    fun calculateForecast(expenses: List<Expense>, selectedVehicleIds: Set<Long>): List<YearForecast> {
        // 1. Filtrar por vehículos seleccionados (si hay alguno)
        val filteredExpenses = if (selectedVehicleIds.isNotEmpty()) {
            expenses.filter { it.vehicleId in selectedVehicleIds }
        } else {
            expenses
        }

        if (filteredExpenses.isEmpty()) return emptyList()

        // 2. Variables de tiempo actuales
        val calendar = java.util.Calendar.getInstance()
        val currentYear = calendar.get(java.util.Calendar.YEAR)
        val currentDayOfYear = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        val daysInYear = calendar.getActualMaximum(java.util.Calendar.DAY_OF_YEAR)
        val daysRemaining = daysInYear - currentDayOfYear

        // 3. Agrupar gastos por año
        val expensesByYear = filteredExpenses.groupBy {
            val cal = java.util.Calendar.getInstance()
            cal.timeInMillis = it.dateMillis
            cal.get(java.util.Calendar.YEAR)
        }

        // 4. Calcular el Gasto Medio Diario Histórico (para hacer la proyección)
        val firstExpenseDate = filteredExpenses.minOfOrNull { it.dateMillis } ?: System.currentTimeMillis()
        // Usamos un mínimo de 30 días para no falsear la media si el primer gasto fue ayer
        val daysSinceFirst = maxOf(30, ((System.currentTimeMillis() - firstExpenseDate) / (1000 * 60 * 60 * 24)).toInt())
        val totalHistoricalSpent = filteredExpenses.sumOf { it.totalCost }
        val historicalDailyAvg = totalHistoricalSpent / daysSinceFirst

        // 5. Construir los resultados año a año
        val results = mutableListOf<YearForecast>()
        val minYear = expensesByYear.keys.minOrNull() ?: currentYear

        for (year in minYear..currentYear) {
            val spentThisYear = expensesByYear[year]?.sumOf { it.totalCost } ?: 0.0

            if (year == currentYear) {
                // Proyección hasta fin de año: Media diaria * Días que faltan
                val projectedExtra = historicalDailyAvg * daysRemaining
                results.add(
                    YearForecast(
                        year = year,
                        actualSpent = spentThisYear,
                        projectedExtra = projectedExtra,
                        totalEstimated = spentThisYear + projectedExtra
                    )
                )
            } else {
                // Años pasados no tienen proyección extra
                results.add(
                    YearForecast(
                        year = year,
                        actualSpent = spentThisYear,
                        projectedExtra = 0.0,
                        totalEstimated = spentThisYear
                    )
                )
            }
        }

        // Devolvemos la lista ordenada del año más reciente al más antiguo
        return results.sortedByDescending { it.year }
    }
}


// Añade esta clase de datos fuera del ViewModel o al principio del archivo
data class YearForecast(
    val year: Int,
    val actualSpent: Double,
    val projectedExtra: Double,
    val totalEstimated: Double
)

class NextDriveViewModelFactory(private val dao: NextDriveDao) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NextDriveViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST") return NextDriveViewModel(dao) as T
        }
        throw IllegalArgumentException("Clase ViewModel desconocida")
    }
}

/** Devuelve [default] si [value] es nulo. Gson ignora la nulabilidad de Kotlin, así que hay que comprobarlo a mano. */
private fun <T : Any> orDefault(value: T?, default: T): T = value ?: default

/**
 * Valida y repara una copia antes de importarla. Gson crea los objetos sin pasar por el
 * constructor, así que un campo ausente llega como null aunque en Kotlin no sea nullable;
 * insertarlo rompía la base de datos. También descarta registros huérfanos (de un vehículo
 * que no está en la copia), que violarían las claves ajenas.
 * Devuelve null si el archivo no parece una copia de NextDrive.
 */
internal fun sanitizeBackup(b: DatabaseBackup): DatabaseBackup? {
    val rawVehicles: List<Vehicle?> = orDefault(b.vehicles, emptyList())
    val rawExpenses: List<Expense?> = orDefault(b.expenses, emptyList())
    val rawDocuments: List<Document?> = orDefault(b.documents, emptyList())
    if (rawVehicles.isEmpty() && rawExpenses.isEmpty() && rawDocuments.isEmpty()) {
        // Un JSON cualquiera ({} o de otra app) se lee como copia vacía: no borrar los datos por eso
        return null
    }
    val vehicles = rawVehicles.filterNotNull().filter { it.id > 0 }.map { v ->
        v.copy(model = orDefault(v.model, "Vehículo"), type = orDefault(v.type, "Turismo"))
    }
    val ids = vehicles.map { it.id }.toSet()
    val expenses = rawExpenses.filterNotNull().filter { it.vehicleId in ids }.map { e ->
        e.copy(
            title = orDefault(e.title, "Gasto"), category = orDefault(e.category, "Mantenimiento"),
            iconName = orDefault(e.iconName, "Herramientas")
        )
    }
    val folders = b.folders.orEmpty().filterNotNull().filter { it.vehicleId in ids }.map { f -> f.copy(name = orDefault(f.name, "Carpeta")) }
    val folderIds = folders.map { it.id }.toSet()
    val documents = rawDocuments.filterNotNull().filter { it.vehicleId in ids }.map { d ->
        d.copy(
            name = orDefault(d.name, "Documento"), uriString = orDefault(d.uriString, ""),
            mimeType = orDefault(d.mimeType, "application/octet-stream"),
            folderId = d.folderId?.takeIf { it in folderIds }
        )
    }
    val intervals = b.serviceIntervals.orEmpty().filterNotNull().filter { it.vehicleId in ids }.map { i -> i.copy(serviceName = orDefault(i.serviceName, "Otro servicio")) }
    val files = b.files?.filterNotNull()?.filter { f -> (f.entry as String?) != null }?.map { f -> f.copy(name = orDefault(f.name, "archivo")) }
    val settings = b.settings?.filter { (k, v) -> (k as String?) != null && (v as String?) != null }
    return DatabaseBackup(vehicles, expenses, documents, folders, intervals, b.backupVersion, b.createdAt, files, settings)
}
