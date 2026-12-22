package com.carlosalarcongu.nextdrive.ui

/** Tipo de carrocería: decide qué silueta se proyecta en el holograma. */
enum class BodyStyle(val label: String) {
    MICRO("Urbano"), HATCHBACK("Compacto"), SEDAN("Berlina"), ESTATE("Familiar"),
    SUV("SUV"), OFFROAD("Todoterreno"), COUPE("Coupé"), CONVERTIBLE("Descapotable"),
    MPV("Monovolumen"), VAN("Furgoneta"), PICKUP("Pick-up"), MOTO("Moto")
}

data class CatalogModel(val name: String, val body: BodyStyle)

private fun m(name: String, body: BodyStyle) = CatalogModel(name, body)

/**
 * Los 10 modelos más típicos de cada marca (actuales e históricos muy extendidos), con su
 * carrocería. Las marcas que no han fabricado 10 modelos tienen solo los reales.
 */
object CarCatalog {
    val brands: Map<String, List<CatalogModel>> = linkedMapOf(
        "Abarth" to listOf(
            m("500", HB), m("595", HB), m("695", HB), m("500C", CV), m("124 Spider", CV),
            m("Grande Punto", HB), m("Punto Evo", HB), m("500e", HB), m("600e", SUV), m("695 Biposto", HB)
        ),
        "Alfa Romeo" to listOf(
            m("Giulia", SD), m("Stelvio", SUV), m("Tonale", SUV), m("Junior", SUV), m("Giulietta", HB),
            m("MiTo", HB), m("159", SD), m("147", HB), m("Brera", CP), m("4C", CP)
        ),
        "Aston Martin" to listOf(
            m("DB5", CP), m("DB7", CP), m("DB9", CP), m("DB11", CP), m("DB12", CP),
            m("Vantage", CP), m("DBS", CP), m("Vanquish", CP), m("Rapide", SD), m("DBX", SUV)
        ),
        "Audi" to listOf(
            m("A1", HB), m("A3", HB), m("A4", SD), m("A5", CP), m("A6", SD),
            m("Q2", SUV), m("Q3", SUV), m("Q5", SUV), m("Q7", SUV), m("TT", CP)
        ),
        "BMW" to listOf(
            m("Serie 1", HB), m("Serie 2", CP), m("Serie 3", SD), m("Serie 4", CP), m("Serie 5", SD),
            m("X1", SUV), m("X3", SUV), m("X5", SUV), m("i4", SD), m("Z4", CV)
        ),
        "BYD" to listOf(
            m("Atto 3", SUV), m("Atto 2", SUV), m("Dolphin", HB), m("Dolphin Surf", MICRO), m("Seal", SD),
            m("Seal U", SUV), m("Seal 6", ES), m("Sealion 7", SUV), m("Han", SD), m("Tang", SUV)
        ),
        "Citroën" to listOf(
            m("C1", MICRO), m("C3", HB), m("C3 Aircross", SUV), m("C4", HB), m("C4 X", SD),
            m("C5 Aircross", SUV), m("Berlingo", MPV), m("Xsara Picasso", MPV), m("Saxo", HB), m("C-Elysée", SD)
        ),
        "Cupra" to listOf(
            m("Formentor", SUV), m("Formentor VZ5", SUV), m("Born", HB), m("Leon", HB), m("Leon Sportstourer", ES),
            m("Ateca", SUV), m("Tavascan", SUV), m("Terramar", SUV), m("Raval", HB)
        ),
        "Dacia" to listOf(
            m("Sandero", HB), m("Sandero Stepway", HB), m("Duster", SUV), m("Bigster", SUV), m("Logan", SD),
            m("Logan MCV", ES), m("Jogger", MPV), m("Lodgy", MPV), m("Spring", MICRO), m("Dokker", VAN)
        ),
        "DS Automobiles" to listOf(
            m("DS 3", SUV), m("DS 3 Cabrio", CV), m("DS 4", HB), m("DS 4 Crossback", HB), m("DS 5", HB),
            m("DS 7", SUV), m("DS 9", SD), m("DS N°8", SD)
        ),
        "Ferrari" to listOf(
            m("296 GTB", CP), m("Roma", CP), m("Purosangue", SUV), m("SF90 Stradale", CP), m("812 Superfast", CP),
            m("F8 Tributo", CP), m("Portofino", CV), m("488 GTB", CP), m("458 Italia", CP), m("F40", CP)
        ),
        "Fiat" to listOf(
            m("500", MICRO), m("Panda", MICRO), m("Grande Panda", HB), m("Punto", HB), m("Tipo", SD),
            m("500X", SUV), m("600", SUV), m("500L", MPV), m("Multipla", MPV), m("Doblò", VAN)
        ),
        "Ford" to listOf(
            m("Fiesta", HB), m("Focus", HB), m("Puma", SUV), m("Kuga", SUV), m("Mondeo", SD),
            m("Mustang", CP), m("Mustang Mach-E", SUV), m("Explorer", SUV), m("Ranger", PU), m("Transit Custom", VAN)
        ),
        "Honda" to listOf(
            m("Civic", HB), m("Jazz", HB), m("CR-V", SUV), m("HR-V", SUV), m("ZR-V", SUV),
            m("Accord", SD), m("e:Ny1", SUV), m("Honda e", MICRO), m("NSX", CP), m("S2000", CV)
        ),
        "Hyundai" to listOf(
            m("i10", MICRO), m("i20", HB), m("i30", HB), m("Getz", HB), m("Bayon", SUV),
            m("Kona", SUV), m("Tucson", SUV), m("Santa Fe", SUV), m("IONIQ 5", SUV), m("IONIQ 6", SD)
        ),
        "Jaguar" to listOf(
            m("XE", SD), m("XF", SD), m("XJ", SD), m("X-Type", SD), m("S-Type", SD),
            m("F-TYPE", CP), m("XK", CP), m("E-PACE", SUV), m("F-PACE", SUV), m("I-PACE", SUV)
        ),
        "Jeep" to listOf(
            m("Renegade", SUV), m("Compass", SUV), m("Avenger", SUV), m("Cherokee", SUV), m("Grand Cherokee", SUV),
            m("Wrangler", OFF), m("Gladiator", PU), m("Patriot", SUV), m("Commander", SUV), m("Wagoneer", SUV)
        ),
        "Kia" to listOf(
            m("Picanto", MICRO), m("Rio", HB), m("Ceed", HB), m("XCeed", SUV), m("Stonic", SUV),
            m("Niro", SUV), m("Sportage", SUV), m("Sorento", SUV), m("EV3", SUV), m("EV6", SUV)
        ),
        "Land Rover" to listOf(
            m("Defender 90", OFF), m("Defender 110", OFF), m("Discovery", SUV), m("Discovery Sport", SUV), m("Freelander", SUV),
            m("Range Rover", SUV), m("Range Rover Sport", SUV), m("Range Rover Velar", SUV), m("Range Rover Evoque", SUV), m("Series III", OFF)
        ),
        "Lexus" to listOf(
            m("CT", HB), m("IS", SD), m("ES", SD), m("LS", SD), m("LBX", SUV),
            m("UX", SUV), m("NX", SUV), m("RX", SUV), m("RZ", SUV), m("LC", CP)
        ),
        "Maserati" to listOf(
            m("Ghibli", SD), m("Quattroporte", SD), m("Levante", SUV), m("Grecale", SUV), m("MC20", CP),
            m("GranTurismo", CP), m("GranCabrio", CV), m("3200 GT", CP), m("Spyder", CV), m("Biturbo", CP)
        ),
        "Mazda" to listOf(
            m("Mazda2", HB), m("Mazda3", HB), m("Mazda6", SD), m("CX-3", SUV), m("CX-30", SUV),
            m("CX-5", SUV), m("CX-60", SUV), m("MX-30", SUV), m("MX-5", CV), m("RX-8", CP)
        ),
        "Mercedes-Benz" to listOf(
            m("Clase A", HB), m("Clase B", MPV), m("Clase C", SD), m("Clase E", SD), m("Clase S", SD),
            m("Clase CLA", SD), m("Clase GLA", SUV), m("Clase GLC", SUV), m("Clase GLE", SUV), m("Clase G", OFF)
        ),
        "MG" to listOf(
            m("MG3", HB), m("MG4", HB), m("MG5", ES), m("ZS", SUV), m("HS", SUV),
            m("EHS", SUV), m("Marvel R", SUV), m("Cyberster", CV), m("MGB", CV), m("MG TF", CV)
        ),
        "MINI" to listOf(
            m("Cooper", MICRO), m("Cooper 5 puertas", HB), m("John Cooper Works", MICRO), m("Cabrio", CV), m("Roadster", CV),
            m("Coupé", CP), m("Clubman", ES), m("Countryman", SUV), m("Paceman", SUV), m("Aceman", SUV)
        ),
        "Mitsubishi" to listOf(
            m("Space Star", MICRO), m("i-MiEV", MICRO), m("Colt", HB), m("Lancer", SD), m("Lancer Evolution", SD),
            m("ASX", SUV), m("Eclipse Cross", SUV), m("Outlander", SUV), m("Pajero", OFF), m("L200", PU)
        ),
        "Nissan" to listOf(
            m("Micra", HB), m("Note", HB), m("Leaf", HB), m("Almera", SD), m("Juke", SUV),
            m("Qashqai", SUV), m("X-Trail", SUV), m("Ariya", SUV), m("Navara", PU), m("370Z", CP)
        ),
        "Opel" to listOf(
            m("Corsa", HB), m("Astra", HB), m("Insignia", SD), m("Vectra", SD), m("Mokka", SUV),
            m("Crossland", SUV), m("Grandland", SUV), m("Zafira", MPV), m("Meriva", MPV), m("Combo", VAN)
        ),
        "Peugeot" to listOf(
            m("108", MICRO), m("206", HB), m("208", HB), m("308", HB), m("408", SD),
            m("508", SD), m("2008", SUV), m("3008", SUV), m("5008", SUV), m("Rifter", MPV)
        ),
        "Polestar" to listOf(
            m("Polestar 1", CP), m("Polestar 2", SD), m("Polestar 3", SUV), m("Polestar 4", SUV), m("Polestar 5", SD)
        ),
        "Porsche" to listOf(
            m("911", CP), m("Boxster", CV), m("Cayman", CP), m("Cayenne", SUV), m("Macan", SUV),
            m("Panamera", SD), m("Taycan", SD), m("944", CP), m("928", CP), m("Carrera GT", CV)
        ),
        "Renault" to listOf(
            m("Twingo", MICRO), m("Clio", HB), m("Megane", HB), m("Zoe", HB), m("Captur", SUV),
            m("Arkana", SUV), m("Austral", SUV), m("Kadjar", SUV), m("Scénic", MPV), m("Kangoo", VAN)
        ),
        "SEAT" to listOf(
            m("Mii", MICRO), m("Ibiza", HB), m("Leon", HB), m("Toledo", SD), m("Córdoba", SD),
            m("Arona", SUV), m("Ateca", SUV), m("Tarraco", SUV), m("Altea", MPV), m("Alhambra", MPV)
        ),
        "Skoda" to listOf(
            m("Citigo", MICRO), m("Fabia", HB), m("Scala", HB), m("Octavia", SD), m("Superb", SD),
            m("Kamiq", SUV), m("Karoq", SUV), m("Kodiaq", SUV), m("Enyaq", SUV), m("Elroq", SUV)
        ),
        "Smart" to listOf(
            m("Fortwo", MICRO), m("Forfour", MICRO), m("Roadster", CV), m("Crossblade", CV),
            m("#1", SUV), m("#3", SUV), m("#5", SUV)
        ),
        "Subaru" to listOf(
            m("Impreza", HB), m("WRX", SD), m("Legacy", SD), m("Outback", ES), m("Levorg", ES),
            m("XV", SUV), m("Crosstrek", SUV), m("Forester", SUV), m("Solterra", SUV), m("BRZ", CP)
        ),
        "Suzuki" to listOf(
            m("Alto", MICRO), m("Ignis", MICRO), m("Swift", HB), m("Baleno", HB), m("Swace", ES),
            m("Vitara", SUV), m("S-Cross", SUV), m("SX4", SUV), m("Across", SUV), m("Jimny", OFF)
        ),
        "Tesla" to listOf(
            m("Model S", SD), m("Model 3", SD), m("Model X", SUV), m("Model Y", SUV), m("Roadster", CV), m("Cybertruck", PU)
        ),
        "Toyota" to listOf(
            m("Aygo X", MICRO), m("Yaris", HB), m("Corolla", HB), m("Prius", HB), m("Yaris Cross", SUV),
            m("C-HR", SUV), m("RAV4", SUV), m("Land Cruiser", OFF), m("Hilux", PU), m("Supra", CP)
        ),
        "Volkswagen" to listOf(
            m("Polo", HB), m("Golf", HB), m("ID.3", HB), m("Passat", SD), m("T-Cross", SUV),
            m("T-Roc", SUV), m("Tiguan", SUV), m("ID.4", SUV), m("Touran", MPV), m("Transporter", VAN)
        ),
        "Volvo" to listOf(
            m("V40", HB), m("S60", SD), m("S90", SD), m("V60", ES), m("V90", ES),
            m("240", ES), m("EX30", SUV), m("XC40", SUV), m("XC60", SUV), m("XC90", SUV)
        )
    )

