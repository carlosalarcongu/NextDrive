package com.carlosalarcongu.nextdrive.ui

import java.text.Normalizer
import java.util.Calendar
import kotlin.math.abs

/**
 * Lo que se ha podido leer de un ticket. Los campos ausentes son null.
 * [consistent] = true cuando litros × precio cuadra con el total (con margen de redondeo),
 * que es la prueba de que la lectura es fiable.
 */
data class ReceiptData(
    val total: Double? = null,
    val liters: Double? = null,
    val pricePerLiter: Double? = null,
    val dateMillis: Long? = null,
    val station: String? = null,
    val fuelProduct: String? = null,
    val fuelType: String? = null,
    val consistent: Boolean = false,
    val derivedField: String? = null
) {
    /** Recarga eléctrica: [liters] son kWh y [pricePerLiter] el precio del kWh. */
    val isCharge: Boolean get() = fuelType == ELECTRIC
    val isFuelReceipt: Boolean get() = liters != null || pricePerLiter != null || fuelProduct != null
    val foundCount: Int get() = listOf(total, liters, pricePerLiter, dateMillis, station).count { it != null }
    val isEmpty: Boolean get() = total == null && liters == null && pricePerLiter == null && dateMillis == null

    companion object { const val ELECTRIC = "Eléctrico" }
}

/**
 * Interpreta el texto reconocido de un ticket (gasolinera o taller) en español.
 * Recibe las filas ya reconstruidas (etiqueta y valor en la misma fila cuando el OCR
 * los separa) y es tolerante con los errores típicos del OCR: comas por puntos,
 * "O" por "0", espacios dentro de los números, símbolos del euro pegados.
 */
object ReceiptParser {

    private val brands = listOf(
        "REPSOL", "CEPSA", "MOEVE", "GALP", "SHELL", "PETRONOR", "BALLENOIL", "PLENOIL", "PETROPRIX",
        "CARREFOUR", "ALCAMPO", "EROSKI", "AVIA", "DISA", "MEROIL", "Q8", "ESSO", "TOTALENERGIES", "TOTAL ENERGIES",
        "CAMPSA", "PETROCAT", "BONAREA", "BON PREU", "COSTCO", "E.LECLERC", "LECLERC", "TAMOIL", "AGIP", "ENI",
        "VALCARCE", "GASEXPRESS", "NATURGY", "ZOLOIL", "IBERDOAN", "BP",
        "IBERDROLA", "ENDESA X", "ENDESA", "WENEA", "ZUNDER", "IONITY", "EASYCHARGER", "ACCIONA", "TESLA", "POWERDOT", "ELECTRA"
    )

    private val totalWords = listOf("TOTAL", "IMPORTE", "A PAGAR", "PAGADO", "PAGO", "TARJETA", "VISA", "MASTERCARD", "CREDITO", "DEBITO", "EUROS", "EUR")
    private val notTotalWords = listOf("SUBTOTAL", "BASE", "IVA", "I.V.A", "CUOTA", "IMPUESTO", "ENTREGADO", "CAMBIO", "DEVOLUCION", "AHORRO", "DESCUENTO", "PUNTOS", "SALDO", "IMP.")
    private val literWords = listOf("LITROS", "LITRO", "LTS", "LTRS", "LT.", "VOLUMEN", "CANTIDAD", "CANT.", "UDS")
    private val priceWords = listOf("PRECIO", "P.U", "PU.", "PVP", "P/L", "€/L", "EUR/L", "E/L", "/LITRO", "/L ", "/LT")

    private val amountRegex = Regex("""(?<![\d.,])(\d{1,4})(?:\s?[.,]\s?)(\d{2,3})(?![\d.,])""")
    private val dateRegex = Regex("""(?<!\d)(\d{1,2})\s?[/\-.]\s?(\d{1,2})\s?[/\-.]\s?(\d{4}|\d{2})(?!\d)""")
    private val isoDateRegex = Regex("""(?<!\d)(\d{4})-(\d{2})-(\d{2})(?!\d)""")
    private val timeRegex = Regex("""(?<!\d)([01]?\d|2[0-3])[:h.]([0-5]\d)(?::[0-5]\d)?(?!\d)""")
    private val litersSuffixRegex = Regex("""(\d{1,3}[.,]\d{2,3})\s?(?:L|LT|LTS|LITROS)\b""")

