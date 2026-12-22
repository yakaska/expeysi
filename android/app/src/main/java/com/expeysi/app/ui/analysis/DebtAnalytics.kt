package com.expeysi.app.ui.analysis

import androidx.lifecycle.ViewModel
import com.expeysi.app.data.db.AccountDao
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceDao
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CounterpartyDao
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.CurrencyDao
import com.expeysi.app.data.db.CurrencyEntity
import com.expeysi.app.data.db.DebtAdjustmentDao
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionDao
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.DebtCalculator
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.debts.CounterpartyDebtHistory
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.debts.currencyCodeOfAccount
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/**
 * Отчёт по долгам для «Анализа финансов»: снимок остатков и просрочек на
 * конец периода плюс потоки наличных и списания за период, всё в одной
 * валюте — валюте выбранного баланса. Снимок смотрит все счета этой валюты
 * (в том числе других балансов) и не зависит от фильтра счетов; потоки денег
 * считаются только по счетам выбранного баланса в рамках ручного выбора.
 */
data class DebtReport(
    /** Символ валюты отчёта; справочник валют есть — иначе сам код. */
    val symbol: String,
    /** Код валюты отчёта, ISO 4217: валюта выбранного баланса. */
    val code: String,
    /** Снимок на конец периода: суммарно контрагенты должны. */
    val owedToMe: Long,
    /** Снимок на конец периода: суммарно должен я. */
    val iOwe: Long,
    /** Выдано контрагентам за период [start, endExclusive). */
    val lent: Long,
    /** Взято у контрагентов за период. */
    val borrowed: Long,
    /** Получено погашений за период. */
    val returnedToMe: Long,
    /** Отправлено погашений за период. */
    val returnedByMe: Long,
    /**
     * Списания их долга за период, модуль суммы: все списания в валюте
     * отчёта, включая не учтённые в отчётах (countInStats роли не играет);
     * начальные остатки — не списания, в величину не попадают.
     */
    val writtenOffTheirs: Long,
    /** Списания моего долга за период, те же правила, что у [writtenOffTheirs]. */
    val writtenOffMine: Long,
    /**
     * Ненулевые контрагенты в валюте отчёта, включая архивных:
     * просроченные первыми, дальше по убыванию модуля остатка.
     */
    val people: List<DebtPerson>,
)

/**
 * Контрагент в отчёте по долгам. Сторону задаёт знак [balance]: плюс —
 * контрагент должен, минус — должен он; у нуля строки нет. Все прочие
 * величины — модули, положительны.
 */
data class DebtPerson(
    val id: String,
    val name: String,
    /** Знаковый остаток пары «контрагент × валюта» на конец периода. */
    val balance: Long,
    /**
     * Просроченная часть этого же остатка: открытые после FIFO-аллокации
     * долги со стороны знака [balance], чей срок прошёл к дате конца
     * периода, срезанные модулем остатка. Прошедшие платежи просрочку не
     * прячут: аллокация идёт только по записям до конца периода.
     */
    val overdue: Long,
)

/**
 * Чистый расчёт отчёта по долгам одной валюты; именованные параметры — для
 * юнит-тестов. Приходят списки из DAO без предфильтрации: удалённые записи
 * и не-долговые типы отсекаются здесь.
 *
 * Снимок остатков считается до конца периода ([endExclusive]), но не дальше
 * настоящего момента ([nowMillis]) — будущее не предсказуемо; включает
 * прошлые периоды, начальные остатки, погашения и списания. Просрочка
 * переиспользует FIFO-логику истории контрагента
 * ([CounterpartyDebtHistory.opRemainders]) и считается на ту же дату.
 *
 * Потоки наличных ([DebtReport.lent]…[DebtReport.returnedByMe]) и списания
 * ([DebtReport.writtenOffTheirs], [DebtReport.writtenOffMine]) — за период
 * [start, endExclusive) без ограничений сверху настоящим моментом.
 *
 * Баланс [balanceId] не найден — пустой отчёт.
 */
