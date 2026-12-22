package com.carlosalarcongu.nextdrive.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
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

    // Grosor de los trazos en proporción al dibujo: en pantallas densas no se quedan en un hilo
    val u = (s / 150f).coerceIn(0.7f, 2.6f)

    val body = roundedPath(g.body.map(p), corner)
    drawOval(Brush.radialGradient(listOf(tint.copy(alpha = 0.30f), Color.Transparent), center = Offset(w / 2, groundY), radius = w * 0.46f), topLeft = Offset(w * 0.04f, groundY - h * 0.05f), size = Size(w * 0.92f, h * 0.10f))
    listOf(18f to 0.04f, 11f to 0.09f, 6f to 0.18f, 3.6f to 0.32f).forEach { (sw, a) -> drawPath(body, tint.copy(alpha = a), style = Stroke(width = sw * u)) }
    drawPath(body, Brush.verticalGradient(listOf(tint.copy(alpha = 0.30f), tint.copy(alpha = 0.05f), tint.copy(alpha = 0.16f))))
    // Malla de la proyección, ceñida a la carrocería
    clipPath(body) {
        val b = body.getBounds(); val cell = s * 0.115f; val mesh = tint.copy(alpha = 0.10f)
        var y = b.top; while (y < b.bottom) { drawLine(mesh, Offset(b.left, y), Offset(b.right, y), strokeWidth = 0.7f * u); y += cell }
        var x = b.left; while (x < b.right) { drawLine(mesh, Offset(x, b.top), Offset(x, b.bottom), strokeWidth = 0.7f * u); x += cell }
    }
    drawPath(body, lerp(tint, Color.White, 0.25f), style = Stroke(width = 1.8f * u))

    g.pillarFill?.let { drawPath(roundedPath(it.map(p), corner * 0.3f), tint.copy(alpha = 0.30f)) }
    g.windows.forEach { win ->
        val path = roundedPath(win.map(p), corner * g.windowCorner)
        drawPath(path, background.copy(alpha = 0.55f))
        drawPath(path, tint.copy(alpha = 0.14f))
        // Reflejo diagonal en el cristal
        val b = path.getBounds()
        clipPath(path) {
            drawRect(Brush.linearGradient(0.30f to Color.Transparent, 0.42f to Color.White.copy(alpha = 0.20f), 0.50f to Color.Transparent, 0.56f to Color.White.copy(alpha = 0.10f), 0.62f to Color.Transparent, start = b.topLeft, end = b.bottomRight), topLeft = b.topLeft, size = b.size)
        }
        drawPath(path, tint.copy(alpha = 0.85f), style = Stroke(width = 1.4f * u))
    }
    drawLine(tint.copy(alpha = 0.45f), p(g.beltLine.first), p(g.beltLine.second), strokeWidth = 1.1f * u)
    g.doorLines.forEach { (a, b) -> drawLine(tint.copy(alpha = 0.55f), p(a), p(b), strokeWidth = 1.2f * u) }
    g.extras.forEach { (a, b) -> drawLine(tint.copy(alpha = 0.75f), p(a), p(b), strokeWidth = 2f * u) }
    // Firma de la marca y del modelo: líneas de carácter, caderas, tiradores, retrovisor y estribo
    g.creases.forEach { line ->
        val path = Path().apply { line.map(p).forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.6f * u))
        drawPath(path, tint.copy(alpha = 0.55f), style = Stroke(width = 3.5f * u))
    }
    g.haunches.forEach { arc ->
        val path = Path().apply { arc.map(p).forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(path, tint.copy(alpha = 0.6f), style = Stroke(width = 1.4f * u))
    }
    g.sill?.let { (a, b) -> drawLine(tint.copy(alpha = 0.5f), p(a), p(b), strokeWidth = 1.2f * u) }
    g.handles.forEach { (a, b) -> drawLine(tint.copy(alpha = 0.9f), p(a), p(b), strokeWidth = (if (g.signature?.language?.flushHandles == true) 1.2f else 3f) * u) }
    if (g.mirror.isNotEmpty()) {
        val m = roundedPath(g.mirror.map(p), corner * 0.1f)
        drawPath(m, tint.copy(alpha = 0.25f)); drawPath(m, tint.copy(alpha = 0.9f), style = Stroke(width = 1.4f * u))
    }
    g.spareWheel?.let { (c, r) ->
        drawCircle(tint.copy(alpha = 0.18f), radius = r * s, center = p(c))
        drawCircle(tint, radius = r * s, center = p(c), style = Stroke(width = 2f * u))
    }

    val head = roundedPath(g.headlight.map(p), corner * 0.15f)
    drawPath(head, tint.copy(alpha = 0.9f))
    g.drl?.let { (a, b) -> drawLine(Color.White.copy(alpha = 0.85f), p(a), p(b), strokeWidth = 2f * u) }
    g.drlLeg?.let { (a, b) -> drawLine(Color.White.copy(alpha = 0.85f), p(a), p(b), strokeWidth = 2f * u) }
    drawPath(roundedPath(g.taillight.map(p), corner * 0.1f), Color(0xFFFF4D6D).copy(alpha = 0.9f))

    val spin = if (reduceMotion) 0f else time * 360f * 3f
    val style = g.signature?.wheel ?: WheelStyle.FIVE
    g.wheels.forEach { wc ->
        val c = p(wc)
        val r = g.wheelRadius * s
        drawCircle(background, radius = r + 3f * u, center = c)
        drawCircle(tint.copy(alpha = 0.25f), radius = r + 5f * u, center = c, style = Stroke(width = 8f * u))
        drawCircle(tint, radius = r, center = c, style = Stroke(width = 2.4f * u))
        drawCircle(tint.copy(alpha = 0.7f), radius = r * 0.64f, center = c, style = Stroke(width = 1.4f * u))
        drawWheelSpokes(style, c, r * 0.64f, spin, tint, u)
        drawCircle(tint.copy(alpha = 0.9f), radius = r * 0.1f, center = c)
    }
    drawLine(tint.copy(alpha = 0.4f), Offset(0f, groundY), Offset(w, groundY), strokeWidth = 1f * u)
}