    /** Resultado vacío si el texto no parece un ticket. [now] para descartar fechas futuras. */
    fun parse(rows: List<String>, now: Long = System.currentTimeMillis()): ReceiptData {
        val clean = rows.map { normalize(it) }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return ReceiptData()

        val date = findDate(clean, now)
        val station = findStation(clean)
        if (clean.any { "KWH" in it }) return parseCharge(clean, date, station)
        val (product, fuelType) = findFuel(clean)

        val literCandidates = findLiters(clean)
        val priceCandidates = findPrices(clean)
        // Un importe que ya es litros o precio no puede ser el total (salvo que esté etiquetado como tal)
        val totalCandidates = findTotals(clean, exclude = (literCandidates + priceCandidates).toSet())

        // Busca la combinación litros × precio ≈ total entre los candidatos (cuadre de ticket)
        for (t in totalCandidates) for (l in literCandidates) for (p in priceCandidates) {
            if (matches(l, p, t)) return ReceiptData(t, l, p, date, station, product, fuelType, consistent = true)
        }
        val t = totalCandidates.firstOrNull()
        val l = literCandidates.firstOrNull()
        val p = priceCandidates.firstOrNull()
        // Con dos de los tres datos se calcula el tercero
        return when {
            t != null && l != null && p == null -> ReceiptData(t, l, round(t / l, 3).takeIf { it in PRICE_RANGE }, date, station, product, fuelType, derivedField = "precio")
            t != null && p != null && l == null -> ReceiptData(t, round(t / p, 2).takeIf { it in LITER_RANGE }, p, date, station, product, fuelType, derivedField = "litros")
            t == null && l != null && p != null -> ReceiptData(round(l * p, 2), l, p, date, station, product, fuelType, derivedField = "total")
            // Total sin cuadre: si además hay litros o precio que no encajan, el total manda
            else -> ReceiptData(t, if (t != null && p != null) null else l, p, date, station, product, fuelType)
        }
    }

    private val kwhRegex = Regex("""(?<![\d.,/])(\d{1,3}(?:[.,]\d{1,3})?)\s?KWH\b""")
    private val kwhPriceRegex = Regex("""(?<![\d.,])(\d[.,]\d{2,4})\s?(?:€|EUR|EUROS|E)?\s?/\s?KWH\b|(?:€|EUR)\s?/\s?KWH\D{0,3}(\d[.,]\d{2,4})""")

    /** Recibo de un punto de recarga: energía en kWh, precio del kWh y total. */
    private fun parseCharge(rows: List<String>, date: Long?, station: String?): ReceiptData {
        val energy = rows.flatMap { r -> kwhRegex.findAll(r).mapNotNull { toNumber(it.groupValues[1]) } }.filter { it in 0.1..400.0 }.distinct()
        val prices = (rows.flatMap { r -> kwhPriceRegex.findAll(r).mapNotNull { m -> toNumber(m.groupValues[1].ifEmpty { m.groupValues[2] }) } } +
            rows.filter { r -> priceWords.any { r.contains(it) } }.flatMap { r -> numbersIn(r).map { it.value } }).filter { it in 0.03..1.5 }.distinct()
        val totals = findTotals(rows, exclude = (energy + prices).toSet())
        for (t in totals) for (k in energy) for (p in prices) if (matches(k, p, t)) return ReceiptData(t, k, p, date, station, null, ReceiptData.ELECTRIC, consistent = true)
        val t = totals.firstOrNull(); val k = energy.firstOrNull(); val p = prices.firstOrNull()
        return when {
            t != null && k != null && p == null -> ReceiptData(t, k, round(t / k, 3).takeIf { it in 0.03..1.5 }, date, station, null, ReceiptData.ELECTRIC, derivedField = "precio")
            t == null && k != null && p != null -> ReceiptData(round(k * p, 2), k, p, date, station, null, ReceiptData.ELECTRIC, derivedField = "total")
            // Puede haber cuota de conexión o tiempo de ocupación: kWh × precio no llega al total y no pasa nada
            else -> ReceiptData(t, k, p, date, station, null, ReceiptData.ELECTRIC)
        }
    }

