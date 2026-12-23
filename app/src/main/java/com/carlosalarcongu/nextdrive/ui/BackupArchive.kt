package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.net.Uri
import com.carlosalarcongu.nextdrive.data.*
import com.google.gson.Gson
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class DatabaseBackup(
    val vehicles: List<Vehicle>,
    val expenses: List<Expense>,
    val documents: List<Document>,
    // Añadidos en la versión 2.0: las copias antiguas no los traen y se importan igual
    val folders: List<DocumentFolder>? = null,
    val serviceIntervals: List<ServiceInterval>? = null,
    val backupVersion: Int = 2,
    // Desde la versión 3 la copia es un ZIP con los archivos dentro
    val createdAt: Long? = null,
    val files: List<BackupFile>? = null,
    val settings: Map<String, String>? = null
)

/** Un archivo dentro del ZIP: [entry] es su ruta y [name] el nombre con que se guardará al restaurar. */
data class BackupFile(val entry: String, val name: String, val photo: Boolean = false)

/** Una copia ya leída y comprobada, lista para sustituir los datos. [staging] guarda sus archivos hasta entonces. */
class RestorePlan internal constructor(internal val data: DatabaseBackup, internal val staging: File) {
    val createdAt: Long? = data.createdAt
    val vehicles = data.vehicles.count { !it.isDeleted }
    val expenses = data.expenses.count { !it.isDeleted }
    val files = data.files.orEmpty().size
    /** Las copias antiguas (JSON) solo traen los registros. */
    val complete = data.files != null
    fun discard() { staging.deleteRecursively() }
}

data class ExportReport(val files: Int, val missing: Int)

/** Copia de seguridad completa: `datos.json` y todos los archivos, en un ZIP normal o cifrado. */
internal object BackupArchive {
    const val VERSION = 3
    private const val DATA = "datos.json"
    private const val SCHEME = "copia:"
    private val gson = Gson()

    fun snapshot(dao: NextDriveDao) = DatabaseBackup(
        dao.getAllVehiclesSync(), dao.getAllExpensesWithTrashSync(), dao.getAllDocumentsSync(), dao.getAllFoldersSync(), dao.getAllServiceIntervalsSync(), VERSION
    )

    private fun DatabaseBackup.mapUris(photo: (String) -> String, other: (String) -> String) = copy(
        vehicles = vehicles.map { v -> v.copy(imageUri = v.imageUri?.takeIf { it.isNotBlank() }?.let(photo), cornerPhotos = CornerPhotos.parse(v.cornerPhotos).map(photo).toJson()) },
        expenses = expenses.map { e -> e.copy(attachedDocumentsUris = e.attachedDocumentsUris?.split(",")?.filter { it.isNotBlank() }?.joinToString(",", transform = other)?.ifBlank { null }) },
        documents = documents.map { d -> d.copy(uriString = if (d.uriString.isBlank()) "" else other(d.uriString)) }
    )

    /** Solo copias propias: un archivo de fuera (o de la nube) puede fallar a media lectura y estropear la copia entera. */
    private fun own(context: Context, uri: String): File? = PrivateFiles.fileOf(context, uri)?.takeIf { it.isFile && it.canRead() }

    // ------------------------------------------------------------------ exportar

    fun write(context: Context, dao: NextDriveDao, target: OutputStream, password: String?, now: Long = System.currentTimeMillis()): ExportReport {
        PrivateFiles.adopt(context, dao, retry = true)
        val raw = snapshot(dao)
        val sources = LinkedHashMap<String, BackupFile>() // enlace -> archivo de la copia
        val missing = mutableSetOf<String>()
        fun register(uri: String, photo: Boolean): String {
            if (uri in missing) return uri
            val known = sources[uri]
            if (known == null) {
                if (own(context, uri) == null) { missing += uri; return uri }
                val mime = runCatching { context.contentResolver.getType(Uri.parse(uri)) }.getOrNull()
                // Nuestras copias empiezan por 13 caracteres al azar: fuera, para que el nombre no crezca en cada copia
                val base = (Uri.parse(uri).lastPathSegment ?: "archivo").replace(Regex("^[0-9a-f]{8}-[0-9a-f]{4}_"), "")
                val name = PrivateFiles.safeName(base, mime)
                sources[uri] = BackupFile("archivos/${sources.size + 1}_$name", name, photo)
            }
            return SCHEME + sources.getValue(uri).entry
        }
        val data = raw.mapUris({ register(it, true) }, { register(it, false) })
            .copy(createdAt = now, files = sources.values.toList(), settings = BackupSettings.read(context))
        val out = target.buffered().let { if (password.isNullOrEmpty()) it else BackupCrypto.encrypt(it, password) }
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(DATA)); zip.write(gson.toJson(data).toByteArray()); zip.closeEntry()
            sources.forEach { (uri, f) ->
                // Las fotos y los PDF ya van comprimidos
                zip.setLevel(1)
                zip.putNextEntry(ZipEntry(f.entry))
                (own(context, uri) ?: throw IOException("No se puede leer ${f.name}")).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return ExportReport(sources.size, missing.size)
    }

