package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.ui.theme.LocalRacing
import com.carlosalarcongu.nextdrive.ui.theme.Racing
import com.carlosalarcongu.nextdrive.ui.theme.liquidRim

/*
 * Tarjeta de la app. Como pasa con [Text], tiene prioridad sobre la de Material dentro de este paquete, así
 * que todas las tarjetas ganan a la vez el canto de cristal líquido o el corte del tema Racing.
 */

@Composable
fun Card(
    modifier: Modifier = Modifier, shape: Shape = CardDefaults.shape, colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(), border: BorderStroke? = null, content: @Composable ColumnScope.() -> Unit
) {
    val s = viewShape(shape)
    androidx.compose.material3.Card(modifier.viewEdge(s), s, colors, elevation, border, content)
}

@Composable
fun Card(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = CardDefaults.shape, colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(), border: BorderStroke? = null, content: @Composable ColumnScope.() -> Unit
) {
    val s = viewShape(shape)
    androidx.compose.material3.Card(onClick = onClick, modifier = modifier.viewEdge(s), enabled = enabled, shape = s, colors = colors, elevation = elevation, border = border, content = content)
}

@Composable
private fun viewShape(shape: Shape): Shape = if (LocalRacing.current) MaterialTheme.shapes.medium else shape

/** Canto de cristal o, en Racing, una banda roja a la izquierda. */
private fun Modifier.viewEdge(shape: Shape): Modifier = composed {
    if (!LocalRacing.current) Modifier.liquidRim(shape)
    // La esquina inferior izquierda está cortada: la banda acaba antes
    else Modifier.drawWithContent { drawContent(); drawRect(Racing.Red, Offset.Zero, Size(3.dp.toPx(), (size.height - 14.dp.toPx()).coerceAtLeast(0f))) }
}