    fun parseText(text: String, now: Long = System.currentTimeMillis()): ReceiptData = parse(text.lines(), now)

    // ------------------------------------------------------------------ campos

    private val PRICE_RANGE = 0.5..3.5
    private val LITER_RANGE = 1.0..250.0

    private fun matches(l: Double, p: Double, t: Double): Boolean {
        val expected = l * p
        return abs(expected - t) <= maxOf(0.02, t * 0.012)
    }

    private fun findLiters(rows: List<String>): List<Double> {
        val out = mutableListOf<Double>()
        rows.forEachIndexed { i, row ->
            litersSuffixRegex.findAll(row).forEach { m -> toNumber(m.groupValues[1])?.let { out += it } }
            if (literWords.any { row.contains(it) }) {
                numbersIn(row).filter { it.decimals >= 2 }.forEach { out += it.value }
                if (numbersIn(row).isEmpty()) rows.getOrNull(i + 1)?.let { next -> numbersIn(next).forEach { out += it.value } }
            }
        }
        return out.filter { it in LITER_RANGE }.distinct()
    }

    private fun findPrices(rows: List<String>): List<Double> {
        val out = mutableListOf<Double>()
        rows.forEachIndexed { i, row ->
            val padded = "$row "
            if (priceWords.any { padded.contains(it) }) {
                numbersIn(row).forEach { out += it.value }
                if (numbersIn(row).isEmpty()) rows.getOrNull(i + 1)?.let { next -> numbersIn(next).forEach { out += it.value } }
            }
        }
        // Precios de 3 decimales en cualquier fila (los €/L se imprimen casi siempre así)
        rows.forEach { row -> numbersIn(row).filter { it.decimals == 3 }.forEach { out += it.value } }
        return out.filter { it in PRICE_RANGE }.distinct()
    }

    private fun findTotals(rows: List<String>, exclude: Set<Double>): List<Double> {
        val labelled = mutableListOf<Double>()
        rows.forEachIndexed { i, row ->
            if (totalWords.any { row.contains(it) } && notTotalWords.none { row.contains(it) }) {
                val nums = numbersIn(row).filter { it.decimals == 2 }
                if (nums.isNotEmpty()) labelled += nums.map { it.value }
                else rows.getOrNull(i + 1)?.let { next -> if (notTotalWords.none { next.contains(it) }) labelled += numbersIn(next).filter { it.decimals == 2 }.map { it.value } }
            }
        }
        // El total suele ser el importe mayor de las filas de total
        val ranked = labelled.filter { it in 0.5..5000.0 }.distinct().sortedDescending()
        val others = allAmounts(rows).filter { it !in ranked && it !in exclude }.sortedDescending()
        return ranked + others
    }

    private fun allAmounts(rows: List<String>): List<Double> = rows
        .filter { row -> notTotalWords.none { row.contains(it) } && dateRegex.find(row) == null }
        .flatMap { row -> numbersIn(row).filter { it.decimals == 2 }.map { it.value } }
        .filter { it in 0.5..5000.0 }
        .distinct()

