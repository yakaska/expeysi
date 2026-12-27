package com.expeysi.app.ui.common

import com.expeysi.core.ledger.LedgerMoney
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Единый форматтер сумм карточки баланса: группировка разрядов по локали
 * устройства и без нулевой дробной части. Ненулевая дробная часть выводится
 * с точностью валюты, включая хвостовой ноль: «420,50 ₽».
 */
object MoneyText {

    fun number(
        amountMinor: Long,
        currencyCode: String,
        locale: Locale = Locale.getDefault(),
    ): String {
        val digits = runCatching { Currency.getInstance(currencyCode).defaultFractionDigits }
            .getOrDefault(2)
            .coerceIn(0, LedgerMoney.DIGITS)
        val rounded = BigDecimal.valueOf(amountMinor, LedgerMoney.DIGITS)
            .setScale(digits, RoundingMode.HALF_EVEN)
        val hasFraction = rounded.remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0
        val fractionDigits = if (hasFraction) digits else 0
        val formatted = NumberFormat.getNumberInstance(locale).run {
            minimumFractionDigits = fractionDigits
            maximumFractionDigits = fractionDigits
            roundingMode = RoundingMode.HALF_EVEN
            format(rounded)
        }
        return if (formatted.startsWith("-")) "−" + formatted.drop(1) else formatted
    }

    fun money(
        amountMinor: Long,
        currencyCode: String,
        locale: Locale = Locale.getDefault(),
    ): String = number(amountMinor, currencyCode, locale) + "\u00A0" + CurrencyLabels.symbolOrCode(currencyCode)
}
