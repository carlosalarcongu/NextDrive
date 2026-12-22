package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.testutil.expense
import com.carlosalarcongu.nextdrive.testutil.vehicle
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

/** Qué propone la vista inteligente y cómo lee la Racing los mismos datos. */
class ViewModeEnginesTest {
    private val day = 86_400_000L
    /** Miércoles 13 de mayo de 2026, 11:00: ni fin de semana ni principio de mes. */
    private val now = Calendar.getInstance().apply { clear(); set(2026, Calendar.MAY, 13, 11, 0) }.timeInMillis
    private fun fuel(id: Long, ago: Int, km: Int, l: Double, v: Long = 1) = Expense(id = id, vehicleId = v, title = "R", dateMillis = now - ago * day, totalCost = l * 1.5, category = "Repostaje", iconName = "Gasolinera", registeredKm = km, liters = l)
    private fun smart(v: com.carlosalarcongu.nextdrive.data.Vehicle, vararg e: Expense, at: Long = now) = SmartEngine.state(listOf(v), e.toList(), emptyList(), at)

    // ------------------------------------------------------------------ Inteligente

    @Test fun `sin coches solo ofrece añadir uno`() {
        val s = SmartEngine.state(emptyList(), emptyList(), emptyList(), now)
        assertNull(s.vehicle); assertEquals(listOf(SmartKind.ADD_VEHICLE), s.now.map { it.kind }); assertTrue(s.shortcuts.isEmpty())
    }

    @Test fun `con todo al dia no inventa urgencias pero deja accesos rapidos`() {
        val s = smart(vehicle(1), fuel(1, 9, 900, 30.0), fuel(2, 1, 1000, 30.0))
        assertTrue(s.now.toString(), s.now.isEmpty()); assertEquals(6, s.shortcuts.size); assertEquals(SmartKind.REFUEL, s.shortcuts.first().kind)
        assertEquals(s.shortcuts.size, s.shortcuts.map { it.kind }.toSet().size)
    }

    @Test fun `aparcado, lo primero es volver al coche y luego soltarlo`() {
        val s = smart(vehicle(1).copy(parkingLat = 1.0, parkingLon = 1.0, parkingTimeMillis = now + 30 * 60_000L))
        assertEquals(SmartKind.GO_TO_CAR, s.now.first().kind); assertTrue(s.shortcuts.any { it.kind == SmartKind.RELEASE }); assertTrue(s.shortcuts.none { it.kind == SmartKind.PARK })
    }

    @Test fun `un aviso que vence manda sobre lo demas y dice cuando`() {
        val seguro = expense(9, 1, dateMillis = now - 300 * day).copy(title = "Seguro anual", iconName = "Seguro", hasReminder = true, reminderDateMillis = now + 3 * day)
        val first = smart(vehicle(1), seguro).now.first()
        assertEquals(SmartKind.DUE, first.kind); assertEquals("Seguro anual", first.title); assertEquals("Faltan 3 días", first.reason)
        assertTrue(smart(vehicle(1), seguro.copy(reminderDateMillis = now + 40 * day)).now.none { it.kind == SmartKind.DUE })
    }

    @Test fun `cuando toca repostar propone repostar y buscar precio`() {
        val s = smart(vehicle(1).copy(currentKm = 2500), fuel(1, 20, 1000, 30.0), fuel(2, 10, 1700, 30.0))
        assertEquals(listOf(SmartKind.REFUEL, SmartKind.PRICES), s.now.map { it.kind }); assertTrue(s.shortcuts.none { it.kind == SmartKind.REFUEL })
    }

    @Test fun `aprende lo que se repite cada semana y calla si ya esta apuntado`() {
        fun park(id: Long, ago: Int) = expense(id, 1, 3.0, "Otros", now - ago * day).copy(title = "Zona azul", iconName = "Parking")
        val weekly = listOf(park(1, 7), park(2, 14), park(3, 21))
        assertEquals(1L, SmartEngine.habit(weekly, now)?.expense?.id)
        assertNull("otro día de la semana", SmartEngine.habit(weekly, now + day))
        assertNull("ya apuntado hoy", SmartEngine.habit(weekly + park(4, 0), now))
        assertNull("solo dos semanas", SmartEngine.habit(weekly.take(2), now))
        assertNull("costumbre abandonada", SmartEngine.habit(weekly, now + 21 * day))
    }

    @Test fun `pide los kilometros si faltan o estan viejos`() {
        assertEquals("Pon los kilómetros", smart(vehicle(1).copy(currentKm = null)).now.single().title)
        assertEquals("La última lectura es de hace 45 días", smart(vehicle(1), expense(1, 1, dateMillis = now - 45 * day).copy(title = "x", iconName = "Multa", registeredKm = 900)).now.first { it.kind == SmartKind.UPDATE_KM }.reason)
    }

