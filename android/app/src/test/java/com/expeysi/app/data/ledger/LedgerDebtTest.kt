package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtJournal
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.DebtState
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventFactory
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.FinancialEvent
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerException
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.LedgerSync
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Долговой слой этапа 8 на in-memory Room: команды контрагентов и долгов,
 * наблюдение через Flow и синхронизация двух реплик. Сценарии D01–D14 и L09
 * из docs/testing.md; команды идут через [LedgerStore], как их вызывает менеджер.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LedgerDebtTest {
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
    private lateinit var usd: UUID
    private lateinit var food: UUID
    private lateinit var transport: UUID
    private lateinit var salary: UUID
    private lateinit var writeOffExpense: UUID
    private lateinit var writeOffIncome: UUID
    private var now = 1_000L

    @Before
    fun prepare() = runBlocking {
        now = 1_000L
        db = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
        assertTrue(store.create("Book", user, 1_000, seedTemplates(app), "RUB", listOf("Cash", "Card")))
        cash = dao.accounts(book).single { it.name == "Cash" }.id
        card = dao.accounts(book).single { it.name == "Card" }.id
        usd = UUID.randomUUID()
        assertTrue(store.createAccount(usd, "USD", "USD", "savings", "green", user, 1_100))
        val expenses = dao.categories(book).filter { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        food = expenses[0].id
        transport = expenses[1].id
        salary = dao.categories(book).first { it.role == CategoryRole.NONE && it.direction == Direction.INCOME }.id
        writeOffExpense = dao.categories(book).single { it.role == CategoryRole.DEBT_WRITE_OFF_EXPENSE }.id
        writeOffIncome = dao.categories(book).single { it.role == CategoryRole.DEBT_WRITE_OFF_INCOME }.id
    }

    @After
    fun close() {
        db.close()
    }

    private fun rub(minor: Long) = LedgerMoney(minor, "RUB")

    private fun rub(units: String) = LedgerMoney.parse(units, "RUB")

    private fun usd(minor: Long) = LedgerMoney(minor, "USD")

    private fun usd(units: String) = LedgerMoney.parse(units, "USD")

    /** Следующая метка времени; версии событий и справочников строго растут. */
    private fun tick(): Long {
        now += 1_000
        return now
    }

    private fun dayStart(date: LocalDate): Long = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun balance(accountId: UUID): Long = dao.balance(book, accountId)

    private suspend fun createParty(name: String, type: String = "person", note: String = ""): UUID = UUID.randomUUID().also { store.createParty(it, name, type, note, user, tick()) }

    private suspend fun newDebt(
        partyId: UUID?,
        side: DebtSide,
        amount: LedgerMoney,
        title: String = "",
        dueDate: LocalDate? = null,
        note: String = "",
        accountId: UUID? = null,
        payment: LedgerMoney? = null,
        date: LocalDate = day,
        newParty: NewParty? = null,
    ): CreatedDebt = store.createDebt(
        partyId = partyId,
        newParty = newParty,
        currency = amount.currencyCode,
        originalSide = side,
        title = title,
        dueDate = dueDate,
        note = note,
        openingAmount = amount,
        accountId = accountId,
        paymentAmount = payment,
        date = date,
        user = user,
        time = tick(),
    )

    private suspend fun repay(
        accountId: UUID,
        payment: LedgerMoney,
        shares: List<DebtShare>,
        surplus: AllocationPart? = null,
        date: LocalDate = day,
        note: String = "",
        eventId: UUID? = null,
    ): UUID = store.saveRepayment(eventId, accountId, payment, shares, surplus, date, note, user, tick())

    private suspend fun writeOff(
        debtId: UUID,
        amount: LedgerMoney,
        categoryId: UUID? = null,
        date: LocalDate = day,
        note: String = "",
        eventId: UUID? = null,
    ): UUID = store.saveWriteOff(eventId, debtId, amount, categoryId, date, note, user, tick())

    private suspend fun offset(
        firstDebtId: UUID,
        firstAmount: LedgerMoney,
        secondDebtId: UUID,
        secondAmount: LedgerMoney,
        date: LocalDate = day,
        note: String = "",
        eventId: UUID? = null,
    ): UUID = store.saveOffset(eventId, firstDebtId, firstAmount, secondDebtId, secondAmount, date, note, user, tick())

    /** Неудалённые события книги в актуальных версиях. */
    private suspend fun events(): List<FinancialEvent> = dao.observeEvents(book).first().mapNotNull { store.read(it.id)?.takeIf { event -> !event.header.deleted } }

    /** Журнал ядра по тому же снимку, что видит менеджер. */
    private suspend fun journal(): DebtJournal = DebtJournal(EventFactory(book, emptyList(), emptyList(), debts = dao.debtRows(book).map { it.toDebt(book) }), events())

    private suspend fun state(debtId: UUID, today: LocalDate = day): DebtState = journal().state(debtId, today)

    private suspend fun summaries(today: LocalDate = day): List<DebtSummary> = debtSummaries(book, events(), dao.debtRows(book), today)

    private suspend fun summary(debtId: UUID, today: LocalDate = day): DebtSummary = summaries(today).single { it.id == debtId }

    private suspend fun snapshot(): List<EventRow> = dao.observeEvents(book).first()

    private suspend fun expectError(error: LedgerError?, block: suspend () -> Unit): Throwable {
        val thrown = try {
            block()
            null
        } catch (e: Throwable) {
            e
        }
        if (thrown == null) throw AssertionError("Ожидалась ошибка команды")
        if (error != null) assertTrue("Ожидалась $error, получено $thrown", thrown is LedgerException && thrown.error == error)
        return thrown
    }

    private suspend fun expectFailure(block: suspend () -> Unit): Throwable = expectError(null, block)

    @Test
    fun d01OpeningRecordsDebtWithoutMoneyOrReport() = runBlocking {
        val ivan = createParty("Ivan")
        val receivable = newDebt(ivan, DebtSide.RECEIVABLE, rub("5000"), title = "Ivan owes", dueDate = day, note = "opening")
        val payable = newDebt(ivan, DebtSide.PAYABLE, rub("3000"), title = "I owe Ivan", note = "opening")
        assertEquals(ivan, receivable.partyId)
        assertEquals(ivan, payable.partyId)

        val all = summaries()
        assertEquals(2, all.size)
        val first = all.single { it.id == receivable.debtId }
        assertEquals(ivan, first.partyId)
        assertEquals("RUB", first.currency)
        assertEquals(DebtSide.RECEIVABLE, first.originalSide)
        assertEquals(DebtSide.RECEIVABLE, first.currentSide)
        assertEquals(rub("5000").amountMinor, first.balanceMinor)
        assertEquals(day.toEpochDay(), first.dueDate)
        assertEquals("Ivan owes", first.title)
        assertEquals("opening", first.note)
        assertEquals(dayStart(day), first.openingDate)
        assertFalse(first.partial)
        assertFalse(first.overdue)
        assertFalse(first.closed)
        val second = all.single { it.id == payable.debtId }
        assertEquals(DebtSide.PAYABLE, second.originalSide)
        assertEquals(DebtSide.PAYABLE, second.currentSide)
        assertEquals(-rub("3000").amountMinor, second.balanceMinor)
        assertNull(second.dueDate)
        assertFalse(second.partial)
        assertFalse(second.overdue)
        assertFalse(second.closed)

        // D01: деньги, доходы и расходы не меняются.
        assertEquals(0L, balance(cash))
        assertEquals(0L, balance(card))
        assertEquals(0L, balance(usd))
        assertTrue(dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).isEmpty())
        val debtEvents = events()
        assertEquals(2, debtEvents.size)
        assertTrue(debtEvents.all { it.type == EventType.DEBT_OPENING })
        assertTrue(debtEvents.all { it.accountMovements.isEmpty() && it.categoryAllocations.isEmpty() })
        assertEquals(
            setOf(receivable.debtId, payable.debtId),
            debtEvents.flatMap { event -> event.debtMovements.map { it.debtId } }.toSet(),
        )
        val opening = debtEvents.single { event -> event.debtMovements.any { it.debtId == receivable.debtId } }
        assertEquals(listOf(rub("5000")), opening.debtMovements.map { it.amount })
        assertEquals(rub("5000").amountMinor, dao.outstanding(book, receivable.debtId))
        // В список операций долговые события не попадают.
        assertTrue(dao.observeEvents(book).first().none { it.type in setOf(EventType.INCOME, EventType.EXPENSE, EventType.TRANSFER) })
        // DebtState и DebtSummary согласованы.
        assertEquals(rub("5000"), state(receivable.debtId).balance)
        assertEquals(state(receivable.debtId).partial, first.partial)
        assertEquals(state(receivable.debtId).overdue, first.overdue)
        assertEquals(state(receivable.debtId).closed, first.closed)
        assertEquals(state(receivable.debtId).direction, first.currentSide)
    }

    @Test
    fun d02LendReceiveAndBorrowRepayMoveAccountsBySide() = runBlocking {
        val ivan = createParty("Ivan")
        val lend = newDebt(
            ivan,
            DebtSide.RECEIVABLE,
            rub("10000"),
            title = "Lend",
            accountId = card,
            payment = rub("10000"),
        )
        assertEquals(-rub("10000").amountMinor, balance(card))
        assertEquals(0L, balance(cash))
        val lending = events().single { event -> event.debtMovements.any { it.debtId == lend.debtId } }
        assertEquals(EventType.DEBT_LEND, lending.type)
        assertEquals(card, lending.accountMovements.single().accountId)
        assertEquals(-rub("10000").amountMinor, lending.accountMovements.single().amount.amountMinor)
        assertEquals(rub("10000").amountMinor, lending.debtMovements.single().amount.amountMinor)
        assertEquals(dayStart(day), lending.header.date.toEpochMilli())
        assertTrue(lending.categoryAllocations.isEmpty())

        // Принимаем 6 000 наличными; дата платежа в будущем уже влияет на остаток (F08).
        val repayDay = day.plusDays(1)
        val repaymentId = repay(cash, rub("6000"), listOf(DebtShare(lend.debtId, rub("6000"))), date = repayDay, note = "Return")
        assertEquals(rub("6000").amountMinor, balance(cash))
        assertEquals(-rub("10000").amountMinor, balance(card))
        val afterLendRepay = summary(lend.debtId, today = day)
        assertEquals(rub("4000").amountMinor, afterLendRepay.balanceMinor)
        assertTrue(afterLendRepay.partial)
        assertFalse(afterLendRepay.closed)
        assertFalse(afterLendRepay.overdue)
        assertEquals(DebtSide.RECEIVABLE, afterLendRepay.currentSide)
        val repayment = requireNotNull(store.read(repaymentId))
        assertEquals(EventType.DEBT_REPAYMENT, repayment.type)
        assertEquals(dayStart(repayDay), repayment.header.date.toEpochMilli())
        assertEquals(cash, repayment.accountMovements.single().accountId)
        assertEquals(rub("6000").amountMinor, repayment.accountMovements.single().amount.amountMinor)
        assertEquals(-rub("6000").amountMinor, repayment.debtMovements.single().amount.amountMinor)
        assertTrue(repayment.categoryAllocations.isEmpty())

        // Зеркально: берём 10 000 на карту и возвращаем 6 000 наличными.
        val borrow = newDebt(
            ivan,
            DebtSide.PAYABLE,
            rub("10000"),
            title = "Borrow",
            accountId = card,
            payment = rub("10000"),
        )
        assertEquals(0L, balance(card))
        assertEquals(rub("6000").amountMinor, balance(cash))
        val borrowing = events().single { event -> event.debtMovements.any { it.debtId == borrow.debtId } }
        assertEquals(EventType.DEBT_BORROW, borrowing.type)
        assertEquals(card, borrowing.accountMovements.single().accountId)
        assertEquals(rub("10000").amountMinor, borrowing.accountMovements.single().amount.amountMinor)
        assertEquals(-rub("10000").amountMinor, borrowing.debtMovements.single().amount.amountMinor)
        repay(cash, rub("6000"), listOf(DebtShare(borrow.debtId, rub("6000"))), note = "Return borrowed")
        assertEquals(0L, balance(cash))
        assertEquals(0L, balance(card))
        val afterBorrowRepay = summary(borrow.debtId)
        assertEquals(-rub("4000").amountMinor, afterBorrowRepay.balanceMinor)
        assertTrue(afterBorrowRepay.partial)
        assertEquals(DebtSide.PAYABLE, afterBorrowRepay.currentSide)
        assertEquals(DebtSide.PAYABLE, afterBorrowRepay.originalSide)
        assertFalse(afterBorrowRepay.closed)
        assertFalse(afterBorrowRepay.overdue)
        assertEquals(-rub("4000"), state(borrow.debtId).balance)
        assertFalse(state(borrow.debtId).closed)
    }

    @Test
    fun d03OldestFirstAutoSharesThenManualEditKeepsOnePayment() = runBlocking {
        val ivan = createParty("Ivan")
        val a = newDebt(ivan, DebtSide.RECEIVABLE, rub("10000"), date = day)
        val b = newDebt(ivan, DebtSide.RECEIVABLE, rub("2000"), date = day.plusDays(1))
        val c = newDebt(ivan, DebtSide.RECEIVABLE, rub("15000"), date = day.plusDays(2))
        // Автоподбор ядра, как его вызывает UI: старые выдачи первыми, одинаковые даты — по id.
        val auto = journal().oldestFirst(listOf(c.debtId, b.debtId, a.debtId), rub("12000"))
        assertEquals(listOf(DebtShare(a.debtId, rub("10000")), DebtShare(b.debtId, rub("2000"))), auto)
        val paymentId = repay(card, rub("12000"), auto, note = "Auto")
        assertEquals(
            listOf(0L, 0L, rub("15000").amountMinor),
            listOf(a, b, c).map { summary(it.debtId).balanceMinor },
        )
        assertEquals(rub("12000").amountMinor, balance(card))

        // Ручная правка долей того же платежа: id, тип и создание сохраняются, версия растёт.
        val createdRevision = requireNotNull(dao.event(book, paymentId)).revision
        val manual = listOf(DebtShare(a.debtId, rub("5000")), DebtShare(c.debtId, rub("7000")))
        val editedAt = tick()
        val editedId = store.saveRepayment(paymentId, card, rub("12000"), manual, null, day, "Manual", user, editedAt)
        assertEquals(paymentId, editedId)
        val edited = requireNotNull(dao.event(book, paymentId))
        assertEquals(EventType.DEBT_REPAYMENT, edited.type)
        assertEquals(createdRevision.createdAt, edited.revision.createdAt)
        assertEquals(createdRevision.createdBy, edited.revision.createdBy)
        assertEquals(user, edited.revision.updatedBy)
        assertTrue(edited.revision.updatedAt > createdRevision.updatedAt)
        assertEquals("Manual", edited.note)
        assertEquals(
            listOf(rub("5000").amountMinor, rub("2000").amountMinor, rub("8000").amountMinor),
            listOf(a, b, c).map { summary(it.debtId).balanceMinor },
        )
        // Один платёж: одно событие, одно движение денег, две доли.
        val repayments = events().filter { it.type == EventType.DEBT_REPAYMENT }
        assertEquals(1, repayments.size)
        val payment = repayments.single()
        assertEquals(paymentId, payment.header.id)
        assertEquals(rub("12000").amountMinor, payment.accountMovements.single().amount.amountMinor)
        assertEquals(setOf(a.debtId, c.debtId), payment.debtMovements.map { it.debtId }.toSet())
        assertEquals(rub("12000").amountMinor, balance(card))
        assertEquals(1, dao.observeEvents(book).first().count { it.type == EventType.DEBT_REPAYMENT })
        assertTrue(summary(a.debtId).partial)
        assertTrue(summary(c.debtId).partial)
        assertFalse(summary(a.debtId).closed)
        assertEquals(rub("8000"), state(c.debtId).balance)
    }

    @Test
    fun d04NegotiatedCurrencyAmountsKeepDebtInItsCurrency() = runBlocking {
        val ivan = createParty("Ivan")
        // Выдали 100 USD с валютного счёта, договорились о долге 9 000 ₽.
        val debt = newDebt(
            ivan,
            DebtSide.RECEIVABLE,
            rub("9000"),
            title = "USD loan",
            accountId = usd,
            payment = usd("100"),
        )
        assertEquals(-usd("100").amountMinor, balance(usd))
        val opening = events().single { event -> event.debtMovements.any { it.debtId == debt.debtId } }
        assertEquals(EventType.DEBT_LEND, opening.type)
        assertEquals(-usd("100").amountMinor, opening.accountMovements.single().amount.amountMinor)
        assertEquals(rub("9000").amountMinor, opening.debtMovements.single().amount.amountMinor)
        assertEquals("USD", opening.accountMovements.single().amount.currencyCode)
        assertEquals("RUB", opening.debtMovements.single().amount.currencyCode)

        // Вернули 100 USD, зачли 8 000 ₽: остаток 1 000 ₽, деньги +100 USD, курсовых результатов нет.
        repay(usd, usd("100"), listOf(DebtShare(debt.debtId, rub("8000"))), note = "Return USD")
        assertEquals(0L, balance(usd))
        assertEquals(0L, balance(card))
        val result = summary(debt.debtId)
        assertEquals(rub("1000").amountMinor, result.balanceMinor)
        assertEquals("RUB", result.currency)
        assertEquals(DebtSide.RECEIVABLE, result.currentSide)
        assertTrue(result.partial)
        assertFalse(result.closed)
        assertTrue(events().all { it.categoryAllocations.isEmpty() })
        assertTrue(dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).isEmpty())
        assertEquals(rub("1000"), state(debt.debtId).balance)
    }

    @Test
    fun d05OverpaymentBecomesOppositeSideOrChosenIncomeExpense() = runBlocking {
        val ivan = createParty("Ivan")
        // По умолчанию переплата становится встречным остатком без нового Debt.
        val receivable = newDebt(ivan, DebtSide.RECEIVABLE, rub("9000"), title = "Receivable")
        val defaultOverpayment = repay(card, rub("10000"), listOf(DebtShare(receivable.debtId, rub("10000"))), note = "Overpay")
        val flipped = summary(receivable.debtId)
        assertEquals(-rub("1000").amountMinor, flipped.balanceMinor)
        assertEquals(DebtSide.PAYABLE, flipped.currentSide)
        assertEquals(DebtSide.RECEIVABLE, flipped.originalSide)
        assertFalse(flipped.closed)
        assertFalse(flipped.partial)
        assertFalse(flipped.overdue)
        assertEquals(rub("10000").amountMinor, balance(card))
        val overpayment = requireNotNull(store.read(defaultOverpayment))
        assertTrue(overpayment.categoryAllocations.isEmpty())
        assertEquals(-rub("10000").amountMinor, overpayment.debtMovements.single().amount.amountMinor)

        // С выбором дохода: долг закрыт, 1 000 ₽ — доход в выбранной категории.
        val withIncome = newDebt(ivan, DebtSide.RECEIVABLE, rub("9000"), title = "Receivable income")
        val incomeRepayment = repay(
            card,
            rub("10000"),
            listOf(DebtShare(withIncome.debtId, rub("9000"))),
            surplus = AllocationPart(salary, rub("1000")),
            note = "Income overpay",
        )
        val closed = summary(withIncome.debtId)
        assertEquals(0L, closed.balanceMinor)
        assertNull(closed.currentSide)
        assertTrue(closed.closed)
        assertFalse(closed.partial)
        assertFalse(closed.overdue)
        val income = requireNotNull(store.read(incomeRepayment))
        val incomePart = income.categoryAllocations.single()
        assertEquals(salary, incomePart.categoryId)
        assertEquals(rub("1000").amountMinor, incomePart.amount.amountMinor)
        assertEquals(Direction.INCOME, incomePart.direction)
        assertEquals(AllocationRole.REGULAR, incomePart.role)
        assertEquals(rub("10000").amountMinor, income.accountMovements.single().amount.amountMinor)

        // Зеркально: PAYABLE, платёж с карты, по умолчанию — встречное требование.
        val payable = newDebt(ivan, DebtSide.PAYABLE, rub("9000"), title = "Payable")
        val mirrorOverpayment = repay(card, rub("10000"), listOf(DebtShare(payable.debtId, rub("10000"))), note = "Mirror overpay")
        val mirror = summary(payable.debtId)
        assertEquals(rub("1000").amountMinor, mirror.balanceMinor)
        assertEquals(DebtSide.RECEIVABLE, mirror.currentSide)
        assertEquals(DebtSide.PAYABLE, mirror.originalSide)
        assertFalse(mirror.partial)
        assertTrue(requireNotNull(store.read(mirrorOverpayment)).categoryAllocations.isEmpty())
        // С выбором расхода: долг закрыт, 1 000 ₽ — расход в выбранной категории.
        val withExpense = newDebt(ivan, DebtSide.PAYABLE, rub("9000"), title = "Payable expense")
        val expenseRepayment = repay(
            card,
            rub("10000"),
            listOf(DebtShare(withExpense.debtId, rub("9000"))),
            surplus = AllocationPart(transport, rub("1000")),
            note = "Expense overpay",
        )
        val mirrorClosed = summary(withExpense.debtId)
        assertEquals(0L, mirrorClosed.balanceMinor)
        assertTrue(mirrorClosed.closed)
        assertNull(mirrorClosed.currentSide)
        val expense = requireNotNull(store.read(expenseRepayment))
        val expensePart = expense.categoryAllocations.single()
        assertEquals(Direction.EXPENSE, expensePart.direction)
        assertEquals(transport, expensePart.categoryId)
        assertEquals(rub("1000").amountMinor, expensePart.amount.amountMinor)
        assertEquals(-rub("10000").amountMinor, expense.accountMovements.single().amount.amountMinor)

        // Дополнительный Debt не создан ни в одном случае; деньги сошлись.
        assertEquals(4, summaries().size)
        assertEquals(4, dao.debtRows(book).size)
        assertEquals(0L, balance(card))
        assertEquals(0L, balance(cash))
        // В отчёт попали только явно выбранные переплаты.
        val totals = dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE)
        assertEquals(rub("1000").amountMinor, totals.filter { it.direction == Direction.INCOME }.sumOf { it.total })
        assertEquals(rub("1000").amountMinor, totals.filter { it.direction == Direction.EXPENSE }.sumOf { it.total })
        assertEquals(2, events().count { it.categoryAllocations.isNotEmpty() })
    }

    @Test
    fun d06ConcurrentPaymentsSyncInBothDeliveryOrders() = runBlocking {
        val ivan = createParty("Ivan")
        val petr = createParty("Petr")
        val first = newDebt(ivan, DebtSide.RECEIVABLE, rub("10000"), title = "First")
        val second = newDebt(petr, DebtSide.RECEIVABLE, rub("10000"), title = "Second")
        val secondDb = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
        try {
            val cloud = MemoryCloud()
            val replicaA = RoomReplica(db, user)
            val replicaB = RoomReplica(secondDb, otherUser)
            val storeB = LedgerStore(secondDb, book)
            val syncA = LedgerSync(replicaA, cloud)
            val syncB = LedgerSync(replicaB, cloud)
            syncA.refresh(book)
            syncB.refresh(book)
            assertEquals(2, secondDb.dao().debtRows(book).size)

            // Первый долг: сначала платёж 8 000 с первого телефона, затем 5 000 со второго.
            repay(card, rub("8000"), listOf(DebtShare(first.debtId, rub("8000"))), note = "A 8000")
            syncA.refresh(book)
            syncB.refresh(book)
            storeB.saveRepayment(null, card, rub("5000"), listOf(DebtShare(first.debtId, rub("5000"))), null, day, "B 5000", otherUser, tick())
            // Второй долг: сначала платёж 5 000 со второго телефона, затем 8 000 с первого.
            storeB.saveRepayment(null, card, rub("5000"), listOf(DebtShare(second.debtId, rub("5000"))), null, day, "B 5000", otherUser, tick())
            syncB.refresh(book)
            syncA.refresh(book)
            repay(card, rub("8000"), listOf(DebtShare(second.debtId, rub("8000"))), note = "A 8000")
            syncA.refresh(book)
            syncB.refresh(book)

            // Оба порядка доставки дают одинаковый итог: −3 000 по каждому долгу и 26 000 ₽ на счету.
            for (current in listOf(db, secondDb)) {
                assertEquals(-rub("3000").amountMinor, current.dao().outstanding(book, first.debtId))
                assertEquals(-rub("3000").amountMinor, current.dao().outstanding(book, second.debtId))
                assertEquals(rub("26000").amountMinor, current.dao().balance(book, card))
                assertEquals(6, current.dao().observeEvents(book).first().size)
                assertEquals(2, current.dao().debtRows(book).size)
            }
            // Повторная доставка не меняет итог и не создаёт дублей.
            syncA.refresh(book)
            syncB.refresh(book)
            syncA.refresh(book)
            syncB.refresh(book)
            assertEquals(6, dao.observeEvents(book).first().size)
            assertEquals(rub("26000").amountMinor, balance(card))
            assertEquals(-rub("3000").amountMinor, dao.outstanding(book, first.debtId))
            assertEquals(-rub("3000").amountMinor, secondDb.dao().outstanding(book, first.debtId))
            assertEquals(6, secondDb.dao().observeEvents(book).first().size)
            assertEquals(rub("26000").amountMinor, secondDb.dao().balance(book, card))
            assertEquals(2, summaries().size)
        } finally {
            secondDb.close()
        }
    }

    @Test
    fun d07WriteOffAffectsReportAndNeverMovesMoney() = runBlocking {
        val ivan = createParty("Ivan")
        // Системная категория находится по роли, даже если её переименовали.
        store.updateCategory(writeOffExpense, "Debt forgiven", Direction.EXPENSE, "receipt", "red", user, tick())
        val receivable = newDebt(ivan, DebtSide.RECEIVABLE, rub("4000"), title = "Ivan owes")
        val first = writeOff(receivable.debtId, rub("1000"), note = "Part")
        var current = summary(receivable.debtId)
        assertEquals(rub("3000").amountMinor, current.balanceMinor)
        assertTrue(current.partial)
        assertFalse(current.closed)
        val allocation = dao.allocation(book, first).single()
        assertEquals(writeOffExpense, allocation.categoryId)
        assertEquals(Direction.EXPENSE, allocation.direction)
        assertEquals(rub("1000").amountMinor, allocation.amount)
        assertEquals(0, dao.cash(book, first).size)
        val second = writeOff(receivable.debtId, rub("3000"), date = day.plusDays(1), note = "Rest")
        current = summary(receivable.debtId)
        assertEquals(0L, current.balanceMinor)
        assertTrue(current.closed)
        assertNull(current.currentSide)
        assertFalse(current.partial)
        assertFalse(current.overdue)
        assertEquals(0L, balance(card))
        assertEquals(0L, balance(cash))
        assertEquals(
            rub("4000").amountMinor,
            dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).filter { it.direction == Direction.EXPENSE }.sumOf { it.total },
        )
        val forgiven = requireNotNull(store.read(second))
        assertEquals(EventType.DEBT_WRITE_OFF, forgiven.type)
        assertEquals(writeOffExpense, forgiven.categoryAllocations.single().categoryId)
        assertTrue(forgiven.accountMovements.isEmpty())

        // Прощение семьи: PAYABLE, доход в системной категории «Прощённый долг».
        val payable = newDebt(ivan, DebtSide.PAYABLE, rub("4000"), title = "I owe Ivan")
        val incomeId = writeOff(payable.debtId, rub("4000"), note = "Forgiven")
        assertEquals(0L, summary(payable.debtId).balanceMinor)
        assertTrue(summary(payable.debtId).closed)
        val forgivenIncome = requireNotNull(store.read(incomeId))
        assertEquals(writeOffIncome, forgivenIncome.categoryAllocations.single().categoryId)
        assertEquals(Direction.INCOME, forgivenIncome.categoryAllocations.single().direction)
        assertEquals(
            rub("4000").amountMinor,
            dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).filter { it.direction == Direction.INCOME }.sumOf { it.total },
        )
        assertEquals(0L, balance(card))

        // Допускается выбранная активная категория того же направления.
        val custom = newDebt(ivan, DebtSide.RECEIVABLE, rub("500"), title = "Custom")
        val customId = writeOff(custom.debtId, rub("500"), categoryId = food)
        assertEquals(food, requireNotNull(store.read(customId)).categoryAllocations.single().categoryId)
        assertEquals(0L, summary(custom.debtId).balanceMinor)

        // Сумма сверх остатка, категория чужого направления и архивная категория отклоняются.
        val open = newDebt(ivan, DebtSide.RECEIVABLE, rub("1000"), title = "Limit")
        val archived = UUID.randomUUID()
        assertTrue(store.createCategory(archived, "Archived", Direction.EXPENSE, "star", "pink", user, tick()))
        store.archiveCategory(archived, user, tick())
        val eventsBefore = snapshot()
        expectError(LedgerError.INVALID_AMOUNT) { writeOff(open.debtId, rub("1001")) }
        expectError(LedgerError.INVALID_CATEGORY) { writeOff(open.debtId, rub("100"), categoryId = salary) }
        expectError(LedgerError.ARCHIVED_REFERENCE) { writeOff(open.debtId, rub("100"), categoryId = archived) }
        assertEquals(eventsBefore, snapshot())
        assertEquals(rub("1000").amountMinor, summary(open.debtId).balanceMinor)
        assertEquals(0L, balance(card))

        // Правка существующего списания: тот же id, создание сохранено, версия и отчёт растут.
        val editable = newDebt(ivan, DebtSide.RECEIVABLE, rub("4000"), title = "Editable")
        val editId = writeOff(editable.debtId, rub("1000"), note = "First")
        val createdRevision = requireNotNull(dao.event(book, editId)).revision
        val editedAt = tick()
        val sameId = store.saveWriteOff(editId, editable.debtId, rub("1500"), null, day.plusDays(2), "Edited", user, editedAt)
        assertEquals(editId, sameId)
        val editedRow = requireNotNull(dao.event(book, editId))
        assertEquals(createdRevision.createdAt, editedRow.revision.createdAt)
        assertEquals(createdRevision.createdBy, editedRow.revision.createdBy)
        assertTrue(editedRow.revision.updatedAt > createdRevision.updatedAt)
        assertEquals("Edited", editedRow.note)
        assertEquals(EventType.DEBT_WRITE_OFF, editedRow.type)
        assertEquals(rub("2500").amountMinor, summary(editable.debtId).balanceMinor)
        assertEquals(rub("1500").amountMinor, dao.allocation(book, editId).single().amount)
        assertEquals(1, events().count { it.type == EventType.DEBT_WRITE_OFF && it.debtMovements.any { m -> m.debtId == editable.debtId } })
        val afterEditExpense = dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE)
            .filter { it.direction == Direction.EXPENSE }.sumOf { it.total }
        assertEquals(rub("6000").amountMinor, afterEditExpense)
        // Больше исходной выдачи списать нельзя: за вычетом правки остаток 4 000 ₽.
        val beforeOvershoot = snapshot()
        expectError(LedgerError.INVALID_AMOUNT) { writeOff(editable.debtId, rub("5000"), eventId = editId) }
        assertEquals(beforeOvershoot, snapshot())
        assertEquals(rub("2500").amountMinor, summary(editable.debtId).balanceMinor)
        store.saveWriteOff(editId, editable.debtId, rub("3000"), null, day.plusDays(2), "Still editable", user, tick())
        assertEquals(rub("1000").amountMinor, summary(editable.debtId).balanceMinor)
        assertEquals(rub("3000").amountMinor, dao.allocation(book, editId).single().amount)
        assertTrue(summary(editable.debtId).partial)
    }

    @Test
    fun d08OffsetAcrossCounterpartiesCurrenciesAndSides() = runBlocking {
        val ivan = createParty("Ivan")
        val petr = createParty("Petr")
        val rubDebt = newDebt(ivan, DebtSide.RECEIVABLE, rub("10000"), title = "Ivan owes")
        val usdDebt = newDebt(petr, DebtSide.PAYABLE, usd("100"), title = "Petr is owed")
        // Разные контрагенты и валюты: 9 000 ₽ за 100 USD; деньги и распределения не двигаются.
        val offsetId = offset(rubDebt.debtId, rub("9000"), usdDebt.debtId, usd("100"), note = "Offset")
        assertEquals(rub("1000").amountMinor, summary(rubDebt.debtId).balanceMinor)
        assertEquals(0L, summary(usdDebt.debtId).balanceMinor)
        assertTrue(summary(usdDebt.debtId).closed)
        assertNull(summary(usdDebt.debtId).currentSide)
        assertEquals(DebtSide.RECEIVABLE, summary(rubDebt.debtId).currentSide)
        val offsetEvent = requireNotNull(store.read(offsetId))
        assertEquals(EventType.DEBT_OFFSET, offsetEvent.type)
        assertTrue(offsetEvent.accountMovements.isEmpty())
        assertTrue(offsetEvent.categoryAllocations.isEmpty())
        assertEquals(2, offsetEvent.debtMovements.size)
        val byDebt = offsetEvent.debtMovements.associateBy { it.debtId }
        assertEquals(-rub("9000").amountMinor, byDebt.getValue(rubDebt.debtId).amount.amountMinor)
        assertEquals(usd("100").amountMinor, byDebt.getValue(usdDebt.debtId).amount.amountMinor)
        assertEquals("RUB", byDebt.getValue(rubDebt.debtId).amount.currencyCode)
        assertEquals("USD", byDebt.getValue(usdDebt.debtId).amount.currencyCode)
        assertEquals(0L, balance(card))
        assertEquals(0L, balance(cash))
        assertEquals(0L, balance(usd))

        // Правка зачёта тем же id: суммы и заметка меняются, создание сохраняется, версия растёт.
        val offsetRevision = requireNotNull(dao.event(book, offsetId)).revision
        val editedAt = tick()
        store.saveOffset(offsetId, rubDebt.debtId, rub("4000"), usdDebt.debtId, usd("40"), day, "Edited offset", user, editedAt)
        assertEquals(rub("6000").amountMinor, summary(rubDebt.debtId).balanceMinor)
        assertEquals(-usd("60").amountMinor, summary(usdDebt.debtId).balanceMinor)
        val editedOffset = requireNotNull(store.read(offsetId))
        assertEquals(offsetId, editedOffset.header.id)
        assertEquals(EventType.DEBT_OFFSET, editedOffset.type)
        assertEquals("Edited offset", editedOffset.header.note)
        assertEquals(2, editedOffset.debtMovements.size)
        assertEquals(1, events().count { it.type == EventType.DEBT_OFFSET })
        val editedOffsetRow = requireNotNull(dao.event(book, offsetId))
        assertEquals(offsetRevision.createdAt, editedOffsetRow.revision.createdAt)
        assertEquals(offsetRevision.createdBy, editedOffsetRow.revision.createdBy)
        assertEquals(editedAt, editedOffsetRow.revision.updatedAt)
        assertEquals(-rub("4000").amountMinor, editedOffset.debtMovements.single { it.debtId == rubDebt.debtId }.amount.amountMinor)
        assertEquals(usd("40").amountMinor, editedOffset.debtMovements.single { it.debtId == usdDebt.debtId }.amount.amountMinor)
        assertEquals(0L, balance(card))
        assertEquals(0L, balance(usd))

        // Удаление только зачёта возвращает обе позиции к состоянию без события.
        store.deleteDebtEvent(offsetId, user, tick())
        assertEquals(rub("10000").amountMinor, summary(rubDebt.debtId).balanceMinor)
        assertEquals(-usd("100").amountMinor, summary(usdDebt.debtId).balanceMinor)
        assertFalse(summary(usdDebt.debtId).closed)
        assertEquals(DebtSide.PAYABLE, summary(usdDebt.debtId).currentSide)
        // Повторное удаление — no-op, версия не меняется.
        val deletedRevision = requireNotNull(dao.event(book, offsetId)).revision
        store.deleteDebtEvent(offsetId, user, tick())
        assertEquals(deletedRevision, requireNotNull(dao.event(book, offsetId)).revision)

        // Один человек и одна валюта: встречные долги уменьшаются по модулю на равную сумму.
        val receivable = newDebt(ivan, DebtSide.RECEIVABLE, rub("5000"), title = "Ivan owes me")
        val payable = newDebt(ivan, DebtSide.PAYABLE, rub("3000"), title = "I owe Ivan")
        val sameId = offset(receivable.debtId, rub("3000"), payable.debtId, rub("3000"), note = "Same party")
        assertEquals(rub("2000").amountMinor, summary(receivable.debtId).balanceMinor)
        assertEquals(0L, summary(payable.debtId).balanceMinor)
        assertTrue(summary(payable.debtId).closed)
        assertEquals(DebtSide.RECEIVABLE, summary(receivable.debtId).currentSide)
        assertEquals(rub("2000"), state(receivable.debtId).balance)
        assertEquals(0L, state(payable.debtId).balance.amountMinor)

        // Ошибки ядра: превышение остатка, одинаковые стороны, несовпадение сумм одной валюты,
        // один и тот же долг в обеих сторонах, нулевая сторона.
        val extra = newDebt(ivan, DebtSide.RECEIVABLE, rub("2000"), title = "Extra")
        val extraPayable = newDebt(ivan, DebtSide.PAYABLE, rub("3000"), title = "Extra payable")
        val eventsBefore = snapshot()
        expectError(LedgerError.INVALID_AMOUNT) { offset(extra.debtId, rub("2001"), extraPayable.debtId, rub("2001")) }
        expectError(LedgerError.INVALID_AMOUNT) { offset(extra.debtId, rub("1000"), receivable.debtId, rub("1000")) }
        expectError(LedgerError.INVALID_RATE) { offset(extra.debtId, rub("1000"), extraPayable.debtId, rub("2000")) }
        expectError(LedgerError.INVALID_SHAPE) { offset(extra.debtId, rub("1000"), extra.debtId, rub("1000")) }
        expectError(LedgerError.INVALID_AMOUNT) { offset(extra.debtId, rub("0"), extraPayable.debtId, rub("1000")) }
        assertEquals(eventsBefore, snapshot())
        assertEquals(rub("2000").amountMinor, summary(extra.debtId).balanceMinor)
        assertEquals(-rub("3000").amountMinor, summary(extraPayable.debtId).balanceMinor)

        // Удаление зачёта с одним человеком возвращает оба долга.
        store.deleteDebtEvent(sameId, user, tick())
        assertEquals(rub("5000").amountMinor, summary(receivable.debtId).balanceMinor)
        assertEquals(-rub("3000").amountMinor, summary(payable.debtId).balanceMinor)
        assertFalse(summary(payable.debtId).closed)
        assertEquals(0L, balance(card))
    }

    @Test
    fun d09InitialIssueEditRespectsSettledPrincipal() = runBlocking {
        val ivan = createParty("Ivan")
        val debt = newDebt(
            ivan,
            DebtSide.RECEIVABLE,
            rub("10000"),
            title = "Lend",
            accountId = card,
            payment = rub("10000"),
        )
        repay(cash, rub("6000"), listOf(DebtShare(debt.debtId, rub("6000"))))
        val opening = events().single { it.type == EventType.DEBT_LEND }
        val openingId = opening.header.id
        val openingRevision = requireNotNull(dao.event(book, openingId)).revision
        assertEquals(rub("4000").amountMinor, summary(debt.debtId).balanceMinor)

        // 8 000 допустимы: остаток 2 000 ₽; платёж меняется вместе с суммой выдачи.
        val editedAt = tick()
        store.editDebtIssue(debt.debtId, openingId, rub("8000"), card, rub("8000"), day, "8k", user, editedAt)
        val after8k = summary(debt.debtId)
        assertEquals(rub("2000").amountMinor, after8k.balanceMinor)
        assertTrue(after8k.partial)
        assertEquals(-rub("8000").amountMinor, balance(card))
        assertEquals(rub("6000").amountMinor, balance(cash))
        val editedEvent = requireNotNull(store.read(openingId))
        assertEquals(EventType.DEBT_LEND, editedEvent.type)
        assertEquals(openingId, editedEvent.header.id)
        assertEquals("8k", editedEvent.header.note)
        val editedRow = requireNotNull(dao.event(book, openingId))
        assertEquals(openingRevision.createdAt, editedRow.revision.createdAt)
        assertEquals(openingRevision.createdBy, editedRow.revision.createdBy)
        assertEquals(editedAt, editedRow.revision.updatedAt)
        assertEquals(rub("8000").amountMinor, editedEvent.debtMovements.single().amount.amountMinor)
        assertEquals(-rub("8000").amountMinor, editedEvent.accountMovements.single().amount.amountMinor)

        // 6 000 допустимы: остаток ноль; 4 000 запрещены — возникла бы невыбранная переплата.
        store.editDebtIssue(debt.debtId, openingId, rub("6000"), card, rub("6000"), day.plusDays(1), "6k", user, tick())
        assertEquals(0L, summary(debt.debtId).balanceMinor)
        assertTrue(summary(debt.debtId).closed)
        assertEquals(-rub("6000").amountMinor, balance(card))
        assertEquals(rub("6000").amountMinor, balance(cash))
        val beforeRejected = snapshot()
        expectError(LedgerError.INVALID_AMOUNT) {
            store.editDebtIssue(debt.debtId, openingId, rub("4000"), card, rub("4000"), day, "4k", user, tick())
        }
        assertEquals(beforeRejected, snapshot())
        assertEquals(0L, summary(debt.debtId).balanceMinor)

        // Отказ от платежа при существующем погашении — несовместимый вид начального события.
        expectError(LedgerError.INVALID_SHAPE) {
            store.editDebtIssue(debt.debtId, openingId, rub("6000"), null, null, day, "", user, tick())
        }
        // Чужая валюта выдачи отклоняется ядром.
        expectError(LedgerError.CURRENCY_MISMATCH) {
            store.editDebtIssue(debt.debtId, openingId, usd("100"), usd, usd("100"), day, "", user, tick())
        }
        // Погашение нельзя передать как начальное событие.
        val repaymentId = events().single { it.type == EventType.DEBT_REPAYMENT }.header.id
        expectFailure { store.editDebtIssue(debt.debtId, repaymentId, rub("1000"), null, null, day, "", user, tick()) }
        expectFailure { store.editDebtIssue(debt.debtId, UUID.randomUUID(), rub("1000"), null, null, day, "", user, tick()) }

        // Правка счёта и суммы платежа вместе: старая выдача с карты снимается, новая идёт с наличных.
        val moved = newDebt(ivan, DebtSide.RECEIVABLE, rub("10000"), title = "Moved", accountId = card, payment = rub("10000"))
        val movedOpening = events().single { event -> event.debtMovements.singleOrNull()?.debtId == moved.debtId && event.type == EventType.DEBT_LEND }
        store.editDebtIssue(moved.debtId, movedOpening.header.id, rub("7000"), cash, rub("7000"), day, "Moved", user, tick())
        assertEquals(rub("7000").amountMinor, summary(moved.debtId).balanceMinor)
        assertEquals(-rub("6000").amountMinor, balance(card))
        assertEquals(-rub("1000").amountMinor, balance(cash))
        val movedEvent = requireNotNull(store.read(movedOpening.header.id))
        assertEquals(cash, movedEvent.accountMovements.single().accountId)
        assertEquals(-rub("7000").amountMinor, movedEvent.accountMovements.single().amount.amountMinor)

        // Смена направления и валюты при истории запрещена самим ядром.
        val saved = requireNotNull(dao.debt(book, moved.debtId)).toDebt(book)
        expectError(LedgerError.CURRENCY_MISMATCH) { journal().editDebt(saved, saved.copy(currencyCode = "USD")) }
        expectError(LedgerError.INVALID_SHAPE) { journal().editDebt(saved, saved.copy(originalDirection = DebtSide.PAYABLE)) }
        assertEquals(rub("7000").amountMinor, summary(moved.debtId).balanceMinor)
        assertEquals("RUB", summary(moved.debtId).currency)
    }

    @Test
    fun d10RemoveCancelsMoneyAndWriteOffKeepsExpense() = runBlocking {
        val ivan = createParty("Ivan")
        val removed = newDebt(
            ivan,
            DebtSide.RECEIVABLE,
            rub("10000"),
            title = "Removed",
            accountId = card,
            payment = rub("10000"),
        )
        val paymentId = repay(card, rub("6000"), listOf(DebtShare(removed.debtId, rub("6000"))))
        assertEquals(-rub("4000").amountMinor, balance(card))
        assertEquals(rub("4000").amountMinor, summary(removed.debtId).balanceMinor)

        // Удаление долга возвращает исходные остатки счетов без расхода и без движений.
        store.removeDebt(removed.debtId, user, tick())
        assertEquals(0L, balance(card))
        assertTrue(summaries().none { it.id == removed.debtId })
        assertTrue(dao.debtRows(book).none { it.id == removed.debtId })
        assertTrue(requireNotNull(dao.debt(book, removed.debtId)).revision.deleted)
        assertTrue(events().isEmpty())
        assertEquals(0L, dao.outstanding(book, removed.debtId))
        assertTrue(dao.claimEvents(book, removed.debtId).isEmpty())
        assertTrue(dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).isEmpty())
        // Мягкое удаление: дочерние строки остались для синхронизации.
        assertEquals(1, dao.claim(book, paymentId).size)
        assertEquals(1, dao.cash(book, paymentId).size)
        // Повторная отмена — no-op, версия не меняется.
        val debtRevision = requireNotNull(dao.debt(book, removed.debtId)).revision
        store.removeDebt(removed.debtId, user, tick())
        assertEquals(debtRevision, requireNotNull(dao.debt(book, removed.debtId)).revision)

        // В отдельном прогоне списание оставляет чистое изменение денег −4 000 и расход 4 000.
        val written = newDebt(
            ivan,
            DebtSide.RECEIVABLE,
            rub("10000"),
            title = "Written",
            accountId = card,
            payment = rub("10000"),
        )
        repay(card, rub("6000"), listOf(DebtShare(written.debtId, rub("6000"))))
        writeOff(written.debtId, rub("4000"), note = "Forgive")
        assertEquals(-rub("4000").amountMinor, balance(card))
        assertTrue(summary(written.debtId).closed)
        assertEquals(3, events().size)
        val lastWriteOff = events().single { it.type == EventType.DEBT_WRITE_OFF }
        assertTrue(lastWriteOff.accountMovements.isEmpty())
        assertEquals(
            rub("4000").amountMinor,
            dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).filter { it.direction == Direction.EXPENSE }.sumOf { it.total },
        )
        assertEquals(writeOffExpense, lastWriteOff.categoryAllocations.single().categoryId)
    }

    @Test
    fun d11SharedPaymentLosesOnlyRemovedShareAndRejectsForeignCurrency() = runBlocking {
        val ivan = createParty("Ivan")
        val a = newDebt(ivan, DebtSide.RECEIVABLE, rub("6000"), title = "A")
        val b = newDebt(ivan, DebtSide.RECEIVABLE, rub("3000"), title = "B")
        // Одним валютным платежом распределить рублёвые долги нельзя: валюта счёта должна совпадать.
        val before = snapshot()
        expectError(LedgerError.CURRENCY_MISMATCH) {
            store.saveRepayment(
                null,
                usd,
                usd("120"),
                listOf(DebtShare(a.debtId, rub("6000")), DebtShare(b.debtId, rub("3000"))),
                null,
                day,
                "",
                user,
                tick(),
            )
        }
        assertEquals(before, snapshot())
        assertEquals(rub("6000").amountMinor, summary(a.debtId).balanceMinor)
        assertEquals(rub("3000").amountMinor, summary(b.debtId).balanceMinor)

        // Один платёж 9 000 ₽ закрывает оба долга.
        val paymentId = repay(
            card,
            rub("9000"),
            listOf(DebtShare(a.debtId, rub("6000")), DebtShare(b.debtId, rub("3000"))),
            note = "Shared",
        )
        assertEquals(rub("9000").amountMinor, balance(card))
        assertEquals(0L, summary(a.debtId).balanceMinor)
        assertEquals(0L, summary(b.debtId).balanceMinor)
        // Отмена первого долга оставляет платёж 3 000 ₽ и долю второго; другие долги не тронуты.
        store.removeDebt(a.debtId, user, tick())
        assertTrue(requireNotNull(dao.debt(book, a.debtId)).revision.deleted)
        assertTrue(summary(b.debtId).closed)
        assertEquals(0L, summary(b.debtId).balanceMinor)
        val shared = requireNotNull(store.read(paymentId))
        assertEquals(EventType.DEBT_REPAYMENT, shared.type)
        assertFalse(shared.header.deleted)
        assertEquals(rub("3000").amountMinor, shared.accountMovements.single().amount.amountMinor)
        assertEquals(listOf(DebtShare(b.debtId, rub("-3000"))), shared.debtMovements.map { DebtShare(it.debtId, it.amount) })
        assertTrue(shared.categoryAllocations.isEmpty())
        assertEquals(rub("3000").amountMinor, balance(card))
        assertEquals(2, events().size)
        // Повторная отмена первого долга уже ничего не меняет.
        val revision = requireNotNull(dao.debt(book, a.debtId)).revision
        store.removeDebt(a.debtId, user, tick())
        assertEquals(revision, requireNotNull(dao.debt(book, a.debtId)).revision)
        // Если удалить и второй (последний) долг общего платежа, платёж исчезает целиком.
        store.removeDebt(b.debtId, user, tick())
        assertEquals(0L, balance(card))
        assertTrue(events().isEmpty())
        val removedPayment = requireNotNull(dao.event(book, paymentId))
        assertTrue(removedPayment.revision.deleted)
        assertTrue(removedPayment.revision.updatedAt > shared.header.updatedAt.toEpochMilli())
        assertEquals(1, dao.cash(book, paymentId).size)
    }

    @Test
    fun d12DueDatePartialOverdueAndReopening() = runBlocking {
        val ivan = createParty("Ivan")
        val dueDay = LocalDate.of(2026, 12, 22)
        val debt = newDebt(ivan, DebtSide.RECEIVABLE, rub("1000"), title = "Due", dueDate = dueDay)
        // Сегодня срок — ещё не просрочен; на следующий местный день при ненулевом остатке — просрочен.
        assertFalse(summary(debt.debtId, dueDay).overdue)
        assertFalse(summary(debt.debtId, dueDay).partial)
        assertFalse(summary(debt.debtId, dueDay).closed)
        assertEquals(DebtSide.RECEIVABLE, summary(debt.debtId, dueDay).currentSide)
        assertEquals(dueDay.toEpochDay(), summary(debt.debtId, dueDay).dueDate)
        val nextDay = summary(debt.debtId, dueDay.plusDays(1))
        assertTrue(nextDay.overdue)
        assertFalse(nextDay.partial)

        // Частичное погашение: partial только на исходной стороне и при ненулевом остатке.
        val firstRepayment = repay(cash, rub("400"), listOf(DebtShare(debt.debtId, rub("400"))), date = dueDay)
        val partial = summary(debt.debtId, dueDay.plusDays(1))
        assertTrue(partial.partial)
        assertTrue(partial.overdue)
        assertEquals(rub("600").amountMinor, partial.balanceMinor)
        val secondRepayment = repay(cash, rub("600"), listOf(DebtShare(debt.debtId, rub("600"))), date = dueDay)
        val closed = summary(debt.debtId, dueDay.plusDays(1))
        assertTrue(closed.closed)
        assertNull(closed.currentSide)
        assertFalse(closed.overdue)
        assertFalse(closed.partial)
        assertEquals(0L, closed.balanceMinor)
        assertFalse(requireNotNull(dao.event(book, firstRepayment)).revision.deleted)
        assertFalse(requireNotNull(dao.event(book, secondRepayment)).revision.deleted)

        // Удаление погашения снова открывает долг и возвращает просрочку.
        store.deleteDebtEvent(secondRepayment, user, tick())
        val reopened = summary(debt.debtId, dueDay.plusDays(1))
        assertFalse(reopened.closed)
        assertTrue(reopened.overdue)
        assertTrue(reopened.partial)
        assertEquals(rub("600").amountMinor, reopened.balanceMinor)
        // Списание закрывает долг без движения денег; удаление списания тоже снова открывает.
        val writeOffId = writeOff(debt.debtId, rub("600"), date = dueDay)
        assertEquals(0L, summary(debt.debtId, dueDay.plusDays(1)).balanceMinor)
        assertTrue(summary(debt.debtId, dueDay.plusDays(1)).closed)
        assertFalse(summary(debt.debtId, dueDay.plusDays(1)).overdue)
        store.deleteDebtEvent(writeOffId, user, tick())
        val afterWriteOffRemoval = summary(debt.debtId, dueDay.plusDays(1))
        assertTrue(afterWriteOffRemoval.overdue)
        assertEquals(rub("600").amountMinor, afterWriteOffRemoval.balanceMinor)
        assertEquals(rub("400").amountMinor, balance(cash))

        // Начальное событие через deleteDebtEvent не отменяется: только полная отмена долга.
        val openingId = events().single { it.type == EventType.DEBT_OPENING }.header.id
        expectFailure { store.deleteDebtEvent(openingId, user, tick()) }
        assertFalse(requireNotNull(dao.event(book, openingId)).revision.deleted)

        // Смена направления из-за переплаты не наследует старую просрочку и partial.
        val flipped = newDebt(ivan, DebtSide.RECEIVABLE, rub("100"), dueDate = dueDay)
        repay(card, rub("200"), listOf(DebtShare(flipped.debtId, rub("200"))), date = dueDay)
        val reversed = summary(flipped.debtId, dueDay.plusDays(1))
        assertEquals(DebtSide.PAYABLE, reversed.currentSide)
        assertEquals(-rub("100").amountMinor, reversed.balanceMinor)
        assertFalse(reversed.overdue)
        assertFalse(reversed.partial)
        assertFalse(reversed.closed)
    }

    @Test
    fun d13RemoveReversedChainAndKeepChosenOverpaymentCategory() = runBlocking {
        val ivan = createParty("Ivan")
        // Цепочка без выбранной категории: выдача 9 000, поступление 10 000 и возврат встречных 1 000.
        val chain = newDebt(ivan, DebtSide.RECEIVABLE, rub("9000"), title = "Chain", accountId = card, payment = rub("9000"))
        repay(card, rub("10000"), listOf(DebtShare(chain.debtId, rub("10000"))), note = "Overpay")
        assertEquals(-rub("1000").amountMinor, summary(chain.debtId).balanceMinor)
        assertEquals(DebtSide.PAYABLE, summary(chain.debtId).currentSide)
        repay(card, rub("1000"), listOf(DebtShare(chain.debtId, rub("1000"))), note = "Settle")
        assertEquals(0L, summary(chain.debtId).balanceMinor)
        assertEquals(0L, balance(card))
        store.removeDebt(chain.debtId, user, tick())
        assertEquals(0L, balance(card))
        assertTrue(events().isEmpty())
        assertTrue(dao.claimEvents(book, chain.debtId).isEmpty())
        assertEquals(0L, dao.outstanding(book, chain.debtId))
        assertTrue(dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).isEmpty())

        // Второй прогон: переплата выбрана доходом — после отмены остаются поступление и доход.
        val withIncome = newDebt(
            ivan,
            DebtSide.RECEIVABLE,
            rub("9000"),
            title = "Chain income",
            accountId = card,
            payment = rub("9000"),
        )
        val incomeRepayment = repay(
            card,
            rub("10000"),
            listOf(DebtShare(withIncome.debtId, rub("9000"))),
            surplus = AllocationPart(salary, rub("1000")),
            note = "Income",
        )
        assertEquals(0L, summary(withIncome.debtId).balanceMinor)
        assertEquals(rub("1000").amountMinor, balance(card))
        store.removeDebt(withIncome.debtId, user, tick())
        assertEquals(rub("1000").amountMinor, balance(card))
        val keptIncome = requireNotNull(store.read(incomeRepayment))
        assertEquals(incomeRepayment, keptIncome.header.id)
        assertEquals(EventType.INCOME, keptIncome.type)
        assertFalse(keptIncome.header.deleted)
        assertTrue(keptIncome.debtMovements.isEmpty())
        assertEquals(rub("1000").amountMinor, keptIncome.accountMovements.single().amount.amountMinor)
        assertEquals(salary, keptIncome.categoryAllocations.single().categoryId)
        assertEquals(Direction.INCOME, keptIncome.categoryAllocations.single().direction)
        assertEquals(rub("1000").amountMinor, keptIncome.categoryAllocations.single().amount.amountMinor)
        assertTrue(dao.claimEvents(book, withIncome.debtId).isEmpty())
        assertEquals(0L, dao.outstanding(book, withIncome.debtId))
        val remaining = events().single()
        assertEquals(incomeRepayment, remaining.header.id)
        assertEquals(1, dao.observeEvents(book).first().size)
        assertEquals(rub("1000").amountMinor, dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).single().total)

        // Зеркальный расход: получение 9 000, выплата 10 000; после отмены остаётся расход 1 000.
        val mirror = newDebt(
            ivan,
            DebtSide.PAYABLE,
            rub("9000"),
            title = "Chain expense",
            accountId = card,
            payment = rub("9000"),
        )
        val expenseRepayment = repay(
            card,
            rub("10000"),
            listOf(DebtShare(mirror.debtId, rub("9000"))),
            surplus = AllocationPart(transport, rub("1000")),
            note = "Expense",
        )
        assertEquals(0L, summary(mirror.debtId).balanceMinor)
        assertEquals(0L, balance(card))
        store.removeDebt(mirror.debtId, user, tick())
        // На карте остаётся доход 1 000 ₽ от прошлого прогона и расход 1 000 ₽ от этого: итог 0.
        assertEquals(0L, balance(card))
        val keptExpense = requireNotNull(store.read(expenseRepayment))
        assertEquals(expenseRepayment, keptExpense.header.id)
        assertEquals(EventType.EXPENSE, keptExpense.type)
        assertFalse(keptExpense.header.deleted)
        assertTrue(keptExpense.debtMovements.isEmpty())
        assertEquals(-rub("1000").amountMinor, keptExpense.accountMovements.single().amount.amountMinor)
        assertEquals(transport, keptExpense.categoryAllocations.single().categoryId)
        assertEquals(Direction.EXPENSE, keptExpense.categoryAllocations.single().direction)
        assertEquals(rub("1000").amountMinor, keptExpense.categoryAllocations.single().amount.amountMinor)
        assertEquals(
            rub("1000").amountMinor,
            dao.allocations(book, Long.MIN_VALUE, Long.MAX_VALUE).filter { it.direction == Direction.EXPENSE }.sumOf { it.total },
        )
        assertEquals(2, events().size)
    }

    @Test
    fun d14RemoveDebtAfterOffsetKeepsOtherDebtsPayment() = runBlocking {
        val ivan = createParty("Ivan")
        val petr = createParty("Petr")
        val a = newDebt(ivan, DebtSide.RECEIVABLE, rub("5000"), title = "Ivan owes")
        val b = newDebt(petr, DebtSide.PAYABLE, rub("3000"), title = "I owe Petr")
        val offsetId = offset(a.debtId, rub("2000"), b.debtId, rub("2000"), note = "Offset")
        assertEquals(rub("3000").amountMinor, summary(a.debtId).balanceMinor)
        assertEquals(-rub("1000").amountMinor, summary(b.debtId).balanceMinor)
        val paymentId = repay(cash, rub("500"), listOf(DebtShare(b.debtId, rub("500"))), note = "Pay Petr")
        assertEquals(-rub("500").amountMinor, balance(cash))
        assertEquals(-rub("500").amountMinor, summary(b.debtId).balanceMinor)

        store.removeDebt(a.debtId, user, tick())
        // Обе стороны зачёта отменены, платёж Петру остался один раз и не продублирован.
        assertEquals(-rub("500").amountMinor, balance(cash))
        assertTrue(requireNotNull(dao.event(book, offsetId)).revision.deleted)
        assertTrue(requireNotNull(dao.debt(book, a.debtId)).revision.deleted)
        val after = summary(b.debtId)
        assertEquals(-rub("2500").amountMinor, after.balanceMinor)
        assertEquals(DebtSide.PAYABLE, after.currentSide)
        assertTrue(after.partial)
        assertFalse(after.closed)
        val left = requireNotNull(store.read(paymentId))
        assertEquals(EventType.DEBT_REPAYMENT, left.type)
        assertFalse(left.header.deleted)
        assertEquals(listOf(DebtShare(b.debtId, rub("500"))), left.debtMovements.map { DebtShare(it.debtId, it.amount) })
        assertEquals(-rub("500").amountMinor, left.accountMovements.single().amount.amountMinor)
        // У Петра остались только его выдача и платёж; события зачёта больше нет в наблюдении.
        val events = events()
        assertEquals(2, events.size)
        assertEquals(setOf(EventType.DEBT_OPENING, EventType.DEBT_REPAYMENT), events.map { it.type }.toSet())
        assertTrue(events.all { event -> event.debtMovements.all { it.debtId == b.debtId } })
        assertTrue(events.none { it.header.id == offsetId })
        assertEquals(-rub("2500"), state(b.debtId).balance)
    }

    @Test
    fun l09DuplicatePartyNamesArchiveRulesAndClosedHistory() = runBlocking {
        // Два Ивана: одинаковые имена разрешены, id разные; тип и заметка произвольны.
        val first = createParty("Ivan", type = "person", note = "Первый")
        val second = createParty("Ivan", type = "organization", note = "Второй\nс заметкой")
        assertNotEquals(first, second)
        val parties = dao.parties(book)
        assertEquals(setOf(first, second), parties.map { it.id }.toSet())
        assertEquals(2, parties.count { it.name == "Ivan" })
        assertEquals("organization", parties.single { it.id == second }.type)
        assertEquals("Второй\nс заметкой", parties.single { it.id == second }.note)
        assertEquals(2, dao.observeParties(book).first().size)
        // Пустое имя отклоняется; правка активного меняет поля и версию.
        expectFailure { store.createParty(UUID.randomUUID(), "   ", "person", "", user, tick()) }
        val firstRevision = requireNotNull(dao.party(book, first)).revision
        store.updateParty(first, "Ivan Petrov", "person", "edited", user, tick())
        val firstEdited = requireNotNull(dao.party(book, first))
        assertEquals("Ivan Petrov", firstEdited.name)
        assertEquals("edited", firstEdited.note)
        assertTrue(firstEdited.revision.updatedAt > firstRevision.updatedAt)
        assertEquals(firstRevision.createdAt, firstEdited.revision.createdAt)

        // Архив при открытом долге запрещён и не меняет версию.
        val debt = newDebt(second, DebtSide.RECEIVABLE, rub("5000"), title = "Open", dueDate = day)
        val beforeArchive = requireNotNull(dao.party(book, second)).revision
        expectFailure { store.archiveParty(second, user, tick()) }
        assertFalse(requireNotNull(dao.party(book, second)).archived)
        assertEquals(beforeArchive, requireNotNull(dao.party(book, second)).revision)
        assertFalse(summary(debt.debtId).closed)

        // Закрываем долг погашением: архив доступен, история и закрытый долг сохраняются.
        val repaymentId = repay(cash, rub("5000"), listOf(DebtShare(debt.debtId, rub("5000"))), note = "Closed")
        assertTrue(summary(debt.debtId).closed)
        store.archiveParty(second, user, tick())
        assertTrue(requireNotNull(dao.party(book, second)).archived)
        assertTrue(dao.observeParties(book).first().single { it.id == second }.archived)
        assertEquals(1, dao.observeDebts(book).first().size)
        // Архивный не редактируется; удаление с закрытым долгом (историей) запрещено.
        expectFailure { store.updateParty(second, "Changed", "person", "", user, tick()) }
        expectFailure { store.deleteParty(second, user, tick()) }
        assertEquals("Ivan", requireNotNull(dao.party(book, second)).name)
        // История читается: начальное событие и погашение на месте, долг закрыт.
        val history = events().filter { event -> event.debtMovements.any { it.debtId == debt.debtId } }
        assertEquals(setOf(EventType.DEBT_OPENING, EventType.DEBT_REPAYMENT), history.map { it.type }.toSet())
        assertEquals("Closed", requireNotNull(store.read(repaymentId)).header.note)
        assertEquals(0L, summary(debt.debtId).balanceMinor)
        assertTrue(summary(debt.debtId).closed)
        assertEquals(rub("5000").amountMinor, balance(cash))
        // Новый долг архивному контрагенту не создаётся.
        expectFailure { newDebt(second, DebtSide.RECEIVABLE, rub("100"), title = "No") }
        assertEquals(1, dao.debtRows(book).size)

        // Возврат из архива снова разрешает правку и новые операции.
        store.restoreArchivedParty(second, user, tick())
        assertFalse(requireNotNull(dao.party(book, second)).archived)
        store.updateParty(second, "Ivan", "person", "restored", user, tick())
        assertEquals("restored", requireNotNull(dao.party(book, second)).note)

        // Контрагент без долгов архивируется, редактировать архивного нельзя, удаляется.
        store.archiveParty(first, user, tick())
        assertTrue(requireNotNull(dao.party(book, first)).archived)
        expectFailure { store.updateParty(first, "No", "person", "", user, tick()) }
        store.deleteParty(first, user, tick())
        assertTrue(requireNotNull(dao.party(book, first)).revision.deleted)
        assertTrue(dao.parties(book).none { it.id == first })

        // Совсем новый контрагент без истории: создать, переименовать, удалить.
        val unused = createParty("Unused")
        store.updateParty(unused, "Still unused", "person", "note", user, tick())
        store.deleteParty(unused, user, tick())
        assertTrue(requireNotNull(dao.party(book, unused)).revision.deleted)
        assertTrue(dao.parties(book).none { it.id == unused })

        // После полной отмены долга контрагент снова считается свободным от обязательств:
        // мягко удалённые долг и события не блокируют удаление, как у счетов и категорий.
        store.removeDebt(debt.debtId, user, tick())
        assertTrue(dao.debts(book, second).isEmpty())
        assertTrue(dao.observeParties(book).first().any { it.id == second })
        store.deleteParty(second, user, tick())
        assertTrue(requireNotNull(dao.party(book, second)).revision.deleted)
        assertTrue(dao.parties(book).isEmpty())
        // Строки удалённых долга и событий остались для синхронизации.
        assertTrue(requireNotNull(dao.debt(book, debt.debtId)).revision.deleted)
        assertTrue(requireNotNull(dao.event(book, repaymentId)).revision.deleted)
    }

    @Test
    fun updateDebtChangesOnlyHeaderFieldsAndKeepsHistory() = runBlocking {
        val ivan = createParty("Ivan")
        val debt = newDebt(ivan, DebtSide.RECEIVABLE, rub("1000"), title = "Old", dueDate = day, note = "old note")
        repay(cash, rub("400"), listOf(DebtShare(debt.debtId, rub("400"))), note = "history note")
        val eventsBefore = events()
        val debtBefore = requireNotNull(dao.debt(book, debt.debtId))
        store.updateDebt(debt.debtId, "New", day.plusDays(3), "new note", user, tick())
        val edited = requireNotNull(dao.debt(book, debt.debtId))
        assertEquals("New", edited.title)
        assertEquals(day.plusDays(3).toEpochDay(), edited.dueDay)
        assertEquals("new note", edited.note)
        assertEquals(debtBefore.partyId, edited.partyId)
        assertEquals(debtBefore.currency, edited.currency)
        assertEquals(debtBefore.side, edited.side)
        assertTrue(edited.revision.updatedAt > debtBefore.revision.updatedAt)
        assertEquals(debtBefore.revision.createdAt, edited.revision.createdAt)
        // События и остатки не меняются: заметка долга отдельна от заметок событий.
        assertEquals(eventsBefore, events())
        assertEquals(rub("600").amountMinor, summary(debt.debtId).balanceMinor)
        assertTrue(summary(debt.debtId).partial)
        assertEquals("history note", events().single { it.type == EventType.DEBT_REPAYMENT }.header.note)
        // Наблюдение через Flow получает правку заголовка долга.
        val observed = dao.observeDebts(book).first().single { it.id == debt.debtId }
        assertEquals("New", observed.title)
        assertEquals(day.plusDays(3).toEpochDay(), observed.dueDay)
        // Правка несуществующего или удалённого долга отклоняется.
        expectFailure { store.updateDebt(UUID.randomUUID(), "x", null, "", user, tick()) }
        store.removeDebt(debt.debtId, user, tick())
        expectFailure { store.updateDebt(debt.debtId, "x", null, "", user, tick()) }
        Unit
    }

    @Test
    fun newPartyDebtAndOpeningShareOneGroupAndFailureLeavesNothing() = runBlocking {
        val result = newDebt(
            partyId = null,
            side = DebtSide.RECEIVABLE,
            amount = rub("700"),
            title = "Fresh debt",
            note = "note",
            newParty = NewParty("Fresh", "person", "party note"),
        )
        val party = requireNotNull(dao.party(book, result.partyId))
        val debt = requireNotNull(dao.debt(book, result.debtId))
        val event = events().single()
        assertEquals("Fresh", party.name)
        assertEquals("person", party.type)
        assertEquals("party note", party.note)
        assertEquals(EventType.DEBT_OPENING, event.type)
        assertEquals(result.debtId, event.debtMovements.single().debtId)
        val row = requireNotNull(dao.event(book, event.header.id))
        val group = requireNotNull(row.revision.changeGroupId)
        assertEquals(group, party.revision.changeGroupId)
        assertEquals(group, debt.revision.changeGroupId)
        assertTrue(party.revision.pendingSync)
        assertTrue(debt.revision.pendingSync)
        assertTrue(row.revision.pendingSync)
        assertEquals("note", event.header.note)
        assertEquals("note", debt.note)

        // Сбой при создании с несуществующим счётом откатывает и контрагента, и долг, и событие.
        val partiesBefore = dao.parties(book).map { it.id }.toSet()
        val debtsBefore = dao.debtRows(book).map { it.id }.toSet()
        val eventsBefore = snapshot()
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            newDebt(
                partyId = null,
                side = DebtSide.RECEIVABLE,
                amount = rub("100"),
                title = "Ghost",
                accountId = UUID.randomUUID(),
                payment = rub("100"),
                newParty = NewParty("Ghost", "person", ""),
            )
        }
        assertEquals(partiesBefore, dao.parties(book).map { it.id }.toSet())
        assertEquals(debtsBefore, dao.debtRows(book).map { it.id }.toSet())
        assertEquals(eventsBefore, snapshot())
        // Нельзя указать одновременно существующего и нового контрагента, либо не указать ни одного.
        expectFailure {
            store.createDebt(result.partyId, NewParty("Both", "person", ""), "RUB", DebtSide.RECEIVABLE, "", null, "", rub("100"), null, null, day, user, tick())
        }
        expectFailure {
            store.createDebt(null, null, "RUB", DebtSide.RECEIVABLE, "", null, "", rub("100"), null, null, day, user, tick())
        }
        // Имя нового контрагента не пустое; счёт и платёж задаются только вместе.
        expectFailure {
            store.createDebt(null, NewParty("   ", "person", ""), "RUB", DebtSide.RECEIVABLE, "", null, "", rub("100"), null, null, day, user, tick())
        }
        expectFailure { newDebt(result.partyId, DebtSide.RECEIVABLE, rub("100"), accountId = card, payment = null) }
        expectFailure { newDebt(result.partyId, DebtSide.RECEIVABLE, rub("100"), accountId = null, payment = rub("100")) }
        // Сумма выдачи обязана быть положительной и в валюте долга; платёж — в валюте счёта.
        expectError(LedgerError.INVALID_AMOUNT) { newDebt(result.partyId, DebtSide.RECEIVABLE, rub("0")) }
        expectError(LedgerError.CURRENCY_MISMATCH) {
            store.createDebt(result.partyId, null, "RUB", DebtSide.RECEIVABLE, "", null, "", usd("100"), null, null, day, user, tick())
        }
        expectError(LedgerError.CURRENCY_MISMATCH) { newDebt(result.partyId, DebtSide.RECEIVABLE, rub("100"), accountId = usd, payment = rub("100")) }
        expectError(LedgerError.INVALID_AMOUNT) { newDebt(result.partyId, DebtSide.RECEIVABLE, rub("100"), accountId = card, payment = rub("-100")) }
        // Длинная заметка не обрезается: ядро ограничивает её 500 code points.
        expectError(LedgerError.COMMENT_TOO_LONG) {
            newDebt(result.partyId, DebtSide.RECEIVABLE, rub("100"), note = "x".repeat(501))
        }
        val emojiNote = "🍎".repeat(500)
        val longNote = newDebt(result.partyId, DebtSide.RECEIVABLE, rub("100"), note = emojiNote)
        assertTrue(summary(longNote.debtId).note == emojiNote)
        assertEquals(500, summary(longNote.debtId).note.codePointCount(0, summary(longNote.debtId).note.length))
        // Ни одна отклонённая команда не оставила лишних строк.
        assertEquals(partiesBefore, dao.parties(book).map { it.id }.toSet())
        assertEquals(debtsBefore + longNote.debtId, dao.debtRows(book).map { it.id }.toSet())
    }

    @Test
    fun debtCommandsRequireWritableBookAndKnownReferences() = runBlocking {
        val ivan = createParty("Ivan")
        val debt = newDebt(ivan, DebtSide.RECEIVABLE, rub("1000"), title = "Debt")
        val openingId = events().single().header.id
        val initialRevision = requireNotNull(dao.event(book, openingId)).revision

        store.archiveBook(user, tick())
        val before = snapshot()
        expectFailure { store.createParty(UUID.randomUUID(), "New", "person", "", user, tick()) }
        expectFailure { store.updateParty(ivan, "Changed", "person", "", user, tick()) }
        expectFailure { store.archiveParty(ivan, user, tick()) }
        expectFailure { store.deleteParty(ivan, user, tick()) }
        expectFailure { newDebt(ivan, DebtSide.RECEIVABLE, rub("100")) }
        expectFailure { store.updateDebt(debt.debtId, "Changed", null, "", user, tick()) }
        expectFailure { store.editDebtIssue(debt.debtId, openingId, rub("500"), null, null, day, "", user, tick()) }
        expectFailure { repay(card, rub("100"), listOf(DebtShare(debt.debtId, rub("100")))) }
        expectFailure { writeOff(debt.debtId, rub("100")) }
        expectFailure { offset(debt.debtId, rub("100"), debt.debtId, rub("100")) }
        expectFailure { store.deleteDebtEvent(openingId, user, tick()) }
        expectFailure { store.removeDebt(debt.debtId, user, tick()) }
        assertEquals(before, snapshot())
        assertEquals(initialRevision, requireNotNull(dao.event(book, openingId)).revision)
        assertEquals(rub("1000").amountMinor, summary(debt.debtId).balanceMinor)
        assertEquals("Ivan", requireNotNull(dao.party(book, ivan)).name)
        assertFalse(requireNotNull(dao.party(book, ivan)).archived)
        assertFalse(requireNotNull(dao.debt(book, debt.debtId)).revision.deleted)

        // После возврата из архива команды снова доступны.
        store.restoreArchivedBook(user, tick())
        // Неизвестный контрагент, счёт, категория и долг отклоняются.
        expectFailure { newDebt(UUID.randomUUID(), DebtSide.RECEIVABLE, rub("100")) }
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            newDebt(ivan, DebtSide.RECEIVABLE, rub("100"), accountId = UUID.randomUUID(), payment = rub("100"))
        }
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            store.saveWriteOff(null, debt.debtId, rub("100"), UUID.randomUUID(), day, "", user, tick())
        }
        expectError(LedgerError.UNKNOWN_REFERENCE) {
            store.saveRepayment(null, cash, rub("100"), listOf(DebtShare(UUID.randomUUID(), rub("100"))), null, day, "", user, tick())
        }
        expectFailure { store.updateDebt(UUID.randomUUID(), "x", null, "", user, tick()) }
        expectFailure { store.editDebtIssue(debt.debtId, UUID.randomUUID(), rub("500"), null, null, day, "", user, tick()) }
        // Архивный счёт для нового погашения не выбирается.
        val archivedAccount = UUID.randomUUID()
        assertTrue(store.createAccount(archivedAccount, "Old", "RUB", "savings", "green", user, tick()))
        store.archiveAccount(archivedAccount, user, tick())
        expectError(LedgerError.ARCHIVED_REFERENCE) {
            store.saveRepayment(null, archivedAccount, rub("100"), listOf(DebtShare(debt.debtId, rub("100"))), null, day, "", user, tick())
        }
        // Править можно только начальное событие долга; его же нельзя удалить отдельно.
        expectFailure { store.deleteDebtEvent(openingId, user, tick()) }
        assertEquals(initialRevision, requireNotNull(dao.event(book, openingId)).revision)
        // После всех отказов в книге прежнее состояние.
        assertEquals(1, dao.debtRows(book).size)
        assertEquals(1, dao.parties(book).size)
        assertEquals(1, events().size)
        assertEquals(rub("1000").amountMinor, summary(debt.debtId).balanceMinor)

        // Последняя проверка: обычное событие нельзя отменить долговой командой.
        val expenseId = store.saveExpense(null, cash, rub("100"), listOf(AllocationPart(food, rub("100"))), day, "", user, tick())
        expectFailure { store.deleteDebtEvent(expenseId, user, tick()) }
        assertEquals(2, events().size)
    }
}
