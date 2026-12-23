package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/** Resultado de escanear: los datos leídos y el ticket guardado como adjunto (si se pudo). */
data class ScanResult(val data: ReceiptData, val savedImageUri: String?)

object ReceiptScanner {

    /** Reconoce el texto de la imagen (en el propio móvil, sin conexión) y lo interpreta. */
    suspend fun scan(context: Context, imageUri: Uri): ScanResult {
        // Primero se guarda: aunque no se lea nada, la foto del ticket queda adjunta
        val saved = withContext(Dispatchers.IO) { runCatching { keepCopy(context, imageUri) }.getOrNull() }
        val rows = runCatching { recognizeRows(context, imageUri) }.getOrElse { if (saved == null) throw it else emptyList() }
        return ScanResult(ReceiptParser.parse(rows), saved)
    }

    internal suspend fun recognizeRows(context: Context, uri: Uri): List<String> {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text: Text = suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resume(Text("", emptyList<Any>())) }
            }
            return rebuildRows(text)
        } finally {
            recognizer.close()
        }
    }

    /**
     * El OCR devuelve los textos por bloques: en un ticket "LITROS" puede salir en un bloque y
     * "35,42" en otro. Se juntan en la misma fila los trozos cuya altura coincide, de izquierda
     * a derecha, para recuperar la línea impresa.
     */
    private fun rebuildRows(text: Text): List<String> = rebuildRows(
        text.textBlocks.flatMap { it.lines }.map { line ->
            val b = line.boundingBox
            OcrPiece(line.text, b?.top ?: 0, b?.bottom ?: 0, b?.left ?: 0)
        }
    )

    /** Un trozo de texto reconocido con su posición en la foto (píxeles). */
    data class OcrPiece(val text: String, val top: Int, val bottom: Int, val left: Int)

    /** Junta en una fila los trozos a la misma altura, ordenados de izquierda a derecha. */
    fun rebuildRows(pieces: List<OcrPiece>): List<String> {
        val sorted = pieces.filter { it.text.isNotBlank() }.sortedBy { (it.top + it.bottom) / 2 }
        val rows = mutableListOf<MutableList<OcrPiece>>()
        for (p in sorted) {
            val center = (p.top + p.bottom) / 2
            val row = rows.lastOrNull()?.takeIf { r ->
                val ref = r.first(); val h = (ref.bottom - ref.top).coerceAtLeast(1)
                kotlin.math.abs(center - (ref.top + ref.bottom) / 2) < h * 0.6
            }
            if (row != null) row += p else rows += mutableListOf(p)
        }
        return rows.map { r -> r.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
    }

    /** Copia el ticket en el almacenamiento privado de la app para adjuntarlo al gasto. */
    private fun keepCopy(context: Context, uri: Uri): String {
        val dir = File(context.filesDir, "tickets").apply { mkdirs() }
        val file = File(dir, "ticket_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file).toString()
    }

    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "tickets").apply { mkdirs() }
        val file = File(dir, "captura_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}

private sealed interface ScanState {
    data object Idle : ScanState
    data object Working : ScanState
    data class Done(val data: ReceiptData) : ScanState
    data class Failed(val message: String) : ScanState
}

/**
 * Tarjeta "Escanear ticket": foto o galería → lectura → [onResult] con los datos para
 * rellenar el formulario. Muestra qué se ha leído y si los importes cuadran.
 */
@Composable
fun ReceiptScanCard(
    onResult: (ScanResult) -> Unit,
    modifier: Modifier = Modifier,
    fuelMode: Boolean = true,
    scanner: suspend (android.content.Context, Uri) -> ScanResult = ReceiptScanner::scan
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = rememberFeedback()
    var state by remember { mutableStateOf<ScanState>(ScanState.Idle) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun process(uri: Uri) {
        state = ScanState.Working
        scope.launch {
            val result = runCatching { scanner(context, uri) }
            state = result.fold(
                onSuccess = { r ->
                    if (!r.data.isEmpty || r.savedImageUri != null) onResult(r)
                    when {
                        !r.data.isEmpty -> { feedback(FeedbackType.SUCCESS); ScanState.Done(r.data) }
                        r.savedImageUri != null -> ScanState.Failed("No se ha leído ningún importe, pero el ticket queda adjunto. Escribe los datos a mano o prueba con más luz.")
                        else -> ScanState.Failed("No se ha encontrado ningún importe. Prueba con más luz y el ticket estirado.")
                    }
                },
                onFailure = { ScanState.Failed("No se ha podido leer la imagen.") }
            )
            if (state is ScanState.Failed) feedback(FeedbackType.ERROR)
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) process(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { process(it) } }

    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Escanear ticket", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (fuelMode) "Rellena importe, litros o kWh, precio, fecha y establecimiento" else "Rellena importe, fecha y establecimiento",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        val uri = runCatching { ReceiptScanner.newCameraUri(context) }.getOrNull()
                        if (uri == null) { state = ScanState.Failed("No se puede usar la cámara.") } else {
                            pendingCameraUri = uri
                            runCatching { camera.launch(uri) }.onFailure { state = ScanState.Failed("No hay ninguna app de cámara disponible.") }
                        }
                    },
                    enabled = state !is ScanState.Working, modifier = Modifier.weight(1f)
                ) { Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Hacer foto") }
                OutlinedButton(
                    onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = state !is ScanState.Working, modifier = Modifier.weight(1f)
                ) { Icon(Icons.Default.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Galería") }
            }
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                when (val s = state) {
                    ScanState.Idle -> {}
                    ScanState.Working -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp)); Text("Leyendo el ticket…", style = MaterialTheme.typography.bodyMedium)
                    }
                    is ScanState.Failed -> StatusLine(ok = false, text = s.message)
                    is ScanState.Done -> ScanSummary(s.data, fuelMode)
                }
            }
        }
    }
}

@Composable
private fun ScanSummary(d: ReceiptData, fuelMode: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val expected = if (fuelMode) 5 else 3
        val found = if (fuelMode) d.foundCount else listOf(d.total, d.dateMillis, d.station).count { it != null }
        when {
            fuelMode && d.isCharge && d.consistent -> StatusLine(true, "Leídos $found de $expected datos · kWh × precio cuadra con el total")
            fuelMode && d.consistent -> StatusLine(true, "Leídos $found de $expected datos · litros × precio cuadra con el total")
            fuelMode && d.derivedField != null -> StatusLine(false, "Leídos $found de $expected datos · el ${d.derivedField} se ha calculado: revísalo")
            fuelMode && d.isFuelReceipt -> StatusLine(false, "Leídos $found de $expected datos · los importes no cuadran: revísalos")
            fuelMode -> StatusLine(false, "No parece un ticket de combustible: solo se ha rellenado el importe")
            else -> StatusLine(found == expected, "Leídos $found de $expected datos · revísalos antes de guardar")
        }
        AnimatedVisibility(visible = true) {
            Text("Revisa los campos antes de guardar. El ticket se adjunta al gasto.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun StatusLine(ok: Boolean, text: String) {
    val status = com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            contentDescription = tr(if (ok) "Correcto" else "Atención"),
            tint = if (ok) status.ok else status.warn, modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
