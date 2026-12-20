package com.expeysi.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expeysi.app.data.db.AccountDao
import com.expeysi.app.data.db.BalanceDao
import com.expeysi.app.data.db.DebtAdjustmentDao
import com.expeysi.app.data.db.TransactionDao
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.debts.CounterpartyDebtHistory
import com.expeysi.app.ui.debts.currencyCodeOfAccount
import com.expeysi.app.ui.home.TransactionItem
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.theme.toColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate
import java.time.ZoneId

data class FeedDebtBalance(val currency: String, val remaining: Long, val settled: Boolean)

// Compute before feed filters and pagination. A payment can use another account.
internal fun observeFeedDebts(
    transactions: TransactionDao,
    adjustments: DebtAdjustmentDao,
    accounts: AccountDao,
    balances: BalanceDao,
): Flow<Map<String, FeedDebtBalance>> = combine(
    transactions.observeActive(),
    adjustments.observeAll(),
    accounts.observeAll(),
    balances.observeAll(),
) { entries, changes, accountsList, balancesList ->
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val balancesById = balancesList.associateBy { it.id }
    val currencies = accountsList.associate { it.id to currencyCodeOfAccount(it, balancesById) }
    val changesByParty = changes.filterNot { it.deleted }.groupBy { it.counterpartyId }
    val debts = entries.filter { TxType.fromWire(it.type).isDebt }.groupBy { it.counterpartyId }
    buildMap<String, FeedDebtBalance> {
        for ((party, transactionsForParty) in debts) {
            val ops = transactionsForParty.mapNotNull {
                CounterpartyDebtHistory.transactionOp(it, currencies[it.accountId].orEmpty())
            } + changesByParty[party].orEmpty().map(CounterpartyDebtHistory::adjustmentOp)
            val history = CounterpartyDebtHistory.fold(ops, today, zone)
            val summaries = history.summaries.associateBy { it.currencyCode }
            for (row in history.rows) {
                if (row.op.isAdjustment) continue
                val currency = row.op.currencyCode
                put(row.op.id, FeedDebtBalance(currency, row.runningBalanceMinor, summaries.getValue(currency).isSettled))
            }
        }
    }
}.flowOn(Dispatchers.Default)

@Composable
internal fun RowScope.FeedTransactionContent(
    item: TransactionItem,
    type: TxType,
    debt: FeedDebtBalance?,
    details: @Composable RowScope.() -> Unit,
) {
    val isDebt = type.isDebt && !item.isWriteOffEntry
    val flow = type.cashFlow()
    val colors = flow.toColors(neutral = isDebt && debt?.settled == true)
    if (isDebt) {
        Icon(
            imageVector = type.cashFlowIcon,
            contentDescription = debt?.let { flow.debtIconDescription(item.transaction.amountMinor, it.currency) },
            tint = colors.icon,
            modifier = Modifier.size(40.dp).background(colors.container, CircleShape).padding(10.dp),
        )
    } else {
        CategoryIcon(if (item.isTransfer) IconCatalog.TRANSFER_KEY else item.categoryIconKey, item.categoryColorKey)
    }
    details()
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = debtAmountText(flow.takeUnless { item.isTransferPair }, item.transaction.amountMinor, item.currencySymbol),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (item.isTransferPair) null else FontWeight.SemiBold,
            color = if (item.isTransferPair) MaterialTheme.colorScheme.onSurface else colors.amount,
        )
        if (isDebt && debt != null) {
            Text(
                text = debtBalanceText(debt.remaining, debt.currency, item.currencySymbol),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