    /** Más modelos allá de los 10 típicos: clásicos extendidos, el resto de la gama Mercedes y las motos KTM. */
    val more: Map<String, List<CatalogModel>> = linkedMapOf(
        "KTM" to listOf(
            m("125 Duke", MOTO), m("390 Duke", MOTO), m("690 Duke", MOTO), m("790 Duke", MOTO), m("890 Duke", MOTO),
            m("1290 Super Duke R", MOTO), m("RC 125", MOTO), m("RC 390", MOTO), m("390 Adventure", MOTO), m("890 Adventure", MOTO)
        ),
        "Toyota" to listOf(
            m("Prius+", MPV), m("Auris", HB), m("Corolla Sedan", SD), m("Aygo", MICRO), m("Land Cruiser 300", OFF), m("Land Cruiser 250", OFF),
            m("GR Supra", CP), m("Avensis", SD), m("Camry", SD), m("Celica", CP), m("iQ", MICRO), m("MR2", CP), m("bZ4X", SUV), m("GR86", CP)
        ),
        "Audi" to listOf(
            m("A2", HB), m("A8", SD), m("R8", CP), m("TT Roadster", CV), m("Q8", SUV), m("e-tron", SUV), m("e-tron GT", SD), m("Q4 e-tron", SUV),
            m("Q4", SUV), m("TT Coupé", CP), m("A7", HB), m("80", SD), m("100", SD), m("Quattro", CP), m("Ur-Quattro", CP), m("Q6 e-tron", SUV),
            m("Q6", SUV)
        ),
        "Volkswagen" to listOf(
            m("Scirocco", CP), m("Sharan", MPV), m("Amarok", PU), m("ID.7", SD), m("ID. Buzz", VAN), m("Taigo", SUV), m("Touareg", SUV),
            m("Beetle", HB), m("Escarabajo", HB), m("New Beetle", HB), m("Arteon", SD), m("Up!", MICRO)
        ),
        "Peugeot" to listOf(
            m("307", HB), m("206 SD", SD), m("207", HB), m("407", SD), m("205", HB), m("107", MICRO), m("RCZ", CP), m("306", HB)
        ),
        "Renault" to listOf(
            m("5", HB), m("Laguna", HB), m("Grand Scénic", MPV), m("Scénic E-Tech", SUV), m("Koleos", SUV), m("Espace", MPV), m("Talisman", SD),
            m("4", HB), m("R4", HB), m("4L", HB), m("Mégane E-Tech", HB), m("Modus", MPV)
        ),
        "Mercedes-Benz" to listOf(
            m("190", SD), m("190 SL", CV), m("560 SEC", CP), m("Clase CLS", SD), m("Clase CLK", CP), m("Clase CL", CP), m("Clase GLB", SUV), m("Clase GLK", SUV),
            m("Clase GL", SUV), m("Clase GLS", SUV), m("Clase M", SUV), m("Clase R", MPV), m("Clase SL", CV), m("Clase SLK", CV),
            m("Clase V", VAN), m("Clase X", PU), m("Vito", VAN), m("Viano", VAN), m("300 SL", CP), m("SLS AMG", CP), m("AMG GT", CP),
            m("EQA", SUV), m("EQB", SUV), m("EQC", SUV), m("EQE", SD), m("EQS", SD), m("Citan", VAN), m("Sprinter", VAN), m("Clase G 4x4", OFF),
            m("G 500 4x4", OFF), m("SLR McLaren", CP), m("SLR", CP), m("Vaneo", MPV), m("W123", SD), m("200 D", SD), m("230 E", SD),
            m("240 D", SD), m("280 E", SD), m("300 D", SD), m("W115", SD), m("W114", SD), m("220 D", SD), m("CLE", CP), m("Clase CLE", CP),
            m("AMG ONE", CP), m("230 SL", CV), m("250 SL", CV), m("280 SL", CV), m("W113", CV), m("EQE SUV", SUV), m("EQS SUV", SUV),
            m("W116", SD), m("280 SE", SD), m("350 SE", SD), m("450 SE", SD), m("450 SEL", SD)
        ),
        "Alfa Romeo" to listOf(
            m("156", SD), m("GT", CP), m("166", SD), m("8C Competizione", CP), m("8C", CP)
        ),
        "Aston Martin" to listOf(
            m("DBS Superleggera", CP), m("Virage", CP), m("DB4", CP)
        ),
        "BMW" to listOf(
            m("X6", SUV), m("iX", SUV), m("Serie 7", SD), m("Z3", CV), m("Serie 8", CP)
        ),
        "BYD" to listOf(
            m("Seagull", MICRO), m("Song Plus", SUV), m("E6", MPV), m("F3", SD), m("Shark", PU), m("Qin", SD), m("Qin Plus", SD)
        ),
        "Citroën" to listOf(
            m("C5", SD), m("C6", SD), m("Xsara", HB), m("C4 Cactus", SUV), m("C4 Picasso", MPV), m("C4 SpaceTourer", MPV), m("C2", HB),
            m("2CV", MICRO), m("AX", HB), m("Ami", MICRO)
        ),
        "Dacia" to listOf(
            m("1300", SD), m("Solenza", HB), m("SuperNova", HB)
        ),
        "DS Automobiles" to listOf(
            m("DS 3 Crossback", HB), m("DS 7 Crossback", SUV), m("DS 8", SD), m("DS 6", SUV), m("DS 5LS", SD), m("DS 19", SD), m("DS 20", SD),
            m("DS 21", SD), m("DS 23", SD), m("ID 19", SD), m("DS3", HB)
        ),
        "Ferrari" to listOf(
            m("296", CP), m("SF90", CP), m("812", CP), m("F8", CP), m("488", CP), m("488 Spider", CP), m("458", CP), m("458 Spider", CP),
            m("California", CV), m("F430", CP), m("Testarossa", CP), m("LaFerrari", CP)
        ),
        "Fiat" to listOf(
            m("500e", HB), m("Bravo", HB), m("Stilo", HB), m("Seicento", MICRO), m("124 Spider", CV), m("131", SD), m("Grande Punto", HB),
            m("Uno", HB)
        ),
        "Ford" to listOf(
            m("Ka", MICRO), m("EcoSport", SUV), m("C-Max", MPV), m("S-Max", MPV)
        ),
        "Honda" to listOf(
            m("Insight", HB), m("CR-Z", CP), m("Prelude", CP)
        ),
        "Hyundai" to listOf(
            m("IONIQ", HB), m("ix20", MPV), m("Accent", SD), m("Coupé", CP), m("Tiburon", CP)
        ),
        "Jaguar" to listOf(
            m("E-Type", CP), m("XJS", CP), m("XJ220", CP)
        ),
        "Jeep" to listOf(
            m("Grand Wagoneer", SUV), m("Liberty", SUV), m("CJ-2A", OFF), m("CJ", OFF)
        ),
        "Kia" to listOf(
            m("EV9", SUV), m("Soul", HB), m("Stinger", SD), m("Venga", MPV), m("Carens", MPV), m("K5", SD)
        ),
        "Land Rover" to listOf(
            m("Defender", OFF), m("Freelander 2", SUV), m("Series I", OFF)
        ),
        "Lexus" to listOf(
            m("GS", SD), m("RC", CP), m("LFA", CP), m("GX", SUV)
        ),
        "Maserati" to listOf(
            m("Coupé", CP), m("4200 GT", CP), m("MC12", CP), m("Bora", CP), m("Merak", CP)
        ),
        "Mazda" to listOf(
            m("CX-80", SUV), m("CX-7", SUV), m("RX-7", CP), m("Mazda5", MPV), m("626", SD)
        ),
        "MG" to listOf(
            m("MG F", CV), m("TF", CV), m("MGA", CV), m("Midget", CV), m("ZR", HB), m("MG6", SD)
        ),
        "MINI" to listOf(
            m("Mini", MICRO), m("Mini Classic", MICRO)
        ),
        "Mitsubishi" to listOf(
            m("Mirage", MICRO), m("Montero", OFF), m("Triton", PU), m("Eclipse", CP), m("3000GT", CP), m("Carisma", SD), m("Galant", SD)
        ),
        "Nissan" to listOf(
            m("350Z", CP), m("GT-R", CP), m("Primera", SD), m("Patrol", OFF), m("Pulsar", HB)
        ),
        "Opel" to listOf(
            m("Insignia Sports Tourer", ES), m("Adam", MICRO), m("Karl", MICRO), m("Tigra", CP), m("Antara", SUV), m("Agila", MICRO),
            m("Omega", SD)
        ),
        "Polestar" to listOf(
            m("Polestar 6", CV)
        ),
        "Porsche" to listOf(
            m("718 Boxster", CV), m("718 Spyder", CV), m("918 Spyder", CV), m("918", CV), m("356", CP)
        ),
        "SEAT" to listOf(
            m("Exeo", SD), m("Arosa", MICRO), m("Marbella", MICRO), m("600", MICRO), m("127", HB), m("124", SD), m("131", SD)
        ),
        "Skoda" to listOf(
            m("Yeti", SUV), m("Rapid", SD), m("Felicia", HB), m("Favorit", HB)
        ),
        "Subaru" to listOf(
            m("Ascent", SUV), m("SVX", CP), m("Justy", HB), m("Baja", PU)
        ),
        "Suzuki" to listOf(
            m("SX4 S-Cross", SUV), m("Splash", MICRO), m("Celerio", MICRO), m("Liana", SD), m("Kizashi", SD)
        ),
        "Volvo" to listOf(
            m("EX90", SUV), m("C70", CV), m("S40", SD), m("V70", ES), m("850", SD), m("S80", SD), m("V50", ES), m("P1800", CP)
        ),
        "Abarth" to listOf(
            m("595C", CV), m("131 Rally", CP), m("131 Abarth", CP), m("A112 Abarth", MICRO), m("A112", MICRO), m("205", CP)
        ),
        "Cupra" to listOf(
            m("Leon ST", ES)
        ),
        "Smart" to listOf(
            m("City-Coupé", MICRO), m("Fortwo Cabrio", CV)
        )
    )

