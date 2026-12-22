package com.expeysi.app.ui.debts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.db.AccountDao
import com.expeysi.app.data.db.BalanceDao
import com.expeysi.app.data.db.CounterpartyDao
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.CurrencyDao
import com.expeysi.app.data.db.DebtAdjustmentDao
import com.expeysi.app.data.db.TransactionDao
import com.expeysi.app.data.sync.SyncEngine
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtCurrencySummary
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtLoanGroups
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.adjustmentOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.fold
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.groupLoans
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.transactionOp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.abs

/** Суммарное UI-состояние экрана контрагента. */
data class CounterpartyUiState(
    val counterparty: CounterpartyEntity? = null,
    /** Сводки «контрагент × валюта» сортированы по модулю по убыванию. */
    val summaries: List<DebtCurrencySummary> = emptyList(),
    /** История: по убыванию даты, с бегущим остатком после каждой операции. */
    val history: List<DebtHistoryRow> = emptyList(),
    val currencySymbols: Map<String, String> = emptyMap(),
    /** Дата первой операции: подпись «Долг с…» под именем скрыта без истории. */
    val firstDate: Long? = null,
    /** Дата полного закрытия долга; null — долг открыт или операций нет. */
    val closingDate: Long? = null,
    /**
     * Свёртка истории в карточки долгов: карточки, строки вне карточек и
     * излишки непопавших в долги частей записей ([DebtLoanGroups.residuals]).
     * Пересчитывается на каждой эмиссии свёртки: чистая функция без состояния,
     * любое обновление истории или корректировок обновляет её вместе с историей.
     */
    val groups: DebtLoanGroups = DebtLoanGroups(emptyList(), emptyList(), emptyList()),
)

