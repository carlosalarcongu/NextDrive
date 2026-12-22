package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Vehicle

/** Dibujo de las paredes de cada ambiente. */
internal enum class WallDecor { NONE, STRIPS, BRICKS, PANELS, KERBS }

/** Ambientes del garaje. Todos son oscuros: los hologramas son de luz y sobre claro no se verían. */
enum class GarageTheme(
    val label: String, internal val wall: Color, internal val wallLow: Color, internal val ceiling: Color, internal val floor: Color, internal val floorFar: Color,
    internal val ground: Color, internal val door: Color, internal val pillar: Color, internal val lamp: Color, internal val bay: Color, internal val decor: WallDecor
) {
    INDUSTRIAL("Industrial", Color(0xFF1C2127), Color(0xFF262C33), Color(0xFF14181D), Color(0xFF15191E), Color(0xFF1B2026), Color(0xFF0E1114), Color(0xFF2A3038), Color(0xFF353C44), Color(0xFFF4FAFF), Color(0xFFF2C230), WallDecor.NONE),
    NEON("Neón", Color(0xFF1A1030), Color(0xFF28164A), Color(0xFF0E0820), Color(0xFF120B26), Color(0xFF1F1240), Color(0xFF0A0618), Color(0xFF2B1650), Color(0xFF3A2166), Color(0xFFFF6BE8), Color(0xFFFF4FD8), WallDecor.STRIPS),
    CONCESIONARIO("Concesionario", Color(0xFF2A3440), Color(0xFF3A4654), Color(0xFF1C242D), Color(0xFF1B232C), Color(0xFF2B3744), Color(0xFF11171E), Color(0xFF44525F), Color(0xFF56646F), Color(0xFFFFFFFF), Color(0xFFDDE6EE), WallDecor.PANELS),
    LADRILLO("Taller clásico", Color(0xFF3A231B), Color(0xFF4A2D22), Color(0xFF1D1411), Color(0xFF1E1916), Color(0xFF2B231E), Color(0xFF120E0C), Color(0xFF4B3A2C), Color(0xFF5A4433), Color(0xFFFFD9A0), Color(0xFFFFB74D), WallDecor.BRICKS),
    NAVE("Nave espacial", Color(0xFF0E2430), Color(0xFF14323F), Color(0xFF081720), Color(0xFF0A1820), Color(0xFF10303C), Color(0xFF061016), Color(0xFF16404E), Color(0xFF1F5463), Color(0xFFA8F6FF), Color(0xFF35E6FF), WallDecor.PANELS),
    MEDIANOCHE("Medianoche", Color(0xFF07090C), Color(0xFF0C0F13), Color(0xFF030405), Color(0xFF040506), Color(0xFF090C10), Color(0xFF000000), Color(0xFF0F1318), Color(0xFF161B21), Color(0xFFC9D6E2), Color(0xFF8A97A3), WallDecor.NONE),
    BOXES("Boxes de carreras", Color(0xFF1B1012), Color(0xFF2A1417), Color(0xFF0C0A0B), Color(0xFF111113), Color(0xFF1D1C1F), Color(0xFF09090A), Color(0xFF3A1518), Color(0xFF2B2B30), Color(0xFFFFFFFF), Color(0xFFFFFFFF), WallDecor.KERBS);

    companion object { fun of(key: String) = entries.firstOrNull { it.name == key } ?: INDUSTRIAL }
}

/** Color de las luces y guías. AUTO = el del coche que tienes delante. */
enum class GarageLight(val label: String, val color: Color?) {
    AUTO("Del coche", null), CIAN("Cian", Color(0xFF35E6FF)), VERDE("Verde", Color(0xFF5CFF9D)), AMBAR("Ámbar", Color(0xFFFFC145)),
    ROJO("Rojo", Color(0xFFFF5A5A)), VIOLETA("Violeta", Color(0xFFC58BFF)), BLANCO("Blanco", Color(0xFFF2F7FF));
    companion object { fun of(key: String) = entries.firstOrNull { it.name == key } ?: AUTO }
}

enum class GarageFloorStyle(val label: String) {
    LISO("Hormigón"), PULIDO("Pulido"), DAMERO("Damero");
    companion object { fun of(key: String) = entries.firstOrNull { it.name == key } ?: LISO }
}

/** Qué coche ocupa cada plaza; el primero preside el fondo. */
enum class GarageOrder(val label: String) {
    PRINCIPAL("Principal primero"), NOMBRE("Por nombre"), KILOMETROS("Más kilómetros"), ANTIGUEDAD("Más antiguos");

    fun sort(vehicles: List<Vehicle>): List<Vehicle> = when (this) {
        PRINCIPAL -> vehicles // la base de datos ya los da así: el principal y luego los más recientes
        NOMBRE -> vehicles.sortedBy { holoDisplayName(it).lowercase() }
        KILOMETROS -> vehicles.sortedByDescending { it.currentKm ?: 0 }
        ANTIGUEDAD -> vehicles.sortedBy { it.year ?: Int.MAX_VALUE }
    }
    companion object { fun of(key: String) = entries.firstOrNull { it.name == key } ?: PRINCIPAL }
}

