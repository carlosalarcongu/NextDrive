package com.carlosalarcongu.nextdrive.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.testutil.appContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode

/** Guardado y lectura de ajustes, compatibilidad con instalaciones antiguas y restablecer. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PrefsStoreTest {
    @Before fun clear() { PrefsStore.prefs(appContext).edit().clear().commit() }

    @Test fun `sin datos se cargan los valores por defecto`() {
        assertEquals(UserPrefs(), PrefsStore.load(appContext))
    }

    @Test fun `guarda y lee textos, booleanos y enteros`() {
        PrefsStore.put(appContext, PrefKeys.PALETTE, "OCEANO")
        PrefsStore.put(appContext, PrefKeys.HIGH_CONTRAST, true)
        PrefsStore.put(appContext, PrefKeys.SOUND_VOLUME, 35)
        PrefsStore.put(appContext, PrefKeys.RADAR_RADIUS, 40)
        val p = PrefsStore.load(appContext)
        assertEquals("OCEANO", p.palette)
        assertTrue(p.highContrast)
        assertEquals(35, p.soundVolume)
        assertEquals(40, p.radarRadiusKm)
    }

    @Test fun `lee las claves que guardaba la version anterior`() {
        // Así guardaba los ajustes MainActivity antes de la 2.0
        PrefsStore.prefs(appContext).edit()
            .putString("theme", "DARK").putString("palette", "FRUTAL").putString("fontSize", "GRANDE")
            .putString("unitDist", "Millas").putBoolean("useVibration", false)
            .putString("dashboardOrder", "DOCS,IMAGE").putBoolean("showFuelControls", false)
            .commit()
        val p = PrefsStore.load(appContext)
        assertEquals("DARK", p.themeMode); assertEquals("FRUTAL", p.palette); assertEquals("GRANDE", p.fontSize)
        assertEquals("Millas", p.unitDist); assertFalse(p.useVibration)
        assertEquals("DOCS,IMAGE", p.dashboardOrder); assertFalse(p.showFuelControls)
    }

    @Test fun `restablecer apariencia no toca unidades ni panel`() {
        PrefsStore.put(appContext, PrefKeys.PALETTE, "ATARDECER")
        PrefsStore.put(appContext, PrefKeys.BOLD_TEXT, true)
        PrefsStore.put(appContext, PrefKeys.SOUND_ENABLED, true)
        PrefsStore.put(appContext, PrefKeys.UNIT_DIST, "Millas")
        PrefsStore.put(appContext, PrefKeys.DASHBOARD_ORDER, "EXPENSES,IMAGE")
        PrefsStore.resetAppearance(appContext)
        val p = PrefsStore.load(appContext)
        assertEquals("VAMPIRIC", p.palette); assertFalse(p.boldText); assertFalse(p.soundEnabled)
        assertEquals("Millas", p.unitDist); assertEquals("EXPENSES,IMAGE", p.dashboardOrder)
    }

    @Test fun `el aviso del radar viene desactivado por defecto`() {
        assertFalse(UserPrefs().radarSound)
    }

    @Test(expected = IllegalStateException::class)
    fun `un tipo no admitido falla en vez de guardarse mal`() {
        PrefsStore.put(appContext, "x", listOf(1))
    }
}
