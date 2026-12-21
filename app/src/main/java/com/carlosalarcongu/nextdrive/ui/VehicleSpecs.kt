package com.carlosalarcongu.nextdrive.ui

import com.carlosalarcongu.nextdrive.data.Vehicle
import com.google.gson.Gson
import java.util.Locale

/** Un dato de la ficha técnica. [custom] = lo ha escrito el usuario (manda sobre la referencia). */
data class SpecItem(val key: String, val label: String, val value: String, val custom: Boolean = false)

/** Sección de la ficha: neumáticos, motor, frenos… */
data class SpecSection(val title: String, val items: List<SpecItem>)

/** Valores que el usuario ha corregido, guardados en [Vehicle.specsJson] (clave → valor). */
data class VehicleSpecs(val overrides: Map<String, String> = emptyMap()) {
    fun toJson(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()
        fun parse(json: String?): VehicleSpecs =
            json?.let { runCatching { gson.fromJson(it, VehicleSpecs::class.java) }.getOrNull() }
                ?.let { VehicleSpecs(it.overrides ?: emptyMap()) } ?: VehicleSpecs()
    }
}

/**
 * Ficha técnica de referencia de cada vehículo: presiones, aceite, líquidos, batería…
 *
 * Los valores salen del tipo de coche (marca, carrocería, tamaño, año y combustible) y de las normas
 * que usa cada fabricante (p. ej. VW 504.00/507.00, BMW Longlife-04, MB 229.51). Son una referencia:
 * el dato exacto está en la etiqueta del marco de la puerta, la tapa del depósito o el manual,
 * y el usuario puede corregir cualquier valor.
 */
object VehicleSpecsEngine {

    private enum class Group { VAG, BMW, MERCEDES, RENAULT, NISSAN, PSA, OPEL_GM, FIAT, FORD, TOYOTA, HONDA, HYUNDAI_KIA, MAZDA, VOLVO, SUBARU, SUZUKI, PORSCHE, MITSUBISHI, JLR, EV_ONLY, OTHER }

    private fun group(brand: String?, year: Int?): Group = when (brand?.trim()?.lowercase(Locale.ROOT)) {
        "volkswagen", "vw", "audi", "seat", "cupra", "skoda", "škoda" -> Group.VAG
        "bmw", "mini" -> Group.BMW
        "mercedes-benz", "mercedes", "smart" -> Group.MERCEDES
        "renault", "dacia", "alpine" -> Group.RENAULT
        "nissan", "infiniti" -> Group.NISSAN
        "peugeot", "citroën", "citroen", "ds automobiles", "ds" -> Group.PSA
        "opel", "vauxhall" -> if ((year ?: 2020) >= 2020) Group.PSA else Group.OPEL_GM
        "fiat", "abarth", "alfa romeo", "lancia", "jeep", "maserati" -> Group.FIAT
        "ford" -> Group.FORD
        "toyota", "lexus" -> Group.TOYOTA
        "honda" -> Group.HONDA
        "hyundai", "kia", "genesis" -> Group.HYUNDAI_KIA
        "mazda" -> Group.MAZDA
        "volvo", "polestar" -> if (brand.equals("polestar", true)) Group.EV_ONLY else Group.VOLVO
        "subaru" -> Group.SUBARU
        "suzuki" -> Group.SUZUKI
        "porsche" -> Group.PORSCHE
        "mitsubishi" -> Group.MITSUBISHI
        "land rover", "jaguar" -> Group.JLR
        "tesla", "byd", "nio", "xpeng", "lucid", "rivian" -> Group.EV_ONLY
        else -> Group.OTHER
    }

    private enum class Size { SMALL, MEDIUM, LARGE, XL }

    private fun size(d: CarDesign): Size = when {
        d.body == BodyStyle.VAN || d.body == BodyStyle.PICKUP -> Size.XL
        d.lengthM < 3.9f -> Size.SMALL
        d.lengthM < 4.45f -> Size.MEDIUM
        d.lengthM < 4.85f -> Size.LARGE
        else -> Size.XL
    }

    fun isElectric(fuel: String?) = fuel == "Eléctrico"
    private fun isDiesel(fuel: String?) = fuel == "Diésel"

