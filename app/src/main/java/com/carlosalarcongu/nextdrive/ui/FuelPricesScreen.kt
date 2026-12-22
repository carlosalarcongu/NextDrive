package com.carlosalarcongu.nextdrive.ui

import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Navigation
import com.carlosalarcongu.nextdrive.ui.theme.LocalReduceMotion
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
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
    val schedule: String = "",
    /** Datos de recarga si es una estación eléctrica. */
    val charge: ChargeStation? = null
)

internal fun ChargeStation.asStation() = GasStationData(
    name = name, brand = operator, lat = lat, lon = lon, price95 = 0.0, price98 = 0.0, priceDiesel = 0.0, priceElectric = pricePerKwh ?: 0.0,
    distanceMeters = distanceMeters, address = address, schedule = if (open24h) "24 h" else "", charge = this
)

/** "3 de 8 libres · hasta 50 kW · CCS2, Tipo 2" */
internal fun chargeSummary(c: ChargeStation): String = listOfNotNull(
    "${c.available} de ${c.total} libres", c.maxKw?.let { "hasta ${formatNumber(it, if (it % 1.0 == 0.0) 0 else 1)} kW" }, c.connectors.takeIf { it.isNotEmpty() }?.joinToString(", ")
).joinToString(" · ")

/** Marcador de recarga: rayo verde (libre), naranja (ocupado) o gris (sin servicio o sin dato); los grupos llevan su número. */
private fun createChargeDrawable(context: Context, m: ChargeMarker): Drawable {
    val d = context.resources.displayMetrics.density
    val size = ((if (m.isCluster) 44 else 34) * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val canvas = Canvas(bmp); val c = size / 2f
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = when { m.isCluster -> 0xFF00838F.toInt(); m.status == "AVAILABLE" -> 0xFF2E7D32.toInt(); m.status == "CHARGING" || m.status == "RESERVED" -> 0xFFEF6C00.toInt(); else -> 0xFF607D8B.toInt() }
    canvas.drawCircle(c, c, c - d, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = android.graphics.Color.WHITE; canvas.drawCircle(c, c, c - 2 * d, p); p.style = Paint.Style.FILL
    if (m.isCluster) {
        p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = (if (m.chargers > 999) 11 else 14) * d
        canvas.drawText(m.chargers.toString(), c, c + p.textSize * 0.36f, p)
    } else {
        val u = size / 34f
        canvas.drawPath(Path().apply { moveTo(19 * u, 7 * u); lineTo(10 * u, 19 * u); lineTo(16 * u, 19 * u); lineTo(14 * u, 27 * u); lineTo(24 * u, 14.5f * u); lineTo(17.5f * u, 14.5f * u); close() }, p)
    }
    return BitmapDrawable(context.resources, bmp)
}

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
        val forceRefresh = refreshTrigger > 0
        val result = withContext(Dispatchers.IO) {
            // Solo las provincias cercanas, con caché de una hora (al refrescar a mano se ignora)
            val cache = RadarCache(File(context.cacheDir, "radar"), maxAgeMs = if (forceRefresh) 0L else 60 * 60 * 1000L)
            runCatching { FuelRadar.fetch(refLat, refLon, ::radarHttpGet, ::radarHttpPost, cache) }
        }
        result.onSuccess { r ->
            stations = r.stations
            pricesDay = r.sources.joinToString(" + ") { it.label } + " · " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        }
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

    // RECARGA ELÉCTRICA (REVE): el listado pide lo más cercano; el mapa, solo la zona visible
    val electric = sortBy == "Eléctrico"
    var chargeList by remember { mutableStateOf<List<ChargeStation>?>(null) }
    var chargeError by remember { mutableStateOf(false) }
    var chargeMarkers by remember { mutableStateOf<List<ChargeMarker>>(emptyList()) }
    var mapView by remember { mutableStateOf<Pair<GeoBox, Double>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(electric, viewMode, userLocation, searchRadiusKm, refreshTrigger) {
        val loc = userLocation
        if (!electric || loc == null || viewMode != "LISTA") return@LaunchedEffect
        kotlinx.coroutines.delay(350) // mientras se arrastra el radio no se consulta
        chargeList = null; chargeError = false
        withContext(Dispatchers.IO) { runCatching { ChargingRadar.nearest(loc.latitude, loc.longitude, searchRadiusKm.toDouble(), ::radarHttpPost) } }
            .onSuccess { chargeList = it }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; chargeError = true }
    }
    LaunchedEffect(electric, mapView, refreshTrigger) {
        val (box, zoom) = mapView ?: return@LaunchedEffect
        if (!electric) return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { ChargingRadar.markers(box, zoom, ::radarHttpPost, RadarCache(File(context.cacheDir, "radar"), maxAgeMs = 24 * 60 * 60 * 1000L)) } }
            .onSuccess { chargeMarkers = it; chargeError = false }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; chargeError = true }
    }

    // FILTRADO INSTANTÁNEO POR RADIO Y TIPO
    val visibleStations = remember(sortBy, searchRadiusKm, stations) { FuelRadar.visible(stations, sortBy, searchRadiusKm) }
    // Estación tocada: saca el GPS con "Poner rumbo"; una segunda pulsación abre la navegación
    var routeTo by remember { mutableStateOf<GasStationData?>(null) }
    LaunchedEffect(visibleStations, electric) { if (routeTo?.charge != null != electric || (!electric && routeTo !in visibleStations)) routeTo = null }
    val onStationTap: (GasStationData) -> Unit = { st ->
        if (routeTo == st) navigateToStation(context, st)
        else { routeTo = st; FeedbackEngine.perform(context, currentPrefs, FeedbackType.SELECT) }
    }
    val onChargeTap: (ChargeMarker) -> Unit = { m ->
        val loc = userLocation
        val near = GasStationData(m.name, "", m.lat, m.lon, 0.0, 0.0, 0.0, 0.0, loc?.let { FuelRadar.distanceMeters(it.latitude, it.longitude, m.lat, m.lon) } ?: 0f,
            charge = ChargeStation(m.id!!, m.name, "", "", m.lat, m.lon, m.chargers, if (m.status == "AVAILABLE") 1 else 0, emptyList(), null, null, false, 0f))
        if (routeTo?.charge?.id == m.id) navigateToStation(context, near)
        else {
            routeTo = near; FeedbackEngine.perform(context, currentPrefs, FeedbackType.SELECT)
            // El precio, la potencia y los conectores llegan al pedir su ficha
            if (!m.id.startsWith("geo_")) scope.launch {
                val full = withContext(Dispatchers.IO) { runCatching { ChargingRadar.station(m.id, loc?.latitude ?: m.lat, loc?.longitude ?: m.lon, ::radarHttpGet) }.getOrNull() }
                if (full != null && routeTo?.charge?.id == m.id) routeTo = full.asStation()
            }
        }
    }
    val summary = remember(visibleStations, sortBy) { FuelRadar.summary(visibleStations, sortBy) }

    val prefs = LocalUserPrefs.current // Pillamos preferencias para saber si ocultar controles
    val bottomSpace = LocalBottomSpace.current
    val showMap = viewMode == "MAPA" && hasLocationPermission && if (electric) userLocation != null else (loadError == null && !isLoading)
    // El mapa ocupa toda la pantalla, también bajo el menú; los controles flotan encima
    Box(Modifier.fillMaxSize().clipToBounds()) {
        if (showMap) {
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
                        // La zona visible, medio segundo después de dejar de moverse
                        fun report() { val b = boundingBox; if (b.latNorth > b.latSouth) mapView = GeoBox(b.latNorth, b.lonEast, b.latSouth, b.lonWest) to zoomLevelDouble }
                        addMapListener(org.osmdroid.events.DelayedMapListener(object : org.osmdroid.events.MapListener {
                            override fun onScroll(e: org.osmdroid.events.ScrollEvent?): Boolean { report(); return false }
                            override fun onZoom(e: org.osmdroid.events.ZoomEvent?): Boolean { report(); return false }
                        }, 500))
                        addOnFirstLayoutListener { _, _, _, _, _ -> report() }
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

                    if (electric) chargeMarkers.forEach { m ->
                        map.overlays.add(Marker(map).apply {
                            position = GeoPoint(m.lat, m.lon); title = m.name
                            icon = createChargeDrawable(context, m)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            setOnMarkerClickListener { _, _ ->
                                if (m.isCluster) map.controller.animateTo(GeoPoint(m.lat, m.lon), (map.zoomLevelDouble + 2).coerceAtMost(18.5), 450L) else onChargeTap(m)
                                true
                            }
                        })
                    }
                    visibleStations.forEach { station ->
                        val currentPrice = when(mapFuelType) { "Diésel" -> station.priceDiesel; "Eléctrico" -> station.priceElectric; else -> station.price95 }
                        if (currentPrice > 0.0) {
                            map.overlays.add(Marker(map).apply {
                                position = GeoPoint(station.lat, station.lon)
                                title = station.name
                                val priceText = if (mapFuelType == "Eléctrico") "${currentPrice}€/kWh" else "${currentPrice}€"
                                icon = createPriceMarkerDrawable(context, priceText, currentPrice, getBrandColor(station.brand), mapFuelType == "Eléctrico")
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                setOnMarkerClickListener { _, _ -> onStationTap(station); true }
                            })
                        }
                    }
                    map.invalidate()
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(Modifier.fillMaxWidth().then(if (showMap) Modifier else Modifier.fillMaxHeight()).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ViewSwitch(
                    listOf(Triple("LISTA", "Listado", Icons.Default.FormatListBulleted), Triple("MAPA", "Mapa", Icons.Default.Map)),
                    viewMode, Modifier.weight(1f)
                ) { viewMode = it }
                FloatingAction(Icons.Default.Refresh, "Refrescar") {
                    context.getSharedPreferences("FuelCache", Context.MODE_PRIVATE).edit().clear().apply()
                    isLoading = true
                    userLocation = null
                    refreshTrigger++
                }
                SettingsAction(onNavigateToSettings)
            }

            // CONTROLES DE RADIO: Ahora súper finos y ocultables
            if (prefs.showFuelControls) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Radio: ${formatDistance(searchRadiusKm.toInt(), prefs)}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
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

            if (showMap) {
                Surface(modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = mapFuelType == "Gasolina 95", onClick = { mapFuelType = "Gasolina 95"; sortBy = "Gasolina 95" }, label = { Text("95") })
                        FilterChip(selected = mapFuelType == "Diésel", onClick = { mapFuelType = "Diésel"; sortBy = "Diésel" }, label = { Text("Diésel") })
                        FilterChip(selected = mapFuelType == "Eléctrico", onClick = { mapFuelType = "Eléctrico"; sortBy = "Eléctrico" }, label = { Text("Eléctrico", color = if (mapFuelType == "Eléctrico") Color(0xFF00BCD4) else Color.Unspecified) })
                    }
                }
                if (electric) Text(
                    if (chargeError) "No se han podido cargar los puntos de recarga" else "Puntos de recarga reales · REVE (Ministerio y Red Eléctrica)", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!hasLocationPermission) {
                    RadarMessage("Activa la ubicación", "El radar necesita saber dónde estás para buscar las gasolineras más baratas cerca de ti.", "Permitir ubicación") {
                        permisoGPSLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                } else if (loadError != null && !electric) {
                    RadarMessage("Sin precios", loadError!!, "Reintentar") { loadError = null; refreshTrigger++ }
                } else if (isLoading && !electric) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SpeedometerLoader() }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = sortBy == "Gasolina 95", onClick = { sortBy = "Gasolina 95" }, label = { Text("95") })
                                FilterChip(selected = sortBy == "Gasolina 98", onClick = { sortBy = "Gasolina 98" }, label = { Text("98") })
                                FilterChip(selected = sortBy == "Diésel", onClick = { sortBy = "Diésel" }, label = { Text("Diésel") })
                                FilterChip(selected = sortBy == "Eléctrico", onClick = { sortBy = "Eléctrico" }, label = { Text("Eléctrico", color = if (sortBy == "Eléctrico") Color(0xFF00BCD4) else Color.Unspecified) })
                            }
                        }
                        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = (if (routeTo != null) 150.dp else 16.dp) + bottomSpace), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (electric) {
                                item { ChargeHeader(chargeList, chargeError, searchRadiusKm.toInt()) { refreshTrigger++ } }
                                items(chargeList.orEmpty(), key = { it.id }) { c -> c.asStation().let { st -> GasStationCard(st, sortBy, selected = routeTo?.charge?.id == c.id) { if (routeTo?.charge?.id == c.id) navigateToStation(context, st) else { routeTo = st; FeedbackEngine.perform(context, currentPrefs, FeedbackType.SELECT) } } } }
                                return@LazyColumn
                            }
                            item { RadarSummaryCard(summary, sortBy, pricesDay, searchRadiusKm.toInt()) }
                            items(visibleStations) { station -> GasStationCard(station, sortBy, selected = routeTo == station) { onStationTap(station) } }
                        }
                    }
                }
            }
        }
        RoutePopup(
            station = routeTo.takeIf { electric || (!isLoading && loadError == null) }, fuel = sortBy,
            onGo = { navigateToStation(context, it) }, onClose = { routeTo = null },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomSpace)
        )
    }
}

