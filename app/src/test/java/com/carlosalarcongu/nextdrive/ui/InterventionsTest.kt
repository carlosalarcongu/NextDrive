package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.ServiceDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class InterventionsTest {
    private fun at(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 10, 0) }.timeInMillis
    private fun ymd(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }.let { Triple(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
    private fun e(category: String, title: String = "x", icon: String = "Herramientas") = Expense(vehicleId = 1, title = title, dateMillis = 0, totalCost = 1.0, category = category, iconName = icon)

    @Test fun `cada tipo se guarda en una categoria de las estadisticas`() {
        val valid = setOf("Repostaje", "Mantenimiento", "Avería", "Trámites", "Otros")
        InterventionKind.entries.forEach { assertTrue(it.name, it.category in valid) }
        assertEquals(InterventionKind.entries.size, InterventionKind.entries.map { it.key }.toSet().size)
    }

    @Test fun `el tipo se reconoce en registros nuevos y antiguos`() {
        assertEquals(InterventionKind.ITV, InterventionKind.of(e("Trámites", icon = "ITV")))
        assertEquals(InterventionKind.CONTROL, InterventionKind.of(e("Mantenimiento", icon = "Control")))
        // Creados con versiones anteriores
        assertEquals(InterventionKind.REVISION, InterventionKind.of(e("Mantenimiento")))
        assertEquals(InterventionKind.AVERIA, InterventionKind.of(e("Avería")))
        assertEquals(InterventionKind.REPOSTAJE, InterventionKind.of(e("Repostaje", icon = "Gasolinera")))
        assertEquals(InterventionKind.ITV, InterventionKind.of(e("Trámites", "ITV 2023", "Multa/Tasas")))
        assertEquals(InterventionKind.SEGURO, InterventionKind.of(e("Trámites", "Seguro Mapfre", "Multa/Tasas")))
        assertEquals(InterventionKind.IMPUESTO, InterventionKind.of(e("Trámites", "IVTM 2024", "Multa/Tasas")))
        assertEquals(InterventionKind.OTRO, InterventionKind.of(e("Trámites", "Placas", "Multa/Tasas")))
    }

    @Test fun `proxima ITV de un turismo segun su antiguedad`() {
        // 6 años: cada 2 años
        assertEquals(Triple(2027, 3, 10), ymd(Interventions.nextItvMillis(at(2025, 3, 10), 2019, ItvResult.FAVORABLE)))
        // 12 años: cada año
        assertEquals(Triple(2026, 3, 10), ymd(Interventions.nextItvMillis(at(2025, 3, 10), 2013, ItvResult.FAVORABLE)))
        // Desfavorable: 2 meses para volver
        assertEquals(Triple(2025, 5, 10), ymd(Interventions.nextItvMillis(at(2025, 3, 10), 2019, ItvResult.DESFAVORABLE)))
        // Sin año: se asume el caso más exigente (anual)
        assertEquals(Triple(2026, 3, 10), ymd(Interventions.nextItvMillis(at(2025, 3, 10), null, ItvResult.FAVORABLE)))
    }

    @Test fun `titulos sugeridos`() {
        assertEquals("ITV · Favorable", Interventions.defaultTitle(InterventionKind.ITV, InterventionDetails(itvResult = "FAVORABLE")))
        assertEquals("Aceite con filtro", Interventions.defaultTitle(InterventionKind.REVISION, InterventionDetails(listOf("Aceite con filtro"))))
        assertEquals("Revisión: aceite con filtro, bujías", Interventions.defaultTitle(InterventionKind.REVISION, InterventionDetails(listOf("Aceite con filtro", "Bujías"))))
        assertEquals("Avería: pinchazo", Interventions.defaultTitle(InterventionKind.AVERIA, InterventionDetails(listOf("Pinchazo"))))
        assertEquals("Control: presión de neumáticos", Interventions.defaultTitle(InterventionKind.CONTROL, InterventionDetails(listOf("Presión de neumáticos"))))
        assertEquals("Seguro", Interventions.defaultTitle(InterventionKind.SEGURO, InterventionDetails()))
    }

    @Test fun `el aviso por defecto es el mas exigente de lo marcado`() {
        assertEquals(15000 to 12, Interventions.defaultReminder(InterventionKind.REVISION, listOf("Aceite con filtro", "Bujías")))
        // Los intervalos personalizados del vehículo mandan
        assertEquals(10000 to 12, Interventions.defaultReminder(InterventionKind.REVISION, listOf("Aceite con filtro"), mapOf("Aceite con filtro" to ServiceDef("Aceite con filtro", 10000, 12))))
        assertEquals(0 to 12, Interventions.defaultReminder(InterventionKind.SEGURO, emptyList()))
        assertEquals(0 to 1, Interventions.defaultReminder(InterventionKind.CONTROL, listOf("Luces")))
    }

    @Test fun `importe desglosado y validacion`() {
        assertEquals(150.0, Interventions.totalCost(null, 100.0, 50.0)!!, 1e-9)
        assertEquals(80.0, Interventions.totalCost(80.0, null, null)!!, 1e-9)
        assertNull(Interventions.totalCost(null, null, null))
        assertEquals("Indica el resultado de la ITV", Interventions.validate(InterventionKind.ITV, "ITV", 45.0, 1000, null))
        assertEquals("Indica el importe", Interventions.validate(InterventionKind.REVISION, "Aceite", null, 1000, null))
        assertEquals("Indica los kilómetros", Interventions.validate(InterventionKind.REVISION, "Aceite", 90.0, null, null))
        assertNull("el seguro no pide km", Interventions.validate(InterventionKind.SEGURO, "Seguro", 380.0, null, null))
        assertNull("un control puede ser gratis", Interventions.validate(InterventionKind.CONTROL, "Control", 0.0, 1000, null))
        assertNotNull(Interventions.validate(InterventionKind.OTRO, " ", 1.0, null, null))
    }

    @Test fun `detalles en JSON tolerantes`() {
        val d = InterventionDetails(listOf("Pinchazo"), towTruck = true, resolved = false)
        assertEquals(d, InterventionDetails.parse(d.toJson()))
        assertEquals(InterventionDetails(), InterventionDetails.parse(null))
        assertEquals(InterventionDetails(), InterventionDetails.parse("no es json"))
        assertEquals(emptyList<String>(), InterventionDetails.parse("{\"itvResult\":\"FAVORABLE\"}").items)
    }
}