@HiltViewModel
class CounterpartyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val counterpartyDao: CounterpartyDao,
    private val transactionDao: TransactionDao,
    private val debtAdjustmentDao: DebtAdjustmentDao,
    accountDao: AccountDao,
    balanceDao: BalanceDao,
    currencyDao: CurrencyDao,
    private val syncEngine: SyncEngine,
    private val undoHub: DebtsUndoHub,
    private val undoApplier: DebtsUndoApplier,
) : ViewModel() {

    private val counterpartyId: String = checkNotNull(savedStateHandle["counterpartyId"])

    private val zone: ZoneId = ZoneId.systemDefault()

    /** Виды операций, способные закрыть долг: для снекбара «Долг закрыт». */
    private val closingKinds = setOf(
        DebtOpKind.REPAY_IN,
        DebtOpKind.REPAY_OUT,
        DebtOpKind.WRITE_OFF,
    )

    /** Счёта и карта балансов: валюта операции резолвится по её счёту. */
    private val reference = combine(
        accountDao.observeActive(),
        balanceDao.observeAll(),
    ) { accounts, balances -> accounts to balances.associateBy { it.id } }

    /** Остатки пар в предыдущей свёртке: переход «не ноль → ноль» даёт событие. */
    private var previousBalances: Map<String, Long>? = null

    /** События со снекбаром «Отменить», ещё не показанные закрытия и результаты форм. */
    private val pendingDebtEvents = ArrayDeque<DebtUndoEvent>()

    private val _debtEvent = MutableStateFlow<DebtUndoEvent?>(null)
    val debtEvent: StateFlow<DebtUndoEvent?> = _debtEvent.asStateFlow()

    init {
        // Явные результаты долговых форм (частичное погашение, удаление):
        // форма публикует после записи в базе, свой контрагент ставит событие
        // в общую очередь снекбаров. События чужих контрагентов не наши.
        // Регистрация в хабе: пока ViewModel жива (экран и в стеке, хотя
        // и отсоединён от композиции под формой), события адресуются только
        // нам — снекбар хоста их не перехватывает.
        undoHub.register(counterpartyId)
        viewModelScope.launch {
            undoHub.events.collect { event ->
                if (event.counterpartyId == counterpartyId) {
                    queueDebtEvents(listOf(event))
                }
            }
        }
    }

    override fun onCleared() {
        // Экран покинул стек: события его контрагента снова доступны
        // единому снекбару хоста.
        undoHub.unregister(counterpartyId)
        super.onCleared()
    }

    val uiState: StateFlow<CounterpartyUiState> = combine(
        counterpartyDao.observeAll(),
        reference,
        currencyDao.observeAll(),
        transactionDao.observeActiveForCounterparty(counterpartyId),
        debtAdjustmentDao.observeActiveForCounterparty(counterpartyId),
    ) { counterparties, reference, currencies, transactions, adjustments ->
        val (accounts, balancesById) = reference
        val currencyByAccount = accounts.associate { it.id to currencyCodeOfAccount(it, balancesById) }
        val ops = transactions.mapNotNull { transactionOp(it, currencyByAccount[it.accountId].orEmpty()) } +
            adjustments.map { adjustmentOp(it) }
        val fold = fold(ops, LocalDate.now(zone), zone)
        // Переход остатка из не-нуля в ноль: каждое свежее обнуление — событие
        // «долг закрыт» со своей обнулившей операцией. Обнулиться могли сразу
        // две валюты (синк принёс правки пачкой), поэтому события встают в
        // очередь и снекбары с «Отменить» показываются по одному: снекбар
        // один, а пропасти чужого закрытия (firstOrNull) нельзя.
        val newBalances = fold.summaries.associate { it.currencyCode to it.balanceMinor }
        val closedNow = previousBalances
            ?.entries
            ?.mapNotNull { (code, before) ->
                if (before == 0L || newBalances[code] != 0L) return@mapNotNull null
                fold.summaries
                    .firstOrNull { it.currencyCode == code }
                    ?.closingOp
                    ?.takeIf { op -> op.kind in closingKinds }
                    ?.let {
                        DebtUndoEvent.Closed(
                            counterpartyId = counterpartyId,
                            opId = it.id,
                            isAdjustment = it.isAdjustment,
                            actionUpdatedAt = it.updatedAt,
                            amountMinor = abs(it.deltaMinor),
                            currencyCode = code,
                        )
                    }
            }
            .orEmpty()
        if (closedNow.isNotEmpty()) queueDebtEvents(closedNow)
        previousBalances = newBalances

        CounterpartyUiState(
            counterparty = counterparties.firstOrNull { it.id == counterpartyId && !it.deleted },
            summaries = fold.summaries,
            history = fold.rows,
            currencySymbols = currencies.associate { it.code to it.symbol },
            firstDate = fold.firstDate,
            closingDate = fold.closingDate,
            groups = groupLoans(fold.rows),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CounterpartyUiState(),
    )

    /**
     * Свежие события — в очередь; снекбар показывает их по одному, каждый со
     * своей «Отменить». Экран отдаёт показанное событие через
     * [consumeDebtEvent] — она же поднимает следующее из очереди.
     * Повторное то же событие (хаб мог доставить его дважды) в очередь не
     * встаёт: дублей снекбаров нет.
     */
    private fun queueDebtEvents(events: List<DebtUndoEvent>) {
        val shown = _debtEvent.value
        events
            .filter { event -> event != shown && pendingDebtEvents.none { it == event } }
            .forEach(pendingDebtEvents::add)
        if (pendingDebtEvents.isNotEmpty() && _debtEvent.value == null) showNextDebtEvent()
    }

    private fun showNextDebtEvent() {
        _debtEvent.value = pendingDebtEvents.removeFirstOrNull()
    }

    fun consumeDebtEvent() {
        // Снекбар предыдущего события завершён — очередь продолжает.
        showNextDebtEvent()
    }

    /**
     * Отмена события: закрытие и погашение удаляются, удаление возвращается.
     * Само применение — ровно раз и по строгой проверке записи — живёт в
     * [DebtsUndoApplier]: тем же путём отменяет и снекбар хоста.
     */
    fun undoDebtEvent(event: DebtUndoEvent) {
        viewModelScope.launch { undoApplier.apply(event) }
    }

    /**
     * Явная привязка погашения к долгу: в запись пишется только цель долга
     * debtTargetId — суммы, дата, счёт и остальное не меняются, движения
     * наличных нет и дублей нет. Ставится только осознанным действием
     * пользователя из шторки излишка: ни новое погашение, ни существующие
     * привязки сами никогда не меняются.
     *
     * Перед записью элигибельность перепроверяется по свежей истории
     * ([eligibleDebtTargets]): сторона, валюта, открытый остаток и реальная
     * смена раскладки проверяются там же — между показом шторки и нажатием
     * история могла устареть. Дальше те же правила повторяются по записям:
     * живы, контрагент наш, updatedAt не изменился с момента показа
     * («тот же человек» проверяется здесь — у истории экрана контрагента
     * своего поля контрагента нет), а целевой долг — живой TxType своей
     * стороны.
     *
     * Долг, датированный ПОЗЖЕ платежа, разрешён теми же правилами: при его
     * открытии аллокация гасит его отложенным излишком платежа, не выше
     * суммы долга ([DebtCalculator.allocate]); излишек сверх долга остаётся
     * видимым излишком ([CounterpartyDebtHistory.DebtLoanGroups.residuals]).
     * Меняется только раскладка отображения: нетто-остатки пар и движения
     * наличных те же.
     */
    fun applyToDebt(repaymentId: String, loanId: String) {
        viewModelScope.launch {
            // Элигибельность кандидата по свежей истории экрана: сторона,
            // валюта, открытый остаток и реальная смена раскладки.
            val rows = uiState.value.history
            val eligible = eligibleDebtTargets(rows, repaymentId)
            if (eligible.none { it.op.id == loanId }) return@launch
            val repaymentOp = rows.firstOrNull { it.op.id == repaymentId }?.op ?: return@launch

            // Погашение по записи: жива ли, тот же контрагент и не устарела ли
            // с момента показа («тот же человек» проверяется здесь — у истории
            // экрана контрагента своего поля контрагента нет).
            val transaction = transactionDao.byId(repaymentId) ?: return@launch
            if (transaction.deleted || transaction.counterpartyId != counterpartyId) return@launch
            if (transaction.updatedAt != repaymentOp.updatedAt) return@launch
            // Цель тоже по записи: живой долг того же контрагента того же вида.
            val loanKind = when (repaymentOp.kind) {
                DebtOpKind.REPAY_IN -> DebtOpKind.LEND
                else -> DebtOpKind.BORROW
            }
            val loan = transactionDao.byId(loanId) ?: return@launch
            if (loan.deleted || loan.counterpartyId != counterpartyId) return@launch
            val expectedType = when (loanKind) {
                DebtOpKind.LEND -> TxType.DEBT_LEND
                else -> TxType.DEBT_BORROW
            }
            if (TxType.fromWire(loan.type) != expectedType) return@launch

            val linked = transaction.copy(
                debtTargetId = loanId,
                updatedAt = System.currentTimeMillis(),
            )
            transactionDao.upsert(linked)
            syncEngine.uploadTransaction(linked)
        }
    }

    private val _deleteState = MutableStateFlow<DeleteRequest?>(null)
    val deleteState: StateFlow<DeleteRequest?> = _deleteState.asStateFlow()

    /** Клик по «Удалить»: сначала проверка — история или остаток запрещают. */
    fun requestDelete() {
        viewModelScope.launch {
            val blocked = transactionDao.hasActiveForCounterparty(counterpartyId) ||
                debtAdjustmentDao.hasActiveForCounterparty(counterpartyId) ||
                uiState.value.summaries.any { it.balanceMinor != 0L }
            _deleteState.value = DeleteRequest(blocked = blocked)
        }
    }

    data class DeleteRequest(val blocked: Boolean)

    fun dismissDelete() {
        _deleteState.value = null
    }

    /** Удаление разрешено: мягкое удаление контрагента и синхронизация. */
    fun confirmDelete() {
        _deleteState.value = null
        viewModelScope.launch {
            val current = uiState.value.counterparty ?: return@launch
            val deleted = current.copy(deleted = true, updatedAt = System.currentTimeMillis())
            counterpartyDao.upsert(deleted)
            syncEngine.uploadCounterparty(deleted)
        }
    }

    fun toggleArchive() {
        viewModelScope.launch {
            val current = uiState.value.counterparty ?: return@launch
            val updated = current.copy(archived = !current.archived, updatedAt = System.currentTimeMillis())
            counterpartyDao.upsert(updated)
            syncEngine.uploadCounterparty(updated)
        }
    }
}
