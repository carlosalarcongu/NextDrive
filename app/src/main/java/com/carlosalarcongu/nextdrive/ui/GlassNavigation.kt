package com.carlosalarcongu.nextdrive.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import com.carlosalarcongu.nextdrive.ui.theme.liquidLens
import com.carlosalarcongu.nextdrive.ui.theme.liquidPress
import com.carlosalarcongu.nextdrive.ui.theme.liquidRim
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.ui.theme.LocalIsDarkTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

data class GlassNavItem(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

/** Altura de la barra flotante (sin el margen ni la barra del sistema). */
val GlassNavHeight = 64.dp
/** Margen por encima y por debajo de la barra flotante. */
val GlassNavMargin = 8.dp

/**
 * Barra de navegación de cristal líquido: una píldora que deja ver, curvada y desenfocada, la propia
 * pantalla que continúa por debajo. En Android 13+ el canto refracta como una gota; en Android 12 solo
 * desenfoca, y antes es translúcida. No añade color de la paleta: solo lo lleva el icono de la pestaña
 * activa. [overDark] = lo que hay detrás es oscuro aunque el tema sea claro.
 */
@Composable
fun GlassNavigationBar(items: List<GlassNavItem>, hazeState: HazeState, modifier: Modifier = Modifier, overDark: Boolean = LocalIsDarkTheme.current) {
    val shape = CircleShape
    val base = if (overDark) Color(0xFF0E1114) else Color.White
    // Sin desenfoque (Android 11 o anterior) hace falta más cuerpo para que se lean las etiquetas
    val tint = base.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (if (overDark) 0.42f else 0.52f) else 0.86f)
    val accent = if (overDark && !LocalIsDarkTheme.current) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.primary
    val idle = if (overDark) Color.White.copy(alpha = 0.86f) else Color.Black.copy(alpha = 0.76f)
    // La burbuja se estira al salir y se recoge al llegar: su canto delantero va más rápido que el trasero
    val selected = items.indexOfFirst { it.selected }
    val place = remember { intArrayOf(0) }; if (selected >= 0) place[0] = selected
    val target = place[0].toFloat()
    val still = LocalReduceMotion.current
    val previous = remember { floatArrayOf(target) }; val right = remember(target) { (target >= previous[0]).also { previous[0] = target } }
    val quick = if (still) snap<Float>() else spring(0.82f, 700f); val slow = if (still) snap<Float>() else spring(0.72f, 260f)
    val start by animateFloatAsState(target, if (right) slow else quick, label = "arranque")
    val end by animateFloatAsState(target + 1f, if (right) quick else slow, label = "llegada")
    val shown by animateFloatAsState(if (selected >= 0) 1f else 0f, if (still) snap() else spring(), label = "burbuja")
    Box(modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = GlassNavMargin).widthIn(max = 520.dp).fillMaxWidth().height(GlassNavHeight)) {
        // Fondo aparte: la lente curva lo de detrás, no los iconos
        Box(
            Modifier.matchParentSize().liquidLens(GlassNavHeight / 2).clip(shape)
                .hazeChild(state = hazeState, style = HazeStyle(backgroundColor = base, tints = listOf(HazeTint(tint)), blurRadius = 11.dp, noiseFactor = 0f))
        )
        Row(
            Modifier.matchParentSize().clip(shape).drawBehind {
                if (shown <= 0f) return@drawBehind
                val w = size.width / items.size; val gap = 5.dp.toPx(); val from = w * minOf(start, end - 0.5f) + gap; val to = w * maxOf(end, start + 0.5f) - gap
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - to else from
                val at = Offset(x, gap); val s = Size(to - from, size.height - gap * 2); val r = CornerRadius(s.height / 2)
                drawRoundRect((if (overDark) Color.White else Color.Black).copy(alpha = (if (overDark) 0.15f else 0.07f) * shown), at, s, r)
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = (if (overDark) 0.45f else 0.9f) * shown), Color.White.copy(alpha = 0.05f * shown))), at, s, r, style = Stroke(1.dp.toPx()))
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val content by animateColorAsState(if (item.selected) accent else idle, label = "content")
                val source = remember { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(4.dp).clip(shape)
                        .selectable(selected = item.selected, interactionSource = source, indication = LocalIndication.current, role = if (selected >= 0) Role.Tab else Role.Button, onClick = item.onClick).liquidPress(source),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(item.icon, contentDescription = null, tint = content)
                    Text(item.label, color = content, style = MaterialTheme.typography.labelSmall, fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // El canto va por encima de todo y no recoge toques
        Box(Modifier.matchParentSize().liquidRim(shape))
    }
}
