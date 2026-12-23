package com.expeysi.app.data.ledger

import androidx.room.withTransaction
import com.expeysi.core.ledger.AccountMovement
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.CategoryAllocation
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Debt
import com.expeysi.core.ledger.DebtMovement
import com.expeysi.core.ledger.DebtRemoval
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventFactory
import com.expeysi.core.ledger.EventHeader
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.FinancialEvent
import com.expeysi.core.ledger.LedgerAccount
import com.expeysi.core.ledger.LedgerCategory
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.Action
import com.expeysi.sync.allowed
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Названия приходят из локализованных ресурсов при явном создании книги. */
data class Template(
    val key: String,
    val name: String,
    val icon: String,
    val color: String,
    val direction: Direction,
    val role: CategoryRole = CategoryRole.NONE,
)

internal class LedgerStore(private val db: LedgerDatabase, private val book: UUID) {
    private val dao = db.dao()

    suspend fun create(
        name: String,
        user: String,
        time: Long,
        categories: List<Template>,
        currency: String? = null,
        accountNames: List<String> = emptyList(),
        iconKey: String = "",
        colorKey: String = "",
    ): Boolean = db.withTransaction {
        if (dao.book(book) != null) return@withTransaction false
        require(name.isNotBlank() && user.isNotBlank())
        val group = UUID.randomUUID()
        fun revision() = Revision(time, user, changeGroupId = group)
        fun seed(key: String) = UUID.nameUUIDFromBytes("$book/$key".toByteArray())
        dao.create(BookRow(book, revision(), name, iconKey, colorKey))
        require(categories.distinctBy { it.key }.size == categories.size)
        for (role in CategoryRole.entries.filterNot { it == CategoryRole.NONE }) {
            val preset = categories.single { it.role == role }
            require(preset.direction == if (role == CategoryRole.DEBT_WRITE_OFF_INCOME) Direction.INCOME else Direction.EXPENSE)
        }
        for (item in categories) {
            dao.put(CategoryRow(book, seed("category/${item.key}"), revision(), item.name, item.direction, item.role, item.icon, item.color))
        }
        if (accountNames.isNotEmpty()) {
            require(accountNames.size == 2 && currency != null)
            LedgerMoney(0, currency)
            accountNames.forEachIndexed { index, title ->
                val key = if (index == 0) "cash" else "card"
                val icon = if (index == 0) "payments" else "credit_card"
                val color = if (index == 0) "amber" else "blue"
                dao.put(AccountRow(book, seed("account/$key"), revision(), title, currency, icon, color))
            }
        }
        true
    }

    /** Следующая версия строки; pending-группа сохраняется до подтверждения. */
    private fun nextRevision(
        old: Revision,
        user: String,
        time: Long,
        deleted: Boolean = old.deleted,
    ): Revision = old.copy(
        updatedAt = maxOf(time, Math.addExact(old.updatedAt, 1L)),
        updatedBy = user,
        deleted = deleted,
        pendingSync = true,
        mutationId = UUID.randomUUID(),
        changeGroupId = old.changeGroupId?.takeIf { old.pendingSync },
        syncedSeconds = null,
        syncedNanos = null,
    )

    /** Новая ревизия книги; pending-группа первого посева сохраняется до её подтверждения. */
    private fun nextBook(
        row: BookRow,
        user: String,
        time: Long,
        archived: Boolean = row.archived,
        deleted: Boolean = row.revision.deleted,
        name: String = row.name,
        iconKey: String = row.iconKey,
        colorKey: String = row.colorKey,
    ): BookRow {
        val revision = nextRevision(row.revision, user, time, deleted)
        return row.copy(name = name, iconKey = iconKey, colorKey = colorKey, archived = archived, revision = revision)
    }

    private fun existingBook(): BookRow = requireNotNull(dao.book(book)) { "Book not found" }

    private fun member(user: String) = user.isNotBlank()

    suspend fun updateBook(name: String, iconKey: String, colorKey: String, user: String, time: Long) = db.withTransaction {
        require(name.isNotBlank() && user.isNotBlank())
        val row = existingBook()
        require(allowed(member(user), Action.WRITE, row.archived, row.revision.deleted))
        dao.put(nextBook(row, user, time, name = name, iconKey = iconKey, colorKey = colorKey))
    }

