package com.expeysi.app.domain.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.util.Locale
import java.util.UUID

class LedgerStageOneTest {
    private val book = UUID.randomUUID()
    private val card = LedgerAccount(UUID.randomUUID(), book, "RUB")
    private val cash = LedgerAccount(UUID.randomUUID(), book, "RUB")
    private val usd = LedgerAccount(UUID.randomUUID(), book, "USD")
    private val food = LedgerCategory(UUID.randomUUID(), book, Direction.EXPENSE)
    private val pay = LedgerCategory(UUID.randomUUID(), book, Direction.INCOME)
    private val fee = LedgerCategory(UUID.randomUUID(), book, Direction.EXPENSE, CategoryRole.TRANSFER_FEE)
    private val accounts = listOf(card, cash, usd)
    private val categories = listOf(food, pay, fee)
    private val factory = EventFactory(book, accounts, categories)
    private val today = Instant.parse("2026-12-22T00:00:00Z")
    private val future = Instant.parse("2026-12-25T00:00:00Z")

    private fun header(date: Instant = today) = EventHeader(book, date, today, "user")

    private fun rub(value: String) = LedgerMoney.parse(value, "RUB")

    private fun dollars(value: String) = LedgerMoney.parse(value, "USD")

    private fun fails(reason: LedgerError, action: () -> Unit) {
        assertEquals(reason, assertThrows(LedgerException::class.java) { action() }.error)
    }

    @Test
    fun f01ExactInputAndExplicitLegacyConversion() {
        assertEquals(1L, rub("0,0001").amountMinor)
        assertEquals(105000L, rub("10,50").amountMinor)
        assertEquals(901234L, rub("90.12340").amountMinor)
        assertEquals(rub("-10.50"), LedgerMoney.fromLegacyHundredths(-1050, "RUB"))
        assertEquals(rub("0"), rub("-0,0"))
        fails(LedgerError.EXCESS_PRECISION) { rub("0.00001") }
        fails(LedgerError.INVALID_NUMBER) { rub("1e5") }
        fails(LedgerError.INVALID_NUMBER) { rub("1,2.3") }
        fails(LedgerError.INVALID_CURRENCY) { LedgerMoney.parse("1", "???") }
    }

    @Test
    fun f02NegativeOpeningIsNotExpense() {
        val initial = factory.opening(header(), card.id, rub("-30000"))
        val journal = listOf(
            initial,
            factory.expense(header(), card.id, rub("500"), food.id),
            factory.income(header(), card.id, rub("250"), pay.id),
        )
        assertEquals(rub("-30250"), journal.accountBalance(card))
        assertEquals(rub("500"), journal.categoryTotal(book, Direction.EXPENSE, "RUB", today, future))
        assertEquals(rub("250"), journal.categoryTotal(book, Direction.INCOME, "RUB", today, future))
        val edit = EventFactory(book, accounts, categories, mapOf(card.id to initial.header.id))
        edit.opening(initial.header, card.id, rub("1"))
        fails(LedgerError.DUPLICATE_OPENING) { edit.opening(header(), card.id, rub("1")) }
    }

    @Test
    fun f03SplitMustMatchTheOneDebit() {
        val parts = listOf(food, fee, food.copy(id = UUID.randomUUID()))
        val events = EventFactory(book, accounts, parts)
        val split = parts.zip(listOf("2000", "1000", "500")) { category, amount ->
            AllocationPart(category.id, rub(amount))
        }
        val event = events.expense(header(), card.id, rub("3500"), split)
        assertEquals(rub("-3500"), event.accountMovements.single().amount)
        assertEquals(3, event.categoryAllocations.size)
        fails(LedgerError.ALLOCATION_MISMATCH) {
            events.expense(header(), card.id, rub("3500"), split.dropLast(1) + split.last().copy(amount = rub("499")))
        }
        fails(LedgerError.INVALID_CATEGORY) { factory.income(header(), card.id, rub("1"), food.id) }
    }

    @Test
    fun f04TransferWithAndWithoutCommission() {
        val amounts = Exchange(rub("10000"), rub("10000"))
        val first = factory.transfer(header(), card.id, cash.id, amounts)
        assertEquals(0, first.categoryAllocations.size)
        val changed = factory.transfer(first.header, card.id, cash.id, amounts, rub("100"))
        assertEquals(first.header.id, changed.header.id)
        assertEquals(rub("-10100"), listOf(changed).accountBalance(card))
        assertEquals(rub("10000"), listOf(changed).accountBalance(cash))
        assertEquals(rub("100"), changed.categoryAllocations.single().amount)
        assertEquals(amounts, changed.exchange())
    }

