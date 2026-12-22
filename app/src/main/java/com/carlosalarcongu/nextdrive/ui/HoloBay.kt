package com.carlosalarcongu.nextdrive.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * La plaza pintada bajo un coche: una línea fina que lo bordea y su número dentro. [flip] = quien la coloca la dibuja del
 * revés (el número se escribe al contrario para que se lea bien); [stretch] = cuánto ensanchar el número si se va a ver girado.
 */
internal data class HoloBay(val label: String?, val color: Color, val flip: Boolean = false, val stretch: Float = 1f) {
    /** Esquinas en pantalla: trasera y delantera del costado que se ve, y delantera y trasera del otro. [meter] = píxeles por metro. */
    class Shape(val corners: List<Offset>, val meter: Float)

    companion object {
        /** Aire entre el coche y la línea, a lo largo y a lo ancho, en metros. */
        private const val ALONG = 0.2f
        private const val ACROSS = 0.45f
        /** Inclinación con la que se ve el suelo del garaje; la de las fotos es menor y dejaría la línea bajo las ruedas. */
        private const val FLOOR_PITCH = 22f
        private const val MOTO_LENGTH = 2.1f
        private const val CAR_LENGTH = 4.4f

        /**
         * Contorno de la plaza que rodea al vehículo dibujado en [area]: sale de la planta de su maqueta, vista desde el mismo
         * sitio que la foto, así que sigue la línea de las ruedas. Las motos y las fotos sin ángulo conocido usan su recuadro [r].
         */
        fun around(scene: HoloScene?, layers: HoloLayers?, r: Rect?, area: Size, moto: Boolean, tip: Float = 0f): Shape? {
            val flat = r != null && (moto || scene?.relief == null || scene.relief.flat)
            val base: List<Offset>; val meter: Float; val yaw: Float
            if (flat) {
                r!!; yaw = 0f; meter = r.width / if (moto) MOTO_LENGTH else CAR_LENGTH
                val far = r.bottom - meter * (if (moto) 0.08f else 0.2f)
                base = listOf(Offset(r.left, r.bottom), Offset(r.right, r.bottom), Offset(r.right, far), Offset(r.left, far))
            } else {
                val mesh = scene?.mesh ?: return null
                val at = scene.place(r, layers, area, moto); yaw = scene.yaw; meter = at.scale
                val l = mesh.length / 2; val w = mesh.width * 0.46f // sin contar los retrovisores
                val floor = floatArrayOf(mesh.cx - l, 0f, w, mesh.cx + l, 0f, w, mesh.cx + l, 0f, -w, mesh.cx - l, 0f, -w)
                val xy = FloatArray(8); HoloCamera(yaw, scene.pitch + tip, mesh).project(floor, xy, FloatArray(4))
                base = List(4) { Offset(at.x + xy[it * 2] * meter, at.y + xy[it * 2 + 1] * meter) }
            }
            val c = cos(yaw * HoloCamera.RAD); val s = sin(yaw * HoloCamera.RAD); val lean = sin((FLOOR_PITCH + tip) * HoloCamera.RAD)
            val along = Offset(c, -s * lean) * (ALONG * meter); val across = Offset(s, c * lean) * (ACROSS * meter)
            return Shape(listOf(base[0] - along + across, base[1] + along + across, base[2] + along - across, base[3] - along - across), meter)
        }
    }
}

/** Pinta la plaza [shape]: fina, algo más tenue por detrás del coche, y con el número pequeño junto a la línea de delante. */
internal fun DrawScope.drawBay(shape: HoloBay.Shape, bay: HoloBay, alpha: Float = 1f, dashed: Boolean = false) {
    val p = shape.corners; val width = 1.dp.toPx()
    val effect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null
    for (i in 0..3) {
        val a = p[i]; val b = p[(i + 1) % 4]
        // La línea del fondo y la del costado que queda más arriba van por detrás
        val behind = !dashed && (i == 2 || (a.y + b.y) / 2 < p.sumOf { it.y.toDouble() } / 4)
        drawLine(bay.color.copy(alpha = alpha * if (behind) 0.45f else 0.9f), a, b, strokeWidth = width, cap = StrokeCap.Round, pathEffect = effect)
    }
    val text = bay.label ?: return
    val edge = p[1] - p[0]; val len = hypot(edge.x, edge.y)
    if (len < 1f) return
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = bay.color.copy(alpha = alpha * 0.95f).toArgb(); textSize = (shape.meter * 0.24f).coerceIn(7.dp.toPx(), 15.dp.toPx())
        textAlign = android.graphics.Paint.Align.CENTER; typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
    }
    // Sigue la línea, pero de pie, para que se lea aunque la plaza se vea muy de lado
    val dir = (if (bay.flip) -1f else 1f) * bay.stretch / len
    val mid = (p[0] + p[1]) / 2f
    val m = android.graphics.Matrix().apply { setValues(floatArrayOf(edge.x * dir, 0f, mid.x, edge.y * dir, 1f, mid.y - 3.dp.toPx(), 0f, 0f, 1f)) }
    drawContext.canvas.nativeCanvas.apply { save(); concat(m); drawText(text, 0f, 0f, paint); restore() }
}