    suspend fun archiveBook(user: String, time: Long) = db.withTransaction {
        require(user.isNotBlank())
        val row = existingBook()
        require(allowed(member(user), Action.ARCHIVE, row.archived, row.revision.deleted))
        dao.put(nextBook(row, user, time, archived = true))
    }

    suspend fun restoreArchivedBook(user: String, time: Long) = db.withTransaction {
        require(user.isNotBlank())
        val row = existingBook()
        require(!row.revision.deleted && allowed(member(user), Action.RESTORE, row.archived, row.revision.deleted))
        dao.put(nextBook(row, user, time, archived = false))
    }

    suspend fun trashBook(user: String, time: Long) = db.withTransaction {
        require(user.isNotBlank())
        val row = existingBook()
        require(allowed(member(user), Action.DELETE, row.archived, row.revision.deleted))
        dao.put(nextBook(row, user, time, deleted = true))
    }

    suspend fun restoreTrashedBook(user: String, time: Long) = db.withTransaction {
        require(user.isNotBlank())
        val row = existingBook()
        require(row.revision.deleted && allowed(member(user), Action.RESTORE, row.archived, row.revision.deleted))
        dao.put(nextBook(row, user, time, deleted = false))
    }

    suspend fun createAccount(
        id: UUID,
        name: String,
        currency: String,
        iconKey: String,
        colorKey: String,
        user: String,
        time: Long,
        openingMinor: Long = 0L,
    ): Boolean = db.withTransaction {
        writable()
        require(name.isNotBlank() && user.isNotBlank() && dao.account(book, id) == null)
        LedgerMoney(0, currency)
        val group = UUID.randomUUID()
        dao.put(AccountRow(book, id, Revision(time, user, changeGroupId = group), name, currency, iconKey, colorKey))
        if (openingMinor != 0L) {
            val factory = EventFactory(book, listOf(LedgerAccount(id, book, currency)), emptyList())
            val header = EventHeader(book, Instant.ofEpochMilli(time), Instant.ofEpochMilli(time), user)
            replace(factory.opening(header, id, LedgerMoney(openingMinor, currency)), group)
        }
        true
    }

    suspend fun updateAccount(id: UUID, name: String, iconKey: String, colorKey: String, user: String, time: Long) = db.withTransaction {
        writable()
        require(name.isNotBlank() && user.isNotBlank())
        val row = requireNotNull(dao.account(book, id))
        require(allowed(member(user), Action.WRITE, row.archived, row.revision.deleted))
        dao.put(row.copy(name = name, iconKey = iconKey, colorKey = colorKey, revision = nextRevision(row.revision, user, time)))
    }

