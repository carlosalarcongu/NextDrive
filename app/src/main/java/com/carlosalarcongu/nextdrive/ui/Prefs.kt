package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.staticCompositionLocalOf

const val PREFS_NAME = "NextDrivePrefs"
const val DEFAULT_DASHBOARD_ORDER = "IMAGE,SUMMARY,RECENT,INFO_PARKING,SPECS,DOCS,INTERVALS,EXPENSES"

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
    /** Vistas de inicio: pueden estar activas las dos a la vez, y siempre queda al menos una. */
    val garageView: Boolean = true,
    val smartView: Boolean = false,
    /** El garaje como lista de fichas con botones grandes, sin 3D ni gestos (ver [SimpleGarage]). */
    val garageSimple: Boolean = false,
    /** Con las dos activas, cuál se ve al abrir la app. */
    val startSmart: Boolean = true,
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
    // Personalización del garaje (ver [GarageStyle])
    val garageTheme: String = "INDUSTRIAL",
    val garageLight: String = "AUTO",
    val garageFloor: String = "LISO",
    val garageOrder: String = "PRINCIPAL",
    val garageNames: Boolean = true,
    val garageNumbers: Boolean = true,
    /** Tarjeta de últimos registros sobre el suelo del garaje. */
    val garageRecents: Boolean = false,
    /** Acabado del holograma: CLASICO, CONTORNOS o SOLIDO. */
    val holoStyle: String = "CLASICO",
    // Panel del vehículo
    /** Historial de gastos: LISTA, COSTE (más grande cuanto más caro), CALENDARIO o BARRAS. */
    val historyView: String = "LISTA",
    val dashboardOrder: String = DEFAULT_DASHBOARD_ORDER,
    // Radar de gasolineras
    val showFuelControls: Boolean = true,
    val radarRadiusKm: Int = 15,
    val radarSound: Boolean = false,
    val defaultFuel: String = "AUTO",
    /** Cada cuántos días recordar la copia de seguridad; 0 = nunca. */
    val backupReminderDays: Int = 30,
    /** Fecha de la última copia hecha en este móvil; 0 = ninguna. */
    val lastBackup: Long = 0L
) {
    /** El tema Racing cambia los colores y también las formas, la letra, el menú y algunas pantallas. */
    val isRacing: Boolean get() = palette == "RACING"
    val hasGarage: Boolean get() = garageView || !smartView
    val hasBothViews: Boolean get() = garageView && smartView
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
    const val GARAGE_VIEW = "garageView"
    const val SMART_VIEW = "smartView"
    const val GARAGE_SIMPLE = "garageSimple"
    const val START_SMART = "startSmart"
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
    const val GARAGE_THEME = "garageTheme"
    const val GARAGE_LIGHT = "garageLight"
    const val GARAGE_FLOOR = "garageFloor"
    const val GARAGE_ORDER = "garageOrder"
    const val GARAGE_NAMES = "garageNames"
    const val GARAGE_NUMBERS = "garageNumbers"
    const val GARAGE_RECENTS = "garageRecents"
    const val HOLO_STYLE = "holoStyle"
    const val USE_VIBRATION = "useVibration"
    const val VIBRATION_INTENSITY = "vibrationIntensity"
    const val SOUND_ENABLED = "soundEnabled"
    const val SOUND_VOLUME = "soundVolume"
    const val DASHBOARD_ORDER = "dashboardOrder"
    const val SHOW_FUEL_CONTROLS = "showFuelControls"
    const val RADAR_RADIUS = "radarRadiusKm"
    const val RADAR_SOUND = "radarSound"
    const val DEFAULT_FUEL = "defaultFuel"
    const val BACKUP_REMINDER = "backupReminderDays"
    const val LAST_BACKUP = "lastBackup"
    const val BACKUP_SINCE = "backupSince"
    const val CHARGES_MARKED = "chargesMarked"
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
            garageView = sp.getBoolean(PrefKeys.GARAGE_VIEW, d.garageView),
            smartView = sp.getBoolean(PrefKeys.SMART_VIEW, d.smartView),
            garageSimple = sp.getBoolean(PrefKeys.GARAGE_SIMPLE, d.garageSimple),
            startSmart = sp.getBoolean(PrefKeys.START_SMART, d.startSmart),
            garageTheme = sp.getString(PrefKeys.GARAGE_THEME, d.garageTheme) ?: d.garageTheme,
            garageLight = sp.getString(PrefKeys.GARAGE_LIGHT, d.garageLight) ?: d.garageLight,
            garageFloor = sp.getString(PrefKeys.GARAGE_FLOOR, d.garageFloor) ?: d.garageFloor,
            garageOrder = sp.getString(PrefKeys.GARAGE_ORDER, d.garageOrder) ?: d.garageOrder,
            garageNames = sp.getBoolean(PrefKeys.GARAGE_NAMES, d.garageNames),
            garageNumbers = sp.getBoolean(PrefKeys.GARAGE_NUMBERS, d.garageNumbers),
            garageRecents = sp.getBoolean(PrefKeys.GARAGE_RECENTS, d.garageRecents),
            holoStyle = sp.getString(PrefKeys.HOLO_STYLE, d.holoStyle) ?: d.holoStyle,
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
            defaultFuel = sp.getString(PrefKeys.DEFAULT_FUEL, d.defaultFuel) ?: d.defaultFuel,
            backupReminderDays = sp.getInt(PrefKeys.BACKUP_REMINDER, d.backupReminderDays),
            lastBackup = sp.getLong(PrefKeys.LAST_BACKUP, d.lastBackup)
        )
    }

    /** Una versión anterior guardaba un único «modo de vista»: se pasa a lo que ahora son dos vistas y un tema. */
    fun migrate(context: Context) {
        val sp = prefs(context); val old = sp.getString("viewMode", null) ?: return
        sp.edit().apply {
            if (old == "INTELIGENTE") putBoolean(PrefKeys.SMART_VIEW, true)
            if (old == "RACING") putString(PrefKeys.PALETTE, "RACING")
        }.remove("viewMode").apply()
    }

    /** Todo lo que decide cómo se ve el garaje (también en su widget). */
    val GARAGE_KEYS = listOf(
        PrefKeys.GARAGE_THEME, PrefKeys.GARAGE_LIGHT, PrefKeys.GARAGE_FLOOR, PrefKeys.GARAGE_ORDER,
        PrefKeys.GARAGE_NAMES, PrefKeys.GARAGE_NUMBERS, PrefKeys.GARAGE_RECENTS, PrefKeys.HOLO_STYLE
    )
    private val WIDGET_KEYS = setOf(PrefKeys.LANGUAGE, PrefKeys.UNIT_DIST, PrefKeys.OWNER_NAME, PrefKeys.PALETTE) + GARAGE_KEYS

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

    fun resetGarage(context: Context) = clear(context, GARAGE_KEYS)

    /** Restablece las opciones de aspecto, accesibilidad y respuesta (no toca los datos). */
    fun resetAppearance(context: Context) = clear(
        context, GARAGE_KEYS + listOf(
            PrefKeys.GARAGE_VIEW, PrefKeys.SMART_VIEW, PrefKeys.START_SMART, PrefKeys.GARAGE_SIMPLE, PrefKeys.THEME, PrefKeys.PALETTE, PrefKeys.FONT_SIZE, PrefKeys.CARD_STYLE,
            PrefKeys.HIGH_CONTRAST, PrefKeys.REDUCE_MOTION, PrefKeys.BOLD_TEXT, PrefKeys.LIQUID_GLASS, PrefKeys.PARKING_ANIM,
            PrefKeys.USE_VIBRATION, PrefKeys.VIBRATION_INTENSITY, PrefKeys.SOUND_ENABLED, PrefKeys.SOUND_VOLUME
        )
    )

    private fun clear(context: Context, keys: List<String>) {
        val editor = prefs(context).edit()
        keys.forEach { editor.remove(it) }
        editor.apply()
        if (keys.any { it in WIDGET_KEYS }) com.carlosalarcongu.nextdrive.widget.Widgets.refresh(context)
    }
}