/** Aspecto elegido para el garaje; lo usan la escena de la app y el widget. */
data class GarageStyle(val theme: GarageTheme = GarageTheme.INDUSTRIAL, val light: GarageLight = GarageLight.AUTO, val floor: GarageFloorStyle = GarageFloorStyle.LISO, val numbers: Boolean = true) {
    /** Luz de las guías del suelo. */
    fun accent(car: Color?): Color = light.color ?: car ?: HoloCyan
    /** Los fluorescentes toman un poco del color elegido, sin dejar de iluminar en blanco. */
    fun lamp(): Color = light.color?.let { lerp(theme.lamp, it, 0.45f) } ?: theme.lamp

    companion object {
        /** Con el tema Racing el garaje son siempre los boxes. */
        fun of(p: UserPrefs) = GarageStyle(if (p.isRacing) GarageTheme.BOXES else GarageTheme.of(p.garageTheme), GarageLight.of(p.garageLight), GarageFloorStyle.of(p.garageFloor), p.garageNumbers)
    }
}

/** Formulario de personalización. Cada toque se guarda y se ve al momento en el garaje que hay detrás. */
@Composable
internal fun GarageStyleForm(onPref: (String, Any) -> Unit, onReset: () -> Unit) {
    val prefs = LocalUserPrefs.current
    val feedback = rememberFeedback()
    fun pick(key: String, value: Any) { feedback(FeedbackType.SELECT); onPref(key, value) }

    if (prefs.isRacing) Text("El tema Racing convierte el garaje en boxes. El ambiente que elijas aquí se verá con los demás temas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    StyleTitle("Ambiente")
    TileGrid(GarageTheme.entries, 3) { t, m -> ThemeTile(t, GarageTheme.of(prefs.garageTheme) == t, m) { pick(PrefKeys.GARAGE_THEME, t.name) } }

    StyleTitle("Color de las luces")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        GarageLight.entries.forEach { l ->
            ColorSwatch(l.color?.let { listOf(it) } ?: listOf(HoloCyan, Color(0xFFFFC145), Color(0xFFC58BFF)), GarageLight.of(prefs.garageLight) == l, l.label) { pick(PrefKeys.GARAGE_LIGHT, l.name) }
        }
    }

    StyleTitle("Suelo")
    Chips(GarageFloorStyle.entries.map { it.name to it.label }, GarageFloorStyle.of(prefs.garageFloor).name) { pick(PrefKeys.GARAGE_FLOOR, it) }

    StyleTitle("Hologramas")
    Chips(HoloStyle.entries.map { it.name to it.label }, HoloStyle.of(prefs.holoStyle).name) { pick(PrefKeys.HOLO_STYLE, it) }
    Text(HoloStyle.of(prefs.holoStyle).hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

    StyleTitle("Orden de los coches")
    Chips(GarageOrder.entries.map { it.name to it.label }, GarageOrder.of(prefs.garageOrder).name) { pick(PrefKeys.GARAGE_ORDER, it) }

    Column {
        SwitchRow("Nombres sobre los coches", checked = prefs.garageNames, icon = Icons.Default.Label) { onPref(PrefKeys.GARAGE_NAMES, it) }
        SwitchRow("Números de plaza en el suelo", checked = prefs.garageNumbers, icon = Icons.Default.Numbers) { onPref(PrefKeys.GARAGE_NUMBERS, it) }
        SwitchRow("Últimos registros en el garaje", checked = prefs.garageRecents, icon = Icons.Default.History) { onPref(PrefKeys.GARAGE_RECENTS, it) }
    }
    TextButton(onClick = { feedback(FeedbackType.SELECT); onReset() }, modifier = Modifier.fillMaxWidth()) { Text("Volver al garaje original") }
}

@Composable
private fun StyleTitle(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun Chips(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) -> FilterChip(selected = key == selected, onClick = { onPick(key) }, label = { Text(label) }) }
    }
}

/** Miniatura del ambiente: techo con su lámpara, pared y suelo con la línea de plaza. */
@Composable
private fun ThemeTile(t: GarageTheme, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val name = tr(t.label)
    Column(
        modifier.clip(shape).border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }
    ) {
        Box(Modifier.fillMaxWidth().height(14.dp).background(t.ceiling), contentAlignment = Alignment.Center) { Box(Modifier.size(34.dp, 3.dp).background(t.lamp, CircleShape)) }
        Box(Modifier.fillMaxWidth().height(26.dp).background(Brush.horizontalGradient(listOf(t.wallLow, t.wall, t.wallLow))), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.fillMaxWidth().height(20.dp).background(Brush.verticalGradient(listOf(t.floorFar, t.floor))), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxWidth(0.6f).height(2.dp).background(t.bay)) }
        Text(t.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, modifier = Modifier.fillMaxWidth().padding(4.dp))
    }
}