    suspend fun archiveAccount(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.account(book, id))
        require(allowed(member(user), Action.ARCHIVE, row.archived, row.revision.deleted))
        dao.put(row.copy(archived = true, revision = nextRevision(row.revision, user, time)))
    }

    suspend fun restoreArchivedAccount(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.account(book, id))
        require(!row.revision.deleted && allowed(member(user), Action.RESTORE, row.archived, row.revision.deleted))
        dao.put(row.copy(archived = false, revision = nextRevision(row.revision, user, time)))
    }

    suspend fun deleteAccount(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.account(book, id))
        require(allowed(member(user), Action.DELETE, row.archived, row.revision.deleted))
        require(!dao.usesAccount(book, id)) { "Account is used by events" }
        require(dao.balance(book, id) == 0L) { "Account balance is not zero" }
        dao.put(row.copy(revision = nextRevision(row.revision, user, time, deleted = true)))
    }

    suspend fun createCategory(
        id: UUID,
        name: String,
        direction: Direction,
        iconKey: String,
        colorKey: String,
        user: String,
        time: Long,
    ): Boolean = db.withTransaction {
        writable()
        require(name.isNotBlank() && user.isNotBlank() && dao.category(book, id) == null)
        dao.put(CategoryRow(book, id, Revision(time, user), name, direction, CategoryRole.NONE, iconKey, colorKey))
        true
    }

    suspend fun updateCategory(
        id: UUID,
        name: String,
        direction: Direction,
        iconKey: String,
        colorKey: String,
        user: String,
        time: Long,
    ) = db.withTransaction {
        writable()
        require(name.isNotBlank() && user.isNotBlank())
        val row = requireNotNull(dao.category(book, id))
        require(allowed(member(user), Action.WRITE, row.archived, row.revision.deleted))
        if (row.role != CategoryRole.NONE) {
            require(direction == row.direction) { "System category direction is immutable" }
        } else if (direction != row.direction) {
            require(!dao.usesCategory(book, id)) { "Category is used by events" }
        }
        dao.put(
            row.copy(
                name = name,
                direction = direction,
                iconKey = iconKey,
                colorKey = colorKey,
                revision = nextRevision(row.revision, user, time),
            ),
        )
    }

    suspend fun archiveCategory(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.category(book, id))
        require(allowed(member(user), Action.ARCHIVE, row.archived, row.revision.deleted))
        require(row.role == CategoryRole.NONE) { "System category cannot be archived" }
        dao.put(row.copy(archived = true, revision = nextRevision(row.revision, user, time)))
    }

    suspend fun restoreArchivedCategory(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.category(book, id))
        require(!row.revision.deleted && allowed(member(user), Action.RESTORE, row.archived, row.revision.deleted))
        dao.put(row.copy(archived = false, revision = nextRevision(row.revision, user, time)))
    }

    suspend fun deleteCategory(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.category(book, id))
        require(allowed(member(user), Action.DELETE, row.archived, row.revision.deleted))
        require(row.role == CategoryRole.NONE) { "System category cannot be deleted" }
        require(!dao.usesCategory(book, id)) { "Category is used by events" }
        dao.put(row.copy(revision = nextRevision(row.revision, user, time, deleted = true)))
    }

    private fun writable() {
        val row = requireNotNull(dao.book(book))
        check(!row.archived && !row.revision.deleted)
    }

    private fun factory(
        cash: List<AccountMovement>,
        parts: List<CategoryAllocation>,
        claims: List<DebtMovement>,
        historical: Boolean,
        previous: UUID? = null,
    ): EventFactory {
        val accounts = cash.map { it.accountId }.distinct().map { id ->
            val a = requireNotNull(dao.account(book, id))
            require(historical || !a.revision.deleted)
            val retained = a.archived && previous != null && dao.cash(book, previous).any { it.accountId == id }
            LedgerAccount(id, book, a.currency, a.archived && !retained)
        }
        val categories = parts.map { it.categoryId }.distinct().map { id ->
            val c = requireNotNull(dao.category(book, id))
            require(historical || !c.revision.deleted)
            val retained = c.archived && previous != null && dao.allocation(book, previous).any { it.categoryId == id }
            LedgerCategory(id, book, c.direction, c.role, c.archived && !retained)
        }
        val debts = claims.map { it.debtId }.distinct().map { id ->
            val d = requireNotNull(dao.debt(book, id))
            require(historical || !d.revision.deleted)
            Debt(id, book, d.partyId, d.currency, d.side, d.title, d.dueDay?.let(LocalDate::ofEpochDay), d.note, d.revision.deleted)
        }
        return EventFactory(book, accounts, categories, debts = debts)
    }

    /**
     * Справочники для команды обычной операции: ссылки ищутся только в этой
     * книге, архивная ссылка допустима, только если она уже была в редактируемом
     * событии. Неизвестные и удалённые ссылки в набор не попадают, чтобы их
     * отклонил [EventFactory] как неизвестные.
     */
    private fun operationFactory(
        accountIds: List<UUID>,
        categoryIds: List<UUID>,
        previous: UUID? = null,
    ): EventFactory {
        val accounts = accountIds.distinct().mapNotNull { id ->
            val row = dao.account(book, id)?.takeIf { !it.revision.deleted } ?: return@mapNotNull null
            val retained = row.archived && previous != null && dao.cash(book, previous).any { it.accountId == id }
            LedgerAccount(row.id, book, row.currency, row.archived && !retained)
        }
        val categories = categoryIds.distinct().mapNotNull { id ->
            val row = dao.category(book, id)?.takeIf { !it.revision.deleted } ?: return@mapNotNull null
            val retained = row.archived && previous != null && dao.allocation(book, previous).any { it.categoryId == id }
            LedgerCategory(row.id, book, row.direction, row.role, row.archived && !retained)
        }
        return EventFactory(book, accounts, categories)
    }

    /** Существующее событие для правки: id и тип менять нельзя, удалённое можно вернуть правкой. */
    private fun operationPrevious(id: UUID?, type: EventType): EventRow? {
        if (id == null) return null
        val row = requireNotNull(dao.event(book, id)) { "Event not found" }
        require(row.type == type) { "Event type is immutable" }
        return row
    }

    /** Заголовок команды: дата — начало локального дня, версия при правке строго растёт. */
    private fun operationHeader(
        id: UUID,
        previous: EventRow?,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
    ): EventHeader {
        val createdAt = previous?.revision?.createdAt ?: time
        val createdBy = previous?.revision?.createdBy ?: user
        val updatedAt = previous?.let { maxOf(time, Math.addExact(it.revision.updatedAt, 1L)) } ?: time
        return EventHeader(
            ledgerId = book,
            date = date.atStartOfDay(ZoneId.systemDefault()).toInstant(),
            createdAt = Instant.ofEpochMilli(createdAt),
            createdBy = createdBy,
            note = note,
            id = id,
            updatedAt = Instant.ofEpochMilli(updatedAt),
            updatedBy = user,
            deleted = false,
        )
    }

    suspend fun save(event: FinancialEvent, group: UUID? = null) = db.withTransaction {
        writable()
        replace(event, group)
    }

    /**
     * Сохраняет доход обычной операции. При `id == null` создаётся новое событие,
     * иначе редактируется существующий доход с тем же id.
     */
    suspend fun saveIncome(
        id: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        categoryId: UUID,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
    ): UUID = db.withTransaction {
        writable()
        val eventId = id ?: UUID.randomUUID()
        val previous = operationPrevious(id, EventType.INCOME)
        val factory = operationFactory(listOf(accountId), listOf(categoryId), previous = id)
        val event = factory.income(operationHeader(eventId, previous, date, note, user, time), accountId, amount, categoryId)
        replace(event, null)
        eventId
    }

    /**
     * Сохраняет расход обычной операции с распределением по категориям.
     * При `id == null` создаётся новое событие, иначе редактируется существующий расход.
     */
    suspend fun saveExpense(
        id: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        parts: List<AllocationPart>,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
    ): UUID = db.withTransaction {
        writable()
        val eventId = id ?: UUID.randomUUID()
        val previous = operationPrevious(id, EventType.EXPENSE)
        val factory = operationFactory(listOf(accountId), parts.map { it.categoryId }, previous = id)
        val event = factory.expense(operationHeader(eventId, previous, date, note, user, time), accountId, amount, parts)
        replace(event, null)
        eventId
    }

    /**
     * Сохраняет перевод между счетами одной книги. Точные суммы сторон и комиссии
     * задаются [Exchange]; при `id == null` создаётся одно новое событие.
     */
    suspend fun saveTransfer(
        id: UUID?,
        sourceAccountId: UUID,
        targetAccountId: UUID,
        exchange: Exchange,
        sourceFee: LedgerMoney,
        targetFee: LedgerMoney,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
    ): UUID = db.withTransaction {
        writable()
        val eventId = id ?: UUID.randomUUID()
        val previous = operationPrevious(id, EventType.TRANSFER)
        // Комиссия перевода находится по роли системной категории, а не по названию.
        val feeCategories = dao.categories(book).filter { it.role == CategoryRole.TRANSFER_FEE }.map { it.id }
        val factory = operationFactory(listOf(sourceAccountId, targetAccountId), feeCategories, previous = id)
        val event = factory.transfer(
            operationHeader(eventId, previous, date, note, user, time),
            sourceAccountId,
            targetAccountId,
            exchange,
            sourceFee,
            targetFee,
        )
        replace(event, null)
        eventId
    }

    /**
     * Мягко удаляет обычную операцию или перевод: движения и распределения
     * остаются на месте, меняется только заголовок события. Повторное удаление
     * ничего не делает и не сдвигает версию.
     */
    suspend fun deleteOperation(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.event(book, id)) { "Event not found" }
        require(row.type in OPERATION_TYPES) { "Event is not an operation" }
        if (row.revision.deleted) return@withTransaction
        dao.put(row.copy(revision = nextRevision(row.revision, user, time, deleted = true)))
    }

    /** Первое событие и новые справочники становятся видны вместе. */
    suspend fun createDebt(debt: DebtRow, opening: FinancialEvent, party: PartyRow? = null) = db.withTransaction {
        writable()
        require(debt.book == book && !debt.revision.deleted && dao.debt(book, debt.id) == null)
        require(opening.type in setOf(EventType.DEBT_OPENING, EventType.DEBT_LEND, EventType.DEBT_BORROW))
        require(opening.debtMovements.single().debtId == debt.id && !opening.header.deleted)
        require(dao.event(book, opening.header.id) == null)
        val group = UUID.randomUUID()
        if (party != null) {
            require(party.book == book && party.id == debt.partyId && dao.party(book, party.id) == null)
            dao.put(party.copy(revision = party.revision.copy(changeGroupId = group, pendingSync = true)))
        }
        val owner = requireNotNull(dao.party(book, debt.partyId))
        require(!owner.archived && !owner.revision.deleted)
        dao.put(debt.copy(revision = debt.revision.copy(changeGroupId = group, pendingSync = true)))
        replace(opening, group)
    }

    suspend fun removeDebt(removal: DebtRemoval, time: Long, user: String) = db.withTransaction {
        writable()
        require(removal.debt.ledgerId == book && removal.debt.deleted)
        val previous = requireNotNull(dao.debt(book, removal.debt.id))
        val group = UUID.randomUUID()
        require(dao.claimEvents(book, previous.id).toSet() == removal.changes.map { it.header.id }.toSet())
        removal.changes.forEach {
            require(it.header.deleted || it.debtMovements.none { row -> row.debtId == previous.id })
            replace(it, group, historical = true)
        }
        val revision = previous.revision.copy(
            updatedAt = maxOf(time, Math.addExact(previous.revision.updatedAt, 1L)),
            updatedBy = user,
            deleted = true,
            pendingSync = true,
            mutationId = UUID.randomUUID(),
            changeGroupId = group,
            syncedSeconds = null,
            syncedNanos = null,
        )
        dao.put(previous.copy(revision = revision))
    }

    private fun replace(event: FinancialEvent, group: UUID?, historical: Boolean = false) {
        val h = event.header
        require(h.ledgerId == book)
        val cash = event.accountMovements
        val parts = event.categoryAllocations
        val claims = event.debtMovements
        val history = historical || h.deleted
        factory(cash, parts, claims, history, h.id).validate(event, history)
        if (event.type == EventType.OPENING_BALANCE && !h.deleted) {
            val old = dao.opening(book, cash.single().accountId)
            require(old == null || old == h.id)
        }
        val previous = dao.event(book, h.id)?.revision
        val updated = maxOf(h.updatedAt.toEpochMilli(), previous?.let { Math.addExact(it.updatedAt, 1L) } ?: Long.MIN_VALUE)
        val pendingGroup = previous?.takeIf { it.pendingSync }?.changeGroupId
        val revision = Revision(h.createdAt.toEpochMilli(), h.createdBy, updated, h.updatedBy, h.deleted, changeGroupId = group ?: pendingGroup)
        dao.put(EventRow(book, h.id, revision, event.type, h.date.toEpochMilli(), h.note))
        dao.clearCash(book, h.id)
        dao.clearClaim(book, h.id)
        dao.clearAllocation(book, h.id)
        dao.insertCash(cash.map { CashRow(book, it.id, h.id, it.accountId, it.amount.amountMinor, it.amount.currencyCode) })
        dao.insertClaim(claims.map { ClaimRow(book, it.id, h.id, it.debtId, it.amount.amountMinor, it.amount.currencyCode) })
        dao.insertAllocation(
            parts.map {
                AllocationRow(book, it.id, h.id, it.categoryId, it.amount.amountMinor, it.amount.currencyCode, it.direction, it.role)
            },
        )
    }

    suspend fun read(id: UUID): FinancialEvent? = db.withTransaction {
        val event = dao.event(book, id) ?: return@withTransaction null
        val v = event.revision
        val header = EventHeader(
            book, Instant.ofEpochMilli(event.date), Instant.ofEpochMilli(v.createdAt), v.createdBy, event.note,
            id, Instant.ofEpochMilli(v.updatedAt), v.updatedBy, v.deleted,
        )
        val cash = dao.cash(book, id).map { AccountMovement(it.accountId, LedgerMoney(it.amount, it.currency), it.id) }
        val parts = dao.allocation(book, id).map {
            CategoryAllocation(it.categoryId, LedgerMoney(it.amount, it.currency), it.direction, it.role, it.id)
        }
        val claims = dao.claim(book, id).map { DebtMovement(it.debtId, LedgerMoney(it.amount, it.currency), it.id) }
        factory(cash, parts, claims, true).restore(header, event.type, cash, parts, claims)
    }

    private companion object {
        val OPERATION_TYPES = setOf(EventType.INCOME, EventType.EXPENSE, EventType.TRANSFER)
    }
}
