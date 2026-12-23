package com.expeysi.app.domain.ledger

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale

enum class LedgerError {
    INVALID_NUMBER,
    EXCESS_PRECISION,
    OVERFLOW,
    INVALID_CURRENCY,
    CURRENCY_MISMATCH,
    INVALID_RATE,
    INVALID_AMOUNT,
    INVALID_FEE,
    SAME_ACCOUNT,
    WRONG_LEDGER,
    UNKNOWN_REFERENCE,
    ARCHIVED_REFERENCE,
    DUPLICATE_ID,
    INVALID_SHAPE,
    INVALID_CATEGORY,
    ALLOCATION_MISMATCH,
    DUPLICATE_OPENING,
    COMMENT_TOO_LONG,
}

class LedgerException(val error: LedgerError) : IllegalArgumentException(error.name)

internal fun ensure(condition: Boolean, error: LedgerError) {
    if (!condition) throw LedgerException(error)
}

internal inline fun <T> checked(operation: () -> T): T = try {
    operation()
} catch (_: ArithmeticException) {
    throw LedgerException(LedgerError.OVERFLOW)
}

internal fun decimalInput(text: String, digits: Int): BigDecimal {
    val separator = DecimalFormatSymbols.getInstance().decimalSeparator
    val input = text.trim().replace(separator, '.').replace(',', '.')
    ensure(DECIMAL.matches(input), LedgerError.INVALID_NUMBER)
    val decimal = BigDecimal(input)
    ensure(decimal.stripTrailingZeros().scale() <= digits, LedgerError.EXCESS_PRECISION)
    return decimal
}

private val DECIMAL = Regex("""[+-]?(?:[0-9]+(?:\.[0-9]*)?|\.[0-9]+)""")

/** Суммы книги хранятся в десятитысячных долях. Старые сотые доли принимаем только явно. */
data class LedgerMoney(val amountMinor: Long, val currencyCode: String) {
    init {
        ensure(currencyCode in currencies, LedgerError.INVALID_CURRENCY)
    }

    operator fun plus(other: LedgerMoney): LedgerMoney {
        ensure(currencyCode == other.currencyCode, LedgerError.CURRENCY_MISMATCH)
        return copy(amountMinor = checked { Math.addExact(amountMinor, other.amountMinor) })
    }

    operator fun minus(other: LedgerMoney): LedgerMoney {
        ensure(currencyCode == other.currencyCode, LedgerError.CURRENCY_MISMATCH)
        return copy(amountMinor = checked { Math.subtractExact(amountMinor, other.amountMinor) })
    }

    operator fun unaryMinus(): LedgerMoney = copy(amountMinor = checked { Math.negateExact(amountMinor) })

    val decimal: BigDecimal get() = BigDecimal.valueOf(amountMinor, DIGITS)

    fun format(locale: Locale, conversion: Boolean = false): String {
        val digits = if (conversion) DIGITS else currencies.getValue(currencyCode)
        val rounded = decimal.setScale(digits, RoundingMode.HALF_EVEN)
        return rounded.toPlainString().replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)
    }

    companion object {
        const val DIGITS = 4
        private val currencies = Currency.getAvailableCurrencies()
            .filter { it.defaultFractionDigits in 0..DIGITS }
            .associate { it.currencyCode to it.defaultFractionDigits }

        fun parse(text: String, currencyCode: String): LedgerMoney {
            val value = decimalInput(text, DIGITS)
            return LedgerMoney(checked { value.movePointRight(DIGITS).longValueExact() }, currencyCode)
        }

        fun fromLegacyHundredths(value: Long, currencyCode: String): LedgerMoney =
            LedgerMoney(checked { Math.multiplyExact(value, 100L) }, currencyCode)

        /** Для итогов промежуточная сумма может превышать Long даже при допустимом результате. */
        fun sum(currencyCode: String, amounts: Sequence<LedgerMoney>): LedgerMoney {
            val total = amounts.fold(BigInteger.ZERO) { acc, money ->
                ensure(money.currencyCode == currencyCode, LedgerError.CURRENCY_MISMATCH)
                acc + BigInteger.valueOf(money.amountMinor)
            }
            // bitLength не учитывает знаковый бит, в том числе у минимального Long.
            ensure(total.bitLength() <= 63, LedgerError.OVERFLOW)
            return LedgerMoney(total.toLong(), currencyCode)
        }
    }
}
