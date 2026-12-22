package com.expeysi.app.ui.analysis

import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.CurrencyEntity
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.CounterpartyType
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Детерминированные JVM-тесты чистого расчёта [calculateDebtReport].
 *
 * Часовой пояс зафиксирован UTC, чтобы локальные даты совпадали с epoch:
 * полуночь UTC — граница локального дня. Покрытие: граница снимка
 * (конец периода, срезанный настоящим моментом), просрочка по локальной
 * дате, фильтр счетов у потоков денег, четыре направления потоков, списания
 * обоих знаков против начальных остатков, строгая валюта и удалённые
 * записи, архив, частичное и полное погашение просрочки, обе стороны,
 * прошлые периоды, полуинтервал периода и несколько людей.
 */
class DebtAnalyticsTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    /** Настоящий момент по умолчанию: 15 июня 2026, 12:00 UTC. */
    private val now: Long = june(15, 12)

    // --- Фикстуры ------------------------------------------------------------

    private val balanceUsd = BalanceEntity(
        id = BALANCE_ID,
        name = "Cash",
        currencyCode = CODE,
        updatedAt = 0L,
    )

    private val balanceEur = BalanceEntity(
        id = "balance-eur",
        name = "Wallet",
        currencyCode = "EUR",
        updatedAt = 0L,
    )

    private val accA = AccountEntity(
        id = ACC_A,
        name = ACC_A,
        iconKey = "wallet",
        openingBalanceMinor = 0L,
        currencyCode = CODE,
        balanceId = BALANCE_ID,
        updatedAt = 0L,
    )

    private val accB = AccountEntity(
        id = ACC_B,
        name = ACC_B,
        iconKey = "wallet",
        openingBalanceMinor = 0L,
        currencyCode = CODE,
        balanceId = BALANCE_ID,
        updatedAt = 0L,
    )

    /** Счёт чужого баланса или с несуществующим балансом: валюта по-другому резолвится. */
    private fun account(id: String, balanceId: String, currencyCode: String): AccountEntity =
        AccountEntity(
            id = id,
            name = id,
            iconKey = "wallet",
            openingBalanceMinor = 0L,
            currencyCode = currencyCode,
            balanceId = balanceId,
            updatedAt = 0L,
        )

    private fun counterparty(id: String, archived: Boolean = false, deleted: Boolean = false): CounterpartyEntity =
        CounterpartyEntity(
            id = id,
            name = id,
            type = CounterpartyType.PERSON.wire,
            archived = archived,
            deleted = deleted,
            updatedAt = 0L,
        )

    private fun tx(
        id: String,
        type: TxType,
        amountMinor: Long,
        date: Long,
        counterpartyId: String = "",
        accountId: String = ACC_A,
        dueDate: Long? = null,
        debtTargetId: String? = null,
        deleted: Boolean = false,
    ): TransactionEntity = TransactionEntity(
        id = id,
        type = type.wire,
        amountMinor = amountMinor,
        accountId = accountId,
        categoryId = "cat",
        date = date,
        counterpartyId = counterpartyId,
        dueDate = dueDate,
        debtTargetId = debtTargetId,
        deleted = deleted,
        updatedAt = date,
    )

    private fun adjustment(
        id: String,
        counterpartyId: String,
        kind: DebtAdjustmentKind,
        amountMinor: Long,
        date: Long,
        currencyCode: String = CODE,
        countInStats: Boolean = false,
        deleted: Boolean = false,
    ): DebtAdjustmentEntity = DebtAdjustmentEntity(
        id = id,
        counterpartyId = counterpartyId,
        kind = kind.wire,
        amountMinor = amountMinor,
        currencyCode = currencyCode,
        date = date,
        countInStats = countInStats,
        deleted = deleted,
        updatedAt = date,
    )

    private fun report(
        transactions: List<TransactionEntity> = emptyList(),
        adjustments: List<DebtAdjustmentEntity> = emptyList(),
        accounts: List<AccountEntity> = listOf(accA, accB),
        balances: List<BalanceEntity> = listOf(balanceUsd, balanceEur),
        counterparties: List<CounterpartyEntity> = emptyList(),
        start: Long? = null,
        endExclusive: Long? = null,
        accountIds: Set<String>? = null,
        nowMillis: Long = now,
        balanceId: String = BALANCE_ID,
    ): DebtReport = calculateDebtReport(
        balanceId = balanceId,
        start = start,
        endExclusive = endExclusive,
        accountIds = accountIds,
        transactions = transactions,
        adjustments = adjustments,
        accounts = accounts,
        balances = balances,
        counterparties = counterparties,
        currencies = listOf(CurrencyEntity("USD", "US Dollar", "$")),
        nowMillis = nowMillis,
        zone = zone,
    )

    private fun assertPeople(actual: List<DebtPerson>, vararg expected: DebtPerson) {
        assertEquals(expected.toList(), actual)
    }

    // --- Валюта отчёта -------------------------------------------------------

    @Test
    fun `код и символ валюты отчёта берутся из баланса`() {
        val result = report()
        assertEquals(CODE, result.code)
        assertEquals("$", result.symbol)
        assertEquals(0L, result.owedToMe)
        assertEquals(0L, result.iOwe)
        assertTrue(result.people.isEmpty())
    }

    @Test
    fun `отсутствующий баланс даёт пустой отчёт`() {
        val empty = report(balanceId = "missing-balance")
        assertEquals("", empty.code)
        assertEquals("", empty.symbol)
        assertEquals(0L, empty.owedToMe)
        assertEquals(0L, empty.iOwe)
        assertEquals(0L, empty.lent)
        assertEquals(0L, empty.borrowed)
        assertEquals(0L, empty.returnedToMe)
        assertEquals(0L, empty.returnedByMe)
        assertEquals(0L, empty.writtenOffTheirs)
        assertEquals(0L, empty.writtenOffMine)
        assertTrue(empty.people.isEmpty())
    }

    // --- Граница снимка ------------------------------------------------------

    @Test
    fun `снимок не заглядывает будущее а потоки смотрят до конца периода`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 7000, june(10), "alice"),
                tx("t2", TxType.DEBT_LEND, 5000, june(20), "alice"),
            ),
            counterparties = listOf(counterparty("alice")),
            start = JUNE_START,
            endExclusive = JULY_START,
        )
        // Снимок срезан настоящим моментом (15 июня): выдача 20 июня мимо,
        // а поток денег за период считает обе — будущего не ограничивает.
        assertPeople(result.people, DebtPerson("alice", "alice", 7000L, 0L))
        assertEquals(12000L, result.lent)
        assertEquals(7000L, result.owedToMe)
        assertEquals(0L, result.iOwe)
    }

    @Test
    fun `без конца периода снимок заканчивается настоящим моментом`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 300, june(15, 11, 59), "alice"),
                tx("t2", TxType.DEBT_LEND, 200, june(15, 12, 0), "alice"),
            ),
            counterparties = listOf(counterparty("alice")),
        )
        // Строгая граница: запись ровно на настоящем моменте мимо снимка.
        assertPeople(result.people, DebtPerson("alice", "alice", 300L, 0L))
        assertEquals(500L, result.lent)
    }

    // --- Просрочка -----------------------------------------------------------

    @Test
    fun `день срока ещё не просрочен предыдущий день просрочен`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 300, june(10), "alice", dueDate = june(14, 23)),
                tx("t2", TxType.DEBT_LEND, 200, june(12), "alice", dueDate = june(15, 9)),
                tx("t3", TxType.DEBT_LEND, 999, june(10), "erin"),
            ),
            counterparties = listOf(counterparty("alice"), counterparty("erin")),
            start = JUNE_START,
            endExclusive = JULY_START,
        )
        // Локальная дата снимка — 15 июня: срок 14 июня просрочен,
        // срок самого 15 июня — ещё нет; просроченные первыми, эрин дальше.
        assertPeople(
            result.people,
            DebtPerson("alice", "alice", 500L, 300L),
            DebtPerson("erin", "erin", 999L, 0L),
        )
        assertEquals(1499L, result.owedToMe)
    }

    @Test
    fun `погашение цели на части оставляет просрочку а полное гашение убирает строку`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 500, june(1), "alice", dueDate = june(5)),
                tx("t2", TxType.DEBT_REPAY_IN, 200, june(3), "alice", debtTargetId = "t1"),
                tx("t3", TxType.DEBT_LEND, 400, june(1), "bob", dueDate = june(5)),
                tx("t4", TxType.DEBT_REPAY_IN, 400, june(3), "bob", debtTargetId = "t3"),
            ),
            counterparties = listOf(counterparty("alice"), counterparty("bob")),
            start = JUNE_START,
            endExclusive = JULY_START,
        )
        // У элис остаток и просрочка 300 — непогашенная часть цели;
        // у боба пара закрыта полностью — строки нет.
        assertPeople(result.people, DebtPerson("alice", "alice", 300L, 300L))
        assertEquals(300L, result.owedToMe)
        assertEquals(600L, result.returnedToMe)
    }

    @Test
    fun `погашение после конца периода не прячет просрочку`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 400, june(1), "alice", dueDate = june(5)),
                tx("t2", TxType.DEBT_REPAY_IN, 400, june(20), "alice"),
            ),
            counterparties = listOf(counterparty("alice")),
            start = JUNE_START,
            endExclusive = JULY_START,
        )
        // В аллокацию записи до конца периода: возврат 20 июня мимо снимка,
        // просрочка видна, а в поток денег возврат за период попал.
        assertPeople(result.people, DebtPerson("alice", "alice", 400L, 400L))
        assertEquals(400L, result.lent)
        assertEquals(400L, result.returnedToMe)
    }

    // --- Фильтр счетов у потоков ---------------------------------------------

    @Test
    fun `потоки считаются по счетам баланса с ручным выбором`() {
        val accX = account("accX", balanceId = "balance-eur", currencyCode = "EUR")
        val accG = account("accG", balanceId = "no-such-balance", currencyCode = "GBP")
        val transactions = listOf(
            tx("t0", TxType.DEBT_LEND, 1000, june(1), "alice"),
            tx("t1", TxType.DEBT_REPAY_IN, 300, june(5), "alice"),
            tx("t2", TxType.DEBT_REPAY_IN, 400, june(5), "alice", accountId = ACC_B),
            tx("t3", TxType.DEBT_REPAY_IN, 100, june(5), "erica", accountId = "accX"),
            tx("t4", TxType.DEBT_REPAY_IN, 77, june(5), "dave", accountId = "accG"),
        )
        val counterparties = listOf(
            counterparty("alice"),
            counterparty("erica"),
            counterparty("dave"),
        )
        val accounts = listOf(accA, accB, accX, accG)

        val all = report(
            transactions = transactions,
            counterparties = counterparties,
            accounts = accounts,
            start = JUNE_START,
            endExclusive = JULY_START,
        )
        assertEquals(700L, all.returnedToMe)
        assertEquals(1000L, all.lent)
        // Снимок от фильтра счетов не зависит: вся валюта отчёта у элис.
        assertPeople(all.people, DebtPerson("alice", "alice", 300L, 0L))

        assertEquals(300L, report(
            transactions = transactions,
            counterparties = counterparties,
            accounts = accounts,
            accountIds = setOf(ACC_A),
        ).returnedToMe)
        assertEquals(400L, report(
            transactions = transactions,
            counterparties = counterparties,
            accounts = accounts,
            accountIds = setOf(ACC_B),
        ).returnedToMe)
        assertEquals(700L, report(
            transactions = transactions,
            counterparties = counterparties,
            accounts = accounts,
            accountIds = setOf(ACC_A, ACC_B),
        ).returnedToMe)
        // Счёт чужого баланса в выборе не несёт валюту отчёта в скоуп.
        assertEquals(300L, report(
            transactions = transactions,
            counterparties = counterparties,
            accounts = accounts,
            accountIds = setOf(ACC_A, "accX"),
        ).returnedToMe)
        // Пустой ручной выбор — пустой скоуп, потоки нулевые.
        val none = report(
            transactions = transactions,
            counterparties = counterparties,
            accounts = accounts,
            accountIds = emptySet(),
            start = JUNE_START,
            endExclusive = JULY_START,
        )
        assertEquals(0L, none.returnedToMe)
        assertEquals(0L, none.lent)
        assertPeople(none.people, DebtPerson("alice", "alice", 300L, 0L))
    }

    // --- Четыре направления потоков -------------------------------------------

    @Test
    fun `четыре направления потоков а не долговое и удалённое мимо`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 100, june(2), "alice"),
                tx("t2", TxType.DEBT_BORROW, 200, june(3), "alice"),
                tx("t3", TxType.DEBT_REPAY_IN, 300, june(4), "alice"),
                tx("t4", TxType.DEBT_REPAY_OUT, 400, june(5), "alice"),
                tx("t5", TxType.DEBT_LEND, 50, june(6), "alice", deleted = true),
                tx("t6", TxType.INCOME, 900, june(7)),
                tx("t7", TxType.EXPENSE, 800, june(7)),
                tx("t8", TxType.TRANSFER_OUT, 600, june(8)),
            ),
            counterparties = listOf(counterparty("alice")),
            start = JUNE_START,
            endExclusive = JULY_START,
            nowMillis = july(15, 12),
        )
        assertEquals(100L, result.lent)
        assertEquals(200L, result.borrowed)
        assertEquals(300L, result.returnedToMe)
        assertEquals(400L, result.returnedByMe)
        // Стороны взаимно закрылись: пары на ноль в отчёте нет.
        assertEquals(0L, result.owedToMe)
        assertEquals(0L, result.iOwe)
        assertTrue(result.people.isEmpty())
    }

    // --- Полуинтервал периода -------------------------------------------------

    @Test
    fun `начало периода включительно конец и предыдущие дни только в снимке`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 100, june(1, 0), "alice"),
                tx("t2", TxType.DEBT_LEND, 200, june(7, 23), "alice"),
                tx("t3", TxType.DEBT_LEND, 400, june(8, 0), "alice"),
                tx("t4", TxType.DEBT_LEND, 250, may(31, 23), "alice"),
            ),
            counterparties = listOf(counterparty("alice")),
            start = JUNE_START,
            endExclusive = june(8, 0),
        )
        // Потоки: [1 июня, 8 июня) — выдача ровно на конце мимо;
        // майская выдача раньше начала в потоки не попадает.
        assertEquals(300L, result.lent)
        // Снимок смотрит до конца периода, но охватывает и прошлые дни:
        // 1 июня + 7 июня + 31 мая; 8 июня ровно на границе мимо.
        assertPeople(result.people, DebtPerson("alice", "alice", 550L, 0L))
    }

    // --- Списания и начальные остатки ----------------------------------------

    @Test
    fun `списания обоих знаков считаются а начальные остатки ими не являются`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 3000, june(2), "alice"),
                tx("t2", TxType.DEBT_BORROW, 2000, june(2), "bob"),
            ),
            adjustments = listOf(
                adjustment("a1", "alice", DebtAdjustmentKind.WRITE_OFF, -1500, june(5), countInStats = false),
                adjustment("a2", "bob", DebtAdjustmentKind.WRITE_OFF, 800, june(6), countInStats = true),
                adjustment("a3", "carol", DebtAdjustmentKind.OPENING_BALANCE, 1000, june(3)),
                adjustment("a4", "alice", DebtAdjustmentKind.WRITE_OFF, -60, june(7), deleted = true),
                adjustment("a5", "alice", DebtAdjustmentKind.WRITE_OFF, -100, june(7), currencyCode = "EUR"),
                adjustment("a6", "alice", DebtAdjustmentKind.WRITE_OFF, -500, july(5)),
            ),
            counterparties = listOf(
                counterparty("alice"),
                counterparty("bob"),
                counterparty("carol"),
            ),
            start = JUNE_START,
            endExclusive = JULY_START,
            nowMillis = july(15, 12),
        )
        assertEquals(1500L, result.writtenOffTheirs)
        assertEquals(800L, result.writtenOffMine)
        // Знаки остатков: элис owes, боб должен я, у карол начальный остаток.
        assertPeople(
            result.people,
            DebtPerson("alice", "alice", 1500L, 0L),
            DebtPerson("bob", "bob", -1200L, 0L),
            DebtPerson("carol", "carol", 1000L, 0L),
        )
        assertEquals(2500L, result.owedToMe)
        assertEquals(1200L, result.iOwe)
        assertEquals(3000L, result.lent)
        assertEquals(2000L, result.borrowed)
    }

    // --- Строгая валюта --------------------------------------------------------

    @Test
    fun `записи чужих валют не входят в отчёт`() {
        val accX = account("accX", balanceId = "balance-eur", currencyCode = "EUR")
        val accG = account("accG", balanceId = "no-such-balance", currencyCode = "GBP")
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 300, june(2), "alice"),
                tx("t2", TxType.DEBT_LEND, 100, june(2), "erica", accountId = "accX"),
                tx("t3", TxType.DEBT_LEND, 55, june(3), "dave", accountId = "accG"),
            ),
            adjustments = listOf(
                adjustment("a1", "erica", DebtAdjustmentKind.WRITE_OFF, -10, june(4), currencyCode = "EUR"),
            ),
            counterparties = listOf(
                counterparty("alice"),
                counterparty("erica"),
                counterparty("dave"),
            ),
            accounts = listOf(accA, accB, accX, accG),
            start = JUNE_START,
            endExclusive = JULY_START,
            nowMillis = july(15, 12),
        )
        // Баланс счёта задаёт валюту, в том числе через чужой или отсутствующий
        // баланс: EUR и GBP мимо в снимке, списании и потоках.
        assertPeople(result.people, DebtPerson("alice", "alice", 300L, 0L))
        assertEquals(300L, result.lent)
        assertEquals(300L, result.owedToMe)
        assertEquals(0L, result.writtenOffTheirs)
        assertEquals(0L, result.writtenOffMine)
    }

    // --- Удалённые и архив -----------------------------------------------------

    @Test
    fun `удалённые люди и записи не попадают в отчёт`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 300, june(1), "alice"),
                tx("t2", TxType.DEBT_LEND, 700, june(2), "alice", deleted = true),
                tx("t3", TxType.DEBT_LEND, 999, june(2), "frank"),
            ),
            counterparties = listOf(
                counterparty("alice"),
                counterparty("frank", deleted = true),
            ),
            start = JUNE_START,
            endExclusive = JULY_START,
            nowMillis = july(15, 12),
        )
        assertPeople(result.people, DebtPerson("alice", "alice", 300L, 0L))
        assertEquals(300L, result.owedToMe)
        // Поток денег — движение наличных: выдача живой записи удалённого
        // контрагента в потоки попадает, удалённая запись — нет.
        assertEquals(1299L, result.lent)
    }

    @Test
    fun `архивный контрагент остаётся в отчёте`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 300, june(2), "alice"),
                tx("t2", TxType.DEBT_LEND, 250, june(2), "carol"),
            ),
            counterparties = listOf(
                counterparty("alice"),
                counterparty("carol", archived = true),
            ),
            start = JUNE_START,
            endExclusive = JULY_START,
            nowMillis = july(15, 12),
        )
        assertPeople(
            result.people,
            DebtPerson("alice", "alice", 300L, 0L),
            DebtPerson("carol", "carol", 250L, 0L),
        )
        assertEquals(550L, result.owedToMe)
    }

    // --- Прошлые периоды ---------------------------------------------------------

    @Test
    fun `балансы прошлых периодов живут дальше а записи после конца меняют следующий период`() {
        val transactions = listOf(
            tx("t1", TxType.DEBT_LEND, 500, may(3), "alice"),
            tx("t2", TxType.DEBT_LEND, 400, may(5), "bob"),
            tx("t3", TxType.DEBT_REPAY_IN, 400, june(15), "bob"),
        )
        val counterparties = listOf(counterparty("alice"), counterparty("bob"))

        val mayReport = report(
            transactions = transactions,
            counterparties = counterparties,
            start = MAY_START,
            endExclusive = JUNE_START,
            nowMillis = july(15, 12),
        )
        // Снимок мая — до 1 июня: возврат 15 июня мимо, остаток боба 400.
        assertPeople(
            mayReport.people,
            DebtPerson("alice", "alice", 500L, 0L),
            DebtPerson("bob", "bob", 400L, 0L),
        )
        assertEquals(900L, mayReport.lent)

        val juneReport = report(
            transactions = transactions,
            counterparties = counterparties,
            start = JUNE_START,
            endExclusive = JULY_START,
            nowMillis = july(15, 12),
        )
        // В июне майские выдачи остаются в снимке, а возврат боба закрыл пару.
        assertPeople(juneReport.people, DebtPerson("alice", "alice", 500L, 0L))
        assertEquals(400L, juneReport.returnedToMe)
        assertEquals(0L, juneReport.lent)
    }

    // --- Несколько людей ----------------------------------------------------------

    @Test
    fun `долги людей не смешиваются сортировка и итоги по сторонам`() {
        val result = report(
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 900, june(2), "bob", dueDate = june(5)),
                tx("t2", TxType.DEBT_LEND, 300, june(2), "zed"),
                tx("t3", TxType.DEBT_LEND, 300, june(2), "amy"),
                tx("t4", TxType.DEBT_BORROW, 1100, june(2), "carol"),
            ),
            counterparties = listOf(
                counterparty("bob"),
                counterparty("zed"),
                counterparty("amy"),
                counterparty("carol"),
            ),
            start = JUNE_START,
            endExclusive = JULY_START,
            nowMillis = july(15, 12),
        )
        // Просроченный боб первым, дальше по модулю остатка; при равном
        // модуле — по имени; просрочка у каждого своя.
        assertPeople(
            result.people,
            DebtPerson("bob", "bob", 900L, 900L),
            DebtPerson("carol", "carol", -1100L, 0L),
            DebtPerson("amy", "amy", 300L, 0L),
            DebtPerson("zed", "zed", 300L, 0L),
        )
        assertEquals(1500L, result.owedToMe)
        assertEquals(1100L, result.iOwe)
        assertEquals(0L, result.writtenOffTheirs)
        assertEquals(0L, result.writtenOffMine)
    }

    private companion object {
        const val BALANCE_ID = "balance-usd"
        const val CODE = "USD"
        const val ACC_A = "accA"
        const val ACC_B = "accB"

        fun at(date: LocalDate, hour: Int = 12, minute: Int = 0): Long =
            date.atTime(hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

        fun june(day: Int, hour: Int = 12, minute: Int = 0): Long = at(LocalDate.of(2026, 6, day), hour, minute)
        fun july(day: Int, hour: Int = 12, minute: Int = 0): Long = at(LocalDate.of(2026, 7, day), hour, minute)
        fun may(day: Int, hour: Int = 12, minute: Int = 0): Long = at(LocalDate.of(2026, 5, day), hour, minute)

        val JUNE_START = june(1, 0)
        val JULY_START = july(1, 0)
        val MAY_START = may(1, 0)
    }
}
