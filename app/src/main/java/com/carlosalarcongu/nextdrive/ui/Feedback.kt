package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Tipos de respuesta táctil/sonora que usa la aplicación. */
enum class FeedbackType { CLICK, SELECT, SUCCESS, WARNING, ERROR, LONG_PRESS, PING }

/**
 * Motor de respuesta: combina vibraciones con patrones distintos para cada acción
 * y pequeños sonidos sintetizados (no necesita ficheros de audio).
 */
object FeedbackEngine {

    private val audioExecutor = Executors.newSingleThreadExecutor()
    private val soundCache = HashMap<FeedbackType, ShortArray>()
    private const val SAMPLE_RATE = 22050

    fun perform(context: Context, prefs: UserPrefs, type: FeedbackType) {
        if (prefs.useVibration) vibrate(context, prefs.vibrationIntensity, type)
        if (prefs.soundEnabled && prefs.soundVolume > 0) playSound(type, prefs.soundVolume)
    }

    /** Reproduce una muestra sin tener en cuenta las preferencias (para la vista previa de ajustes). */
    fun preview(context: Context, prefs: UserPrefs, type: FeedbackType) {
        vibrate(context, prefs.vibrationIntensity, type)
        if (prefs.soundEnabled) playSound(type, prefs.soundVolume)
    }

    // ---------------------------------------------------------------- Vibración

    private fun vibrator(context: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (e: Exception) { null }

    private fun vibrate(context: Context, intensity: String, type: FeedbackType) {
        val vibrator = vibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        val scale = when (intensity) { "SUAVE" -> 0.45f; "FUERTE" -> 1.0f; else -> 0.75f }
        val amp = { base: Int -> (base * scale).toInt().coerceIn(1, 255) }

        // (tiempos en ms, amplitudes 0..255); el primer valor de tiempo es la espera inicial
        val (timings, amplitudes) = when (type) {
            FeedbackType.CLICK -> longArrayOf(0, 18) to intArrayOf(0, amp(170))
            FeedbackType.SELECT -> longArrayOf(0, 10) to intArrayOf(0, amp(120))
            FeedbackType.LONG_PRESS -> longArrayOf(0, 45) to intArrayOf(0, amp(210))
            FeedbackType.SUCCESS -> longArrayOf(0, 22, 70, 34) to intArrayOf(0, amp(150), 0, amp(230))
            FeedbackType.WARNING -> longArrayOf(0, 90, 80, 90) to intArrayOf(0, amp(200), 0, amp(200))
            FeedbackType.ERROR -> longArrayOf(0, 60, 50, 60, 50, 110) to intArrayOf(0, amp(255), 0, amp(255), 0, amp(255))
            FeedbackType.PING -> longArrayOf(0, 14, 40, 14) to intArrayOf(0, amp(140), 0, amp(90))
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        } catch (e: Exception) { /* Algunos dispositivos no permiten vibrar: se ignora */ }
    }

    // ---------------------------------------------------------------- Sonido

    private data class Note(val freq: Double, val ms: Int, val decay: Double = 6.0)

    private fun notesFor(type: FeedbackType): List<Note> = when (type) {
        FeedbackType.CLICK -> listOf(Note(1760.0, 18, 14.0))
        FeedbackType.SELECT -> listOf(Note(2093.0, 14, 16.0))
        FeedbackType.LONG_PRESS -> listOf(Note(880.0, 40, 10.0))
        FeedbackType.SUCCESS -> listOf(Note(1046.5, 70), Note(1318.5, 70), Note(1568.0, 120))
        FeedbackType.WARNING -> listOf(Note(880.0, 110), Note(0.0, 50), Note(880.0, 110))
        FeedbackType.ERROR -> listOf(Note(523.3, 110), Note(392.0, 180))
        FeedbackType.PING -> listOf(Note(1244.5, 320, 9.0))
    }

    private fun synth(type: FeedbackType): ShortArray = soundCache.getOrPut(type) {
        val notes = notesFor(type)
        val total = notes.sumOf { it.ms } * SAMPLE_RATE / 1000
        val buffer = ShortArray(total)
        var offset = 0
        for (note in notes) {
            val n = note.ms * SAMPLE_RATE / 1000
            for (i in 0 until n) {
                if (note.freq <= 0.0) { buffer[offset + i] = 0; continue }
                val t = i.toDouble() / SAMPLE_RATE
                val attack = (i / (SAMPLE_RATE * 0.004)).coerceAtMost(1.0) // 4 ms de entrada suave
                val env = attack * exp(-note.decay * t * 1000.0 / note.ms)
                // Seno con un poco de segundo armónico para que suene más "cálido"
                val s = sin(2 * PI * note.freq * t) * 0.8 + sin(4 * PI * note.freq * t) * 0.2
                buffer[offset + i] = (s * env * Short.MAX_VALUE * 0.6).toInt().toShort()
            }
            offset += n
        }
        buffer
    }

    private fun playSound(type: FeedbackType, volume: Int) {
        audioExecutor.execute {
            try {
                val pcm = synth(type)
                val gain = volume.coerceIn(0, 100) / 100f
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.setVolume(gain)
                track.play()
                Thread.sleep(pcm.size * 1000L / SAMPLE_RATE + 60)
                track.release()
            } catch (e: Exception) { /* Sin salida de audio disponible */ }
        }
    }
}

/** Compatibilidad con el código existente: vibración corta de confirmación. */
fun triggerVibration(context: Context, prefs: UserPrefs) = FeedbackEngine.perform(context, prefs, FeedbackType.CLICK)

fun performFeedback(context: Context, prefs: UserPrefs, type: FeedbackType) = FeedbackEngine.perform(context, prefs, type)

/** Devuelve una función lista para usar en Compose: `feedback(FeedbackType.SUCCESS)`. */
@Composable
fun rememberFeedback(): (FeedbackType) -> Unit {
    val context = LocalContext.current
    val prefs = LocalUserPrefs.current
    return remember(prefs) { { type: FeedbackType -> FeedbackEngine.perform(context, prefs, type) } }
}
