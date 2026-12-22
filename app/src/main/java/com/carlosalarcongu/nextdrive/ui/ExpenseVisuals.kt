package com.carlosalarcongu.nextdrive.ui

import android.app.DatePickerDialog
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors
import java.util.Calendar

/** Piezas visuales compartidas por los formularios de gastos (intervenciones y repostajes). */

/** Degradado de cada categoría; se oscurece lo bastante para que el texto blanco se lea siempre. */
internal fun categoryBrush(color: Color): Brush =
    Brush.linearGradient(listOf(lerp(color, Color.Black, 0.22f), lerp(color, Color.Black, 0.55f)))

/** Mosaico de un tipo de gasto: color de su categoría, icono y una marca de agua gigante. */
@Composable
internal fun KindTile(kind: InterventionKind, color: Color, modifier: Modifier = Modifier, wide: Boolean = false, electric: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val icon = if (electric) Icons.Default.EvStation else kind.icon()
    Box(
        modifier.fillMaxWidth().height(if (wide) 116.dp else 142.dp).clip(shape).background(categoryBrush(color))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f))), shape)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.13f), modifier = Modifier.align(Alignment.BottomEnd).offset(x = 18.dp, y = 18.dp).size(if (wide) 130.dp else 112.dp).rotate(-14f))
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Column {
                Text(if (electric) "Recarga" else kind.label, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 19.sp)
                Text(if (electric) "En casa, en la calle o en el trabajo" else kind.hint, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp)
            }
        }
    }
}

/** Cabecera del formulario: qué se registra, de qué vehículo y el importe en grande, editable. */
@Composable
internal fun ExpenseHero(
    color: Color, icon: ImageVector, title: String, vehicleName: String, amount: String, amountLabel: String,
    onAmount: ((String) -> Unit)?, supporting: String? = null, onChangeKind: (() -> Unit)? = null, extra: @Composable ColumnScope.() -> Unit = {}
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(categoryBrush(color))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.05f))), shape)
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.10f), modifier = Modifier.align(Alignment.TopEnd).offset(x = 26.dp, y = (-10).dp).size(170.dp).rotate(-14f))
        Column(Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (onChangeKind != null) Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onChangeKind) else Modifier
            ) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    if (vehicleName.isNotBlank()) Text(vehicleName, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
                }
                if (onChangeKind != null) { Spacer(Modifier.width(10.dp)); Icon(Icons.Default.SwapHoriz, null, tint = Color.White.copy(alpha = 0.8f)) }
            }
            Spacer(Modifier.height(8.dp))
            val big = MaterialTheme.typography.displayMedium.copy(color = Color.White, fontWeight = FontWeight.Bold)
            if (onAmount != null) TextField(
                value = amount, onValueChange = onAmount, singleLine = true, textStyle = big,
                label = { Text(amountLabel) },
                placeholder = { Text("0,00", style = big.copy(color = Color.White.copy(alpha = 0.35f))) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedLabelColor = Color.White, unfocusedLabelColor = Color.White.copy(alpha = 0.85f), cursorColor = Color.White,
                    focusedIndicatorColor = Color.White, unfocusedIndicatorColor = Color.White.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) else Text(amount, style = big, maxLines = 1, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            supporting?.let { Text(it, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp, top = 4.dp)) }
            extra()
        }
    }
}

/** Tarjeta que agrupa campos relacionados, con su icono y título. */
@Composable
internal fun FormSection(title: String, icon: ImageVector, color: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = color, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

/** Botón-pieza con dibujo: se ilumina con el color de la categoría al elegirlo. */
@Composable
internal fun ItemTile(label: String, icon: ImageVector, selected: Boolean, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) color.copy(alpha = 0.24f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.heightIn(min = 92.dp).clip(shape).background(bg)
            .border(if (selected) 2.dp else 1.dp, if (selected) color else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), shape)
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
        }
        if (selected) Icon(Icons.Default.CheckCircle, null, tint = color, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
    }
}

/** Rejilla de [columns] columnas iguales dentro de una pantalla que ya se desplaza. */
@Composable
internal fun <T> TileGrid(items: List<T>, columns: Int, content: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { content(it, Modifier.weight(1f).fillMaxHeight()) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Fecha con un toque: hoy, ayer o el calendario. */
@Composable
internal fun DateStrip(dateMillis: Long, prefs: UserPrefs, allowFuture: Boolean, onDate: (Long) -> Unit) {
    val context = LocalContext.current
    fun day(offset: Int) = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
    fun same(c: Calendar) = Calendar.getInstance().apply { timeInMillis = dateMillis }.let { it.get(Calendar.YEAR) == c.get(Calendar.YEAR) && it.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR) }
    val today = same(day(0)); val yesterday = same(day(-1))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = today, onClick = { onDate(System.currentTimeMillis()) }, label = { Text("Hoy") })
        FilterChip(selected = yesterday, onClick = { onDate(day(-1).timeInMillis) }, label = { Text("Ayer") })
        FilterChip(
            selected = !today && !yesterday,
            onClick = {
                val cal = Calendar.getInstance().apply { timeInMillis = dateMillis }
                DatePickerDialog(context, { _, y, m, d ->
                    cal.set(y, m, d); onDate(if (allowFuture) cal.timeInMillis else cal.timeInMillis.coerceAtMost(System.currentTimeMillis()))
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
                    if (!allowFuture) datePicker.maxDate = System.currentTimeMillis()
                }.show()
            },
            leadingIcon = { Icon(Icons.Default.CalendarMonth, I18n.tr("Cambiar fecha"), Modifier.size(18.dp)) },
            label = { Text(formatDate(dateMillis, prefs)) }
        )
    }
}

