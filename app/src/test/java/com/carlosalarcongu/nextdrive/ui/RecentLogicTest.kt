package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.testutil.expense
import com.carlosalarcongu.nextdrive.testutil.vehicle
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class RecentLogicTest {
    private fun at(d: Int, h: Int = 12) = Calendar.getInstance().apply { clear(); set(2026, Calendar.MAY, d, h, 0) }.timeInMillis
    private val now = at(20, 18)
    private val cars = listOf(vehicle(1), vehicle(2, brand = "Toyota", model = "Prius+"))

    @Test fun `ordena lo ya ocurrido y deja fuera lo futuro, lo borrado y los coches en la papelera`() {
        val list = listOf(expense(1, 1, dateMillis = at(10)), expense(2, 2, dateMillis = at(20)), expense(3, 1, dateMillis = at(25)), expense(4, 1, dateMillis = at(19), deleted = true), expense(5, 9, dateMillis = at(19)), expense(6, 1, dateMillis = at(20)))
        assertEquals(listOf(6L, 2L, 1L), RecentLogic.latest(list, cars, now).map { it.id })
        assertEquals(listOf(2L), RecentLogic.latest(list, cars, now, vehicleId = 2).map { it.id })
    }

    @Test fun `busca sin tildes en titulo, taller, nota y coche`() {
        val list = listOf(expense(1, 1, dateMillis = at(10)).copy(title = "Revisión anual", workshop = "Talleres Muñoz"), expense(2, 2, dateMillis = at(11)).copy(title = "Aceite", iconName = "Reparación"))
        fun find(q: String) = RecentLogic.latest(list, cars, now, query = q).map { it.id }
        assertEquals(listOf(1L), find("revision")); assertEquals(listOf(1L), find("munoz seat")); assertEquals(listOf(2L), find("PRIUS")); assertEquals(emptyList<Long>(), find("prius revision"))
    }

    @Test fun `agrupa por dias con su total`() {
        val days = RecentLogic.byDay(RecentLogic.latest(listOf(expense(1, 1, 10.0, dateMillis = at(20, 9)), expense(2, 1, 5.0, dateMillis = at(20, 17)), expense(3, 1, 7.0, dateMillis = at(19))), cars, now))
        assertEquals(listOf(15.0, 7.0), days.map { it.total })
        assertEquals("Hoy", RecentLogic.dayLabel(days[0].millis, now)); assertEquals("Ayer", RecentLogic.dayLabel(at(19, 23), now)); assertNull(RecentLogic.dayLabel(at(18), now))
    }

    @Test fun `repetir no arrastra kilometros, tickets ni recordatorio`() {
        val r = RecentLogic.repeat(expense(7, 1, 12.0).copy(registeredKm = 5000, attachedDocumentsUris = "x", hasReminder = true, reminderType = "FECHA", reminderDateMillis = 5, workshop = "T"), now)
        assertEquals(0L, r.id); assertEquals(now, r.dateMillis); assertEquals(12.0, r.totalCost, 0.0); assertEquals("T", r.workshop)
        assertNull(r.registeredKm); assertNull(r.attachedDocumentsUris); assertFalse(r.hasReminder); assertNull(r.reminderDateMillis)
    }
}
