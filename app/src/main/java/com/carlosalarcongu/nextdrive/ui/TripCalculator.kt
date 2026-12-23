package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.Vehicle
import kotlin.math.ceil

/** Desde qué dato se calcula. */
enum class TripBy(val label: String) { DISTANCIA("Distancia"), COSTE("Coste"), VOLUMEN("Volumen"), CARGA("Carga") }

/**
 * Lo que se le pide a la calculadora, siempre en unidades de la base de datos (km, litros o kWh).
 * [value] son km, dinero, volumen o porcentaje de depósito/batería, según [by].
 */
data class TripInput(
    val by: TripBy, val value: Double,
    /** L o kWh cada 100 km y precio de cada uno. */
    val per100: Double, val price: Double,
    /** Depósito (L) o batería (kWh); null si no se conoce. */
    val capacity: Double? = null,
    val people: Int = 1, val roundTrip: Boolean = false,
    /** Peajes, aparcamiento… Se suman al total y se reparten entre todos. */
    val extras: Double = 0.0,
    /** kg de CO₂ por litro; null en eléctricos. */
    val co2PerUnit: Double? = null
)

data class TripResult(
    val km: Double, val volume: Double, val energyCost: Double, val total: Double, val perPerson: Double,
    /** Porcentaje de un depósito o batería; puede pasar de 100. */
    val percent: Double?,
    /** Paradas a repostar saliendo lleno. */
    val stops: Int?,
    val co2: Double?
) {
    val costPerKm: Double? get() = if (km > 0) total / km else null
}

/** Valores de partida de un vehículo y si salen de sus registros o de una referencia. */
data class TripDefaults(val per100: Double, val realPer100: Boolean, val price: Double, val realPrice: Boolean, val capacity: Double?)

/** Calculadora de combustible y recarga: con un dato cualquiera salen todos los demás. Pura, sin Android. */
object TripCalculator {

    fun solve(i: TripInput): TripResult? {
        if (i.value.isNaN() || i.value < 0 || i.per100 <= 0 || i.price < 0) return null
        val people = i.people.coerceAtLeast(1); val extras = i.extras.coerceAtLeast(0.0)
        val volume = when (i.by) {
            TripBy.DISTANCIA -> i.value * (if (i.roundTrip) 2 else 1) * i.per100 / 100
            // El presupuesto incluye los extras: lo que queda es para combustible
            TripBy.COSTE -> if (i.price <= 0) return null else (i.value - extras).coerceAtLeast(0.0) / i.price
            TripBy.VOLUMEN -> i.value
            TripBy.CARGA -> (i.capacity ?: return null) * i.value / 100
        }
        val energy = volume * i.price
        val percent = i.capacity?.takeIf { it > 0 }?.let { volume / it * 100 }
        return TripResult(
            km = volume / i.per100 * 100, volume = volume, energyCost = energy, total = energy + extras, perPerson = (energy + extras) / people,
            percent = percent, stops = percent?.let { (ceil(it / 100 - 1e-9).toInt() - 1).coerceAtLeast(0) }, co2 = i.co2PerUnit?.let { it * volume }
        )
    }

    /** kg de CO₂ que salen por el escape al quemar un litro. */
    fun co2PerLiter(fuel: String?): Double = when (fuel) { "Diésel" -> 2.65; "GLP" -> 1.6; else -> 2.3 }

    /** Consumo orientativo (L o kWh cada 100 km) por carrocería, para coches sin registros. */
    fun referencePer100(body: BodyStyle, fuel: String?, electric: Boolean): Double {
        if (electric) return when (body) { BodyStyle.MICRO -> 14.0; BodyStyle.SUV, BodyStyle.MPV -> 19.0; BodyStyle.OFFROAD, BodyStyle.VAN, BodyStyle.PICKUP -> 24.0; BodyStyle.MOTO -> 6.0; else -> 16.5 }
        val petrol = when (body) {
            BodyStyle.MICRO -> 5.2; BodyStyle.HATCHBACK -> 5.9; BodyStyle.SEDAN -> 6.3; BodyStyle.ESTATE -> 6.5; BodyStyle.COUPE, BodyStyle.CONVERTIBLE -> 7.5
            BodyStyle.SUV, BodyStyle.MPV -> 7.0; BodyStyle.OFFROAD -> 10.0; BodyStyle.VAN -> 8.5; BodyStyle.PICKUP -> 9.5; BodyStyle.MOTO -> 4.2
        }
        return petrol * when (fuel) { "Diésel" -> 0.82; "Híbrido", Charging.PLUG_IN_HYBRID -> 0.75; "GLP" -> 1.25; else -> 1.0 }
    }

    /** Batería orientativa en kWh. */
    private fun referenceBattery(body: BodyStyle, fuel: String?): Double? = when {
        fuel == Charging.PLUG_IN_HYBRID -> 13.0
        body == BodyStyle.MOTO -> null
        else -> when (body) { BodyStyle.MICRO -> 37.0; BodyStyle.SUV, BodyStyle.MPV -> 70.0; BodyStyle.OFFROAD, BodyStyle.VAN, BodyStyle.PICKUP -> 75.0; else -> 55.0 }
    }

    /** Lo que gasta de verdad y lo último que se pagó; si aún no hay registros, un valor de referencia. */
    fun defaults(v: Vehicle, expenses: List<Expense>, electric: Boolean, now: Long = System.currentTimeMillis()): TripDefaults {
        val mine = expenses.filter { it.vehicleId == v.id && !it.isDeleted && it.dateMillis <= now && it.category == "Repostaje" && Charging.isCharge(it) == electric }
        val body = CarDesigns.designFor(v.brand, v.model, v.modelYear).body
        val real = if (electric) StatsEngine.averageChargeConsumption(mine) else StatsEngine.consumptionSeries(mine).takeIf { it.isNotEmpty() }?.map { it.y }?.average()
        val paid = mine.sortedByDescending { it.dateMillis }.firstNotNullOfOrNull { StatsEngine.unitPrice(it) }
        val reference = if (electric) 0.20 else when (v.fuelType) { "Diésel" -> 1.45; "GLP" -> 0.95; else -> 1.55 }
        // Si el usuario corrigió el depósito en la ficha técnica, manda el suyo
        val tank = VehicleSpecs.parse(v.specsJson).overrides["tank"] ?: VehicleSpecsEngine.fuelTank(CarDesigns.designFor(v.brand, v.model, v.modelYear), v.fuelType)
        return TripDefaults(
            per100 = real ?: referencePer100(body, v.fuelType, electric), realPer100 = real != null, price = paid ?: reference, realPrice = paid != null,
            capacity = if (electric) referenceBattery(body, v.fuelType) else tank?.let { Regex("\\d+(?:[.,]\\d+)?").find(it)?.value?.replace(',', '.')?.toDoubleOrNull() }?.takeIf { it > 0 }
        )
    }
}
