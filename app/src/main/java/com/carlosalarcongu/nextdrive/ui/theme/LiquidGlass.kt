package com.carlosalarcongu.nextdrive.ui.theme

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** true cuando la interfaz de cristal líquido está activa. */
val LocalLiquidGlass = staticCompositionLocalOf { false }

/** Color base sobre el que flotan los paneles de cristal (también para las barras del sistema). */
fun glassBase(scheme: ColorScheme, dark: Boolean): Color =
    if (dark) lerp(Color(0xFF070A10), scheme.primary, 0.06f) else lerp(Color(0xFFF3F5FA), scheme.primary, 0.05f)

/**
 * Esquema de color "cristal": el fondo se vuelve transparente (se ve el fondo fluido) y las
 * superficies, translúcidas. Lo que debe leerse sobre cualquier cosa (diálogos, menús, hojas)
 * se mantiene casi opaco.
 */
fun glassify(s: ColorScheme, dark: Boolean): ColorScheme {
    val base = glassBase(s, dark)
    fun pane(alpha: Float, lift: Float) = lerp(base, Color.White, lift).copy(alpha = alpha)
    return s.copy(
        background = Color.Transparent,
        surface = Color.Transparent,
        surfaceVariant = if (dark) pane(0.44f, 0.12f) else pane(0.50f, 0.85f),
        surfaceContainerLowest = if (dark) pane(0.32f, 0.04f) else pane(0.42f, 0.95f),
        surfaceContainerLow = if (dark) pane(0.94f, 0.07f) else pane(0.96f, 0.85f), // hojas inferiores
        surfaceContainer = if (dark) pane(0.94f, 0.09f) else pane(0.96f, 0.9f), // menús desplegables
        surfaceContainerHigh = if (dark) pane(0.97f, 0.11f) else pane(0.98f, 0.92f), // diálogos
        surfaceContainerHighest = if (dark) pane(0.42f, 0.14f) else pane(0.52f, 0.9f), // tarjetas
        primaryContainer = s.primaryContainer.copy(alpha = 0.72f),
        secondaryContainer = s.secondaryContainer.copy(alpha = 0.72f),
        tertiaryContainer = s.tertiaryContainer.copy(alpha = 0.72f),
        outlineVariant = s.outlineVariant.copy(alpha = 0.5f)
    )
}

// ----------------------------------------------------------------------------- Luz

/** De dónde viene la luz que se refleja en los bordes: x −1..1 (izquierda a derecha), y −1 = desde arriba. */
private val RestLight = Offset(-0.45f, -0.9f)
val LocalGlassLight = staticCompositionLocalOf<State<Offset>> { mutableStateOf(RestLight) }

/**
 * La luz sigue la inclinación del móvil, como en un cristal de verdad. Solo escucha el sensor con la
 * app en pantalla, y avisa solo cuando el cambio se nota, para no repintar por el temblor de la mano.
 */
@Composable
fun rememberGlassLight(enabled: Boolean): State<Offset> {
    val light = remember { mutableStateOf(RestLight) }
    val context = LocalContext.current; val owner = LocalLifecycleOwner.current
    DisposableEffect(enabled, owner) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (!enabled || manager == null || sensor == null) { light.value = RestLight; return@DisposableEffect onDispose {} }
        val listener = object : SensorEventListener {
            private var x = 0f
            override fun onSensorChanged(e: SensorEvent) {
                x += (e.values[0] / SensorManager.GRAVITY_EARTH - x) * 0.18f
                val next = tiltedLight(x)
                if (abs(next.x - light.value.x) > 0.03f) light.value = next
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            else if (event == Lifecycle.Event.ON_PAUSE) manager.unregisterListener(listener)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); manager.unregisterListener(listener) }
    }
    return light
}

/** [tilt] −1..1: inclinar el móvil lleva el reflejo hacia el lado que queda arriba. */
internal fun tiltedLight(tilt: Float) = Offset((RestLight.x + tilt * 1.4f).coerceIn(-1f, 1f), RestLight.y)

// ----------------------------------------------------------------------------- Piezas de cristal

