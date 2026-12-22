package com.carlosalarcongu.nextdrive.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val MIN_BACKUP_PASSWORD = 8

internal fun backupFileName(encrypted: Boolean, now: Long = System.currentTimeMillis()): String =
    "NextDrive_" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now)) + if (encrypted) ".nextdrive" else ".zip"

/** Antes de elegir dónde guardarla: qué lleva la copia y, si se quiere, su contraseña. */
@Composable
internal fun ExportForm(onChoose: (password: String?) -> Unit) {
    var protect by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    Text("Un solo archivo con tus vehículos, gastos, fotos, documentos, tickets y ajustes. Guárdalo fuera del móvil: en la nube o en el ordenador.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SwitchRow("Proteger con contraseña", "Recomendado si la vas a subir a la nube", protect, Icons.Default.Lock) { protect = it }
    if (protect) {
        PasswordField(password, "Contraseña (mínimo $MIN_BACKUP_PASSWORD caracteres)") { password = it }
        PasswordField(repeat, "Repite la contraseña", error = if (repeat.isNotEmpty() && !password.startsWith(repeat)) "No coinciden" else null) { repeat = it }
        Text("Apúntala: si la olvidas, nadie puede abrir la copia.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(
        onClick = { onChoose(password.takeIf { protect }) }, enabled = !protect || (password.length >= MIN_BACKUP_PASSWORD && password == repeat),
        modifier = Modifier.fillMaxWidth().height(54.dp)
    ) { Icon(Icons.Default.Save, null); Spacer(Modifier.width(8.dp)); Text("Elegir dónde guardarla") }
}

/** Lo que va pasando con la copia: progreso, contraseña, resumen antes de sustituir los datos y resultado. */
@Composable
internal fun BackupProgress(state: BackupState, onPassword: (Uri, String) -> Unit, onRestore: (RestorePlan) -> Unit, onClose: () -> Unit) {
    val prefs = LocalUserPrefs.current; val status = LocalStatusColors.current
    when (state) {
        BackupState.Idle -> {}
        is BackupState.Working -> Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)); Text(state.message)
        }
        is BackupState.Exported -> {
            Result(Icons.Default.CheckCircle, status.ok, "Copia guardada", if (state.report.files == 1) "Incluye tus datos y 1 archivo." else "Incluye tus datos y ${state.report.files} archivos.")
            if (state.report.missing > 0) Result(Icons.Default.WarningAmber, status.warn, "Archivos que faltan: ${state.report.missing}", "Ya no están en el móvil o no se pueden leer. Vuelve a adjuntarlos si los tienes.")
            CloseButton(onClose)
        }
        is BackupState.NeedsPassword -> {
            var password by remember { mutableStateOf("") }
            Text("Esta copia está protegida. Escribe la contraseña que le pusiste.", style = MaterialTheme.typography.bodyMedium)
            PasswordField(password, "Contraseña", error = if (state.wrong && password.isEmpty()) "Esa contraseña no abre la copia" else null) { password = it }
            Button(onClick = { onPassword(state.source, password) }, enabled = password.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(54.dp)) { Icon(Icons.Default.LockOpen, null); Spacer(Modifier.width(8.dp)); Text("Abrir copia") }
        }
        is BackupState.Ready -> {
            val p = state.plan
            p.createdAt?.let { Text("Copia del ${formatDate(it, prefs)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            Text("Vehículos: ${p.vehicles}")
            Text("Registros: ${p.expenses}")
            Text(if (p.complete) "Archivos: ${p.files}" else "Es una copia antigua: trae los registros, pero no las fotos, los documentos ni los tickets.")
            Result(Icons.Default.WarningAmber, status.warn, "Sustituye todo lo que hay ahora", "Los datos actuales de la app se cambian por los de la copia.")
            Button(onClick = { onRestore(p) }, modifier = Modifier.fillMaxWidth().height(54.dp)) { Icon(Icons.Default.Restore, null); Spacer(Modifier.width(8.dp)); Text("Restaurar esta copia") }
            OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
        }
        BackupState.Restored -> { Result(Icons.Default.CheckCircle, status.ok, "Datos restaurados", "Tu garaje está como en la copia."); CloseButton(onClose) }
        is BackupState.Failed -> { Result(Icons.Default.ErrorOutline, MaterialTheme.colorScheme.error, "No ha funcionado", state.message); CloseButton(onClose) }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) = Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("Entendido") }

@Composable
private fun Result(icon: ImageVector, tint: androidx.compose.ui.graphics.Color, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(28.dp)); Spacer(Modifier.width(12.dp))
        Column { Text(title, fontWeight = FontWeight.Bold); Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun PasswordField(value: String, label: String, error: String? = null, onChange: (String) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, isError = error != null, supportingText = error?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { IconButton(onClick = { visible = !visible }) { Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, tr(if (visible) "Ocultar contraseña" else "Ver contraseña")) } },
        modifier = Modifier.fillMaxWidth()
    )
}
