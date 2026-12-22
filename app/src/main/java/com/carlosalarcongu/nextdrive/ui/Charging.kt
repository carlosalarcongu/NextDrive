package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.carlosalarcongu.nextdrive.data.Expense
import com.carlosalarcongu.nextdrive.data.NextDriveDao
import com.carlosalarcongu.nextdrive.data.Vehicle

/** Dónde se ha cargado: cambia mucho lo que cuesta el kWh. */
enum class ChargePlace(val label: String, val icon: ImageVector) {
    HOME("Casa", Icons.Default.Home), PUBLIC("Calle", Icons.Default.EvStation), WORK("Trabajo", Icons.Default.Work);
    companion object { fun of(name: String?) = entries.firstOrNull { it.name == name } }
}

/**
 * Recargas eléctricas. Son repostajes con una marca en [Expense.details]: en ellas `liters` son kWh y
 * `pricePerLiter` es el precio del kWh, y nunca se convierten a galones ni se mezclan con los litros.
 */
object Charging {
    const val PLUG_IN_HYBRID = "Híbrido enchufable"
    private const val KWH = "KWH"

    fun isElectric(v: Vehicle?) = VehicleSpecsEngine.isElectric(v?.fuelType)
    fun isPlugIn(v: Vehicle?) = v?.fuelType == PLUG_IN_HYBRID

    fun isCharge(e: Expense) = e.category == "Repostaje" && e.details?.contains("\"energy\":\"$KWH\"") == true
    fun placeOf(e: Expense): ChargePlace? = if (isCharge(e)) ChargePlace.of(InterventionDetails.parse(e.details).place) else null
    fun details(place: ChargePlace?): String = InterventionDetails(energy = KWH, place = place?.name).toJson()

    /** Marca como recargas los repostajes de coches eléctricos hechos con versiones que solo sabían de litros. */
    fun markOld(vehicles: List<Vehicle>, expenses: List<Expense>): List<Expense> {
        val electric = vehicles.filter(::isElectric).map { it.id }.toSet()
        return expenses.map { if (it.vehicleId in electric && it.category == "Repostaje" && it.details == null) it.copy(details = details(null)) else it }
    }

    fun markOldOnce(context: Context, dao: NextDriveDao) {
        if (PrefsStore.prefs(context).getBoolean(PrefKeys.CHARGES_MARKED, false)) return
        val before = dao.getAllExpensesWithTrashSync()
        markOld(dao.getAllVehiclesSync(), before).zip(before).filter { (a, b) -> a.details != b.details }.forEach { (a, _) -> dao.setExpenseDetails(a.id, a.details) }
        PrefsStore.put(context, PrefKeys.CHARGES_MARKED, true)
    }

    /** Lo último que se pagó por kWh en ese sitio: en casa la tarifa casi no cambia de una recarga a otra. */
    fun lastPrice(expenses: List<Expense>, place: ChargePlace): Double? =
        expenses.filter { placeOf(it) == place }.maxByOrNull { it.dateMillis }?.pricePerLiter?.takeIf { it > 0 }
}

/** kWh/100 km → kWh por cada 100 unidades de distancia elegidas. */
fun chargeConsumptionToUnit(kwh100: Double, prefs: UserPrefs): Double = kwh100 * (if (prefs.isMiles) KM_PER_MILE else 1.0)
fun formatChargeConsumption(kwh100: Double, prefs: UserPrefs): String = "${formatNumber(chargeConsumptionToUnit(kwh100, prefs), 1)} kWh/100 ${prefs.distUnit}"