    @Test fun `habla del coche aparcado, luego del principal y si no del ultimo usado`() {
        val a = vehicle(1); val b = vehicle(2); val c = vehicle(3); val used = listOf(expense(1, 3, dateMillis = now - day), expense(2, 1, dateMillis = now - 5 * day))
        assertEquals(3L, SmartEngine.focus(listOf(a, b, c), used, emptyList(), now)!!.id)
        assertEquals(2L, SmartEngine.focus(listOf(a, b.copy(isFavorite = true), c), used, emptyList(), now)!!.id)
        assertEquals(1L, SmartEngine.focus(listOf(a.copy(parkingLat = 1.0), b.copy(isFavorite = true), c), used, emptyList(), now)!!.id)
        assertEquals(1L, SmartEngine.state(listOf(a, b), used, emptyList(), now, chosen = 1).vehicle!!.id)
    }

    // ------------------------------------------------------------------ Racing

    @Test fun `la aguja sube con los kilometros desde el ultimo repostaje`() {
        val e = listOf(fuel(1, 20, 1000, 30.0), fuel(2, 10, 1600, 30.0))
        fun pit(km: Int, at: Long = now - 5 * day) = vehicle(1).copy(currentKm = km).let { v -> RacingEngine.pit(v, UpcomingEngine.all(listOf(v), e, emptyList(), at), at) }!!
        assertEquals(0.5f, pit(1900).fraction, 0.01f); assertEquals(300, pit(1900).kmLeft)
        assertEquals(1f, pit(2400).fraction, 0f); assertEquals(0, pit(2400).kmLeft)
        // Sin lecturas nuevas manda el calendario: cinco días de diez
        assertEquals(0.5f, pit(1600).fraction, 0.01f); assertNull(pit(1600).kmLeft); assertEquals(5, pit(1600).daysLeft)
        assertEquals("pasada la fecha, a tope", 1f, pit(1600, now + 5 * day).fraction, 0f)
        assertNull(RacingEngine.pit(vehicle(1), emptyList(), now))
    }

    @Test fun `vueltas con record, mejora y perdida`() {
        val laps = RacingEngine.laps(listOf(fuel(1, 50, 1000, 30.0), fuel(2, 40, 1500, 35.0), fuel(3, 30, 2000, 25.0), fuel(4, 20, 2500, 40.0), fuel(5, 10, 3000, 30.0)), false)
        assertEquals(listOf(Pace.WORSE, Pace.BEST, Pace.WORSE, Pace.BETTER), laps.map { it.pace }); assertEquals(listOf(2.0, 0.0, 3.0, 1.0), laps.map { Math.round(it.gap * 10) / 10.0 })
        assertTrue(RacingEngine.laps(emptyList(), false).isEmpty())
    }

    @Test fun `gana el coche con menor coste por kilometro y el que no tiene datos sale ultimo`() {
        val s = RacingEngine.standings(listOf(vehicle(1), vehicle(2), vehicle(3)), listOf(fuel(1, 20, 1000, 40.0), fuel(2, 10, 1500, 40.0), fuel(3, 20, 1000, 20.0, 2), fuel(4, 10, 1500, 20.0, 2)), now)
        assertEquals(listOf(2L, 1L, 3L), s.map { it.vehicle.id }); assertEquals(0.0, s[0].gap!!, 1e-9); assertEquals(0.12, s[1].gap!!, 1e-9); assertNull(s[2].gap)
    }

    @Test fun `la radio avisa primero de lo urgente`() {
        val v = vehicle(1); val f: (Double) -> String = { "%.1f".format(java.util.Locale.US, it) }
        val itv = UpcomingEvent(expense(1, 1), "ITV", InterventionKind.ITV, now - day, null, false)
        assertEquals(RadioCall("Box, box: ITV, sin más vueltas", true), RacingEngine.radio(v, PitWindow(1f, 0, 0), emptyList(), listOf(itv), now, f))
        assertEquals("Box, box: toca repostar", RacingEngine.radio(v, PitWindow(0.95f, 10, 1), emptyList(), emptyList(), now, f).text)
        assertEquals("Prepara la parada: ITV en 5 días", RacingEngine.radio(v, null, emptyList(), listOf(itv.copy(dateMillis = now + 5 * day)), now, f).text)
        assertEquals("Pierdes 0.7 respecto a tu mejor vuelta. Suave con el gas", RacingEngine.radio(v, null, listOf(Lap(1, 5.0, Pace.BEST, 0.0), Lap(2, 5.7, Pace.WORSE, 0.7)), emptyList(), now, f).text)
        assertFalse(RacingEngine.radio(v, null, emptyList(), emptyList(), now, f).urgent)
    }
}
