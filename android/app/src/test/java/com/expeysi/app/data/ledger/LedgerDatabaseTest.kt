package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.expeysi.app.data.db.AppDatabase
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Debt
import com.expeysi.core.ledger.DebtJournal
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventFactory
import com.expeysi.core.ledger.EventHeader
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerAccount
import com.expeysi.core.ledger.LedgerCategory
import com.expeysi.core.ledger.LedgerMoney
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LedgerDatabaseTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: LedgerDatabase
    private lateinit var store: LedgerStore
    private val dao get() = db.dao()
    private val book = UUID.randomUUID()
    private val card = LedgerAccount(UUID.randomUUID(), book, "RUB")
    private val usd = LedgerAccount(UUID.randomUUID(), book, "USD")
    private val food = LedgerCategory(UUID.randomUUID(), book, Direction.EXPENSE)
    private val fee = LedgerCategory(UUID.randomUUID(), book, Direction.EXPENSE, CategoryRole.TRANSFER_FEE)
    private val factory = EventFactory(book, listOf(card, usd), listOf(food, fee))
    private val revision = Revision(1, "test")
    private val header = EventHeader(book, Instant.EPOCH, Instant.EPOCH, "test")

    private fun rub(amount: Long) = LedgerMoney(amount, "RUB")
    private fun dollars(amount: Long) = LedgerMoney(amount, "USD")

    private inline fun <T : RoomDatabase> T.withDatabase(block: (T) -> Unit) {
        try {
            block(this)
        } finally {
            close()
        }
    }

    @Before
    fun prepare() {
        db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).allowMainThreadQueries().build()
        store = LedgerStore(db, book)
        dao.create(BookRow(book, revision, "A"))
        for (a in listOf(card, usd)) dao.put(AccountRow(book, a.id, revision, "Card", a.currencyCode))
        for (c in listOf(food, fee)) dao.put(CategoryRow(book, c.id, revision, "Category", c.direction, c.role))
    }

    @After
    fun close() = db.close()

    @Test
    fun r01IsolationAndExplicitSeed() = runBlocking {
        val second = UUID.randomUUID()
        val other = LedgerStore(db, second)
        val templates = CategoryRole.entries.filterNot { it == CategoryRole.NONE }.map {
            val direction = if (it == CategoryRole.DEBT_WRITE_OFF_INCOME) Direction.INCOME else Direction.EXPENSE
            Template(it.name, it.name, "", "", direction, it)
        }
        assertTrue(other.create("A", "test", 1, templates, "RUB", listOf("Card", "Cash")))
        assertFalse(other.create("A", "test", 2, templates))
        assertEquals(2, dao.accounts(second).size)
        assertEquals(3, dao.categories(second).size)
        val event = factory.expense(header, card.id, rub(500), food.id)
        store.save(event)
        assertTrue(runCatching { other.save(event) }.isFailure)
        assertTrue(runCatching { dao.insertCash(listOf(CashRow(second, UUID.randomUUID(), header.id, card.id, 1, "RUB"))) }.isFailure)
        assertEquals(0L, dao.balance(second, card.id))
        assertEquals(-500L, dao.balance(book, card.id))
        assertTrue(dao.firstPage(second, 1).isEmpty())
    }

    @Test
    fun r02RollbackAfterHeaderReplacement() = runBlocking {
        val old = factory.expense(header, card.id, rub(42), food.id)
        store.save(old)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_parts BEFORE INSERT ON AllocationRow BEGIN SELECT RAISE(ABORT, 'fail_parts'); END",
        )
        val changed = factory.expense(header.copy(note = "edit"), card.id, rub(75), food.id)
        assertTrue(runCatching { store.save(changed) }.isFailure)
        assertEquals(old, store.read(header.id))
        assertEquals(-42L, dao.balance(book, card.id))
    }

    @Test
    fun r03ReplaceDeleteAndVersionedAcknowledgement() = runBlocking {
        val parts = listOf(AllocationPart(food.id, rub(20)), AllocationPart(fee.id, rub(30)))
        store.save(factory.expense(header, card.id, rub(50), parts))
        val previous = dao.pendingEvent(book, 1).single().revision
        val changed = factory.expense(header, card.id, rub(70), food.id)
        store.save(changed)
        assertEquals(0, dao.acknowledgeEvent(book, header.id, previous.mutationId, 1, 0))
        assertEquals(1, dao.allocation(book, header.id).size)
        assertFalse(dao.usesCategory(book, fee.id))
        assertTrue(dao.usesAccount(book, card.id))
        store.save(factory.expense(header.copy(deleted = true), card.id, rub(70), food.id))
        assertEquals(0L, dao.balance(book, card.id))
        assertTrue(dao.allocations(book, 0, 1).isEmpty())
        assertFalse(dao.usesAccount(book, card.id))
        val pending = dao.pendingEvent(book, 1).single()
        assertTrue(pending.revision.deleted)
        assertEquals(1, dao.acknowledgeEvent(book, header.id, pending.revision.mutationId, 5, 12))
        assertTrue(dao.pendingEvent(book, 1).isEmpty())
    }

    @Test
    fun r04SeparateAggregatesAndCurrencies() = runBlocking {
        val event = factory.transfer(header, card.id, usd.id, Exchange(rub(90000000), dollars(1000000)), rub(1000000), dollars(20000))
        store.save(event)
        assertEquals(event.exchange(), store.read(header.id)!!.exchange())
        assertEquals(mapOf("RUB" to -91000000L, "USD" to 980000L), dao.totals(book).associate { it.currency to it.total })
        assertEquals(mapOf("RUB" to 1000000L, "USD" to 20000L), dao.allocations(book, 0, 1).associate { it.currency to it.total })
        assertTrue(dao.allocations(book, -1, 0).isEmpty())
    }

    @Test
    fun r05IndexedPendingAndStableKeyset() = runBlocking {
        db.withTransaction {
            repeat(10000) { n ->
                val v = revision.copy(pendingSync = n < 5)
                dao.put(EventRow(book, UUID.randomUUID(), v, EventType.EXPENSE, (n % 3).toLong(), ""))
            }
        }
        val ids = mutableSetOf<UUID>()
        var page = dao.firstPage(book, 137)
        while (page.isNotEmpty()) {
            page.forEach { assertTrue(ids.add(it.id)) }
            val tail = page.last()
            page = dao.nextPage(book, tail.date, tail.id, 137)
        }
        assertEquals(10000, ids.size)
        assertEquals(5, dao.pendingEvent(book, 10).size)
        db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN SELECT * FROM EventRow WHERE pendingSync=1 AND book=? LIMIT 10", arrayOf<Any>(ByteArray(16))).use {
            assertTrue(it.moveToFirst())
            assertTrue(it.getString(3).contains("index_EventRow_pendingSync_book"))
        }
        val cursor = CursorRow(book.toString(), "events", 100, 123456789, "tail", true)
        dao.put(cursor)
        assertEquals(cursor, dao.cursor(cursor.scope, cursor.collection))
    }

    @Test
    fun r06FamilyAndUserFilesAreIndependent() = runBlocking {
        LedgerDatabase.open(context, "u", "a").withDatabase { first ->
            first.withTransaction { first.dao().create(BookRow(book, revision, "A")) }
        }
        for ((user, family) in listOf("u" to "b", "v" to "a")) {
            LedgerDatabase.open(context, user, family).withDatabase { other ->
                other.withTransaction { assertTrue(other.dao().pendingBook(1).isEmpty()) }
            }
        }
        LedgerDatabase.open(context, "u", "a").withDatabase { first ->
            first.withTransaction { assertEquals(book, first.dao().pendingBook(1).single().id) }
        }
    }

    @Test
    fun r07LegacyDatabaseSurvives() = runBlocking {
        val old = BalanceEntity("old", "Old", "RUB", updatedAt = 1)
        fun legacy() = Room.databaseBuilder(context, AppDatabase::class.java, "expeysi.db").build()
        legacy().withDatabase { it.balanceDao().upsert(old) }
        assertTrue(LedgerDatabase.hasLegacyData(context))
        LedgerDatabase.open(context, "u", "new").withDatabase { new ->
            new.withTransaction { assertTrue(new.dao().books().isEmpty()) }
        }
        legacy().withDatabase { assertEquals(old, it.balanceDao().byId("old")) }
    }

    @Test
    fun archivedReferencesCanOnlyBeRetained() = runBlocking {
        store.save(factory.expense(header, card.id, rub(70), food.id))
        dao.put(requireNotNull(dao.account(book, card.id)).copy(archived = true))
        dao.put(requireNotNull(dao.category(book, food.id)).copy(archived = true))
        val edit = factory.expense(header.copy(note = "edit", updatedAt = Instant.ofEpochMilli(1)), card.id, rub(70), food.id)
        store.save(edit)
        assertEquals(edit, store.read(header.id))
        val newEntry = factory.expense(header.copy(id = UUID.randomUUID()), card.id, rub(10), food.id)
        assertTrue(runCatching { store.save(newEntry) }.isFailure)
        assertEquals(-70L, dao.balance(book, card.id))
    }

    @Test
    fun debtCancellationUsesOnePendingGroup() = runBlocking {
        val party = UUID.randomUUID()
        val debt = Debt(UUID.randomUUID(), book, party, "RUB", DebtSide.RECEIVABLE)
        val person = PartyRow(book, party, revision, "Ivan", "person")
        val obligation = DebtRow(book, debt.id, revision, party, "RUB", debt.originalDirection, "", null, "")
        val events = EventFactory(book, listOf(card), emptyList(), debts = listOf(debt))
        val opening = DebtJournal(events, emptyList()).issue(header, debt.id, rub(9000))
        val pay = DebtJournal(events, listOf(opening)).repay(header.copy(id = UUID.randomUUID()), card.id, rub(4000), listOf(DebtShare(debt.id, rub(4000))))
        store.createDebt(obligation, opening, person)
        val creation = requireNotNull(dao.event(book, header.id)!!.revision.changeGroupId)
        assertEquals(creation, dao.party(book, party)!!.revision.changeGroupId)
        assertEquals(creation, dao.debt(book, debt.id)!!.revision.changeGroupId)
        store.save(pay)
        assertEquals(5000L, dao.outstanding(book, debt.id))
        assertEquals(pay, store.read(pay.header.id))
        val removal = DebtJournal(events, listOf(opening, pay)).remove(debt.id, header)
        store.removeDebt(removal, 2, "test")
        assertEquals(0L, dao.outstanding(book, debt.id))
        assertEquals(0L, dao.balance(book, card.id))
        val group = requireNotNull(dao.debt(book, debt.id)!!.revision.changeGroupId)
        assertTrue(dao.pendingEvent(book, 5).all { it.revision.changeGroupId == group })
    }
}
