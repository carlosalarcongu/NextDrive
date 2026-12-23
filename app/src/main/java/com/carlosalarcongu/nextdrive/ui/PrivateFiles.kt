package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import java.io.File
import java.util.UUID

/**
 * Copias propias de los documentos y adjuntos. Al elegir un archivo se guarda primero su enlace; en cuanto el
 * registro está en la base de datos, [adopt] copia el archivo a la carpeta privada y cambia el enlace por la
 * copia, así que mover o borrar el original ya no lo hace desaparecer de la app.
 */
internal object PrivateFiles {
    const val DIR = "attachments"
    private const val ORPHAN_AGE_MS = 24 * 3600 * 1000L
    /** Enlaces que ya no se pueden leer: no se reintentan hasta volver a abrir la app. */
    private val unreadable = mutableSetOf<String>()

    private fun authority(context: Context) = "${context.packageName}.fileprovider"
    fun uriFor(context: Context, file: File): String = FileProvider.getUriForFile(context, authority(context), file).toString()

    /** El archivo privado al que apunta un enlace, o null si es de fuera de la app. */
    fun fileOf(context: Context, uriString: String): File? {
        val uri = Uri.parse(uriString)
        val file = when {
            uri.scheme == "file" -> File(uri.path ?: return null)
            uri.scheme == "content" && uri.authority == authority(context) -> {
                val parts = uri.pathSegments
                when (parts.firstOrNull()) {
                    DIR -> File(File(context.filesDir, DIR), parts.drop(1).joinToString("/"))
                    "ticket_images" -> File(File(context.filesDir, "tickets"), parts.drop(1).joinToString("/"))
                    else -> return null
                }
            }
            else -> return null
        }.canonicalFile
        return file.takeIf { it.path.startsWith(context.filesDir.canonicalPath + File.separator) }
    }

    /** Nombre de archivo sin caracteres problemáticos (la coma separa adjuntos en la base de datos) y con extensión. */
    fun safeName(name: String, mime: String?): String {
        val clean = name.substringAfterLast('/').map { if (it.isLetterOrDigit() || it in "._- ") it else '_' }.joinToString("").trim(' ', '.').ifBlank { "archivo" }
        val ext = clean.substringAfterLast('.', "").takeIf { it.length in 1..5 }
        val wanted = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        return if (ext != null) clean.substringBeforeLast('.').take(60) + "." + ext else clean.take(60) + (wanted?.let { ".$it" } ?: "")
    }

    /** Archivo nuevo con nombre irrepetible en la carpeta de adjuntos. */
    fun newFile(context: Context, name: String): File =
        File(File(context.filesDir, DIR).apply { mkdirs() }, UUID.randomUUID().toString().take(13) + "_" + name)

    /** Copia un archivo de fuera a la carpeta privada. Null si no se puede leer; nunca deja copias a medias. */
    fun keep(context: Context, source: Uri): String? {
        val resolver = context.contentResolver
        val mime = runCatching { resolver.getType(source) }.getOrNull()
        val name = runCatching {
            resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: source.lastPathSegment ?: "archivo"
        val target = newFile(context, safeName(name, mime))
        return runCatching {
            resolver.openInputStream(source)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
            uriFor(context, target)
        }.onFailure { target.delete() }.getOrNull()
    }

    private fun isExternal(context: Context, uri: String) = uri.startsWith("content://") && Uri.parse(uri).authority != authority(context)

    /** Trae a la app todos los archivos enlazados de fuera que aún se puedan leer. [retry] vuelve a probar los que fallaron. Devuelve cuántos ha copiado. */
    @Synchronized
    fun adopt(context: Context, dao: NextDriveDao, retry: Boolean = false): Int {
        if (retry) unreadable.clear()
        var copied = 0
        fun bring(uri: String): String? {
            if (!isExternal(context, uri) || uri in unreadable) return null
            return keep(context, Uri.parse(uri)).also { if (it == null) unreadable += uri else copied++ }
        }
        // Se actualiza solo si el enlace sigue siendo el mismo: así no se pisa una edición hecha mientras se copiaba
        fun discard(uris: List<String>) = uris.forEach { fileOf(context, it)?.delete() }
        dao.getAllDocumentsSync().forEach { d ->
            bring(d.uriString)?.let { if (dao.replaceDocumentUri(d.id, d.uriString, it) == 0) discard(listOf(it)) }
        }
        dao.getAllExpensesWithTrashSync().forEach { e ->
            val old = e.attachedDocumentsUris ?: return@forEach
            val fresh = mutableListOf<String>()
            val new = old.split(",").filter { it.isNotBlank() }.joinToString(",") { u -> bring(u)?.also { fresh += it } ?: u }
            if (fresh.isNotEmpty() && dao.replaceExpenseAttachments(e.id, old, new) == 0) discard(fresh)
        }
        return copied
    }

    /** Todos los enlaces que usa la base de datos, papelera incluida. */
    fun references(dao: NextDriveDao): Set<String> =
        (dao.getAllDocumentsSync().map { it.uriString } + dao.getAllExpensesWithTrashSync().flatMap { it.attachedDocumentsUris?.split(",").orEmpty() } + dao.getAllVehiclesSync().flatMap { listOfNotNull(it.imageUri) + CornerPhotos.parse(it.cornerPhotos).photos.values })
            .filter { it.isNotBlank() }.toSet()

    /** Al abrir la app: suelta los permisos de archivos ya copiados y borra copias que ningún registro usa. */
    @Synchronized
    fun tidy(context: Context, dao: NextDriveDao, now: Long = System.currentTimeMillis()) {
        unreadable.clear()
        val files = listOf(DIR, "tickets").flatMap { File(context.filesDir, it).listFiles()?.toList().orEmpty() }
        if (dao.getAllVehiclesSync().isEmpty()) return // base vacía: ante la duda no se borra nada
        val refs = references(dao)
        val used = refs.mapNotNull { fileOf(context, it)?.path }.toSet()
        files.filter { it.isFile && now - it.lastModified() > ORPHAN_AGE_MS && it.canonicalPath !in used }.forEach { it.delete() }
        runCatching {
            context.contentResolver.persistedUriPermissions.filter { it.uri.toString() !in refs }
                .forEach { context.contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }
}
