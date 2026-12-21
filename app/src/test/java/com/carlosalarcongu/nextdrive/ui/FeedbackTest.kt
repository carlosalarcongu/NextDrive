package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.os.Vibrator
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.testutil.appContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.ConscryptMode

/** Vibración según los ajustes; nunca debe cerrar la app. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FeedbackTest {
    @Suppress("DEPRECATION")
    private val vibrator get() = appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

    @Test fun `con vibracion activada vibra`() {
        FeedbackEngine.perform(appContext, UserPrefs(useVibration = true, soundEnabled = false), FeedbackType.SUCCESS)
        assertTrue(shadowOf(vibrator).isVibrating)
    }

    @Test fun `con vibracion desactivada no vibra`() {
        FeedbackEngine.perform(appContext, UserPrefs(useVibration = false, soundEnabled = false), FeedbackType.ERROR)
        assertFalse(shadowOf(vibrator).isVibrating)
    }

    @Test fun `todos los tipos e intensidades funcionan sin fallar`() {
        listOf("SUAVE", "NORMAL", "FUERTE").forEach { intensity ->
            FeedbackType.entries.forEach { type ->
                FeedbackEngine.perform(appContext, UserPrefs(vibrationIntensity = intensity, soundEnabled = false), type)
            }
        }
    }

    @Test fun `con sonido activado no falla aunque no haya salida de audio`() {
        FeedbackEngine.perform(appContext, UserPrefs(useVibration = false, soundEnabled = true, soundVolume = 50), FeedbackType.PING)
        Thread.sleep(200)
    }
}
