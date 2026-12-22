package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.staticCompositionLocalOf

const val PREFS_NAME = "NextDrivePrefs"
const val DEFAULT_DASHBOARD_ORDER = "IMAGE,SUMMARY,INFO_PARKING,SPECS,DOCS,INTERVALS,EXPENSES"

/**
 * Preferencias globales de la aplicación. Se guardan en SharedPreferences y se
 * exponen a toda la interfaz mediante [LocalUserPrefs].
 *
 * Las claves de texto (por ejemplo "VAMPIRIC" o "Kilómetros") se mantienen tal y
 * como estaban para no perder la configuración de instalaciones anteriores.
 */
data class UserPrefs(
    // Unidades y formatos
    val unitDist: String = "Kilómetros",
    val unitCurr: String = "Euros (€)",
    val unitVol: String = "Litros",
    val dateFormat: String = "Sistema",
    // Aspecto
    val themeMode: String = "SYSTEM",
    val palette: String = "VAMPIRIC",
    val fontSize: String = "MEDIANO",
    val cardStyle: String = "SUAVE",
    val language: String = "SYSTEM",
    // Accesibilidad
    val highContrast: Boolean = false,
    val reduceMotion: Boolean = false,
    /** Interfaz de cristal líquido: fondo fluido y superficies translúcidas con desenfoque. */
    val liquidGlass: Boolean = true,
    val boldText: Boolean = false,
    /** Coches entrando a aparcar al abrir la app: LENTA, NORMAL, RAPIDA o NO. */
    val parkingAnim: String = "NORMAL",
    // Respuesta háptica y sonora
    val useVibration: Boolean = true,
    val vibrationIntensity: String = "NORMAL",
    val soundEnabled: Boolean = false,
    val soundVolume: Int = 70,
    /** Nombre del dueño ("Garaje de …"); vacío = sin nombre. */
    val ownerName: String = "",
    // Panel del vehículo
    /** Historial de gastos: LISTA, COSTE (más grande cuanto más caro), CALENDARIO o BARRAS. */
    val historyView: String = "LISTA",
    val dashboardOrder: String = DEFAULT_DASHBOARD_ORDER,
    // Radar de gasolineras
    val showFuelControls: Boolean = true,
    val radarRadiusKm: Int = 15,
    val radarSound: Boolean = false,
    val defaultFuel: String = "AUTO"
) {
    val isMiles: Boolean get() = unitDist == "Millas"
    val isGallons: Boolean get() = unitVol == "Galones"
    val currencySymbol: String get() = if (unitCurr.contains("$")) "$" else "€"
    val distUnit: String get() = if (isMiles) "mi" else "km"
    val volUnit: String get() = if (isGallons) "gal" else "L"
}

val LocalUserPrefs = staticCompositionLocalOf { UserPrefs() }

object PrefKeys {
    const val UNIT_DIST = "unitDist"
    const val UNIT_CURR = "unitCurr"
    const val UNIT_VOL = "unitVol"
    const val DATE_FORMAT = "dateFormat"
    const val THEME = "theme"
    const val PALETTE = "palette"
    const val FONT_SIZE = "fontSize"
    const val CARD_STYLE = "cardStyle"
    const val LANGUAGE = "language"
    const val HIGH_CONTRAST = "highContrast"
    const val REDUCE_MOTION = "reduceMotion"
    const val LIQUID_GLASS = "liquidGlass"
    const val BOLD_TEXT = "boldText"
    const val OWNER_NAME = "ownerName"
    const val HISTORY_VIEW = "historyView"
    const val PARKING_ANIM = "parkingAnim"
    const val USE_VIBRATION = "useVibration"
    const val VIBRATION_INTENSITY = "vibrationIntensity"
    const val SOUND_ENABLED = "soundEnabled"
    const val SOUND_VOLUME = "soundVolume"
    const val DASHBOARD_ORDER = "dashboardOrder"
    const val SHOW_FUEL_CONTROLS = "showFuelControls"
    const val RADAR_RADIUS = "radarRadiusKm"
    const val RADAR_SOUND = "radarSound"
    const val DEFAULT_FUEL = "defaultFuel"
}