/**
 * Canto de una pieza de cristal: un filo de luz que nace donde da la luz, casi desaparece a los lados
 * y vuelve a brillar en la esquina opuesta, con un resplandor interior que le da grosor.
 * No hace nada si el cristal líquido está desactivado.
 */
fun Modifier.liquidRim(shape: Shape, strength: Float = 1f): Modifier = composed {
    if (!LocalLiquidGlass.current) return@composed Modifier
    val light = LocalGlassLight.current; val dark = LocalIsDarkTheme.current
    Modifier.drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val c = Offset(size.width / 2, size.height / 2)
        val peak = (if (dark) 0.62f else 1f) * strength; val side = (if (dark) 0.07f else 0.30f) * strength
        val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = (if (dark) 0.055f else 0.16f) * strength), Color.Transparent), endY = minOf(size.height, 72.dp.toPx()))
        val shade = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.05f * strength)), startY = size.height * 0.6f)
        onDrawWithContent {
            drawContent()
            val l = light.value
            // Recta de luz que cruza la pieza entera sea cual sea su proporción
            val reach = Offset(l.x * size.width / 2, l.y * size.height / 2)
            val rim = Brush.linearGradient(0f to Color.White.copy(alpha = peak), 0.32f to Color.White.copy(alpha = side), 0.72f to Color.White.copy(alpha = side * 0.6f), 1f to Color.White.copy(alpha = peak * 0.45f), start = c + reach, end = c - reach)
            clipPath(path) {
                drawPath(path, sheen); drawPath(path, shade)
                drawPath(path, rim, alpha = 0.16f, style = Stroke(9.dp.toPx())) // resplandor interior
                drawPath(path, rim, style = Stroke(2.2.dp.toPx())) // la mitad de fuera la recorta la propia forma
            }
        }
    }
}

/** Al pulsar, la pieza se aplasta y recupera su forma con un pequeño rebote. */
fun Modifier.liquidPress(source: InteractionSource): Modifier = composed {
    if (LocalReduceMotion.current) return@composed Modifier
    val pressed by source.collectIsPressedAsState()
    val squash = animateFloatAsState(if (pressed) 1f else 0f, if (pressed) spring(stiffness = Spring.StiffnessMedium) else spring(0.38f, Spring.StiffnessMediumLow), label = "presión")
    Modifier.graphicsLayer { scaleX = 1f - 0.05f * squash.value; scaleY = 1f - 0.11f * squash.value }
}

/**
 * Lente (AGSL, Android 13+): cerca del borde la imagen de detrás se curva como en el canto de una gota,
 * los colores se separan un poco y el filo recoge la luz. En el centro se ve sin deformar.
 */
