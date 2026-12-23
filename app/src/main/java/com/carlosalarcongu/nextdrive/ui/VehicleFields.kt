package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import java.util.Calendar

/** Marcas y modelos que se ofrecen en los desplegables: los del catálogo y los que tienen diseño de fábrica. */
internal object VehicleNames {
    @Volatile private var designs: List<FactoryDesign> = emptyList()

    fun load(context: Context) { if (designs.isEmpty()) designs = FactoryDesigns.all(context) }

    val brands: List<String> get() = CarCatalog.modelNames.keys.toList()

    /** La marca tal como está en el catálogo, aunque se haya escrito sin acentos o en minúsculas. */
    fun brandKey(brand: String?): String? { val k = CarDesigns.norm(brand); return if (k.isEmpty()) null else brands.firstOrNull { CarDesigns.norm(it) == k } }

    fun modelsOf(brand: String?): List<String> {
        val key = brandKey(brand) ?: return emptyList()
        val base = CarCatalog.modelNames[key].orEmpty()
        val more = designs.filter { CarDesigns.norm(it.brand) == CarDesigns.norm(key) }.map { it.models.first() }
        return (base + more).distinctBy { CarDesigns.norm(it) }
    }

    /** Lo que se enseña al desplegar: todo, salvo que se esté escribiendo; entonces, lo que encaje. */
    fun suggestions(all: List<String>, text: String, typing: Boolean): List<String> {
        val k = CarDesigns.norm(text)
        return if (!typing || k.isEmpty()) all else all.filter { CarDesigns.norm(it).contains(k) }
    }
}

/**
 * Campo con desplegable: al tocarlo salen todas las opciones, sin escribir nada; escribir solo las filtra. La flecha
 * lo despliega sin sacar el teclado. También se puede poner algo que no esté en la lista.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickField(
    value: String, onType: (String) -> Unit, onPick: (String) -> Unit, options: List<String>, label: String, tag: String,
    expanded: Boolean, onExpanded: (Boolean) -> Unit, modifier: Modifier = Modifier, isError: Boolean = false, hint: String? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default, note: (@Composable (String) -> Unit)? = null, support: String? = null
) {
    val focus = LocalFocusManager.current
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) { if (!expanded) typing = false }
    val shown = VehicleNames.suggestions(options, value, typing)
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = onExpanded, modifier = modifier) {
        OutlinedTextField(
            value = value, onValueChange = { typing = true; onType(it); onExpanded(true) }, label = { Text(label) }, singleLine = true, isError = isError, keyboardOptions = keyboard,
            supportingText = support?.let { { Text(it) } },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth().testTag(tag),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded, modifier = Modifier.menuAnchor(MenuAnchorType.SecondaryEditable).testTag("$tag-flecha")) }
        )
        if (shown.isNotEmpty() || (hint != null && options.isEmpty())) DropdownMenu(
            expanded = expanded, onDismissRequest = { onExpanded(false) }, properties = PopupProperties(focusable = false),
            modifier = Modifier.exposedDropdownSize().heightIn(max = 320.dp).testTag("$tag-lista")
        ) {
            if (options.isEmpty() && hint != null) DropdownMenuItem(text = { Text(hint) }, enabled = false, onClick = {})
            shown.forEach { o ->
                DropdownMenuItem(text = { Text(o, fontWeight = if (o == value) androidx.compose.ui.text.font.FontWeight.Bold else null) }, trailingIcon = note?.let { { it(o) } }, onClick = { typing = false; focus.clearFocus(); onExpanded(false); onPick(o) })
            }
        }
    }
}

/** Marca y modelo: elegir una marca despliega ya sus modelos. */
@Composable
internal fun BrandModelFields(brand: String, model: String, onBrand: (String) -> Unit, onModel: (String) -> Unit) {
    val context = LocalContext.current
    VehicleNames.load(context)
    var brandOpen by remember { mutableStateOf(false) }; var modelOpen by remember { mutableStateOf(false) }
    val models = remember(brand) { VehicleNames.modelsOf(brand) }
    PickField(
        brand, onType = { onBrand(it); if (VehicleNames.brandKey(it) == null) onModel("") }, options = VehicleNames.brands, label = "Marca", tag = "marca", expanded = brandOpen, onExpanded = { brandOpen = it },
        onPick = { if (VehicleNames.brandKey(brand) != it) onModel(""); onBrand(it); modelOpen = VehicleNames.brandKey(brand) != it || model.isBlank() }
    )
    PickField(
        model, onType = onModel, onPick = onModel, options = models, label = "Modelo*", tag = "modelo", expanded = modelOpen, onExpanded = { modelOpen = it }, isError = model.isBlank(),
        hint = if (brand.isBlank()) "Elige antes la marca" else "Escribe el modelo",
        note = { o -> Text(CarCatalog.bodyStyleFor(brand, o).label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    )
}

internal enum class YearKind(val label: String, val field: String) { FABRICACION("Fabricación", "Año de fabricación"), ADQUISICION("Adquisición", "Año de adquisición") }

/** Un solo campo de año que alterna entre el de fabricación y el de adquisición; se guardan los dos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YearFields(made: String, bought: String, kind: YearKind, onKind: (YearKind) -> Unit, onMade: (String) -> Unit, onBought: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val now = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val madeFirst = kind == YearKind.FABRICACION
    val years = remember(now, madeFirst, made) { ((if (madeFirst) now + 1 else now) downTo (made.toIntOrNull().takeIf { !madeFirst && it != null && it in 1901..now } ?: 1950)).map { it.toString() } }
    val wrong = YearRules.problem(made, bought, now)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            YearKind.entries.forEachIndexed { i, k ->
                SegmentedButton(selected = k == kind, onClick = { open = false; onKind(k) }, shape = SegmentedButtonDefaults.itemShape(i, YearKind.entries.size)) { Text(k.label) }
            }
        }
        val other = if (madeFirst) bought else made
        val set: (String) -> Unit = { t -> t.filter(Char::isDigit).take(4).let { if (madeFirst) onMade(it) else onBought(it) } }
        PickField(
            if (madeFirst) made else bought, onType = set, onPick = set, options = years, label = kind.field, tag = "anio", expanded = open, onExpanded = { open = it }, isError = wrong != null,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            support = wrong ?: if (other.isBlank()) null else if (madeFirst) "Adquirido en $other" else "Fabricado en $other"
        )
    }
}

internal object YearRules {
    /** Aviso si los años no pueden ser; null si están bien o a medio escribir. */
    fun problem(made: String, bought: String, now: Int): String? {
        val m = made.takeIf { it.length == 4 }?.toIntOrNull(); val b = bought.takeIf { it.length == 4 }?.toIntOrNull()
        return when {
            listOfNotNull(m, b).any { it < 1886 || it > now + 1 } -> "Ese año no puede ser"
            m != null && b != null && b < m - 1 -> "La adquisición es anterior a la fabricación"
            else -> null
        }
    }
}