    private fun findDate(rows: List<String>, now: Long): Long? {
        val cal = Calendar.getInstance()
        val tomorrow = now + 24L * 3600 * 1000
        val minDate = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.YEAR, -5) }.timeInMillis
        for (row in rows) {
            val found = dateRegex.findAll(row).map { Triple(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt()) to it.range } +
                isoDateRegex.findAll(row).map { Triple(it.groupValues[3].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toInt()) to it.range }
            for ((dmy, range) in found) {
                val d = dmy.first; val mo = dmy.second
                var y = dmy.third; if (y < 100) y += 2000
                if (d !in 1..31 || mo !in 1..12) continue
                cal.clear(); cal.isLenient = false
                val time = timeRegex.find(row.substring(range.last + 1)) ?: timeRegex.find(row)?.takeIf { it.range.first > range.last || it.range.last < range.first }
                val millis = runCatching {
                    cal.set(y, mo - 1, d, time?.groupValues?.get(1)?.toInt() ?: 12, time?.groupValues?.get(2)?.toInt() ?: 0, 0)
                    cal.timeInMillis
                }.getOrNull() ?: continue
                if (millis in minDate..tomorrow) return millis
            }
        }
        return null
    }

    private fun findStation(rows: List<String>): String? {
        val head = rows.take(12)
        for (row in head) {
            val words = " " + row.replace(Regex("[^A-Z0-9. ]"), " ") + " "
            brands.firstOrNull { words.contains(" $it ") }?.let { return pretty(it) }
        }
        for (row in rows) {
            val words = " " + row.replace(Regex("[^A-Z0-9. ]"), " ") + " "
            brands.firstOrNull { it.length >= 4 && words.contains(" $it ") }?.let { return pretty(it) }
        }
        // Sin marca conocida: la primera fila "con nombre" de la cabecera
        return head.firstOrNull { row ->
            val letters = row.count { it.isLetter() }
            letters >= 4 && letters >= row.length * 0.6 && !row.startsWith("CIF") && !row.startsWith("NIF") &&
                listOf("TICKET", "FACTURA", "SIMPLIFICADA", "FECHA", "HORA", "BIENVENIDO", "GRACIAS", "COPIA").none { row.contains(it) }
        }?.let { pretty(it.trim()) }
    }

    private fun findFuel(rows: List<String>): Pair<String?, String?> {
        for (row in rows) {
            val r = " $row "
            // Primero la gasolina con octanaje explícito: marcas como "Efitec" se usan en ambos productos
            val type = when {
                listOf("GASOLINA", "SIN PLOMO", "S/PLOMO", "SP95", "SP 95", "SP98", "SP 98", "EFITEC 95", "EFITEC 98", " G95", " G98", " 95 E5", " 98 E5", " E10 ").any { r.contains(it) } -> "Gasolina"
                listOf("DIESEL", "GASOLEO", "GASOIL", "GASOL.", "E-DIESEL", "DIESEL E+", "BIODIESEL", " A+ ").any { r.contains(it) } -> "Diésel"
                listOf("GLP", "AUTOGAS").any { r.contains(" $it") } -> "GLP"
                else -> null
            } ?: continue
            val product = Regex("""(GASOLINA|SIN PLOMO|DIESEL|GASOLEO|GASOIL|GLP|AUTOGAS|EFITEC|NEOTECH)[A-Z0-9+ ]{0,12}""").find(row)?.value?.trim()
            return pretty(product ?: type) to type
        }
        return null to null
    }

    // ------------------------------------------------------------------ utilidades

    private data class Num(val value: Double, val decimals: Int)

    private fun numbersIn(row: String): List<Num> = amountRegex.findAll(row).mapNotNull { m ->
        val v = "${m.groupValues[1]}.${m.groupValues[2]}".toDoubleOrNull() ?: return@mapNotNull null
        Num(v, m.groupValues[2].length)
    }.toList()

    private fun toNumber(s: String): Double? = s.replace(',', '.').toDoubleOrNull()

    /** Mayúsculas sin acentos, euro separado y "O"/"o" convertidos en 0 dentro de cifras. */
    internal fun normalize(raw: String): String {
        var s = Normalizer.normalize(raw, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").uppercase()
        s = s.replace("€", " € ").replace("EUROS", " EUROS ").replace('\t', ' ')
        s = s.replace(Regex("""(?<=[A-Z])0(?=[A-Z])"""), "O") // "T0TAL" -> "TOTAL"
        s = s.replace(Regex("""(?<=\d)[O](?=[\d.,])|(?<=[\d.,])[O](?=\d)|(?<=[.,]\d{1,2})O(?![A-Z])"""), "0")
        s = s.replace(Regex("""(?<=\d)\s+(?=[.,]\d)|(?<=\d[.,])\s+(?=\d)"""), "")
        return s.replace(Regex(" {2,}"), " ").trim()
    }

    private fun pretty(s: String): String = s.lowercase().split(' ').filter { it.isNotBlank() }.joinToString(" ") { w ->
        when {
            w.length <= 3 && w.any { it.isDigit() } -> w.uppercase()
            w in setOf("bp", "q8", "glp", "eni", "e5", "e10") -> w.uppercase()
            else -> w.replaceFirstChar { it.uppercase() }
        }
    }

    private fun round(v: Double, decimals: Int): Double {
        var f = 1.0; repeat(decimals) { f *= 10 }
        return kotlin.math.round(v * f) / f
    }
}