object PrefsStore {
    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): UserPrefs = load(prefs(context))

    fun load(sp: SharedPreferences): UserPrefs {
        val d = UserPrefs()
        return UserPrefs(
            unitDist = sp.getString(PrefKeys.UNIT_DIST, d.unitDist) ?: d.unitDist,
            unitCurr = sp.getString(PrefKeys.UNIT_CURR, d.unitCurr) ?: d.unitCurr,
            unitVol = sp.getString(PrefKeys.UNIT_VOL, d.unitVol) ?: d.unitVol,
            dateFormat = sp.getString(PrefKeys.DATE_FORMAT, d.dateFormat) ?: d.dateFormat,
            themeMode = sp.getString(PrefKeys.THEME, d.themeMode) ?: d.themeMode,
            palette = sp.getString(PrefKeys.PALETTE, d.palette) ?: d.palette,
            fontSize = sp.getString(PrefKeys.FONT_SIZE, d.fontSize) ?: d.fontSize,
            cardStyle = sp.getString(PrefKeys.CARD_STYLE, d.cardStyle) ?: d.cardStyle,
            language = sp.getString(PrefKeys.LANGUAGE, d.language) ?: d.language,
            highContrast = sp.getBoolean(PrefKeys.HIGH_CONTRAST, d.highContrast),
            reduceMotion = sp.getBoolean(PrefKeys.REDUCE_MOTION, d.reduceMotion),
            liquidGlass = sp.getBoolean(PrefKeys.LIQUID_GLASS, d.liquidGlass),
            parkingAnim = sp.getString(PrefKeys.PARKING_ANIM, d.parkingAnim) ?: d.parkingAnim,
            ownerName = sp.getString(PrefKeys.OWNER_NAME, d.ownerName) ?: d.ownerName,
            historyView = sp.getString(PrefKeys.HISTORY_VIEW, d.historyView) ?: d.historyView,
            boldText = sp.getBoolean(PrefKeys.BOLD_TEXT, d.boldText),
            useVibration = sp.getBoolean(PrefKeys.USE_VIBRATION, d.useVibration),
            vibrationIntensity = sp.getString(PrefKeys.VIBRATION_INTENSITY, d.vibrationIntensity) ?: d.vibrationIntensity,
            soundEnabled = sp.getBoolean(PrefKeys.SOUND_ENABLED, d.soundEnabled),
            soundVolume = sp.getInt(PrefKeys.SOUND_VOLUME, d.soundVolume),
            dashboardOrder = sp.getString(PrefKeys.DASHBOARD_ORDER, d.dashboardOrder) ?: d.dashboardOrder,
            showFuelControls = sp.getBoolean(PrefKeys.SHOW_FUEL_CONTROLS, d.showFuelControls),
            radarRadiusKm = sp.getInt(PrefKeys.RADAR_RADIUS, d.radarRadiusKm),
            radarSound = sp.getBoolean(PrefKeys.RADAR_SOUND, d.radarSound),
            defaultFuel = sp.getString(PrefKeys.DEFAULT_FUEL, d.defaultFuel) ?: d.defaultFuel
        )
    }

    private val WIDGET_KEYS = setOf(PrefKeys.LANGUAGE, PrefKeys.UNIT_DIST, PrefKeys.OWNER_NAME)

    /** Guarda un valor de cualquier tipo admitido. */
    fun put(context: Context, key: String, value: Any) {
        val editor = prefs(context).edit()
        when (value) {
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            else -> error("Tipo de preferencia no admitido: ${value::class.java}")
        }
        editor.apply()
        if (key in WIDGET_KEYS) com.carlosalarcongu.nextdrive.widget.Widgets.refresh(context)
    }

    /** Restablece las opciones de aspecto, accesibilidad y respuesta (no toca los datos). */
    fun resetAppearance(context: Context) {
        val keys = listOf(
            PrefKeys.THEME, PrefKeys.PALETTE, PrefKeys.FONT_SIZE, PrefKeys.CARD_STYLE,
            PrefKeys.HIGH_CONTRAST, PrefKeys.REDUCE_MOTION, PrefKeys.BOLD_TEXT, PrefKeys.LIQUID_GLASS, PrefKeys.PARKING_ANIM,
            PrefKeys.USE_VIBRATION, PrefKeys.VIBRATION_INTENSITY, PrefKeys.SOUND_ENABLED, PrefKeys.SOUND_VOLUME
        )
        val editor = prefs(context).edit()
        keys.forEach { editor.remove(it) }
        editor.apply()
    }
}
