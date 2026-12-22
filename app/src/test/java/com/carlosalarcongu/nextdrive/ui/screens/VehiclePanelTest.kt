package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.Document
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.testutil.*
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.NextDriveTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Calendar
import java.util.Locale

/** Panel de un vehículo: menú de añadir, historial en sus cuatro formas, documentos en grande y tickets. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h820dp")
class VehiclePanelTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var db: AppDatabase
    private lateinit var dao: NextDriveDao
    private lateinit var vm: NextDriveViewModel

    @Before fun setUp() { Locale.setDefault(Locale("es", "ES")); db = inMemoryDb(); dao = db.nextDriveDao(); vm = NextDriveViewModel(dao)
        // Robolectric busca las clases de java.nio desde el primer hilo que decodifica: si es uno de corrutinas, cae la JVM
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(File(Uri.parse(ticket("calentar")).path!!)))
    }
    // La base en memoria no se cierra: la pantalla aún puede tener consultas en curso y se descarta sola

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        NextDriveTheme(reduceMotion = true, liquidGlass = false) { CompositionLocalProvider(LocalUserPrefs provides UserPrefs(useVibration = false, reduceMotion = true)) { content() } }
    }

    private fun screenshot(name: String) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory } ?: return
        val view = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).first().window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888); view.draw(Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Un "ticket" de prueba guardado como imagen. */
    private fun ticket(name: String = "ticket"): String {
        val bmp = Bitmap.createBitmap(300, 420, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply { drawColor(android.graphics.Color.WHITE); repeat(9) { drawRect(30f, 40f + it * 38, 180f + it * 9, 54f + it * 38, Paint().apply { color = android.graphics.Color.DKGRAY }) } }
        val f = File(appContext.filesDir, "$name.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return Uri.fromFile(f).toString()
    }

    private fun day(d: Int, month: Int = Calendar.MAY) = Calendar.getInstance().apply { clear(); set(2026, month, d, 12, 0) }.timeInMillis
    private fun seed(ticket: String? = null) {
        dao.insertVehicle(vehicle(1, model = "Prius+", brand = "Toyota", colorHex = "#1565C0").copy(year = 2010, licensePlate = "1234ABC", horsepower = 136, currentKm = 184_300))
        fun e(id: Long, icon: String, title: String, cat: String, cost: Double, d: Int, m: Int = Calendar.MAY, km: Int? = null, l: Double? = null) =
            dao.insertExpense(Expense(id = id, vehicleId = 1, title = title, dateMillis = day(d, m), totalCost = cost, category = cat, iconName = icon, registeredKm = km, liters = l, attachedDocumentsUris = ticket.takeIf { id == 1L }))
        e(1, "Gasolinera", "Repostaje Repsol", "Repostaje", 58.4, 4, km = 183_100, l = 38.0); e(2, "Gasolinera", "Repostaje BP", "Repostaje", 61.2, 21, km = 183_900, l = 40.0)
        e(3, "Reparación", "Embrague", "Mantenimiento", 640.0, 12); e(4, "Revisión", "Aceite y filtros", "Mantenimiento", 145.0, 12)
        e(5, "ITV", "ITV", "Trámites", 42.0, 8, Calendar.APRIL); e(6, "Gasolinera", "Repostaje Cepsa", "Repostaje", 49.9, 2, Calendar.APRIL, 182_400, 33.0)
    }

    private fun dashboard(onAdd: (String?) -> Unit = {}, onEdit: (Long) -> Unit = {}) {
        show { VehicleDashboardScreen(1, vm, {}, {}, {}, { _, k -> onAdd(k) }, { _, _, id -> onEdit(id) }, {}, {}, {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Añadir").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Este mes").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `el panel ensena el coche, sus acciones y un resumen`() {
        seed(); dashboard()
        compose.onNodeWithText("Toyota Prius+").assertExists(); compose.onNodeWithText("1234ABC · 2010 · Gasolina · 136 CV").assertExists()
        listOf("Repostar", "Kilómetros", "Aparcar", "Papeles", "Consumo medio").forEach { compose.onNodeWithText(it).assertExists() }
        screenshot("panel")
    }

    @Test fun `el menu de anadir ofrece todos los tipos y lleva al elegido`() {
        seed(); var picked: String? = null; dashboard(onAdd = { picked = it })
        compose.onNodeWithText("Añadir").performClick()
        compose.onNodeWithText("¿Qué quieres apuntar?").assertIsDisplayed()
        InterventionKind.selectable.filter { it != InterventionKind.ITV }.forEach { k -> compose.onAllNodesWithText(k.label).onLast().assertExists() }
        screenshot("menu")
        compose.onNodeWithText("Avería").performScrollTo().performClick()
        assertEquals(InterventionKind.AVERIA.key, picked)
        compose.onNodeWithText("¿Qué quieres apuntar?").assertDoesNotExist()
    }

    @Test fun `los kilometros se suman de un toque`() {
        seed(); dashboard()
        compose.onNodeWithText("Kilómetros").performClick()
        compose.onNodeWithText("+100").performClick(); compose.onNodeWithText("+50").performClick()
        compose.onNodeWithText("Guardar").performClick()
        awaitUntil { dao.getAllVehiclesSync().single().currentKm == 184_450 }
    }

    // ------------------------------------------------------------------ Historial

    private fun history(view: HistoryView, onOpen: (Long) -> Unit = {}) {
        seed(); val list = dao.getAllExpensesSync()
        show { androidx.compose.foundation.lazy.LazyColumn { item { ExpenseHistory(list, view, emptySet(), {}, { onOpen(it.id) }, {}) } } }
        compose.waitForIdle()
    }

    @Test fun `por coste los gastos caros se ven mas grandes`() {
        history(HistoryView.COSTE); screenshot("hist_coste")
        fun h(id: Int) = compose.onNodeWithTag("gasto-$id").fetchSemanticsNode().size.height
        assertTrue("${h(3)} > ${h(4)} > ${h(5)}", h(3) > h(4) && h(4) > h(5))
    }

    @Test fun `el calendario abre en el ultimo mes con gastos y filtra por dia`() {
        history(HistoryView.CALENDARIO); screenshot("hist_cal")
        compose.onNodeWithText("Mayo 2026").assertExists()
        compose.onNodeWithText("12").performClick()
        compose.onNodeWithText("Embrague").assertExists(); compose.onNodeWithText("Aceite y filtros").assertExists(); compose.onNodeWithText("Repostaje BP").assertDoesNotExist()
        compose.onNodeWithContentDescription("Mes anterior").performClick()
        compose.onNodeWithText("Repostaje Cepsa").assertExists()
    }

    @Test fun `cada barra es un tipo y cada tramo un gasto que se puede abrir`() {
        var opened: Long? = null
        history(HistoryView.BARRAS) { opened = it }
        compose.onNodeWithTag("barra-REPOSTAJE").performTouchInput { click(Offset(centerX, height - 2f)) }
        screenshot("hist_barras")
        compose.onNodeWithText("Repostaje Cepsa").assertExists() // el más antiguo, abajo
        compose.onNodeWithTag("gasto-6").performClick()
        assertEquals(6L, opened)
    }

    @Test fun `los tramos suman la barra y cubren toda su altura`() {
        seed(); val bars = HistoryLogic.bars(dao.getAllExpensesSync())
        assertEquals(listOf(InterventionKind.REPARACION, InterventionKind.REPOSTAJE, InterventionKind.REVISION, InterventionKind.ITV), bars.map { it.kind })
        val fuel = bars[1]; assertEquals(169.5, fuel.total, 0.001)
        assertEquals(6L, HistoryLogic.segmentAt(fuel, 0f)!!.id); assertEquals(1L, HistoryLogic.segmentAt(fuel, 0.5f)!!.id); assertEquals(2L, HistoryLogic.segmentAt(fuel, 1f)!!.id)
        assertNull(HistoryLogic.segmentAt(fuel, 1.2f))
    }

    // ------------------------------------------------------------------ Documentos y tickets

    @Test fun `los documentos y tickets se ven en grande sin abrirlos`() {
        val t = ticket(); seed(t); dao.insertDocument(Document(vehicleId = 1, name = "Permiso", uriString = ticket("permiso"), mimeType = "image/png"))
        show { DocumentPanelScreen(1, vm) {} }
        compose.waitUntil(8000) { compose.onAllNodesWithContentDescription("Vista previa: Permiso").fetchSemanticsNodes().isNotEmpty() }
        val size = compose.onNodeWithContentDescription("Vista previa: Permiso").fetchSemanticsNode().size
        assertTrue("ancho $size", size.width > 340 && size.height > 340)
        screenshot("docs")
        compose.onNodeWithContentDescription("Vista previa: Permiso").performClick()
        compose.onNodeWithContentDescription("Abrir con otra app").assertExists()
        compose.onNodeWithContentDescription("Cerrar").performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Repostaje Repsol"))
        compose.onNodeWithText("Repostaje Repsol").assertExists()
    }

    @Test fun `una multa tambien deja escanear y adjuntar`() {
        dao.insertVehicle(vehicle(1))
        show { InterventionScreen(1, initialKind = InterventionKind.MULTA, viewModel = vm, onNavigateBack = {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Escanear ticket").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tickets y adjuntos").performScrollTo().assertExists()
    }

    @Test fun `al editar un registro sus tickets se ven y se quitan uno a uno`() {
        val a = ticket("a"); val b = ticket("b"); seed()
        dao.updateExpense(dao.getAllExpensesSync().first { it.id == 1L }.copy(attachedDocumentsUris = "$a,$b"))
        show { AddRepostajeScreen(1, 1, vm, {}) }
        compose.waitUntil(8000) { compose.onAllNodesWithContentDescription("Adjunto 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Adjuntar foto o PDF").performScrollTo(); screenshot("adjuntos")
        compose.onAllNodesWithContentDescription("Quitar adjunto").onFirst().performClick()
        compose.onAllNodesWithContentDescription("Quitar adjunto").assertCountEquals(1)
        compose.onNodeWithText("GUARDAR", substring = true).performClick()
        awaitUntil { dao.getAllExpensesSync().first { it.id == 1L }.attachedDocumentsUris == b }
    }

    @Test fun `la foto y el color van en el mismo recuadro`() {
        show { AddVehicleScreen(null, vm) {} }
        compose.onNodeWithText("Añadir foto").assertExists(); compose.onNodeWithText("Color del vehículo").assertExists()
        screenshot("nuevo_coche")
    }

    @Test fun `un orden guardado antiguo recibe los modulos nuevos en su sitio`() {
        assertEquals(DashboardModule.entries.toList(), DashboardModule.order("IMAGE,INFO_PARKING,DOCS,INTERVALS,EXPENSES"))
        assertEquals(listOf(DashboardModule.EXPENSES, DashboardModule.IMAGE), DashboardModule.order("EXPENSES,IMAGE,SUMMARY,INFO_PARKING,SPECS,DOCS,INTERVALS").take(2))
    }

    @Test fun `borrar todos los datos elimina tambien las copias de fotos y tickets`() {
        val mine = listOf("tickets/ticket_1.jpg", "vehicles/vehiculo_1.jpg", "holo_cutouts/a.png", "vehicle_image_9.jpg").map { File(appContext.filesDir, it).apply { parentFile!!.mkdirs(); writeText("x") } }
        val other = File(appContext.filesDir, "otra_cosa.txt").apply { writeText("x") }
        wipePrivateFiles(appContext)
        assertTrue(mine.none { it.exists() }); assertTrue(other.exists())
    }

    @Test fun `la politica y los terminos se leen enteros en los cinco idiomas`() {
        show { LegalScreen(false) {} }
        compose.onNodeWithText("En resumen").assertExists(); screenshot("legal")
        compose.onNodeWithText("Términos").performClick(); compose.onNodeWithText("Aceptación").assertExists()
        I18n.ensureLoaded(appContext)
        (LegalTexts.PRIVACY + LegalTexts.TERMS).flatMap { listOf(it.title, it.body) }.filter { it != "Widgets" && it != "Navigation" }.forEach { t ->
            listOf("en", "ar").forEach { l -> assertNotEquals("sin traducir ($l): $t", t, I18n.tr(t, l)) }
        }
    }
}