/** Resultado de la ITV en tres tarjetas de color, con icono además del color. */
@Composable
internal fun ItvResultPicker(selected: String?, onPick: (ItvResult) -> Unit) {
    val status = LocalStatusColors.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ItvResult.entries.forEach { r ->
            val color = when (r) { ItvResult.FAVORABLE -> status.ok; ItvResult.DESFAVORABLE -> status.warn; ItvResult.NEGATIVA -> status.bad }
            val icon = when (r) { ItvResult.FAVORABLE -> Icons.Default.Verified; ItvResult.DESFAVORABLE -> Icons.Default.Warning; ItvResult.NEGATIVA -> Icons.Default.Dangerous }
            ItemTile(r.label, icon, selected == r.name, color, Modifier.weight(1f).fillMaxHeight()) { onPick(r) }
        }
    }
}

/** Barra inferior fija: el importe siempre a la vista y el botón de guardar siempre a mano. */
@Composable
internal fun SaveBar(amount: String?, color: Color, onSave: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 12.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (amount != null) {
                Text(amount, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.width(14.dp))
            }
            Button(
                onClick = onSave, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(27.dp),
                colors = ButtonDefaults.buttonColors(containerColor = lerp(color, Color.Black, 0.25f), contentColor = Color.White)
            ) { Icon(Icons.Default.Check, null); Spacer(Modifier.width(8.dp)); Text("GUARDAR", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Depósito (o batería, con [battery]) que se llena con lo repostado. [capacity] null = se desconoce y se dibuja sin porcentaje. */
@Composable
internal fun TankGauge(liters: Double, capacity: Int?, color: Color, modifier: Modifier = Modifier, battery: Boolean = false, label: String? = null) {
    val target = (liters / (capacity ?: if (battery) 60 else 50)).toFloat().coerceIn(0f, 1f)
    val level by animateFloatAsState(target, if (LocalReduceMotion.current) tween(0) else tween(700))
    val line = MaterialTheme.colorScheme.onSurface
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(width = 92.dp, height = 112.dp)) {
            val w = size.width; val h = size.height; val body = Size(w * 0.86f, h * 0.86f); val top = Offset(w * 0.07f, h * 0.12f)
            val r = CornerRadius(18.dp.toPx())
            // Tapón
            drawRoundRect(line.copy(alpha = 0.5f), Offset(w * 0.58f, 0f), Size(w * 0.24f, h * 0.10f), CornerRadius(5.dp.toPx()))
            val tank = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(top, body), r)) }
            drawPath(tank, line.copy(alpha = 0.06f))
            clipPath(tank) {
                val y = top.y + body.height * (1f - level); val wave = 4.dp.toPx()
                val liquid = Path().apply {
                    moveTo(top.x, y); quadraticTo(top.x + body.width * 0.25f, y - wave, top.x + body.width * 0.5f, y); quadraticTo(top.x + body.width * 0.75f, y + wave, top.x + body.width, y)
                    lineTo(top.x + body.width, top.y + body.height); lineTo(top.x, top.y + body.height); close()
                }
                if (level > 0f) drawPath(liquid, Brush.verticalGradient(listOf(color.copy(alpha = 0.75f), color), startY = y))
                for (i in 1..3) { val yy = top.y + body.height * i / 4f; drawLine(line.copy(alpha = 0.3f), Offset(top.x, yy), Offset(top.x + body.width * 0.18f, yy), 2.dp.toPx()) }
            }
            drawPath(tank, line.copy(alpha = 0.55f), style = Stroke(2.5.dp.toPx()))
        }
        Text(
            label ?: if (capacity != null && battery) "${(target * 100).toInt()} % de la batería" else if (capacity != null) "${(target * 100).toInt()} % del depósito" else if (battery) "Batería" else "Depósito",
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
    }
}

/** Icono de cada servicio, reparación, avería o comprobación. */
internal fun serviceIcon(item: String): ImageVector {
    val t = item.lowercase()
    fun has(vararg k: String) = k.any { it in t }
    return when {
        has("aceite", "líquidos generales") -> Icons.Default.OilBarrel
        has("filtro de aire", "climatiz") -> Icons.Default.Air
        has("filtro") -> Icons.Default.FilterAlt
        has("alineación", "equilibrado") -> Icons.Default.Straighten
        has("neumático", "rueda", "llanta", "pinchazo", "presión") -> Icons.Default.TireRepair
        has("freno", "disco", "pastilla") -> Icons.Default.Album
        has("batería", "arranque") -> Icons.Default.BatteryChargingFull
        has("bujía", "eléctric") -> Icons.Default.Bolt
        has("limpia", "escobilla") -> Icons.Default.WaterDrop
        has("refriger", "anticongel", "temperatura") -> Icons.Default.Thermostat
        has("correa", "transmisión", "embrague", "caja de cambios") -> Icons.Default.Settings
        has("suspensión") -> Icons.Default.Height
        has("dirección") -> Icons.Default.TripOrigin
        has("luces") -> Icons.Default.Highlight
        has("luna") -> Icons.Default.CropLandscape
        has("escape", "adblue") -> Icons.Default.Cloud
        has("testigo") -> Icons.Default.Warning
        has("accidente", "corporal", "carrocería") -> Icons.Default.CarCrash
        has("lavado") -> Icons.Default.LocalCarWash
        has("evacuación", "grúa") -> Icons.Default.LocalShipping
        has("motor") -> Icons.Default.Speed
        has("km") -> Icons.Default.AddRoad
        else -> Icons.Default.Build
    }
}