internal fun calculateDebtReport(
    balanceId: String,
    start: Long?,
    endExclusive: Long?,
    accountIds: Set<String>?,
    transactions: List<TransactionEntity>,
    adjustments: List<DebtAdjustmentEntity>,
    accounts: List<AccountEntity>,
    balances: List<BalanceEntity>,
    counterparties: List<CounterpartyEntity>,
    currencies: List<CurrencyEntity>,
    nowMillis: Long,
    zone: ZoneId,
): DebtReport {
    val balance = balances.firstOrNull { it.id == balanceId } ?: return emptyDebtReport()
    val currencyCode = balance.currencyCode
    val symbol = currencies.firstOrNull { it.code == currencyCode }?.symbol ?: currencyCode

    // Снимок ограничен концом периода, но не уходит в будущее.
    val asOfMillis = endExclusive?.coerceAtMost(nowMillis) ?: nowMillis
    // Просрочка сравнивается по локальной дате «на конец периода»: для
    // текущего периода это сегодня, у прошедшего — день его конца. Сам день
    // срока ещё не просрочен (DebtCalculator.isOverdue).
    val asOfStartMillis = Instant.ofEpochMilli(asOfMillis).atZone(zone).toLocalDate()
        .atStartOfDay(zone).toInstant().toEpochMilli()

    val balancesById = balances.associateBy { it.id }
    // Валюта счёта — валюта его баланса; у удалённых балансов она тоже
    // резолвится, чтобы старые долги не пропадали из отчёта.
    val currencyByAccount = accounts.associate { it.id to currencyCodeOfAccount(it, balancesById) }

    // Снимок: живые долговые записи валюты отчёта до конца периода —
    // прошлые периоды, начальные остатки, погашения и списания внутри.
    val snapshotTransactions = transactions
        .filterNot { it.deleted }
        .filter { TxType.fromWire(it.type).isDebt && it.counterpartyId.isNotEmpty() }
        .filter { currencyByAccount[it.accountId].orEmpty() == currencyCode }
        .filter { it.date < asOfMillis }
    val snapshotAdjustments = adjustments
        .filterNot { it.deleted }
        .filter { it.currencyCode == currencyCode }
        .filter { it.date < asOfMillis }

    // Знаковый остаток пары «контрагент × валюта»: плюс — контрагент
    // должен, минус — должен он, ноль — расчёты закрыты.
    val pairBalances: Map<String, Long> = (
        DebtCalculator.transactionDeltas(snapshotTransactions) { currencyCode } +
            DebtCalculator.adjustmentDeltas(snapshotAdjustments)
        )
        .groupBy { it.counterpartyId }
        .mapValues { (_, deltas) -> deltas.sumOf { it.deltaMinor } }

    // Операции пары для FIFO-аллокации. По контрагентам группируем здесь:
    // [CounterpartyDebtHistory.opRemainders] аллоцирует в пределах одного
    // списка, а долги разных людей одной валюты гасить друг другом нельзя.
    val opsByCounterparty: Map<String, List<CounterpartyDebtHistory.DebtOp>> = (
        snapshotTransactions.mapNotNull { tx ->
            CounterpartyDebtHistory.transactionOp(tx, currencyCode)?.let { tx.counterpartyId to it }
        } + snapshotAdjustments.map { adj -> adj.counterpartyId to CounterpartyDebtHistory.adjustmentOp(adj) }
        )
        .groupBy({ it.first }, { it.second })

    val overdueByCounterparty: Map<String, Long> = opsByCounterparty.mapValues { (id, ops) ->
        overdueMinor(
            personOps = ops,
            netBalanceMinor = pairBalances[id] ?: 0L,
            asOfStartMillis = asOfStartMillis,
        )
    }

    fun inPeriod(date: Long): Boolean =
        (start == null || date >= start) && (endExclusive == null || date < endExclusive)

    // Скоуп потоков денег: счета выбранного баланса, пересечённые с ручным
    // выбором (null — все счета баланса). Пустой выбор — пустой скоуп,
    // потоки нулевые; выбор из другого баланса валюту отчёта не несёт.
    val scopeAccountIds: Set<String> = run {
        val balanceAccountIds = accounts.filter { it.balanceId == balanceId }.map { it.id }
        if (accountIds == null) {
            balanceAccountIds.toSet()
        } else {
            balanceAccountIds.filter { it in accountIds }.toSet()
        }
    }

    // Потоки наличных за период: только четыре долговых типа, остальные
    // типы (обычные доходы и расходы, переводы) в отчёт не входят.
    fun cashFlow(type: TxType): Long = transactions
        .filterNot { it.deleted }
        .filter { TxType.fromWire(it.type) == type && it.accountId in scopeAccountIds && inPeriod(it.date) }
        .sumOf { it.amountMinor }

    // Списания периода в валюте отчёта: без привязки к счетам (у
    // корректировки счёта нет) и без фильтра countInStats; знак задан
    // остатком на момент списания (DebtCalculator.writeOffDelta).
    val periodWriteOffs: List<DebtAdjustmentEntity> = adjustments
        .filterNot { it.deleted }
        .filter {
            it.currencyCode == currencyCode &&
                DebtAdjustmentKind.fromWire(it.kind) == DebtAdjustmentKind.WRITE_OFF &&
                inPeriod(it.date)
        }

    val people = counterparties
        .filterNot { it.deleted }
        .mapNotNull { counterparty ->
            val balanceMinor = pairBalances[counterparty.id] ?: return@mapNotNull null
            if (balanceMinor == 0L) return@mapNotNull null
            DebtPerson(
                id = counterparty.id,
                name = counterparty.name,
                balance = balanceMinor,
                overdue = overdueByCounterparty[counterparty.id] ?: 0L,
            )
        }
        // Просроченные первыми, дальше по убыванию модуля остатка; имя —
        // запасной ключ, чтобы порядок строк не дрожал.
        .sortedWith(
            compareByDescending<DebtPerson> { it.overdue > 0L }
                .thenByDescending { abs(it.balance) }
                .thenBy { it.name.lowercase() },
        )

    return DebtReport(
        symbol = symbol,
        code = currencyCode,
        owedToMe = people.filter { it.balance > 0L }.sumOf { it.balance },
        iOwe = people.filter { it.balance < 0L }.sumOf { -it.balance },
        lent = cashFlow(TxType.DEBT_LEND),
        borrowed = cashFlow(TxType.DEBT_BORROW),
        returnedToMe = cashFlow(TxType.DEBT_REPAY_IN),
        returnedByMe = cashFlow(TxType.DEBT_REPAY_OUT),
        writtenOffTheirs = periodWriteOffs.filter { it.amountMinor < 0L }.sumOf { -it.amountMinor },
        writtenOffMine = periodWriteOffs.filter { it.amountMinor > 0L }.sumOf { it.amountMinor },
        people = people,
    )
}

