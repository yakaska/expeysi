package com.expeysi.app.domain.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class DebtJournalTest {
    private val book = UUID.randomUUID()
    private val party = UUID.randomUUID()
    private val day = LocalDate.of(2026, 12, 22)
    private val card = LedgerAccount(UUID.randomUUID(), book, "RUB")
    private val cash = card.copy(id = UUID.randomUUID())
    private val usd = card.copy(id = UUID.randomUUID(), currencyCode = "USD")
    private val a = Debt(UUID.randomUUID(), book, party, "RUB", DebtSide.RECEIVABLE, dueDate = day)
    private val b = a.copy(id = UUID.randomUUID())
    private val c = a.copy(id = UUID.randomUUID())
    private val loan = a.copy(id = UUID.randomUUID(), originalDirection = DebtSide.PAYABLE)
    private val other = loan.copy(id = UUID.randomUUID(), counterpartyId = UUID.randomUUID(), currencyCode = "USD")
    private val expense = LedgerCategory(UUID.randomUUID(), book, Direction.EXPENSE, CategoryRole.DEBT_WRITE_OFF_EXPENSE)
    private val income = LedgerCategory(UUID.randomUUID(), book, Direction.INCOME, CategoryRole.DEBT_WRITE_OFF_INCOME)
    private val factory = EventFactory(book, listOf(card, cash, usd), listOf(expense, income), debts = listOf(a, b, c, loan, other))
    private val rows = mutableListOf<FinancialEvent>()
    private val journal get() = DebtJournal(factory, rows)

    private fun h(time: Long = 1) = EventHeader(book, Instant.ofEpochSecond(time), Instant.EPOCH, "u")
    private fun r(n: Int) = LedgerMoney(n * 10000L, "RUB")
    private fun dollars(n: Int) = LedgerMoney(n * 10000L, "USD")
    private fun share(d: Debt, n: Int) = DebtShare(d.id, r(n))
    private fun balance(d: Debt) = journal.state(d.id, day).balance
    private fun remove(d: Debt) {
        val change = journal.remove(d.id, h())
        assertEquals(true, change.debt.deleted)
        for (e in change.changes) rows[rows.indexOfFirst { it.header.id == e.header.id }] = e
    }

    @Test
    fun d01OpeningHasNoCashOrIncome() {
        rows += journal.issue(h(), a.id, r(100))
        rows += journal.issue(h(), loan.id, r(30))
        assertEquals(r(100), balance(a))
        assertEquals(r(-30), balance(loan))
        assertEquals(r(0), rows.accountBalance(card))
        assertEquals(true, rows.all { it.categoryAllocations.isEmpty() })
    }

    @Test
    fun d02DifferentAccountsAndFutureRepayment() {
        rows += journal.issue(h(), a.id, r(10000), AccountMovement(card.id, r(-10000)))
        rows += journal.repay(h(100), cash.id, r(6000), listOf(share(a, 6000)))
        assertEquals(r(-10000), rows.accountBalance(card))
        assertEquals(r(6000), rows.accountBalance(cash))
        assertEquals(r(0), rows.accountBalance(cash, Instant.ofEpochSecond(99)))
        assertEquals(r(4000), balance(a))
        assertEquals(true, journal.state(a.id, day).partial)
        rows += journal.issue(h(), loan.id, r(10000), AccountMovement(card.id, r(10000)))
        rows += journal.repay(h(), cash.id, r(6000), listOf(share(loan, 6000)))
        assertEquals(r(-4000), balance(loan))
        assertEquals(r(0), rows.accountBalance(cash))
    }

    @Test
    fun d03OldestFirstThenManualEdit() {
        rows += journal.issue(h(1), a.id, r(10000))
        rows += journal.issue(h(2), b.id, r(2000))
        rows += journal.issue(h(3), c.id, r(15000))
        val shares = journal.oldestFirst(listOf(c.id, b.id, a.id), r(12000))
        assertEquals(listOf(share(a, 10000), share(b, 2000)), shares)
        val payment = h(5)
        rows += journal.repay(payment, card.id, r(12000), shares)
        assertEquals(r(0), balance(a))
        rows[3] = journal.repay(payment, card.id, r(12000), listOf(share(a, 5000), share(c, 7000)))
        assertEquals(listOf(r(5000), r(2000), r(8000)), listOf(a, b, c).map { balance(it) })
        assertEquals(r(12000), rows.accountBalance(card))
    }

    @Test
    fun d04NegotiatedCurrencyAmounts() {
        rows += journal.issue(h(), a.id, r(9000), AccountMovement(usd.id, dollars(-100)))
        rows += journal.repay(h(), usd.id, dollars(100), listOf(share(a, 8000)))
        assertEquals(r(1000), balance(a))
        assertEquals(dollars(0), rows.accountBalance(usd))
        assertEquals(true, rows.all { it.categoryAllocations.isEmpty() })
    }

    @Test
    fun d05OverpaymentInBothDirections() {
        for ((d, category) in listOf(a to income, loan to expense)) {
            rows.clear()
            rows += journal.issue(h(), d.id, r(9000))
            rows += journal.repay(h(), card.id, r(10000), listOf(share(d, 10000)))
            assertEquals(r(-1000 * d.originalDirection.sign), balance(d))
            rows.removeAt(1)
            rows += journal.repay(h(), card.id, r(10000), listOf(share(d, 9000)), AllocationPart(category.id, r(1000)))
            assertEquals(r(0), balance(d))
            assertEquals(category.direction, rows.last().categoryAllocations.single().direction)
            remove(d)
            assertEquals(r(1000 * d.originalDirection.sign), rows.accountBalance(card))
        }
    }

    @Test
    fun d06ConcurrentPaymentsAreOrderIndependent() {
        rows += journal.issue(h(), a.id, r(10000))
        val x = journal.repay(h(), card.id, r(8000), listOf(share(a, 8000)))
        val y = journal.repay(h(), card.id, r(5000), listOf(share(a, 5000)))
        for (payments in listOf(listOf(x, y), listOf(y, x))) {
            val delivered = rows + payments + payments
            assertEquals(r(-3000), DebtJournal(factory, delivered).state(a.id, day).balance)
            assertEquals(r(13000), (rows + payments).accountBalance(card))
        }
    }

    @Test
    fun d07WriteOffAlwaysAffectsReport() {
        for ((d, category) in listOf(a to expense, loan to income)) {
            rows.clear()
            rows += journal.issue(h(), d.id, r(4000))
            for (n in listOf(1000, 3000)) rows += journal.writeOff(h(), share(d, n))
            assertEquals(r(0), balance(d))
            assertEquals(r(4000), rows.categoryTotal(book, category.direction, "RUB", Instant.EPOCH, Instant.MAX))
            assertEquals(r(0), rows.accountBalance(card))
        }
    }

    @Test
    fun d08OffsetAcrossCounterpartiesAndCurrencies() {
        rows += journal.issue(h(), a.id, r(10000))
        rows += journal.issue(h(), other.id, dollars(100))
        rows += journal.offset(h(), share(a, 9000), DebtShare(other.id, dollars(100)))
        assertEquals(r(1000), balance(a))
        assertEquals(dollars(0), balance(other))
        rows.removeAt(2)
        assertEquals(r(10000), balance(a))
        assertEquals(dollars(-100), balance(other))
    }

    @Test
    fun d09CannotRewriteSettledPrincipal() {
        val start = h()
        rows += journal.issue(start, a.id, r(10000))
        rows += journal.repay(h(), card.id, r(6000), listOf(share(a, 6000)))
        for (n in listOf(8000, 6000)) {
            rows[0] = journal.issue(start, a.id, r(n))
            assertEquals(r(n - 6000), balance(a))
        }
        assertThrows(LedgerException::class.java) { journal.issue(start, a.id, r(4000)) }
        assertThrows(LedgerException::class.java) { journal.editDebt(a, a.copy(currencyCode = "USD")) }
        assertThrows(LedgerException::class.java) { journal.editDebt(a, a.copy(originalDirection = DebtSide.PAYABLE)) }
    }

    @Test
    fun d10RemovalAndWriteOffAreDifferent() {
        rows += journal.issue(h(), a.id, r(10000), AccountMovement(card.id, r(-10000)))
        rows += journal.repay(h(), card.id, r(6000), listOf(share(a, 6000)))
        rows += journal.writeOff(h(), share(a, 4000))
        assertEquals(r(-4000), rows.accountBalance(card))
        remove(a)
        assertEquals(r(0), rows.accountBalance(card))
        assertEquals(r(0), rows.categoryTotal(book, Direction.EXPENSE, "RUB", Instant.EPOCH, Instant.MAX))
    }

    @Test
    fun d11RemoveOnlyOneShare() {
        rows += journal.issue(h(), a.id, r(6000))
        rows += journal.issue(h(), b.id, r(3000))
        val split = listOf(share(a, 6000), share(b, 3000))
        assertThrows(LedgerException::class.java) { journal.repay(h(), usd.id, dollars(120), split) }
        rows += journal.repay(h(), card.id, r(9000), split)
        remove(a)
        assertEquals(r(3000), rows.accountBalance(card))
        assertEquals(r(0), balance(b))
    }

    @Test
    fun d12DueDateAndReopening() {
        rows += journal.issue(h(), a.id, r(100))
        assertEquals(false, journal.state(a.id, day).overdue)
        assertEquals(true, journal.state(a.id, day.plusDays(1)).overdue)
        rows += journal.writeOff(h(), share(a, 100))
        assertEquals(true, journal.state(a.id, day).closed)
        rows.removeAt(1)
        assertEquals(true, journal.state(a.id, day.plusDays(1)).overdue)
    }

    @Test
    fun d13RemoveWholeReversedChain() {
        rows += journal.issue(h(), a.id, r(9000), AccountMovement(card.id, r(-9000)))
        rows += journal.repay(h(), card.id, r(10000), listOf(share(a, 10000)))
        rows += journal.repay(h(), card.id, r(1000), listOf(share(a, 1000)))
        remove(a)
        assertEquals(true, rows.all { it.header.deleted })
    }

    @Test
    fun d14CancelOffsetButKeepLaterPayment() {
        rows += journal.issue(h(), a.id, r(5000))
        rows += journal.issue(h(), loan.id, r(3000))
        rows += journal.offset(h(), share(a, 2000), share(loan, 2000))
        rows += journal.repay(h(), cash.id, r(500), listOf(share(loan, 500)))
        remove(a)
        assertEquals(r(-2500), balance(loan))
        assertEquals(r(-500), rows.accountBalance(cash))
    }
}
