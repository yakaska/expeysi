package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventFactory
import com.expeysi.core.ledger.EventHeader
import com.expeysi.core.ledger.LedgerAccount
import com.expeysi.core.ledger.LedgerCategory
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.LedgerSync
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class LedgerBookSyncTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var first: LedgerDatabase
    private lateinit var second: LedgerDatabase
    private val cloud = MemoryCloud()
    private val userA = "a"
    private val userB = "b"

    @Before
    fun prepare() {
        first = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
        second = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun close() {
        first.close()
        second.close()
    }

    private fun expense(db: LedgerDatabase, book: UUID, user: String, amount: Long): com.expeysi.core.ledger.FinancialEvent {
        val account = db.dao().accounts(book).first { it.currency == "RUB" }
        val category = db.dao().categories(book).first { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        val factory = EventFactory(
            book,
            listOf(LedgerAccount(account.id, book, account.currency)),
            listOf(LedgerCategory(category.id, book, category.direction, category.role)),
        )
        return factory.expense(
            EventHeader(book, Instant.ofEpochMilli(10), Instant.ofEpochMilli(10), user),
            account.id,
            LedgerMoney(amount, account.currency),
            category.id,
        )
    }

    /** Синхронные метки доставки локальны и не входят в бизнес-версию строки. */
    private fun Revision.withoutSyncStamp() = copy(syncedSeconds = null, syncedNanos = null)

    private fun EventRow.withoutSyncStamp() = copy(revision = revision.withoutSyncStamp())

    @Test
    fun l03ArchivedBookIsReadableAndReadOnlyOnSecondParticipant() = runBlocking {
        val book = UUID.randomUUID()
        val storeA = LedgerStore(first, book)
        val storeB = LedgerStore(second, book)
        assertTrue(storeA.create("Shared", userA, 100, seedTemplates(app), "RUB", listOf("Cash", "Card")))
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)
        assertNotNull(second.dao().book(book))
        assertEquals(13, second.dao().categories(book).size)
        assertEquals(2, second.dao().accounts(book).size)

        val event = expense(first, book, userA, 10_000)
        storeA.save(event)
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)
        assertEquals(event, storeB.read(event.header.id))

        storeA.archiveBook(userA, 200)
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)

        assertTrue(requireNotNull(second.dao().book(book)).archived)
        // Архивная книга доступна для чтения второму участнику.
        assertEquals(event, storeB.read(event.header.id))
        assertEquals(13, second.dao().categories(book).size)
        // Но финансовые изменения в ней запрещены.
        val forbidden = expense(second, book, userB, 5_000)
        assertTrue(runCatching { storeB.save(forbidden) }.isFailure)
        assertTrue(runCatching { storeB.updateBook("Edit", "", "", userB, 300) }.isFailure)

        storeA.restoreArchivedBook(userA, 300)
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)
        assertFalse(requireNotNull(second.dao().book(book)).archived)
        storeB.save(forbidden)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        assertEquals(forbidden, storeA.read(forbidden.header.id))
    }

    @Test
    fun l04SecondParticipantDeletesLastBookAndRestoresWithoutRewriting() = runBlocking {
        val book = UUID.randomUUID()
        val storeA = LedgerStore(first, book)
        val storeB = LedgerStore(second, book)
        assertTrue(storeA.create("Shared", userA, 100, seedTemplates(app), "RUB", listOf("Cash", "Card")))
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)

        val event = expense(first, book, userA, 25_000)
        storeA.save(event)
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)
        assertEquals(event, storeB.read(event.header.id))

        val eventBefore = requireNotNull(second.dao().event(book, event.header.id)).withoutSyncStamp()
        val categoriesBefore = second.dao().categories(book).associate { it.id to it.revision.withoutSyncStamp() }
        val accountsBefore = second.dao().accounts(book).associate { it.id to it.revision.withoutSyncStamp() }

        // Второй участник удаляет последнюю книгу: она уходит в корзину, активных нет.
        storeB.trashBook(userB, 300)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        assertTrue(requireNotNull(first.dao().book(book)).revision.deleted)
        assertTrue(first.dao().books().isEmpty())
        assertEquals(1, first.dao().observeBooks().first().size)
        assertEquals(eventBefore, first.dao().event(book, event.header.id)?.withoutSyncStamp())
        // Автоматическая новая книга и повторный посев не появились.
        assertEquals(13, first.dao().categories(book).size)
        assertEquals(2, first.dao().accounts(book).size)

        // Восстановление из корзины возвращает ту же книгу и ничего не переписывает.
        storeB.restoreTrashedBook(userB, 400)
        LedgerSync(RoomReplica(second, userB), cloud).refresh(book)
        LedgerSync(RoomReplica(first, userA), cloud).refresh(book)
        assertFalse(requireNotNull(first.dao().book(book)).revision.deleted)
        assertEquals(eventBefore, first.dao().event(book, event.header.id)?.withoutSyncStamp())
        assertEquals(categoriesBefore, first.dao().categories(book).associate { it.id to it.revision.withoutSyncStamp() })
        assertEquals(accountsBefore, first.dao().accounts(book).associate { it.id to it.revision.withoutSyncStamp() })
        assertEquals(event, storeA.read(event.header.id))
        assertEquals(1, first.dao().firstPage(book, 10).size)
    }
}
