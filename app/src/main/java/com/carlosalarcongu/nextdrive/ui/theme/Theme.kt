package com.carlosalarcongu.nextdrive.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Colores semánticos (bien / atención / mal) que cambian con el modo daltónico. */
@Immutable
data class StatusColors(val ok: Color, val warn: Color, val bad: Color, val info: Color)

/** Colores de las categorías de gasto. */
@Immutable
data class CategoryColors(val fuel: Color, val maintenance: Color, val breakdown: Color, val paperwork: Color, val other: Color) {
    fun forCategory(category: String): Color = when (category) {
        "Repostaje" -> fuel
        "Mantenimiento", "Pieza", "Consumible" -> maintenance
        "Avería" -> breakdown
        "Trámites" -> paperwork
        else -> other
    }
}

val LocalStatusColors = staticCompositionLocalOf { StatusColors(Color(0xFF2E7D32), Color(0xFFEF6C00), Color(0xFFC62828), Color(0xFF1565C0)) }
val LocalCategoryColors = staticCompositionLocalOf { CategoryColors(Color(0xFF257DE0), Color(0xFFF47230), Color(0xFFEC4647), Color(0xFF00B894), Color(0xFF8A8A8A)) }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** Lista de paletas disponibles (las tres primeras conservan sus claves originales). */
val PaletteKeys = listOf("VAMPIRIC", "FRUTAL", "MONOCROMÁTICO", "OCEANO", "ATARDECER", "DALTONICO", "DINAMICO")

private data class Seeds(
    val primaryLight: Color, val primaryDark: Color,
    val secondary: Color, val tertiary: Color,
    val bgLight: Color, val bgDark: Color,
    val cardLight: Color, val cardDark: Color,
    val errorLight: Color = Color(0xFFB3261E), val errorDark: Color = Color(0xFFF2B8B5)
)

private fun seedsFor(palette: String): Seeds = when (palette) {
    "RACING" -> Seeds(Racing.Red, Racing.Red, Racing.Yellow, Color(0xFFE8E8EC), Racing.Carbon, Racing.Carbon, Racing.Panel, Racing.Panel, Color(0xFFFF5A66), Color(0xFFFF7A84))
    "FRUTAL" -> Seeds(LightGrape, Color(0xFFCE93D8), LimeGreen, Color(0xFF7CB342), Color(0xFFF8F1FA), FruitBgDark, Color(0xFFEBDDF0), FruitCardDark)
    "MONOCROMÁTICO" -> Seeds(MonoDarkest, MonoLight, Color(0xFF424242), Color(0xFF616161), MonoWhite, MonoDarkest, Color(0xFFEEEEEE), MonoMedium, Color(0xFF424242), Color(0xFFBDBDBD))
    "OCEANO" -> Seeds(OceanBlue, OceanSky, OceanTeal, Color(0xFF26A69A), Color(0xFFF3F7FB), Color(0xFF0D1520), Color(0xFFDDE8F3), Color(0xFF16212E))
    "ATARDECER" -> Seeds(SunsetOrange, SunsetAmber, SunsetPink, Color(0xFFF06292), Color(0xFFFFF7F0), Color(0xFF1A120D), Color(0xFFF7E6D8), Color(0xFF271B14))
    "DALTONICO" -> Seeds(OkabeBlue, OkabeSky, OkabeOrange, OkabeGreen, Color(0xFFF7F9FB), Color(0xFF111418), Color(0xFFE3E9EF), Color(0xFF1C2127), OkabeVermillion, Color(0xFFFFB38A))
    else -> Seeds(BloodRed, Color(0xFFE53935), DgtYellow, LightBlood, Color(0xFFFAFAFA), NightGray, Color(0xFFECECEC), CardGray, Crimson, Color(0xFFFF8A80))
}

private fun onColorFor(c: Color): Color = if (c.luminance() > 0.42f) Color(0xFF111111) else Color.White

