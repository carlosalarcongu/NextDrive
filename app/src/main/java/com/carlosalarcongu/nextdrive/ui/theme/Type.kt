package com.carlosalarcongu.nextdrive.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

private val base = Typography()

/** Tipografía base de NextDrive: sans-serif con aire técnico en etiquetas. */
val Typography = Typography(
    displaySmall = base.displaySmall.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = 0.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = 0.sp),
    titleMedium = base.titleMedium.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = FontFamily.SansSerif),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.2.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = FontFamily.SansSerif),
    bodySmall = base.bodySmall.copy(fontFamily = FontFamily.SansSerif),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 1.sp),
    labelMedium = base.labelMedium.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.6.sp),
    labelSmall = base.labelSmall.copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.6.sp)
)

fun fontScaleFor(key: String): Float = when (key) {
    "PEQUEÑO" -> 0.85f
    "GRANDE" -> 1.15f
    "MUY_GRANDE" -> 1.3f
    "ENORME" -> 1.5f
    else -> 1.0f // MEDIANO
}

private fun TextUnit.times(f: Float): TextUnit = if (this == TextUnit.Unspecified) this else this * f

private fun FontWeight?.bolder(): FontWeight = when {
    this == null -> FontWeight.Medium
    this.weight < 500 -> FontWeight.Medium
    this.weight < 600 -> FontWeight.SemiBold
    else -> FontWeight.ExtraBold
}

private fun TextStyle.adjust(scale: Float, bold: Boolean): TextStyle = copy(
    fontSize = fontSize.times(scale),
    lineHeight = lineHeight.times(scale),
    fontWeight = if (bold) fontWeight.bolder() else fontWeight
)

/** Escala TODOS los estilos (antes solo se escalaban algunos) y aplica el modo "texto en negrita". */
fun scaledTypography(scale: Float, bold: Boolean): Typography = with(Typography) {
    Typography(
        displayLarge = displayLarge.adjust(scale, bold), displayMedium = displayMedium.adjust(scale, bold), displaySmall = displaySmall.adjust(scale, bold),
        headlineLarge = headlineLarge.adjust(scale, bold), headlineMedium = headlineMedium.adjust(scale, bold), headlineSmall = headlineSmall.adjust(scale, bold),
        titleLarge = titleLarge.adjust(scale, bold), titleMedium = titleMedium.adjust(scale, bold), titleSmall = titleSmall.adjust(scale, bold),
        bodyLarge = bodyLarge.adjust(scale, bold), bodyMedium = bodyMedium.adjust(scale, bold), bodySmall = bodySmall.adjust(scale, bold),
        labelLarge = labelLarge.adjust(scale, bold), labelMedium = labelMedium.adjust(scale, bold), labelSmall = labelSmall.adjust(scale, bold)
    )
}
