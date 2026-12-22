package com.carlosalarcongu.nextdrive.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.carlosalarcongu.nextdrive.data.Vehicle
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** "He aparcado aquí": posición y aviso. Lo comparten el panel del vehículo y el widget. */
object Parking {
    /** Minutos de aviso rápido que se ofrecen (0 = sin aviso). */
    val QUICK_MINUTES = listOf(0, 30, 60, 120, 240)
    private const val WARN_BEFORE_MS = 15 * 60 * 1000L

    fun hasLocationPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun minutesLabel(min: Int): String = when { min == 0 -> "Sin aviso"; min < 60 -> "$min min"; else -> "${min / 60} h" }

    /** Posición de AHORA (la última conocida puede ser de otra calle); si no llega a tiempo, la última reciente. */
    @SuppressLint("MissingPermission")
    suspend fun locate(context: Context, timeoutMs: Long = 12_000): Location? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 60_000) return last
        val fresh = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = androidx.core.os.CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                var pending = providers.size
                if (pending == 0) cont.resume(null)
                providers.forEach { p ->
                    LocationManagerCompat.getCurrentLocation(lm, p, signal, ContextCompat.getMainExecutor(context)) { loc ->
                        pending--
                        if (cont.isActive && (loc != null || pending == 0)) cont.resume(loc)
                    }
                }
            }
        }
        return fresh ?: last
    }

    /** Vehículo ya aparcado, con su alarma programada, y el mensaje para el usuario. */
    fun park(context: Context, vehicle: Vehicle, lat: Double, lon: Double, minutes: Int, now: Long = System.currentTimeMillis()): Pair<Vehicle, String> {
        val expires = if (minutes > 0) now + minutes * 60_000L else null
        cancelParkingAlarm(context, vehicle.id)
        val message = if (expires == null) "Ubicación guardada" else {
            // Se avisa 15 minutos antes; si el tique es más corto, a mitad de su tiempo
            val at = if (expires - WARN_BEFORE_MS > now) expires - WARN_BEFORE_MS else now + minutes * 30_000L
            val exact = scheduleAlarmSafely(context, at, parkingPendingIntent(context, vehicle.id, holoDisplayName(vehicle)))
            when {
                !hasNotificationPermission(context) -> "Aparcamiento guardado, pero las notificaciones están bloqueadas (actívalas en Ajustes > Avisos)"
                exact -> "Aparcamiento y alarma guardados"
                else -> "Aparcamiento guardado (el aviso puede llegar con unos minutos de retraso)"
            }
        }
        return vehicle.copy(parkingLat = lat, parkingLon = lon, parkingTimeMillis = expires) to message
    }

    fun release(context: Context, vehicle: Vehicle): Vehicle {
        cancelParkingAlarm(context, vehicle.id)
        return vehicle.copy(parkingLat = null, parkingLon = null, parkingTimeMillis = null)
    }
}
