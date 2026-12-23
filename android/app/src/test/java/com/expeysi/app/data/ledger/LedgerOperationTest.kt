package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerException
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.core.ledger.Quote
import com.expeysi.sync.LedgerSync
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/** F01–F10 и правка/удаление обычных операций и переводов на схеме этапа 7. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LedgerOperationTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var db: LedgerDatabase
    private val user = "user-1"
    private val otherUser = "user-2"
    private val book = UUID.randomUUID()
    private val day = LocalDate.of(2026, 12, 22)
    private val dao get() = db.dao()
    private val store get() = LedgerStore(db, book)

    private lateinit var cash: UUID
    private lateinit var card: UUID
    private lateinit var food: UUID
    private lateinit var transport: UUID
    private lateinit var housing: UUID
    private lateinit var salary: UUID
    private lateinit var bonus: UUID
    private lateinit var transferFee: UUID

    @Before
    fun prepare() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
        assertTrue(store.create("Book", user, 1_000, seedTemplates(app), "RUB", listOf("Cash", "Card")))
        cash = dao.accounts(book).single { it.name == "Cash" }.id
        card = dao.accounts(book).single { it.name == "Card" }.id
        val expenses = dao.categories(book).filter { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        food = expenses[0].id
        transport = expenses[1].id
        housing = expenses[2].id
        val incomes = dao.categories(book).filter { it.role == CategoryRole.NONE && it.direction == Direction.INCOME }
        salary = incomes[0].id
        bonus = incomes[1].id
        transferFee = dao.categories(book).single { it.role == CategoryRole.TRANSFER_FEE }.id
    }

    @After
    fun close() {
        db.close()
    }

    private fun rub(minor: Long) = LedgerMoney(minor, "RUB")

    private fun rub(text: String) = LedgerMoney.parse(text, "RUB")

    private fun usd(minor: Long) = LedgerMoney(minor, "USD")

    private fun usd(text: String) = LedgerMoney.parse(text, "USD")

    private fun dayStart(date: LocalDate): Long = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private suspend fun newAccount(
        name: String,
        currency: String = "RUB",
        openingMinor: Long = 0L,
        time: Long = 900L,
    ): UUID {
        val id = UUID.randomUUID()
        assertTrue(store.createAccount(id, name, currency, "wallet", "orange", user, time, openingMinor))
        return id
    }

    /** Снимок одного события вместе с его движениями и распределениями. */
    private data class EventSnapshot(val event: EventRow, val cash: List<CashRow>, val allocations: List<AllocationRow>)

    private suspend fun eventSnapshot(id: UUID) = EventSnapshot(
        requireNotNull(dao.event(book, id)),
        dao.cash(book, id),
        dao.allocation(book, id),
    )

    /** Все неудалённые события книги с дочерними строками — для проверки «ничего не изменилось». */
    private suspend fun journal(): List<EventSnapshot> = dao.observeEvents(book).first().map { eventSnapshot(it.id) }

    private suspend fun expectError(error: LedgerError?, block: suspend () -> Unit): Throwable {
        val thrown = try {
            block()
            null
        } catch (e: Throwable) {
            e
        }
        if (thrown == null) throw AssertionError("Ожидалась ошибка команды")
        if (error != null) {
            assertTrue("Ожидалась $error, получено $thrown", thrown is LedgerException && thrown.error == error)
        }
        return thrown
    }

    @Test
    fun f01ExactInputIsStoredWithoutLoss() = runBlocking {
        val one = store.saveIncome(null, cash, LedgerMoney.parse("0,0001", "RUB"), salary, day, "", user, 1_000)
        val ten = store.saveExpense(
            null,
            cash,
            LedgerMoney.parse("10,50", "RUB"),
            listOf(AllocationPart(food, LedgerMoney.parse("10,50", "RUB"))),
            day,
            "",
            user,
            1_001,
        )
        val big = store.saveIncome(null, cash, LedgerMoney.parse("90.12340", "RUB"), bonus, day, "", user, 1_002)

        assertEquals(1L, requireNotNull(store.read(one)).accountMovements.single().amount.amountMinor)
        // Расход уменьшает счёт, поэтому в движении сумма отрицательная, а величина — 105 000.
        assertEquals(-105_000L, requireNotNull(store.read(ten)).accountMovements.single().amount.amountMinor)
        assertEquals(105_000L, LedgerMoney.parse("10,50", "RUB").amountMinor)
        assertEquals(901_234L, requireNotNull(store.read(big)).accountMovements.single().amount.amountMinor)
        assertEquals(1L, dao.cash(book, one).single().amount)
        assertEquals(-105_000L, dao.cash(book, ten).single().amount)
        assertEquals(901_234L, dao.cash(book, big).single().amount)
        assertEquals(105_000L, dao.allocation(book, ten).single().amount)

        // 0,00001 — пятый знак после запятой, он не помещается в четыре разряда хранения.
        val before = journal()
        expectError(LedgerError.EXCESS_PRECISION) {
            val tooPrecise = LedgerMoney.parse("0.00001", "RUB")
            store.saveIncome(null, cash, tooPrecise, salary, day, "", user, 1_003)
        }
        assertEquals(before, journal())
    }

    @Test
    fun f02NegativeOpeningIncomeAndExpenseStaySeparate() = runBlocking {
        val account = newAccount("Negative", "RUB", openingMinor = -rub("30000").amountMinor, time = 1_000)
        val expenseId = store.saveExpense(null, account, rub("500"), listOf(AllocationPart(food, rub("500"))), day, "", user, 1_001)
        val incomeId = store.saveIncome(null, account, rub("250"), salary, day, "", user, 1_002)

        assertEquals(-rub("30250").amountMinor, dao.balance(book, account))
        assertEquals(-rub("30250").amountMinor, dao.observeAccounts(book).first().single { it.account.id == account }.balance)
        val expense = requireNotNull(store.read(expenseId))
        assertEquals(-rub("500").amountMinor, expense.accountMovements.single().amount.amountMinor)
        assertEquals(Direction.EXPENSE, expense.categoryAllocations.single().direction)
        val income = requireNotNull(store.read(incomeId))
        assertEquals(rub("250").amountMinor, income.accountMovements.single().amount.amountMinor)
        assertEquals(Direction.INCOME, income.categoryAllocations.single().direction)

        // Начальный остаток — отдельное событие без распределений: в доходы и расходы он не попадает.
        val opening = dao.observeEvents(book).first().single { it.type == EventType.OPENING_BALANCE }
        val openingEvent = requireNotNull(store.read(opening.id))
        assertTrue(openingEvent.categoryAllocations.isEmpty())
        assertEquals(-rub("30000").amountMinor, openingEvent.accountMovements.single().amount.amountMinor)
        val totals = dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE)
        assertEquals(rub("500").amountMinor, totals.filter { it.direction == Direction.EXPENSE }.sumOf { it.total })
        assertEquals(rub("250").amountMinor, totals.filter { it.direction == Direction.INCOME }.sumOf { it.total })
    }

    @Test
    fun f03SplitHasSingleDebitAndMismatchedEditIsRejected() = runBlocking {
        val parts = listOf(
            AllocationPart(food, rub("2000")),
            AllocationPart(transport, rub("1000")),
            AllocationPart(housing, rub("500")),
        )
        val id = store.saveExpense(null, cash, rub("3500"), parts, day, "Split", user, 1_000)
        val saved = requireNotNull(store.read(id))
        assertEquals(1, saved.accountMovements.size)
        assertEquals(rub("-3500"), saved.accountMovements.single().amount)
        assertEquals(3, saved.categoryAllocations.size)
        assertEquals(listOf(food, transport, housing), saved.categoryAllocations.map { it.categoryId })
        assertEquals(listOf(rub("2000"), rub("1000"), rub("500")), saved.categoryAllocations.map { it.amount })
        assertTrue(saved.categoryAllocations.all { it.direction == Direction.EXPENSE && it.role == AllocationRole.REGULAR })
        assertEquals(1, dao.cash(book, id).size)
        assertEquals(3, dao.allocation(book, id).size)
        assertEquals(-rub("3500").amountMinor, dao.balance(book, cash))

        val before = eventSnapshot(id)
        val eventsBefore = dao.observeEvents(book).first()
        // Замена последней доли на 499 без изменения суммы нарушает равенство долей расходу.
        expectError(LedgerError.ALLOCATION_MISMATCH) {
            store.saveExpense(
                id,
                cash,
                rub("3500"),
                listOf(
                    AllocationPart(food, rub("2000")),
                    AllocationPart(transport, rub("1000")),
                    AllocationPart(housing, rub("499")),
                ),
                day,
                "Broken split",
                user,
                2_000,
            )
        }
        assertEquals("прежнее событие не должно измениться", before, eventSnapshot(id))
        assertEquals(eventsBefore, dao.observeEvents(book).first())
        assertEquals(-rub("3500").amountMinor, dao.balance(book, cash))
    }

    @Test
    fun f04TransferIsOneEventAndFeeMovesOnlySource() = runBlocking {
        val exchange = Exchange(rub("10000"), rub("10000"))
        val id = store.saveTransfer(null, cash, card, exchange, rub(0), rub(0), day, "Move", user, 1_000)
        assertEquals(1, dao.observeEvents(book).first().size)
        assertTrue(requireNotNull(store.read(id)).categoryAllocations.isEmpty())
        assertEquals(-rub("10000").amountMinor, dao.balance(book, cash))
        assertEquals(rub("10000").amountMinor, dao.balance(book, card))

        // Добавление комиссии — правка того же перевода, а не второе событие.
        store.saveTransfer(id, cash, card, exchange, rub("100"), rub(0), day, "Move with fee", user, 2_000)
        val saved = requireNotNull(store.read(id))
        assertEquals(id, saved.header.id)
        assertEquals(EventType.TRANSFER, saved.type)
        assertEquals(1, dao.observeEvents(book).first().size)
        assertEquals(1, dao.firstPage(book, 10).size)
        assertEquals(2, saved.accountMovements.size)
        assertEquals(rub("-10100"), saved.accountMovements.single { it.accountId == cash }.amount)
        assertEquals(rub("10000"), saved.accountMovements.single { it.accountId == card }.amount)
        assertEquals(2, dao.cash(book, id).size)
        val fee = saved.categoryAllocations.single()
        assertEquals(transferFee, fee.categoryId)
        assertEquals(rub("100"), fee.amount)
        assertEquals(Direction.EXPENSE, fee.direction)
        assertEquals(AllocationRole.SOURCE_FEE, fee.role)
        assertEquals(1, dao.allocation(book, id).size)
        assertEquals(-rub("10100").amountMinor, dao.balance(book, cash))
        assertEquals(rub("10000").amountMinor, dao.balance(book, card))
        assertEquals(exchange, saved.exchange())
        // В распределения попадает только комиссия: 100 ₽ расхода, сам перевод — нет.
        val total = dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).single()
        assertEquals(transferFee, total.categoryId)
        assertEquals(Direction.EXPENSE, total.direction)
        assertEquals("RUB", total.currency)
        assertEquals(rub("100").amountMinor, total.total)
    }

    @Test
    fun f05CrossCurrencyTransferKeepsBothFeeCurrencies() = runBlocking {
        val usdAccount = newAccount("USD", "USD", time = 1_000)
        val exchange = Exchange(rub("9000"), usd("100"))
        val id = store.saveTransfer(null, cash, usdAccount, exchange, rub("100"), usd("2"), day, "Exchange", user, 2_000)
        val saved = requireNotNull(store.read(id))
        assertEquals(EventType.TRANSFER, saved.type)
        assertEquals(1, dao.observeEvents(book).first().size)
        assertEquals(rub("-9100"), saved.accountMovements.single { it.accountId == cash }.amount)
        assertEquals(usd("98"), saved.accountMovements.single { it.accountId == usdAccount }.amount)
        assertEquals(-rub("9100").amountMinor, dao.balance(book, cash))
        assertEquals(usd("98").amountMinor, dao.balance(book, usdAccount))

        val fees = saved.categoryAllocations.associateBy { it.role }
        assertEquals(setOf(AllocationRole.SOURCE_FEE, AllocationRole.TARGET_FEE), fees.keys)
        assertEquals(rub("100"), fees.getValue(AllocationRole.SOURCE_FEE).amount)
        assertEquals(usd("2"), fees.getValue(AllocationRole.TARGET_FEE).amount)
        assertTrue(saved.categoryAllocations.all { it.categoryId == transferFee && it.direction == Direction.EXPENSE })
        // Распределения по валютам считаются раздельно: 100 RUB и 2 USD.
        val totals = dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).associate { it.currency to it.total }
        assertEquals(mapOf("RUB" to rub("100").amountMinor, "USD" to usd("2").amountMinor), totals)
        // Из движений восстанавливаются точные суммы сторон и курс 90 RUB за 1 USD.
        assertEquals(exchange, saved.exchange())
        assertEquals(0, saved.exchange().rate(Quote.SOURCE_PER_TARGET).compareTo(BigDecimal("90")))
    }

    @Test
    fun f06InvertedRateAndCommentEditKeepAmounts() = runBlocking {
        val usdAccount = newAccount("USD", "USD", time = 1_000)
        val expected = Exchange(rub("1000"), usd("11"))
        // Курс можно ввести обеими сторонами и как обратную величину: точные суммы те же.
        assertEquals(expected, Exchange.fromSource(rub("1000"), "USD", "0,011", Quote.TARGET_PER_SOURCE))
        assertEquals(expected, Exchange.fromTarget("RUB", usd("11"), "0,011", Quote.TARGET_PER_SOURCE))
        assertEquals(expected, Exchange.fromSource(rub("1000"), "USD", "90.90909091", Quote.SOURCE_PER_TARGET))
        assertEquals(expected, Exchange.fromTarget("RUB", usd("11"), "90.90909091", Quote.SOURCE_PER_TARGET))

        val id = store.saveTransfer(null, cash, usdAccount, expected, rub(0), usd(0), day, "RUB to USD", user, 1_000)
        val first = requireNotNull(store.read(id))
        assertEquals(rub("-1000"), first.accountMovements.single { it.accountId == cash }.amount)
        assertEquals(usd("11"), first.accountMovements.single { it.accountId == usdAccount }.amount)
        assertEquals(expected, first.exchange())
        // Инверсия вида котировки туда-обратно не меняет суммы сторон.
        val inverted = first.exchange().rate(Quote.TARGET_PER_SOURCE)
        assertEquals(0, inverted.compareTo(BigDecimal("0.011")))
        assertEquals(expected, Exchange.fromSource(rub("1000"), "USD", inverted.toPlainString(), Quote.TARGET_PER_SOURCE))
        val inverseRate = first.exchange().rate(Quote.SOURCE_PER_TARGET).setScale(8, RoundingMode.HALF_EVEN).toPlainString()
        assertEquals(expected, Exchange.fromTarget("RUB", usd("11"), inverseRate, Quote.SOURCE_PER_TARGET))
        assertEquals(expected, store.read(id)?.exchange())

        // Правка только комментария и даты сохраняет точные суммы и курс.
        val laterDay = LocalDate.of(2026, 12, 23)
        store.saveTransfer(id, cash, usdAccount, first.exchange(), rub(0), usd(0), laterDay, "Edited comment", user, 2_000)
        val edited = requireNotNull(store.read(id))
        assertEquals("Edited comment", edited.header.note)
        assertEquals(laterDay.atStartOfDay(ZoneId.systemDefault()).toInstant(), edited.header.date)
        assertEquals(first.accountMovements.map { it.amount }, edited.accountMovements.map { it.amount })
        assertEquals(expected, edited.exchange())
        assertEquals(-rub("1000").amountMinor, dao.balance(book, cash))
        assertEquals(usd("11").amountMinor, dao.balance(book, usdAccount))

        // Обе комиссии независимы: удаление комиссии получателя убирает только её долю и эффект.
        store.saveTransfer(id, cash, usdAccount, expected, rub("100"), usd("2"), laterDay, "Both fees", user, 2_500)
        val both = requireNotNull(store.read(id))
        assertEquals(2, both.categoryAllocations.size)
        assertEquals(rub("-1100"), both.accountMovements.single { it.accountId == cash }.amount)
        assertEquals(usd("9"), both.accountMovements.single { it.accountId == usdAccount }.amount)
        store.saveTransfer(id, cash, usdAccount, expected, rub("100"), usd(0), laterDay, "Source fee only", user, 2_600)
        val onlySource = requireNotNull(store.read(id))
        assertEquals(AllocationRole.SOURCE_FEE, onlySource.categoryAllocations.single().role)
        assertEquals(rub("100"), onlySource.categoryAllocations.single().amount)
        assertEquals(rub("-1100"), onlySource.accountMovements.single { it.accountId == cash }.amount)
        assertEquals(usd("11"), onlySource.accountMovements.single { it.accountId == usdAccount }.amount)
        assertEquals(expected, onlySource.exchange())
        assertEquals(1, dao.observeEvents(book).first().size)
    }

    @Test
    fun f07InvalidReferencesRatesAndFeesLeaveNoPartialResult() = runBlocking {
        val usdAccount = newAccount("USD", "USD", time = 1_000)
        val otherBook = UUID.randomUUID()
        assertTrue(LedgerStore(db, otherBook).create("Other", otherUser, 1_000, seedTemplates(app), "RUB", listOf("Cash", "Card")))
        val foreignAccount = dao.accounts(otherBook).first().id
        val foreignCategory = dao.categories(otherBook).first().id
        val archivedAccount = newAccount("Archived", "RUB", time = 2_000)
        store.archiveAccount(archivedAccount, user, 2_100)
        val archivedCategory = UUID.randomUUID()
        assertTrue(store.createCategory(archivedCategory, "Archived category", Direction.EXPENSE, "star", "pink", user, 2_200))
        store.archiveCategory(archivedCategory, user, 2_300)
        val before = journal()
        val eventsBefore = dao.observeEvents(book).first()

        // Одинаковый счёт на обеих сторонах перевода.
        expectError(LedgerError.SAME_ACCOUNT) {
            store.saveTransfer(null, cash, cash, Exchange(rub("1"), rub("1")), rub(0), rub(0), day, "", user, 2_400)
        }
        // Ссылки на счёт/категорию чужой книги и на неизвестные id.
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            store.saveExpense(null, foreignAccount, rub("1"), listOf(AllocationPart(food, rub("1"))), day, "", user, 2_401)
        }
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            store.saveExpense(null, cash, rub("1"), listOf(AllocationPart(foreignCategory, rub("1"))), day, "", user, 2_402)
        }
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            store.saveIncome(null, UUID.randomUUID(), rub("1"), salary, day, "", user, 2_403)
        }
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            store.saveIncome(null, cash, rub("1"), UUID.randomUUID(), day, "", user, 2_404)
        }
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            store.saveTransfer(null, cash, UUID.randomUUID(), Exchange(rub("1"), usd("1")), rub(0), usd(0), day, "", user, 2_405)
        }
        // Архивные счёт и категория для нового события недопустимы.
        expectError(LedgerError.ARCHIVED_REFERENCE) {
            store.saveExpense(null, archivedAccount, rub("1"), listOf(AllocationPart(food, rub("1"))), day, "", user, 2_406)
        }
        expectError(LedgerError.ARCHIVED_REFERENCE) {
            store.saveExpense(null, cash, rub("1"), listOf(AllocationPart(archivedCategory, rub("1"))), day, "", user, 2_407)
        }
        // Нулевой, нечисловой и чрезмерно точный курс отсекаются при построении Exchange.
        expectError(LedgerError.INVALID_RATE) { Exchange.fromSource(rub("1"), "USD", "0", Quote.SOURCE_PER_TARGET) }
        expectError(LedgerError.INVALID_NUMBER) { Exchange.fromSource(rub("1"), "USD", "abc", Quote.SOURCE_PER_TARGET) }
        expectError(LedgerError.EXCESS_PRECISION) { Exchange.fromSource(rub("1"), "USD", "1.000000001", Quote.SOURCE_PER_TARGET) }
        expectError(LedgerError.INVALID_RATE) { Exchange(rub("1"), rub("2")) }
        expectError(LedgerError.INVALID_AMOUNT) { Exchange.fromSource(rub("0.0001"), "USD", "3", Quote.SOURCE_PER_TARGET) }
        // Комиссия получателя равна или больше зачисления, отрицательна либо не в той валюте.
        val oneDollar = Exchange(rub("100"), usd("1"))
        expectError(LedgerError.INVALID_FEE) {
            store.saveTransfer(null, cash, usdAccount, oneDollar, rub(0), usd("1"), day, "", user, 2_410)
        }
        expectError(LedgerError.INVALID_FEE) {
            store.saveTransfer(null, cash, usdAccount, oneDollar, rub(0), usd("2"), day, "", user, 2_411)
        }
        expectError(LedgerError.INVALID_FEE) {
            store.saveTransfer(null, cash, usdAccount, oneDollar, rub(0), usd("-1"), day, "", user, 2_412)
        }
        expectError(LedgerError.CURRENCY_MISMATCH) {
            store.saveTransfer(null, cash, usdAccount, oneDollar, usd("1"), usd(0), day, "", user, 2_413)
        }
        // Движения и доли не совпадают с валютой счёта и между собой.
        expectError(LedgerError.CURRENCY_MISMATCH) {
            store.saveExpense(null, usdAccount, rub("1"), listOf(AllocationPart(food, rub("1"))), day, "", user, 2_420)
        }
        expectError(LedgerError.CURRENCY_MISMATCH) {
            store.saveExpense(null, cash, rub("1"), listOf(AllocationPart(food, usd("1"))), day, "", user, 2_421)
        }
        // Нулевая сумма, пустой набор долей, слишком длинный комментарий.
        expectError(LedgerError.INVALID_AMOUNT) { store.saveIncome(null, cash, rub(0), salary, day, "", user, 2_430) }
        expectError(LedgerError.INVALID_SHAPE) { store.saveExpense(null, cash, rub("1"), emptyList(), day, "", user, 2_431) }
        expectError(LedgerError.COMMENT_TOO_LONG) {
            store.saveIncome(null, cash, rub("1"), salary, day, "x".repeat(501), user, 2_432)
        }

        // Ни одна отклонённая команда не оставила события, движения или распределения.
        assertEquals(before, journal())
        assertEquals(eventsBefore, dao.observeEvents(book).first())
        assertEquals(0L, dao.balance(book, cash))
        assertEquals(0L, dao.balance(book, usdAccount))
    }

    @Test
    fun f07OverflowInSummingIsRejected() = runBlocking {
        val usdAccount = newAccount("USD", "USD", time = 1_000)
        val before = journal()
        val max = LedgerMoney(Long.MAX_VALUE, "RUB")
        // Сумма долей расхода переполняет Long — EventFactory отклоняет команду целиком.
        expectError(LedgerError.OVERFLOW) {
            store.saveExpense(
                null,
                cash,
                rub(1),
                listOf(AllocationPart(food, max), AllocationPart(transport, max)),
                day,
                "",
                user,
                2_000,
            )
        }
        // Списание с комиссией переполняет Long при сложении суммы перевода и комиссии.
        expectError(LedgerError.OVERFLOW) {
            store.saveTransfer(null, cash, usdAccount, Exchange(max, usd("1")), rub(1), usd(0), day, "", user, 2_001)
        }
        assertEquals(before, journal())
        assertEquals(0L, dao.balance(book, cash))
        assertEquals(0L, dao.balance(book, usdAccount))
    }

    @Test
    fun f08FutureOperationCountsNowButKeepsItsDay() = runBlocking {
        val account = newAccount("Savings", "RUB", openingMinor = rub("15000").amountMinor, time = 1_000)
        val future = LocalDate.of(2026, 12, 25)
        assertEquals(rub("15000").amountMinor, dao.balance(book, account))

        val incomeId = store.saveIncome(null, account, rub("100000"), salary, future, "Future income", user, 2_000)
        val expectedDate = dayStart(future)
        assertEquals(expectedDate, dao.event(book, incomeId)?.date)
        assertEquals(expectedDate, requireNotNull(store.read(incomeId)).header.date.toEpochMilli())
        // Текущий остаток сразу учитывает будущее поступление, хотя день операции — 25 декабря.
        assertEquals(rub("115000").amountMinor, dao.balance(book, account))
        assertEquals(rub("115000").amountMinor, dao.observeAccounts(book).first().single { it.account.id == account }.balance)
        val todayStart = dayStart(day)
        val futureEnd = dayStart(future.plusDays(1))
        assertEquals(0L, dao.allocations(book, todayStart, expectedDate).sumOf { it.total })
        assertEquals(rub("100000").amountMinor, dao.allocations(book, expectedDate, futureEnd).sumOf { it.total })

        // Повторное открытие и сохранение той же операции не создают ни события, ни строк-дублей.
        assertEquals(incomeId, store.read(incomeId)?.header?.id)
        assertEquals(incomeId, store.read(incomeId)?.header?.id)
        store.saveIncome(incomeId, account, rub("100000"), salary, future, "Future income", user, 3_000)
        assertEquals(1, dao.observeEvents(book).first().count { it.id == incomeId })
        assertEquals(1, dao.cash(book, incomeId).size)
        assertEquals(1, dao.allocation(book, incomeId).size)
        assertEquals(expectedDate, dao.event(book, incomeId)?.date)
        assertEquals(rub("115000").amountMinor, dao.balance(book, account))

        // Будущий перевод тоже сразу двигает оба счёта и остаётся одним событием.
        val exchange = Exchange(rub("10000"), rub("10000"))
        val transferId = store.saveTransfer(null, account, card, exchange, rub(0), rub(0), future, "Future transfer", user, 3_100)
        assertEquals(expectedDate, dao.event(book, transferId)?.date)
        assertEquals(rub("105000").amountMinor, dao.balance(book, account))
        assertEquals(rub("10000").amountMinor, dao.balance(book, card))
        assertEquals(1, dao.observeEvents(book).first().count { it.id == transferId })
        store.saveTransfer(transferId, account, card, exchange, rub(0), rub(0), future, "Future transfer edited", user, 3_200)
        assertEquals(1, dao.observeEvents(book).first().count { it.id == transferId })
        assertEquals(2, dao.cash(book, transferId).size)
        assertEquals(3, dao.observeEvents(book).first().size)
        assertEquals(expectedDate, dao.event(book, transferId)?.date)
        assertEquals(rub("105000").amountMinor, dao.balance(book, account))
        assertEquals(rub("10000").amountMinor, dao.balance(book, card))
    }

    @Test
    fun f09HalfEvenAndPrecisionSurviveSavingAndEditing() = runBlocking {
        val usdAccount = newAccount("USD", "USD", time = 1_000)
        // HALF_EVEN: 1,23445 -> 1,2344 и 1,23455 -> 1,2346 в единицах хранения.
        val down = Exchange.fromSource(rub("1"), "USD", "1.23445", Quote.TARGET_PER_SOURCE)
        val up = Exchange.fromSource(rub("1"), "USD", "1.23455", Quote.TARGET_PER_SOURCE)
        assertEquals(usd(12_344), down.target)
        assertEquals(usd(12_346), up.target)
        assertEquals("1.2344", down.target.format(Locale.US, conversion = true))
        assertEquals("1.2346", up.target.format(Locale.US, conversion = true))
        // Отображение обычных валют также округляет HALF_EVEN, не меняя сохранённую точность.
        assertEquals("1.22", LedgerMoney.parse("1.225", "EUR").format(Locale.US))
        assertEquals("1.24", LedgerMoney.parse("1.235", "EUR").format(Locale.US))

        val id = store.saveTransfer(null, cash, usdAccount, down, rub(0), usd(0), day, "Rounding", user, 1_000)
        val first = requireNotNull(store.read(id))
        assertEquals(usd(12_344), first.accountMovements.single { it.accountId == usdAccount }.amount)
        assertEquals(usd(12_344).amountMinor, dao.balance(book, usdAccount))
        assertEquals(-rub("1").amountMinor, dao.balance(book, cash))

        // Правка комментария и даты не пересчитывает и не округляет заново точные суммы.
        val editedDay = LocalDate.of(2026, 12, 23)
        store.saveTransfer(id, cash, usdAccount, first.exchange(), rub(0), usd(0), editedDay, "Rounding edited", user, 2_000)
        val edited = requireNotNull(store.read(id))
        assertEquals("Rounding edited", edited.header.note)
        assertEquals(dayStart(editedDay), dao.event(book, id)?.date)
        assertEquals(down, edited.exchange())
        assertEquals(usd(12_344), edited.accountMovements.single { it.accountId == usdAccount }.amount)
        assertEquals(usd(12_344).amountMinor, dao.balance(book, usdAccount))

        // Второй перевод с округлением вверх сохраняется отдельно и не искажает первый.
        store.saveTransfer(null, cash, usdAccount, up, rub(0), usd(0), day, "Rounding up", user, 2_100)
        assertEquals(usd(12_344 + 12_346).amountMinor, dao.balance(book, usdAccount))
        assertEquals(2, dao.observeEvents(book).first().size)

        // Два раза по 0,0050 USD дают ровно 0,01 USD: скрытая точность не теряется.
        val small = newAccount("Small", "USD", time = 2_150)
        store.saveIncome(null, small, usd("0.0050"), salary, day, "", user, 2_200)
        store.saveIncome(null, small, usd("0.0050"), salary, day, "", user, 2_300)
        assertEquals(100L, dao.balance(book, small))
        assertEquals("0.01", LedgerMoney(dao.balance(book, small), "USD").format(Locale.US))
    }

    @Test
    fun f10CommentLimitAndManyParts() = runBlocking {
        val note = "🍎".repeat(500)
        assertEquals(500, note.codePointCount(0, note.length))
        val id = store.saveExpense(null, cash, rub("1"), listOf(AllocationPart(food, rub("1"))), day, note, user, 1_000)
        val saved = requireNotNull(store.read(id))
        assertEquals(note, saved.header.note)
        assertEquals(note, dao.event(book, id)?.note)
        assertEquals(500, saved.header.note.codePointCount(0, saved.header.note.length))

        // Комментарий из 501 символа отклоняется без обрезки; прежнее состояние цело.
        val before = eventSnapshot(id)
        val eventsBefore = dao.observeEvents(book).first()
        expectError(LedgerError.COMMENT_TOO_LONG) {
            store.saveExpense(id, cash, rub("1"), listOf(AllocationPart(food, rub("1"))), day, note + "!", user, 2_000)
        }
        assertEquals(before, eventSnapshot(id))
        assertEquals(eventsBefore, dao.observeEvents(book).first())
        expectError(LedgerError.COMMENT_TOO_LONG) {
            store.saveIncome(null, cash, rub("1"), salary, day, "x".repeat(501), user, 2_001)
        }
        assertEquals(eventsBefore, dao.observeEvents(book).first())

        // Много долей: 51 отдельная категория и 51 доля по 1 ₽ допустимы.
        val categories = List(51) { index ->
            UUID.randomUUID().also { category ->
                assertTrue(store.createCategory(category, "Many $index", Direction.EXPENSE, "star", "pink", user, 3_000L + index))
            }
        }
        val parts = categories.map { AllocationPart(it, rub("1")) }
        val manyId = store.saveExpense(null, cash, rub("51"), parts, day, "Many parts", user, 4_000)
        val many = requireNotNull(store.read(manyId))
        assertEquals(1, many.accountMovements.size)
        assertEquals(rub("-51"), many.accountMovements.single().amount)
        assertEquals(51, many.categoryAllocations.size)
        assertEquals(51, dao.allocation(book, manyId).size)
        assertEquals(categories.toSet(), many.categoryAllocations.map { it.categoryId }.toSet())
        assertTrue(many.categoryAllocations.all { it.amount == rub("1") && it.direction == Direction.EXPENSE })
        assertEquals(-rub("52").amountMinor, dao.balance(book, cash))
    }

    @Test
    fun editKeepsIdentityAndTypeAndGrowsUpdatedAt() = runBlocking {
        val id = store.saveExpense(null, cash, rub("100"), listOf(AllocationPart(food, rub("100"))), day, "First", user, 1_000)
        val created = requireNotNull(dao.event(book, id))
        assertEquals(1_000L, created.revision.createdAt)
        assertEquals(1_000L, created.revision.updatedAt)
        assertEquals(user, created.revision.createdBy)
        assertEquals(user, created.revision.updatedBy)
        assertEquals(EventType.EXPENSE, created.type)

        // Правка с тем же временем всё равно увеличивает updatedAt.
        val editedAt = store.saveExpense(
            id,
            card,
            rub("150"),
            listOf(AllocationPart(transport, rub("150"))),
            LocalDate.of(2026, 12, 23),
            "Second",
            user,
            1_000,
        )
        assertEquals(id, editedAt)
        val edited = requireNotNull(dao.event(book, id))
        assertEquals(1_000L, edited.revision.createdAt)
        assertEquals(1_001L, edited.revision.updatedAt)
        assertEquals(user, edited.revision.createdBy)
        assertEquals("Second", edited.note)
        assertEquals(EventType.EXPENSE, edited.type)
        assertEquals(dayStart(LocalDate.of(2026, 12, 23)), edited.date)
        assertEquals(1, dao.observeEvents(book).first().size)
        assertEquals(0L, dao.balance(book, cash))
        assertEquals(-rub("150").amountMinor, dao.balance(book, card))

        // Часы отстают, а версия всё равно строго растёт; автор правки меняется, автор создания — нет.
        store.saveExpense(
            id,
            card,
            rub("175"),
            listOf(AllocationPart(transport, rub("175"))),
            LocalDate.of(2026, 12, 23),
            "Third",
            otherUser,
            500,
        )
        val editedAgain = requireNotNull(dao.event(book, id))
        assertEquals(1_002L, editedAgain.revision.updatedAt)
        assertEquals(user, editedAgain.revision.createdBy)
        assertEquals(otherUser, editedAgain.revision.updatedBy)
        assertEquals(1_000L, editedAgain.revision.createdAt)
        assertEquals(1, dao.observeEvents(book).first().size)

        // Тип операции неизменен: тот же id нельзя сохранить доходом или переводом.
        val before = eventSnapshot(id)
        expectError(null) { store.saveIncome(id, cash, rub("175"), salary, day, "Wrong type", user, 5_000) }
        expectError(null) {
            store.saveTransfer(id, cash, card, Exchange(rub("175"), rub("175")), rub(0), rub(0), day, "Wrong type", user, 5_001)
        }
        assertEquals(before, eventSnapshot(id))
        assertEquals(EventType.EXPENSE, dao.event(book, id)?.type)

        // И наоборот: доход нельзя сохранить расходом.
        val incomeId = store.saveIncome(null, cash, rub("50"), salary, day, "", user, 6_000)
        val incomeBefore = eventSnapshot(incomeId)
        expectError(null) {
            store.saveExpense(incomeId, cash, rub("50"), listOf(AllocationPart(food, rub("50"))), day, "", user, 6_001)
        }
        assertEquals(incomeBefore, eventSnapshot(incomeId))
        assertEquals(EventType.INCOME, dao.event(book, incomeId)?.type)
        assertEquals(2, dao.observeEvents(book).first().size)
    }

    @Test
    fun deleteIsSoftKeepsRowsAndRepeatIsNoOp() = runBlocking {
        val expenseId = store.saveExpense(null, cash, rub("500"), listOf(AllocationPart(food, rub("500"))), day, "Expense", user, 1_000)
        val transferId = store.saveTransfer(
            null,
            cash,
            card,
            Exchange(rub("1000"), rub("1000")),
            rub("100"),
            rub(0),
            day,
            "Transfer",
            user,
            1_100,
        )
        assertEquals(-rub("1600").amountMinor, dao.balance(book, cash))
        assertEquals(rub("1000").amountMinor, dao.balance(book, card))
        val expenseBefore = eventSnapshot(expenseId)
        val transferBefore = eventSnapshot(transferId)

        store.deleteOperation(expenseId, otherUser, 2_000)
        val deleted = requireNotNull(dao.event(book, expenseId))
        assertTrue(deleted.revision.deleted)
        assertEquals(2_000L, deleted.revision.updatedAt)
        assertEquals(otherUser, deleted.revision.updatedBy)
        assertEquals(user, deleted.revision.createdBy)
        assertEquals(1_000L, deleted.revision.createdAt)
        assertEquals("Expense", deleted.note)
        // Движения и распределения не стёрты, у события изменился только заголовок.
        assertEquals(expenseBefore.cash, dao.cash(book, expenseId))
        assertEquals(expenseBefore.allocations, dao.allocation(book, expenseId))
        assertEquals(expenseBefore.event.copy(revision = deleted.revision), deleted)
        assertTrue(requireNotNull(store.read(expenseId)).header.deleted)
        assertTrue(dao.observeEvents(book).first().none { it.id == expenseId })
        assertEquals(1, dao.observeEvents(book).first().size)
        assertEquals(-rub("1100").amountMinor, dao.balance(book, cash))

        // Повторное удаление — no-op: версия, автор и mutationId не меняются.
        val revisionAfterDelete = deleted.revision
        store.deleteOperation(expenseId, user, 9_000)
        assertEquals(revisionAfterDelete, dao.event(book, expenseId)?.revision)

        // Удаление перевода возвращает оба счёта к исходным остаткам, строки остаются.
        store.deleteOperation(transferId, user, 9_100)
        assertTrue(requireNotNull(dao.event(book, transferId)).revision.deleted)
        assertEquals(0L, dao.balance(book, cash))
        assertEquals(0L, dao.balance(book, card))
        assertEquals(0L, dao.observeAccounts(book).first().first { it.account.id == cash }.balance)
        assertEquals(transferBefore.cash, dao.cash(book, transferId))
        assertEquals(transferBefore.allocations, dao.allocation(book, transferId))
        assertTrue(dao.observeEvents(book).first().isEmpty())
    }

    @Test
    fun operationsRequireWritableBook() = runBlocking {
        val id = store.saveExpense(null, cash, rub("100"), listOf(AllocationPart(food, rub("100"))), day, "", user, 1_000)
        store.archiveBook(user, 2_000)
        val before = eventSnapshot(id)
        expectError(null) { store.saveIncome(null, cash, rub("1"), salary, day, "", user, 2_001) }
        expectError(null) { store.saveExpense(id, cash, rub("200"), listOf(AllocationPart(food, rub("200"))), day, "", user, 2_002) }
        expectError(null) { store.saveTransfer(null, cash, card, Exchange(rub("1"), rub("1")), rub(0), rub(0), day, "", user, 2_003) }
        expectError(null) { store.deleteOperation(id, user, 2_004) }
        assertEquals(before, eventSnapshot(id))
        assertEquals(1, dao.observeEvents(book).first().size)

        // После возврата из архива команда снова проходит.
        store.restoreArchivedBook(user, 3_000)
        store.deleteOperation(id, user, 3_100)
        assertTrue(requireNotNull(dao.event(book, id)).revision.deleted)
    }

    @Test
    fun operationCreateEditDeleteSyncsBetweenReplicas() = runBlocking {
        val second = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
        try {
            val cloud = MemoryCloud()
            val replicaA = RoomReplica(db, user)
            val replicaB = RoomReplica(second, otherUser)
            val storeB = LedgerStore(second, book)
            // Посев книги и справочников доезжает до второго устройства.
            LedgerSync(replicaA, cloud).refresh(book)
            LedgerSync(replicaB, cloud).refresh(book)
            assertEquals(2, second.dao().accounts(book).size)

            // Новый расход с первого устройства появляется на втором одним событием.
            val expenseId = store.saveExpense(null, cash, rub("500"), listOf(AllocationPart(food, rub("500"))), day, "From A", user, 2_000)
            LedgerSync(replicaA, cloud).refresh(book)
            LedgerSync(replicaB, cloud).refresh(book)
            val onB = requireNotNull(storeB.read(expenseId))
            assertEquals("From A", onB.header.note)
            assertEquals(rub("-500"), onB.accountMovements.single().amount)
            assertEquals(-rub("500").amountMinor, second.dao().balance(book, cash))
            assertEquals(listOf(expenseId), second.dao().observeEvents(book).first().map { it.id })

            // Правка со второго устройства доезжает до первого с тем же id и сохранённым созданием.
            storeB.saveExpense(expenseId, cash, rub("750"), listOf(AllocationPart(food, rub("750"))), day, "Edited on B", otherUser, 3_000)
            LedgerSync(replicaB, cloud).refresh(book)
            LedgerSync(replicaA, cloud).refresh(book)
            val onA = requireNotNull(store.read(expenseId))
            assertEquals("Edited on B", onA.header.note)
            assertEquals(rub("-750"), onA.accountMovements.single().amount)
            assertEquals(user, onA.header.createdBy)
            assertEquals(otherUser, onA.header.updatedBy)
            assertEquals(2_000L, onA.header.createdAt.toEpochMilli())
            assertEquals(3_000L, onA.header.updatedAt.toEpochMilli())
            assertEquals(1, dao.observeEvents(book).first().size)
            assertEquals(-rub("750").amountMinor, dao.balance(book, cash))

            // Новый перевод со второго устройства: на первом один заголовок и обе стороны.
            val transferId = storeB.saveTransfer(
                null,
                cash,
                card,
                Exchange(rub("10000"), rub("10000")),
                rub("100"),
                rub(0),
                day,
                "Transfer on B",
                otherUser,
                4_000,
            )
            LedgerSync(replicaB, cloud).refresh(book)
            LedgerSync(replicaA, cloud).refresh(book)
            val transfer = requireNotNull(store.read(transferId))
            assertEquals(EventType.TRANSFER, transfer.type)
            assertEquals(rub("-10100"), transfer.accountMovements.single { it.accountId == cash }.amount)
            assertEquals(rub("10000"), transfer.accountMovements.single { it.accountId == card }.amount)
            assertEquals(transferFee, transfer.categoryAllocations.single().categoryId)
            assertEquals(AllocationRole.SOURCE_FEE, transfer.categoryAllocations.single().role)
            assertEquals(2, dao.observeEvents(book).first().size)
            assertEquals(2, dao.cash(book, transferId).size)
            assertEquals(-(rub("750").amountMinor + rub("10100").amountMinor), dao.balance(book, cash))
            assertEquals(rub("10000").amountMinor, dao.balance(book, card))

            // Удаление с первого устройства доезжает до второго: событие исключено из остатков и операций.
            store.deleteOperation(transferId, user, 5_000)
            LedgerSync(replicaA, cloud).refresh(book)
            LedgerSync(replicaB, cloud).refresh(book)
            assertTrue(requireNotNull(second.dao().event(book, transferId)).revision.deleted)
            assertTrue(requireNotNull(storeB.read(transferId)).header.deleted)
            assertEquals(-rub("750").amountMinor, second.dao().balance(book, cash))
            assertEquals(0L, second.dao().balance(book, card))
            assertEquals(listOf(expenseId), second.dao().observeEvents(book).first().map { it.id })
            // Строки удалённого события остались на втором устройстве.
            assertEquals(2, second.dao().cash(book, transferId).size)
            assertEquals(1, second.dao().allocation(book, transferId).size)

            // Повторное чтение не воскрешает и не дублирует события.
            LedgerSync(replicaB, cloud).refresh(book)
            LedgerSync(replicaA, cloud).refresh(book)
            assertEquals(listOf(expenseId), dao.observeEvents(book).first().map { it.id })
            assertEquals(listOf(expenseId), second.dao().observeEvents(book).first().map { it.id })
        } finally {
            second.close()
        }
    }
}
