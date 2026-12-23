package com.expeysi.app.data.ledger

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.expeysi.sync.Kind
import com.expeysi.sync.MissingReference
import com.expeysi.sync.Position
import com.expeysi.sync.Record
import com.expeysi.sync.Replica
import com.expeysi.sync.Stamp
import com.expeysi.sync.Stream
import kotlinx.coroutines.flow.map
import java.util.UUID

internal class RoomReplica(private val db: LedgerDatabase, private val user: String) : Replica {
    private val dao = db.dao()
    override val edits = db.invalidationTracker.createFlow("BookRow", "AccountRow", "CategoryRow", "PartyRow", "DebtRow", "EventRow", emitInitialState = true).map { Unit }

    override suspend fun boundary(stream: Stream) = db.withTransaction {
        dao.cursor(stream.scope, stream.kind.path)?.takeIf { it.complete }?.let { Stamp(it.seconds, it.nanos) }
    }

    override suspend fun newer(records: List<Record>) = db.withTransaction {
        records.any { incoming ->
            val old = dao.current(incoming.stream, incoming.id)
            old == null || incoming.compare(old) > 0
        }
    }

    override suspend fun pending(): List<Record> = db.withTransaction {
        val book = dao.firstBook()
        if (book != null) {
            val record = book.wire()
            // Архивную или удалённую книгу отправляем отдельно: правила не разрешают
            // писать её содержимое, а ожидающие дочерние записи должны пережить
            // восстановление книги и не блокировать отправку книги.
            if (book.archived || book.revision.deleted) return@withTransaction listOf(record)
            val group = record.group?.let(UUID::fromString) ?: return@withTransaction listOf(record)
            return@withTransaction groupRecords(group)
        }
        val first = dao.firstAccount()?.wire()
            ?: dao.firstCategory()?.wire()
            ?: dao.firstParty()?.wire()
            ?: dao.firstDebt()?.wire()
            ?: dao.firstEvent()?.wire(dao) ?: return@withTransaction emptyList()
        val group = first.group?.let(UUID::fromString) ?: return@withTransaction listOf(first)
        groupRecords(group)
    }

    private fun groupRecords(group: UUID): List<Record> = buildList {
        dao.groupBook(group).forEach { add(it.wire()) }
        dao.groupAccount(group).forEach { add(it.wire()) }
        dao.groupCategory(group).forEach { add(it.wire()) }
        dao.groupParty(group).forEach { add(it.wire()) }
        dao.groupDebt(group).forEach { add(it.wire()) }
        dao.groupEvent(group).forEach { add(it.wire(dao)) }
    }

    override suspend fun confirm(records: List<Record>) {
        db.withTransaction {
            for (r in records) {
                val m = UUID.fromString(r.version.mutation)
                when (r.stream.kind) {
                    Kind.BOOK -> dao.sentBook(r.id, m)
                    Kind.ACCOUNT -> dao.sentAccount(requireNotNull(r.stream.book), r.id, m)
                    Kind.CATEGORY -> dao.sentCategory(requireNotNull(r.stream.book), r.id, m)
                    Kind.PARTY -> dao.sentParty(requireNotNull(r.stream.book), r.id, m)
                    Kind.DEBT -> dao.sentDebt(requireNotNull(r.stream.book), r.id, m)
                    Kind.EVENT -> dao.sentEvent(requireNotNull(r.stream.book), r.id, m)
                }
            }
        }
    }

    override suspend fun apply(records: List<Record>, progress: Map<Stream, Position>) {
        try {
            db.withTransaction {
                val changed = mutableListOf<Record>()
                for (r in records.sortedBy { it.stream.kind }) {
                    val old = dao.current(r.stream, r.id)
                    if (old != null) {
                        val order = r.compare(old)
                        if (order == 0 && r.stamp != null && r.group == null) confirm(listOf(r))
                        if (order <= 0) continue
                    }
                    dao.store(r)
                    changed.add(r)
                }
                for ((book, rows) in changed.filter { it.stream.book != null }.groupBy { requireNotNull(it.stream.book) }) {
                    repair(book, rows)
                    val store = LedgerStore(db, book)
                    rows.filter { it.stream.kind == Kind.EVENT }.forEach { requireNotNull(store.read(it.id)) }
                }
                progress.forEach { (stream, pos) ->
                    dao.put(CursorRow(stream.scope, stream.kind.path, pos.time.seconds, pos.time.nanos, pos.id, true))
                }
            }
        } catch (e: SQLiteConstraintException) {
            if (e.message?.contains("FOREIGN KEY") == true) throw MissingReference()
            throw e
        }
    }

    private fun Revision.restore(group: UUID) = copy(updatedAt = Math.addExact(updatedAt, 1L), updatedBy = user, deleted = false, pendingSync = true, mutationId = UUID.randomUUID(), changeGroupId = group, syncedSeconds = null, syncedNanos = null)

    private fun repair(book: UUID, rows: List<Record>) {
        val group = UUID.randomUUID()
        val accounts = mutableSetOf<UUID>()
        val categories = mutableSetOf<UUID>()
        val parties = mutableSetOf<UUID>()
        val debts = mutableSetOf<UUID>()
        fun references(id: UUID) {
            dao.cash(book, id).forEach { accounts.add(it.accountId) }
            dao.allocation(book, id).forEach { categories.add(it.categoryId) }
            dao.claim(book, id).forEach { debts.add(it.debtId) }
        }
        for (r in rows) {
            when (r.stream.kind) {
                Kind.ACCOUNT -> accounts.add(r.id)
                Kind.CATEGORY -> categories.add(r.id)
                Kind.PARTY -> parties.add(r.id)
                Kind.DEBT -> debts.add(r.id)
                Kind.EVENT -> if (r.data["deleted"] == false) references(r.id)
                Kind.BOOK -> Unit
            }
        }
        for (id in debts.toList()) {
            val d = requireNotNull(dao.debt(book, id))
            parties.add(d.partyId)
            if (d.revision.deleted && dao.usesDebt(book, id)) {
                val cancellation = requireNotNull(d.revision.changeGroupId)
                dao.cancelled(book, id, cancellation).forEach {
                    dao.put(it.copy(revision = it.revision.restore(group)))
                    references(it.id)
                }
                dao.put(d.copy(revision = d.revision.restore(group)))
            }
        }
        for (id in accounts) {
            val a = requireNotNull(dao.account(book, id))
            if (a.revision.deleted && dao.usesAccount(book, id)) dao.put(a.copy(revision = a.revision.restore(group), archived = true))
        }
        for (id in categories) {
            val c = requireNotNull(dao.category(book, id))
            if (c.revision.deleted && dao.usesCategory(book, id)) dao.put(c.copy(revision = c.revision.restore(group), archived = true))
        }
        for (id in parties) {
            val p = requireNotNull(dao.party(book, id))
            if (!p.revision.deleted) continue
            val history = dao.debts(book, id)
            if (history.isNotEmpty()) dao.put(p.copy(revision = p.revision.restore(group), archived = history.none { dao.outstanding(book, it.id) != 0L }))
        }
    }
}