    // ------------------------------------------------------------------ restaurar

    sealed interface Read {
        class Ready(val plan: RestorePlan) : Read
        data object NeedsPassword : Read
        data object WrongPassword : Read
        data object Invalid : Read
    }

    private fun stagingRoot(context: Context) = File(context.cacheDir, "restaurar")

    /** Lee y comprueba la copia entera sin tocar los datos actuales. Admite ZIP, ZIP cifrado y los JSON antiguos. */
    fun read(context: Context, open: () -> InputStream, password: String?): Read {
        val staging = File(stagingRoot(context).apply { deleteRecursively() }, System.nanoTime().toString()).apply { mkdirs() }
        val result = try {
            val input = PushbackInputStream(open().buffered(), BackupCrypto.MAGIC.size)
            input.use {
                val head = ByteArray(BackupCrypto.MAGIC.size); var n = 0
                while (n < head.size) { val r = it.read(head, n, head.size - n); if (r < 0) break; n += r }
                it.unread(head, 0, n)
                when {
                    n == head.size && head.contentEquals(BackupCrypto.MAGIC) ->
                        if (password.isNullOrEmpty()) Read.NeedsPassword else BackupCrypto.decrypt(it, password).use { plain -> readZip(plain, staging) }
                    n > 1 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() -> readZip(it, staging)
                    else -> readJson(it.readBytes().toString(Charsets.UTF_8))?.let { d -> Read.Ready(RestorePlan(d.copy(files = null, settings = null), staging)) } ?: Read.Invalid
                }
            }
        } catch (e: WrongPasswordException) { Read.WrongPassword } catch (e: Exception) { e.printStackTrace(); Read.Invalid }
        if (result !is Read.Ready) staging.deleteRecursively()
        return result
    }

    fun readJson(json: String): DatabaseBackup? = runCatching { gson.fromJson(json, DatabaseBackup::class.java) }.getOrNull()?.let { raw ->
        sanitizeBackup(raw)?.let { d ->
            // Antes de la versión 3, los eléctricos apuntaban los kWh en el campo de los litros
            if (raw.backupVersion < VERSION) d.copy(expenses = Charging.markOld(d.vehicles, d.expenses)) else d
        }
    }

    private fun readZip(input: InputStream, staging: File): Read {
        val zip = ZipInputStream(input)
        if (zip.nextEntry?.name != DATA) return Read.Invalid
        val data = readJson(zip.readBytes().toString(Charsets.UTF_8)) ?: return Read.Invalid
        // Solo se extraen los archivos que la copia declara, y con un nombre puesto por la app
        val wanted = data.files.orEmpty().mapIndexed { i, f -> f.entry to File(staging, i.toString()) }.toMap()
        val seen = mutableSetOf<String>()
        while (true) {
            val e = zip.nextEntry ?: break
            val target = wanted[e.name] ?: continue
            target.outputStream().use { zip.copyTo(it) }
            seen += e.name
        }
        while (input.read() >= 0) { /* en una copia cifrada, llegar al final comprueba que no está cortada */ }
        return if (seen.containsAll(wanted.keys)) Read.Ready(RestorePlan(data.copy(files = data.files.orEmpty()), staging)) else Read.Invalid
    }

    /** Sustituye los datos por los de la copia. Si algo falla, todo queda como estaba. */
    fun apply(context: Context, dao: NextDriveDao, plan: RestorePlan): Boolean {
        val placed = mutableMapOf<String, String>(); val created = mutableListOf<File>()
        return try {
            plan.data.files.orEmpty().forEachIndexed { i, f ->
                val name = PrivateFiles.safeName(f.name, null)
                val target = if (f.photo) File(File(context.filesDir, "vehicles").apply { mkdirs() }, "copia_${System.nanoTime()}_$name") else PrivateFiles.newFile(context, name)
                created += target
                val staged = File(plan.staging, i.toString())
                if (!staged.renameTo(target)) staged.copyTo(target)
                placed[SCHEME + f.entry] = if (f.photo) Uri.fromFile(target).toString() else PrivateFiles.uriFor(context, target)
            }
            val d = plan.data.mapUris({ placed[it] ?: it }, { placed[it] ?: it })
            dao.replaceAllData(d.vehicles, d.expenses, d.documents, d.folders.orEmpty(), d.serviceIntervals.orEmpty())
            BackupSettings.write(context, plan.data.settings.orEmpty())
            true
        } catch (e: Exception) {
            e.printStackTrace(); created.forEach { it.delete() }; false
        } finally { plan.discard() }
    }
}