private fun radarConnection(url: String): java.net.HttpURLConnection =
    (URL(url).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = 10_000; readTimeout = 30_000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "NextDrive-Android")
    }

private fun radarRead(c: java.net.HttpURLConnection): String {
    try {
        if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
        return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    } finally { c.disconnect() }
}

internal fun radarHttpGet(url: String): String = radarRead(radarConnection(url))

internal fun radarHttpPost(url: String, body: String): String = radarRead(radarConnection(url).apply {
    requestMethod = "POST"; doOutput = true
    setRequestProperty("Content-Type", "application/json")
    outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
})

/** Destinos a probar, en orden: navegación de Google Maps, cualquier app de mapas y la web de Google Maps. */
internal fun navigationIntents(station: GasStationData): List<Intent> {
    val at = "${station.lat},${station.lon}"
    return listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$at&mode=d")).setPackage("com.google.android.apps.maps"),
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$at(${Uri.encode(station.name)})")),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$at&travelmode=driving"))
    )
}

/** Pone rumbo a la estación en Google Maps (o en lo que haya instalado). */
internal fun navigateToStation(context: Context, station: GasStationData) {
    for (intent in navigationIntents(station)) if (runCatching { context.startActivity(intent) }.isSuccess) return
}

/**
 * GPS saliente: al tocar una gasolinera emerge desde abajo con su precio y distancia y el botón
 * "Poner rumbo". Pulsarlo (en cualquier parte del panel) abre la navegación en Google Maps.
 */