/** Radios de la llanta según su diseño (cada marca y modelo tiene el suyo). */
private fun DrawScope.drawWheelSpokes(style: WheelStyle, c: Offset, r: Float, spin: Float, tint: Color, u: Float) {
    fun ray(deg: Float, from: Float, to: Float, width: Float = 1.4f) {
        val a = Math.toRadians(deg.toDouble())
        drawLine(tint.copy(alpha = 0.8f), Offset(c.x + (from * cos(a)).toFloat(), c.y + (from * sin(a)).toFloat()), Offset(c.x + (to * cos(a)).toFloat(), c.y + (to * sin(a)).toFloat()), strokeWidth = width * u)
    }
    when (style) {
        WheelStyle.FIVE -> repeat(5) { ray(spin + it * 72f, r * 0.12f, r, 2.6f) }
        WheelStyle.SPLIT_FIVE -> repeat(5) { ray(spin + it * 72f - 5f, r * 0.15f, r); ray(spin + it * 72f + 5f, r * 0.15f, r) }
        WheelStyle.DOUBLE_FIVE -> repeat(5) { ray(spin + it * 72f - 9f, r * 0.15f, r, 1.8f); ray(spin + it * 72f + 9f, r * 0.15f, r, 1.8f) }
        WheelStyle.MULTI -> repeat(10) { ray(spin + it * 36f, r * 0.12f, r, 1.1f) }
        WheelStyle.Y_SPOKE -> repeat(5) {
            val base = spin + it * 72f
            ray(base, r * 0.12f, r * 0.55f, 2f); ray(base - 12f, r * 0.55f, r); ray(base + 12f, r * 0.55f, r)
        }
        WheelStyle.TURBINE -> repeat(8) {
            val a0 = spin + it * 45f
            val path = Path()
            (0..6).forEach { k ->
                val t = k / 6f
                val a = Math.toRadians((a0 + t * 38f).toDouble())
                val rr = r * (0.15f + 0.85f * t)
                val pt = Offset(c.x + (rr * cos(a)).toFloat(), c.y + (rr * sin(a)).toFloat())
                if (k == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            drawPath(path, tint.copy(alpha = 0.8f), style = Stroke(width = 1.3f * u))
        }
        WheelStyle.AERO -> {
            drawCircle(tint.copy(alpha = 0.22f), radius = r, center = c)
            repeat(4) { ray(spin + it * 90f, r * 0.55f, r * 0.85f, 3f) }
        }
        WheelStyle.MESH -> {
            repeat(12) { ray(spin + it * 30f, r * 0.12f, r, 0.9f) }
            drawCircle(tint.copy(alpha = 0.6f), radius = r * 0.55f, center = c, style = Stroke(width = 1f * u))
        }
        WheelStyle.STEEL -> {
            drawCircle(tint.copy(alpha = 0.18f), radius = r, center = c)
            repeat(6) { k -> val a = Math.toRadians((spin + k * 60f).toDouble()); drawCircle(tint.copy(alpha = 0.8f), radius = r * 0.1f, center = Offset(c.x + (r * 0.6f * cos(a)).toFloat(), c.y + (r * 0.6f * sin(a)).toFloat()), style = Stroke(width = 1.2f * u)) }
        }
    }
}

/** Silueta orientativa de una moto naked, mirando a la derecha, para motos sin foto. */
internal fun DrawScope.drawHoloMoto(tint: Color) {
    val s = size.height * 0.62f; val ground = size.height * 0.94f; val x0 = size.width / 2f - s * 0.95f
    fun p(x: Float, y: Float) = Offset(x0 + x * s, ground - y * s)
    val r = 0.30f; val u = (s / 90f).coerceIn(0.7f, 2.6f)
    listOf(p(r, r), p(1.60f, r)).forEach { c ->
        drawCircle(tint.copy(alpha = 0.15f), r * s, c, style = Stroke(10f * u))
        drawCircle(tint, r * s, c, style = Stroke(3f * u))
        drawCircle(tint.copy(alpha = 0.6f), r * s * 0.68f, c, style = Stroke(1.4f * u))
        for (k in 0 until 5) { val a = k * 1.2566f; drawLine(tint.copy(alpha = 0.6f), c, Offset(c.x + kotlin.math.cos(a) * r * s * 0.68f, c.y + kotlin.math.sin(a) * r * s * 0.68f), 1.6f * u) }
    }
    val body = roundedPath(listOf(p(0.10f, 0.92f), p(0.62f, 0.80f), p(0.82f, 0.98f), p(1.20f, 1.02f), p(1.34f, 0.84f), p(1.12f, 0.66f), p(1.18f, 0.32f), p(0.74f, 0.28f), p(0.66f, 0.58f)), s * 0.06f)
    drawPath(body, Brush.verticalGradient(listOf(tint.copy(alpha = 0.22f), tint.copy(alpha = 0.05f))))
    drawPath(body, tint, style = Stroke(2.2f * u))
    drawLine(tint, p(1.60f, r), p(1.26f, 1.06f), 3f * u) // horquilla
    drawLine(tint, p(1.26f, 1.06f), p(1.12f, 1.14f), 3f * u) // manillar
    drawLine(tint, p(r, r), p(0.80f, 0.42f), 3f * u) // basculante
    drawCircle(tint, s * 0.07f, p(1.40f, 0.92f), style = Stroke(2f * u)) // faro
}
