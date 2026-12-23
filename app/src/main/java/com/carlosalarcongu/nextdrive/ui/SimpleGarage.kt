package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddRoad
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.theme.fontScaleFor

/**
 * El garaje sin 3D: una ficha por coche, con todo escrito y botones grandes. No hay gestos que
 * aprender (ni arrastrar, ni pellizcar, ni mantener pulsado) y sigue el tema, la letra y el contraste
 * elegidos. Se activa en Ajustes > Vistas de inicio.
 */
@Composable
internal fun SimpleGarage(
    vehicles: List<Vehicle>,
    loading: Boolean,
    recent: List<Expense>,
    onOpen: (Vehicle) -> Unit,
    onQuickRefuel: (Vehicle) -> Unit,
    onQuickKm: (Vehicle) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onRecent: () -> Unit,
    onSmartView: (() -> Unit)?,
    onOpenExpense: (Expense) -> Unit,
    onEdit: (Vehicle) -> Unit,
    onDelete: (Vehicle) -> Unit,
    onMain: (Vehicle) -> Unit
) {
    // Aquí no hay coches que aparcar: si luego se pasa al 3D, ya no toca la entrada
    LaunchedEffect(Unit) { GarageIntro.pending = false }
    val owner = LocalUserPrefs.current.ownerName.trim()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp
    LazyVerticalGrid(
        columns = GridCells.Adaptive(340.dp), modifier = Modifier.fillMaxSize().testTag("garaje-sencillo"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = 16.dp + LocalBottomSpace.current),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val whole: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        item(key = "cabecera", span = whole) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (owner.isEmpty()) "Garaje" else "Garaje de $owner", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.semantics { heading() })
                    if (vehicles.isNotEmpty()) Text(if (vehicles.size == 1) "1 vehículo" else "${vehicles.size} vehículos", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onSmartView != null) FloatingAction(Icons.Default.AutoAwesome, "Vista inteligente", onClick = onSmartView)
                SettingsAction(onSettings)
            }
        }
        if (loading) item(key = "cargando", span = whole) { Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) { SpeedometerLoader() } }
        else if (vehicles.isEmpty()) item(key = "vacio", span = whole) {
            EmptyState(Icons.Default.DirectionsCar, "Tu garaje está vacío", "Añade tu primer vehículo para empezar a llevar sus gastos y revisiones.", actionLabel = "Añadir vehículo", onAction = onAdd)
        } else {
            items(vehicles, key = { it.id }) { v ->
                SimpleCarCard(v, { onOpen(v) }, { onQuickKm(v) }, { onQuickRefuel(v) }, { onMain(v) }, { onEdit(v) }, { onDelete(v) })
            }
            item(key = "nuevo", span = whole) {
                OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(8.dp))
                    Text("Añadir vehículo", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (recent.isNotEmpty()) item(key = "registros", span = whole) { GarageRecent(recent, vehicles, HoloCyan, onRecent, onOpenExpense) }
        }
    }
}

@Composable
private fun SimpleCarCard(v: Vehicle, onOpen: () -> Unit, onKm: () -> Unit, onRefuel: () -> Unit, onMain: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val prefs = LocalUserPrefs.current
    val name = holoDisplayName(v); val electric = Charging.isElectric(v)
    Card(
        Modifier.fillMaxWidth().testTag("ficha-${v.id}"), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = if (prefs.highContrast) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.outline) else null
    ) {
        BoxWithConstraints {
            // Con letra grande cabe menos: primero se quita el dibujo y luego los botones pasan a ir uno debajo de otro
            val room = maxWidth / (LocalDensity.current.fontScale * fontScaleFor(prefs.fontSize))
            Column {
                Row(verticalAlignment = Alignment.Top) {
                    Row(
                        Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = tr("Abrir panel"), onClick = onOpen).heightIn(min = 96.dp).padding(start = 16.dp, top = 16.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (room >= 280.dp) Box(Modifier.size(width = 104.dp, height = 76.dp).clip(MaterialTheme.shapes.medium).background(HoloBackground)) {
                            // El dibujo solo ayuda a reconocerlo: lo que dice ya está escrito al lado
                            VehicleHologram(
                                v, remember(v.colorHex) { parseHoloColor(v.colorHex) ?: HoloCyan }, Modifier.fillMaxSize().semantics { hideFromAccessibility() },
                                interactive = false, showStage = false, scanIn = false
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text(formatDistance(v.currentKm, prefs), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            if (!v.licensePlate.isNullOrBlank()) Text(v.licensePlate.uppercase(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (v.isFavorite) Note(Icons.Default.Star, "Principal")
                            if (v.parkingLat != null) Note(Icons.Default.LocalParking, "Aparcamiento guardado")
                        }
                    }
                    CarMenu(name, v.isFavorite, onMain, onEdit, onDelete)
                }
                val stacked = room < 300.dp
                @Composable fun Buttons(m: Modifier) {
                    BigAction("Kilómetros", name, Icons.Default.AddRoad, m, onKm)
                    BigAction(if (electric) "Recargar" else "Repostar", name, if (electric) Icons.Default.EvStation else Icons.Default.LocalGasStation, m, onRefuel)
                }
                val edge = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                if (stacked) Column(edge, verticalArrangement = Arrangement.spacedBy(8.dp)) { Buttons(Modifier.fillMaxWidth()) }
                else Row(edge, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Buttons(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Note(icon: ImageVector, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
}

/** Botón ancho con su nombre escrito; el lector de pantalla dice además de qué coche es. */
@Composable
private fun BigAction(label: String, car: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val spoken = tr(label) + ": " + car
    // Con alto contraste, blanco sobre negro (o al revés): el color del tema puede quedarse corto
    val colors = if (LocalUserPrefs.current.highContrast) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.onBackground, MaterialTheme.colorScheme.background) else ButtonDefaults.buttonColors()
    Button(onClick = onClick, modifier = modifier.heightIn(min = 56.dp).semantics { contentDescription = spoken }, colors = colors, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** Lo que en el garaje 3D sale al mantener pulsado, aquí detrás de un botón y con sus nombres. */
@Composable
private fun CarMenu(car: String, main: Boolean, onMain: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    @Composable fun Option(text: String, icon: ImageVector, color: Color = MaterialTheme.colorScheme.onSurface, action: () -> Unit) = DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = color) }, leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
        onClick = { open = false; action() }, modifier = Modifier.heightIn(min = 52.dp)
    )
    Box(Modifier.padding(4.dp)) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.MoreVert, contentDescription = tr("Más opciones") + ": " + car, tint = MaterialTheme.colorScheme.onSurface) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Option(if (main) "Quitar como principal" else "Poner como principal", if (main) Icons.Default.Star else Icons.Default.StarBorder, action = onMain)
            Option("Editar", Icons.Default.Edit, action = onEdit)
            Option("Borrar", Icons.Default.Delete, MaterialTheme.colorScheme.error, onDelete)
        }
    }
}
