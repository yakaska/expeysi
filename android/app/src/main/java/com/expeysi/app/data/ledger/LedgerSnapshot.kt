package com.expeysi.app.data.ledger

import androidx.room.withTransaction
import com.expeysi.core.backup.Account
import com.expeysi.core.backup.Allocation
import com.expeysi.core.backup.BackupCodec
import com.expeysi.core.backup.BackupLedger
import com.expeysi.core.backup.BackupManifest
import com.expeysi.core.backup.Book
import com.expeysi.core.backup.Category
import com.expeysi.core.backup.Debt
import com.expeysi.core.backup.Event
import com.expeysi.core.backup.Movement
import com.expeysi.core.backup.Party
import com.expeysi.core.backup.Revision as BackupRevision
import com.expeysi.sync.Kind
import com.expeysi.sync.LedgerSync
import com.expeysi.sync.Stream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.OutputStream
import java.util.UUID
import kotlin.coroutines.CoroutineContext

internal enum class SnapshotIssue { INCOMPLETE, PENDING, CATALOG_CHANGED }

internal class SnapshotUnavailable(val issue: SnapshotIssue) : Exception(issue.name)

internal class LedgerSnapshot(
    private val database: LedgerDatabase,
    private val sync: LedgerSync,
) {
    private val dao = database.dao()

    // Только временный локальный поток. Публикация документа и проверка файла идут после транзакции.
    suspend fun write(output: OutputStream, appVersion: String): BackupManifest =
        sync.withFamilySnapshot(
            books = { database.withTransaction { liveBooks().map { it.id } } },
        ) { refreshed ->
            database.withTransaction {
                val context = currentCoroutineContext()
                val books = liveBooks()
                if (books.map { it.id } != refreshed) throw SnapshotUnavailable(SnapshotIssue.CATALOG_CHANGED)
                checkComplete(Stream(Kind.BOOK))
                if (dao.pendingBook(1).isNotEmpty()) throw SnapshotUnavailable(SnapshotIssue.PENDING)
                for (book in books) {
                    context.ensureActive()
                    checkBook(book.id)
                }
                val createdAt = System.currentTimeMillis()
                val data = books.asSequence().map {
                    context.ensureActive()
                    ledger(it, context)
                }
                BackupCodec.write(output, createdAt, appVersion, data).also { context.ensureActive() }
            }
        }

    private fun liveBooks() = (dao.books() + dao.books(archived = true)).sortedBy { it.id }

    private fun checkComplete(stream: Stream) {
        if (dao.cursor(stream.scope, stream.kind.path)?.complete != true) {
            throw SnapshotUnavailable(SnapshotIssue.INCOMPLETE)
        }
    }

    private fun checkBook(id: UUID) {
        Kind.entries.filterNot { it == Kind.BOOK }.forEach { checkComplete(Stream(it, id)) }
        // Синхронизация не отправляет дочерние изменения архивной книги.
        if (dao.pendingAccount(id, 1).isNotEmpty() ||
            dao.pendingCategory(id, 1).isNotEmpty() ||
            dao.pendingParty(id, 1).isNotEmpty() ||
            dao.pendingDebt(id, 1).isNotEmpty() ||
            dao.pendingEvent(id, 1).isNotEmpty()
        ) {
            throw SnapshotUnavailable(SnapshotIssue.PENDING)
        }
    }

    private fun Revision.export(id: UUID) = BackupRevision(id.toString(), createdAt, createdBy, updatedAt, updatedBy)

    private fun ledger(book: BookRow, context: CoroutineContext) = BackupLedger(
        ledger = Book(book.revision.export(book.id), book.name, book.iconKey, book.colorKey, book.archived),
        accounts = sequence {
            for (row in dao.accounts(book.id)) {
                context.ensureActive()
                yield(Account(row.revision.export(row.id), row.name, row.currency, row.iconKey, row.colorKey, row.archived))
            }
        },
        categories = sequence {
            for (row in dao.categories(book.id)) {
                context.ensureActive()
                yield(Category(row.revision.export(row.id), row.name, row.direction.name, row.role.name, row.iconKey, row.colorKey, row.archived))
            }
        },
        counterparties = sequence {
            for (row in dao.parties(book.id)) {
                context.ensureActive()
                yield(Party(row.revision.export(row.id), row.name, row.type, row.note, row.archived))
            }
        },
        debts = sequence {
            for (row in dao.debtRows(book.id)) {
                context.ensureActive()
                yield(Debt(row.revision.export(row.id), row.partyId.toString(), row.currency, row.side.name, row.title, row.dueDay, row.note))
            }
        },
        events = events(book.id, context),
    )

    private fun events(book: UUID, context: CoroutineContext) = sequence {
        val limit = 128
        var page = dao.firstPage(book, limit)
        while (page.isNotEmpty()) {
            context.ensureActive()
            val ids = page.map { it.id }
            val cash = dao.pageCash(book, ids).groupBy { it.eventId }
            val parts = dao.pageParts(book, ids).groupBy { it.eventId }
            val claims = dao.pageClaims(book, ids).groupBy { it.eventId }
            for (row in page) {
                context.ensureActive()
                val event = Event(
                    revision = row.revision.export(row.id),
                    type = row.type.name,
                    date = row.date,
                    note = row.note,
                    cash = cash[row.id].orEmpty().map {
                        Movement(it.id.toString(), it.accountId.toString(), it.amount, it.currency)
                    },
                    allocations = parts[row.id].orEmpty().map {
                        Allocation(it.id.toString(), it.categoryId.toString(), it.amount, it.currency, it.direction.name, it.role.name)
                    },
                    claims = claims[row.id].orEmpty().map {
                        Movement(it.id.toString(), it.debtId.toString(), it.amount, it.currency)
                    },
                )
                yield(event)
            }
            if (page.size < limit) break
            val last = page.last()
            page = dao.nextPage(book, last.date, last.id, limit)
        }
    }
}
