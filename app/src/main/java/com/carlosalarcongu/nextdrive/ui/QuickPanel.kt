package com.carlosalarcongu.nextdrive.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.LocalCategoryColors
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import com.carlosalarcongu.nextdrive.ui.theme.liquidRim

private val PanelShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

/**
 * Panel que sube desde abajo sobre el contenido oscurecido. Se cierra tocando fuera o con «atrás».
 * [peek] = ocupa solo la mitad y no oscurece, para ver detrás el efecto de lo que se cambia.
 */
@Composable
internal fun BoxScope.QuickPanel(visible: Boolean, title: String, onDismiss: () -> Unit, peek: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val still = LocalReduceMotion.current
    BackHandler(enabled = visible, onBack = onDismiss)
    AnimatedVisibility(visible, enter = if (still) EnterTransition.None else fadeIn(), exit = if (still) ExitTransition.None else fadeOut(), modifier = Modifier.matchParentSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (peek) 0f else 0.6f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = tr("Cerrar"), onClick = onDismiss))
    }
    AnimatedVisibility(
        visible, enter = if (still) EnterTransition.None else slideInVertically { it }, exit = if (still) ExitTransition.None else slideOutVertically { it },
        modifier = Modifier.align(Alignment.BottomCenter).padding(top = 48.dp).then(if (peek) Modifier.fillMaxHeight(0.55f) else Modifier)
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().liquidRim(PanelShape).clip(PanelShape)
                // Fondo opaco: con el cristal líquido los colores del tema son translúcidos y no se leía
                .background(MaterialTheme.colorScheme.background.copy(alpha = 1f)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 20.dp + LocalBottomSpace.current),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 4.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), CircleShape))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, tr("Cerrar"), tint = MaterialTheme.colorScheme.onSurface) }
            }
            content()
        }
    }
}

/** Todo lo que se puede apuntar, con los tipos más usados primero y del color de su categoría. */
@Composable
internal fun AddMenu(recent: List<InterventionKind>, electric: Boolean = false, onPick: (InterventionKind) -> Unit) {
    val colors = LocalCategoryColors.current
    KindTile(InterventionKind.REPOSTAJE, colors.forCategory(InterventionKind.REPOSTAJE.category), wide = true, electric = electric) { onPick(InterventionKind.REPOSTAJE) }
    val rest = InterventionKind.selectable - InterventionKind.REPOSTAJE
    val first = (recent.filter { it != InterventionKind.REPOSTAJE } + rest).distinct()
    TileGrid(first, 3) { k, m ->
        Column(
            m.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp)).background(categoryBrush(colors.forCategory(k.category)))
                .clickable(role = Role.Button) { onPick(k) }.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Icon(k.icon(), null, tint = Color.White, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(6.dp))
            Text(k.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 15.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ParkingForm(onSave: (Int) -> Unit) {
    var minutes by remember { mutableIntStateOf(0) }
    Text("¿Tienes un tique con hora? Te avisamos 15 minutos antes de que caduque.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TileGrid(Parking.QUICK_MINUTES, 5) { m, mod ->
        FilterChip(selected = minutes == m, onClick = { minutes = m }, modifier = mod, label = { Text(Parking.minutesLabel(m), textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth()) })
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
        FilledTonalIconButton(onClick = { minutes = (minutes - 15).coerceAtLeast(0) }) { Icon(Icons.Default.Remove, tr("15 minutos menos")) }
        Text(if (minutes == 0) "Sin aviso" else "%d:%02d h".format(minutes / 60, minutes % 60), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(160.dp))
        FilledTonalIconButton(onClick = { minutes = (minutes + 15).coerceAtMost(24 * 60) }) { Icon(Icons.Default.Add, tr("15 minutos más")) }
    }
    Button(onClick = { onSave(minutes) }, modifier = Modifier.fillMaxWidth().height(54.dp)) { Icon(Icons.Default.LocalParking, null); Spacer(Modifier.width(8.dp)); Text("Guardar aparcamiento") }
}

/** Kilómetros: sumar de un toque lo recorrido o escribir lo que marca el cuadro. */
@Composable
internal fun KmForm(vehicle: Vehicle, onSave: (Int) -> Unit) {
    val prefs = LocalUserPrefs.current
    var text by remember(vehicle.id) { mutableStateOf(kmInput(vehicle.currentKm, prefs)) }
    OutlinedTextField(
        value = text, onValueChange = { text = it.filter(Char::isDigit).take(7) }, label = { Text("Odómetro (${prefs.distUnit})") }, leadingIcon = { Icon(Icons.Default.Speed, null) },
        textStyle = MaterialTheme.typography.headlineSmall, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(10, 50, 100, 500).forEach { n ->
            FilledTonalButton(onClick = { text = ((text.toIntOrNull() ?: 0) + n).toString() }, contentPadding = PaddingValues(4.dp), modifier = Modifier.weight(1f)) { Text("+$n") }
        }
    }
    val km = parseKm(text, prefs, vehicle.currentKm)
    if (km != null && km < (vehicle.currentKm ?: 0)) Text("Es menos de lo que tenía guardado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    Button(onClick = { km?.let(onSave) }, enabled = km != null, modifier = Modifier.fillMaxWidth().height(54.dp)) { Icon(Icons.Default.Check, null); Spacer(Modifier.width(8.dp)); Text("Guardar") }
}

@Composable
internal fun QuickAction(label: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(categoryBrush(color)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}
