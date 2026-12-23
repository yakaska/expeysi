package com.expeysi.app.domain.ledger

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Направление котировки задаёт единицы курса независимо от того, какую сумму ввели первой. */
enum class Quote {
    SOURCE_PER_TARGET,
    TARGET_PER_SOURCE,
}

/** Чистые суммы до комиссий. Смена направления котировки не меняет ни одну из них. */
data class Exchange(val source: LedgerMoney, val target: LedgerMoney) {
    init {
        ensure(source.amountMinor > 0 && target.amountMinor > 0, LedgerError.INVALID_AMOUNT)
        if (source.currencyCode == target.currencyCode) {
            ensure(source == target, LedgerError.INVALID_RATE)
        }
    }

    fun rate(quote: Quote): BigDecimal {
        val (numerator, denominator) = when (quote) {
            Quote.SOURCE_PER_TARGET -> source to target
            Quote.TARGET_PER_SOURCE -> target to source
        }
        return numerator.decimal.divide(denominator.decimal, MathContext.DECIMAL128)
    }

    companion object {
        fun fromSource(source: LedgerMoney, targetCurrency: String, rate: String, quote: Quote): Exchange =
            Exchange(source, convert(source, targetCurrency, rate, quote == Quote.TARGET_PER_SOURCE))

        fun fromTarget(sourceCurrency: String, target: LedgerMoney, rate: String, quote: Quote): Exchange =
            Exchange(convert(target, sourceCurrency, rate, quote == Quote.SOURCE_PER_TARGET), target)

        private fun convert(amount: LedgerMoney, currency: String, text: String, multiply: Boolean): LedgerMoney {
            val rate = decimalInput(text, 8)
            ensure(rate.signum() > 0, LedgerError.INVALID_RATE)
            if (amount.currencyCode == currency) ensure(rate.compareTo(BigDecimal.ONE) == 0, LedgerError.INVALID_RATE)
            // Обе валюты имеют одинаковый масштаб хранения. Округляем только конечную сторону.
            val units = BigDecimal.valueOf(amount.amountMinor)
            val result = if (multiply) {
                units.multiply(rate).setScale(0, RoundingMode.HALF_EVEN)
            } else {
                units.divide(rate, 0, RoundingMode.HALF_EVEN)
            }
            return LedgerMoney(checked { result.longValueExact() }, currency)
        }
    }
}
