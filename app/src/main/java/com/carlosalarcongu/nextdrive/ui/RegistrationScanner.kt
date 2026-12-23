package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.roundToInt

/** Lo que se ha podido leer del permiso de circulación. Los nombres y direcciones no se leen ni se guardan. */
data class RegistrationData(
    val plate: String? = null, val brand: String? = null, val model: String? = null, val vin: String? = null,
    /** Año de la primera matriculación (campo B). */
    val firstYear: Int? = null,
    /** Año de la matriculación a nombre del titular (campo I): cuándo lo compró. */
    val ownerYear: Int? = null,
    val fuel: String? = null, val horsepower: Int? = null, val displacement: Int? = null
) {
    /** Comprado usado: la fecha de su titular es posterior a la primera matriculación. Null si falta alguna. */
    val secondHand: Boolean? get() = if (firstYear != null && ownerYear != null) ownerYear > firstYear else null
    /** Nombre corto del motor: "1.6" en coches y "125 cc" en cilindradas pequeñas. */
    val engine: String? get() = displacement?.let { if (it < 700) "$it cc" else String.format(java.util.Locale.US, "%.1f", it / 1000f) }
    /** Qué se ha leído, con el nombre de cada campo del formulario. */
    val found: List<String> get() = listOfNotNull(
        "Matrícula".takeIf { plate != null }, "Marca".takeIf { brand != null }, "Modelo".takeIf { model != null }, "Bastidor".takeIf { vin != null },
        "Año".takeIf { firstYear != null || ownerYear != null }, "Combustible".takeIf { fuel != null }, "Potencia".takeIf { horsepower != null }, "Cilindrada".takeIf { displacement != null }
    )
    val isEmpty get() = found.isEmpty()
}

/**
 * Interpreta el texto de un permiso de circulación (o de la ficha técnica, que usa los mismos códigos europeos):
 * A matrícula, B primera matriculación, I la del titular, D.1 marca, D.2/D.3 modelo, E bastidor, P.1 cilindrada,
 * P.2 potencia en kW y P.3 combustible. El texto llega de un OCR: se toleran códigos mal leídos ("D1", "P,2", "0.1").
 */
object RegistrationParser {
    private val code = Regex("""(?:^|(?<=[\s|]))[(\[]?(D\s?[.,·]?\s?[1-3]|[0O]\s?[.,·]\s?[1-3]|P\s?[.,·]?\s?[1-3]|C\s?[.,·]\s?\d(?:\s?[.,·]\s?\d)?|[FGOQSTUV]\s?[.,·]\s?\d|[ABEHIJKLR])[)\]]?\s*[:.)\]]?(?=\s|$)""")
    private val date = Regex("""\b([0-3]?\d)\s?[/\-.]\s?([01]?\d)\s?[/\-.]\s?((?:19|20)\d{2})\b""")
    private val modernPlate = Regex("""\b(\d{4})[\s-]?([BCDFGHJKLMNPRSTVWXYZ]{3})\b""")
    private val oldPlate = Regex("""\b([A-Z]{1,2})[\s-]?(\d{4})[\s-]?([A-Z]{1,2})\b""")
    private val vinText = Regex("""\b[A-HJ-NPR-Z0-9]{17}\b""")

    private fun clean(row: String) = CarDesigns.norm(row).uppercase().replace('|', ' ').replace(Regex("\\s+"), " ").trim()

    fun parse(rows: List<String>, thisYear: Int = Calendar.getInstance().get(Calendar.YEAR)): RegistrationData {
        val lines = rows.map(::clean).filter { it.isNotEmpty() }
        val fields = fields(lines); val all = lines.joinToString("\n")
        val brand = fields["D.1"]?.let(::brandOf) ?: lines.firstNotNullOfOrNull { brandOf(it, strict = true) }
        val model = (listOfNotNull(fields["D.3"], fields["D.2"]).firstNotNullOfOrNull { knownModel(brand, it) })
            ?: fields["D.3"]?.takeIf { it.any(Char::isLetterOrDigit) && it.length <= 32 }?.let(::titleCase)
        val years = date.findAll(all).mapNotNull { it.groupValues[3].toInt().takeIf { y -> y in 1900..thisYear } }.toList()
        fun yearIn(k: String) = fields[k]?.let { date.find(it) }?.groupValues?.get(3)?.toIntOrNull()?.takeIf { it in 1900..thisYear }
        val first = yearIn("B") ?: years.minOrNull()
        val kw = fields["P.2"]?.let(::number)?.takeIf { it in 1.0..1200.0 }
        val cc = fields["P.1"]?.let(::number)?.roundToInt()?.takeIf { it in 45..9000 }
        val fuel = fuelOf(fields["P.3"]) ?: fuelOf(lines.firstOrNull { Regex("GASOLINA|GASOLEO|DIESEL|ELECTRIC").containsMatchIn(it) })
        return RegistrationData(
            plate = fields["A"]?.let(::plateIn) ?: plateIn(all.replace(vinText, " ")), brand = brand, model = model,
            vin = fields["E"]?.let(::vinIn) ?: vinIn(all), firstYear = first,
            ownerYear = yearIn("I")?.takeIf { first == null || it >= first },
            fuel = fuel, horsepower = kw?.let { (it * 1.35962).roundToInt() }, displacement = cc
        )
    }

