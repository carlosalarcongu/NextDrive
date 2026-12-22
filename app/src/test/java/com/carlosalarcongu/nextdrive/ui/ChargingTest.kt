package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import org.junit.Assert.*
import org.junit.Test

/** Recargas eléctricas: estadísticas, copias antiguas y recibos. */
class ChargingTest {
    private val day = 24 * 3600_000L
    private fun charge(d: Int, kWh: Double, cost: Double, km: Int?, place: ChargePlace? = ChargePlace.HOME) =
        Expense(id = d.toLong(), vehicleId = 1, title = "Recarga", dateMillis = d * day, totalCost = cost, category = "Repostaje", liters = kWh, pricePerLiter = cost / kWh, registeredKm = km, details = Charging.details(place))
    private fun fuel(d: Int, l: Double, km: Int) = Expense(id = d.toLong(), vehicleId = 1, title = "Repostaje", dateMillis = d * day, totalCost = l * 1.5, category = "Repostaje", liters = l, pricePerLiter = 1.5, registeredKm = km)

    @Test fun `el consumo suma lo cargado sin kilometros y junta los tramos cortos`() {
        val list = listOf(charge(1, 40.0, 4.0, 1000), charge(2, 10.0, 1.0, null), charge(3, 8.0, 0.8, 1100), charge(4, 2.0, 0.2, 1110), charge(5, 14.0, 1.4, 1200))
        val s = StatsEngine.chargeConsumptionSeries(list)
        assertEquals(listOf(18.0, 16.0), s.map { it.y }) // (10+8)/100 km y (2+14)/100 km
        assertEquals(17.0, StatsEngine.averageChargeConsumption(list)!!, 1e-9)
    }

    @Test fun `litros y kWh no se mezclan en un hibrido enchufable`() {
        val list = listOf(fuel(1, 30.0, 1000), charge(2, 9.0, 0.9, 1100), fuel(3, 25.0, 1500), charge(4, 60.0, 6.0, 1600))
        val k = StatsEngine.kpis(list, StatsPeriod.ALL, 10 * day)
        assertEquals(5.0, k.averageConsumption!!, 1e-9); assertEquals(1.5, k.averageFuelPrice!!, 1e-9)
        assertEquals(12.0, k.chargeConsumption!!, 1e-9); assertEquals(0.1, k.chargePrice!!, 1e-9)
        assertEquals(2, StatsEngine.fuelPriceSeries(list).size); assertEquals(2, StatsEngine.chargePriceSeries(list).size)
    }

    @Test fun `precio por sitio con recargas gratis`() {
        val p = StatsEngine.chargePlaces(listOf(charge(1, 10.0, 1.2, null), charge(2, 20.0, 10.0, null, ChargePlace.PUBLIC), charge(3, 20.0, 0.0, null, ChargePlace.PUBLIC), charge(4, 5.0, 1.0, null, null)))
        assertEquals(listOf(ChargePlace.HOME, ChargePlace.PUBLIC), p.map { it.place })
        assertEquals(0.12, p[0].price, 1e-9); assertEquals(0.25, p[1].price, 1e-9); assertEquals(2, p[1].sessions)
    }

    @Test fun `los repostajes antiguos de un electrico pasan a ser recargas una sola vez`() {
        val ev = Vehicle(id = 1, model = "Zoe", fuelType = "Eléctrico"); val old = fuel(1, 30.0, 100)
        val marked = Charging.markOld(listOf(ev), listOf(old)).single()
        assertTrue(Charging.isCharge(marked)); assertEquals(30.0, marked.liters!!, 0.0)
        assertFalse(Charging.isCharge(Charging.markOld(listOf(ev.copy(fuelType = "Diésel")), listOf(old)).single()))
        val json = """{"backupVersion":2,"vehicles":[{"id":1,"model":"Zoe","fuelType":"Eléctrico"}],"expenses":[{"id":1,"vehicleId":1,"category":"Repostaje","liters":30.0,"totalCost":5.0}],"documents":[]}"""
        assertTrue(Charging.isCharge(BackupArchive.readJson(json)!!.expenses.single()))
        assertFalse("Una copia nueva ya viene marcada como toca", Charging.isCharge(BackupArchive.readJson(json.replace(":2,", ":3,"))!!.expenses.single()))
    }

    @Test fun `enchufar el coche no genera predicciones`() {
        val v = Vehicle(id = 1, model = "Zoe", fuelType = "Eléctrico")
        assertTrue(UpcomingEngine.estimates(listOf(v), (1..6).map { charge(it, 10.0, 1.0, null) }, emptyList(), 7 * day).none { it.kind == InterventionKind.REPOSTAJE })
    }

    @Test fun `la ultima tarifa es la del mismo sitio`() {
        val list = listOf(charge(1, 10.0, 1.0, null), charge(3, 10.0, 1.5, null), charge(5, 10.0, 5.0, null, ChargePlace.PUBLIC))
        assertEquals(0.15, Charging.lastPrice(list, ChargePlace.HOME)!!, 1e-9); assertNull(Charging.lastPrice(list, ChargePlace.WORK))
    }

    @Test fun `lee recibos de recarga`() {
        val a = ReceiptParser.parseText("IBERDROLA\nPunto de recarga 50 kW\nEnergía 32,50 kWh\nPrecio 0,450 €/kWh\nIVA 21% 2,54\nTotal 14,63 €")
        assertTrue(a.isCharge && a.consistent); assertEquals(32.5, a.liters!!, 0.0); assertEquals(0.45, a.pricePerLiter!!, 0.0); assertEquals(14.63, a.total!!, 0.0); assertEquals("Iberdrola", a.station)
        val b = ReceiptParser.parseText("ZUNDER\n18,2 kWh x 0,39 €/kWh\nCuota de conexión 1,00\nTOTAL 8,10 EUR")
        assertTrue(b.isCharge && !b.consistent); assertEquals(18.2, b.liters!!, 0.0); assertEquals(0.39, b.pricePerLiter!!, 0.0); assertEquals(8.10, b.total!!, 0.0)
        val c = ReceiptParser.parseText("WENEA\nEnergia: 20,00 kWh\nTotal: 9,00 €")
        assertEquals(0.45, c.pricePerLiter!!, 0.0); assertEquals("precio", c.derivedField)
        assertFalse(ReceiptParser.parseText("REPSOL\nDIESEL 40,00 L\n1,500 €/L\nTOTAL 60,00 €").isCharge)
    }

    @Test fun `el consumo electrico se ve en la unidad de distancia elegida`() {
        assertEquals("16,0 kWh/100 km", formatChargeConsumption(16.0, UserPrefs()).replace('.', ','))
        assertEquals("25,7 kWh/100 mi", formatChargeConsumption(16.0, UserPrefs(unitDist = "Millas")).replace('.', ','))
    }
}
