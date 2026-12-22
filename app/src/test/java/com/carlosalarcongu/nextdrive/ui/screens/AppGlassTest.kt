package com.carlosalarcongu.nextdrive.ui.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.MainActivity
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.ui.PREFS_NAME
import com.carlosalarcongu.nextdrive.ui.PrefKeys
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** La app completa con cristal líquido: la pantalla continúa por debajo del menú flotante. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "es-rES-w400dp-h820dp")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppGlassTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun capture(s: ActivityScenario<MainActivity>, name: String): Bitmap {
        lateinit var b: Bitmap
        compose.waitForIdle()
        s.onActivity { a ->
            val v = a.window.decorView
            b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
        }
        System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory }?.let { d -> File(d, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }

    @Test fun `el garaje llega hasta el borde inferior por debajo del menu`() {
        com.carlosalarcongu.nextdrive.testutil.warmUpBitmaps()
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(PrefKeys.REDUCE_MOTION, true).putString(PrefKeys.THEME, "LIGHT").commit()
        val dao = AppDatabase.getDatabase(context).nextDriveDao()
        Thread { dao.insertVehicle(vehicle(1, model = "Prius+", brand = "Toyota").copy(year = 2010)); dao.insertVehicle(vehicle(2, model = "Golf", brand = "Volkswagen").copy(year = 2016)) }.apply { start(); join() }
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            compose.waitUntil(8000) { compose.onAllNodesWithTag("plaza-2").fetchSemanticsNodes().isNotEmpty() }
            repeat(10) { Thread.sleep(150); compose.waitForIdle() } // las fotos de fábrica se cargan en segundo plano
            val b = capture(s, "app_garaje")
            // Junto al menú y bajo él se ve el suelo oscuro del garaje, no el fondo claro del tema
            for (y in listOf(b.height - 2, b.height - 40)) {
                val c = b.getPixel(b.width / 2, y)
                assertTrue("y=$y color=${Integer.toHexString(c)}", android.graphics.Color.red(c) < 70 && android.graphics.Color.blue(c) < 80)
            }
            compose.onNodeWithText("Gráficas").performClick(); capture(s, "app_graficas")
            compose.onNodeWithText("Precios").performClick(); capture(s, "app_precios")
            compose.onNodeWithText("Próximos").performClick(); capture(s, "app_proximos")
        }
    }
}