    @Test
    fun f05BothCommissionSidesAreIndependent() {
        val amounts = Exchange(rub("9000"), dollars("100"))
        val result = factory.transfer(header(), card.id, usd.id, amounts, rub("100"), dollars("2"))
        val journal = listOf(result)
        assertEquals(rub("-9100"), journal.accountBalance(card))
        assertEquals(dollars("98"), journal.accountBalance(usd))
        assertEquals(rub("100"), journal.categoryTotal(book, Direction.EXPENSE, "RUB", today, future))
        assertEquals(dollars("2"), journal.categoryTotal(book, Direction.EXPENSE, "USD", today, future))
        assertEquals(0, result.exchange().rate(Quote.SOURCE_PER_TARGET).compareTo(BigDecimal("90")))
        val edited = factory.transfer(result.header, card.id, usd.id, result.exchange(), targetFee = dollars("2"))
        assertEquals(AllocationRole.TARGET_FEE, edited.categoryAllocations.single().role)
        assertEquals(rub("-9000"), listOf(edited).accountBalance(card))
        assertEquals(amounts, edited.exchange())
    }

    @Test
    fun f06InversionAndEditingEitherSidePreservePrecision() {
        val amounts = Exchange(rub("1000"), dollars("11"))
        val event = factory.transfer(header(), card.id, usd.id, amounts)
        val direct = event.exchange().rate(Quote.SOURCE_PER_TARGET)
        assertEquals(0, event.exchange().rate(Quote.TARGET_PER_SOURCE).compareTo(BigDecimal("0.011")))
        assertEquals(direct, event.exchange().rate(Quote.SOURCE_PER_TARGET))
        assertEquals(amounts, factory.transfer(event.header, card.id, usd.id, event.exchange()).exchange())
        for ((side, rate) in listOf(Quote.SOURCE_PER_TARGET to "2", Quote.TARGET_PER_SOURCE to "0,5")) {
            val expected = Exchange(rub("200"), dollars("100"))
            assertEquals(expected, Exchange.fromSource(rub("200"), "USD", rate, side))
            assertEquals(expected, Exchange.fromTarget("RUB", dollars("100"), rate, side))
        }
    }

    @Test
    fun f07InvalidReferencesAndRatesFailBeforeSaving() {
        val amounts = Exchange(rub("100"), dollars("1"))
        fails(LedgerError.SAME_ACCOUNT) {
            factory.transfer(header(), card.id, card.id, Exchange(rub("1"), rub("1")))
        }
        fails(LedgerError.WRONG_LEDGER) { EventFactory(book, listOf(card.copy(ledgerId = UUID.randomUUID())), categories) }
        fails(LedgerError.WRONG_LEDGER) { factory.opening(header().copy(ledgerId = UUID.randomUUID()), card.id, rub("1")) }
        fails(LedgerError.INVALID_RATE) { Exchange.fromSource(rub("1"), "USD", "0", Quote.SOURCE_PER_TARGET) }
        fails(LedgerError.EXCESS_PRECISION) { Exchange.fromSource(rub("1"), "USD", "1.000000001", Quote.SOURCE_PER_TARGET) }
        fails(LedgerError.INVALID_AMOUNT) { Exchange.fromSource(rub("0.0001"), "USD", "3", Quote.SOURCE_PER_TARGET) }
        fails(LedgerError.INVALID_RATE) { Exchange(rub("1"), rub("2")) }
        fails(LedgerError.INVALID_FEE) { factory.transfer(header(), card.id, usd.id, amounts, targetFee = dollars("1")) }
        fails(LedgerError.CURRENCY_MISMATCH) { factory.transfer(header(), card.id, cash.id, amounts) }
    }

