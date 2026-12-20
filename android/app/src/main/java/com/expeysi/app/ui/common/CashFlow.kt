package com.expeysi.app.ui.common

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.ui.graphics.vector.ImageVector
import com.expeysi.app.R
import com.expeysi.app.domain.TxType

/** Money movement from the account's perspective, independent of the debt balance. */
enum class CashFlow(@StringRes val amountRes: Int) {
    IN(R.string.debts_amount_positive),
    OUT(R.string.debts_amount_negative),
}

fun TxType.cashFlow(): CashFlow = when (this) {
    TxType.INCOME, TxType.TRANSFER_IN, TxType.DEBT_BORROW, TxType.DEBT_REPAY_IN -> CashFlow.IN
    TxType.EXPENSE, TxType.TRANSFER_OUT, TxType.DEBT_LEND, TxType.DEBT_REPAY_OUT -> CashFlow.OUT
}

val CashFlow.icon: ImageVector
    get() = when (this) {
        CashFlow.IN -> Icons.Filled.SouthWest
        CashFlow.OUT -> Icons.Filled.NorthEast
    }

val TxType.cashFlowIcon: ImageVector
    get() = when (this) {
        TxType.DEBT_BORROW, TxType.DEBT_LEND -> Icons.Filled.Handshake
        else -> cashFlow().icon
    }
