package com.expeysi.app.ui.debts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.AuthRepository
import com.expeysi.app.data.LastTransactionSelectionStore
import com.expeysi.app.data.SelectedBalanceStore
import com.expeysi.app.data.db.AccountDao
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceDao
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CounterpartyDao
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.CurrencyDao
import com.expeysi.app.data.db.DebtAdjustmentDao
import com.expeysi.app.data.db.TransactionDao
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.data.sync.SyncEngine
import com.expeysi.app.domain.BalanceCalculator
import com.expeysi.app.domain.Currency
import com.expeysi.app.domain.DebtCalculator
import com.expeysi.app.domain.Money
import com.expeysi.app.domain.TxSum
import com.expeysi.app.domain.TxType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlin.math.abs

internal fun preferredDebtAccount(accounts: List<AccountEntity>, balance: String?, recent: String?): String? {
    val matching = accounts.filter { it.balanceId == balance }.ifEmpty { accounts }
    return matching.firstOrNull { it.id == recent }?.id ?: matching.firstOrNull()?.id
}

internal fun matchesRepayment(source: TxType, repayment: TxType): Boolean = when (source) {
    TxType.DEBT_LEND -> repayment == TxType.DEBT_REPAY_IN
    TxType.DEBT_BORROW -> repayment == TxType.DEBT_REPAY_OUT
    else -> false
}

/**
 * Быстрая доля погашения в точных минорных единицах: floor(остаток × percent / 100),
 * чтобы доля не превышала долг ни на одну минорную единицу.
 */
internal fun repaymentQuickAmount(payableMinor: Long, percent: Int): Long {
    if (payableMinor <= 0L) return 0L
    return payableMinor * percent / 100L
}

/**
 * Единая форма долговых операций: выдать долг, взять в долг, погасить.
 * Kind записи выводится из направления денег и текущего знака остатка
 * ([DebtCalculator.kindFor]); правка сохраняет исходный kind, пока
 * направление не переведено. Перепогашение, уводящее остаток через ноль
 * в другую сторону, подтверждается предупреждением ([FlipPreview]).
 * Смена счёта на счёт другой валюты при введённой сумме подтверждается
 * до записи операции ([PendingAccountChange]).
 * Одноразовый флаг маршрута ([consumeOpenDeleteConfirmation]) со ссылки
 * «Отменить погашение» карточки открывает подтверждение удаления сразу:
 * форма под ним остаётся обычной правкой, сам флаг ничего не удаляет.
 */