    /** Presión recomendada (bar) delante/detrás, normal y a plena carga. */
    fun tirePressure(d: CarDesign, fuel: String?): Pair<Pair<Double, Double>, Pair<Double, Double>> {
        val (f, r) = when (d.body) {
            BodyStyle.MICRO -> 2.2 to 2.1
            BodyStyle.HATCHBACK -> if (d.lengthM < 4.1f) 2.3 to 2.1 else 2.4 to 2.3
            BodyStyle.SEDAN, BodyStyle.ESTATE -> 2.4 to 2.4
            BodyStyle.COUPE, BodyStyle.CONVERTIBLE -> 2.4 to 2.5
            BodyStyle.SUV -> if (d.lengthM < 4.4f) 2.3 to 2.3 else 2.5 to 2.5
            BodyStyle.OFFROAD -> 2.4 to 2.6
            BodyStyle.MPV -> 2.5 to 2.6
            BodyStyle.VAN -> 2.8 to 3.4
            BodyStyle.PICKUP -> 2.4 to 2.8
            BodyStyle.MOTO -> 2.0 to 2.2
        }
        val ev = if (isElectric(fuel)) 0.2 else 0.0 // más peso por la batería
        val normal = (f + ev) to (r + ev)
        val loaded = (normal.first + 0.2) to (normal.second + if (d.body == BodyStyle.VAN || d.body == BodyStyle.PICKUP) 0.6 else 0.5)
        return normal to loaded
    }

    /** Medida de neumático habitual para el tamaño y la época. */
    fun tireSize(d: CarDesign): String {
        val modern = d.styleYear >= 2015
        return when (d.body) {
            BodyStyle.VAN -> if (d.lengthM < 4.6f) "205/65 R16C" else "215/65 R16C"
            BodyStyle.PICKUP -> "255/70 R16"
            BodyStyle.MOTO -> "110/70 R17 · 150/60 R17"
            BodyStyle.OFFROAD -> "265/65 R17"
            BodyStyle.SUV -> when { d.lengthM < 4.3f -> "215/60 R17"; d.lengthM < 4.6f -> "225/55 R18"; d.lengthM < 4.85f -> "235/55 R19"; else -> "255/50 R20" }
            else -> when {
                d.lengthM < 3.75f -> if (modern) "185/65 R15" else "165/65 R14"
                d.lengthM < 4.15f -> if (modern) "195/55 R16" else "185/60 R15"
                d.lengthM < 4.45f -> if (modern) "205/55 R16" else "195/65 R15"
                d.lengthM < 4.8f -> if (modern) "225/45 R17" else "205/55 R16"
                else -> if (modern) "245/45 R18" else "225/50 R17"
            }
        }
    }

    /** Aceite de motor: viscosidad · norma del fabricante. Null en eléctricos. */
    fun engineOil(brand: String?, year: Int?, fuel: String?): String? {
        if (isElectric(fuel)) return null
        val y = year ?: 2018
        val diesel = isDiesel(fuel)
        return when (group(brand, year)) {
            Group.VAG -> if (y >= 2019 && !diesel) "0W-20 · VW 508.00" else if (y >= 2019) "0W-20 · VW 509.00 / 507.00" else "5W-30 · VW 504.00 / 507.00"
            Group.BMW -> if (diesel) "5W-30 · BMW Longlife-04" else if (y >= 2017) "0W-20 · BMW Longlife-17 FE+" else "5W-30 · BMW Longlife-04"
            Group.MERCEDES -> if (diesel) "5W-30 · MB 229.52" else if (y >= 2018) "0W-20 · MB 229.71" else "5W-30 · MB 229.51"
            Group.RENAULT -> if (diesel) "5W-30 · Renault RN0720" else "5W-30 · Renault RN17"
            Group.NISSAN -> if (diesel) "5W-30 · ACEA C4" else "5W-30 · ACEA C3"
            Group.PSA -> if (!diesel && y >= 2018) "0W-20 · PSA B71 2010" else "5W-30 · PSA B71 2290"
            Group.OPEL_GM -> "5W-30 · GM dexos2"
            Group.FIAT -> if (diesel) "0W-30 · Fiat 9.55535-DS1" else "5W-30 · Fiat 9.55535-S1"
            Group.FORD -> if (diesel) "5W-30 · Ford WSS-M2C950-A" else "5W-20 · Ford WSS-M2C948-B"
            Group.TOYOTA -> if (diesel) "5W-30 · ACEA C2" else "0W-20 · API SP / ILSAC GF-6"
            Group.HONDA -> if (diesel) "0W-30 · ACEA C2" else "0W-20 · Honda / API SP"
            Group.HYUNDAI_KIA -> if (diesel) "5W-30 · ACEA C2/C3" else "0W-20 · API SP / ACEA C5"
            Group.MAZDA -> if (diesel) "0W-30 · Mazda Dexelia / ACEA C2" else "0W-20 · API SP"
            Group.VOLVO -> "0W-20 · Volvo VCC RBS0-2AE"
            Group.SUBARU -> "0W-20 · API SP"
            Group.SUZUKI -> "0W-20 · API SP"
            Group.PORSCHE -> "0W-40 · Porsche A40"
            Group.MITSUBISHI -> if (diesel) "5W-30 · ACEA C2" else "0W-20 · API SP"
            Group.JLR -> if (diesel) "0W-30 · JLR STJLR.03.5007" else "0W-20 · JLR STJLR.51.5122"
            Group.EV_ONLY -> null
            Group.OTHER -> if (diesel) "5W-30 · ACEA C3" else "5W-30 · ACEA C3 / API SP"
        }
    }

