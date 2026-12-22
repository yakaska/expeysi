package com.expeysi.app.ui.debts

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.common.CashFlow
import com.expeysi.app.ui.common.ExpandableFabScaffold
import com.expeysi.app.ui.common.FabMenuItem
import com.expeysi.app.ui.common.cashFlow
import com.expeysi.app.ui.theme.toColors

/**
 * Каркас экранов долгов: общий FAB из [ExpandableFabScaffold] с долговыми
 * действиями «Взять» → «Дать». [showActions] = false полностью скрывает кнопку
 * (например, пока контрагент не загружен).
 */
@Composable
internal fun DebtScaffold(
    topBar: @Composable () -> Unit,
    onLendClick: (lend: Boolean) -> Unit,
    snackbarHost: @Composable () -> Unit = {},
    showActions: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    ExpandableFabScaffold(
        topBar = topBar,
        fabIcon = Icons.Filled.Add,
        fabContentDescription = { expanded ->
            stringResource(if (expanded) R.string.debts_close_actions else R.string.debts_add_cd)
        },
        actions = { menu ->
            DebtMenuItem(TxType.DEBT_BORROW.cashFlow(), stringResource(R.string.debts_action_borrow)) {
                menu.closeAndRun { onLendClick(false) }
            }
            DebtMenuItem(TxType.DEBT_LEND.cashFlow(), stringResource(R.string.debts_action_lend)) {
                menu.closeAndRun { onLendClick(true) }
            }
        },
        showFab = showActions,
        snackbarHost = snackbarHost,
        content = content,
    )
}

/** Долговой пункт меню: стрелка и цвет по потоку наличных, как было до выноса. */
@Composable
private fun DebtMenuItem(
    flow: CashFlow,
    label: String,
    onClick: () -> Unit,
) {
    FabMenuItem(
        label = label,
        icon = if (flow == CashFlow.IN) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
        color = flow.toColors().amount,
        onClick = onClick,
    )
}
