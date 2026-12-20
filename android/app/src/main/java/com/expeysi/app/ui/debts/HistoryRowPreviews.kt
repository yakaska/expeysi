package com.expeysi.app.ui.debts

import android.content.res.Configuration
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.theme.ExpeysiTheme

@Preview(name = "Light", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "Dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
private annotation class HistoryRowThemes

@Composable
private fun SampleHistoryRow(kind: DebtOpKind, settled: Boolean) {
    val delta = when (kind) {
        DebtOpKind.LEND, DebtOpKind.REPAY_OUT -> 125_000L
        else -> -125_000L
    }
    val remaining = when (kind) {
        DebtOpKind.REPAY_IN, DebtOpKind.REPAY_OUT -> if (settled) 0L else -delta
        else -> delta
    }
    val op = DebtOp(
        id = kind.name,
        isAdjustment = false,
        date = 1_798_106_400_000L,
        updatedAt = 1_798_106_400_000L,
        currencyCode = "RUB",
        kind = kind,
        deltaMinor = delta,
        note = "",
    )
    ExpeysiTheme {
        Surface {
            HistoryRow(
                row = DebtHistoryRow(op = op, runningBalanceMinor = remaining, dueStatus = null),
                currencySymbols = mapOf("RUB" to "₽"),
                settled = settled,
                modifier = Modifier.padding(horizontal = 16.dp),
                onClick = {},
            )
        }
    }
}

@HistoryRowThemes
@Composable
private fun LendOpen() = SampleHistoryRow(DebtOpKind.LEND, settled = false)

@HistoryRowThemes
@Composable
private fun LendSettled() = SampleHistoryRow(DebtOpKind.LEND, settled = true)

@HistoryRowThemes
@Composable
private fun BorrowOpen() = SampleHistoryRow(DebtOpKind.BORROW, settled = false)

@HistoryRowThemes
@Composable
private fun BorrowSettled() = SampleHistoryRow(DebtOpKind.BORROW, settled = true)

@HistoryRowThemes
@Composable
private fun RepayInOpen() = SampleHistoryRow(DebtOpKind.REPAY_IN, settled = false)

@HistoryRowThemes
@Composable
private fun RepayInSettled() = SampleHistoryRow(DebtOpKind.REPAY_IN, settled = true)

@HistoryRowThemes
@Composable
private fun RepayOutOpen() = SampleHistoryRow(DebtOpKind.REPAY_OUT, settled = false)

@HistoryRowThemes
@Composable
private fun RepayOutSettled() = SampleHistoryRow(DebtOpKind.REPAY_OUT, settled = true)
