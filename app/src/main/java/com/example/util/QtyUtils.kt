package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Exact fixed-point inventory quantity arithmetic using milli-units.
 * 1.000 unit = 1,000 milli-units (e.g., 0.5 KG = 500, 1.25 KG = 1250, 1 PCS = 1000).
 * Floating-point (Float / Double) is NEVER used for stock or billing quantities.
 */
object QtyUtils {
    const val SCALE = 1_000L

    fun toMilli(wholeQty: Long): Long = wholeQty * SCALE

    fun toWholeFloor(qtyMilli: Long): Long = qtyMilli / SCALE

    fun parseToMilli(input: String): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty()) return 0L
        return try {
            val bd = BigDecimal(cleaned)
            bd.multiply(BigDecimal.valueOf(SCALE)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatQty(qtyMilli: Long): String {
        val neg = qtyMilli < 0L
        val abs = kotlin.math.abs(qtyMilli)
        val whole = abs / SCALE
        val rem = abs % SCALE
        val sign = if (neg) "-" else ""
        return if (rem == 0L) "$sign$whole"
        else sign + BigDecimal.valueOf(abs, 3).stripTrailingZeros().toPlainString()
    }

    fun formatWithUnit(qtyMilli: Long, unitName: String): String = "${formatQty(qtyMilli)} $unitName"

    fun toInputString(qtyMilli: Long): String {
        if (qtyMilli == 0L) return ""
        return BigDecimal.valueOf(qtyMilli, 3).stripTrailingZeros().toPlainString()
    }

    /**
     * Converts a quantity entered in [fromUnit] into the product's primary [stockUnit],
     * respecting standard metric/retail conversions (KG↔G, L↔ML, DOZ↔PCS) or custom [conversionFactor].
     */
    fun convertToStockUnitMilli(
        enteredQtyMilli: Long,
        fromUnit: String,
        stockUnit: String,
        baseUnitName: String,
        conversionFactor: Long
    ): Long {
        val f = fromUnit.trim().uppercase()
        val s = stockUnit.trim().uppercase()
        val b = baseUnitName.trim().uppercase()
        if (f.isBlank() || f == s) return enteredQtyMilli

        // Custom product conversion (e.g., 1 CTN = 12 PCS)
        if (b.isNotBlank() && conversionFactor > 1L && f == b) {
            return BigDecimal.valueOf(enteredQtyMilli)
                .divide(BigDecimal.valueOf(conversionFactor), 0, RoundingMode.HALF_UP)
                .longValueExact()
        }

        // Standard metric & retail pairs
        return when (s to f) {
            "KG" to "G", "L" to "ML" -> BigDecimal.valueOf(enteredQtyMilli)
                .divide(BigDecimal.valueOf(1_000L), 0, RoundingMode.HALF_UP)
                .longValueExact()
            "G" to "KG", "ML" to "L" -> enteredQtyMilli * 1_000L
            "DOZ" to "PCS" -> BigDecimal.valueOf(enteredQtyMilli)
                .divide(BigDecimal.valueOf(12L), 0, RoundingMode.HALF_UP)
                .longValueExact()
            "PCS" to "DOZ" -> enteredQtyMilli * 12L
            else -> enteredQtyMilli
        }
    }

    /** Returns alternate entry units available for a product (e.g. KG -> [KG, G]; CTN with base PCS -> [CTN, PCS]). */
    fun availableUnitsForProduct(stockUnit: String, baseUnitName: String, conversionFactor: Long): List<String> {
        val s = stockUnit.trim().uppercase()
        val b = baseUnitName.trim().uppercase()
        val list = mutableListOf<String>()
        if (s.isNotBlank()) list.add(s)
        if (b.isNotBlank() && conversionFactor > 1L && b !in list) list.add(b)
        when (s) {
            "KG" -> if ("G" !in list) list.add("G")
            "G" -> if ("KG" !in list) list.add("KG")
            "L" -> if ("ML" !in list) list.add("ML")
            "ML" -> if ("L" !in list) list.add("L")
            "DOZ" -> if ("PCS" !in list) list.add("PCS")
        }
        return list
    }

    fun isNaturallyFractionalUnit(unitName: String): Boolean {
        return unitName.trim().uppercase() in setOf("KG", "L", "M", "MTR", "LITER", "LITRE")
    }
}