    /** Capacidad aproximada de aceite con filtro (litros). */
    fun oilCapacity(d: CarDesign, fuel: String?): Double? {
        if (isElectric(fuel)) return null
        val base = when (size(d)) { Size.SMALL -> 3.6; Size.MEDIUM -> 4.3; Size.LARGE -> 5.0; Size.XL -> 6.0 }
        return base + if (isDiesel(fuel)) 0.5 else 0.0
    }

    fun brakeFluid(brand: String?): String = when (group(brand, null)) {
        Group.BMW -> "DOT 4 LV"
        Group.MERCEDES -> "DOT 4 Plus (MB 331.0)"
        Group.VAG, Group.PORSCHE -> "DOT 4 (clase 6 / VW 501 14)"
        Group.EV_ONLY -> if (brand.equals("tesla", true)) "DOT 3" else "DOT 4"
        else -> "DOT 4"
    }

    fun coolant(brand: String?, year: Int?): String {
        val y = year ?: 2018
        return when (group(brand, year)) {
            Group.VAG -> if (y >= 2019) "G12evo (violeta)" else if (y >= 2008) "G13 (violeta)" else "G12 (rojo)"
            Group.BMW -> "BMW Antifreeze (azul)"
            Group.MERCEDES -> if (y >= 2015) "MB 325.5 / 326.5 (rosa)" else "MB 325.0 (azul-verde)"
            Group.RENAULT -> "Renault Type D (Glacéol RX)"
            Group.NISSAN -> "Nissan Long Life L248 (azul)"
            Group.PSA -> "PSA B71 5110 · tipo D"
            Group.OPEL_GM -> "GM Dex-Cool (naranja)"
            Group.FIAT -> "Paraflu UP (rojo)"
            Group.FORD -> "Ford WSS-M97B44-D (naranja)"
            Group.TOYOTA -> "Toyota Super Long Life (rosa)"
            Group.HONDA -> "Honda Type 2 (azul)"
            Group.HYUNDAI_KIA -> "Hyundai/Kia Long Life (verde/azul, fosfatos)"
            Group.MAZDA -> "Mazda FL22 (verde)"
            Group.VOLVO -> "Volvo Coolant VCS (azul)"
            Group.SUBARU -> "Subaru Super Coolant (azul)"
            Group.SUZUKI -> "Suzuki LLC Super (azul)"
            Group.PORSCHE -> "Porsche / G13 (violeta)"
            Group.MITSUBISHI -> "Mitsubishi Super Long Life (verde)"
            Group.JLR -> "JLR WSS-M97B44-D (naranja)"
            Group.EV_ONLY -> "Refrigerante del fabricante (circuito de batería)"
            Group.OTHER -> "OAT de larga duración según manual"
        }
    }

    fun battery12v(d: CarDesign, fuel: String?): String {
        val startStop = d.styleYear >= 2012 && !isElectric(fuel)
        val ah = when (size(d)) { Size.SMALL -> 50; Size.MEDIUM -> 60; Size.LARGE -> 70; Size.XL -> 80 } + if (isDiesel(fuel)) 10 else 0
        return when {
            isElectric(fuel) -> "12 V · 45–60 Ah (auxiliar)"
            startStop && ah >= 70 -> "12 V · $ah Ah AGM (Start-Stop)"
            startStop -> "12 V · $ah Ah EFB (Start-Stop)"
            else -> "12 V · $ah Ah"
        }
    }

