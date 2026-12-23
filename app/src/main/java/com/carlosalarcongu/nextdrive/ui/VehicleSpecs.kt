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

    // ------------------------------------------------------------------ luces

    private const val LED = "LED (se cambia el faro o el módulo)"
    /** Marcas que montaron xenón de serie o en opción en casi toda la gama antes de pasar al LED. */
    private val xenon = setOf(Group.BMW, Group.MERCEDES, Group.VOLVO, Group.PORSCHE, Group.JLR)

    /**
     * Bombillas habituales por época y tamaño. Los casquillos cambian con el acabado (halógeno, xenón o LED), así que
     * es lo que conviene mirar primero, no lo que lleva seguro: manda lo que ponga en el faro o en el manual.
     */
    fun lights(d: CarDesign, brand: String?, year: Int?, fuel: String?): List<Triple<String, String, String?>> {
        val y = year ?: d.styleYear
        if (d.body == BodyStyle.MOTO) {
            val led = y >= 2017
            return listOf(
                Triple("light_low", "Cortas (cruce)", if (led) LED else "H4 / H7"), Triple("light_high", "Largas (carretera)", if (led) LED else "H4 / H7"),
                Triple("light_position", "Posición", if (led) LED else "W5W"), Triple("light_turn", "Intermitentes", if (led) LED else "R10W / RY10W"),
                Triple("light_brake", "Freno y posición trasera", if (led) LED else "P21/5W"), Triple("light_plate", "Matrícula", if (led) LED else "W5W")
            )
        }
        val g = group(brand, year); val s = size(d); val ev = isElectric(fuel)
        val premium = g in xenon || (brand ?: "").lowercase(Locale.ROOT) in setOf("audi", "lexus")
        val full = y >= if (premium || ev) 2018 else 2021 // faros LED ya en los acabados corrientes
        val option = y >= if (premium || ev) 2013 else 2016 // en opción o en los acabados altos
        val halogen = when { y < 1994 || (s == Size.SMALL && y < 2016) || d.body == BodyStyle.VAN -> "H4"; else -> "H7" }
        val low = when { full -> LED; option -> "$halogen o LED, según acabado"; premium && y >= 2002 -> "H7 o xenón ${if (y >= 2010) "D1S / D3S" else "D2S"}"; else -> halogen }
        val high = when { full -> LED; halogen == "H4" -> if (option) "H4 (la misma que las cortas) o LED" else "H4 (la misma que las cortas)"; else -> if (option) "H7 / H1 o LED, según acabado" else "H1 / H7" }
        val ledRear = y >= if (premium || ev) 2016 else 2021
        val someLed = y >= if (premium) 2008 else 2015
        fun rear(bulb: String) = if (ledRear) LED else if (someLed) "$bulb o LED, según acabado" else bulb
        return listOf(
            Triple("light_low", "Cortas (cruce)", low),
            Triple("light_high", "Largas (carretera)", high),
            Triple("light_position", "Posición delantera", if (full) LED else "W5W"),
            Triple("light_day", "Luz diurna", when { y < 2011 -> null; full || option -> "LED"; else -> "P21W / W21W o LED" }), // obligatoria en modelos nuevos desde 2011
            Triple("light_fog_front", "Antiniebla delanteras", when { full -> "LED, si las lleva"; y >= 2005 -> "H11 / H8, si las lleva"; y >= 1994 -> "H1 / H11, si las lleva"; else -> "H3, si las lleva" }),
            Triple("light_turn", "Intermitentes", if (full && ledRear) LED else "PY21W (ámbar)"),
            Triple("light_turn_side", "Intermitentes laterales", if (y >= 2012) "WY5W o LED en el retrovisor" else "WY5W"),
            Triple("light_tail", "Posición trasera", rear("P21/5W / R5W")),
            Triple("light_brake", "Freno", rear("P21W / P21/5W")),
            Triple("light_brake_third", "Tercera luz de freno", when { y < 1994 -> null; y >= 2004 -> "LED"; else -> "W5W / P21W" }),
            Triple("light_reverse", "Marcha atrás", if (ledRear) "LED o W16W" else "P21W / W16W"),
            Triple("light_fog_rear", "Antiniebla trasera", if (ledRear) "LED o P21W" else "P21W"),
            Triple("light_plate", "Matrícula", if (y >= 2018) "LED o W5W" else if (y >= 2000) "W5W / C5W" else "C5W"),
            Triple("light_cabin", "Interior y maletero", if (y >= 2018) "LED o W5W" else "W5W / C5W (tubular)")
        )
    }

    // ------------------------------------------------------------------ frenos

    /** Si detrás lo normal son tambores: coches pequeños, furgonetas y modelos sencillos o antiguos. */
    private fun rearDrums(d: CarDesign, year: Int?): Boolean {
        val y = year ?: d.styleYear
        return when (d.body) {
            BodyStyle.MOTO, BodyStyle.COUPE -> false
            BodyStyle.PICKUP -> true
            BodyStyle.VAN -> d.lengthM < 4.6f || y < 2002
            else -> when (size(d)) { Size.SMALL -> true; Size.MEDIUM -> y < 2000 || d.lengthM < 4.1f; Size.LARGE -> y < 1992; Size.XL -> y < 1985 }
        }
    }

    fun brakes(d: CarDesign, brand: String?, year: Int?, fuel: String?): List<Triple<String, String, String?>> {
        val y = year ?: d.styleYear; val regen = isElectric(fuel) || fuel?.startsWith("Híbrido") == true
        val s = size(d); val drums = rearDrums(d, year); val limit = "la grabada en el disco (MIN TH)"
        if (d.body == BodyStyle.MOTO) return listOf(
            Triple("brake_front", "Delante", "Disco"), Triple("brake_rear", "Detrás", if (y < 1995) "Disco o tambor" else "Disco"),
            Triple("brake_pads_min", "Grosor mínimo de pastilla", "1,5–2 mm de forro"), Triple("brake_disc_min", "Grosor mínimo del disco", limit),
            Triple("brake_aids", "Ayudas a la frenada", if (y >= 2017) "ABS (o CBS hasta 125 cc)" else null)
        )
        return listOf(
            Triple("brake_front", "Delante", if (y < 1988 && s == Size.SMALL) "Discos macizos" else "Discos ventilados"),
            Triple("brake_rear", "Detrás", if (drums) "Tambores" else if (s == Size.XL) "Discos ventilados o macizos" else "Discos macizos"),
            Triple("brake_disc_size", "Diámetro de los discos delanteros", when (s) { Size.SMALL -> "240–260 mm"; Size.MEDIUM -> "256–288 mm"; Size.LARGE -> "288–320 mm"; Size.XL -> "300–350 mm" }),
            Triple("brake_pads_front", "Pastillas delanteras", if (regen) "cada 60.000–100.000 km (frena también el motor eléctrico)" else "cada 30.000–50.000 km"),
            Triple("brake_pads_rear", if (drums) "Zapatas traseras" else "Pastillas traseras", if (drums) "cada 80.000–120.000 km" else if (regen) "cada 80.000–120.000 km" else "cada 50.000–70.000 km"),
            Triple("brake_pads_min", "Grosor mínimo de pastilla", "3 mm de forro"),
            Triple("brake_discs", "Discos", "cada dos juegos de pastillas"),
            Triple("brake_disc_min", "Grosor mínimo del disco", limit),
            Triple("brake_hand", "Freno de mano", if (y >= if (s == Size.LARGE || s == Size.XL || isElectric(fuel)) 2012 else 2019) "Eléctrico (modo taller para cambiar pastillas)" else "De palanca, por cable"),
            // ABS en todos los turismos nuevos desde 2004 y control de estabilidad desde 2014
            Triple("brake_aids", "Ayudas a la frenada", if (y >= 2014) "ABS y control de estabilidad (ESP)" else if (y >= 2004) "ABS" else null)
        )
    }

    /** Par de apriete de las ruedas (Nm). Solo en turismos: en furgonetas, todoterrenos y motos cambia demasiado. */
    private fun wheelTorque(d: CarDesign, brand: String?, year: Int?): String? = if (d.body in setOf(BodyStyle.MOTO, BodyStyle.VAN, BodyStyle.PICKUP, BodyStyle.OFFROAD)) null else when (group(brand, year)) {
        Group.VAG -> "120 Nm"
        Group.BMW -> "120–140 Nm"
        Group.MERCEDES -> "110–150 Nm"
        Group.RENAULT, Group.NISSAN -> "105–115 Nm"
        Group.PSA -> "90–115 Nm"
        Group.OPEL_GM -> "110–140 Nm"
        Group.FORD -> "110–135 Nm"
        Group.TOYOTA -> "103 Nm"
        Group.HONDA -> "108 Nm"
        Group.HYUNDAI_KIA -> "88–127 Nm"
        else -> null
    }

    /** Ficha completa del vehículo, con las correcciones del usuario aplicadas. */
    fun sheetFor(v: Vehicle): List<SpecSection> {
        val year = v.modelYear
        val d = CarDesigns.designFor(v.brand, v.model, year)
        val fuel = v.fuelType
        val ov = VehicleSpecs.parse(v.specsJson).overrides
        fun item(key: String, label: String, ref: String?): SpecItem? {
            val custom = ov[key]?.takeIf { it.isNotBlank() }
            val value = custom ?: ref ?: return null
            return SpecItem(key, label, value, custom != null)
        }
        fun items(all: List<Triple<String, String, String?>>) = all.mapNotNull { (k, l, r) -> item(k, l, r) }
        fun bar(x: Double) = String.format(Locale.US, "%.1f bar", x)
        val (normal, loaded) = tirePressure(d, fuel)
        val moto = d.body == BodyStyle.MOTO
        val burns = !isElectric(fuel)
        // En motos el aceite baña también el embrague: exige norma JASO MA/MA2, no la de un coche
        val oil = if (moto && burns) "10W-40 / 15W-50 · JASO MA2" else engineOil(v.brand, year, fuel)
        return listOf(
            SpecSection("Neumáticos", listOfNotNull(
                item("tire_size", "Medida habitual", tireSize(d)),
                item("tire_front", "Presión delante", bar(normal.first)),
                item("tire_rear", "Presión detrás", bar(normal.second)),
                item("tire_loaded", "A plena carga (del./tras.)", "${bar(loaded.first)} / ${bar(loaded.second)}"),
                item("tire_tread", "Dibujo mínimo legal", if (moto) null else "1,6 mm (mejor cambiar a 3 mm)"),
                item("wheel_torque", "Par de apriete de las ruedas", wheelTorque(d, v.brand, year))
            )),
            SpecSection("Luces", items(lights(d, v.brand, year, fuel))),
            SpecSection("Frenos", items(brakes(d, v.brand, year, fuel)) + listOfNotNull(
                item("brake_fluid", "Líquido de frenos", brakeFluid(v.brand)),
                item("brake_interval", "Cambio del líquido de frenos", "cada 2 años")
            )),
            SpecSection("Motor", listOfNotNull(
                item("oil", "Aceite", oil),
                item("oil_capacity", "Cantidad con filtro", oilCapacity(d, fuel)?.takeUnless { moto }?.let { String.format(Locale.US, "%.1f L", it) }),
                item("oil_interval", "Cambio de aceite", if (oil == null) null else if (moto) "según manual (o 1 año)" else if (oil.startsWith("0W-20") || oil.contains("Longlife") || oil.contains("504")) "cada 15.000–30.000 km o 1–2 años (según indicador)" else "cada 15.000 km o 1 año"),
                item("spark", "Bujías", if (moto) null else if (fuel == "Gasolina" || fuel == "Híbrido" || fuel == "GLP") "cada 60.000 km o 4 años" else null),
                item("timing", "Distribución", if (moto || !burns) null else "correa: 100.000–180.000 km o 6–10 años; cadena: sin cambio fijo"),
                item("air_filter", "Filtro de aire", if (burns) "cada 30.000 km o 2 años" else null),
                item("fuel_filter", "Filtro de combustible", if (isDiesel(fuel)) "cada 60.000 km" else null),
                item("adblue", "AdBlue", if (isDiesel(fuel) && (year ?: 2018) >= 2016) "Sí · depósito de ~12–20 L" else null),
                item("tank", "Depósito de combustible", fuelTank(d, fuel)),
                item("reducer", "Aceite del reductor", if (isElectric(fuel)) "según fabricante (larga duración)" else null)
            )),
            SpecSection("Líquidos y clima", listOfNotNull(
                item("coolant", "Refrigerante", coolant(v.brand, year)),
                item("washer", "Limpiaparabrisas", if (moto) null else "líquido con anticongelante en invierno"),
                item("wipers", "Escobillas", if (moto) null else "cada año o cuando dejen marcas"),
                item("cabin_filter", "Filtro del habitáculo", if (moto || (year ?: d.styleYear) < 1998) null else "cada 15.000 km o 1 año"),
                // R1234yf obligatorio en turismos nuevos desde 2017; el R134a sustituyó al R12 hacia 1994
                item("ac_gas", "Gas del aire acondicionado", if (moto) null else (year ?: d.styleYear).let { if (it >= 2017) "R1234yf" else if (it >= 2013) "R134a o R1234yf (míralo en la etiqueta del capó)" else if (it >= 1995) "R134a" else null })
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