/** Пустой отчёт: баланса нет — показывать нечего. */
private fun emptyDebtReport(): DebtReport = DebtReport(
    symbol = "",
    code = "",
    owedToMe = 0L,
    iOwe = 0L,
    lent = 0L,
    borrowed = 0L,
    returnedToMe = 0L,
    returnedByMe = 0L,
    writtenOffTheirs = 0L,
    writtenOffMine = 0L,
    people = emptyList(),
)

/**
 * Просрочка одной пары «контрагент × валюта»: открытые после FIFO-аллокации
 * долги со стороны знака остатка, чей срок прошёл к [asOfStartMillis] —
 * началу локального дня «на конец периода». Записи позже конца периода в
 * аллокацию не попадают, поэтому прошедшее после периода погашение просрочку
 * не прячет. Просрочка срезана модулем остатка: это часть остатка, а у
 * закрытой пары (ноль) просрочки нет.
 */
private fun overdueMinor(
    personOps: List<CounterpartyDebtHistory.DebtOp>,
    netBalanceMinor: Long,
    asOfStartMillis: Long,
): Long {
    if (netBalanceMinor == 0L || personOps.isEmpty()) return 0L
    // Сторона просрочки повторяет знак остатка: контрагент должен — его
    // выданные долги, должен я — мои займы. Начальные остатки срока не
    // имеют и в просрочку не попадают.
    val dueKind = if (netBalanceMinor > 0L) DebtOpKind.LEND else DebtOpKind.BORROW
    // Порядок свёртки тот же, что у истории контрагента: дата, updatedAt, id.
    val ordered = personOps.sortedWith(compareBy({ it.date }, { it.updatedAt }, { it.id }))
    val remainders = CounterpartyDebtHistory.opRemainders(ordered)
    return ordered
        .mapNotNull { op ->
            val dueDate = op.dueDate ?: return@mapNotNull null
            if (op.kind != dueKind) return@mapNotNull null
            if (!DebtCalculator.isOverdue(dueDate = dueDate, todayStartMillis = asOfStartMillis)) {
                return@mapNotNull null
            }
            remainders[op.id] ?: 0L
        }
        .sum()
        .coerceAtMost(abs(netBalanceMinor))
}