    fun fuelTank(d: CarDesign, fuel: String?): String? = when {
        isElectric(fuel) || d.body == BodyStyle.MOTO -> null // en motos varía demasiado para dar una referencia
        else -> "${when (size(d)) { Size.SMALL -> 35; Size.MEDIUM -> 45; Size.LARGE -> 55; Size.XL -> 70 } + if (d.body == BodyStyle.SUV || d.body == BodyStyle.OFFROAD) 5 else 0} L"
    }

    /** Ficha completa del vehículo, con las correcciones del usuario aplicadas. */
    fun sheetFor(v: Vehicle): List<SpecSection> {
        val d = CarDesigns.designFor(v.brand, v.model, v.year)
        val fuel = v.fuelType
        val ov = VehicleSpecs.parse(v.specsJson).overrides
        fun item(key: String, label: String, ref: String?): SpecItem? {
            val custom = ov[key]?.takeIf { it.isNotBlank() }
            val value = custom ?: ref ?: return null
            return SpecItem(key, label, value, custom != null)
        }
        fun bar(x: Double) = String.format(Locale.US, "%.1f bar", x)
        val (normal, loaded) = tirePressure(d, fuel)
        val moto = d.body == BodyStyle.MOTO
        // En motos el aceite baña también el embrague: exige norma JASO MA/MA2, no la de un coche
        val oil = if (moto && !isElectric(fuel)) "10W-40 / 15W-50 · JASO MA2" else engineOil(v.brand, v.year, fuel)
        return listOf(
            SpecSection("Neumáticos", listOfNotNull(
                item("tire_size", "Medida habitual", tireSize(d)),
                item("tire_front", "Presión delante", bar(normal.first)),
                item("tire_rear", "Presión detrás", bar(normal.second)),
                item("tire_loaded", "A plena carga (del./tras.)", "${bar(loaded.first)} / ${bar(loaded.second)}")
            )),
            SpecSection("Motor", listOfNotNull(
                item("oil", "Aceite", oil),
                item("oil_capacity", "Cantidad con filtro", oilCapacity(d, fuel)?.takeUnless { moto }?.let { String.format(Locale.US, "%.1f L", it) }),
                item("oil_interval", "Cambio de aceite", if (oil == null) null else if (moto) "según manual (o 1 año)" else if (oil.startsWith("0W-20") || oil.contains("Longlife") || oil.contains("504")) "cada 15.000–30.000 km o 1–2 años (según indicador)" else "cada 15.000 km o 1 año"),
                item("spark", "Bujías", if (moto) null else if (fuel == "Gasolina" || fuel == "Híbrido" || fuel == "GLP") "cada 60.000 km o 4 años" else null),
                item("adblue", "AdBlue", if (isDiesel(fuel) && (v.year ?: 2018) >= 2016) "Sí · depósito de ~12–20 L" else null),
                item("tank", "Depósito de combustible", fuelTank(d, fuel)),
                item("reducer", "Aceite del reductor", if (isElectric(fuel)) "según fabricante (larga duración)" else null)
            )),
            SpecSection("Frenos y líquidos", listOfNotNull(
                item("brake_fluid", "Líquido de frenos", brakeFluid(v.brand)),
                item("brake_interval", "Cambio del líquido de frenos", "cada 2 años"),
                item("coolant", "Refrigerante", coolant(v.brand, v.year)),
                item("washer", "Limpiaparabrisas", if (moto) null else "líquido con anticongelante en invierno")
            )),
            SpecSection("Electricidad", listOfNotNull(
                item("battery", "Batería", if (moto) "12 V · 6–12 Ah" else battery12v(d, fuel))
            ))
        ).filter { it.items.isNotEmpty() }
    }

    /** Claves editables con su etiqueta, para el formulario de corrección. */
    fun editableKeys(v: Vehicle): List<Pair<String, String>> = sheetFor(v).flatMap { s -> s.items.map { it.key to it.label } }

    /** Aplica una corrección del usuario (vacía = volver al valor de referencia). */
    fun withOverride(v: Vehicle, key: String, value: String?): Vehicle {
        val current = VehicleSpecs.parse(v.specsJson).overrides.toMutableMap()
        if (value.isNullOrBlank()) current.remove(key) else current[key] = value.trim()
        return v.copy(specsJson = if (current.isEmpty()) null else VehicleSpecs(current).toJson())
    }
}

