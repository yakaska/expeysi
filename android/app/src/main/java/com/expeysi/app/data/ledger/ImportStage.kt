package com.expeysi.app.data.ledger

import com.expeysi.core.backup.Account
import com.expeysi.core.backup.BackupRecord
import com.expeysi.core.backup.Book
import com.expeysi.core.backup.Category
import com.expeysi.core.backup.Debt
import com.expeysi.core.backup.Event
import com.expeysi.core.backup.Party
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.Record
import com.expeysi.sync.pack
import java.util.UUID

// Запись только в изолированную базу. ID воспроизводимы для той же попытки на втором устройстве.
internal class ImportStage(
    private val database: LedgerDatabase,
    private val attempt: UUID,
    private val user: String,
    private val time: Long,
    private val names: Map<String, String>,
) {
    private val dao = database.dao()
    private val totals = mutableMapOf<Pair<UUID, String>, Long>()
    private val openings = mutableSetOf<Pair<UUID, UUID>>()
    private val issued = mutableSetOf<Pair<UUID, UUID>>()
    val books = mutableListOf<BookRow>()

    fun accept(source: String, row: BackupRecord) {
        fun key(kind: String, id: String): UUID = UUID.nameUUIDFromBytes("$attempt/$source/$kind/$id".toByteArray())

        val book = key("book", source)
        val original = row.revision
        require(original.createdBy.isNotBlank() && original.updatedBy.isNotBlank())
        fun version(id: UUID) = Revision(
            original.createdAt,
            original.createdBy,
            time,
            user,
            pendingSync = false,
            mutationId = key("version", id.toString()),
        )
        val raw = original.id
        when (row) {
            is Book -> {
                val name = names.getValue(source)
                require(name.isNotBlank())
                val target = BookRow(book, version(book), name, row.iconKey, row.colorKey, row.archived)
                dao.create(target)
                books += target
            }
            is Account -> {
                require(row.name.isNotBlank())
                LedgerMoney(0, row.currency)
                val id = key("account", raw)
                dao.put(AccountRow(book, id, version(id), row.name, row.currency, row.iconKey, row.colorKey, row.archived))
            }
            is Category -> {
                require(row.name.isNotBlank())
                val id = key("category", raw)
                dao.put(CategoryRow(book, id, version(id), row.name, enumValueOf(row.direction), enumValueOf(row.role), row.iconKey, row.colorKey, row.archived))
            }
            is Party -> {
                require(row.name.isNotBlank())
                val id = key("party", raw)
                dao.put(PartyRow(book, id, version(id), row.name, row.type, row.note, row.archived))
            }
            is Debt -> {
                LedgerMoney(0, row.currency)
                row.dueDay?.let { java.time.LocalDate.ofEpochDay(it) }
                val id = key("debt", raw)
                dao.put(DebtRow(book, id, version(id), key("party", row.partyId), row.currency, enumValueOf(row.side), row.title, row.dueDay, row.note))
            }
            is Event -> {
                val id = key("event", raw)
                require(row.note.codePointCount(0, row.note.length) <= 500)
                val type = EventType.valueOf(row.type)
                dao.put(EventRow(book, id, version(id), type, row.date, row.note))
                dao.insertCash(
                    row.cash.map {
                        val account = key("account", it.targetId)
                        if (type == EventType.OPENING_BALANCE) require(openings.add(book to account))
                        val k = book to it.currency
                        totals[k] = Math.addExact(totals[k] ?: 0L, it.amount)
                        CashRow(book, key("cash", it.id), id, account, it.amount, it.currency)
                    },
                )
                dao.insertAllocation(
                    row.allocations.map {
                        AllocationRow(
                            book,
                            key("allocation", it.id),
                            id,
                            key("category", it.categoryId),
                            it.amount,
                            it.currency,
                            enumValueOf(it.direction),
                            enumValueOf(it.role),
                        )
                    },
                )
                dao.insertClaim(
                    row.claims.map {
                        val debt = key("debt", it.targetId)
                        if (type == EventType.DEBT_OPENING || type == EventType.DEBT_LEND || type == EventType.DEBT_BORROW) {
                            require(issued.add(book to debt))
                        }
                        ClaimRow(book, key("claim", it.id), id, debt, it.amount, it.currency)
                    },
                )
                // Повторно используем историческую валидацию обычной синхронизации.
                requireNotNull(LedgerStore(database, book).load(id))
            }
        }
    }

    fun verify(checkActive: () -> Unit) {
        for (book in books) {
            checkActive()
            val categories = dao.categories(book.id)
            for (role in CategoryRole.entries.filterNot { it == CategoryRole.NONE }) {
                val category = categories.single { it.role == role }
                val direction = if (role == CategoryRole.DEBT_WRITE_OFF_INCOME) Direction.INCOME else Direction.EXPENSE
                require(!category.archived && category.direction == direction)
            }
            val actual = dao.totals(book.id).associate { (book.id to it.currency) to it.total }
            require(actual == totals.filterKeys { it.first == book.id })
            dao.accounts(book.id).forEach { dao.balance(book.id, it.id) }
            dao.debtRows(book.id).forEach {
                require((book.id to it.id) in issued)
                dao.outstanding(book.id, it.id)
            }
        }
        require(pack(books.map { it.wire() }).size == 1)
        // Проверяем даже последний пакет до первой сетевой записи.
        batches().forEach { checkActive() }
    }

    // Порядок фиксирован, чтобы после прерывания номера пакетов не менялись.
    fun batches(): Sequence<List<Record>> = sequence {
        for (book in books) {
            val id = book.id
            val records = sequence {
                dao.accounts(id).sortedBy { it.id }.forEach { yield(it.wire()) }
                dao.categories(id).sortedBy { it.id }.forEach { yield(it.wire()) }
                dao.parties(id).sortedBy { it.id }.forEach { yield(it.wire()) }
                dao.debtRows(id).sortedBy { it.id }.forEach { yield(it.wire()) }
                var page = dao.firstPage(id, 128)
                while (page.isNotEmpty()) {
                    for (event in page) yield(event.wire(dao))
                    val last = page.last()
                    page = dao.nextPage(id, last.date, last.id, 128)
                }
            }
            for (chunk in records.chunked(128)) yieldAll(pack(chunk))
        }
    }
}