/** Сырьё отчёта из БД: четыре потока DAO собраны в один для combine. */
private data class DebtInputs(
    val transactions: List<TransactionEntity>,
    val adjustments: List<DebtAdjustmentEntity>,
    val accounts: List<AccountEntity>,
    val balances: List<BalanceEntity>,
)

/**
 * Отчёт по долгам как источник данных для «Анализа финансов»: владение
 * загрузкой и статусами остаётся у экрана, ViewModel только пересчитывает
 * отчёт. Любое изменение долговых записей, счетов, балансов, контрагентов
 * или валют даёт свежий отчёт; расчёт уводится с главного потока.
 */
@HiltViewModel
class DebtReportViewModel @Inject constructor(
    transactionDao: TransactionDao,
    debtAdjustmentDao: DebtAdjustmentDao,
    accountDao: AccountDao,
    balanceDao: BalanceDao,
    private val counterpartyDao: CounterpartyDao,
    private val currencyDao: CurrencyDao,
) : ViewModel() {

    private val zone: ZoneId = ZoneId.systemDefault()

    /** Сырьё снимка и скоупа; контрагенты и символы валют join'ятся отдельно. */
    private val dbInputs: Flow<DebtInputs> = combine(
        transactionDao.observeActive(),
        debtAdjustmentDao.observeAll(),
        accountDao.observeAll(),
        balanceDao.observeAll(),
    ) { transactions, adjustments, accounts, balances ->
        DebtInputs(transactions, adjustments, accounts, balances)
    }

    /**
     * Отчёт по долгам баланса [balanceId] (валюта — валюта баланса),
     * реактивно пересчитываемый при любых изменениях в БД. Границы периода:
     * null — без ограничения; конец периода в будущем обрезается настоящим
     * моментом — снимок в него не заглядывает.
     */
    fun reports(
        balanceId: String,
        start: Long?,
        endExclusive: Long?,
        accountIds: Set<String>?,
    ): Flow<DebtReport> = combine(
        counterpartyDao.observeAll(),
        currencyDao.observeAll(),
        dbInputs,
    ) { counterparties, currencies, inputs ->
        calculateDebtReport(
            balanceId = balanceId,
            start = start,
            endExclusive = endExclusive,
            accountIds = accountIds,
            transactions = inputs.transactions,
            adjustments = inputs.adjustments,
            accounts = inputs.accounts,
            balances = inputs.balances,
            counterparties = counterparties,
            currencies = currencies,
            nowMillis = System.currentTimeMillis(),
            zone = zone,
        )
    }.flowOn(Dispatchers.Default)
}
