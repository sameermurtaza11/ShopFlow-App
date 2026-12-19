package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Exact monetary calculations using integer minor currency units (paisa).
 * 1 PKR = 100 paisa. Floating-point arithmetic is never used for money.
 */
object MoneyUtils {
    private const val PAISA_PER_RUPEE = 100L
    private val wholeFormat = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))
    private val decimalFormat = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))

    fun formatPkr(paisa: Long, includeSymbol: Boolean = true): String {
        val negative = paisa < 0L
        val absPaisa = kotlin.math.abs(paisa)
        val rupees = absPaisa / PAISA_PER_RUPEE
        val remainder = absPaisa % PAISA_PER_RUPEE
        val formatted = if (remainder == 0L) {
            wholeFormat.format(rupees)
        } else {
            decimalFormat.format(BigDecimal.valueOf(absPaisa, 2))
        }
        val sign = if (negative) "-" else ""
        return if (includeSymbol) "${sign}Rs. $formatted" else "$sign$formatted"
    }

    fun formatCompactPkr(paisa: Long): String {
        val negative = paisa < 0L
        val absRupees = kotlin.math.abs(paisa) / PAISA_PER_RUPEE
        val sign = if (negative) "-" else ""
        return when {
            absRupees >= 1_000_000L -> {
                val m = BigDecimal.valueOf(absRupees).divide(BigDecimal(1_000_000), 1, RoundingMode.HALF_UP)
                "${sign}Rs. ${m}M"
            }
            absRupees >= 100_000L -> {
                val k = BigDecimal.valueOf(absRupees).divide(BigDecimal(1_000), 0, RoundingMode.HALF_UP)
                "${sign}Rs. ${k}K"
            }
            else -> formatPkr(paisa)
        }
    }

    fun pkrToInputString(paisa: Long): String {
        if (paisa == 0L) return ""
        val rupees = paisa / PAISA_PER_RUPEE
        val rem = kotlin.math.abs(paisa % PAISA_PER_RUPEE)
        return if (rem == 0L) rupees.toString()
        else BigDecimal.valueOf(paisa, 2).stripTrailingZeros().toPlainString()
    }

    fun parsePkrToPaisa(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("Rs.", "").replace("Rs", "").trim()
        if (cleaned.isEmpty()) return 0L
        return try {
            val bd = BigDecimal(cleaned)
            bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun calculateWeightedAvgCost(
        oldStock: Long,
        oldAvgCostPaisa: Long,
        addedQty: Long,
        newUnitCostPaisa: Long
    ): Long {
        if (addedQty <= 0L) return oldAvgCostPaisa
        val effectiveOldStock = oldStock.coerceAtLeast(0L)
        val totalQty = effectiveOldStock + addedQty
        if (totalQty <= 0L) return newUnitCostPaisa
        val oldVal = BigDecimal.valueOf(effectiveOldStock).multiply(BigDecimal.valueOf(oldAvgCostPaisa))
        val newVal = BigDecimal.valueOf(addedQty).multiply(BigDecimal.valueOf(newUnitCostPaisa))
        return oldVal.add(newVal)
            .divide(BigDecimal.valueOf(totalQty), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun applyBps(amountPaisa: Long, bps: Int): Long {
        if (bps == 0) return 0L
        return BigDecimal.valueOf(amountPaisa)
            .multiply(BigDecimal.valueOf(bps.toLong()))
            .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }
}
