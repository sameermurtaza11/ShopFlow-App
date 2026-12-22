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
    private val wholeSymbols = DecimalFormatSymbols(Locale.US)

    private val wholeFormat = ThreadLocal.withInitial { DecimalFormat("#,##0", wholeSymbols) }
    private val decimalFormat = ThreadLocal.withInitial { DecimalFormat("#,##0.00", wholeSymbols) }

    fun formatPkr(paisa: Long, includeSymbol: Boolean = true): String {
        val negative = paisa < 0L
        val absPaisa = kotlin.math.abs(paisa)
        val rupees = absPaisa / PAISA_PER_RUPEE
        val remainder = absPaisa % PAISA_PER_RUPEE
        val formatted = if (remainder == 0L) {
            wholeFormat.get()!!.format(rupees)
        } else {
            decimalFormat.get()!!.format(BigDecimal.valueOf(absPaisa, 2))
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
    ): Long = calculateWeightedAvgCostMilli(
        oldStockMilli = oldStock * QtyUtils.SCALE,
        oldAvgCostPaisa = oldAvgCostPaisa,
        addedQtyMilli = addedQty * QtyUtils.SCALE,
        newUnitCostPaisa = newUnitCostPaisa
    )

    /**
     * Exact Weighted Average Cost using fixed-point milli-units (1 unit = 1000 milli-units).
     * Never uses Float or Double.
     */
    fun calculateWeightedAvgCostMilli(
        oldStockMilli: Long,
        oldAvgCostPaisa: Long,
        addedQtyMilli: Long,
        newUnitCostPaisa: Long
    ): Long {
        if (addedQtyMilli <= 0L) return oldAvgCostPaisa
        val effectiveOldStock = oldStockMilli.coerceAtLeast(0L)
        val totalQtyMilli = effectiveOldStock + addedQtyMilli
        if (totalQtyMilli <= 0L) return newUnitCostPaisa
        val oldVal = BigDecimal.valueOf(effectiveOldStock).multiply(BigDecimal.valueOf(oldAvgCostPaisa))
        val newVal = BigDecimal.valueOf(addedQtyMilli).multiply(BigDecimal.valueOf(newUnitCostPaisa))
        return oldVal.add(newVal)
            .divide(BigDecimal.valueOf(totalQtyMilli), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /** Multiplies a per-unit price (paisa) by a milli-unit quantity (1.000 = 1000L), rounded HALF_UP. */
    fun multiplyPriceByQtyMilli(unitPricePaisa: Long, qtyMilli: Long): Long {
        if (qtyMilli == 0L || unitPricePaisa == 0L) return 0L
        return BigDecimal.valueOf(unitPricePaisa)
            .multiply(BigDecimal.valueOf(qtyMilli))
            .divide(BigDecimal.valueOf(QtyUtils.SCALE), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /** Divides total paisa by milli-unit quantity to get effective unit price per 1 full unit. */
    fun dividePaisaByQtyMilli(totalPaisa: Long, qtyMilli: Long): Long {
        if (qtyMilli <= 0L) return 0L
        return BigDecimal.valueOf(totalPaisa)
            .multiply(BigDecimal.valueOf(QtyUtils.SCALE))
            .divide(BigDecimal.valueOf(qtyMilli), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun applyBps(amountPaisa: Long, bps: Int): Long {
        if (bps == 0) return 0L
        return BigDecimal.valueOf(amountPaisa)
            .multiply(BigDecimal.valueOf(bps.toLong()))
            .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    /**
     * Deterministic largest-remainder proportional allocation.
     * Guarantees sum(result) == totalAmountPaisa with zero lost or invented paisa.
     */
    fun allocateProportionally(totalAmountPaisa: Long, weights: List<Long>): List<Long> {
        if (weights.isEmpty()) return emptyList()
        if (totalAmountPaisa == 0L) return List(weights.size) { 0L }
        val sanitized = weights.map { it.coerceAtLeast(0L) }
        val totalWeight = sanitized.sum()
        if (totalWeight <= 0L) {
            // Equal split fallback if all weights are zero
            val base = totalAmountPaisa / weights.size
            val rem = (totalAmountPaisa % weights.size).toInt()
            return List(weights.size) { idx -> base + if (idx < kotlin.math.abs(rem)) (if (rem > 0) 1L else -1L) else 0L }
        }
        val totalBd = BigDecimal.valueOf(totalAmountPaisa)
        val weightSumBd = BigDecimal.valueOf(totalWeight)
        val quotients = LongArray(weights.size)
        val remainders = ArrayList<Pair<Int, BigDecimal>>(weights.size)
        var allocated = 0L

        for (i in sanitized.indices) {
            val w = sanitized[i]
            if (w == 0L) {
                quotients[i] = 0L
                remainders.add(i to BigDecimal.ZERO)
            } else {
                val exact = totalBd.multiply(BigDecimal.valueOf(w))
                val q = exact.divideToIntegralValue(weightSumBd).longValueExact()
                val r = exact.remainder(weightSumBd).abs()
                quotients[i] = q
                allocated += q
                remainders.add(i to r)
            }
        }

        var left = totalAmountPaisa - allocated
        val step = if (left >= 0L) 1L else -1L
        val sortedIdx = remainders.sortedWith(compareByDescending<Pair<Int, BigDecimal>> { it.second }.thenBy { it.first })
        var cursor = 0
        while (left != 0L && sortedIdx.isNotEmpty()) {
            val idx = sortedIdx[cursor % sortedIdx.size].first
            if (sanitized[idx] > 0L) {
                quotients[idx] += step
                left -= step
            }
            cursor++
        }
        return quotients.toList()
    }
}
