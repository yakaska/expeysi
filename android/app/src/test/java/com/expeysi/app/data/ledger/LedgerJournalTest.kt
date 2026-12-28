package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import com.expeysi.app.ui.ledger.SelectedCategoriesScenario
import com.expeysi.app.ui.ledger.selectedCategoriesResult
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerMoney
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
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LedgerJournalTest {
    private lateinit var db: LedgerDatabase
    private val book = UUID.randomUUID()
    private val card = UUID.randomUUID()
    private val usd = UUID.randomUUID()
    private val day = LocalDate.of(2026, 12, 22)
    private val stamp = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val dao get() = db.dao()
    private val store get() = LedgerStore(db, book)
    private val all = JournalFilter(book)
    private lateinit var food: UUID
    private lateinit var other: UUID
    private fun rub(n: Long) = LedgerMoney(n * 10000, "RUB")
    private fun dollars(n: Long) = LedgerMoney(n * 10000, "USD")
    private fun JournalPage.expenses(code: String) = totals.amounts()[Direction.EXPENSE to code]

    @Before fun prepare() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
        store.create("A", "a", stamp, seedTemplates(app))
        store.createAccount(card, "Card", "RUB", "card", "green", "a", stamp, rub(20000).amountMinor)
        store.createAccount(usd, "USD", "USD", "card", "green", "a", stamp)
        val categories = dao.categories(book).filter { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        food = categories[0].id
        other = categories[1].id
    }

    @After fun close() {
        db.close()
    }

    private suspend fun transfer() = store.saveTransfer(null, card, usd, Exchange(rub(9000), dollars(100)), rub(100), dollars(2), day, "", "a", stamp, LocalTime.NOON)
    private suspend fun expense() = store.saveExpense(null, card, rub(1500), listOf(AllocationPart(food, rub(1500))), day, "", "a", stamp, LocalTime.of(11, 40))

    @Test fun j01AndJ04ControlAndCancellation() = runBlocking {
        expense()
        transfer()
        val debt = store.createDebt(null, NewParty("Ivan", "person", ""), "RUB", DebtSide.RECEIVABLE, "", null, "", rub(5000), card, rub(5000), day, "a", stamp).debtId
        store.saveRepayment(null, card, rub(2000), listOf(DebtShare(debt, rub(2000))), null, day, "", "a", stamp)
        val write = store.saveWriteOff(null, debt, rub(3000), null, day, "", "a", stamp)
        val page = db.journal(all)
        assertEquals(6, page.entries.size)
        assertEquals(rub(6400).amountMinor, dao.balance(book, card))
        assertEquals(dollars(98).amountMinor, dao.balance(book, usd))
        assertEquals(0L, dao.outstanding(book, debt))
        assertEquals(rub(4600).amountMinor, page.expenses("RUB"))
        assertEquals(dollars(2).amountMinor, page.expenses("USD"))
        assertEquals(rub(1600).amountMinor, db.journal(all.copy(account = card)).expenses("RUB"))
        assertTrue(page.totals.all { it.direction == Direction.EXPENSE })
        store.deleteDebtEvent(write, "a", stamp + 1)
        assertEquals(rub(3000).amountMinor, dao.outstanding(book, debt))
        assertEquals(rub(6400).amountMinor, dao.balance(book, card))
        assertEquals(rub(1600).amountMinor, db.journal(all).expenses("RUB"))
        val second = UUID.randomUUID()
        val copy = LedgerStore(db, second)
        copy.create("B", "a", stamp, seedTemplates(RuntimeEnvironment.getApplication()))
        copy.createAccount(card, "Other", "RUB", "card", "green", "a", stamp, rub(1).amountMinor)
        assertEquals(1, db.journal(JournalFilter(second)).entries.size)
        assertEquals(5, db.journal(all).entries.size)
        assertEquals(rub(3000).amountMinor, dao.outstanding(book, debt))
    }

    @Test fun j02PeriodsSplitsClockAndPages() = runBlocking {
        val id = expense()
        val split = listOf(AllocationPart(food, rub(1)), AllocationPart(other, rub(2)))
        repeat(3) { store.saveExpense(null, card, rub(3), split, day, "", "a", stamp, LocalTime.of(23, 59)) }
        store.saveExpense(null, card, rub(3), split, day.plusDays(1), "", "a", stamp)
        val range = all.copy(first = day, last = day)
        for (days in listOf(1L, 7L, 30L)) {
            val page = db.journal(range.copy(first = day.minusDays(days - 1)))
            assertEquals(rub(1509).amountMinor, page.expenses("RUB"))
            assertEquals(page.totals, page.daily.getValue(day))
        }
        val detail = db.journal(range.copy(category = other))
        assertEquals(3, detail.entries.size)
        assertTrue(detail.entries.all { it.categoryAllocations.single().amountMinor == 20000L })
        assertTrue(detail.entries.all { it.searchCategoryIds == setOf(food, other) })
        val first = db.journal(range, size = 2)
        val second = db.journal(range, first.next, 2)
        assertEquals(4, (first.entries + second.entries).distinctBy { it.id }.size)
        assertEquals(first.daily, second.daily)
        assertEquals(id, second.entries.last().id)
        val next = db.journal(all.copy(first = day.plusDays(1), last = day.plusDays(1)))
        assertEquals(first.totals, next.previous)
        val comparison = next.comparisonRows(true).single { it.key.categoryId == food }
        assertEquals(10000L, comparison.current)
        assertEquals(15030000L, comparison.previous)
        store.saveExpense(id, card, rub(1500), listOf(AllocationPart(food, rub(1500))), day, "", "a", stamp, LocalTime.of(23, 59, 30))
        assertEquals(id, db.journal(range).entries.first().id)
    }

    @Test fun j03TransferSides() = runBlocking {
        transfer()
        val f = all.copy(transfers = true)
        val page = db.journal(f)
        assertEquals(2, page.entries.single().accountMovements.size)
        assertEquals(2, page.transfers.size)
        for ((account, amount, fee) in listOf(Triple(card, rub(-9100), rub(100)), Triple(usd, dollars(98), dollars(2)))) {
            val side = db.journal(f.copy(account = account))
            assertEquals(amount.amountMinor, side.transfers.single().total)
            assertEquals(amount.amountMinor, side.entries.single().accountMovements.single().amountMinor)
            assertEquals(2, side.entries.single().allAccountMovements.size)
            assertEquals(fee.amountMinor, side.entries.single().categoryAllocations.single().amountMinor)
            assertEquals(setOf(card, usd), side.entries.single().searchAccountIds)
            assertEquals(fee.amountMinor, side.totals.single().total)
        }
    }

    @Test fun j02LocalDayAcrossDst() {
        val date = LocalDate.of(2026, 3, 29)
        val f = JournalFilter(book, date, date, zone = ZoneId.of("Europe/Berlin"))
        assertEquals(23 * 3600000L, f.end - f.start)
    }

    @Test fun j05MultiSelectOrWithinAndAndBetweenWithFilteredCounts() = runBlocking {
        val income = dao.categories(book).first {
            it.direction == Direction.INCOME && it.role == CategoryRole.NONE
        }.id
        val wallet = UUID.randomUUID()
        store.createAccount(wallet, "Wallet", "RUB", "wallet", "orange", "a", stamp)
        expense()
        store.saveExpense(null, card, rub(300), listOf(AllocationPart(other, rub(300))), day, "", "a", stamp, LocalTime.NOON)
        store.saveExpense(null, wallet, rub(400), listOf(AllocationPart(other, rub(400))), day, "", "a", stamp, LocalTime.NOON)
        store.saveIncome(null, card, rub(2500), income, day, "", "a", stamp, LocalTime.of(13, 0))

        val bothCategories = all.copy(categories = setOf(food, other))
        assertEquals(3, db.journal(bothCategories).entries.size)
        val bothAccounts = all.copy(accounts = setOf(card, wallet))
        assertEquals(5, db.journal(bothAccounts).entries.size)

        val combined = all.copy(
            accounts = setOf(card, wallet),
            categories = setOf(food, other),
            currency = "RUB",
        )
        val page = db.journal(combined)
        assertEquals(3, page.entries.size)
        assertEquals(rub(2200).amountMinor, page.expenses("RUB"))
        assertEquals(page.totals, page.daily.getValue(day))

        val counted = db.journal(combined.copy(summaryOnly = true))
        assertEquals(1, counted.counts[CategoryKey(food, Direction.EXPENSE, "RUB")])
        assertEquals(2, counted.counts[CategoryKey(other, Direction.EXPENSE, "RUB")])
        assertTrue(CategoryKey(income, Direction.INCOME, "RUB") !in counted.counts)

        val allDirections = db.journal(all.copy(summaryOnly = true, currency = "RUB"))
        assertEquals(1, allDirections.counts[CategoryKey(income, Direction.INCOME, "RUB")])
        assertEquals(1, allDirections.counts[CategoryKey(food, Direction.EXPENSE, "RUB")])
        assertEquals(2, allDirections.counts[CategoryKey(other, Direction.EXPENSE, "RUB")])

        val noMatch = db.journal(all.copy(accounts = setOf(wallet), categories = setOf(food)))
        assertTrue(noMatch.entries.isEmpty())
        assertTrue(noMatch.totals.isEmpty())
        assertTrue(noMatch.counts.isEmpty())
    }

    @Test fun j06SelectedCategoriesControlExampleCountsAndDistinctEvents() = runBlocking {
        val vndAccount = UUID.randomUUID()
        val usdAccount = UUID.randomUUID()
        store.createAccount(vndAccount, "VND wallet", "VND", "wallet", "green", "a", stamp)
        store.createAccount(usdAccount, "USD wallet", "USD", "wallet", "green", "a", stamp)
        fun vnd(n: Long) = LedgerMoney(n * 10000, "VND")
        fun usd(n: Long) = LedgerMoney(n * 10000, "USD")
        val salary = UUID.randomUUID()
        val rent = UUID.randomUUID()
        val groceries = UUID.randomUUID()
        val entertainment = UUID.randomUUID()
        val created = listOf(
            Triple(salary, "Salary", Direction.INCOME),
            Triple(rent, "Rent", Direction.EXPENSE),
            Triple(groceries, "Groceries", Direction.EXPENSE),
            Triple(entertainment, "Entertainment", Direction.EXPENSE),
        )
        created.forEach { (id, name, direction) ->
            assertTrue(store.createCategory(id, name, direction, "work", "green", "a", stamp))
        }
        store.saveIncome(null, vndAccount, vnd(30_000_000), salary, day, "", "a", stamp)
        store.saveExpense(
            null,
            vndAccount,
            vnd(12_000_000),
            listOf(AllocationPart(rent, vnd(12_000_000))),
            day,
            "",
            "a",
            stamp,
        )
        store.saveExpense(
            null,
            vndAccount,
            vnd(5_500_000),
            listOf(AllocationPart(groceries, vnd(5_500_000))),
            day,
            "",
            "a",
            stamp,
        )
        store.saveExpense(
            null,
            vndAccount,
            vnd(2_000_000),
            listOf(AllocationPart(entertainment, vnd(2_000_000))),
            day,
            "",
            "a",
            stamp,
        )
        store.saveExpense(
            null,
            usdAccount,
            usd(100),
            listOf(AllocationPart(groceries, usd(100))),
            day,
            "",
            "a",
            stamp,
        )

        val selected = setOf(salary, rent, groceries)
        val categorySummaries = created.map { (id, name, direction) ->
            CategorySummary(
                id = id,
                name = name,
                direction = direction,
                role = CategoryRole.NONE,
                iconKey = "work",
                colorKey = "green",
                archived = false,
                used = true,
            )
        }
        val vndFilter = JournalFilter(
            book = book,
            first = day,
            last = day,
            currency = "VND",
            categories = selected,
            countOperations = true,
        )
        val vndPage = db.journal(vndFilter)
        val vndResult = selectedCategoriesResult(vndPage.totals, selected, categorySummaries, "VND")
        assertEquals(vnd(30_000_000).amountMinor, vndResult.incomeMinor)
        assertEquals(vnd(17_500_000).amountMinor, vndResult.expenseMinor)
        assertEquals(vnd(12_500_000).amountMinor, vndResult.netMinor)
        assertEquals(SelectedCategoriesScenario.BOTH, vndResult.scenario)
        assertEquals(3, vndPage.operationCount)
        assertEquals(3, vndPage.entries.size)
        assertTrue(vndPage.totals.none { it.categoryId == entertainment || it.currency == "USD" })

        val usdFilter = vndFilter.copy(currency = "USD")
        val usdPage = db.journal(usdFilter)
        val usdResult = selectedCategoriesResult(usdPage.totals, selected, categorySummaries, "USD")
        assertEquals(0L, usdResult.incomeMinor)
        assertEquals(usd(100).amountMinor, usdResult.expenseMinor)
        assertEquals(-usd(100).amountMinor, usdResult.netMinor)
        assertEquals(1, usdPage.operationCount)
        assertEquals(1, usdPage.entries.size)
        assertEquals(selected, usdFilter.categories)
        assertTrue(usdPage.entries.single().categoryAllocations.all { it.currency == "USD" })

        val splitId = store.saveExpense(
            null,
            vndAccount,
            vnd(300),
            listOf(AllocationPart(rent, vnd(200)), AllocationPart(groceries, vnd(100))),
            day,
            "",
            "a",
            stamp + 1,
        )
        val withSplit = db.journal(vndFilter)
        assertEquals(4, withSplit.operationCount)
        assertEquals(4, withSplit.entries.size)
        assertEquals(1, withSplit.entries.count { it.id == splitId })
        assertEquals(2, withSplit.entries.first { it.id == splitId }.categoryAllocations.size)
        assertEquals(
            vnd(17_500_300).amountMinor,
            withSplit.totals.filter { it.direction == Direction.EXPENSE }.sumOf { it.total },
        )

        val summary = db.journal(vndFilter.copy(summaryOnly = true))
        assertEquals(
            vnd(17_500_300).amountMinor,
            summary.totals.filter { it.direction == Direction.EXPENSE }.sumOf { it.total },
        )
        assertEquals(4, summary.operationCount)
    }
}
