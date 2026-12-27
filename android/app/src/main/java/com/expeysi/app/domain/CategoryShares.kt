package com.expeysi.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Доли суммы по элементам списка; отрицательная или нулевая сумма даёт нулевые доли. */
object CategoryShares {

    /** Доля каждого элемента = amount / сумма списка; в сумме доли дают 1. */
    fun of(amountsMinor: List<Long>): List<Float> {
        val total = amountsMinor.fold(BigDecimal.ZERO) { sum, amount ->
            sum.add(BigDecimal.valueOf(amount))
        }
        if (total.signum() <= 0) return amountsMinor.map { 0f }
        return amountsMinor.map { amount ->
            BigDecimal.valueOf(amount).divide(total, MathContext.DECIMAL32).toFloat()
        }
    }

    /**
     * Доли в сотых долях процента (единица — 0,01 %) методом наибольших
     * остатков: сумма положительных долей — ровно 10 000 (100,00 %).
     */
    fun percentHundredths(amountsMinor: List<Long>): List<Int> {
        val totalScaled = amountsMinor.fold(BigDecimal.ZERO) { sum, amount ->
            sum.add(BigDecimal.valueOf(amount))
        }
        if (totalScaled.signum() <= 0) return amountsMinor.map { 0 }
        val target = 10_000
        val raw = amountsMinor.map { amount ->
            if (amount <= 0L) {
                BigDecimal.ZERO
            } else {
                BigDecimal.valueOf(amount)
                    .multiply(BigDecimal.valueOf(target.toLong()))
                    .divide(totalScaled, 12, RoundingMode.DOWN)
            }
        }
        val floors = raw.map { it.setScale(0, RoundingMode.DOWN).toInt() }.toMutableList()
        val remainders = raw.map { it - it.setScale(0, RoundingMode.DOWN) }
        var remaining = target - floors.sum()
        val order = amountsMinor.indices.filter { amountsMinor[it] > 0L }.sortedWith(
            compareByDescending<Int> { remainders[it] }
                .thenByDescending { amountsMinor[it] }
                .thenBy { it },
        )
        var index = 0
        while (remaining > 0 && order.isNotEmpty()) {
            floors[order[index % order.size]] += 1
            remaining -= 1
            index += 1
        }
        return floors
    }
}