internal const val LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float edge;
uniform float power;
uniform float2 light;
float inside(float2 p) {
    float2 h = size * 0.5;
    float2 q = abs(p - h) - h + radius;
    return radius - length(max(q, float2(0.0))) - min(max(q.x, q.y), 0.0);
}
half4 main(float2 p) {
    float d = inside(p);
    if (d <= 0.0) return half4(0.0);
    float t = clamp(1.0 - d / edge, 0.0, 1.0);
    if (t <= 0.0) return content.eval(p);
    float2 g = float2(inside(p + float2(1.0, 0.0)) - inside(p - float2(1.0, 0.0)), inside(p + float2(0.0, 1.0)) - inside(p - float2(0.0, 1.0)));
    float2 n = g / max(length(g), 0.0001);
    float2 bend = n * (1.0 - sqrt(1.0 - t * t)) * power;
    half4 mid = content.eval(p + bend);
    half r = content.eval(p + bend * 1.12).r;
    half b = content.eval(p + bend * 0.88).b;
    float facing = dot(-n, normalize(light));
    float glint = pow(max(facing, 0.0), 2.0) + 0.45 * pow(max(-facing, 0.0), 3.0);
    half shine = half(glint * smoothstep(0.35, 1.0, t) * 0.38);
    return half4(min(half3(r, mid.g, b) + shine * mid.a, half3(mid.a)), mid.a);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.lens(width: Float, height: Float, radius: Float, edge: Float, power: Float, light: Offset) = apply {
    setFloatUniform("size", width, height); setFloatUniform("radius", radius); setFloatUniform("edge", edge); setFloatUniform("power", power); setFloatUniform("light", light.x, light.y)
}

/** Aplica la lente a lo que dibuja este elemento. En móviles anteriores (o si la GPU no la admite) no cambia nada. */
fun Modifier.liquidLens(corner: Dp, edge: Dp = 20.dp, power: Dp = 26.dp): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@composed Modifier
    val shader = remember { runCatching { RuntimeShader(LENS_SHADER) }.getOrNull() } ?: return@composed Modifier
    val light = LocalGlassLight.current
    Modifier.graphicsLayer {
        if (size.minDimension <= 0f) return@graphicsLayer
        shader.lens(size.width, size.height, minOf(corner.toPx(), size.minDimension / 2), edge.toPx(), power.toPx(), light.value)
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

// ----------------------------------------------------------------------------- Fondo

/** El mismo color un poco más allá en la rueda, para que el fondo tenga la irisación de una pompa. */
internal fun shiftHue(c: Color, degrees: Float): Color {
    val hsv = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * Fondo fluido de la app: manchas de color de la paleta que se desplazan despacio bajo los
 * paneles de cristal (quietas si se reducen las animaciones).
 */
@Composable
fun LiquidGlassBackground(base: Color, colors: List<Color>, reduceMotion: Boolean, dark: Boolean, modifier: Modifier = Modifier, paused: Boolean = false) {
    // Las manchas avanzan unos píxeles por segundo: con quince pasos por segundo se ve igual de suave y
    // ni la pantalla ni el desenfoque del menú se repintan en cada fotograma
    val phase = remember { mutableFloatStateOf(0.2f) }
    LaunchedEffect(reduceMotion, paused) {
        if (reduceMotion) { phase.floatValue = 0.2f; return@LaunchedEffect }
        while (!paused) { // tapado del todo por el garaje o el holograma
            // Una vuelta completa: al ser cíclico, no hay salto al empezar de nuevo
            withInfiniteAnimationFrameMillis { ms -> phase.floatValue = (ms % 60_000L) / 60_000f }
            delay(60)
        }
    }
    val tones = remember(colors) {
        val a = colors.getOrElse(0) { Color.Cyan }; val b = colors.getOrElse(1) { Color.Magenta }; val c = colors.getOrElse(2) { Color.Blue }
        listOf(a, shiftHue(a, 28f), b, c, shiftHue(b, -32f))
    }
    Canvas(modifier.fillMaxSize().background(base)) {
        val w = size.width; val h = size.height; val r = max(w, h)
        val a = (phase.floatValue * 2 * Math.PI).toFloat()
        fun blob(x: Float, y: Float, radius: Float, color: Color, power: Float) {
            val c = Offset(w * x, h * y)
            // Caída suave (campana): sin el borde visible de un degradado lineal
            drawCircle(
                Brush.radialGradient(0f to color.copy(alpha = power), 0.35f to color.copy(alpha = power * 0.66f), 0.65f to color.copy(alpha = power * 0.22f), 1f to Color.Transparent, center = c, radius = r * radius),
                radius = r * radius, center = c
            )
        }
        val s = if (dark) 0.34f else 0.26f
        blob(0.12f + 0.12f * cos(a), 0.08f + 0.07f * sin(a), 0.52f, tones[0], s)
        blob(0.98f - 0.14f * sin(a), 0.22f + 0.08f * cos(a), 0.40f, tones[1], s * 0.8f)
        blob(0.90f + 0.10f * cos(a + 2f), 0.62f + 0.09f * sin(a + 1f), 0.50f, tones[2], s)
        blob(0.05f + 0.14f * sin(a + 3f), 0.66f + 0.08f * cos(a + 2f), 0.44f, tones[4], s * 0.7f)
        blob(0.42f + 0.18f * sin(a + 1f), 1.02f - 0.05f * cos(a), 0.52f, tones[3], s * 0.8f)
        // Oscurece un poco abajo para que el menú de cristal tenga contra qué destacar
        if (dark) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)), startY = h * 0.55f))
    }
}
