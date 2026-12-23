package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.*
import com.carlosalarcongu.nextdrive.testutil.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Copia completa (con y sin contraseña) y copias propias de los archivos adjuntos. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class BackupArchiveTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: AppDatabase
    private lateinit var dao: NextDriveDao

    @Before fun setUp() {
        // FileProvider recuerda en estático la carpeta privada, y Robolectric estrena carpeta en cada test
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        db = inMemoryDb(); dao = db.nextDriveDao()
    }
    @After fun tearDown() { db.close() }

    private fun own(name: String, bytes: ByteArray) = PrivateFiles.uriFor(context, PrivateFiles.newFile(context, name).apply { writeBytes(bytes) })
    private fun bytes(uri: String) = PrivateFiles.fileOf(context, uri)!!.readBytes()
    private val pdf = ByteArray(3_000_000) { (it * 31 % 251).toByte() } // más de un bloque de cifrado
    private val jpg = "foto".toByteArray(); private val ticket = "ticket".toByteArray()

    private fun fill() {
        val photo = File(context.filesDir, "vehicle_image_1.jpg").apply { writeBytes(jpg) }
        dao.insertVehicle(vehicle(1, "León").copy(imageUri = Uri.fromFile(photo).toString()))
        dao.insertFolder(DocumentFolder(4, 1, "Seguro"))
        dao.insertDocument(Document(7, 1, 4, "Póliza", own("poliza.pdf", pdf), "application/pdf"))
        val t = own("ticket.jpg", ticket)
        dao.insertExpense(expense(10, 1, cost = 80.0).copy(attachedDocumentsUris = "$t,content://otra.app/perdido"))
        dao.insertExpense(expense(11, 1, cost = 5.0).copy(isDeleted = true, attachedDocumentsUris = t))
        PrefsStore.put(context, PrefKeys.OWNER_NAME, "Alfonso"); PrefsStore.put(context, PrefKeys.RADAR_RADIUS, 25)
    }

    private fun export(password: String?): ByteArray = ByteArrayOutputStream().also { report = BackupArchive.write(context, dao, it, password) }.toByteArray()
    private lateinit var report: ExportReport
    private fun read(data: ByteArray, password: String? = null) = BackupArchive.read(context, { data.inputStream() }, password)

    private fun wipe() {
        dao.deleteAllDocuments(); dao.deleteAllVehicles(); context.filesDir.listFiles()!!.forEach { it.deleteRecursively() }
        PrefsStore.prefs(context).edit().clear().commit()
    }

    private fun assertRestored() {
        assertEquals("León", dao.getAllVehiclesSync().single().model)
        assertArrayEquals(jpg, File(Uri.parse(dao.getAllVehiclesSync().single().imageUri).path!!).readBytes())
        val doc = dao.getAllDocumentsSync().single()
        assertEquals(4L, doc.folderId); assertEquals("application/pdf", doc.mimeType); assertArrayEquals(pdf, bytes(doc.uriString))
        assertTrue(doc.uriString.endsWith(".pdf"))
        val all = dao.getAllExpensesWithTrashSync()
        assertEquals("La papelera también viaja", setOf(10L to false, 11L to true), all.map { it.id to it.isDeleted }.toSet())
        val uris = all.first { it.id == 10L }.attachedDocumentsUris!!.split(",")
        assertArrayEquals(ticket, bytes(uris[0])); assertEquals("content://otra.app/perdido", uris[1])
        assertEquals("Alfonso", PrefsStore.load(context).ownerName); assertEquals(25, PrefsStore.load(context).radarRadiusKm)
    }

    @Test fun `la copia sin contraseña recupera todo en un movil vacio`() {
        fill(); val zip = export(null)
        assertEquals("La foto, el PDF y un ticket (compartido por dos gastos)", ExportReport(files = 3, missing = 1), report)
        wipe()
        val plan = (read(zip) as BackupArchive.Read.Ready).plan
        assertEquals(listOf(1, 1, 3), listOf(plan.vehicles, plan.expenses, plan.files)); assertTrue(plan.complete)
        assertTrue("Comprobar una copia no toca los datos", dao.getAllVehiclesSync().isEmpty())
        assertTrue(BackupArchive.apply(context, dao, plan)); assertRestored()
    }

    @Test fun `las cuatro fotos de las esquinas viajan en la copia y no se limpian`() {
        val uris = Corner.entries.associate { it.name to own("esquina_${it.name}.jpg", it.name.toByteArray()) }
        dao.insertVehicle(vehicle(1, "León").copy(cornerPhotos = CornerPhotos(uris).toJson(), purchaseYear = 2021))
        val data = export(null); wipe(); assertTrue(BackupArchive.apply(context, dao, (read(data) as BackupArchive.Read.Ready).plan))
        val v = dao.getAllVehiclesSync().single(); val back = CornerPhotos.parse(v.cornerPhotos).photos
        assertEquals(2021, v.purchaseYear); assertEquals(Corner.entries.map { it.name }.toSet(), back.keys)
        back.forEach { (c, uri) -> assertEquals(c, String(bytes(uri))) }
    }

    @Test fun `con contraseña va cifrada y solo se abre con ella`() {
        fill(); val data = export("caña de ñandú")
        assertFalse(String(data, Charsets.ISO_8859_1).contains("datos.json"))
        wipe()
        assertEquals(BackupArchive.Read.NeedsPassword, read(data))
        assertEquals(BackupArchive.Read.WrongPassword, read(data, "otra cosa"))
        assertTrue(BackupArchive.apply(context, dao, (read(data, "caña de ñandú") as BackupArchive.Read.Ready).plan)); assertRestored()
    }

    @Test fun `una copia cortada o tocada se rechaza y los datos siguen igual`() {
        fill(); val plain = export(null); val sealed = export("contraseña")
        assertEquals(BackupArchive.Read.Invalid, read(plain.copyOf(plain.size / 2)))
        assertEquals(BackupArchive.Read.Invalid, read(sealed.copyOf(sealed.size - 1), "contraseña"))
        assertEquals("Dañada desde el principio, pero la contraseña es buena", BackupArchive.Read.Invalid, read(sealed.copyOf(500), "contraseña"))
        assertEquals(BackupArchive.Read.Invalid, read(sealed.clone().also { it[it.size - 5] = (it[it.size - 5] + 1).toByte() }, "contraseña"))
        assertEquals(BackupArchive.Read.Invalid, read("cualquier cosa".toByteArray())); assertEquals(BackupArchive.Read.Invalid, read(ByteArray(0)))
        assertRestored()
    }

    @Test fun `el cifrado respeta los limites de bloque y detecta un final falso`() {
        val block = 1 shl 20
        for (size in listOf(0, 1, block - 1, block, block + 1, 2 * block)) {
            val clear = ByteArray(size) { (it % 127).toByte() }; val out = ByteArrayOutputStream()
            BackupCrypto.encrypt(out, "clave larga").use { it.write(clear) }
            assertArrayEquals("tamaño $size", clear, BackupCrypto.decrypt(out.toByteArray().inputStream(), "clave larga").use { it.readBytes() })
            // Quitar justo el último bloque deja bloques válidos, pero ninguno marcado como final
            if (size == 2 * block) assertThrows(IOException::class.java) { BackupCrypto.decrypt(out.toByteArray().copyOf(36 + 16 + block + 16).inputStream(), "clave larga").use { it.readBytes() } }
        }
    }

    @Test fun `ajustes desconocidos o del tipo equivocado no entran`() {
        BackupSettings.write(context, mapOf(PrefKeys.LIQUID_GLASS to "s:hola", PrefKeys.RADAR_RADIUS to "i:veinte", "raro" to "s:x", PrefKeys.OWNER_NAME to "s:Ana"))
        assertEquals("Ana", PrefsStore.load(context).ownerName); assertEquals(setOf(PrefKeys.OWNER_NAME), PrefsStore.prefs(context).all.keys)
    }

    @Test fun `los archivos de fuera se copian a la app y sobreviven al original`() {
        val doc = Uri.parse("content://descargas/doc/1"); val att = Uri.parse("content://descargas/doc/2")
        val resolver = shadowOf(context.contentResolver)
        resolver.registerInputStreamSupplier(doc) { pdf.inputStream() }; resolver.registerInputStreamSupplier(att) { ticket.inputStream() }
        dao.insertVehicle(vehicle(1)); dao.insertDocument(Document(1, 1, null, "ITV", doc.toString(), "application/pdf"))
        dao.insertExpense(expense(10, 1).copy(attachedDocumentsUris = "$att,content://descargas/borrado"))
        assertEquals(2, PrivateFiles.adopt(context, dao))
        assertArrayEquals(pdf, bytes(dao.getAllDocumentsSync().single().uriString))
        val uris = dao.getAllExpensesSync().single().attachedDocumentsUris!!.split(",")
        assertArrayEquals(ticket, bytes(uris[0])); assertEquals("El que no se puede leer conserva su enlace", "content://descargas/borrado", uris[1])
        assertEquals("Una segunda pasada no copia nada", 0, PrivateFiles.adopt(context, dao))
        assertEquals("Sin copias a medias", 2, File(context.filesDir, PrivateFiles.DIR).list()!!.size)
    }

    @Test fun `la limpieza borra solo copias viejas que nadie usa`() {
        fill(); val old = System.currentTimeMillis() - 48 * 3600_000L
        val orphan = PrivateFiles.fileOf(context, own("huerfano.pdf", jpg))!!; val recent = PrivateFiles.fileOf(context, own("sin_guardar.pdf", jpg))!!
        File(context.filesDir, PrivateFiles.DIR).listFiles()!!.filter { it.canonicalPath != recent.canonicalPath }.forEach { it.setLastModified(old) }
        PrivateFiles.tidy(context, dao)
        assertFalse(orphan.exists()); assertTrue("Puede ser de un formulario abierto", recent.exists())
        assertRestored() // incluido el ticket que solo usa la papelera
        dao.deleteAllDocuments(); dao.deleteAllVehicles(); PrivateFiles.tidy(context, dao)
        assertTrue("Con la base vacía no se borra nada", File(context.filesDir, PrivateFiles.DIR).list()!!.size >= 3)
    }

    @Test fun `un enlace no puede salirse de la carpeta privada`() {
        assertNull(PrivateFiles.fileOf(context, "file:///etc/passwd"))
        assertNull(PrivateFiles.fileOf(context, "file://${context.filesDir}/../databases/x"))
        assertEquals("a_b_c.pdf", PrivateFiles.safeName("../x/a,b;c.pdf", "application/pdf"))
    }

    @Test fun `el aviso de copia salta en el futuro y una vez por semana si va con retraso`() {
        val day = 24 * 3600_000L; val now = ReminderAlarms.triggerAt(1_790_000_000_000L) + 1
        assertEquals(ReminderAlarms.triggerAt(now + 20 * day), BackupReminder.nextAt(now - 10 * day, 30, now))
        val late = BackupReminder.nextAt(now - 200 * day, 30, now)
        assertTrue(late > now && late <= now + 8 * day)
    }
}
