package com.carlosalarcongu.nextdrive.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.carlosalarcongu.nextdrive.AppScreen
import com.carlosalarcongu.nextdrive.MainActivity
import com.carlosalarcongu.nextdrive.R
import com.carlosalarcongu.nextdrive.data.AppDatabase
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Widgets de la pantalla de inicio. Cada uno recuerda su vehículo y se repinta cuando cambian los datos. */
object Widgets {
    const val EXTRA_VEHICLE = "widgetVehicle"
    const val EXTRA_SCREEN = "widgetScreen"
    const val EXTRA_MINUTES = "widgetMinutes"
    const val EXTRA_KM = "widgetKm"
    const val EXTRA_STEP = "widgetStep"
    const val EXTRA_WIDGET = "widgetId"
    const val SCREEN_REFUEL = "refuel"
    const val SCREEN_PANEL = "panel"
    const val SCREEN_GARAGE = "garage"
    private const val PREFS = "NextDriveWidgets"
    private val KM_STEPS = listOf(10, 50, 100)
    private val PARK_MINUTES = listOf(0, 30, 60, 120)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Pantalla de la app que pide un widget al abrirla. */
    fun targetOf(intent: Intent?): AppScreen? {
        val id = intent?.getLongExtra(EXTRA_VEHICLE, 0L)?.takeIf { it > 0 } ?: return null
        return when (intent.getStringExtra(EXTRA_SCREEN)) { SCREEN_REFUEL -> AppScreen.AddRepostaje(id); SCREEN_PANEL -> AppScreen.Dashboard(id); else -> null }
    }

    fun refresh(context: Context) { val app = context.applicationContext; scope.launch { runCatching { refreshNow(app) } } }

    /** Repinta todos los widgets colocados (consulta la base de datos: fuera del hilo principal). */
    @Synchronized fun refreshNow(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val placed = listOf(RefuelWidget::class.java, ParkWidget::class.java, KmWidget::class.java, GarageWidget::class.java)
            .associateWith { manager.getAppWidgetIds(ComponentName(context, it)) }.filterValues { it.isNotEmpty() }
        if (placed.isEmpty()) return
        I18n.ensureLoaded(context)
        val prefs = PrefsStore.load(context)
        I18n.setLanguage(I18n.resolve(prefs.language, context))
        val vehicles = vehicles(context)
        placed.forEach { (kind, ids) -> ids.forEach { manager.updateAppWidget(it, views(context, kind, it, vehicles, prefs)) } }
    }

    fun vehicles(context: Context): List<Vehicle> = AppDatabase.getDatabase(context).nextDriveDao().getAllVehiclesSync().filter { !it.isDeleted }.sortedWith(compareByDescending<Vehicle> { it.isFavorite }.thenByDescending { it.id })

    fun views(context: Context, kind: Class<*>, widgetId: Int, vehicles: List<Vehicle>, prefs: UserPrefs): RemoteViews {
        val layout = when (kind) { RefuelWidget::class.java -> R.layout.widget_refuel; ParkWidget::class.java -> R.layout.widget_park; KmWidget::class.java -> R.layout.widget_km; else -> R.layout.widget_garage }
        val rv = RemoteViews(context.packageName, layout)
        if (kind == GarageWidget::class.java) {
            rv.setImageViewBitmap(R.id.w_image, GaragePicture.render(context, GarageOrder.of(prefs.garageOrder).sort(vehicles).take(5), prefs))
            rv.setOnClickPendingIntent(R.id.w_root, open(context, widgetId, SCREEN_GARAGE, null))
            return rv
        }
        val v = vehicles.firstOrNull { it.id == chosen(context, widgetId) } ?: vehicles.firstOrNull()
        val arrows = if (vehicles.size > 1) View.VISIBLE else View.INVISIBLE
        rv.setViewVisibility(R.id.w_prev, arrows); rv.setViewVisibility(R.id.w_next, arrows)
        rv.setContentDescription(R.id.w_prev, I18n.tr("Vehículo anterior")); rv.setContentDescription(R.id.w_next, I18n.tr("Vehículo siguiente"))
        if (v == null) {
            rv.setTextViewText(R.id.w_title, I18n.tr("Tu garaje está vacío")); rv.setTextViewText(R.id.w_sub, I18n.tr("Añadir vehículo"))
            (listOf(R.id.w_root, R.id.w_head, R.id.w_b1) + if (kind == RefuelWidget::class.java) emptyList() else listOf(R.id.w_b2, R.id.w_b3, R.id.w_b4))
                .forEach { rv.setOnClickPendingIntent(it, open(context, widgetId, SCREEN_GARAGE, null)) }
            return rv
        }
        rv.setTextViewText(R.id.w_title, holoDisplayName(v))
        rv.setOnClickPendingIntent(R.id.w_head, open(context, widgetId, SCREEN_PANEL, v.id))
        rv.setOnClickPendingIntent(R.id.w_prev, broadcast(context, widgetId, "prev") { putExtra(EXTRA_STEP, -1) })
        rv.setOnClickPendingIntent(R.id.w_next, broadcast(context, widgetId, "next") { putExtra(EXTRA_STEP, 1) })
        val km = formatDistance(v.currentKm ?: 0, prefs)
        when (kind) {
            RefuelWidget::class.java -> {
                val action = I18n.tr(if (Charging.isElectric(v)) "Recarga rápida" else "Repostaje rápido")
                rv.setTextViewText(R.id.w_sub, action)
                rv.setContentDescription(R.id.w_b1, action)
                rv.setOnClickPendingIntent(R.id.w_b1, open(context, widgetId, SCREEN_REFUEL, v.id))
            }
            ParkWidget::class.java -> {
                val until = v.parkingTimeMillis
                rv.setTextViewText(R.id.w_sub, I18n.tr(if (v.parkingLat == null) "He aparcado aquí" else if (until != null) "Ticket hasta las ${formatTime(until)}" else "Vehículo Aparcado"))
                rv.setContentDescription(R.id.w_b1, I18n.tr("He aparcado aquí"))
                listOf(R.id.w_b1, R.id.w_b2, R.id.w_b3, R.id.w_b4).zip(PARK_MINUTES).forEach { (id, m) ->
                    if (m > 0) rv.setTextViewText(id, "+" + Parking.minutesLabel(m))
                    rv.setOnClickPendingIntent(id, quick(context, widgetId, v.id, m))
                }
            }
            else -> {
                rv.setTextViewText(R.id.w_sub, km)
                listOf(R.id.w_b1, R.id.w_b2, R.id.w_b3).zip(KM_STEPS).forEach { (id, n) ->
                    rv.setTextViewText(id, "+$n")
                    rv.setOnClickPendingIntent(id, broadcast(context, widgetId, "km$n") { putExtra(EXTRA_VEHICLE, v.id).putExtra(EXTRA_KM, n) })
                }
                rv.setContentDescription(R.id.w_b4, I18n.tr("Actualizar kilómetros"))
                rv.setOnClickPendingIntent(R.id.w_b4, quick(context, widgetId, v.id, null))
            }
        }
        return rv
    }

