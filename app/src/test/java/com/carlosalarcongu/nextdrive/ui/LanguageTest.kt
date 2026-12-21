package com.carlosalarcongu.nextdrive.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.R
import com.carlosalarcongu.nextdrive.testutil.appContext
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** La interfaz está en español: con el móvil en otro idioma no debe mezclar idiomas. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class LanguageTest {
    @Test @Config(qualifiers = "en")
    fun `con el movil en ingles los textos siguen en espanol`() {
        assertEquals("Gasolina", appContext.getString(R.string.fuel_petrol))
        assertEquals("Volver", appContext.getString(R.string.action_back))
        assertEquals("¡Aparcamiento a punto de caducar!", appContext.getString(R.string.parking_notif_title))
    }

    @Test @Config(qualifiers = "fr")
    fun `con cualquier otro idioma tambien`() {
        assertEquals("Mantenimiento", appContext.getString(R.string.cat_maintenance))
    }
}
