package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.carlosalarcongu.nextdrive.R
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Aplica el idioma elegido en ajustes ("SYSTEM" = idioma del teléfono). */
object LocaleHelper {
    val supported = listOf("SYSTEM") + I18n.languages.keys

    fun wrap(base: Context, language: String): Context {
        if (language == "SYSTEM" || language.isBlank()) return base
        val locale = I18n.localeFor(I18n.resolve(language, base))
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }
}

fun currentLocale(): Locale = Locale.getDefault()

/** Importe con dos decimales y el símbolo de la moneda elegida, con el separador del idioma. */
fun formatMoney(value: Double, prefs: UserPrefs): String {
    val nf = NumberFormat.getNumberInstance(currentLocale()).apply {
        minimumFractionDigits = 2; maximumFractionDigits = 2
    }
    return if (prefs.currencySymbol == "$") "$" + nf.format(value) else nf.format(value) + " €"
}

/** Precio unitario (por ejemplo €/L) con tres decimales. */
fun formatUnitPrice(value: Double, prefs: UserPrefs, unit: String = prefs.volUnit): String {
    val nf = NumberFormat.getNumberInstance(currentLocale()).apply {
        minimumFractionDigits = 3; maximumFractionDigits = 3
    }
    return nf.format(value) + " " + prefs.currencySymbol + "/" + unit
}

fun formatNumber(value: Number, decimals: Int = 0): String {
    val nf = NumberFormat.getNumberInstance(currentLocale()).apply {
        minimumFractionDigits = decimals; maximumFractionDigits = decimals
    }
    return nf.format(value)
}

fun formatDistance(km: Int?, prefs: UserPrefs): String = "${formatNumber(km ?: 0)} ${prefs.distUnit}"

fun formatMeters(meters: Float, prefs: UserPrefs): String {
    return if (prefs.isMiles) {
        val miles = meters / 1609.344f
        if (miles < 0.2f) "${formatNumber((meters * 3.28084f).toInt())} ft" else "${formatNumber(miles, 1)} mi"
    } else {
        if (meters < 1000f) "${meters.toInt()} m" else "${formatNumber(meters / 1000f, 1)} km"
    }
}

/** Fecha según la preferencia "Formato de fecha". */
fun formatDate(millis: Long, prefs: UserPrefs): String {
    val pattern = when (prefs.dateFormat) {
        "dd/mm/yyyy" -> "dd/MM/yyyy"
        "mm/dd/yyyy" -> "MM/dd/yyyy"
        "dd/mm/yy" -> "dd/MM/yy"
        else -> null
    }
    return if (pattern != null) SimpleDateFormat(pattern, currentLocale()).format(Date(millis))
    else DateFormat.getDateInstance(DateFormat.MEDIUM, currentLocale()).format(Date(millis))
}

fun formatTime(millis: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT, currentLocale()).format(Date(millis))

/** Convierte texto de un campo numérico (admite coma o punto decimal). */
fun String.toDecimalOrNull(): Double? = trim().replace(" ", "").replace(",", ".").toDoubleOrNull()

/** Deja solo dígitos y un separador decimal. */
fun String.decimalInput(): String {
    var seenSep = false
    val sb = StringBuilder()
    for (c in this) {
        when {
            c.isDigit() -> sb.append(c)
            (c == '.' || c == ',') && !seenSep -> { sb.append('.'); seenSep = true }
        }
    }
    return sb.toString()
}

// ------------------------------------------------------------------ Etiquetas traducidas

/** Las categorías se guardan en español en la base de datos; aquí se traducen al mostrarlas. */
@StringRes
fun categoryLabelRes(category: String): Int? = when (category) {
    "Repostaje" -> R.string.cat_fuel
    "Mantenimiento" -> R.string.cat_maintenance
    "Avería" -> R.string.cat_breakdown
    "Trámites" -> R.string.cat_paperwork
    "Pieza" -> R.string.cat_part
    "Consumible" -> R.string.cat_consumable
    else -> null
}

@Composable
fun categoryLabel(category: String): String = categoryLabelRes(category)?.let { stringResource(it) } ?: category

/** Nombres de los servicios predefinidos (también se guardan en español). */
@StringRes
fun serviceLabelRes(name: String): Int? = when (name) {
    "Mantenimiento periódico" -> R.string.svc_periodic
    "Cambio de llantas" -> R.string.svc_rims
    "Aceite con filtro" -> R.string.svc_oil
    "Filtro de aire del motor" -> R.string.svc_air_filter
    "Filtro de aire de cabina" -> R.string.svc_cabin_filter
    "Pastillas de freno" -> R.string.svc_brake_pads
    "Discos y pastillas" -> R.string.svc_discs_pads
    "Líquido de frenos" -> R.string.svc_brake_fluid
    "Bujías" -> R.string.svc_spark_plugs
    "Limpiaparabrisas" -> R.string.svc_wipers
    "Ruedas" -> R.string.svc_tyres
    "Motor" -> R.string.svc_engine
    "Suspensión" -> R.string.svc_suspension
    "Caja de cambios" -> R.string.svc_gearbox
    "Líquidos generales" -> R.string.svc_fluids
    "Filtro de combustible" -> R.string.svc_fuel_filter
    "Correa de distribución" -> R.string.svc_timing_belt
    "Correa de accesorios" -> R.string.svc_aux_belt
    "Anticongelante" -> R.string.svc_coolant
    "Lavado" -> R.string.svc_wash
    "Reparación neumáticos" -> R.string.svc_tyre_repair
    "Eléctrico" -> R.string.svc_electrical
    "Reparación corporal" -> R.string.svc_bodywork
    "Evacuación / Grúa" -> R.string.svc_tow
    "Actualización KM" -> R.string.svc_km_update
    "Batería" -> R.string.svc_battery
    "Alineación y equilibrado" -> R.string.svc_alignment
    "Otro servicio" -> R.string.svc_other
    else -> null
}

@Composable
fun serviceLabel(name: String): String = serviceLabelRes(name)?.let { stringResource(it) } ?: name

/** Etiqueta de combustible del vehículo (los valores predefinidos se guardan en español). */
@Composable
fun fuelTypeLabel(fuel: String?): String = when (fuel) {
    null, "" -> stringResource(R.string.not_available)
    "Gasolina" -> stringResource(R.string.fuel_petrol)
    "Diésel" -> stringResource(R.string.fuel_diesel)
    "Híbrido" -> stringResource(R.string.fuel_hybrid)
    "Eléctrico" -> stringResource(R.string.fuel_electric)
    "GLP" -> stringResource(R.string.fuel_lpg)
    else -> fuel
}