    /** Fabricantes que solo hacen motos: aunque el modelo no esté en el catálogo, no es un coche. */
    private val motorcycleBrands = setOf(
        "ktm", "yamaha", "kawasaki", "ducati", "harley-davidson", "harley davidson", "triumph", "vespa", "piaggio", "aprilia", "royal enfield",
        "kymco", "sym", "husqvarna", "benelli", "moto guzzi", "mv agusta", "gasgas", "gas gas", "rieju", "derbi", "keeway", "indian", "cfmoto", "bmw motorrad"
    )

    private fun modelsOf(brand: String?): List<CatalogModel>? {
        val key = normalize(brand)
        val found = (brands.entries + more.entries).filter { normalize(it.key) == key }
        return if (found.isEmpty()) null else found.flatMap { it.value }
    }

    /** Nombres de modelos por marca, para las sugerencias del formulario. */
    val modelNames: Map<String, List<String>> =
        (brands.keys + more.keys).sortedBy { normalize(it) }.associateWith { b -> (brands[b].orEmpty() + more[b].orEmpty()).map { it.name } }

    /**
     * Carrocería de un vehículo: primero se busca en el catálogo (sin distinguir mayúsculas
     * ni acentos) y, si el modelo no está, se deduce por pistas en el nombre.
     */
    fun bodyStyleFor(brand: String?, model: String?): BodyStyle {
        val modelKey = normalize(model)
        if (modelKey.isEmpty()) return BodyStyle.HATCHBACK
        if (normalize(brand) in motorcycleBrands) return BodyStyle.MOTO
        val brandModels = modelsOf(brand)
        brandModels?.firstOrNull { normalize(it.name) == modelKey }?.let { return it.body }
        // Palabras que fijan la carrocería aunque el modelo base esté en el catálogo ("Astra Cabrio")
        val words = modelKey.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        strongKeyword(words)?.let { return it }
        // Coincidencia parcial dentro de la marca ("Golf GTI" -> Golf)
        brandModels?.filter { modelKey.startsWith(normalize(it.name)) }?.maxByOrNull { it.name.length }?.let { return it.body }
        return weakGuess(modelKey, words)
    }