private fun buildScheme(dark: Boolean, s: Seeds, highContrast: Boolean): ColorScheme {
    val bg = when {
        highContrast && dark -> Color.Black
        highContrast -> Color.White
        dark -> s.bgDark
        else -> s.bgLight
    }
    val onBg = if (dark) Color(0xFFF5F5F5) else Color(0xFF141414)
    var primary = if (dark) s.primaryDark else s.primaryLight
    if (highContrast) primary = if (dark) lerp(primary, Color.White, 0.25f) else lerp(primary, Color.Black, 0.25f)
    val secondary = s.secondary
    val tertiary = s.tertiary
    val card = when {
        highContrast && dark -> Color(0xFF1A1A1A)
        highContrast -> Color(0xFFF0F0F0)
        dark -> s.cardDark
        else -> s.cardLight
    }
    val surface = if (dark) lerp(bg, Color.Black, 0.3f) else lerp(bg, Color.White, 0.6f)
    val onSurfaceVariant = if (highContrast) onBg else if (dark) Color(0xFFB8B8B8) else Color(0xFF4A4A4A)
    val outline = if (highContrast) onBg else if (dark) Color(0xFF5A5A5A) else Color(0xFF8A8A8A)
    val container = { c: Color -> if (dark) lerp(c, bg, 0.62f) else lerp(c, Color.White, 0.78f) }
    val onContainer = { c: Color -> if (dark) lerp(c, Color.White, 0.75f) else lerp(c, Color.Black, 0.6f) }
    val error = if (dark) s.errorDark else s.errorLight

    val step = { amount: Float -> if (dark) lerp(bg, Color.White, amount) else lerp(bg, Color.Black, amount) }

    return if (dark) darkColorScheme(
        primary = primary, onPrimary = onColorFor(primary),
        primaryContainer = container(primary), onPrimaryContainer = onContainer(primary),
        inversePrimary = s.primaryLight,
        secondary = secondary, onSecondary = onColorFor(secondary),
        secondaryContainer = container(secondary), onSecondaryContainer = onContainer(secondary),
        tertiary = tertiary, onTertiary = onColorFor(tertiary),
        tertiaryContainer = container(tertiary), onTertiaryContainer = onContainer(tertiary),
        background = bg, onBackground = onBg,
        surface = surface, onSurface = onBg,
        surfaceVariant = card, onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        inverseSurface = Color(0xFFE6E6E6), inverseOnSurface = Color(0xFF1A1A1A),
        error = error, onError = onColorFor(error),
        errorContainer = container(error), onErrorContainer = onContainer(error),
        outline = outline, outlineVariant = outline.copy(alpha = 0.5f).compositeOver(bg),
        surfaceBright = step(0.12f), surfaceDim = bg,
        surfaceContainerLowest = lerp(bg, Color.Black, 0.4f), surfaceContainerLow = step(0.03f),
        surfaceContainer = step(0.05f), surfaceContainerHigh = step(0.08f), surfaceContainerHighest = step(0.11f)
    ) else lightColorScheme(
        primary = primary, onPrimary = onColorFor(primary),
        primaryContainer = container(primary), onPrimaryContainer = onContainer(primary),
        inversePrimary = s.primaryDark,
        secondary = secondary, onSecondary = onColorFor(secondary),
        secondaryContainer = container(secondary), onSecondaryContainer = onContainer(secondary),
        tertiary = tertiary, onTertiary = onColorFor(tertiary),
        tertiaryContainer = container(tertiary), onTertiaryContainer = onContainer(tertiary),
        background = bg, onBackground = onBg,
        surface = surface, onSurface = onBg,
        surfaceVariant = card, onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        inverseSurface = Color(0xFF2A2A2A), inverseOnSurface = Color(0xFFF2F2F2),
        error = error, onError = onColorFor(error),
        errorContainer = container(error), onErrorContainer = onContainer(error),
        outline = outline, outlineVariant = outline.copy(alpha = 0.5f).compositeOver(bg),
        surfaceBright = Color.White, surfaceDim = step(0.08f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = step(0.02f),
        surfaceContainer = step(0.04f), surfaceContainerHigh = step(0.06f), surfaceContainerHighest = step(0.09f)
    )
}

private fun statusColorsFor(palette: String, dark: Boolean): StatusColors = if (palette == "DALTONICO") {
    if (dark) StatusColors(OkabeSky, OkabeOrange, Color(0xFFFF8F5A), OkabeSky)
    else StatusColors(OkabeBlue, Color(0xFFB07800), OkabeVermillion, OkabeBlue)
} else {
    if (dark) StatusColors(Color(0xFF66BB6A), Color(0xFFFFA726), Color(0xFFEF5350), Color(0xFF64B5F6))
    else StatusColors(Color(0xFF2E7D32), Color(0xFFE65100), Color(0xFFC62828), Color(0xFF1565C0))
}

/**
 * Colores de categoría validados con el script de la guía de visualización (separación para
 * daltonismo ≥ 12 en claro y oscuro, en este orden de apilado: avería, repostaje,
 * mantenimiento, trámites). Son los mismos en todas las paletas para que cada categoría
 * se reconozca siempre igual; "Otros" usa un gris neutro de contexto.
 */
private fun categoryColorsFor(dark: Boolean): CategoryColors = if (dark) {
    CategoryColors(fuel = Color(0xFF338CED), maintenance = Color(0xFFE76624), breakdown = Color(0xFFEB6263), paperwork = Color(0xFF00A888), other = Color(0xFF8A8A8A))
} else {
    CategoryColors(fuel = Color(0xFF257DE0), maintenance = Color(0xFFF47230), breakdown = Color(0xFFEC4647), paperwork = Color(0xFF00B894), other = Color(0xFF8A8A8A))
}

@Composable
fun NextDriveTheme(
    themeMode: String = "SYSTEM",
    palette: String = "VAMPIRIC",
    fontSizeStr: String = "MEDIANO",
    cardStyle: String = "SUAVE",
    highContrast: Boolean = false,
    boldText: Boolean = false,
    reduceMotion: Boolean = false,
    liquidGlass: Boolean = false,
    /** El tema Racing es siempre oscuro y trae su propia letra, formas y fondo. */
    racing: Boolean = palette == "RACING",
    content: @Composable () -> Unit
) {
    val darkTheme = when {
        racing || themeMode == "DARK" -> true
        themeMode == "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val solidScheme = if (racing) buildScheme(true, seedsFor("RACING"), highContrast)
    else if (palette == "DINAMICO" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !highContrast) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        buildScheme(darkTheme, seedsFor(if (palette == "DINAMICO") "OCEANO" else palette), highContrast)
    }
    // El alto contraste necesita fondos opacos: el cristal se desactiva con él
    val glass = liquidGlass && !highContrast && !racing
    val colorScheme = if (racing && !highContrast) racingScheme(solidScheme) else if (glass) glassify(solidScheme, darkTheme) else solidScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(
        LocalStatusColors provides statusColorsFor(palette, darkTheme),
        LocalCategoryColors provides categoryColorsFor(darkTheme),
        LocalReduceMotion provides reduceMotion,
        LocalIsDarkTheme provides darkTheme,
        LocalLiquidGlass provides glass,
        LocalRacing provides racing
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography(fontScaleFor(fontSizeStr), boldText).let { if (racing) racing(it) else it },
            shapes = if (racing) racingShapes else shapesFor(cardStyle),
            content = content
        )
    }
}
