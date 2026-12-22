package com.carlosalarcongu.nextdrive.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.Document
import com.carlosalarcongu.nextdrive.testutil.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.Locale

/** El registro de fotos: fechas, meses, y que ni se mezcla con los documentos ni se pierde en la copia. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@ConscryptMode(ConscryptMode.Mode.OFF)
class PhotoLogTest {
    private fun at(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m, d, 12, 0) }.timeInMillis

    @Test fun `se agrupan por meses, lo mas reciente primero`() {
        val l = listOf(at(2026, 4, 2), at(2026, 5, 1), at(2026, 4, 20)).mapIndexed { i, t -> PhotoLog.entry(1, "u$i", t) }
        assertEquals(listOf("Junio 2026" to listOf("u1"), "Mayo 2026" to listOf("u2", "u0")), PhotoLog.byMonth(l, Locale("es", "ES")).map { (m, p) -> m to p.map { it.uriString } })
    }

    @Test fun `la fecha de la foto manda si es creible`() {
        val now = at(2026, 5, 1)
        assertEquals(at(2025, 0, 15), PhotoLog.parseExif("2025:01:15 12:00:00", now))
        for (bad in listOf(null, "", "0000:00:00 00:00:00", "2030:01:01 10:00:00")) assertEquals(now, PhotoLog.parseExif(bad, now))
    }

    @Test fun `no salen entre los documentos y viajan en la copia de seguridad`() {
        val db = inMemoryDb(); val dao = db.nextDriveDao(); val vm = NextDriveViewModel(dao)
        dao.insertVehicle(vehicle(1)); val taken = at(2025, 0, 15)
        val file = PrivateFiles.newFile(appContext, "foto.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        dao.insertDocument(PhotoLog.entry(1, PrivateFiles.uriFor(appContext, file), taken)); dao.insertDocument(Document(vehicleId = 1, name = "Póliza", uriString = "", mimeType = "application/pdf"))
        runBlocking { assertEquals(listOf("Póliza"), vm.getDocumentsForVehicle(1).first().map { it.name }); assertEquals(1, vm.getPhotosForVehicle(1).first().size) }

        val zip = ByteArrayOutputStream().also { BackupArchive.write(appContext, dao, it, null) }.toByteArray()
        dao.deleteAllDocuments(); file.delete()
        val plan = (BackupArchive.read(appContext, { ByteArrayInputStream(zip) }, null) as BackupArchive.Read.Ready).plan
        assertTrue(BackupArchive.apply(appContext, dao, plan))
        val back = dao.getAllDocumentsSync().single(PhotoLog::isPhoto)
        assertEquals(taken, PhotoLog.takenAt(back)); assertArrayEquals(byteArrayOf(1, 2, 3), PrivateFiles.fileOf(appContext, back.uriString)!!.readBytes())
        db.close()
    }

    @Test fun `el ajuste antiguo de modo se reparte entre vista y tema`() {
        val sp = PrefsStore.prefs(appContext)
        sp.edit().clear().putString("viewMode", "RACING").commit(); PrefsStore.migrate(appContext)
        PrefsStore.load(appContext).let { assertTrue(it.isRacing); assertFalse(it.smartView) }; assertFalse(sp.contains("viewMode"))
        sp.edit().clear().putString("viewMode", "INTELIGENTE").commit(); PrefsStore.migrate(appContext)
        PrefsStore.load(appContext).let { assertTrue(it.smartView && it.garageView); assertFalse(it.isRacing) }
        sp.edit().clear().commit()
    }
}
