package com.expeysi.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R
import kotlin.math.abs

@Composable
internal fun signedAmountText(flow: CashFlow?, amount: String): String = if (flow == null) amount else stringResource(flow.amountRes, amount)

/**
 * Источник знака суммы: явный поток наличных или — для корректировок без
 * наличного потока (начальный остаток) — вклад в остаток долга. Возвращает
 * [CashFlow] только ради строкового ресурса знака; цвет и иконку решает экран.
 */
internal fun signFlow(flow: CashFlow?, minor: Long, signFromDelta: Boolean): CashFlow? = flow ?: when {
    signFromDelta && minor < 0L -> CashFlow.OUT
    signFromDelta -> CashFlow.IN
    else -> null
}

@Composable
internal fun debtAmountText(
    flow: CashFlow?,
    minor: Long,
    symbol: String,
    signFromDelta: Boolean = false,
): String = signedAmountText(
    signFlow(flow, minor, signFromDelta),
    AmountFormat.withCurrency(abs(minor), symbol),
)

/** Величина суммы с валютой: без привычного символа (сейчас — VND) — кодом, остальные — символом. */
internal fun debtSecondaryMagnitude(minor: Long, currencyCode: String, symbol: String): String = AmountFormat.withCurrency(abs(minor), if (currencyCode == "VND") currencyCode else symbol)

/** Остаток со знаком: минус у отрицательного, плюс опускается. */
@Composable
internal fun debtSecondaryAmountText(minor: Long, currencyCode: String, symbol: String): String = signedAmountText(
    flow = if (minor < 0L) CashFlow.OUT else null,
    amount = debtSecondaryMagnitude(minor, currencyCode, symbol),
)

@Composable
internal fun debtBalanceText(minor: Long, currencyCode: String, symbol: String): String = stringResource(
    R.string.counterparty_row_balance,
    debtSecondaryAmountText(minor, currencyCode, symbol),
)

@Composable
internal fun CashFlow.debtIconDescription(minor: Long, currencyCode: String): String = stringResource(
    when (this) {
        CashFlow.IN -> R.string.debts_money_received_cd
        CashFlow.OUT -> R.string.debts_money_sent_cd
    },
    AmountFormat.withCurrency(abs(minor), currencyCode),
)
