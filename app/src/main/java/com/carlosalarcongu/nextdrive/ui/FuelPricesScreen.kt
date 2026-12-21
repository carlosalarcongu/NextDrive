package com.carlosalarcongu.nextdrive.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import com.carlosalarcongu.nextdrive.ui.theme.LocalIsDarkTheme
import java.io.File
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.net.URL
import com.carlosalarcongu.nextdrive.ui.theme.LocalStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

fun getBrandColor(brand: String): Color {
    val upper = brand.uppercase()
    return when {
        upper.contains("REPSOL") -> Color(0xFFFF5722)
        upper.contains("CEPSA") -> Color(0xFFD32F2F)
        upper.contains("PLENOIL") -> Color(0xFF1976D2)
        upper.contains("BALLENOIL") -> Color(0xFF03A9F4)
        upper.contains("GALP") -> Color(0xFFFF9800)
        upper.contains("SHELL") -> Color(0xFFFFC107)
        upper.contains("BP") -> Color(0xFF4CAF50)
        upper.contains("ENDESA") || upper.contains("IBERDROLA") || upper.contains("TESLA") -> Color(0xFF00BCD4)
        else -> Color.LightGray
    }
}

fun getPriceColor(price: Double, isElectric: Boolean = false): Color {
    if (price <= 0.0) return Color.Gray
    if (isElectric) return Color(0xFF00BCD4)

    val minPrice = 1.20
    val maxPrice = 1.80
    val ratio = ((price - minPrice) / (maxPrice - minPrice)).coerceIn(0.0, 1.0).toFloat()
    val r = (ratio * 255).toInt().coerceIn(0, 255)
    val g = ((1f - ratio) * 200 + 55).toInt().coerceIn(0, 255)
    return Color(r, g, 0)
}

