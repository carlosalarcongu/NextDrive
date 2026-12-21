package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.ServiceInterval
import com.carlosalarcongu.nextdrive.data.Vehicle
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class UpcomingEngineTest {
    private val now = Calendar.getInstance().apply { set(2026, Calendar.JUNE, 15, 12, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val car = Vehicle(id = 1, brand = "Toyota", model = "Prius+", year = 2010, currentKm = 100_000)
    private fun ago(days: Int) = now - days * 86_400_000L
    private var id = 0L
    private fun refuel(days: Int, km: Int? = null) = Expense(id = ++id, vehicleId = 1, title = "Repostaje", dateMillis = ago(days), totalCost = 50.0, category = "Repostaje", iconName = "Gasolinera", registeredKm = km)
    private fun rec(kind: InterventionKind, title: String, days: Int, km: Int? = null, details: InterventionDetails? = null) =
        Expense(id = ++id, vehicleId = 1, title = title, dateMillis = ago(days), totalCost = 80.0, category = kind.category, iconName = kind.key, registeredKm = km, details = details?.toJson())
    private fun est(vararg e: Expense, intervals: List<ServiceInterval> = emptyList()) = UpcomingEngine.estimates(listOf(car), e.toList(), intervals, now)
    private fun inDays(e: UpcomingEvent) = UpcomingEngine.daysBetween(now, e.dateMillis!!)

    @Test fun `el repostaje se estima con la separacion habitual y los km`() {
        val e = est(refuel(35, 98_000), refuel(25, 98_600), refuel(15, 99_200), refuel(5, 99_800)).single()
        assertTrue(e.estimated); assertEquals(InterventionKind.REPOSTAJE, e.kind)
        assertEquals(5, inDays(e)); assertEquals(100_400, e.km); assertEquals("Sueles repostar cada 10 días", e.basis)
    }

    @Test fun `un solo repostaje o uno abandonado no generan estimacion`() {
        assertTrue(est(refuel(5)).isEmpty())
        assertTrue(est(refuel(400), refuel(390), refuel(380)).isEmpty())
    }

    @Test fun `un repostaje ya retrasado se espera hoy, nunca en el pasado`() =
        assertEquals(0, inDays(est(refuel(30), refuel(20)).single()))

    @Test fun `el mantenimiento toca por tiempo o por km, lo que llegue antes`() {
        val oil = InterventionDetails(items = listOf("Aceite con filtro"))
        // Sin ritmo de km conocido: 12 meses
        val byTime = est(rec(InterventionKind.REVISION, "Aceite con filtro", 30, details = oil)).single()
        assertEquals("Se recomienda cada 12 meses", byTime.basis); assertTrue(inDays(byTime) in 334..336)
        // 100 km/día → 15.000 km en 150 días
        val byKm = est(rec(InterventionKind.REVISION, "Aceite con filtro", 100, 90_000, oil)).single()
        assertEquals("Por tu ritmo de 100 km al día", byKm.basis); assertEquals(50, inDays(byKm)); assertEquals(105_000, byKm.km)
    }

    @Test fun `respeta los intervalos personalizados del vehiculo`() {
        val e = est(rec(InterventionKind.REVISION, "Bujías", 0, details = InterventionDetails(items = listOf("Bujías"))), intervals = listOf(ServiceInterval(1, 1, "Bujías", 0, 6))).single()
        assertEquals("Se recomienda cada 6 meses", e.basis); assertNull(e.km)
    }

    @Test fun `solo cuenta la ultima vez y una revision con varios elementos es un aviso`() {
        val oil = InterventionDetails(items = listOf("Aceite con filtro"))
        val big = InterventionDetails(items = listOf("Aceite con filtro", "Bujías"))
        val last = rec(InterventionKind.REVISION, "Revisión grande", 10, details = big)
        val e = est(rec(InterventionKind.REVISION, "Aceite", 380, details = oil), last).single()
        assertEquals(last.id, e.source.id); assertEquals("Revisión grande", e.title)
    }

    @Test fun `tramites anuales, itv segun la edad y averias sin prediccion`() {
        val e = est(
            rec(InterventionKind.SEGURO, "Seguro", 300), rec(InterventionKind.ITV, "ITV · Favorable", 100, details = InterventionDetails(itvResult = "FAVORABLE")),
            rec(InterventionKind.AVERIA, "Avería", 50), rec(InterventionKind.MULTA, "Multa", 40), rec(InterventionKind.OTRO, "Alfombrillas", 20)
        ).associateBy { it.kind }
        assertEquals(setOf(InterventionKind.SEGURO, InterventionKind.ITV), e.keys)
        assertEquals(65, inDays(e[InterventionKind.SEGURO]!!)); assertEquals(265, inDays(e[InterventionKind.ITV]!!))
    }

    @Test fun `un gasto sin intervalo conocido se estima si se repite`() {
        val e = est(rec(InterventionKind.LAVADO, "Lavado", 50), rec(InterventionKind.LAVADO, "Lavado", 20)).single()
        assertEquals(10, inDays(e)); assertEquals("Lo repites cada 30 días", e.basis)
    }

    @Test fun `fijar el recordatorio sustituye a la estimacion y atenderlo abre la siguiente`() {
        val ins = rec(InterventionKind.SEGURO, "Seguro", 360)
        val fixed = ins.copy(hasReminder = true, reminderDateMillis = ago(-5))
        val all = UpcomingEngine.all(listOf(car), listOf(fixed), emptyList(), now)
        assertEquals(1, all.size); assertFalse(all.single().estimated)
        val next = UpcomingEngine.all(listOf(car), listOf(fixed.copy(isAttended = true)), emptyList(), now).single()
        assertTrue(next.estimated); assertEquals(370, inDays(next))
    }

    @Test fun `ignora vehiculos y registros en la papelera`() {
        val list = listOf(rec(InterventionKind.SEGURO, "Seguro", 10))
        assertTrue(UpcomingEngine.all(listOf(car.copy(isDeleted = true)), list, emptyList(), now).isEmpty())
        assertTrue(est(list[0].copy(isDeleted = true)).isEmpty())
    }
}
