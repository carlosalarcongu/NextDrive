package com.carlosalarcongu.nextdrive.ui

import android.net.Uri
import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.carlosalarcongu.nextdrive.BuildConfig
import java.io.File
import com.carlosalarcongu.nextdrive.ui.theme.*
import kotlin.math.roundToInt

/** Muestra de colores (principal, secundario, fondo oscuro) de cada paleta para el selector. */
private data class PaletteOption(val key: String, val label: String, val colors: List<Color>)

private fun paletteOptions(): List<PaletteOption> = buildList {
    add(PaletteOption("VAMPIRIC", "Vampírico", listOf(BloodRed, DgtYellow, NightGray)))
    add(PaletteOption("FRUTAL", "Frutal", listOf(LightGrape, LimeGreen, FruitBgDark)))
    add(PaletteOption("MONOCROMÁTICO", "Mono", listOf(MonoDarkest, MonoLight, Color(0xFF757575))))
    add(PaletteOption("OCEANO", "Océano", listOf(OceanBlue, OceanTeal, OceanSky)))
    add(PaletteOption("ATARDECER", "Atardecer", listOf(SunsetOrange, SunsetPink, SunsetAmber)))
    add(PaletteOption("DALTONICO", "Daltonismo", listOf(OkabeBlue, OkabeOrange, OkabeGreen)))
    add(PaletteOption("RACING", "Racing", listOf(Racing.Red, Racing.White, Racing.Carbon)))
    // Los colores dinámicos (Material You) solo existen a partir de Android 12
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(PaletteOption("DINAMICO", "Fondo de pantalla", listOf(Color(0xFF6750A4), Color(0xFF625B71), Color(0xFF7D5260))))
}

