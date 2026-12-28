package com.expeysi.app.ui.ledger

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.expeysi.app.R
import com.expeysi.core.ledger.EventType
import kotlin.math.abs

@StringRes
internal fun debtBalanceLabel(receivable: Long, payable: Long): Int = when {
    receivable == 0L && payable == 0L -> R.string.debts_summary_no_debts
    payable == 0L -> R.string.debt_direction_receivable
    receivable == 0L -> R.string.debt_direction_payable
    receivable > payable -> R.string.debts_summary_positive
    receivable < payable -> R.string.debts_summary_negative
    else -> R.string.debts_summary_balanced
}

@StringRes
internal fun debtDirectionLabel(net: Long): Int = when {
    net > 0L -> R.string.debt_direction_receivable
    net < 0L -> R.string.debt_direction_payable
    else -> R.string.debts_summary_balanced
}

/** Цвет суммы долга не зависит от направления: обязательство не является доходом или расходом. */
@Composable
internal fun debtBalanceColor(@Suppress("UNUSED_PARAMETER") net: Long): Color = MaterialTheme.colorScheme.onSurface

internal fun debtAmount(net: Long, currency: String): String = homeMoney(abs(net), currency)

// При погашении, списании и зачёте движение уменьшает долг, поэтому его знак
// противоположен направлению погашаемого обязательства.
internal fun debtEventDirection(type: EventType, movement: Long): Long = if (isInitialDebtEvent(type)) movement else -movement

@StringRes
internal fun historicalDebtLabel(direction: Long): Int = if (direction > 0L) R.string.debt_history_was_receivable else R.string.debt_history_was_payable
