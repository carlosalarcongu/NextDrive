package com.carlosalarcongu.nextdrive.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** true cuando la interfaz de cristal líquido está activa. */
val LocalLiquidGlass = staticCompositionLocalOf { false }

/** Color base sobre el que flotan los paneles de cristal (también para las barras del sistema). */
fun glassBase(scheme: ColorScheme, dark: Boolean): Color =
    if (dark) lerp(Color(0xFF070A10), scheme.primary, 0.06f) else lerp(Color(0xFFF3F5FA), scheme.primary, 0.05f)

/**
 * Esquema de color "cristal": el fondo se vuelve transparente (se ve el fondo fluido) y las
 * superficies, translúcidas. Lo que debe leerse sobre cualquier cosa (diálogos, menús, hojas)
 * se mantiene casi opaco.
 */
fun glassify(s: ColorScheme, dark: Boolean): ColorScheme {
    val base = glassBase(s, dark)
    val frost = if (dark) Color.White else Color.White
    fun pane(alpha: Float, lift: Float) = lerp(base, frost, lift).copy(alpha = alpha)
    return s.copy(
        background = Color.Transparent,
        surface = Color.Transparent,
        surfaceVariant = if (dark) pane(0.50f, 0.10f) else pane(0.55f, 0.75f),
        surfaceContainerLowest = if (dark) pane(0.35f, 0.04f) else pane(0.45f, 0.9f),
        surfaceContainerLow = if (dark) pane(0.94f, 0.07f) else pane(0.96f, 0.85f), // hojas inferiores
        surfaceContainer = if (dark) pane(0.94f, 0.09f) else pane(0.96f, 0.9f), // menús desplegables
        surfaceContainerHigh = if (dark) pane(0.97f, 0.11f) else pane(0.98f, 0.92f), // diálogos
        surfaceContainerHighest = if (dark) pane(0.48f, 0.12f) else pane(0.58f, 0.8f), // tarjetas
        primaryContainer = s.primaryContainer.copy(alpha = 0.72f),
        secondaryContainer = s.secondaryContainer.copy(alpha = 0.72f),
        tertiaryContainer = s.tertiaryContainer.copy(alpha = 0.72f),
        outlineVariant = s.outlineVariant.copy(alpha = 0.5f)
    )
}

/**
 * Fondo fluido de la app: manchas de color de la paleta que se desplazan despacio bajo los
 * paneles de cristal (quietas si se reducen las animaciones).
 */
@Composable
fun LiquidGlassBackground(base: Color, colors: List<Color>, reduceMotion: Boolean, dark: Boolean, modifier: Modifier = Modifier) {
    val t = if (reduceMotion) 0.2f else {
        val infinite = rememberInfiniteTransition(label = "liquid")
        val v by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Reverse), label = "t")
        v
    }
    Canvas(modifier.fillMaxSize().background(base)) {
        val w = size.width; val h = size.height; val r = max(w, h)
        val a = (t * 2 * Math.PI).toFloat()
        val blobs = listOf(
            Triple(Offset(w * (0.15f + 0.10f * cos(a)), h * (0.12f + 0.06f * sin(a))), r * 0.65f, colors.getOrElse(0) { Color.Cyan }),
            Triple(Offset(w * (0.95f - 0.12f * sin(a)), h * (0.45f + 0.10f * cos(a))), r * 0.60f, colors.getOrElse(1) { Color.Magenta }),
            Triple(Offset(w * (0.30f + 0.15f * sin(a * 0.7f)), h * (0.95f - 0.05f * cos(a))), r * 0.70f, colors.getOrElse(2) { Color.Blue })
        )
        val strength = if (dark) 0.30f else 0.22f
        blobs.forEach { (c, radius, color) ->
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = strength), color.copy(alpha = strength * 0.35f), Color.Transparent), center = c, radius = radius), radius = radius, center = c)
        }
        // Brillo diagonal suave, como el reflejo de una lámina de cristal
        drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) 0.03f else 0.10f), Color.Transparent, Color.White.copy(alpha = if (dark) 0.02f else 0.06f)), start = Offset.Zero, end = Offset(w, h)))
    }
}

/**
 * Panel de cristal: relleno translúcido con degradado y un borde que capta la luz arriba
 * (reflejo especular) y se apaga abajo.
 */
fun Modifier.glassPanel(shape: Shape, tint: Color? = null): Modifier = composed {
    val dark = LocalIsDarkTheme.current
    val accent = tint ?: MaterialTheme.colorScheme.primary
    val fillTop = if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.55f)
    val fillBottom = if (dark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.30f)
    this
        .background(Brush.verticalGradient(listOf(fillTop.compositeOver(accent.copy(alpha = 0.06f)), fillBottom)), shape)
        .border(
            width = androidx.compose.ui.unit.Dp(1f),
            brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.35f else 0.9f), Color.White.copy(alpha = 0.04f), accent.copy(alpha = 0.25f))),
            shape = shape
        )
}