    /** Valor de cada código: lo que le sigue en su fila o, si no hay nada, la fila de debajo. */
    internal fun fields(lines: List<String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        lines.forEachIndexed { i, line ->
            val found = code.findAll(line).toList()
            found.forEachIndexed { k, m ->
                val key = keyOf(m.groupValues[1])
                val end = found.getOrNull(k + 1)?.range?.first ?: line.length
                var value = line.substring(m.range.last + 1, end).trim(' ', ':', '.', ')', '-')
                if (value.isEmpty() && found.size == 1) value = lines.getOrNull(i + 1)?.takeIf { code.find(it)?.range?.first != 0 }.orEmpty()
                if (value.isNotEmpty() && key !in out) out[key] = value
            }
        }
        return out
    }

    /** "D 1", "D,1" y "0.1" (la D leída como cero) son D.1. */
    private fun keyOf(raw: String): String {
        val t = raw.filter { it.isLetterOrDigit() }
        val letter = if (t.length > 1 && t[0] in "0") 'D' else t[0]
        return if (t.length == 1) t else letter + "." + t.drop(1).toList().joinToString(".")
    }

    private fun number(s: String): Double? = Regex("""\d+(?:[.,]\d+)?""").find(s.replace(Regex("""(?<=\d)[.\s](?=\d{3}\b)"""), "").replace('O', '0'))?.value?.replace(',', '.')?.toDoubleOrNull()

    private fun plateIn(s: String): String? =
        modernPlate.find(s)?.let { it.groupValues[1] + it.groupValues[2] } ?: oldPlate.find(s)?.let { it.groupValues.drop(1).joinToString("") }

    /** Bastidor: 17 caracteres sin I, O ni Q, que el OCR confunde con 1 y 0. */
    private fun vinIn(s: String): String? = s.split('\n').firstNotNullOfOrNull { line ->
        val words = line.split(' ', ':').map { w -> w.filter { it.isLetterOrDigit() } }
        (words + words.joinToString("").takeIf { it.length == 17 }.orEmpty()).firstNotNullOfOrNull { w ->
            w.replace('O', '0').replace('Q', '0').replace('I', '1').takeIf { vinText.matches(it) && it.count(Char::isDigit) >= 4 && it.count(Char::isLetter) >= 3 }
        }
    }

    private val brandAliases = mapOf("VW" to "Volkswagen", "MERCEDES" to "Mercedes-Benz", "MERCEDES BENZ" to "Mercedes-Benz", "CITROEN" to "Citroën", "DS" to "DS Automobiles", "BAYERISCHE MOTOREN WERKE" to "BMW", "BMW AG" to "BMW", "ALFA" to "Alfa Romeo", "ROVER LAND" to "Land Rover")

    private fun brandOf(s: String, strict: Boolean = false): String? {
        val key = s.replace('-', ' ')
        fun has(name: String) = Regex("(?:^|[^A-Z0-9])" + Regex.escape(name) + "(?:$|[^A-Z0-9])").containsMatchIn(key)
        CarCatalog.modelNames.keys.sortedByDescending { it.length }.firstOrNull { b -> clean(b).replace('-', ' ').let { (!strict || it.length > 3) && has(it) } }?.let { return it }
        brandAliases.entries.sortedByDescending { it.key.length }.firstOrNull { (!strict || it.key.length > 4) && has(it.key) }?.let { return it.value }
        return if (strict) null else titleCase(s).takeIf { it.length in 2..24 }
    }

    private val bmwSeries = Regex("""^([1-8])\d{2}[A-Z]{0,3}\b""")
    private val mercedesClass = Regex("""^(CLA|CLS|CLE|GLA|GLB|GLC|GLE|GLS|EQA|EQB|EQC|EQE|EQS|A|B|C|E|S|G|V)[ -]?\d{2,3}\b""")