fun createPriceMarkerDrawable(context: Context, priceText: String, priceValue: Double, brandColor: Color, isElectric: Boolean): Drawable {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.textSize = 34f
    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    paint.textAlign = Paint.Align.CENTER

    val textBounds = Rect()
    paint.getTextBounds(priceText, 0, priceText.length, textBounds)

    val paddingX = 20
    val paddingY = 12
    val width = textBounds.width() + paddingX * 2
    val height = textBounds.height() + paddingY * 2
    val arrowHeight = 14

    val bitmap = Bitmap.createBitmap(width, height + arrowHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
    val path = Path().apply { moveTo(width / 2f - 12f, height.toFloat()); lineTo(width / 2f + 12f, height.toFloat()); lineTo(width / 2f, height.toFloat() + arrowHeight.toFloat()); close() }

    paint.style = Paint.Style.FILL
    paint.color = if (priceValue > 0) getPriceColor(priceValue, isElectric).toArgb() else android.graphics.Color.DKGRAY
    canvas.drawRoundRect(rect, 12f, 12f, paint)
    canvas.drawPath(path, paint)

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 3.5f
    paint.color = brandColor.toArgb()
    canvas.drawRoundRect(rect, 12f, 12f, paint)
    canvas.drawPath(path, paint)

    paint.style = Paint.Style.FILL
    paint.color = if (priceValue > 1.45 || isElectric) android.graphics.Color.WHITE else android.graphics.Color.BLACK
    canvas.drawText(priceText, width / 2f, height / 2f + textBounds.height() / 2f - 2f, paint)

    return BitmapDrawable(context.resources, bitmap)
}

data class GasStationData(
    val name: String, val brand: String,
    val lat: Double, val lon: Double,
    val price95: Double, val price98: Double, val priceDiesel: Double, val priceElectric: Double,
    val distanceMeters: Float,
    val address: String = "",
    val schedule: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuelPricesScreen(onNavigateToSettings: () -> Unit) {
    val context = LocalContext.current
    val userPrefs = LocalUserPrefs.current
    val currentPrefs by rememberUpdatedState(userPrefs)
    var radarAlertDone by remember { mutableStateOf(false) }
    val initialFuel = userPrefs.defaultFuel.takeIf { it in FuelRadar.FUELS } ?: "Gasolina 95"
    var viewMode by remember { mutableStateOf("LISTA") }
    var sortBy by remember { mutableStateOf(initialFuel) }
    var mapFuelType by remember { mutableStateOf(initialFuel) }

    var stations by remember { mutableStateOf<List<GasStationData>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var pricesDay by remember { mutableStateOf<String?>(null) }

    // NUEVO: Control de radio y refresco manual
    var searchRadiusKm by remember { mutableStateOf(userPrefs.radarRadiusKm.coerceIn(5, 60).toFloat()) }
    var refreshTrigger by remember { mutableStateOf(0) }

    var userLocation by remember { mutableStateOf<Location?>(null) }
    var hasLocationPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }

    val locationManager = remember { context.getSystemService(Context.LOCATION_SERVICE) as LocationManager }

    val permisoGPSLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission()) { concedido ->
        hasLocationPermission = concedido
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) permisoGPSLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    // OBTENCIÓN ÚNICA DE UBICACIÓN
    DisposableEffect(hasLocationPermission, refreshTrigger) {
        if (hasLocationPermission) {
            val locationListener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    userLocation = location
                    try { locationManager.removeUpdates(this) } catch(e: Exception){} // Apaga el GPS al atrapar la primera
                }
            }
            try {
                val loc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (loc != null) userLocation = loc
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, locationListener)
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 1000L, 1f, locationListener)
            } catch(e: SecurityException) {}

            onDispose { try { locationManager.removeUpdates(locationListener) } catch(e: Exception){} }
        } else {
            onDispose {}
        }
    }

    LaunchedEffect(userLocation, refreshTrigger) {
        if (userLocation == null) return@LaunchedEffect // Espera hasta tener GPS

        val refLat = userLocation!!.latitude
        val refLon = userLocation!!.longitude

        isLoading = true
        loadError = null
        val result = withContext(Dispatchers.IO) {
            // Copia del día en un fichero (el listado de toda España pesa varios MB)
            val sharedPrefs = context.getSharedPreferences("FuelCache", Context.MODE_PRIVATE)
            val cacheFile = File(context.cacheDir, "radar/precios.json")
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val cachedDay = sharedPrefs.getString("day", null)
            runCatching {
                val (json, day) = if (FuelRadar.isCacheFresh(cachedDay, today, cacheFile)) {
                    cacheFile.readText() to today
                } else {
                    try {
                        val fresh = URL(FuelRadar.API_URL).readText()
                        cacheFile.parentFile?.mkdirs(); cacheFile.writeText(fresh)
                        sharedPrefs.edit().remove("json").remove("date").putString("day", today).apply()
                        fresh to today
                    } catch (e: Exception) {
                        // Sin conexión: se usa la última copia aunque sea de otro día
                        if (cacheFile.exists() && cacheFile.length() > 0) cacheFile.readText() to cachedDay else throw e
                    }
                }
                FuelRadar.parseStations(json, refLat, refLon) to day
            }
        }
        result.onSuccess { (list, day) -> stations = list; pricesDay = day }
            .onFailure { loadError = "No se han podido descargar los precios. Comprueba la conexión y pulsa refrescar." }
        isLoading = false

        // Aviso opcional al terminar la búsqueda (respeta los ajustes globales de vibración y sonido)
        // Solo una vez por visita: la ubicación puede llegar varias veces seguidas
        val latestPrefs = currentPrefs
        if (!radarAlertDone && latestPrefs.radarSound && stations.isNotEmpty()) {
            radarAlertDone = true
            FeedbackEngine.perform(context, latestPrefs, FeedbackType.PING)
        }
    }

    // FILTRADO INSTANTÁNEO POR RADIO Y TIPO
    val visibleStations = remember(sortBy, searchRadiusKm, stations) { FuelRadar.visible(stations, sortBy, searchRadiusKm) }
    val summary = remember(visibleStations, sortBy) { FuelRadar.summary(visibleStations, sortBy) }

    Scaffold(
        topBar = {
            Surface(shadowElevation = 4.dp) {
                TopAppBar(
                    title = { Text("ESTACIONES CERCANAS", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = {
                            context.getSharedPreferences("FuelCache", Context.MODE_PRIVATE).edit().clear().apply()
                            isLoading = true
                            userLocation = null
                            refreshTrigger++
                        }) { Icon(Icons.Default.Refresh, "Refrescar") }
                        IconButton(onClick = onNavigateToSettings) { Icon(Icons.Default.Settings, "Ajustes") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    windowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp) // CABECERA ESTRECHA
                )
            }
        }
    ) { paddingValues ->
        val prefs = LocalUserPrefs.current // Pillamos preferencias para saber si ocultar controles
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            TabRow(selectedTabIndex = if (viewMode == "LISTA") 0 else 1) {
                Tab(selected = viewMode == "LISTA", onClick = { viewMode = "LISTA" }, text = { Text("LISTADO", fontWeight = FontWeight.Bold) }, icon = { Icon(Icons.Default.FormatListBulleted, "") })
                Tab(selected = viewMode == "MAPA", onClick = { viewMode = "MAPA" }, text = { Text("MAPA", fontWeight = FontWeight.Bold) }, icon = { Icon(Icons.Default.Map, "") })
            }

            // CONTROLES DE RADIO: Ahora súper finos y ocultables
            if (prefs.showFuelControls) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Radio: ${searchRadiusKm.toInt()} km", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                        Spacer(modifier = Modifier.width(12.dp))
                        Slider(
                            value = searchRadiusKm,
                            onValueChange = { searchRadiusKm = it },
                            valueRange = 5f..60f,
                            steps = 10,
                            modifier = Modifier.weight(1f).height(24.dp)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                // ... (Todo el mapa y listado idéntico) ...
                if (!hasLocationPermission) {
                    RadarMessage("Activa la ubicación", "El radar necesita saber dónde estás para buscar las gasolineras más baratas cerca de ti.", "Permitir ubicación") {
                        permisoGPSLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                } else if (loadError != null) {
                    RadarMessage("Sin precios", loadError!!, "Reintentar") { loadError = null; refreshTrigger++ }
                } else if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SpeedometerLoader() }
                } else if (viewMode == "LISTA") {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = sortBy == "Gasolina 95", onClick = { sortBy = "Gasolina 95" }, label = { Text("95") })
                                FilterChip(selected = sortBy == "Gasolina 98", onClick = { sortBy = "Gasolina 98" }, label = { Text("98") })
                                FilterChip(selected = sortBy == "Diésel", onClick = { sortBy = "Diésel" }, label = { Text("Diésel") })
                                FilterChip(selected = sortBy == "Eléctrico", onClick = { sortBy = "Eléctrico" }, label = { Text("Eléctrico", color = if (sortBy == "Eléctrico") Color(0xFF00BCD4) else Color.Unspecified) })
                            }
                        }
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            item { RadarSummaryCard(summary, sortBy, pricesDay, searchRadiusKm.toInt()) }
                            items(visibleStations) { station -> GasStationCard(station, sortBy) }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                        val darkMap = LocalIsDarkTheme.current
                        AndroidView(
                            factory = { ctx ->
                                configureOsmdroid(ctx)
                                MapView(ctx).apply {
                                    setTileSource(TileSourceFactory.MAPNIK)
                                    setMultiTouchControls(true)
                                    isTilesScaledToDpi = true
                                    minZoomLevel = 5.0
                                    maxZoomLevel = 19.0
                                    controller.setZoom(14.0)
                                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                                    onResume()
                                }
                            },
                            onRelease = { map -> map.onPause(); map.onDetach() },
                            update = { map ->
                                // Mapa oscuro solo con el tema oscuro (antes se invertía siempre)
                                if (darkMap) {
                                    val inverseMatrix = ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))
                                    val grayscaleMatrix = ColorMatrix().apply { setSaturation(0f) }
                                    grayscaleMatrix.postConcat(inverseMatrix)
                                    map.overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(grayscaleMatrix))
                                } else {
                                    map.overlayManager.tilesOverlay.setColorFilter(null)
                                }
                                map.overlays.clear()
                                val centerPoint = GeoPoint(userLocation?.latitude ?: 43.4623, userLocation?.longitude ?: -3.8100)
                                // Centrar solo cuando cambia la ubicación: antes se recentraba en cada
                                // actualización y era imposible desplazarse por el mapa
                                val centerKey = "${centerPoint.latitude},${centerPoint.longitude}"
                                if (map.tag != centerKey) { map.controller.setCenter(centerPoint); map.tag = centerKey }
                                if (userLocation != null) map.overlays.add(Marker(map).apply { position = centerPoint; icon = ContextCompat.getDrawable(context, android.R.drawable.ic_menu_mylocation); setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER) })

                                visibleStations.forEach { station ->
                                    val currentPrice = when(mapFuelType) { "Diésel" -> station.priceDiesel; "Eléctrico" -> station.priceElectric; else -> station.price95 }
                                    if (currentPrice > 0.0) {
                                        map.overlays.add(Marker(map).apply {
                                            position = GeoPoint(station.lat, station.lon)
                                            title = station.name
                                            val priceText = if (mapFuelType == "Eléctrico") "${currentPrice}€/kWh" else "${currentPrice}€"
                                            icon = createPriceMarkerDrawable(context, priceText, currentPrice, getBrandColor(station.brand), mapFuelType == "Eléctrico")
                                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                            setOnMarkerClickListener { _, _ -> openStationInMaps(context, station); true }
                                        })
                                    }
                                }
                                map.invalidate()
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(modifier = Modifier.align(Alignment.TopCenter).padding(16.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)) {
                            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = mapFuelType == "Gasolina 95", onClick = { mapFuelType = "Gasolina 95"; sortBy = "Gasolina 95" }, label = { Text("95") })
                                FilterChip(selected = mapFuelType == "Diésel", onClick = { mapFuelType = "Diésel"; sortBy = "Diésel" }, label = { Text("Diésel") })
                                FilterChip(selected = mapFuelType == "Eléctrico", onClick = { mapFuelType = "Eléctrico"; sortBy = "Eléctrico" }, label = { Text("Eléctrico", color = if (mapFuelType == "Eléctrico") Color(0xFF00BCD4) else Color.Unspecified) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Abre la estación en Google Maps o, si no está instalado, en cualquier app de mapas. */
internal fun openStationInMaps(context: Context, station: GasStationData) {
    val uri = Uri.parse("geo:0,0?q=${station.lat},${station.lon}(${Uri.encode(station.name)})")
    val google = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")
    try { context.startActivity(google) } catch (e: Exception) {
        try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
    }
}

@Composable
private fun RadarMessage(title: String, text: String, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Button(onClick = onAction) { Text(action) }
    }
}

/** Resumen sobre la lista: la más barata, la media de la zona y el ahorro de llenar el depósito. */
@Composable
internal fun RadarSummaryCard(summary: RadarSummary, fuel: String, pricesDay: String?, radiusKm: Int) {
    val prefs = LocalUserPrefs.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            if (summary.cheapest == null) {
                Text(
                    if (fuel == "Eléctrico") "El Ministerio no publica precios de recarga eléctrica: no hay datos oficiales que mostrar."
                    else "Ninguna estación vende $fuel en $radiusKm km. Amplía el radio.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text("${summary.count} estaciones en $radiusKm km", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Más barata: ${summary.cheapest.name} · ${formatUnitPrice(FuelRadar.priceFor(summary.cheapest, fuel), prefs)}",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold
                )
                summary.average?.let { Text("Media de la zona: ${formatUnitPrice(it, prefs)}", style = MaterialTheme.typography.bodySmall) }
                summary.savingPerTank?.takeIf { it >= 0.5 }?.let {
                    Text("Ahorras ${formatMoney(it, prefs)} por depósito de 50 L frente a la media", style = MaterialTheme.typography.bodySmall, color = LocalStatusColors.current.ok)
                }
            }
            pricesDay?.let { Text("Precios oficiales del $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

@Composable
fun GasStationCard(station: GasStationData, highlightedSort: String) {
    val context = LocalContext.current
    val brandColor = getBrandColor(station.brand)
    val isElectricOnly = station.priceElectric > 0 && station.price95 == 0.0

    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(brandColor.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(if (isElectricOnly) Icons.Default.ElectricalServices else Icons.Default.LocalGasStation, "", tint = brandColor)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(station.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    val distStr = if (station.distanceMeters > 1000) "%.1f km".format(station.distanceMeters / 1000) else "${station.distanceMeters.toInt()} m"
                    Text("A $distStr de ti", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (station.address.isNotBlank()) Text(station.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = { openStationInMaps(context, station) },
                    modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
                ) { Icon(Icons.Default.Place, "Ver en mapa", tint = MaterialTheme.colorScheme.primary) }
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (station.price95 > 0.0) PriceTag("Gasolina 95", "${station.price95}€", highlightedSort == "Gasolina 95", false, station.price95)
                if (station.price98 > 0.0) PriceTag("Gasolina 98", "${station.price98}€", highlightedSort == "Gasolina 98", false, station.price98)
                if (station.priceDiesel > 0.0) PriceTag("Diésel", "${station.priceDiesel}€", highlightedSort == "Diésel", false, station.priceDiesel)
                if (station.priceElectric > 0.0) PriceTag("Recarga", "${station.priceElectric}€/kWh", highlightedSort == "Eléctrico", true, station.priceElectric)
            }
        }
    }
}

@Composable
fun PriceTag(type: String, priceStr: String, isHighlighted: Boolean, isElectric: Boolean, priceVal: Double) {
    val priceColor = getPriceColor(priceVal, isElectric)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = if (isHighlighted) Modifier.background(priceColor.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(8.dp) else Modifier.padding(8.dp)) {
        Text(type, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Text(priceStr, style = MaterialTheme.typography.titleMedium, color = priceColor, fontWeight = FontWeight.ExtraBold)
    }
}

/**
 * Configura osmdroid antes de crear el mapa. Sin esto intentaba guardar la caché de
 * teselas en el almacenamiento externo, al que la app no puede escribir desde Android 10,
 * y el mapa se quedaba en gris. Además el servidor de OpenStreetMap exige identificar la app.
 */
private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    config.load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
    config.userAgentValue = context.packageName
    val base = File(context.cacheDir, "osmdroid").apply { mkdirs() }
    config.osmdroidBasePath = base
    config.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
}
