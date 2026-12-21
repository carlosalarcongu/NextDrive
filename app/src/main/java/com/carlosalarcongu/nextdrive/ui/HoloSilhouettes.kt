package com.carlosalarcongu.nextdrive.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Polígono con esquinas redondeadas: da un aspecto más orgánico a la carrocería. */
private fun roundedPath(points: List<Offset>, radius: Float): Path {
    val path = Path()
    val n = points.size
    if (n < 3) return path
    for (i in 0 until n) {
        val prev = points[(i - 1 + n) % n]
        val cur = points[i]
        val next = points[(i + 1) % n]
        val d1 = hypot(cur.x - prev.x, cur.y - prev.y)
        val d2 = hypot(next.x - cur.x, next.y - cur.y)
        val r = min(radius, min(d1, d2) / 2f)
        val a = cur + (prev - cur) * (r / d1)
        val b = cur + (next - cur) * (r / d2)
        if (i == 0) path.moveTo(a.x, a.y) else path.lineTo(a.x, a.y)
        path.quadraticTo(cur.x, cur.y, b.x, b.y)
    }
    path.close()
    return path
}

/**
 * Dibuja la silueta holográfica del vehículo concreto ([CarDesign]: modelo, generación y año):
 * brillo exterior, relleno degradado, ventanillas, puertas, faros de su época y ruedas con
 * radios que giran (quietas si [reduceMotion]).
 */
internal fun DrawScope.drawHoloCar(design: CarDesign, tint: Color, time: Float, reduceMotion: Boolean, background: Color) {
    val g = CarDesigns.geometry(design)
    val w = size.width
    val h = size.height
    val spanX = g.maxX - g.minX
    val s = min(w * 0.92f / spanX, h * 0.86f / g.maxY)
    val groundY = h * 0.94f
    val x0 = (w - spanX * s) / 2f - g.minX * s
    val p = { pt: Offset -> Offset(x0 + pt.x * s, groundY - pt.y * s) }
    val corner = s * 0.09f

    val body = roundedPath(g.body.map(p), corner)
    listOf(14f to 0.07f, 8f to 0.15f, 4f to 0.32f).forEach { (sw, a) -> drawPath(body, tint.copy(alpha = a), style = Stroke(width = sw)) }
    drawPath(body, Brush.verticalGradient(listOf(tint.copy(alpha = 0.20f), tint.copy(alpha = 0.04f))))
    drawPath(body, tint, style = Stroke(width = 2.2f))

    g.windows.forEach { win ->
        val path = roundedPath(win.map(p), corner * 0.4f)
        drawPath(path, tint.copy(alpha = 0.12f))
        drawPath(path, tint.copy(alpha = 0.85f), style = Stroke(width = 1.6f))
    }
    drawLine(tint.copy(alpha = 0.45f), p(g.beltLine.first), p(g.beltLine.second), strokeWidth = 1.1f)
    g.doorLines.forEach { (a, b) -> drawLine(tint.copy(alpha = 0.55f), p(a), p(b), strokeWidth = 1.2f) }
    g.extras.forEach { (a, b) -> drawLine(tint.copy(alpha = 0.75f), p(a), p(b), strokeWidth = 2f) }
    g.spareWheel?.let { (c, r) ->
        drawCircle(tint.copy(alpha = 0.18f), radius = r * s, center = p(c))
        drawCircle(tint, radius = r * s, center = p(c), style = Stroke(width = 2f))
    }

    val head = roundedPath(g.headlight.map(p), corner * 0.15f)
    drawPath(head, tint.copy(alpha = 0.9f))
    g.drl?.let { (a, b) -> drawLine(Color.White.copy(alpha = 0.85f), p(a), p(b), strokeWidth = 2f) }
    drawPath(roundedPath(g.taillight.map(p), corner * 0.1f), Color(0xFFFF4D6D).copy(alpha = 0.9f))

    val spin = if (reduceMotion) 0f else time * 360f * 3f
    val spokes = if (design.styleYear < 1990) 4 else 5
    g.wheels.forEach { wc ->
        val c = p(wc)
        val r = g.wheelRadius * s
        drawCircle(background, radius = r + 3f, center = c)
        drawCircle(tint.copy(alpha = 0.25f), radius = r + 5f, center = c, style = Stroke(width = 8f))
        drawCircle(tint, radius = r, center = c, style = Stroke(width = 2.4f))
        drawCircle(tint.copy(alpha = 0.7f), radius = r * 0.6f, center = c, style = Stroke(width = 1.4f))
        for (i in 0 until spokes) {
            val a = Math.toRadians((spin + i * 360f / spokes).toDouble())
            drawLine(tint.copy(alpha = 0.8f), c, Offset(c.x + (r * 0.6f * cos(a)).toFloat(), c.y + (r * 0.6f * sin(a)).toFloat()), strokeWidth = 1.4f)
        }
    }
    drawLine(tint.copy(alpha = 0.4f), Offset(0f, groundY), Offset(w, groundY), strokeWidth = 1f)
}
