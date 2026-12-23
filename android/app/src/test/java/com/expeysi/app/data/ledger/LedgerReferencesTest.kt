package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventFactory
import com.expeysi.core.ledger.EventHeader
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerAccount
import com.expeysi.core.ledger.LedgerCategory
import com.expeysi.core.ledger.LedgerMoney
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
class LedgerReferencesTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var db: LedgerDatabase
    private val user = "user-1"
    private val book = UUID.randomUUID()
    private val dao get() = db.dao()
    private val store get() = LedgerStore(db, book)

    @Before
    fun prepare() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()
        assertTrue(store.create("Book", user, 100, seedTemplates(app), "RUB", listOf("Cash", "Card")))
    }

    @After
    fun close() = db.close()

    private fun header(time: Long = 1_000, note: String = "") = EventHeader(
        book,
        Instant.ofEpochMilli(time),
        Instant.ofEpochMilli(time),
        user,
        note,
    )

    private fun factory(): EventFactory = EventFactory(
        book,
        dao.accounts(book).map { LedgerAccount(it.id, book, it.currency, it.archived) },
        dao.categories(book).map { LedgerCategory(it.id, book, it.direction, it.role, it.archived) },
    )

    private fun rub(amountMinor: Long) = LedgerMoney(amountMinor, "RUB")

    @Test
    fun l05ArchivedAccountParticipatesInTotalsAndIsHiddenFromSelection() = runBlocking {
        val account = UUID.randomUUID()
        assertTrue(
            store.createAccount(
                id = account,
                name = "Savings",
                currency = "RUB",
                iconKey = "savings",
                colorKey = "green",
                user = user,
                time = 200,
                openingMinor = 150_000_000,
            ),
        )
        val opening = dao.firstPage(book, 10).single()
        assertEquals(EventType.OPENING_BALANCE, opening.type)
        assertEquals(150_000_000L, dao.balance(book, account))
        val food = dao.categories(book).first { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        val blocked = EventFactory(book, listOf(LedgerAccount(account, book, "RUB")), listOf(LedgerCategory(food.id, book, food.direction, food.role)))
            .expense(header(), account, rub(100_000), food.id)

        store.archiveAccount(account, user, 300)
        assertTrue(requireNotNull(dao.account(book, account)).archived)
        // Архивный счёт остаётся в остатках и итогах книги.
        assertTrue(dao.observeAccounts(book).first().first { it.account.id == account }.let { it.account.archived && it.balance == 150_000_000L && it.used })
        assertEquals(mapOf("RUB" to 150_000_000L), dao.totals(book).associate { it.currency to it.total })
        // Но в формах нового выбора его уже нет.
        assertTrue(dao.selectableAccounts(book).none { it.id == account })
        // Удалить используемый счёт с ненулевым остатком нельзя.
        assertTrue(runCatching { store.deleteAccount(account, user, 400) }.isFailure)
        assertNotNull(dao.account(book, account))
        // Новое событие по архивному счёту запрещено.
        assertTrue(runCatching { store.save(blocked) }.isFailure)

        // Возврат из архива снова открывает счёт для выбора.
        store.restoreArchivedAccount(account, user, 500)
        assertFalse(requireNotNull(dao.account(book, account)).archived)
        assertTrue(dao.selectableAccounts(book).any { it.id == account })
    }

    @Test
    fun l06AccountRenameAndCurrencyInvariantAndZeroBalanceWithHistory() = runBlocking {
        val account = UUID.randomUUID()
        assertTrue(store.createAccount(account, "Empty", "RUB", "wallet", "orange", user, 200))
        store.updateAccount(account, "Renamed", "star", "blue", user, 300)
        assertEquals("Renamed", dao.account(book, account)?.name)
        assertEquals("star", dao.account(book, account)?.iconKey)
        // Валюту нельзя изменить: метода смены валюты нет, а update её не трогает.
        assertEquals("RUB", dao.account(book, account)?.currency)

        // Нулевой счёт без истории удалить можно.
        store.deleteAccount(account, user, 400)
        assertTrue(requireNotNull(dao.account(book, account)).revision.deleted)
        assertTrue(dao.observeAccounts(book).first().none { it.account.id == account })

        // Нулевой счёт с историей (приход 100 и расход 100) удалить нельзя.
        val used = UUID.randomUUID()
        assertTrue(store.createAccount(used, "Used", "RUB", "wallet", "orange", user, 500, openingMinor = 1_000_000))
        val food = dao.categories(book).first { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        val expense = factory().expense(header(), used, rub(1_000_000), food.id)
        store.save(expense)
        assertEquals(0L, dao.balance(book, used))
        assertTrue(dao.observeAccounts(book).first().first { it.account.id == used }.used)
        assertTrue("нулевой счёт с историей не удаляется", runCatching { store.deleteAccount(used, user, 600) }.isFailure)
        assertNotNull(dao.account(book, used))
    }

    @Test
    fun l07UsedCategoryIsArchivedButCannotBeDeletedOrChangeDirection() = runBlocking {
        val category = UUID.randomUUID()
        assertTrue(store.createCategory(category, "Fun", Direction.EXPENSE, "star", "pink", user, 200))
        val cash = dao.accounts(book).first { it.name == "Cash" }
        val event = factory().expense(header(), cash.id, rub(500_000), category)
        store.save(event)

        assertTrue("используемую категорию нельзя удалить", runCatching { store.deleteCategory(category, user, 250) }.isFailure)
        assertTrue(
            "используемую категорию нельзя сменить на противоположное направление",
            runCatching { store.updateCategory(category, "Fun", Direction.INCOME, "star", "pink", user, 250) }.isFailure,
        )
        store.archiveCategory(category, user, 300)
        val summary = dao.observeCategories(book).first().first { it.category.id == category }
        assertTrue(summary.category.archived)
        assertTrue(summary.used)
        assertTrue(dao.selectableCategories(book).none { it.id == category })
        assertTrue(runCatching { store.deleteCategory(category, user, 400) }.isFailure)
        assertTrue(runCatching { store.updateCategory(category, "Fun", Direction.INCOME, "star", "pink", user, 400) }.isFailure)
        // Сохранённая история по-прежнему видна и не удалена.
        assertEquals(event, store.read(event.header.id))

        store.restoreArchivedCategory(category, user, 500)
        assertTrue(dao.selectableCategories(book).any { it.id == category })

        // Пустая обычная категория может сменить направление и удалиться.
        val unused = UUID.randomUUID()
        assertTrue(store.createCategory(unused, "Unused", Direction.EXPENSE, "category", "orange", user, 600))
        store.updateCategory(unused, "Unused", Direction.INCOME, "category", "orange", user, 700)
        assertEquals(Direction.INCOME, dao.category(book, unused)?.direction)
        store.deleteCategory(unused, user, 800)
        assertTrue(requireNotNull(dao.category(book, unused)).revision.deleted)
        assertTrue(dao.observeCategories(book).first().none { it.category.id == unused })
    }

    @Test
    fun l08SystemCategoryCanBeRenamedButRoleDrivesFeesAndDeletionIsBlocked() = runBlocking {
        val fee = dao.categories(book).single { it.role == CategoryRole.TRANSFER_FEE }
        val cash = dao.accounts(book).first { it.name == "Cash" }
        val card = dao.accounts(book).first { it.name == "Card" }

        // Переименование специальной категории не меняет её роль.
        store.updateCategory(fee.id, "Bank fee", Direction.EXPENSE, "receipt", "red", user, 300)
        assertEquals("Bank fee", dao.category(book, fee.id)?.name)
        assertEquals(CategoryRole.TRANSFER_FEE, dao.category(book, fee.id)?.role)

        // Комиссия автоматически находится по роли, а не по названию.
        val transfer = factory().transfer(
            header(),
            cash.id,
            card.id,
            Exchange(rub(1_000_000), rub(1_000_000)),
            sourceFee = rub(100_000),
        )
        store.save(transfer)
        val allocation = dao.allocation(book, transfer.header.id).single()
        assertEquals(fee.id, allocation.categoryId)
        assertEquals(100_000L, allocation.amount)
        assertEquals("Bank fee", dao.category(book, fee.id)?.name)

        assertTrue(runCatching { store.deleteCategory(fee.id, user, 400) }.isFailure)
        assertTrue(runCatching { store.archiveCategory(fee.id, user, 400) }.isFailure)
        assertTrue(
            runCatching { store.updateCategory(fee.id, "Bank fee", Direction.INCOME, "receipt", "red", user, 400) }.isFailure,
        )
        assertFalse(requireNotNull(dao.category(book, fee.id)).revision.deleted)
        assertFalse(requireNotNull(dao.category(book, fee.id)).archived)
    }

    @Test
    fun referencesCannotBeChangedInArchivedBook() = runBlocking {
        store.archiveBook(user, 900)
        assertTrue(
            runCatching {
                store.createAccount(UUID.randomUUID(), "No", "RUB", "wallet", "orange", user, 901)
            }.isFailure,
        )
        assertTrue(
            runCatching {
                store.createCategory(UUID.randomUUID(), "No", Direction.EXPENSE, "star", "pink", user, 901)
            }.isFailure,
        )
    }
}