    @Test
    fun f07OverflowAndWideIntermediateTotals() {
        val max = LedgerMoney(Long.MAX_VALUE, "RUB")
        fails(LedgerError.OVERFLOW) { factory.transfer(header(), card.id, usd.id, Exchange(max, dollars("1")), rub("1")) }
        fails(LedgerError.OVERFLOW) { -LedgerMoney(Long.MIN_VALUE, "RUB") }
        fails(LedgerError.OVERFLOW) { LedgerMoney.fromLegacyHundredths(Long.MAX_VALUE, "RUB") }
        fails(LedgerError.OVERFLOW) { LedgerMoney.sum("RUB", sequenceOf(max, max)) }
        val min = LedgerMoney(Long.MIN_VALUE, "RUB")
        assertEquals(min, LedgerMoney.sum("RUB", sequenceOf(min)))
        fails(LedgerError.OVERFLOW) { LedgerMoney.sum("RUB", sequenceOf(min, rub("-0.0001"))) }
        assertEquals(max, LedgerMoney.sum("RUB", sequenceOf(max, max, -max)))
    }

    @Test
    fun f08FutureDateOnlyLimitsExplicitPeriods() {
        val income = factory.income(header(future), card.id, rub("100000"), pay.id)
        val journal = listOf(factory.opening(header(), card.id, rub("15000")), income)
        assertEquals(rub("115000"), journal.accountBalance(card))
        assertEquals(rub("15000"), journal.accountBalance(card, before = future))
        assertEquals(rub("0"), journal.categoryTotal(book, Direction.INCOME, "RUB", today, future))
        assertEquals(rub("100000"), journal.categoryTotal(book, Direction.INCOME, "RUB", future, future.plusSeconds(86400)))
        val transfer = factory.transfer(header(future), card.id, cash.id, Exchange(rub("10"), rub("10")))
        assertEquals(rub("114990"), (journal + transfer).accountBalance(card))
        assertEquals(rub("10"), (journal + transfer).accountBalance(cash))
        assertEquals(rub("0"), listOf(income.copy(header = income.header.copy(deleted = true))).accountBalance(card))
    }

    @Test
    fun f09BankersRoundingForExchangeAndDisplay() {
        val side = Quote.TARGET_PER_SOURCE
        assertEquals(dollars("1.2344"), Exchange.fromSource(rub("1"), "USD", "1.23445", side).target)
        assertEquals(dollars("1.2346"), Exchange.fromSource(rub("1"), "USD", "1.23455", side).target)
        assertEquals("1,22", LedgerMoney.parse("1.225", "EUR").format(Locale.FRANCE))
        assertEquals("-1.24", LedgerMoney.parse("-1.235", "EUR").format(Locale.US))
        assertEquals("1.2250", LedgerMoney.parse("1.225", "EUR").format(Locale.US, conversion = true))
        assertEquals("2", LedgerMoney.parse("2.5", "JPY").format(Locale.US))
        assertEquals("1.232", LedgerMoney.parse("1.2315", "KWD").format(Locale.US))
        assertEquals("0.01", (dollars("0.005") + dollars("0.005")).format(Locale.US))
    }

    @Test
    fun f10CommentLimitDoesNotLimitNumberOfParts() {
        val many = List(51) { food.copy(id = UUID.randomUUID()) }
        val events = EventFactory(book, accounts, many)
        val partList = many.map { AllocationPart(it.id, rub("1")) }
        val valid = header().copy(note = "🍎".repeat(500))
        assertEquals(51, events.expense(valid, card.id, rub("51"), partList).categoryAllocations.size)
        fails(LedgerError.COMMENT_TOO_LONG) { events.expense(valid.copy(note = valid.note + "!"), card.id, rub("51"), partList) }
    }

    @Test
    fun importedEventsMustPassTheSameChecks() {
        val valid = factory.expense(header(), card.id, rub("1"), food.id)
        val part = valid.categoryAllocations.single()
        fails(LedgerError.DUPLICATE_ID) { factory.validate(valid.copy(categoryAllocations = listOf(part, part))) }
        fails(LedgerError.INVALID_SHAPE) {
            factory.validate(valid.copy(debtMovements = listOf(DebtMovement(UUID.randomUUID(), rub("1")))))
        }
        val archived = EventFactory(book, listOf(card.copy(archived = true)), categories)
        fails(LedgerError.ARCHIVED_REFERENCE) { archived.validate(valid) }
        assertEquals(valid, archived.validate(valid, historical = true))
        fails(LedgerError.UNKNOWN_REFERENCE) { factory.opening(header(), UUID.randomUUID(), rub("1")) }
    }
}
