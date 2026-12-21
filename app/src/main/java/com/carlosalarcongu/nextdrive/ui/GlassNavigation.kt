package com.carlosalarcongu.nextdrive.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
 * Barra de navegación de cristal líquido: una lámina neutra que deja ver, desenfocada, la propia
 * pantalla que continúa por debajo (Android 12+). No añade color de la paleta: solo lo lleva el
 * icono de la pestaña activa. [overDark] = lo que hay detrás es oscuro aunque el tema sea claro.
 */
@Composable
fun GlassNavigationBar(items: List<GlassNavItem>, hazeState: HazeState, modifier: Modifier = Modifier, overDark: Boolean = LocalIsDarkTheme.current) {
    val shape = RoundedCornerShape(28.dp)
    val base = if (overDark) Color(0xFF0E1114) else Color.White
    // Sin desenfoque (Android 11 o anterior) hace falta más cuerpo para que se lean las etiquetas
    val tint = base.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (if (overDark) 0.30f else 0.42f) else 0.86f)
    val accent = if (overDark && !LocalIsDarkTheme.current) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.primary
    val idle = if (overDark) Color.White.copy(alpha = 0.82f) else Color.Black.copy(alpha = 0.72f)
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = GlassNavMargin)
            .fillMaxWidth()
            .height(GlassNavHeight)
            .clip(shape)
            .hazeChild(state = hazeState, style = HazeStyle(backgroundColor = base, tints = listOf(HazeTint(tint)), blurRadius = 14.dp, noiseFactor = 0.03f))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (overDark) 0.10f else 0.25f), Color.Transparent)))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (overDark) 0.35f else 0.9f), Color.White.copy(alpha = if (overDark) 0.08f else 0.3f))), shape),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val bubble by animateColorAsState(if (item.selected) (if (overDark) Color.White else Color.Black).copy(alpha = if (overDark) 0.14f else 0.07f) else Color.Transparent, label = "bubble")
            val content by animateColorAsState(if (item.selected) accent else idle, label = "content")
            Column(
                Modifier.weight(1f).fillMaxHeight().padding(4.dp).clip(RoundedCornerShape(22.dp)).background(bubble)
                    .selectable(selected = item.selected, role = Role.Tab, onClick = item.onClick),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(item.icon, contentDescription = null, tint = content)
                Text(item.label, color = content, style = MaterialTheme.typography.labelSmall, fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}
