package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Vehicle

/** Ficha técnica en el panel del vehículo. Tocar un dato permite corregirlo. */
@Composable
fun VehicleSpecsCard(vehicle: Vehicle, onSave: (Vehicle) -> Unit, modifier: Modifier = Modifier) {
    val sections = remember(vehicle) { VehicleSpecsEngine.sheetFor(vehicle) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SpecItem?>(null) }
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("FICHA TÉCNICA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Valores de referencia para tu coche. Confírmalos en la etiqueta del marco de la puerta o en el manual; toca un dato para corregirlo.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            (if (expanded) sections else sections.take(1)).forEach { section ->
                Text(
                    section.title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
                section.items.forEach { item ->
                    Row(Modifier.fillMaxWidth().clickable { editing = item }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            item.value + if (item.custom) " ✎" else "",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End, modifier = Modifier.weight(1.2f)
                        )
                    }
                }
            }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Ver menos" else "Ver ficha completa") }
        }
    }
    editing?.let { item ->
        var text by remember(item) { mutableStateOf(item.value) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(item.label) },
            text = { OutlinedTextField(text, { text = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onSave(VehicleSpecsEngine.withOverride(vehicle, item.key, text)); editing = null }) { Text("Guardar") } },
            dismissButton = {
                TextButton(onClick = { onSave(VehicleSpecsEngine.withOverride(vehicle, item.key, null)); editing = null }, enabled = item.custom) { Text("Restablecer") }
            }
        )
    }
}
