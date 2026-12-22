package com.carlosalarcongu.nextdrive.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.AppScreen
import com.carlosalarcongu.nextdrive.R
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.testutil.*
import com.carlosalarcongu.nextdrive.ui.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/** Widgets: qué muestran, qué hacen sus botones y qué pantalla abren. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h820dp-xhdpi")
class WidgetsTest {
    private val dao get() = AppDatabase.getDatabase(appContext).nextDriveDao()
    private val manager get() = AppWidgetManager.getInstance(appContext)

    /** La consulta de Room no se permite en el hilo principal: igual que en la app, va en otro. */
    private fun <T> io(work: () -> T): T { var r: Result<T>? = null; Thread { r = runCatching(work) }.apply { start(); join() }; return r!!.getOrThrow() }

    @Before fun setUp() {
        Locale.setDefault(Locale("es", "ES")); PrefsStore.prefs(appContext).edit().putString(PrefKeys.LANGUAGE, "es").commit(); I18n.setLanguage("es")
        io { dao.deleteAllVehicles()
            dao.insertVehicle(vehicle(1, model = "Duke 125", brand = "KTM", colorHex = "#FF6F00").copy(year = 2017, currentKm = 9_990))
            dao.insertVehicle(vehicle(2, model = "Prius+", brand = "Toyota", colorHex = "#00E5FF").copy(year = 2010, currentKm = 184_300)) }
    }
    @After fun tearDown() { AppDatabase::class.java.declaredFields.firstOrNull { it.name == "INSTANCE" }?.let { it.isAccessible = true; io { AppDatabase.getDatabase(appContext).close() }; it.set(null, null) } }

    private fun place(kind: Class<out BaseWidget>, layout: Int): Int = shadowOf(manager).createWidget(kind, layout).also { io { Widgets.refreshNow(appContext) } }
    private fun view(id: Int): View = shadowOf(manager).getViewFor(id)
    private fun View.text(id: Int) = findViewById<TextView>(id).text.toString()

    private fun picture(name: String, v: View, wDp: Int, hDp: Int) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory } ?: return
        val w = wDp * 2; val h = hDp * 2
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(Canvas(bmp).apply { drawColor(android.graphics.Color.GRAY) })
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `los cuatro widgets se pintan con el vehiculo y sus datos`() {
        PrefsStore.prefs(appContext).edit().putString(PrefKeys.OWNER_NAME, "Alfonso").commit()
        val refuel = view(place(RefuelWidget::class.java, R.layout.widget_refuel)); val park = view(place(ParkWidget::class.java, R.layout.widget_park)); val km = view(place(KmWidget::class.java, R.layout.widget_km))
        listOf(refuel, park, km).forEach { assertEquals("Toyota Prius+", it.text(R.id.w_title)) }
        assertEquals("184.300 km", km.text(R.id.w_sub)); assertEquals("+30 min", park.text(R.id.w_b2)); assertEquals("He aparcado aquí", park.text(R.id.w_sub))
        picture("w_refuel", refuel, 260, 72); picture("w_park", park, 260, 120); picture("w_km", km, 260, 120)
        picture("w_garage", view(place(GarageWidget::class.java, R.layout.widget_garage)), 340, 210)
    }

    @Test fun `las flechas cambian de vehiculo y los botones suman kilometros`() {
        val id = place(KmWidget::class.java, R.layout.widget_km)
        io { Widgets.handle(appContext, Intent().putExtra(Widgets.EXTRA_WIDGET, id).putExtra(Widgets.EXTRA_STEP, 1)) }
        assertEquals("KTM Duke 125", view(id).text(R.id.w_title))
        io { Widgets.handle(appContext, Intent().putExtra(Widgets.EXTRA_WIDGET, id).putExtra(Widgets.EXTRA_VEHICLE, 1L).putExtra(Widgets.EXTRA_KM, 50)) }
        assertEquals("10.040 km", view(id).text(R.id.w_sub))
        assertEquals(listOf(10_040, 184_300), io { dao.getAllVehiclesSync() }.sortedBy { it.id }.map { it.currentKm })
        io { Widgets.handle(appContext, Intent().putExtra(Widgets.EXTRA_WIDGET, id).putExtra(Widgets.EXTRA_STEP, 1)) }
        assertEquals("da la vuelta", "Toyota Prius+", view(id).text(R.id.w_title))
    }

    @Test fun `los botones abren la pantalla de su vehiculo`() {
        assertEquals(AppScreen.AddRepostaje(2), Widgets.targetOf(Intent().putExtra(Widgets.EXTRA_VEHICLE, 2L).putExtra(Widgets.EXTRA_SCREEN, Widgets.SCREEN_REFUEL)))
        assertEquals(AppScreen.Dashboard(1), Widgets.targetOf(Intent().putExtra(Widgets.EXTRA_VEHICLE, 1L).putExtra(Widgets.EXTRA_SCREEN, Widgets.SCREEN_PANEL)))
        assertNull(Widgets.targetOf(Intent())); assertNull(Widgets.targetOf(null))
    }

    @Test fun `sin vehiculos el widget invita a anadir uno`() {
        io { dao.deleteAllVehicles() }
        assertEquals("Tu garaje está vacío", view(place(ParkWidget::class.java, R.layout.widget_park)).text(R.id.w_title))
        place(GarageWidget::class.java, R.layout.widget_garage)
    }

    @Test fun `aparcar guarda la posicion y programa el aviso`() {
        val v = io { dao.getAllVehiclesSync() }.first(); val now = System.currentTimeMillis()
        val (parked, _) = Parking.park(appContext, v, 40.4, -3.7, 60, now)
        assertEquals(now + 3_600_000, parked.parkingTimeMillis); assertEquals(40.4, parked.parkingLat!!, 0.0)
        val alarms = shadowOf(appContext.getSystemService(android.app.AlarmManager::class.java))
        assertEquals(now + 45 * 60_000, alarms.scheduledAlarms.single().triggerAtMs)
        assertNull(Parking.release(appContext, parked).parkingLat); assertTrue(alarms.scheduledAlarms.isEmpty())
        assertNull(Parking.park(appContext, v, 1.0, 1.0, 0, now).first.parkingTimeMillis); assertTrue(alarms.scheduledAlarms.isEmpty())
    }
}