    private fun strongKeyword(words: Set<String>): BodyStyle? = when {
        words.any { it in setOf("cabrio", "cabriolet", "spider", "spyder", "roadster", "descapotable", "convertible") } -> BodyStyle.CONVERTIBLE
        words.any { it in setOf("coupe") } -> BodyStyle.COUPE
        words.any { it in setOf("avant", "touring", "sportstourer", "familiar", "estate", "kombi", "sw", "break", "variant") } -> BodyStyle.ESTATE
        words.any { it in setOf("pickup", "pick") } -> BodyStyle.PICKUP
        else -> null
    }

    private fun weakGuess(key: String, words: Set<String>): BodyStyle = when {
        words.any { it in setOf("van", "furgon", "furgoneta", "transit", "sprinter", "vito", "kangoo", "partner", "berlingo", "caddy", "transporter") } -> BodyStyle.VAN
        words.any { it in setOf("hilux", "ranger", "navara", "amarok", "l200") } -> BodyStyle.PICKUP
        words.any { it in setOf("suv", "cross", "crossover") } -> BodyStyle.SUV
        Regex("^(x|q|gl|cx|xc|ex|eq)[0-9]").containsMatchIn(key) -> BodyStyle.SUV
        else -> BodyStyle.HATCHBACK
    }

    private fun normalize(s: String?): String =
        java.text.Normalizer.normalize(s.orEmpty().trim().lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
}

/** Abreviaturas internas para que el catálogo se lea en una línea por modelo. */
private val HB = BodyStyle.HATCHBACK
private val SD = BodyStyle.SEDAN
private val ES = BodyStyle.ESTATE
private val SUV = BodyStyle.SUV
private val OFF = BodyStyle.OFFROAD
private val CP = BodyStyle.COUPE
private val CV = BodyStyle.CONVERTIBLE
private val MPV = BodyStyle.MPV
private val VAN = BodyStyle.VAN
private val PU = BodyStyle.PICKUP
private val MICRO = BodyStyle.MICRO
private val MOTO = BodyStyle.MOTO