@Composable
fun SettingsScreen(
    viewModel: NextDriveViewModel,
    onUpdatePref: (String, Any) -> Unit,
    onResetAppearance: () -> Unit,
    onNavigateToUserGuide: () -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateToLegal: (terms: Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    val feedback = rememberFeedback()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showTrashDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showCreditsDialog by remember { mutableStateOf(false) }

    val deletedVehicles by viewModel.deletedVehicles.collectAsState()
    val deletedExpenses by viewModel.deletedExpenses.collectAsState()
    val hasVehicles = viewModel.allVehicles.collectAsState().value.isNotEmpty()

    // Estado de permisos de avisos: se vuelve a comprobar al regresar de cada pantalla del sistema
    var notifGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    var exactAlarms by remember { mutableStateOf(canScheduleExact(context)) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted
        feedback(if (granted) FeedbackType.SUCCESS else FeedbackType.WARNING)
    }
    val systemSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        notifGranted = hasNotificationPermission(context)
        exactAlarms = canScheduleExact(context)
    }

    // El tipo genérico evita que Android cambie la extensión del archivo
    val backup by viewModel.backup.collectAsState()
    var exporting by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { exporting = false; viewModel.exportBackup(context, it, exportPassword) }
        exportPassword = null
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.openBackup(context, it) } }
    LaunchedEffect(backup) {
        when (backup) { is BackupState.Exported, BackupState.Restored -> feedback(FeedbackType.SUCCESS); is BackupState.Failed -> feedback(FeedbackType.ERROR); else -> {} }
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = { NdTopBar(title = "AJUSTES", onBack = onNavigateBack) }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            // ------------------------------------------------------------ Apariencia
            SectionHeader("Vistas de inicio", Icons.Default.ViewCarousel, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                // Son independientes, pero no se pueden quitar las dos: sin ninguna no habría por dónde empezar
                SwitchRow("Vista de garaje", "Tu garaje en 3D y el menú con todas las secciones", prefs.hasGarage, Icons.Default.Garage, enabled = prefs.smartView) { onUpdatePref(PrefKeys.GARAGE_VIEW, it) }
                SwitchRow("Garaje sencillo", "Tus coches en una lista con letra y botones grandes, sin 3D ni gestos", prefs.garageSimple, Icons.Default.ViewAgenda, enabled = prefs.hasGarage) { onUpdatePref(PrefKeys.GARAGE_SIMPLE, it) }
                SwitchRow("Vista inteligente", "Una sola vista sin menús, con lo que más te conviene hacer ahora", prefs.smartView, Icons.Default.AutoAwesome, enabled = !prefs.smartView || prefs.garageView) { onUpdatePref(PrefKeys.SMART_VIEW, it) }
                AnimatedVisibility(prefs.hasBothViews) {
                    Column {
                        ChoiceRow("Al abrir la app", listOf("GARAJE" to "Garaje", "INTELIGENTE" to "Inteligente"), if (prefs.startSmart) "INTELIGENTE" else "GARAJE", Icons.Default.Home) { onUpdatePref(PrefKeys.START_SMART, it == "INTELIGENTE") }
                        Text("Puedes pasar de una a otra con el botón que verás en cada vista.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
            }

            SectionHeader("Tu garaje", Icons.Default.Garage, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                var name by remember(prefs.ownerName.isEmpty()) { mutableStateOf(prefs.ownerName) }
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(24); onUpdatePref(PrefKeys.OWNER_NAME, name.trim()) },
                    label = { Text("Tu nombre (opcional)") }, leadingIcon = { Icon(Icons.Default.Person, null) }, singleLine = true,
                    supportingText = { Text(if (name.isBlank()) "Si lo pones, tu garaje llevará tu nombre" else "Garaje de ${name.trim()}") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
                ChoiceRow("Historial de gastos", HistoryView.entries.map { it.name to it.label }, prefs.historyView, Icons.Default.StackedBarChart) { onUpdatePref(PrefKeys.HISTORY_VIEW, it) }
                var styling by rememberSaveable { mutableStateOf(false) }
                ActionRow("Personalizar garaje", "Ambiente, luces, suelo, orden y hologramas", Icons.Default.Palette, showChevron = !styling) { styling = !styling }
                AnimatedVisibility(styling) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GarageStyleForm(onPref = onUpdatePref, onReset = { PrefsStore.resetGarage(context) })
                    }
                }
            }

            SectionHeader("Apariencia", Icons.Default.ColorLens, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                ChoiceRow(
                    title = "Modo", icon = Icons.Default.DarkMode,
                    options = listOf("SYSTEM" to "Según el sistema", "LIGHT" to "Claro", "DARK" to "Oscuro"),
                    selectedKey = prefs.themeMode
                ) { onUpdatePref(PrefKeys.THEME, it) }

                Text(
                    "Paleta de colores", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    paletteOptions().forEach { opt ->
                        ColorSwatch(colors = opt.colors, selected = prefs.palette == opt.key, label = opt.label) {
                            feedback(FeedbackType.SELECT)
                            onUpdatePref(PrefKeys.PALETTE, opt.key)
                        }
                    }
                }
                if (prefs.isRacing) Text(
                    "Racing es más que colores: siempre oscuro, con fibra de carbono, semáforo, cuentavueltas, su propio menú y boxes en el garaje.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp)
                )
                if (prefs.palette == "DINAMICO" && prefs.highContrast) {
                    Text(
                        "Con alto contraste activado se usa la paleta Océano.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                ChoiceRow(
                    title = "Estilo de tarjetas", icon = Icons.Default.CropSquare,
                    options = listOf("AFILADO" to "Afilado", "SUAVE" to "Suave", "REDONDEADO" to "Redondeado"),
                    selectedKey = prefs.cardStyle
                ) { onUpdatePref(PrefKeys.CARD_STYLE, it) }

                ChoiceRow(
                    title = "Tamaño de letra", icon = Icons.Default.FormatSize,
                    options = listOf(
                        "PEQUEÑO" to "Pequeño", "MEDIANO" to "Mediano", "GRANDE" to "Grande",
                        "MUY_GRANDE" to "Muy grande", "ENORME" to "Enorme"
                    ),
                    selectedKey = prefs.fontSize
                ) { onUpdatePref(PrefKeys.FONT_SIZE, it) }
            }

            // ------------------------------------------------------------ Accesibilidad
            SectionHeader("Accesibilidad", Icons.Default.Accessibility, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                SwitchRow(
                    title = "Alto contraste", subtitle = "Fondos puros y colores más marcados",
                    checked = prefs.highContrast, icon = Icons.Default.Contrast
                ) { onUpdatePref(PrefKeys.HIGH_CONTRAST, it) }
                SwitchRow(
                    title = "Texto en negrita", subtitle = "Aumenta el grosor de todos los textos",
                    checked = prefs.boldText, icon = Icons.Default.FormatBold
                ) { onUpdatePref(PrefKeys.BOLD_TEXT, it) }
                SwitchRow(
                    title = "Cristal líquido", subtitle = "Paneles que refractan lo que tienen detrás y reflejos que siguen al móvil",
                    checked = prefs.liquidGlass, icon = Icons.Default.BlurOn
                ) { onUpdatePref(PrefKeys.LIQUID_GLASS, it) }
                SwitchRow(
                    title = "Reducir animaciones", subtitle = "Elimina movimientos no esenciales",
                    checked = prefs.reduceMotion, icon = Icons.Default.MotionPhotosOff
                ) { onUpdatePref(PrefKeys.REDUCE_MOTION, it) }
                ChoiceRow(
                    title = "Coches aparcando al abrir", icon = Icons.Default.DirectionsCar,
                    subtitle = if (prefs.reduceMotion) "Desactivado por Reducir animaciones" else "Toca el garaje para saltarla",
                    options = listOf("LENTA" to "Lenta", "NORMAL" to "Normal", "RAPIDA" to "Rápida", "NO" to "Desactivada"),
                    selectedKey = prefs.parkingAnim
                ) { onUpdatePref(PrefKeys.PARKING_ANIM, it) }
            }

            // ------------------------------------------------------------ Respuesta
            SectionHeader("Vibración y sonido", Icons.Default.Vibration, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                SwitchRow(
                    title = "Vibraciones", subtitle = "Vibrar al realizar acciones",
                    checked = prefs.useVibration, icon = Icons.Default.Vibration
                ) { onUpdatePref(PrefKeys.USE_VIBRATION, it) }
                if (prefs.useVibration) {
                    ChoiceRow(
                        title = "Intensidad", icon = Icons.Default.Tune,
                        options = listOf("SUAVE" to "Suave", "NORMAL" to "Normal", "FUERTE" to "Fuerte"),
                        selectedKey = prefs.vibrationIntensity
                    ) {
                        onUpdatePref(PrefKeys.VIBRATION_INTENSITY, it)
                        FeedbackEngine.preview(context, prefs.copy(vibrationIntensity = it, soundEnabled = false), FeedbackType.SUCCESS)
                    }
                }
                SwitchRow(
                    title = "Sonidos", subtitle = "Pequeños pitidos de confirmación",
                    checked = prefs.soundEnabled, icon = Icons.AutoMirrored.Filled.VolumeUp
                ) { onUpdatePref(PrefKeys.SOUND_ENABLED, it) }
                if (prefs.soundEnabled) {
                    var volume by remember(prefs.soundVolume) { mutableFloatStateOf(prefs.soundVolume.toFloat()) }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Slider(
                            value = volume, onValueChange = { volume = it }, valueRange = 0f..100f,
                            onValueChangeFinished = {
                                val v = volume.roundToInt()
                                onUpdatePref(PrefKeys.SOUND_VOLUME, v)
                                FeedbackEngine.perform(context, prefs.copy(soundVolume = v, useVibration = false), FeedbackType.CLICK)
                            },
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                        Text("${volume.roundToInt()} %", style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 48.dp), textAlign = TextAlign.End)
                    }
                }
                if (prefs.useVibration || prefs.soundEnabled) {
                    ActionRow(title = "Probar", subtitle = "Reproduce el aviso de acción completada", icon = Icons.Default.PlayArrow, showChevron = false) {
                        FeedbackEngine.perform(context, prefs, FeedbackType.SUCCESS)
                    }
                }
            }

            // ------------------------------------------------------------ Avisos
            SectionHeader("Avisos", Icons.Default.Notifications, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ActionRow(
                        title = "Notificaciones",
                        subtitle = if (notifGranted) "Permitidas" else "Bloqueadas: no recibirás recordatorios ni avisos de parking",
                        icon = if (notifGranted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                        tint = if (notifGranted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                    ) {
                        if (notifGranted) systemSettingsLauncher.launch(appNotificationSettingsIntent(context))
                        else notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else {
                    ActionRow(title = "Notificaciones", subtitle = "Gestiona los canales de aviso", icon = Icons.Default.NotificationsActive) {
                        systemSettingsLauncher.launch(appNotificationSettingsIntent(context))
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ActionRow(
                        title = "Alarmas exactas",
                        subtitle = if (exactAlarms) "Los avisos llegan a la hora exacta" else "Desactivadas: los avisos pueden llegar con unos minutos de retraso",
                        icon = Icons.Default.Alarm,
                        tint = if (exactAlarms) MaterialTheme.colorScheme.onSurface else LocalStatusColors.current.warn
                    ) {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
                        try { systemSettingsLauncher.launch(intent) } catch (e: Exception) { systemSettingsLauncher.launch(appNotificationSettingsIntent(context)) }
                    }
                }
            }

            // ------------------------------------------------------------ Gasolineras
            SectionHeader("Radar de gasolineras", Icons.Default.LocalGasStation, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                var radius by remember(prefs.radarRadiusKm) { mutableFloatStateOf(prefs.radarRadiusKm.toFloat()) }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Text("Radio de búsqueda inicial", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(formatDistance(radius.roundToInt(), prefs), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = radius, onValueChange = { radius = it }, valueRange = 5f..60f, steps = 10,
                        onValueChangeFinished = { onUpdatePref(PrefKeys.RADAR_RADIUS, radius.roundToInt()) }
                    )
                }
                ChoiceRow(
                    title = "Combustible por defecto", icon = Icons.Default.LocalGasStation,
                    options = listOf("AUTO" to "Gasolina 95 (predeterminado)", "Gasolina 95" to "Gasolina 95", "Diésel" to "Diésel", "Eléctrico" to "Eléctrico"),
                    selectedKey = prefs.defaultFuel
                ) { onUpdatePref(PrefKeys.DEFAULT_FUEL, it) }
                SwitchRow(
                    title = "Aviso al terminar de buscar", subtitle = "Vibra o suena cuando se cargan las gasolineras",
                    checked = prefs.radarSound, icon = Icons.Default.NotificationImportant
                ) { onUpdatePref(PrefKeys.RADAR_SOUND, it) }
                SwitchRow(
                    title = "Deslizador del mapa", subtitle = "Ocúltalo para tener más espacio visual",
                    checked = prefs.showFuelControls, icon = Icons.Default.LinearScale
                ) { onUpdatePref(PrefKeys.SHOW_FUEL_CONTROLS, it) }
            }

            // ------------------------------------------------------------ Unidades
            SectionHeader("Idioma y formato", Icons.Default.Straighten, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                ChoiceRow(
                    "Idioma",
                    listOf("SYSTEM" to "Según el sistema") + I18n.languages.map { (code, name) -> code to name },
                    prefs.language, Icons.Default.Translate
                ) { onUpdatePref(PrefKeys.LANGUAGE, it) }
                ChoiceRow("Distancia", listOf("Kilómetros" to "Kilómetros", "Millas" to "Millas"), prefs.unitDist, Icons.Default.Route) { onUpdatePref(PrefKeys.UNIT_DIST, it) }
                ChoiceRow("Moneda", listOf("Euros (€)" to "Euros (€)", "Dólares ($)" to "Dólares ($)"), prefs.unitCurr, Icons.Default.Payments) { onUpdatePref(PrefKeys.UNIT_CURR, it) }
                ChoiceRow("Volumen", listOf("Litros" to "Litros", "Galones" to "Galones"), prefs.unitVol, Icons.Default.WaterDrop) { onUpdatePref(PrefKeys.UNIT_VOL, it) }
                ChoiceRow(
                    "Formato de fecha",
                    listOf("Sistema" to "Según el sistema", "dd/mm/yyyy" to "dd/mm/aaaa", "mm/dd/yyyy" to "mm/dd/aaaa", "dd/mm/yy" to "dd/mm/aa"),
                    prefs.dateFormat, Icons.Default.CalendarMonth
                ) { onUpdatePref(PrefKeys.DATE_FORMAT, it) }
            }

            // ------------------------------------------------------------ Datos
            SectionHeader("Datos y privacidad", Icons.Default.Storage, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                ActionRow("Hacer copia completa", if (prefs.lastBackup > 0) "Última copia: ${formatDate(prefs.lastBackup, prefs)}" else "Todavía no has hecho ninguna", Icons.Default.Upload) { exporting = true }
                ActionRow("Restaurar una copia", "También valen las copias antiguas en JSON", Icons.Default.Download) { importLauncher.launch(arrayOf("*/*")) }
                ChoiceRow(
                    title = "Recordar la copia", icon = Icons.Default.NotificationsActive,
                    options = listOf("0" to "Nunca", "30" to "Cada mes", "90" to "Cada 3 meses"), selectedKey = prefs.backupReminderDays.toString()
                ) { onUpdatePref(PrefKeys.BACKUP_REMINDER, it.toInt()); BackupReminder.sync(context, hasVehicles) }
                val trashCount = deletedVehicles.size + deletedExpenses.size
                ActionRow("Papelera de reciclaje", if (trashCount == 0) "Vacía" else "$trashCount elemento(s) para restaurar", Icons.Default.Restore) { showTrashDialog = true }
                ActionRow("Política de privacidad", "Consulta cómo tratamos (o no) tus datos", Icons.Default.PrivacyTip) { onNavigateToLegal(false) }
                ActionRow("Términos de uso", "Condiciones y avisos importantes", Icons.Default.Gavel) { onNavigateToLegal(true) }
                ActionRow("Borrar todos los datos", "Acción destructiva e irreversible", Icons.Default.DeleteForever, tint = MaterialTheme.colorScheme.error) { showDeleteDialog = true }
            }

            // ------------------------------------------------------------ Comunidad
            SectionHeader("Ayuda y comunidad", Icons.Default.Share, Modifier.padding(horizontal = 16.dp))
            SettingsCard {
                ActionRow("Guía de usuario", "Aprende a exprimir NextDrive", Icons.AutoMirrored.Filled.MenuBook) { onNavigateToUserGuide() }
                ActionRow("Compartir aplicación", "Recomienda NextDrive a un amigo", Icons.Default.Share) {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_TEXT, "¡Prueba NextDrive para gestionar tu coche! https://github.com/carlosalarcongu/NextDrive.git"); type = "text/plain" }
                    context.startActivity(Intent.createChooser(sendIntent, "Compartir vía..."))
                }
                ActionRow("Créditos de las fotos", "Autores y licencias de los diseños de fábrica", Icons.Default.PhotoLibrary) { showCreditsDialog = true }
                ActionRow("Restablecer apariencia", "Vuelve al aspecto original (no borra datos)", Icons.Default.SettingsBackupRestore) { showResetDialog = true }
            }

            Text(
                "NextDrive ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 32.dp)
            )
        }

        if (showCreditsDialog) {
            val designs = remember { FactoryDesigns.all(context).sortedWith(compareBy({ it.brand.lowercase() }, { it.models.first() }, { it.fromYear })) }
            AlertDialog(
                onDismissRequest = { showCreditsDialog = false },
                title = { Text("Créditos de las fotos") },
                text = {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { Text("Fotografías de Wikimedia Commons, recortadas y pasadas a escala de grises. Cada imagen modificada mantiene la licencia de su original.", style = MaterialTheme.typography.bodySmall) }
                        items(designs) { d ->
                            Column(Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(d.sourceUrl))) } }) {
                                Text(d.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text("${d.author} · ${d.license}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FactoryViews.of(context, d).forEach { view ->
                                Text(tr(view.side.label) + ": ${view.author} · ${view.license}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().clickable { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(view.sourceUrl))) } }.padding(vertical = 4.dp))
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showCreditsDialog = false }) { Text("Cerrar") } }
            )
        }
        if (showResetDialog) {
            AlertDialog(
                onDismissRequest = { showResetDialog = false },
                title = { Text("¿Restablecer apariencia?") },
                text = { Text("Se restaurarán el tema, los colores, el tamaño de letra, la accesibilidad, la vibración y el sonido. Tus vehículos y gastos no se tocan.") },
                confirmButton = { Button(onClick = { onResetAppearance(); showResetDialog = false; feedback(FeedbackType.SUCCESS) }) { Text("Restablecer") } },
                dismissButton = { TextButton(onClick = { showResetDialog = false }) { Text("Cancelar") } }
            )
        }
        if (showTrashDialog) {
            AlertDialog(onDismissRequest = { showTrashDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false), modifier = Modifier.fillMaxWidth(0.9f).fillMaxHeight(0.8f), title = { Text("Papelera de Reciclaje") }, text = { if (deletedVehicles.isEmpty() && deletedExpenses.isEmpty()) { Text("La papelera está vacía.") } else { LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(deletedVehicles) { v -> Card { Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("🚗 ${v.model}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); IconButton(onClick = { viewModel.restoreVehicle(v); feedback(FeedbackType.SUCCESS) }) { Icon(Icons.Default.Restore, "Restaurar", tint = MaterialTheme.colorScheme.primary) }; IconButton(onClick = { viewModel.hardDeleteVehicle(v); feedback(FeedbackType.WARNING) }) { Icon(Icons.Default.DeleteForever, "Destruir", tint = MaterialTheme.colorScheme.error) } } } }; items(deletedExpenses) { e -> Card { Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("🔧 ${e.title} (${formatMoney(e.totalCost, prefs)})", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); IconButton(onClick = { viewModel.restoreExpense(e); feedback(FeedbackType.SUCCESS) }) { Icon(Icons.Default.Restore, "Restaurar", tint = MaterialTheme.colorScheme.primary) }; IconButton(onClick = { viewModel.hardDeleteExpense(e); feedback(FeedbackType.WARNING) }) { Icon(Icons.Default.DeleteForever, "Destruir", tint = MaterialTheme.colorScheme.error) } } } } } } }, confirmButton = { TextButton(onClick = { showTrashDialog = false }) { Text("Cerrar") } }, dismissButton = { if (deletedVehicles.isNotEmpty() || deletedExpenses.isNotEmpty()) { TextButton(onClick = { viewModel.emptyTrash(); feedback(FeedbackType.WARNING) }) { Text("Vaciar Todo", color = MaterialTheme.colorScheme.error) } } })
        }
        if (showDeleteDialog) { AlertDialog(onDismissRequest = { showDeleteDialog = false }, title = { Text("¿BORRAR TODO?") }, text = { Text("Se eliminará todo tu garaje y gastos de forma irreversible.") }, confirmButton = { Button(onClick = { viewModel.deleteAllData(); wipePrivateFiles(context); onUpdatePref(PrefKeys.OWNER_NAME, ""); showDeleteDialog = false; feedback(FeedbackType.WARNING) }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("BORRAR") } }, dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancelar") } }) }
    }
    QuickPanel(exporting, "Copia de seguridad", { exporting = false }) {
        ExportForm { password ->
            exportPassword = password
            runCatching { exportLauncher.launch(backupFileName(password != null)) }.onFailure { Toast.makeText(context, I18n.tr("No se pudo guardar la copia"), Toast.LENGTH_LONG).show() }
        }
    }
    QuickPanel(backup != BackupState.Idle, "Copia de seguridad", viewModel::closeBackup) {
        BackupProgress(backup, onPassword = { uri, password -> viewModel.openBackup(context, uri, password) }, onRestore = { viewModel.restoreBackup(context, it) }, onClose = viewModel::closeBackup)
    }
    }
}

/** Borra las copias que la app guarda de fotos, tickets y recortes (los archivos originales del usuario no se tocan). */
internal fun wipePrivateFiles(context: Context) {
    listOf(context.filesDir, context.cacheDir).forEach { java.io.File(it, "tickets").deleteRecursively() }
    File(context.cacheDir, "restaurar").deleteRecursively()
    listOf("vehicles", "holo_cutouts", PrivateFiles.DIR).forEach { java.io.File(context.filesDir, it).deleteRecursively() }
    context.filesDir.listFiles { f -> f.name.startsWith("vehicle_image_") }?.forEach { it.delete() }
}

private fun canScheduleExact(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

private fun appNotificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
