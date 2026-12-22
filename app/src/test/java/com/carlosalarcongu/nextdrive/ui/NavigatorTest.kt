package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.AppScreen
import org.junit.Assert.*
import org.junit.Test

class NavigatorTest {
    private fun Navigator.screens() = entries.map { it.screen }

    @Test fun `las pestañas se sustituyen y atras vuelve al garaje`() {
        val n = Navigator()
        n.go(AppScreen.StatisticsGlobal); n.go(AppScreen.Upcoming); n.go(AppScreen.FuelPrices)
        assertEquals(listOf(AppScreen.Garage, AppScreen.FuelPrices), n.screens())
        assertTrue(n.back()); assertEquals(AppScreen.Garage, n.current.screen); assertFalse(n.back())
        assertEquals(1, n.entries.size)
    }

    @Test fun `un doble toque no abre la pantalla dos veces`() {
        val n = Navigator(); n.go(AppScreen.Dashboard(1)); n.go(AppScreen.Dashboard(1))
        assertEquals(2, n.entries.size)
        n.go(AppScreen.Dashboard(2)); assertEquals(3, n.entries.size)
    }

    @Test fun `la pestaña activa se conserva bajo otras pantallas y los ids no se repiten`() {
        val n = Navigator(); n.go(AppScreen.Upcoming); n.go(AppScreen.Settings); assertEquals(AppScreen.Upcoming, n.tab)
        val first = n.current.id; n.back(); n.go(AppScreen.Settings); assertNotEquals(first, n.current.id)
        n.replace(AppScreen.UserGuide); assertEquals(listOf(AppScreen.Garage, AppScreen.Upcoming, AppScreen.UserGuide), n.screens())
        n.open(AppScreen.AddRepostaje(3)); assertEquals(listOf(AppScreen.Garage, AppScreen.AddRepostaje(3)), n.screens())
    }

    @Test fun `todas las pantallas se guardan y se recuperan`() {
        val all = Navigator.TABS + listOf(
            AppScreen.Settings, AppScreen.UserGuide, AppScreen.Forecast, AppScreen.Photos(7), AppScreen.Legal(true), AppScreen.Legal(false), AppScreen.Recent(), AppScreen.Recent(4), AppScreen.Calculator(), AppScreen.Calculator(5), AppScreen.Cases(), AppScreen.Cases(6),
            AppScreen.AddEditVehicle(), AppScreen.AddEditVehicle(2), AppScreen.Dashboard(3), AppScreen.AddRepostaje(1), AppScreen.AddRepostaje(1, 9), AppScreen.AddIntervention(1), AppScreen.AddIntervention(1, "ITV", 8, "Aceite | filtros"),
            AppScreen.DocumentPanel(1), AppScreen.ServiceIntervals(1), AppScreen.Hologram(1)
        )
        all.forEach { assertEquals(it, Navigator.decode(Navigator.encode(it))) }
        assertNull(Navigator.decode("desconocida|1"))
    }
}
