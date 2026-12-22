package com.carlosalarcongu.nextdrive.ui.theme

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** true con el tema Racing. */
val LocalRacing = staticCompositionLocalOf { false }

/** Colores del tema Racing. Los de los cronos son los de la retransmisión de una carrera. */
object Racing {
    val Red = Color(0xFFFF1E2D); val Yellow = Color(0xFFFFD400); val Green = Color(0xFF19E37A); val Purple = Color(0xFFC46BFF)
    val Carbon = Color(0xFF0B0B0D); val Panel = Color(0xFF17171B); val Line = Color(0xFF34343B); val White = Color(0xFFF5F5F7); val Grey = Color(0xFFA9A9B3)
}

/** Esquinas cortadas en diagonal, como las piezas de un alerón. */
internal val racingShapes = Shapes(
    extraSmall = CutCornerShape(topEnd = 4.dp, bottomStart = 4.dp), small = CutCornerShape(topEnd = 8.dp, bottomStart = 8.dp),
    medium = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp), large = CutCornerShape(topEnd = 18.dp, bottomStart = 18.dp), extraLarge = CutCornerShape(topEnd = 24.dp, bottomStart = 24.dp)
)

/** Titulares y etiquetas en cursiva y muy gruesos; el texto corrido se queda recto para leerlo bien. */
internal fun racing(t: Typography): Typography {
    fun TextStyle.fast(w: FontWeight = FontWeight.Black) = copy(fontStyle = FontStyle.Italic, fontWeight = w)
    return t.copy(
        displayLarge = t.displayLarge.fast(), displayMedium = t.displayMedium.fast(), displaySmall = t.displaySmall.fast(),
        headlineLarge = t.headlineLarge.fast(), headlineMedium = t.headlineMedium.fast(), headlineSmall = t.headlineSmall.fast(),
        titleLarge = t.titleLarge.fast(), titleMedium = t.titleMedium.fast(), titleSmall = t.titleSmall.fast(FontWeight.ExtraBold),
        labelLarge = t.labelLarge.fast(FontWeight.ExtraBold).copy(letterSpacing = 1.2.sp), labelMedium = t.labelMedium.fast(FontWeight.Bold), labelSmall = t.labelSmall.fast(FontWeight.Bold)
    )
}

/** Fondo transparente para que se vea la fibra de carbono; con alto contraste no se toca. */
internal fun racingScheme(s: ColorScheme): ColorScheme = s.copy(background = Color.Transparent, surface = Color.Transparent)

/** Fibra de carbono con el resplandor de las luces de freno. Se pinta una vez y no gasta batería. */
@Composable
fun RacingBackground(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxSize().drawWithCache {
    val cell = 4.dp.toPx().toInt().coerceAtLeast(3); val tile = cell * 2
    val weave = ImageBitmap(tile, tile); val canvas = Canvas(weave); val paint = Paint()
    // Dos mechones cruzados por baldosa, cada uno iluminado desde un lado
    for (ix in 0..1) for (iy in 0..1) for (k in 0 until cell) {
        val along = (ix + iy) % 2 == 0; val lit = 0.045f + 0.055f * k / cell
        paint.color = Color.White.copy(alpha = lit)
        if (along) canvas.drawRect(ix * cell.toFloat(), (iy * cell + k).toFloat(), (ix + 1) * cell.toFloat(), (iy * cell + k + 1).toFloat(), paint)
        else canvas.drawRect((ix * cell + k).toFloat(), iy * cell.toFloat(), (ix * cell + k + 1).toFloat(), (iy + 1) * cell.toFloat(), paint)
    }
    val carbon = ShaderBrush(ImageShader(weave, TileMode.Repeated, TileMode.Repeated))
    val w = size.width; val h = size.height
    val glow = Brush.radialGradient(listOf(Racing.Red.copy(alpha = 0.26f), Color.Transparent), center = Offset(w, 0f), radius = w * 0.95f)
    val low = Brush.radialGradient(listOf(Racing.Red.copy(alpha = 0.14f), Color.Transparent), center = Offset(0f, h), radius = w * 0.9f)
    val stripe = Path().apply { moveTo(w * 0.72f, 0f); lineTo(w * 0.80f, 0f); lineTo(w * 0.80f - h * 0.35f, h); lineTo(w * 0.72f - h * 0.35f, h); close() }
    val thin = Path().apply { moveTo(w * 0.83f, 0f); lineTo(w * 0.845f, 0f); lineTo(w * 0.845f - h * 0.35f, h); lineTo(w * 0.83f - h * 0.35f, h); close() }
    onDrawBehind {
        drawRect(Racing.Carbon); drawRect(carbon); drawRect(glow); drawRect(low)
        drawPath(stripe, Racing.Red.copy(alpha = 0.07f)); drawPath(thin, Color.White.copy(alpha = 0.05f))
    }
})