/** Los ajustes que viajan con la copia, como texto con su tipo delante ("b:true"). */
internal object BackupSettings {
    private val bools = setOf(
        PrefKeys.HIGH_CONTRAST, PrefKeys.REDUCE_MOTION, PrefKeys.LIQUID_GLASS, PrefKeys.BOLD_TEXT, PrefKeys.USE_VIBRATION,
        PrefKeys.SOUND_ENABLED, PrefKeys.SHOW_FUEL_CONTROLS, PrefKeys.RADAR_SOUND, PrefKeys.GARAGE_NAMES, PrefKeys.GARAGE_NUMBERS, PrefKeys.GARAGE_RECENTS,
        PrefKeys.GARAGE_VIEW, PrefKeys.SMART_VIEW, PrefKeys.START_SMART, PrefKeys.GARAGE_SIMPLE
    )
    private val ints = setOf(PrefKeys.SOUND_VOLUME, PrefKeys.RADAR_RADIUS, PrefKeys.BACKUP_REMINDER)
    private val texts = setOf(
        PrefKeys.UNIT_DIST, PrefKeys.UNIT_CURR, PrefKeys.UNIT_VOL, PrefKeys.DATE_FORMAT, PrefKeys.THEME, PrefKeys.PALETTE, PrefKeys.FONT_SIZE,
        PrefKeys.CARD_STYLE, PrefKeys.LANGUAGE, PrefKeys.OWNER_NAME, PrefKeys.HISTORY_VIEW, PrefKeys.PARKING_ANIM, PrefKeys.VIBRATION_INTENSITY,
        PrefKeys.DASHBOARD_ORDER, PrefKeys.DEFAULT_FUEL, PrefKeys.GARAGE_THEME, PrefKeys.GARAGE_LIGHT, PrefKeys.GARAGE_FLOOR, PrefKeys.GARAGE_ORDER, PrefKeys.HOLO_STYLE
    )

    fun read(context: Context): Map<String, String> = PrefsStore.prefs(context).all.mapNotNull { (k, v) ->
        when { k in bools && v is Boolean -> k to "b:$v"; k in ints && v is Int -> k to "i:$v"; k in texts && v is String -> k to "s:$v"; else -> null }
    }.toMap()

    /** Solo se aceptan ajustes conocidos y del tipo correcto: uno equivocado impediría abrir la app. */
    fun write(context: Context, values: Map<String, String>) = values.forEach { (k, v) ->
        val value: Any? = when { k in bools -> v.removePrefix("b:").toBooleanStrictOrNull(); k in ints -> v.removePrefix("i:").toIntOrNull()?.coerceIn(0, 365); k in texts -> v.removePrefix("s:"); else -> null }
        if (value != null) PrefsStore.put(context, k, value)
    }
}

/** Aviso periódico para hacer la copia. */
object BackupReminder {
    private const val CODE = 499_999
    private const val DAY = 24 * 3600 * 1000L

    /** Primer aviso a los [days] días de la última copia; si ya ha pasado, uno por semana. */
    fun nextAt(last: Long, days: Int, now: Long): Long {
        var at = ReminderAlarms.triggerAt(last + days * DAY)
        while (at <= now) at = ReminderAlarms.triggerAt(at + 7 * DAY)
        return at
    }

    fun sync(context: Context, hasVehicles: Boolean, now: Long = System.currentTimeMillis()) {
        val sp = PrefsStore.prefs(context)
        val days = PrefsStore.load(sp).backupReminderDays
        if (days == 0 || !hasVehicles) {
            val intent = android.content.Intent(context, ReminderReceiver::class.java)
            val flags = android.app.PendingIntent.FLAG_NO_CREATE or android.app.PendingIntent.FLAG_IMMUTABLE
            android.app.PendingIntent.getBroadcast(context, CODE, intent, flags)?.let { (context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).cancel(it); it.cancel() }
            return
        }
        // Sin ninguna copia todavía, se cuenta desde la primera vez que hubo algo que guardar
        val last = sp.getLong(PrefKeys.LAST_BACKUP, 0L).takeIf { it > 0 } ?: sp.getLong(PrefKeys.BACKUP_SINCE, 0L).takeIf { it > 0 } ?: now.also { PrefsStore.put(context, PrefKeys.BACKUP_SINCE, it) }
        scheduleNotification(context, nextAt(last, days, now), "Haz una copia de seguridad", "Guarda tus vehículos, gastos y papeles en Ajustes > Datos y privacidad.", CODE)
    }
}
