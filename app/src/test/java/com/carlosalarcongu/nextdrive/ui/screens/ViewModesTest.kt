package com.carlosalarcongu.nextdrive.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.MainActivity
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.testutil.*
import com.carlosalarcongu.nextdrive.ui.*
import com.carlosalarcongu.nextdrive.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** La vista inteligente, el tema Racing y las fotos en la app real, y las piezas del cristal líquido. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "es-rES-w400dp-h860dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ViewModesTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val day = 86_400_000L

    private fun save(b: Bitmap, name: String) = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory }?.let { d -> File(d, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun capture(s: ActivityScenario<MainActivity>, name: String) {
        repeat(5) { Thread.sleep(100); compose.waitForIdle() }
        s.onActivity { a -> val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); save(b, name) }
    }
    private fun back(s: ActivityScenario<MainActivity>) { s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }

    // Un solo test con la app entera: su base de datos es única y no se comparte entre tests
    @Test fun `las dos vistas conviven, racing es un tema y todo se guarda en ajustes`() {
        warmUpBitmaps()
        val sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().putBoolean(PrefKeys.REDUCE_MOTION, true).putString(PrefKeys.THEME, "DARK").putString("viewMode", "INTELIGENTE").putString(PrefKeys.OWNER_NAME, "Ana").putBoolean(PrefKeys.USE_VIBRATION, false).commit()
        val dao = AppDatabase.getDatabase(appContext).nextDriveDao(); val now = System.currentTimeMillis()
        Thread {
            dao.insertVehicle(vehicle(1, model = "Prius+", brand = "Toyota", colorHex = "#00E5FF").copy(year = 2010, horsepower = 136, currentKm = 11_900, isFavorite = true))
            dao.insertVehicle(vehicle(2, model = "Golf", brand = "Volkswagen", colorHex = "#FF5252").copy(year = 2016))
            fun fuel(id: Long, ago: Int, km: Int, l: Double, v: Long = 1) = dao.insertExpense(Expense(id = id, vehicleId = v, title = "Repostaje", dateMillis = now - ago * day, totalCost = l * 1.5, category = "Repostaje", iconName = "Gasolinera", registeredKm = km, liters = l))
            fuel(1, 33, 9_200, 40.0); fuel(2, 25, 10_000, 44.0); fuel(3, 15, 10_800, 38.0); fuel(4, 5, 11_600, 41.0); fuel(5, 40, 500, 40.0, 2); fuel(6, 20, 1_000, 40.0, 2)
            dao.insertExpense(expense(9, 1, 380.0, "Trámites", now - 360 * day).copy(title = "Seguro anual", iconName = "Seguro", hasReminder = true, reminderDateMillis = now + 3 * day))
        }.apply { start(); join() }

        ActivityScenario.launch(MainActivity::class.java).use { s ->
            fun wait(text: String) = compose.waitUntil(8000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
            fun garage() = compose.waitUntil(8000) { compose.onAllNodesWithTag("plaza-2").fetchSemanticsNodes().isNotEmpty() }
            fun set(row: String) { compose.onNodeWithText(row).performScrollTo().performClick(); compose.waitForIdle() }

            // ---- Inteligente (llega del ajuste antiguo): una vista, sin menú
            wait("Seguro anual"); assertTrue(PrefsStore.load(appContext).run { smartView && garageView })
            compose.onNodeWithText("Faltan 3 días").assertIsDisplayed(); compose.onNodeWithText(", Ana", substring = true).assertExists()
            compose.onNodeWithText("Próximos").assertDoesNotExist(); capture(s, "inteligente")
            compose.onNodeWithText("Seguro anual").performClick(); compose.waitForIdle()
            compose.onNodeWithText("Faltan 3 días").assertDoesNotExist(); back(s)
            compose.onNodeWithContentDescription("Todo").performClick(); compose.waitForIdle(); capture(s, "inteligente_todo")
            compose.onNodeWithText("Gráficas").performClick(); compose.waitForIdle()
            compose.onNodeWithText("Previsión").assertIsDisplayed(); compose.onNodeWithText("Inicio").performClick(); compose.waitForIdle()
            compose.onNodeWithText("Faltan 3 días").assertIsDisplayed()

            // Las dos vistas a la vez: un botón lleva de una a otra, y el garaje tiene su menú de siempre
            compose.onNodeWithContentDescription("Vista de garaje").performClick(); garage()
            compose.onNodeWithText("Próximos").assertIsDisplayed(); capture(s, "garaje_con_vista")
            compose.onNodeWithContentDescription("Vista inteligente").performClick(); wait("Faltan 3 días")

            // Los kilómetros se cambian sin salir
            compose.onNodeWithText("Kilómetros").performScrollTo().performClick(); compose.onNode(hasSetTextAction()).performTextReplacement("12000"); compose.onNodeWithText("Guardar").performClick()
            compose.waitUntil(8000) { compose.onAllNodesWithText("12.000 km", substring = true).fetchSemanticsNodes().isNotEmpty() }

            // ---- Ajustes: siempre queda una vista activa
            compose.onNodeWithContentDescription("Todo").performClick(); compose.onNodeWithText("Ajustes").performClick(); compose.waitForIdle(); capture(s, "ajustes_vistas")
            set("Vista de garaje"); assertFalse(PrefsStore.load(appContext).garageView)
            compose.onNodeWithText("Vista inteligente").assertIsNotEnabled(); back(s)
            wait("Faltan 3 días"); compose.onNodeWithContentDescription("Vista de garaje").assertDoesNotExist()
            compose.onNodeWithContentDescription("Todo").performClick(); compose.onNodeWithText("Garaje").assertDoesNotExist(); compose.onNodeWithText("Ajustes").performClick(); compose.waitForIdle()
            // La paleta va en una fila horizontal: primero hay que bajar la página hasta ella
            set("Vista de garaje"); compose.onNodeWithText("Alto contraste").performScrollTo(); set("Racing")
            assertTrue(PrefsStore.load(appContext).run { garageView && smartView && isRacing }); capture(s, "racing_ajustes"); back(s)

            // ---- Racing es un tema: viste las dos vistas, el panel del coche y las gráficas
            wait("TOYOTA PRIUS+"); compose.onNodeWithText("P2").assertExists(); capture(s, "racing1")
            compose.onNodeWithTag("cuadro").performScrollTo(); compose.onNodeWithText("400").assertExists(); capture(s, "racing2")
            compose.onNodeWithTag("coche").performScrollTo().performSemanticsAction(SemanticsActions.OnClick); compose.waitForIdle(); capture(s, "racing_panel")

            // Las fotos, desde la cámara sobre la imagen; no se mezclan con los papeles
            compose.onNodeWithContentDescription("Fotos del coche").performClick(); compose.waitForIdle(); compose.onNodeWithText("Sin fotos todavía").assertExists()
            val file = PrivateFiles.newFile(appContext, "foto.jpg").also { f -> f.outputStream().use { o -> Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }.compress(Bitmap.CompressFormat.JPEG, 90, o) } }
            Thread { dao.insertDocument(PhotoLog.entry(1, PrivateFiles.uriFor(appContext, file), now)) }.apply { start(); join() }
            compose.waitUntil(8000) { compose.onAllNodesWithContentDescription("Foto ", substring = true).fetchSemanticsNodes().isNotEmpty() }; capture(s, "fotos")
            compose.onNodeWithContentDescription("Foto ", substring = true).performClick(); compose.waitForIdle(); compose.onNodeWithContentDescription("Borrar").performClick()
            wait("Sin fotos todavía"); compose.onNodeWithText("DESHACER").performClick()
            compose.waitUntil(8000) { compose.onAllNodesWithContentDescription("Foto ", substring = true).fetchSemanticsNodes().isNotEmpty() }; back(s); back(s)

            compose.onNodeWithContentDescription("Vista de garaje").performScrollTo().performClick(); garage(); capture(s, "racing_garaje")
            compose.onNodeWithText("Telemetría").performClick(); wait("CLASIFICACIÓN"); capture(s, "racing_graficas")
            // El primero de la clasificación es el mismo que manda en la parrilla (el Prius era P2)
            assertTrue(compose.onNodeWithText("VOLKSWAGEN GOLF").fetchSemanticsNode().positionInRoot.y < compose.onNodeWithText("TOYOTA PRIUS+").fetchSemanticsNode().positionInRoot.y)
            compose.onNodeWithText("VOLKSWAGEN GOLF").performScrollTo().performClick(); wait("ÚLTIMAS VUELTAS")
        }
        // Todo sigue igual al volver a abrir la app
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(8000) { compose.onAllNodesWithText("TOYOTA PRIUS+").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Vista de garaje").assertExists()
        }
    }

    // ------------------------------------------------------------------ Cristal

    // Sin GPU no se puede pintar con ella, pero sí comprobar que compila y que recibe todos sus parámetros
    @Test fun `la lente compila y acepta sus parametros`() {
        // El motor de los tests es el de Android 12, donde content.eval(p) todavía se escribía sample(content, p)
        val shader = RuntimeShader(LENS_SHADER.replace("content.eval(", "sample(content, ")).lens(360f, 64f, 32f, 20f, 26f, Offset(-0.45f, -0.9f))
        shader.setInputShader("content", BitmapShader(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
    }

    @Test fun `la luz sigue la inclinacion sin salirse`() {
        assertTrue(tiltedLight(0.3f).x > tiltedLight(0f).x && tiltedLight(-0.3f).x < tiltedLight(0f).x)
        assertEquals(1f, tiltedLight(5f).x, 0f); assertEquals(-1f, tiltedLight(-5f).x, 0f)
    }
}