    /** El modelo del catálogo que nombra el papel: "GOLF VII 1.6 TDI" es un Golf; "320D", un Serie 3; "C 220 D", un Clase C. */
    private fun knownModel(brand: String?, text: String): String? {
        val models = VehicleNames.modelsOf(brand)
        // Antes que nada las cifras de BMW y Mercedes: hubo un «220 D» clásico, pero «C 220 D» es un Clase C
        when (brand) {
            "BMW" -> bmwSeries.find(text)?.let { "Serie ${it.groupValues[1]}" }
            "Mercedes-Benz" -> mercedesClass.find(text)?.let { "Clase ${it.groupValues[1]}" }
            else -> null
        }?.let { g -> return models.firstOrNull { it.equals(g, ignoreCase = true) } ?: g }
        val key = " " + text.replace('-', ' ') + " "
        return models.filter { m -> clean(m).replace('-', ' ').let { it.isNotEmpty() && key.contains(" $it ") } }.maxByOrNull { it.length }
    }

    private fun fuelOf(s: String?): String? = when {
        s == null -> null
        Regex("ENCHUF|PHEV|PLUG").containsMatchIn(s) -> Charging.PLUG_IN_HYBRID
        s.contains("HIBRID") || (s.contains("ELECTR") && Regex("GASOL|DIESEL").containsMatchIn(s)) -> "Híbrido"
        s.contains("ELECTR") -> "Eléctrico"
        Regex("""\bGLP\b|\bLPG\b|BUTANO""").containsMatchIn(s) -> "GLP"
        Regex("DIESEL|GASOLEO|GAS-?OIL").containsMatchIn(s) || s.trim() == "D" -> "Diésel"
        s.contains("GASOLINA") || s.trim() == "G" -> "Gasolina"
        else -> null
    }

    private fun titleCase(s: String) = s.trim().split(' ').joinToString(" ") { w -> if (w.length <= 3 || w.any(Char::isDigit)) w else w.lowercase().replaceFirstChar(Char::uppercase) }
}

object RegistrationScanner {
    /** Lee el permiso en el propio móvil, sin conexión, y no guarda la foto: lleva datos personales. */
    suspend fun scan(context: Context, imageUri: Uri): RegistrationData = RegistrationParser.parse(ReceiptScanner.recognizeRows(context, imageUri))

    /** Borra la foto recién hecha con la cámara; las de la galería son del usuario y no se tocan. */
    suspend fun forget(context: Context, cameraUri: Uri) = withContext(Dispatchers.IO) { runCatching { context.contentResolver.delete(cameraUri, null, null) }; Unit }
}

private sealed interface PermitState {
    data object Idle : PermitState
    data object Working : PermitState
    data class Done(val data: RegistrationData) : PermitState
    data class Failed(val message: String) : PermitState
}

/** Tarjeta «Escanear permiso de circulación»: foto o galería → lectura → [onResult] para rellenar el formulario. */
@Composable
internal fun RegistrationScanCard(onResult: (RegistrationData) -> Unit, modifier: Modifier = Modifier, scanner: suspend (Context, Uri) -> RegistrationData = RegistrationScanner::scan) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val feedback = rememberFeedback()
    var state by remember { mutableStateOf<PermitState>(PermitState.Idle) }
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }

    fun process(uri: Uri, fromCamera: Boolean) {
        state = PermitState.Working
        scope.launch {
            val read = runCatching { scanner(context, uri) }
            if (fromCamera) RegistrationScanner.forget(context, uri)
            state = read.fold(
                { d -> if (d.isEmpty) PermitState.Failed("No se ha reconocido ningún dato. Hazla con más luz, sin reflejos y con el papel plano.") else { onResult(d); PermitState.Done(d) } },
                { PermitState.Failed("No se ha podido leer la imagen.") }
            )
            feedback(if (state is PermitState.Failed) FeedbackType.ERROR else FeedbackType.SUCCESS)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> pendingCamera?.let { if (ok) process(Uri.parse(it), true) }; pendingCamera = null }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { process(it, false) } }
    val working = state is PermitState.Working

    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Badge, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Escanear permiso de circulación", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Rellena marca, modelo, matrícula, bastidor, año, motor y combustible. También vale la ficha técnica.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    val uri = runCatching { ReceiptScanner.newCameraUri(context) }.getOrNull()
                    if (uri == null) state = PermitState.Failed("No se puede usar la cámara.") else {
                        pendingCamera = uri.toString()
                        runCatching { camera.launch(uri) }.onFailure { state = PermitState.Failed("No hay ninguna app de cámara disponible.") }
                    }
                }, enabled = !working, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Hacer foto") }
                OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !working, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Galería")
                }
            }
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                when (val s = state) {
                    PermitState.Idle -> Text("Se lee en tu móvil, sin conexión, y la foto no se guarda.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PermitState.Working -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Leyendo el permiso…", style = MaterialTheme.typography.bodyMedium) }
                    is PermitState.Failed -> StatusLine(false, s.message)
                    is PermitState.Done -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusLine(true, "Datos rellenados: " + s.data.found.map { I18n.tr(it) }.joinToString(", "))
                        Text("Compruébalos antes de guardar: la lectura puede fallar en alguna letra.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
