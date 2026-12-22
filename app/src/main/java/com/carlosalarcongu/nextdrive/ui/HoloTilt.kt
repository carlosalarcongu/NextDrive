package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

/**
 * Inclinación del móvil para los hologramas en miniatura, en grados de giro (x) y de altura (y). Hay un solo
 * sensor para todos y solo está encendido mientras alguno se ve con la app en pantalla.
 */
internal object HoloTilt : SensorEventListener {
    private val tilt = mutableStateOf(Offset.Zero)
    private val still = mutableStateOf(Offset.Zero)
    private val filter = TiltFilter()
    private var users = 0

    override fun onSensorChanged(e: SensorEvent) {
        val next = filter.next(e.values[0] / SensorManager.GRAVITY_EARTH, e.values[1] / SensorManager.GRAVITY_EARTH)
        if (abs(next.x - tilt.value.x) > 0.15f || abs(next.y - tilt.value.y) > 0.15f) tilt.value = next
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit

    private fun use(manager: SensorManager, sensor: Sensor, on: Boolean) {
        if (on && users++ == 0) { filter.reset(); manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME) }
        if (!on && --users == 0) { manager.unregisterListener(this); tilt.value = Offset.Zero }
    }

    @Composable
    fun remember(enabled: Boolean): State<Offset> {
        val context = LocalContext.current; val owner = LocalLifecycleOwner.current
        val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
        val sensor = remember { manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
        DisposableEffect(enabled, owner) {
            if (!enabled || manager == null || sensor == null) return@DisposableEffect onDispose {}
            var on = false
            fun set(v: Boolean) { if (on != v) { on = v; use(manager, sensor, v) } }
            val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) set(true) else if (e == Lifecycle.Event.ON_PAUSE) set(false) }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer); set(false) }
        }
        return if (enabled) tilt else still
    }
}

/**
 * De la gravedad al giro del holograma. Cuenta lo que cambia respecto a cómo se sujeta el móvil: si se deja
 * inclinado, esa pasa a ser poco a poco la postura normal y el coche vuelve solo a su sitio.
 */
internal class TiltFilter {
    private var x = 0f; private var y = 0f; private var restX = 0f; private var restY = 0f; private var started = false
    fun reset() { started = false }
    fun next(gx: Float, gy: Float): Offset {
        if (!started) { x = gx; y = gy; restX = gx; restY = gy; started = true }
        x += (gx - x) * 0.14f; y += (gy - y) * 0.14f
        restX += (x - restX) * 0.006f; restY += (y - restY) * 0.006f
        return Offset(((restX - x) * 42f).coerceIn(-MAX_YAW, MAX_YAW), ((y - restY) * 18f).coerceIn(-MAX_PITCH, MAX_PITCH))
    }
    companion object { const val MAX_YAW = 13f; const val MAX_PITCH = 4f }
}