@Composable
internal fun RoutePopup(station: GasStationData?, fuel: String, onGo: (GasStationData) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val prefs = LocalUserPrefs.current
    val reduceMotion = LocalReduceMotion.current
    // Conserva la última estación mientras el panel se esconde
    var last by remember { mutableStateOf<GasStationData?>(null) }
    if (station != null) last = station
    AnimatedVisibility(
        visible = station != null, modifier = modifier,
        enter = if (reduceMotion) fadeIn() else slideInVertically(spring(dampingRatio = 0.62f, stiffness = 320f)) { it } + scaleIn(initialScale = 0.8f) + fadeIn(),
        exit = if (reduceMotion) fadeOut() else slideOutVertically { it } + fadeOut()
    ) {
        val st = last ?: return@AnimatedVisibility
        val brand = getBrandColor(st.brand)
        val accent = MaterialTheme.colorScheme.primary
        val pulse = if (reduceMotion) 0.4f else rememberInfiniteTransition(label = "gps").animateFloat(0f, 1f, infiniteRepeatable(tween(1600)), label = "pulse").value
        val shape = RoundedCornerShape(26.dp)
        Column(
            Modifier.fillMaxWidth().padding(12.dp).shadow(18.dp, shape).clip(shape)
                .background(Brush.linearGradient(listOf(Color(0xFF17202B), Color(0xFF0C1118))))
                .border(1.5.dp, Brush.linearGradient(listOf(accent, brand)), shape)
                .clickable(onClickLabel = "Poner rumbo") { onGo(st) }
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Radar GPS con la flecha de navegación
                Box(Modifier.size(62.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(accent.copy(alpha = 0.35f * (1f - pulse)), radius = size.minDimension / 2 * (0.45f + 0.55f * pulse))
                        drawCircle(Color.White.copy(alpha = 0.10f), radius = size.minDimension * 0.36f)
                        drawCircle(accent, radius = size.minDimension * 0.36f, style = Stroke(2.dp.toPx()))
                    }
                    Icon(Icons.Default.Navigation, null, tint = Color.White, modifier = Modifier.size(28.dp).rotate(35f))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(st.name, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val price = FuelRadar.priceFor(st, fuel)
                    Text(
                        listOfNotNull(if (price > 0) formatUnitPrice(price, prefs, if (st.charge != null) "kWh" else prefs.volUnit, "€") else null, "A ${stationDistance(st)} de ti").joinToString(" · "),
                        color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, maxLines = 1
                    )
                    st.charge?.let { c ->
                        Text(chargeSummary(c), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        if (c.operator.isNotBlank()) Text(c.operator, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, I18n.tr("Cerrar"), tint = Color.White.copy(alpha = 0.7f)) }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(accent).padding(vertical = 13.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                val on = MaterialTheme.colorScheme.onPrimary
                Icon(Icons.Default.Directions, null, tint = on)
                Spacer(Modifier.width(8.dp))
                Text("Poner rumbo", color = on, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun stationDistance(st: GasStationData) = formatMeters(st.distanceMeters, LocalUserPrefs.current)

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

/** Cabecera del listado de recarga: cuántos hay, el más barato con precio público y de dónde salen. */
@Composable
internal fun ChargeHeader(list: List<ChargeStation>?, error: Boolean, radiusKm: Int, onRetry: () -> Unit) {
    val prefs = LocalUserPrefs.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            when {
                error -> { Text("No se han podido cargar los puntos de recarga"); TextButton(onClick = onRetry) { Text("Reintentar") } }
                list == null -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Buscando puntos de recarga…") }
                list.isEmpty() -> Text("No hay puntos de recarga en ${formatDistance(radiusKm, prefs)}. Amplía el radio.")
                else -> {
                    Text("Los ${list.size} puntos de recarga más cercanos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    list.filter { it.pricePerKwh != null }.minByOrNull { it.pricePerKwh!! }?.let {
                        Text("Más barato: ${it.name} · ${formatUnitPrice(it.pricePerKwh!!, prefs, "kWh", "€")}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Precio publicado por cada operador; puede variar según la tarifa o la app de pago. Hay más puntos en el mapa.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Fuente: REVE · Ministerio para la Transición Ecológica y Red Eléctrica", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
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
                    "Ninguna estación vende $fuel en ${formatDistance(radiusKm, prefs)}. Amplía el radio.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text("${summary.count} estaciones en ${formatDistance(radiusKm, prefs)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Más barata: ${summary.cheapest.name} · ${formatUnitPrice(FuelRadar.priceFor(summary.cheapest, fuel), prefs, symbol = "€")}",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold
                )
                summary.average?.let { Text("Media de la zona: ${formatUnitPrice(it, prefs, symbol = "€")}", style = MaterialTheme.typography.bodySmall) }
                summary.savingPerTank?.takeIf { it >= 0.5 }?.let {
                    Text("Ahorras ${formatNumber(it, 2)} € por depósito de ${formatVolume(50.0, prefs)} frente a la media", style = MaterialTheme.typography.bodySmall, color = LocalStatusColors.current.ok)
                }
            }
            pricesDay?.let { Text("Fuente: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

@Composable
fun GasStationCard(station: GasStationData, highlightedSort: String, selected: Boolean = false, onClick: () -> Unit = {}) {
    val brandColor = getBrandColor(station.brand)
    val isElectricOnly = station.charge != null

    Card(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(brandColor.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(if (isElectricOnly) Icons.Default.ElectricalServices else Icons.Default.LocalGasStation, "", tint = brandColor)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(station.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text("A ${stationDistance(station)} de ti", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (station.address.isNotBlank()) Text(station.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Icon(
                    Icons.Default.Navigation, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = if (selected) 0.25f else 0.1f), CircleShape).padding(10.dp).size(22.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (station.price95 > 0.0) PriceTag("Gasolina 95", "${station.price95}€", highlightedSort == "Gasolina 95", false, station.price95)
                if (station.price98 > 0.0) PriceTag("Gasolina 98", "${station.price98}€", highlightedSort == "Gasolina 98", false, station.price98)
                if (station.priceDiesel > 0.0) PriceTag("Diésel", "${station.priceDiesel}€", highlightedSort == "Diésel", false, station.priceDiesel)
                station.charge?.let { c ->
                    if (station.priceElectric > 0.0) PriceTag("Recarga", formatUnitPrice(station.priceElectric, LocalUserPrefs.current, "kWh", "€"), true, true, station.priceElectric)
                    Column(Modifier.weight(1f).padding(8.dp)) {
                        Text(chargeSummary(c), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = if (c.available > 0) LocalStatusColors.current.ok else LocalStatusColors.current.warn)
                        if (station.priceElectric <= 0.0) Text("El operador no publica el precio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (c.operator.isNotBlank()) Text(c.operator, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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