@HiltViewModel
class DebtOperationViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val accountDao: AccountDao,
    private val balanceDao: BalanceDao,
    currencyDao: CurrencyDao,
    counterpartyDao: CounterpartyDao,
    private val transactionDao: TransactionDao,
    private val debtAdjustmentDao: DebtAdjustmentDao,
    private val selectionStore: LastTransactionSelectionStore,
    selectedBalanceStore: SelectedBalanceStore,
    private val undoHub: DebtsUndoHub,
    private val syncEngine: SyncEngine,
    authRepository: AuthRepository,
) : ViewModel() {

    /** Правка записи: null — создание. */
    private val editId: String? = savedStateHandle["transactionId"]

    /** Контрагент маршрута: пустой — выбор в форме. */
    private val routeCounterpartyId: String = savedStateHandle.get<String>("counterpartyId").orEmpty()

    /** Направление маршрута: применяется при создании. */
    private val routeDirection: DebtDirection = DebtDirection.fromWire(savedStateHandle.get<String>("direction"))

    /** Фиксированная валюта («Погасить»): счета правятся только в ней. */
    private val fixedCurrency: String = savedStateHandle.get<String>("currency").orEmpty()

    /**
     * Сумма маршрута: префил погашения в минорных единицах (как и remaining
     * у корректировок) или пустая строка.
     */
    private val routeAmountMinor: Long =
        savedStateHandle.get<String>("amount").orEmpty().toLongOrNull() ?: 0L

    /**
     * Цель погашения маршрута: id выдачи или займа, который возврат со строки
     * истории уменьшает; пусто — погашение без привязки.
     */
    private val routeTargetId: String = savedStateHandle.get<String>("targetId").orEmpty()

    /**
     * Одноразовый заход по маршруту со ссылки «Отменить погашение»:
     * подтверждение удаления открывается сразу при входе. Флаг ничего
     * не удаляет — решение принимает человек в диалоге
     * ([consumeOpenDeleteConfirmation]); потреблённый один раз, он не
     * показывает подтверждение повторно — ни на отмене, ни на возврате
     * на форму, ни после смерти процесса.
     */
    private var openDeleteConfirmation: Boolean =
        savedStateHandle.get<String>("confirmDelete").orEmpty() == "true"

    private val userId: String = authRepository.userId ?: "local"

    /** Исходная запись при правке: kind и срок живут до смены направления. */
    private var original: TransactionEntity? = null

    /** Исходная запись в потоке: превью удаления синхронизируется с загрузкой правки. */
    private val originalState = MutableStateFlow<TransactionEntity?>(null)
    private var originalDirection: DebtDirection? = null

    val isEdit: Boolean = editId != null
    val isRepaymentRoute = !isEdit && fixedCurrency.isNotEmpty()
    val recentCounterpartyId = MutableStateFlow(selectionStore.counterpartyId(userId)).asStateFlow()
    val linkedRepayments = transactionDao.observeActive().map { rows ->
        if (editId == null) 0 else rows.count { it.debtTargetId == editId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Маршрут ждёт конкретную операцию-цель: пока её остаток ноль, сохранение недоступно. */
    val targetRequired: Boolean = routeTargetId.isNotEmpty()

    /**
     * Отложенная смена счёта на счёт другой валюты при введённой сумме:
     * запись уйдёт в новую валюту, поэтому выбор применяется только после
     * явного подтверждения ([confirmAccountChange]).
     */
    data class PendingAccountChange(val accountId: String, val currentCurrency: String, val newCurrency: String)

    private val _pendingAccountChange = MutableStateFlow<PendingAccountChange?>(null)
    val pendingAccountChange: StateFlow<PendingAccountChange?> = _pendingAccountChange.asStateFlow()

    private val zone: ZoneId = ZoneId.systemDefault()

    private val _amountText = MutableStateFlow("")
    val amountText: StateFlow<String> = _amountText.asStateFlow()

    private val _selectedAccountId = MutableStateFlow<String?>(null)
    val selectedAccountId: StateFlow<String?> = _selectedAccountId.asStateFlow()

    /** Выбранный контрагент: null — ещё не выбран. */
    private val _counterpartyId = MutableStateFlow<String?>(null)
    val counterpartyId: StateFlow<String?> = _counterpartyId.asStateFlow()

    private val _direction = MutableStateFlow(DebtDirection.OUT)
    val direction: StateFlow<DebtDirection> = _direction.asStateFlow()

    private val _dueDate = MutableStateFlow<LocalDate?>(null)
    val dueDate: StateFlow<LocalDate?> = _dueDate.asStateFlow()

    private val _date = MutableStateFlow(LocalDate.now(zone))
    val date: StateFlow<LocalDate> = _date.asStateFlow()

    private val _time = MutableStateFlow(LocalTime.now(zone).withSecond(0).withNano(0))
    val time: StateFlow<LocalTime> = _time.asStateFlow()

    private val _note = MutableStateFlow("")
    val note: StateFlow<String> = _note.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    /** Контрагент задан маршрутом или правится: строка только для чтения, без выбора. */
    val counterpartyLocked: Boolean = isEdit || routeCounterpartyId.isNotEmpty()

    /** Тексты предупреждения о перепогашении: было и станет, в минорных единицах. */
    data class FlipPreview(val before: Long, val after: Long)

    private val _showFlipWarning = MutableStateFlow<FlipPreview?>(null)
    val showFlipWarning: StateFlow<FlipPreview?> = _showFlipWarning.asStateFlow()

    /** Остаток конкретной выдачи может измениться после синхронизации. */
    data class TargetPreview(val id: String, val date: Long, val amountMinor: Long, val remainingMinor: Long)

    /** Сумма и kind к сохранению; собирается при клике «Сохранить». */
    private data class PendingSave(
        val type: TxType,
        val amountMinor: Long,
        val counterpartyId: String,
        val accountId: String,
    )

    private var pending: PendingSave? = null

    /** Активные счета для шторки выбора. */
    val accounts: StateFlow<List<AccountEntity>> = accountDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Валюты счёта — валюта его баланса; карта балансов по id. */
    val balances: StateFlow<Map<String, BalanceEntity>> = balanceDao.observeAll()
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Активные контрагенты для шторки выбора. */
    val counterparties: StateFlow<List<CounterpartyEntity>> = counterpartyDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Символы валют справочника: код → символ. */
    val currencySymbols: StateFlow<Map<String, String>> = currencyDao.observeAll()
        .map { list -> list.associate { it.code to it.symbol } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Текущие остатки счетов для подписей строк выбора счёта. */
    val accountBalances: StateFlow<Map<String, Long>> = combine(
        accountDao.observeActive(),
        transactionDao.observeActive(),
    ) { accounts, transactions ->
        accounts.associate { account ->
            val sums = transactions
                .filter { it.accountId == account.id && it.id != editId }
                .map { TxSum(TxType.fromWire(it.type), it.amountMinor) }
            account.id to BalanceCalculator.balanceMinor(account.openingBalanceMinor, sums)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Счёта и карта балансов: валюты операций резолвятся по их счетам. */
    private val reference = combine(
        accountDao.observeActive(),
        balanceDao.observeAll(),
    ) { accounts, balances -> accounts to balances.associateBy { it.id } }

    val target: StateFlow<TargetPreview?> = if (routeTargetId.isEmpty()) {
        MutableStateFlow(null)
    } else {
        combine(reference, transactionDao.observeActive(), debtAdjustmentDao.observeAll()) { ref, rows, adjustments ->
            val codes = ref.first.associate { it.id to currencyCodeOfAccount(it, ref.second) }
            val transactions = rows.filter {
                it.counterpartyId == routeCounterpartyId && codes[it.accountId] == fixedCurrency
            }
            val source = transactions.firstOrNull { it.id == routeTargetId } ?: return@combine null
            val expected = if (routeDirection == DebtDirection.IN) TxType.DEBT_LEND else TxType.DEBT_BORROW
            if (TxType.fromWire(source.type) != expected) return@combine null
            val ops = transactions.mapNotNull { CounterpartyDebtHistory.transactionOp(it, fixedCurrency) } +
                adjustments.filter {
                    !it.deleted && it.counterpartyId == routeCounterpartyId && it.currencyCode == fixedCurrency
                }.map(CounterpartyDebtHistory::adjustmentOp)
            val ordered = ops.sortedWith(compareBy({ it.date }, { it.updatedAt }, { it.id }))
            val remaining = CounterpartyDebtHistory.opRemainders(ordered)[routeTargetId] ?: 0L
            TargetPreview(source.id, source.date, source.amountMinor, remaining)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

    /**
     * Остаток пары «выбранный контрагент × валюта выбранного счёта» без
     * правимой записи: kind, срок и предупреждение перепогашения считаются
     * по нему. Сюда входят и корректировки контрагента. Без контрагента
     * или счёта — ноль: форма ещё собирается.
     */
    val liveBalance: StateFlow<Long> = combine(
        reference,
        _counterpartyId,
        _selectedAccountId,
        transactionDao.observeActive(),
        debtAdjustmentDao.observeAll(),
    ) { reference, counterpartyId, selectedAccountId, transactions, adjustments ->
        val (accounts, balancesById) = reference
        val currencyByAccount = accounts.associate { it.id to currencyCodeOfAccount(it, balancesById) }
        val currencyCode = accounts.firstOrNull { it.id == selectedAccountId }
            ?.let { currencyCodeOfAccount(it, balancesById) }
            .orEmpty()
        if (currencyCode.isEmpty() || counterpartyId.isNullOrEmpty()) {
            0L
        } else {
            DebtCalculator.balanceOf(
                DebtCalculator.transactionDeltas(
                    transactions.filterNot { it.id == editId },
                    { currencyByAccount[it].orEmpty() },
                ) + DebtCalculator.adjustmentDeltas(adjustments),
                counterpartyId,
                currencyCode,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /**
     * Превью удаления записи: остаток пары «контрагент × валюта записи» до
     * и после мягкого удаления — каскада нет, привязанные погашения остаются
     * и продолжают влиять на остаток. Считается в валюте исходной записи,
     * а не в валюте выбранного счёта; не правка — null. Погашению, кроме
     * того, названы его сумма и весь раздел: доли уходили и в другие долги,
     * отмена вернёт их все.
     */
    data class DeletePreview(
        val beforeMinor: Long,
        val afterMinor: Long,
        val currencyCode: String,
        /** Сумма погашения без знака; null — удаляется не погашение. */
        val repaymentAmountMinor: Long? = null,
        /** Долги с ненулевыми долями платежа: весь раздел, включая начальные остатки. */
        val covers: List<CounterpartyDebtHistory.DebtRepaymentCover> = emptyList(),
    )

    val deletePreview: StateFlow<DeletePreview?> = combine(
        originalState,
        reference,
        transactionDao.observeActive(),
        debtAdjustmentDao.observeAll(),
    ) { removed, reference, rows, adjustments ->
        val tx = removed ?: return@combine null
        val (accounts, balancesById) = reference
        val currencyByAccount = accounts.associate { it.id to currencyCodeOfAccount(it, balancesById) }
        val currencyCode = currencyByAccount[tx.accountId] ?: return@combine null
        if (tx.counterpartyId.isEmpty()) return@combine null
        val type = TxType.fromWire(tx.type)
        val isRepayment = type == TxType.DEBT_REPAY_IN || type == TxType.DEBT_REPAY_OUT
        // Раздел погашения: операции его пары «контрагент × валюта» в том же
        // наборе, что показывает экран контрагента, — с самим погашением.
        val covers = if (isRepayment) {
            val pairOps = rows
                .filter {
                    it.counterpartyId == tx.counterpartyId &&
                        currencyByAccount[it.accountId] == currencyCode
                }
                .mapNotNull { CounterpartyDebtHistory.transactionOp(it, currencyCode) } +
                adjustments.filter {
                    !it.deleted && it.counterpartyId == tx.counterpartyId &&
                        it.currencyCode == currencyCode
                }.map(CounterpartyDebtHistory::adjustmentOp)
            CounterpartyDebtHistory.repaymentCovers(pairOps, tx.id)
        } else {
            emptyList()
        }
        val deltas = DebtCalculator.transactionDeltas(
            rows,
            { accountId -> currencyByAccount[accountId].orEmpty() },
        ) + DebtCalculator.adjustmentDeltas(adjustments)
        val pairBalance = DebtCalculator.balanceOf(deltas, tx.counterpartyId, currencyCode)
        val selfDelta = DebtCalculator.transactionDelta(type, tx.amountMinor) ?: 0L
        DeletePreview(
            beforeMinor = pairBalance,
            afterMinor = pairBalance - selfDelta,
            currencyCode = currencyCode,
            repaymentAmountMinor = if (isRepayment) abs(tx.amountMinor) else null,
            covers = covers,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Потребление флага маршрута: пока «confirmDelete» живёт в handle,
        // смерть процесса до диалога вернула бы подтверждение поверх
        // уже закрытой формы. После чтения маршрут помечается пустым.
        if (savedStateHandle.get<String>("confirmDelete") != null) {
            savedStateHandle["confirmDelete"] = ""
        }
        if (editId != null) {
            viewModelScope.launch {
                transactionDao.byId(editId)?.let { tx ->
                    original = tx
                    originalState.value = tx
                    val type = TxType.fromWire(tx.type)
                    _direction.value = if (DebtCalculator.isOutgoing(type)) DebtDirection.OUT else DebtDirection.IN
                    originalDirection = _direction.value
                    _amountText.value = Money.formatInput(Money.formatAuto(tx.amountMinor))
                    _selectedAccountId.value = tx.accountId
                    _counterpartyId.value = tx.counterpartyId
                    _date.value = Instant.ofEpochMilli(tx.date).atZone(zone).toLocalDate()
                    _time.value = Instant.ofEpochMilli(tx.date).atZone(zone).toLocalTime().withSecond(0).withNano(0)
                    _note.value = tx.note
                    _dueDate.value = tx.dueDate?.let { due ->
                        Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
                    }
                }
            }
        } else {
            _direction.value = routeDirection
            _counterpartyId.value = routeCounterpartyId.ifEmpty { null }
            if (routeAmountMinor > 0) {
                _amountText.value = Money.formatInput(Money.formatAuto(routeAmountMinor))
            }
            viewModelScope.launch {
                // Счёт: фиксированная валюта сужает выбор; «последний
                // использованный» берётся, только если он из нужной валюты.
                val balancesById = balanceDao.observeAll().first().associateBy { it.id }
                val candidates = accountDao.listActive()
                    .filter { fixedCurrency.isEmpty() || currencyCodeOfAccount(it, balancesById) == fixedCurrency }
                _selectedAccountId.compareAndSet(null, preferredDebtAccount(
                    candidates, selectedBalanceStore.selectedId.value, selectionStore.accountId(userId),
                ))
                // Контрагент: в общей форме без маршрута подставляется
                // последний успешно сохранённый контрагент текущего
                // пользователя, пока он активен — не удалён и не в архиве.
                // compareAndSet не затирает контрагента маршрута, ручной
                // выбор в шторке и возврат нового контрагента из формы.
                val recent = selectionStore.counterpartyId(userId)
                if (recent != null) {
                    val counterparty = counterpartyDao.byId(recent)
                    if (counterparty != null && !counterparty.deleted && !counterparty.archived) {
                        _counterpartyId.compareAndSet(null, recent)
                    }
                }
            }
        }
    }

    /** Счета для шторки: валюта фиксирована — остаются только её счета. */
    fun pickableAccounts(): List<AccountEntity> = if (fixedCurrency.isEmpty()) {
        accounts.value
    } else {
        accounts.value.filter { currencyCodeOfAccount(it, balances.value) == fixedCurrency }
    }

    /**
     * Выбор счёта: сохраняется только валидный счёт — живой и в валюте
     * маршрута («Погасить»); недействительный отбрасывается, прежний
     * действовавший остаётся. Смена валюты при введённой сумме не применяется
     * сразу: операция запишется в новой валюте, поэтому выбор откладывается
     * до явного подтверждения до записи. true — счёт применён или ожидает
     * подтверждения.
     */
    fun onAccountSelect(id: String): Boolean {
        val account = accounts.value.firstOrNull { it.id == id } ?: return false
        val newCurrency = currencyCodeOfAccount(account, balances.value)
        if (fixedCurrency.isNotEmpty() && newCurrency != fixedCurrency) return false
        val currentCurrency = selectedAccountId.value
            ?.let { currentId -> accounts.value.firstOrNull { it.id == currentId } }
            ?.let { currencyCodeOfAccount(it, balances.value) }
            ?: Currency.DEFAULT
        val enteredAmount = Money.parseToMinor(_amountText.value) ?: 0L
        if (enteredAmount > 0L && newCurrency != currentCurrency) {
            _pendingAccountChange.value = PendingAccountChange(id, currentCurrency, newCurrency)
            return true
        }
        applyAccountSelection(id)
        return true
    }

    /** Подтвердили смену валюты: счёт применяется, введённая сумма остаётся. */
    fun confirmAccountChange() {
        val change = _pendingAccountChange.value
        _pendingAccountChange.value = null
        change?.let { applyAccountSelection(it.accountId) }
    }

    /** Сменили решение: прежний действовавший счёт остаётся. */
    fun cancelAccountChange() {
        _pendingAccountChange.value = null
    }

    private fun applyAccountSelection(id: String) {
        _selectedAccountId.value = id
        if (fixedCurrency.isEmpty()) selectionStore.selectAccount(userId, id)
    }

    fun onCounterpartySelect(id: String) {
        _counterpartyId.value = id
    }

    fun onAmountChange(value: String) {
        _amountText.value = Money.formatInput(value)
    }

    /** Быстрая доля погашения: точная минорная сумма в поле ввода. */
    fun onQuickAmount(minor: Long) {
        if (minor > 0L) _amountText.value = Money.formatInput(Money.formatAuto(minor))
    }

    /** Смена направления: счёт, сумма и срок остаются, kind пересчитается. */
    fun onDirectionChange(value: DebtDirection) {
        if (isRepaymentRoute) return
        _direction.value = value
    }

    fun onDatePick(utcMidnightMillis: Long) {
        _date.value = Instant.ofEpochMilli(utcMidnightMillis).atZone(ZoneId.of("UTC")).toLocalDate()
    }

    fun onTimePick(hour: Int, minute: Int) {
        _time.value = LocalTime.of(hour, minute)
    }

    fun onDueDatePick(utcMidnightMillis: Long) {
        _dueDate.value = Instant.ofEpochMilli(utcMidnightMillis).atZone(ZoneId.of("UTC")).toLocalDate()
    }

    fun clearDueDate() {
        _dueDate.value = null
    }

    fun onNoteChange(value: String) {
        _note.value = value
    }

    /**
     * Kind записи к сохранению: правка без смены направления хранит
     * исходный kind — частично погашенный долг не «переименовывается»
     * в выданный долг из-за изменившегося знака остатка; новая запись
     * и правка со сменой направления выводят kind заново из направления
     * денег и знака остатка ([DebtCalculator.editKind]).
     */
    fun operationKind(liveBalanceMinor: Long): TxType {
        val original = original
        // У новой записи исходного kind нет: оригинальный тип в editKind
        // всегда игнорируется, потому что kind выводится заново.
        val directionChanged = !isEdit ||
            original == null ||
            originalDirection != _direction.value
        return DebtCalculator.editKind(
            originalType = original?.let { TxType.fromWire(it.type) } ?: TxType.DEBT_LEND,
            directionChanged = directionChanged,
            outgoing = _direction.value == DebtDirection.OUT,
            balanceMinor = liveBalanceMinor,
        )
    }

    /** Строка «Срок возврата» видна: запись углубляет долг или правка с уже заданным сроком. */
    fun dueDateVisible(liveBalanceMinor: Long): Boolean {
        val kind = operationKind(liveBalanceMinor)
        if (kind == TxType.DEBT_LEND || kind == TxType.DEBT_BORROW) return true
        // Правка без смены направления не должна терять сохранённый срок.
        return isEdit && original?.dueDate != null && _direction.value == originalDirection
    }

    /** Разрешено сохранение: сумма, счёт и контрагент заданы, валюта не нарушена. */
    val canSave: StateFlow<Boolean> = combine(
        _amountText,
        accounts,
        _selectedAccountId,
        combine(_counterpartyId, counterparties) { id, people -> id?.takeIf { people.any { it.id == id } } },
        balances,
    ) { amountText, accountsList, selectedAccountId, counterpartyId, balancesById ->
        val amount = Money.parseToMinor(amountText) ?: return@combine false
        if (amount <= 0) return@combine false
        val account = accountsList.firstOrNull { it.id == selectedAccountId } ?: return@combine false
        if (counterpartyId.isNullOrEmpty()) return@combine false
        if (fixedCurrency.isNotEmpty() && currencyCodeOfAccount(account, balancesById) != fixedCurrency) {
            return@combine false
        }
        true
    }.combine(target) { valid, preview ->
        valid && (routeTargetId.isEmpty() || (preview?.remainingMinor ?: 0L) > 0L)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /**
     * Проверка перепогашения перед записью: после операции остаток уходит
     * через ноль в другую сторону — сначала предупреждение.
     */
    fun save() {
        if (!canSave.value) return
        val before = liveBalance.value
        val amount = Money.parseToMinor(_amountText.value) ?: return
        val counterpartyId = _counterpartyId.value ?: return
        val accountId = _selectedAccountId.value ?: return
        val type = operationKind(before)
        val delta = DebtCalculator.transactionDelta(type, amount) ?: 0L
        val after = before + delta
        if (DebtCalculator.flipsSign(before, after)) {
            _showFlipWarning.value = FlipPreview(before, after)
            pending = PendingSave(type, amount, counterpartyId, accountId)
            return
        }
        persist(type, amount, counterpartyId, accountId)
    }

    /** Нажали «Сохранить всё равно»: записываем отложенную операцию. */
    fun confirmFlip() {
        val confirmed = pending
        _showFlipWarning.value = null
        if (confirmed != null) {
            persist(confirmed.type, confirmed.amountMinor, confirmed.counterpartyId, confirmed.accountId)
        }
    }

    fun dismissFlip() {
        _showFlipWarning.value = null
        pending = null
    }

    private fun persist(type: TxType, amountMinor: Long, counterpartyId: String, accountId: String) {
        viewModelScope.launch {
            // Долговая запись: категория и ноги перевода ей не нужны, срок —
            // только у выданного и взятого долга; у погашений его нет.
            val deepensDebt = type == TxType.DEBT_LEND || type == TxType.DEBT_BORROW
            val dueMillis = if (deepensDebt) {
                _dueDate.value?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
            } else {
                null
            }
            val candidate = original?.debtTargetId ?: target.value?.id
            val debtTargetId = candidate?.let { id ->
                val source = transactionDao.byId(id) ?: return@let null
                val sourceAccount = accountDao.byId(source.accountId) ?: return@let null
                val destination = accountDao.byId(accountId) ?: return@let null
                id.takeIf {
                    !source.deleted && source.counterpartyId == counterpartyId &&
                        currencyCodeOfAccount(sourceAccount, balances.value) ==
                        currencyCodeOfAccount(destination, balances.value) &&
                        matchesRepayment(TxType.fromWire(source.type), type)
                }
            }
            val transaction = TransactionEntity(
                id = editId ?: UUID.randomUUID().toString(),
                type = type.wire,
                amountMinor = amountMinor,
                accountId = accountId,
                categoryId = "",
                date = dateMillis(),
                note = _note.value.trim(),
                counterpartyId = counterpartyId,
                dueDate = dueMillis,
                debtTargetId = debtTargetId,
                updatedAt = System.currentTimeMillis(),
            )
            transactionDao.upsert(transaction)
            syncEngine.uploadTransaction(transaction)
            // Явный результат сохранения погашения: вид события решает
            // фактический остаток пары сразу после записи. Остаток до записи
            // тут не читается: за время формы его правили синх или другое
            // устройство, а liveBalance мог их ещё не увидеть — по устаревшему
            // значению частичное погашение попадало в закрытие, и отмена
            // предлагалась дважды: событием и свёрткой экрана контрагента.
            if (editId == null) {
                val balancesById = balanceDao.observeAll().first().associateBy { it.id }
                val currencyCode = accountDao.byId(accountId)
                    ?.let { currencyCodeOfAccount(it, balancesById) }
                    ?: Currency.DEFAULT
                val pairBalanceMinor = freshPairBalanceMinor(counterpartyId, currencyCode)
                savedRepaymentUndoEvent(
                    type = type,
                    counterpartyId = counterpartyId,
                    opId = transaction.id,
                    actionUpdatedAt = transaction.updatedAt,
                    pairBalanceMinorAfter = pairBalanceMinor,
                    paymentAmountMinor = abs(transaction.amountMinor),
                    currencyCode = currencyCode,
                )?.let(undoHub::publish)
            }
            // Последний использованный контрагент запоминается при создании;
            // правка ранее сохранённого выбора не затирает.
            if (editId == null) {
                selectionStore.selectCounterparty(userId, counterpartyId)
            }
            _saved.value = true
        }
    }

    private fun dateMillis(): Long = LocalDateTime.of(_date.value, _time.value)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    /**
     * Фактический остаток пары «контрагент × валюта» из базы на момент
     * вызова: одноразовые чтения вместо потоков, чтобы классификация события
     * шла по свежим правкам — синк мог прийти, пока форма была открыта.
     * Правимая запись исключается, но у создания её нет.
     */
    private suspend fun freshPairBalanceMinor(counterpartyId: String, currencyCode: String): Long {
        val balancesById = balanceDao.observeAll().first().associateBy { it.id }
        val currencyByAccount = accountDao.observeActive().first()
            .associate { it.id to currencyCodeOfAccount(it, balancesById) }
        val deltas = DebtCalculator.transactionDeltas(
            transactionDao.observeActive().first().filterNot { it.id == editId },
            { accountId -> currencyByAccount[accountId].orEmpty() },
        ) + DebtCalculator.adjustmentDeltas(debtAdjustmentDao.observeAll().first())
        return DebtCalculator.balanceOf(deltas, counterpartyId, currencyCode)
    }

    /**
     * Подтверждение удаления ждёт первого показа: true ровно один раз —
     * при входе со ссылки «Отменить погашение» ([openDeleteConfirmation]).
     */
    fun consumeOpenDeleteConfirmation(): Boolean {
        val open = openDeleteConfirmation
        openDeleteConfirmation = false
        return open
    }

    fun delete() {
        viewModelScope.launch {
            val tx = original ?: return@launch
            val deleted = tx.copy(deleted = true, updatedAt = System.currentTimeMillis())
            transactionDao.upsert(deleted)
            syncEngine.uploadTransaction(deleted)
            // Явный результат удаления: экран контрагента предложит вернуть
            // запись. Отмена вернёт её, только если с тех пор не правили.
            undoHub.publish(
                DebtUndoEvent.Deleted(
                    counterpartyId = tx.counterpartyId,
                    opId = deleted.id,
                    isAdjustment = false,
                    actionUpdatedAt = deleted.updatedAt,
                ),
            )
            _saved.value = true
        }
    }
}
