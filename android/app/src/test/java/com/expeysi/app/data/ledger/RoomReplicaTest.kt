package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Debt
import com.expeysi.core.ledger.DebtJournal
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventFactory
import com.expeysi.core.ledger.EventHeader
import com.expeysi.core.ledger.LedgerAccount
import com.expeysi.core.ledger.LedgerCategory
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.Position
import com.expeysi.sync.Stamp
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
class RoomReplicaTest {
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

    private val replica get() = RoomReplica(db, "test")

    @Before fun prepare() {
        db = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).allowMainThreadQueries().build()
        store = LedgerStore(db, book)
        dao.create(BookRow(book, revision.copy(pendingSync = false), "A"))
        dao.put(AccountRow(book, card.id, revision.copy(pendingSync = false), "Card", "RUB"))
        dao.put(CategoryRow(book, food.id, revision.copy(pendingSync = false), "Food", Direction.EXPENSE))
    }

    @After fun close() {
        db.close()
    }

    @Test fun s03s08AckAndRollback() = runBlocking {
        store.save(factory.expense(header, card.id, rub(42), food.id))
        val v1 = replica.pending()
        store.save(factory.expense(header, card.id, rub(50), food.id))
        replica.confirm(v1)
        val v2 = replica.pending().single()
        assertTrue(v2.compare(v1.single()) > 0)
        val position = mapOf(v2.stream to Position(Stamp(10, 42), v2.id.toString()))
        val target = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).allowMainThreadQueries().build()
        try {
            val second = RoomReplica(target, "b")
            assertTrue(runCatching { second.apply(listOf(v2), position) }.isFailure)
            assertEquals(null, second.boundary(v2.stream))
            assertEquals(null, target.dao().event(book, header.id))
            second.apply(listOf(v2, dao.account(book, card.id)!!.wire(), dao.category(book, food.id)!!.wire(), dao.book(book)!!.wire()), position)
            assertEquals(Stamp(10, 42), second.boundary(v2.stream))
            assertEquals(-50L, target.dao().balance(book, card.id))
            assertTrue(second.pending().isEmpty())
        } finally {
            target.close()
        }
    }

    @Test fun s12ArchivedReferencesAndTrash() = runBlocking {
        store.save(factory.expense(header, card.id, rub(42), food.id))
        val deleted = Revision(10, "b", deleted = true)
        val rows = listOf(dao.account(book, card.id)!!.copy(revision = deleted).wire(), dao.category(book, food.id)!!.copy(revision = deleted).wire())
        repeat(2) { replica.apply(rows, emptyMap()) }
        assertTrue(dao.account(book, card.id)!!.archived)
        assertTrue(dao.category(book, food.id)!!.archived)
        assertEquals(2, replica.pending().size)
        replica.apply(listOf(dao.book(book)!!.copy(revision = deleted).wire()), emptyMap())
        assertTrue(replica.pending().isEmpty())
        assertTrue(dao.event(book, header.id)!!.revision.pendingSync)
    }

    @Test fun s13PaymentBeforeDelete() = runBlocking { concurrent(true) }

    @Test fun s13PaymentAfterDelete() = runBlocking { concurrent(false) }

    private suspend fun concurrent(paymentFirst: Boolean) {
        val party = UUID.randomUUID()
        val debt = Debt(UUID.randomUUID(), book, party, "RUB", DebtSide.RECEIVABLE)
        val events = EventFactory(book, listOf(card), emptyList(), debts = listOf(debt))
        val opening = DebtJournal(events, emptyList()).issue(header, debt.id, rub(5000))
        val pay = DebtJournal(events, listOf(opening)).repay(header.copy(id = UUID.randomUUID()), card.id, rub(2000), listOf(DebtShare(debt.id, rub(2000))))
        store.createDebt(DebtRow(book, debt.id, revision, party, "RUB", debt.originalDirection, "", null, ""), opening, PartyRow(book, party, revision, "Ivan", "person"))
        val creation = replica.pending()
        assertEquals(3, creation.size)
        replica.confirm(creation)
        val target = Room.inMemoryDatabaseBuilder(context, LedgerDatabase::class.java).allowMainThreadQueries().build()
        try {
            val other = RoomReplica(target, "b")
            other.apply(creation + listOf(dao.book(book)!!.wire(), dao.account(book, card.id)!!.wire()), emptyMap())
            val storeB = LedgerStore(target, book)
            storeB.save(pay)
            val payment = other.pending()
            store.removeDebt(DebtJournal(events, listOf(opening)).remove(debt.id, header.copy(updatedAt = Instant.ofEpochMilli(4))), 4, "test")
            val cancellation = replica.pending()
            assertEquals(2, cancellation.size)
            val phone = if (paymentFirst) other else replica
            val data = if (paymentFirst) target.dao() else dao
            if (!paymentFirst) {
                phone.apply(creation, emptyMap())
                assertEquals(0L, data.outstanding(book, debt.id))
            }
            repeat(2) { phone.apply(if (paymentFirst)cancellation else payment, emptyMap()) }
            assertEquals(3000L, data.outstanding(book, debt.id))
            assertFalse(data.debt(book, debt.id)!!.revision.deleted)
            assertEquals(2, data.claimEvents(book, debt.id).size)
        } finally {
            target.close()
        }
    }

    @Test
    fun s12PartyStatusDependsOnOpenDebt() = runBlocking {
        for (amount in listOf(0L, 3000L)) {
            val party = UUID.randomUUID()
            val debt = Debt(UUID.randomUUID(), book, party, "RUB", DebtSide.RECEIVABLE)
            val events = EventFactory(book, listOf(card), emptyList(), debts = listOf(debt))
            val opening = DebtJournal(events, emptyList()).issue(header.copy(id = UUID.randomUUID()), debt.id, rub(3000))
            val person = PartyRow(book, party, revision, "Ivan", "person")
            store.createDebt(DebtRow(book, debt.id, revision, party, "RUB", debt.originalDirection, "", null, ""), opening, person)
            if (amount == 0L) {
                val payment = DebtJournal(events, listOf(opening)).repay(header.copy(id = UUID.randomUUID()), card.id, rub(3000), listOf(DebtShare(debt.id, rub(3000))))
                store.save(payment)
            }
            replica.apply(listOf(person.copy(revision = Revision(10, "b", deleted = true)).wire()), emptyMap())
            val restored = requireNotNull(dao.party(book, party))
            assertFalse(restored.revision.deleted)
            assertEquals(amount == 0L, restored.archived)
        }
    }
}
