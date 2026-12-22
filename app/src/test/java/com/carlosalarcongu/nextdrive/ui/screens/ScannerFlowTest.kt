package com.carlosalarcongu.nextdrive.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.awaitUntil
import com.carlosalarcongu.nextdrive.testutil.inMemoryDb
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.Calendar

/**
 * Escaneo de tickets de principio a fin: el usuario elige una foto, el lector la interpreta
 * y el formulario de repostaje queda relleno y se guarda. El OCR se sustituye por un lector
 * de prueba (la cámara y ML Kit no existen en el entorno de tests).
 */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(qualifiers = "w400dp-h1400dp")
class ScannerFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    /** FileProvider recuerda en estático la carpeta privada, y Robolectric estrena carpeta en cada test. */
    @Before fun forgetFolders() {
        val cache = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>
        cache.clear()
    }

    @Before fun setUp() { dao = inMemoryDb().nextDriveDao(); vm = NextDriveViewModel(dao); dao.insertVehicle(vehicle(1)) }

    private val ticketDate = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, -2); set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 30) }.timeInMillis
    private var scannedUri: Uri? = null

    private fun show(result: () -> ScanResult) = compose.setContent {
        NextDriveTheme(reduceMotion = true) {
            CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false)) {
                AddRepostajeScreen(1, null, vm, onNavigateBack = {}, scanner = { _, uri -> scannedUri = uri; result() })
            }
        }
    }

    /** Pulsa "Galería" y devuelve una foto como lo haría el selector de fotos del sistema. */
    private fun pickPhoto(uri: Uri = Uri.parse("content://media/external/images/media/42")) {
        compose.onNodeWithText("Galería").performClick()
        val shadow = shadowOf(compose.activity)
        val started = shadow.nextStartedActivityForResult
        shadow.receiveResult(started.intent, Activity.RESULT_OK, Intent().setData(uri))
        compose.waitForIdle()
    }

    @Test fun `un ticket leido rellena el formulario y se guarda con el ticket adjunto`() {
        show {
            ScanResult(
                ReceiptData(total = 56.28, liters = 35.42, pricePerLiter = 1.589, dateMillis = ticketDate, station = "Repsol", fuelProduct = "Gasolina 95 E5", fuelType = "Gasolina", consistent = true),
                savedImageUri = "content://com.carlosalarcongu.nextdrive.fileprovider/ticket_images/ticket_1.jpg"
            )
        }
        pickPhoto()
        compose.waitUntil(3000) { compose.onAllNodesWithText("cuadra con el total", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("content://media/external/images/media/42", scannedUri.toString())
        compose.onNodeWithText("Leídos 5 de 5 datos · litros × precio cuadra con el total").assertExists()
        compose.onNodeWithText("Repostaje Repsol · Gasolina 95 E5").assertExists()
        compose.onNodeWithText("56.28").assertExists()
        compose.onNodeWithText("35.42").assertExists()
        compose.onNodeWithText("1.589").assertExists()
        compose.onNodeWithContentDescription("Quitar adjunto").assertExists()

        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllExpensesSync().isNotEmpty() }
        val e = dao.getAllExpensesSync().single()
        assertEquals("Repostaje Repsol · Gasolina 95 E5", e.title)
        assertEquals(56.28, e.totalCost, 0.001)
        assertEquals(35.42, e.liters!!, 0.001)
        assertEquals(1.589, e.pricePerLiter!!, 0.0001)
        assertEquals("la fecha es la del ticket, no la de hoy", ticketDate, e.dateMillis)
        assertTrue(e.attachedDocumentsUris!!.contains("ticket_1.jpg"))
    }

    @Test fun `un dato calculado avisa para revisarlo`() {
        show { ScanResult(ReceiptData(total = 62.0, liters = 40.0, pricePerLiter = 1.55, station = "Galp", derivedField = "precio"), null) }
        pickPhoto()
        compose.waitUntil(3000) { compose.onAllNodesWithText("revísalo", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("el precio se ha calculado", substring = true).assertExists()
    }

    @Test fun `un ticket que no es de combustible solo rellena el importe`() {
        show { ScanResult(ReceiptData(total = 119.90, station = "Talleres Garcia"), null) }
        pickPhoto()
        compose.waitUntil(3000) { compose.onAllNodesWithText("No parece un ticket de combustible", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("119.90").assertExists()
        compose.onNodeWithContentDescription("Quitar adjunto").assertDoesNotExist()
    }

    @Test fun `una foto sin importes explica como repetirla y no toca el formulario`() {
        show { ScanResult(ReceiptData(), null) }
        pickPhoto()
        compose.waitUntil(3000) { compose.onAllNodesWithText("No se ha encontrado ningún importe", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Nombre (Ej: Repostaje Repsol)") and hasText("Repostaje")).assertExists()
    }

    @Test fun `un ticket ilegible queda adjunto y se guarda con el registro`() {
        val uri = "content://com.carlosalarcongu.nextdrive.fileprovider/ticket_images/ticket_9.jpg"
        show { ScanResult(ReceiptData(), uri) }
        pickPhoto()
        compose.waitUntil(3000) { compose.onAllNodesWithText("el ticket queda adjunto", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Quitar adjunto").assertExists()
        compose.onNodeWithText("20 €").performClick()
        compose.onNodeWithText("GUARDAR").performClick()
        awaitUntil { dao.getAllExpensesSync().singleOrNull()?.attachedDocumentsUris == uri }
    }

    @Test fun `un error al leer la imagen se muestra sin cerrar la app`() {
        show { throw IllegalStateException("imagen corrupta") }
        pickPhoto()
        compose.waitUntil(3000) { compose.onAllNodesWithText("No se ha podido leer la imagen.").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `cancelar el selector de fotos no hace nada`() {
        var called = false
        show { called = true; ScanResult(ReceiptData(total = 1.0), null) }
        compose.onNodeWithText("Galería").performClick()
        val shadow = shadowOf(compose.activity)
        shadow.receiveResult(shadow.nextStartedActivityForResult.intent, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()
        assertTrue(!called)
        compose.onNodeWithText("Leyendo el ticket…").assertDoesNotExist()
    }

    @Test fun `hacer foto abre la camara con un fichero propio`() {
        show { ScanResult(ReceiptData(total = 10.0), null) }
        compose.onNodeWithText("Hacer foto").performClick()
        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertEquals(android.provider.MediaStore.ACTION_IMAGE_CAPTURE, started.intent.action)
        val output = started.intent.getParcelableExtra<Uri>(android.provider.MediaStore.EXTRA_OUTPUT)
        assertTrue(output.toString().startsWith("content://com.carlosalarcongu.nextdrive.fileprovider/"))
    }
}
