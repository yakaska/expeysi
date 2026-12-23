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
import kotlinx.coroutines.flow.first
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
class LedgerBookStoreTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var db: LedgerDatabase
    private val user = "user-1"

    @Before
    fun prepare() {
        db = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun close() {
        db.close()
    }

    private fun seedUuid(book: UUID, key: String): UUID = UUID.nameUUIDFromBytes("$book/$key".toByteArray(Charsets.UTF_8))

    @Test
    fun l01TwoBooksHaveIndependentSeedsAndRestartDoesNotDuplicate() = runBlocking {
        val file = "books-l01-${UUID.randomUUID()}.db"
        var fileDb = Room.databaseBuilder(app, LedgerDatabase::class.java, file).allowMainThreadQueries().build()
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        try {
            val templates = seedTemplates(app)
            val firstStore = LedgerStore(fileDb, first)
            assertTrue(
                firstStore.create(
                    name = "Family A",
                    user = user,
                    time = 100,
                    categories = templates,
                    currency = "RUB",
                    accountNames = listOf("Cash", "Card"),
                    iconKey = "home",
                    colorKey = "blue",
                ),
            )
            val secondStore = LedgerStore(fileDb, second)
            assertTrue(
                secondStore.create(
                    name = "Family B",
                    user = user,
                    time = 101,
                    categories = templates,
                ),
            )
            assertFalse("повторный create не должен создавать дубликаты", secondStore.create("Family B", user, 102, templates))

            val dao = fileDb.dao()
            assertEquals(13, dao.categories(first).size)
            assertEquals(13, dao.categories(second).size)
            assertEquals(2, dao.accounts(first).size)
            assertEquals(0, dao.accounts(second).size)
            assertTrue(dao.categories(first).all { it.book == first })
            assertTrue(dao.categories(second).all { it.book == second })
            assertEquals(setOf(CategoryRole.TRANSFER_FEE, CategoryRole.DEBT_WRITE_OFF_EXPENSE, CategoryRole.DEBT_WRITE_OFF_INCOME), dao.categories(first).map { it.role }.filter { it != CategoryRole.NONE }.toSet())
            assertEquals(seedUuid(first, "category/food"), dao.category(first, seedUuid(first, "category/food"))?.id)
            assertEquals(seedUuid(second, "category/food"), dao.category(second, seedUuid(second, "category/food"))?.id)
            assertTrue(seedUuid(first, "category/food") != seedUuid(second, "category/food"))
            assertEquals(seedUuid(first, "account/cash"), dao.account(first, seedUuid(first, "account/cash"))?.id)
            assertEquals(seedUuid(first, "account/card"), dao.account(first, seedUuid(first, "account/card"))?.id)
            assertEquals("home", dao.book(first)?.iconKey)
            assertEquals("blue", dao.book(first)?.colorKey)

            // Пользователь удалил категорию; перезапуск не возвращает её и не создаёт новый посев.
            val food = requireNotNull(dao.category(first, seedUuid(first, "category/food")))
            dao.put(food.copy(revision = food.revision.copy(deleted = true, pendingSync = false)))
            val bookBefore = requireNotNull(dao.book(first))
            fileDb.close()
            fileDb = Room.databaseBuilder(app, LedgerDatabase::class.java, file).allowMainThreadQueries().build()
            val reopened = fileDb.dao()
            assertTrue(reopened.category(first, food.id)?.revision?.deleted == true)
            assertEquals(12, reopened.categories(first).size)
            assertEquals(13, reopened.categories(second).size)
            assertFalse(LedgerStore(fileDb, first).create("Family A", user, 1_000, templates))
            assertFalse(LedgerStore(fileDb, second).create("Family B", user, 1_001, templates))
            assertEquals(0, reopened.accounts(second).size)
            // Удаление категории не меняло саму книгу.
            assertEquals(bookBefore.revision.updatedAt, reopened.book(first)?.revision?.updatedAt)
        } finally {
            fileDb.close()
        }
    }

    @Test
    fun l04BookStatesDoNotCascadeAndRestoringKeepsContent() = runBlocking {
        val book = UUID.randomUUID()
        val store = LedgerStore(db, book)
        assertTrue(store.create("Original", user, 100, seedTemplates(app), "RUB", listOf("Cash", "Card")))
        val dao = db.dao()
        val original = requireNotNull(dao.book(book))
        val categoriesBefore = dao.categories(book)
        val accountsBefore = dao.accounts(book)

        // Редактирование активной книги: время версии строго растёт даже при отставших часах.
        store.updateBook("Renamed", "star", "red", user, 50)
        val edited = requireNotNull(dao.book(book))
        assertEquals("Renamed", edited.name)
        assertEquals("star", edited.iconKey)
        assertEquals("red", edited.colorKey)
        assertEquals(user, edited.revision.updatedBy)
        assertTrue(edited.revision.updatedAt > original.revision.updatedAt)
        assertEquals(original.revision.createdAt, edited.revision.createdAt)

        // Архив: чтение доступно, любые изменения содержимого и оформления запрещены.
        store.archiveBook(user, 200)
        assertTrue(requireNotNull(dao.book(book)).archived)
        assertEquals(categoriesBefore.size, dao.categories(book).size)
        assertEquals(accountsBefore.size, dao.accounts(book).size)
        val cash = dao.accounts(book).first()
        val food = dao.categories(book).first { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        val factory = EventFactory(
            book,
            listOf(LedgerAccount(cash.id, book, cash.currency)),
            listOf(LedgerCategory(food.id, book, food.direction, food.role)),
        )
        val event = factory.expense(
            EventHeader(book, Instant.EPOCH, Instant.EPOCH, user),
            cash.id,
            LedgerMoney(12_345, cash.currency),
            food.id,
        )
        assertTrue("архивная книга не принимает финансовые изменения", runCatching { store.save(event) }.isFailure)
        assertTrue(runCatching { store.updateBook("Nope", "", "", user, 300) }.isFailure)
        assertTrue(runCatching { store.archiveBook(user, 300) }.isFailure)

        store.restoreArchivedBook(user, 300)
        assertFalse(requireNotNull(dao.book(book)).archived)
        store.save(event)
        assertEquals(event, store.read(event.header.id))

        // Корзина: книга скрыта, только флаг удаления; содержимое и событие не тронуты.
        val beforeTrash = requireNotNull(dao.book(book))
        store.trashBook(user, 400)
        assertTrue(requireNotNull(dao.book(book)).revision.deleted)
        assertTrue(dao.books().isEmpty())
        assertEquals(1, dao.observeBooks().first().size)
        assertEquals(categoriesBefore.size, dao.categories(book).size)
        assertEquals(accountsBefore.size, dao.accounts(book).size)
        assertEquals(1, dao.firstPage(book, 10).size)
        // Последняя книга не создаёт новую автоматически.
        assertEquals(1, dao.observeBooks().first().count { it.revision.deleted })
        assertTrue(requireNotNull(dao.book(book)).revision.updatedAt > beforeTrash.revision.updatedAt)

        // Восстановление из корзины не переписывает содержимое и события.
        val categoryUpdates = dao.categories(book).associate { it.id to it.revision.updatedAt }
        val accountUpdates = dao.accounts(book).associate { it.id to it.revision.updatedAt }
        val eventBefore = requireNotNull(dao.event(book, event.header.id))
        store.restoreTrashedBook(user, 500)
        assertFalse(requireNotNull(dao.book(book)).revision.deleted)
        assertFalse(requireNotNull(dao.book(book)).archived)
        assertEquals(categoryUpdates, dao.categories(book).associate { it.id to it.revision.updatedAt })
        assertEquals(accountUpdates, dao.accounts(book).associate { it.id to it.revision.updatedAt })
        assertEquals(eventBefore, dao.event(book, event.header.id))
        assertEquals(1, dao.firstPage(book, 10).size)
        store.updateBook("After restore", "home", "green", user, 600)
        assertEquals("After restore", dao.book(book)?.name)

        // Удаление архивной книги и восстановление возвращают её в архив, не в активные.
        store.archiveBook(user, 700)
        store.trashBook(user, 701)
        store.restoreTrashedBook(user, 702)
        assertTrue(requireNotNull(dao.book(book)).archived)
        assertFalse(requireNotNull(dao.book(book)).revision.deleted)
        store.restoreArchivedBook(user, 703)
        assertFalse(requireNotNull(dao.book(book)).archived)
    }

    @Test
    fun pendingSyncSurvivesArchiveAndTrashBeforeFirstSend() = runBlocking {
        val book = UUID.randomUUID()
        val store = LedgerStore(db, book)
        val replica = RoomReplica(db, user)
        assertTrue(store.create("Offline", user, 100, seedTemplates(app), "RUB", listOf("Cash", "Card")))
        val dao = db.dao()
        val initial = replica.pending()
        assertEquals(16, initial.size)
        assertEquals(1, initial.count { it.stream.kind == com.expeysi.sync.Kind.BOOK })
        assertEquals(13, initial.count { it.stream.kind == com.expeysi.sync.Kind.CATEGORY })
        assertEquals(2, initial.count { it.stream.kind == com.expeysi.sync.Kind.ACCOUNT })

        // Архив до первой отправки: книга уходит отдельно, дочерние pending остаются.
        store.archiveBook(user, 200)
        val archivedPending = replica.pending()
        assertEquals(1, archivedPending.size)
        assertEquals(com.expeysi.sync.Kind.BOOK, archivedPending.single().stream.kind)
        assertEquals(true, archivedPending.single().data["archived"])
        replica.confirm(archivedPending)
        assertTrue(replica.pending().isEmpty())
        assertEquals(13, dao.pendingCategory(book, 100).size)
        assertEquals(2, dao.pendingAccount(book, 100).size)
        assertFalse(requireNotNull(dao.book(book)).revision.pendingSync)

        // После возврата из архива книга отправляется отдельно, затем посев не теряется.
        store.restoreArchivedBook(user, 300)
        val restoredPending = replica.pending()
        assertEquals(1, restoredPending.size)
        assertEquals(com.expeysi.sync.Kind.BOOK, restoredPending.single().stream.kind)
        replica.confirm(restoredPending)
        val contentPending = replica.pending()
        assertEquals(15, contentPending.size)
        assertTrue(contentPending.none { it.stream.kind == com.expeysi.sync.Kind.BOOK })
        replica.confirm(contentPending)
        assertTrue(replica.pending().isEmpty())
        assertEquals(0, dao.pendingCategory(book, 100).size)
        assertEquals(0, dao.pendingAccount(book, 100).size)
    }
}
