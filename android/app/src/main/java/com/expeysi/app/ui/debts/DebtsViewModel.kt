package com.expeysi.app.ui.debts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.db.AccountDao
import com.expeysi.app.data.db.BalanceDao
import com.expeysi.app.data.db.CounterpartyDao
import com.expeysi.app.data.db.CurrencyDao
import com.expeysi.app.data.db.DebtAdjustmentDao
import com.expeysi.app.data.db.TransactionDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId
import javax.inject.Inject

/**
 * Состояние списков долгов: сводный вклад долгов считается в чистой
 * функции [debtLedgerData], итоги строк — в [debtsUiState].
 */
@HiltViewModel
class DebtsViewModel @Inject constructor(
    accountDao: AccountDao,
    balanceDao: BalanceDao,
    counterpartyDao: CounterpartyDao,
    transactionDao: TransactionDao,
    debtAdjustmentDao: DebtAdjustmentDao,
    currencyDao: CurrencyDao,
) : ViewModel() {

    private val zone: ZoneId = ZoneId.systemDefault()

    private val _sort = MutableStateFlow(DebtsSort.NAME)
    private val _sideFilter = MutableStateFlow(DebtsSideFilter.ALL)

    fun selectSort(sort: DebtsSort) {
        _sort.value = sort
    }

    fun selectSideFilter(filter: DebtsSideFilter) {
        _sideFilter.value = filter
    }

    private val ledger = combine(
        transactionDao.observeActive(),
        debtAdjustmentDao.observeAll(),
        accountDao.observeActive(),
        balanceDao.observeAll(),
    ) { transactions, adjustments, accounts, balances ->
        debtLedgerData(transactions, adjustments, accounts, balances, zone)
    }

    val uiState: StateFlow<DebtsUiState> = combine(
        counterpartyDao.observeAll(),
        ledger,
        currencyDao.observeAll(),
        _sort,
        _sideFilter,
    ) { counterparties, ledger, currencies, sort, sideFilter ->
        val rows = debtsRows(counterparties, ledger.deltas, ledger.overdueDays)
        // Дату последней операции берём только по живым контрагентам — как и
        // строки списка: сводка не должна учитывать удалённых.
        val liveIds = counterparties.asSequence().filterNot { it.deleted }.map { it.id }.toSet()
        val latestByCurrency = latestOperationAtByCurrency(ledger.events, liveIds)
        debtsUiState(rows, currencies.associate { it.code to it.symbol }, sort, sideFilter, latestByCurrency)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DebtsUiState(
            rows = emptyList(),
            archived = emptyList(),
            totals = DebtsTotals(emptyMap(), emptyMap()),
            currencySymbols = emptyMap(),
        ),
    )
}
