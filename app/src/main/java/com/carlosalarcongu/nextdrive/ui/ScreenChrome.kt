package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import com.carlosalarcongu.nextdrive.ui.theme.LocalLiquidGlass
import com.carlosalarcongu.nextdrive.ui.theme.LocalRacing
import com.carlosalarcongu.nextdrive.ui.theme.Racing
import com.carlosalarcongu.nextdrive.ui.theme.liquidPress
import com.carlosalarcongu.nextdrive.ui.theme.liquidRim
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Alto que ocupa el menú flotante sobre el contenido. Las pantallas llegan hasta el borde inferior
 * y dejan este hueco al final de su contenido, para que por debajo del cristal se vea la pantalla.
 */
val LocalBottomSpace = compositionLocalOf<Dp> { 0.dp }

/** Forma de los controles que flotan sobre el contenido. */
@Composable
private fun controlShape(): Shape = if (LocalRacing.current) MaterialTheme.shapes.small else CircleShape

@Composable
private fun controlFill(): Color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (LocalLiquidGlass.current) 0.66f else 0.88f)

@Composable
private fun controlEdge(shape: Shape): Modifier = when {
    LocalLiquidGlass.current -> Modifier.liquidRim(shape)
    LocalRacing.current -> Modifier.border(1.dp, Racing.Red.copy(alpha = 0.7f), shape)
    else -> Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), shape)
}

/** Botón redondo incrustado en la pantalla (sustituye a los de las antiguas barras superiores). */
@Composable
fun FloatingAction(icon: ImageVector, description: String, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }; val shape = controlShape()
    Box(
        modifier.size(48.dp).liquidPress(source).clip(shape).background(controlFill()).then(controlEdge(shape))
            .clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = tr(description), tint = tint) }
}

@Composable
fun SettingsAction(onClick: () -> Unit) = FloatingAction(Icons.Default.Settings, "Ajustes", onClick = onClick)

/** Selector de dos o más vistas en forma de píldora. */
@Composable
fun ViewSwitch(options: List<Triple<String, String, ImageVector>>, selected: String, modifier: Modifier = Modifier, describe: ((String) -> String)? = null, onSelect: (String) -> Unit) {
    val shape = controlShape()
    Row(
        modifier.height(48.dp).clip(shape).background(controlFill()).then(controlEdge(shape)).padding(4.dp).selectableGroup()
    ) {
        options.forEach { (key, label, icon) ->
            val on = key == selected
            val color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.weight(1f).fillMaxHeight().clip(shape)
                    .background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab) { onSelect(key) }.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = describe?.let { tr(it(key)) }, tint = color, modifier = Modifier.size(if (label.isEmpty()) 22.dp else 18.dp))
                if (label.isEmpty()) return@Row
                Spacer(Modifier.width(6.dp))
                Text(label, color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