    fun chosen(context: Context, widgetId: Int): Long = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("w$widgetId", 0L)
    fun choose(context: Context, widgetId: Int, vehicleId: Long) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("w$widgetId", vehicleId).apply()
    fun forget(context: Context, ids: IntArray) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply { ids.forEach { remove("w$it") } }.apply()

    /** Pulsación de un botón que no abre nada: cambiar de vehículo o sumar kilómetros. */
    fun handle(context: Context, intent: Intent) {
        val widget = intent.getIntExtra(EXTRA_WIDGET, 0)
        val step = intent.getIntExtra(EXTRA_STEP, 0)
        val list = vehicles(context)
        if (step != 0 && list.isNotEmpty()) {
            val i = list.indexOfFirst { it.id == chosen(context, widget) }.coerceAtLeast(0)
            choose(context, widget, list[Math.floorMod(i + step, list.size)].id)
        }
        val add = intent.getIntExtra(EXTRA_KM, 0)
        if (add > 0) list.firstOrNull { it.id == intent.getLongExtra(EXTRA_VEHICLE, 0) }?.let { v ->
            val prefs = PrefsStore.load(context)
            AppDatabase.getDatabase(context).nextDriveDao().updateVehicle(v.copy(currentKm = unitToKm(kmToUnit(v.currentKm ?: 0, prefs) + add, prefs)))
        }
        refreshNow(context)
    }

    // Cada PendingIntent lleva una dirección propia: sin ella Android reutilizaría el de otro botón
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private fun tag(widgetId: Int, what: String) = Uri.parse("nextdrive://widget/$widgetId/$what")

    private fun open(context: Context, widgetId: Int, screen: String, vehicleId: Long?): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(tag(widgetId, "$screen/$vehicleId")).putExtra(EXTRA_SCREEN, screen).putExtra(EXTRA_VEHICLE, vehicleId ?: 0L)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), FLAGS
    )

    private fun quick(context: Context, widgetId: Int, vehicleId: Long, minutes: Int?): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, QuickActivity::class.java).setData(tag(widgetId, "quick/$vehicleId/$minutes")).putExtra(EXTRA_VEHICLE, vehicleId).apply { if (minutes != null) putExtra(EXTRA_MINUTES, minutes) }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS
    )

    private fun broadcast(context: Context, widgetId: Int, what: String, extras: Intent.() -> Unit): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, WidgetActionReceiver::class.java).setData(tag(widgetId, what)).putExtra(EXTRA_WIDGET, widgetId).apply(extras), FLAGS
    )

    /** Trabajo corto fuera del hilo principal sin que Android cierre el proceso a mitad. */
    internal fun BroadcastReceiver.async(work: () -> Unit) {
        val pending = goAsync()
        scope.launch { try { runCatching(work) } finally { runCatching { pending?.finish() } } }
    }
}

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) { with(Widgets) { this@BaseWidget.async { refreshNow(context.applicationContext) } } }
    override fun onDeleted(context: Context, ids: IntArray) = Widgets.forget(context, ids)
}

class RefuelWidget : BaseWidget()
class ParkWidget : BaseWidget()
class KmWidget : BaseWidget()
class GarageWidget : BaseWidget()

class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { with(Widgets) { this@WidgetActionReceiver.async { handle(context.applicationContext, intent) } } }
}
