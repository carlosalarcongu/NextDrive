package com.carlosalarcongu.nextdrive.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * Arranca la app real (base de datos, ajustes, tema) y recorre la navegación principal.
 * Un único test: la base de datos de la app es un singleton y no debe compartirse entre tests.
 */
// Móvil en español: con el idioma "Según el sistema" la app sale en el del teléfono
@Config(qualifiers = "es")
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class MainActivitySmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `la app arranca y se navega por todas las secciones sin fallos`() {
        compose.onNodeWithText("GARAJE").assertIsDisplayed()
        compose.onNodeWithText("MI GARAJE").assertDoesNotExist()
        // Hasta que responde la base de datos se ve «cargando», no un garaje vacío
        compose.waitUntil(8000) { compose.onAllNodesWithText("Tu garaje está vacío").fetchSemanticsNodes().isNotEmpty() }

        compose.onNodeWithContentDescription("Ajustes").performClick()
        compose.onNodeWithText("AJUSTES").assertIsDisplayed()
        // Cambiar un ajuste se aplica al momento en toda la app
        compose.onNodeWithText("Texto en negrita").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("GARAJE").assertIsDisplayed()
        compose.onNodeWithText("MI GARAJE").assertDoesNotExist()

        // El garaje sencillo se activa en ajustes y conserva el menú de siempre
        fun simple() { compose.onNodeWithContentDescription("Ajustes").performClick(); compose.onNodeWithText("Garaje sencillo").performScrollTo().performClick(); compose.onNodeWithContentDescription("Volver").performClick(); compose.waitForIdle() }
        simple(); compose.onNodeWithTag("garaje-sencillo").assertExists(); compose.onNodeWithText("Próximos").assertIsDisplayed()
        simple(); compose.onNodeWithTag("garaje-sencillo").assertDoesNotExist()

        compose.onNodeWithText("Gráficas").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Próximos").performClick()
        compose.waitForIdle()
        // «Atrás» desde una pestaña vuelve al garaje aunque se haya pasado por varias
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("GARAJE").assertIsDisplayed()

        // La calculadora se abre desde las gráficas; en el garaje ya no hay botones para ella ni para el historial
        compose.onNodeWithContentDescription("Calculadora").assertDoesNotExist()
        compose.onNodeWithContentDescription("Últimos registros").assertDoesNotExist()
        compose.onNodeWithText("Gráficas").performClick()
        compose.onNodeWithText("Calculadora de viaje y consumo").performScrollTo().performClick()
        compose.onNodeWithText("CALCULADORA").assertIsDisplayed()
        compose.onNodeWithTag("resultado").assertExists()
        compose.onNodeWithContentDescription("Volver").performClick()
        compose.onNodeWithText("Garaje").performClick()
        compose.onNodeWithText("Añadir vehículo").performClick()
        compose.onNodeWithText("AÑADIR VEHÍCULO").assertIsDisplayed()
    }
}
