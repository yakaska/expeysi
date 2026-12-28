package com.expeysi.app.data.ledger

import androidx.room.withTransaction
import com.expeysi.core.ledger.AccountMovement
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.CategoryAllocation
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Debt
import com.expeysi.core.ledger.DebtJournal
import com.expeysi.core.ledger.DebtMovement
import com.expeysi.core.ledger.DebtRemoval
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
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

/** События, которые создают обязательство; остальные долговые события меняют остаток. */
private val INITIAL_DEBT_TYPES = setOf(EventType.DEBT_OPENING, EventType.DEBT_LEND, EventType.DEBT_BORROW)

/** Все события с движениями долга: в каталоге UI они показываются отдельно от операций. */
internal val DEBT_EVENT_TYPES = setOf(
    EventType.DEBT_OPENING,
    EventType.DEBT_LEND,
    EventType.DEBT_BORROW,
    EventType.DEBT_REPAYMENT,
    EventType.DEBT_OFFSET,
    EventType.DEBT_WRITE_OFF,
)

/** Строка долга в доменном виде; удалённые строки остаются для истории и синхронизации. */
internal fun DebtRow.toDebt(book: UUID) = Debt(
    id = id,
    ledgerId = book,
    counterpartyId = partyId,
    currencyCode = currency,
    originalDirection = side,
    title = title,
    dueDate = dueDay?.let(LocalDate::ofEpochDay),
    note = note,
    deleted = revision.deleted,
)

/**
 * Строит состояние обязательств для интерфейса. Остатки и статусы считает то же
 * ядро, что и команды: [DebtJournal] по неудалённым событиям и активным долгам.
 * Дата начального события нужна UI для сортировки oldest-first.
 */
internal fun debtSummaries(
    book: UUID,
    events: List<FinancialEvent>,
    debts: List<DebtRow>,
    today: LocalDate,
): List<DebtSummary> {
    val active = debts.filter { !it.revision.deleted }
    val journal = DebtJournal(EventFactory(book, emptyList(), emptyList(), debts = active.map { it.toDebt(book) }), events)
    val openings = events.asSequence()
        .filter { it.type in INITIAL_DEBT_TYPES }
        .flatMap { event -> event.debtMovements.asSequence().map { it.debtId to event.header.date.toEpochMilli() } }
        .toMap()
    return active.map { row ->
        val state = journal.state(row.id, today)
        DebtSummary(
            id = row.id,
            partyId = row.partyId,
            currency = row.currency,
            originalSide = row.side,
            title = row.title,
            dueDate = row.dueDay,
            note = row.note,
            balanceMinor = state.balance.amountMinor,
            partial = state.partial,
            overdue = state.overdue,
            closed = state.closed,
            currentSide = state.direction,
            openingDate = openings[row.id],
        )
    }.sortedWith(compareBy({ it.openingDate ?: Long.MAX_VALUE }, { it.id }))
}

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

    /** Новый контрагент книги; одинаковые имена разрешены, тип и заметка произвольны. */
    suspend fun createParty(
        id: UUID,
        name: String,
        type: String,
        note: String,
        user: String,
        time: Long,
    ) = db.withTransaction {
        writable()
        require(name.isNotBlank() && user.isNotBlank() && dao.party(book, id) == null)
        dao.put(PartyRow(book, id, Revision(time, user), name, type, note))
    }

    /** Правка активного контрагента; архивный и удалённый не редактируются. */
    suspend fun updateParty(
        id: UUID,
        name: String,
        type: String,
        note: String,
        user: String,
        time: Long,
    ) = db.withTransaction {
        writable()
        require(name.isNotBlank() && user.isNotBlank())
        val row = requireNotNull(dao.party(book, id)) { "Party not found" }
        require(allowed(member(user), Action.WRITE, row.archived, row.revision.deleted)) { "Party is archived or deleted" }
        dao.put(row.copy(name = name, type = type, note = note, revision = nextRevision(row.revision, user, time)))
    }

    /**
     * Архив скрывает контрагента из нового выбора, сохраняя историю. Открытый
     * (ненулевой) остаток любого обязательства сначала нужно закрыть; два
     * противоположных долга с общим нулём всё ещё считаются открытыми.
     */
    suspend fun archiveParty(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.party(book, id)) { "Party not found" }
        require(allowed(member(user), Action.ARCHIVE, row.archived, row.revision.deleted)) { "Party cannot be archived" }
        require(dao.debts(book, id).none { dao.outstanding(book, it.id) != 0L }) { "Party has an open debt" }
        dao.put(row.copy(archived = true, revision = nextRevision(row.revision, user, time)))
    }

    suspend fun restoreArchivedParty(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.party(book, id)) { "Party not found" }
        require(!row.revision.deleted && allowed(member(user), Action.RESTORE, row.archived, row.revision.deleted)) {
            "Party is not archived"
        }
        dao.put(row.copy(archived = false, revision = nextRevision(row.revision, user, time)))
    }

    /**
     * Удаление без обязательств и событий. Закрытые долги — уже история: их можно
     * только архивировать. Мягко удалённые долги и события не блокируют удаление,
     * как и у счетов с категориями; их строки остаются для синхронизации.
     */
    suspend fun deleteParty(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.party(book, id)) { "Party not found" }
        require(allowed(member(user), Action.DELETE, row.archived, row.revision.deleted)) { "Party cannot be deleted" }
        require(dao.debts(book, id).isEmpty() && !dao.partyHasEvents(book, id)) { "Party has debts or events" }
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

    /** Заголовок команды: дата и время в локальном часовом поясе, версия при правке строго растёт. */
    private fun operationHeader(
        id: UUID,
        previous: EventRow?,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): EventHeader {
        val createdAt = previous?.revision?.createdAt ?: time
        val createdBy = previous?.revision?.createdBy ?: user
        val updatedAt = previous?.let { maxOf(time, Math.addExact(it.revision.updatedAt, 1L)) } ?: time
        return EventHeader(
            ledgerId = book,
            date = date.atTime(clock).atZone(ZoneId.systemDefault()).toInstant(),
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
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = db.withTransaction {
        writable()
        val eventId = id ?: UUID.randomUUID()
        val previous = operationPrevious(id, EventType.INCOME)
        val factory = operationFactory(listOf(accountId), listOf(categoryId), previous = id)
        val event = factory.income(operationHeader(eventId, previous, date, note, user, time, clock), accountId, amount, categoryId)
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
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = db.withTransaction {
        writable()
        val eventId = id ?: UUID.randomUUID()
        val previous = operationPrevious(id, EventType.EXPENSE)
        val factory = operationFactory(listOf(accountId), parts.map { it.categoryId }, previous = id)
        val event = factory.expense(operationHeader(eventId, previous, date, note, user, time, clock), accountId, amount, parts)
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
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = db.withTransaction {
        writable()
        val eventId = id ?: UUID.randomUUID()
        val previous = operationPrevious(id, EventType.TRANSFER)
        // Комиссия перевода находится по роли системной категории, а не по названию.
        val feeCategories = dao.categories(book).filter { it.role == CategoryRole.TRANSFER_FEE }.map { it.id }
        val factory = operationFactory(listOf(sourceAccountId, targetAccountId), feeCategories, previous = id)
        val event = factory.transfer(
            operationHeader(eventId, previous, date, note, user, time, clock),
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

    /**
     * Новое обязательство и его начальное событие. Контрагент либо уже существует
     * в книге ([partyId]), либо создаётся вместе с долгом ([newParty]): тогда
     * контрагент, долг и начальное событие уходят одной группой синхронизации.
     *
     * Без счёта фиксируется [DEBT_OPENING] (входящий остаток, деньги не движутся).
     * Со счётом это выдача [DEBT_LEND] для RECEIVABLE (деньги уходят, знак платежа
     * отрицательный) или получение [DEBT_BORROW] для PAYABLE (деньги приходят).
     * Суммы, валюты, ссылки и знаки проверяет [DebtJournal.issue].
     */
    suspend fun createDebt(
        partyId: UUID?,
        newParty: NewParty?,
        currency: String,
        originalSide: DebtSide,
        title: String,
        dueDate: LocalDate?,
        note: String,
        openingAmount: LedgerMoney,
        accountId: UUID?,
        paymentAmount: LedgerMoney?,
        date: LocalDate,
        user: String,
        time: Long,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): CreatedDebt = db.withTransaction {
        writable()
        require(user.isNotBlank())
        require((partyId == null) != (newParty == null)) { "Specify either a party or a new party" }
        require((accountId == null) == (paymentAmount == null)) { "Payment and account are set together" }
        if (newParty != null) require(newParty.name.isNotBlank())
        val debtId = UUID.randomUUID()
        val ownerId = partyId ?: UUID.randomUUID()
        if (partyId != null) {
            val owner = requireNotNull(dao.party(book, partyId)) { "Party not found" }
            require(!owner.archived && !owner.revision.deleted) { "Party is archived or deleted" }
        }
        val debt = Debt(debtId, book, ownerId, currency, originalSide, title, dueDate, note)
        val accounts = accountId?.let { accountsSnapshot(previous = null).filter { row -> row.id == it } } ?: emptyList()
        val journal = DebtJournal(EventFactory(book, accounts, emptyList(), debts = listOf(debt)), emptyList())
        val payment = if (accountId != null && paymentAmount != null) {
            AccountMovement(accountId, if (originalSide == DebtSide.RECEIVABLE) -paymentAmount else paymentAmount)
        } else {
            null
        }
        val opening = journal.issue(operationHeader(UUID.randomUUID(), null, date, note, user, time, clock), debtId, openingAmount, payment)
        val party = newParty?.let { PartyRow(book, ownerId, Revision(time, user), it.name, it.type, it.note) }
        val row = DebtRow(book, debtId, Revision(time, user), ownerId, currency, originalSide, title, dueDate?.toEpochDay(), note)
        createDebt(row, opening, party)
        CreatedDebt(debtId, ownerId)
    }

    /** Меняет только заголовок обязательства: название, срок и заметку. */
    suspend fun updateDebt(
        debtId: UUID,
        title: String,
        dueDate: LocalDate?,
        note: String,
        user: String,
        time: Long,
    ) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.debt(book, debtId)) { "Debt not found" }
        require(!row.revision.deleted) { "Debt is removed" }
        val original = row.toDebt(book)
        val edited = debtJournal(setOf(debtId)).editDebt(original, original.copy(title = title, dueDate = dueDate, note = note))
        dao.put(
            row.copy(
                title = edited.title,
                dueDay = edited.dueDate?.toEpochDay(),
                note = edited.note,
                revision = nextRevision(row.revision, user, time),
            ),
        )
    }

    /**
     * Правка начального события долга: сумма, платёж, дата и заметка. Тип, счёт
     * платежа и его наличие задаёт [DebtJournal.issue]; смена направления, валюты
     * или отказ от платежа при зависимых событиях отклоняются ядром (D09).
     */
    suspend fun editDebtIssue(
        debtId: UUID,
        eventId: UUID,
        amount: LedgerMoney,
        accountId: UUID?,
        paymentAmount: LedgerMoney?,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
        editedClock: java.time.LocalTime? = null,
        title: String? = null,
        dueDate: LocalDate? = null,
    ) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        require((accountId == null) == (paymentAmount == null)) { "Payment and account are set together" }
        val debt = requireNotNull(dao.debt(book, debtId)) { "Debt not found" }
        require(!debt.revision.deleted) { "Debt is removed" }
        val previous = requireNotNull(dao.event(book, eventId)) { "Event not found" }
        require(!previous.revision.deleted && previous.type in INITIAL_DEBT_TYPES) { "Only the initial event can be edited here" }
        require(dao.claim(book, eventId).singleOrNull()?.debtId == debtId) { "Event does not belong to the debt" }
        val journal = debtJournal(setOf(debtId), previous = eventId)
        val payment = if (accountId != null && paymentAmount != null) {
            AccountMovement(accountId, if (debt.side == DebtSide.RECEIVABLE) -paymentAmount else paymentAmount)
        } else {
            null
        }
        val clock = editedClock ?: Instant.ofEpochMilli(previous.date).atZone(ZoneId.systemDefault()).toLocalTime()
        val header = operationHeader(eventId, previous, date, note, user, time, clock)
        replace(journal.issue(header, debtId, amount, payment), null)
        if (title != null) updateDebt(debtId, title, dueDate, note, user, time)
    }

    /**
     * Создаёт или правит погашение. [payment] — положительная сумма в валюте счёта;
     * знак движения денег определяет текущее направление долга. Доли [shares] уже
     * распределены вызывающим кодом (UI использует oldest-first), переплата без
     * [surplus] становится встречным остатком, с [surplus] — доходом или расходом.
     */
    suspend fun saveRepayment(
        eventId: UUID?,
        accountId: UUID,
        payment: LedgerMoney,
        shares: List<DebtShare>,
        surplus: AllocationPart?,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val id = eventId ?: UUID.randomUUID()
        val previous = operationPrevious(eventId, EventType.DEBT_REPAYMENT)
        val journal = debtJournal(shares.mapTo(linkedSetOf()) { it.debtId }, previous = id)
        val header = operationHeader(id, previous, date, note, user, time, clock)
        replace(journal.repay(header, accountId, payment, shares, surplus), null)
        id
    }

    /**
     * Создаёт или правит списание. Без [categoryId] ядро выбирает системную
     * категорию по роли (расход при списании требования, доход при прощении долга);
     * с ним — выбранную активную категорию нужного направления.
     */
    suspend fun saveWriteOff(
        eventId: UUID?,
        debtId: UUID,
        amount: LedgerMoney,
        categoryId: UUID?,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val id = eventId ?: UUID.randomUUID()
        val previous = operationPrevious(eventId, EventType.DEBT_WRITE_OFF)
        val journal = debtJournal(setOf(debtId), previous = id)
        val header = operationHeader(id, previous, date, note, user, time, clock)
        replace(journal.writeOff(header, DebtShare(debtId, amount), categoryId), null)
        id
    }

    /**
     * Создаёт или правит взаимозачёт двух встречных обязательств. Контрагенты и
     * валюты могут различаться; обе стороны уменьшаются по модулю, деньги и
     * распределения не двигаются. Превышение или несовпадение сумм отклоняет ядро.
     */
    suspend fun saveOffset(
        eventId: UUID?,
        firstDebtId: UUID,
        firstAmount: LedgerMoney,
        secondDebtId: UUID,
        secondAmount: LedgerMoney,
        date: LocalDate,
        note: String,
        user: String,
        time: Long,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val id = eventId ?: UUID.randomUUID()
        val previous = operationPrevious(eventId, EventType.DEBT_OFFSET)
        val journal = debtJournal(linkedSetOf(firstDebtId, secondDebtId), previous = id)
        val header = operationHeader(id, previous, date, note, user, time, clock)
        replace(journal.offset(header, DebtShare(firstDebtId, firstAmount), DebtShare(secondDebtId, secondAmount)), null)
        id
    }

    /**
     * Мягко отменяет отдельное погашение, списание или зачёт. Дочерние строки
     * остаются на месте, а повторная отмена ничего не меняет. Начальные события
     * так отменить нельзя: для них есть полная отмена долга [removeDebt].
     */
    suspend fun deleteDebtEvent(id: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.event(book, id)) { "Event not found" }
        require(row.type in DEBT_SETTLEMENT_TYPES) { "Event cannot be deleted separately" }
        if (row.revision.deleted) return@withTransaction
        dao.put(row.copy(revision = nextRevision(row.revision, user, time, deleted = true)))
    }

    /**
     * Полная отмена долга: [DebtJournal.remove] готовит все изменения зависимых
     * событий (общий платёж теряет только долю долга, выбранный доход или расход
     * переплаты остаётся обычным событием), а [removeDebt] записывает их одной
     * группой. Повторная отмена уже удалённого долга ничего не меняет.
     */
    suspend fun removeDebt(debtId: UUID, user: String, time: Long) = db.withTransaction {
        writable()
        require(user.isNotBlank())
        val row = requireNotNull(dao.debt(book, debtId)) { "Debt not found" }
        if (row.revision.deleted) return@withTransaction
        val version = EventHeader(
            ledgerId = book,
            date = Instant.EPOCH,
            createdAt = Instant.EPOCH,
            createdBy = user,
            updatedAt = Instant.ofEpochMilli(time),
            updatedBy = user,
        )
        removeDebt(debtJournal(setOf(debtId)).remove(debtId, version), time, user)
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

    /** Снимок счетов книги; архивные допустимы только как уже выбранные в правке. */
    private fun accountsSnapshot(previous: UUID?): List<LedgerAccount> = dao.accounts(book).map { row ->
        val retained = row.archived && previous != null && dao.cash(book, previous).any { it.accountId == row.id }
        LedgerAccount(row.id, book, row.currency, row.archived && !retained)
    }

    /** Снимок категорий книги; системные роли нужны ядру для списания по умолчанию. */
    private fun categoriesSnapshot(previous: UUID?): List<LedgerCategory> = dao.categories(book).map { row ->
        val retained = row.archived && previous != null && dao.allocation(book, previous).any { it.categoryId == row.id }
        LedgerCategory(row.id, book, row.direction, row.role, row.archived && !retained)
    }

    /**
     * Журнал долгов по актуальным событиям перечисленных обязательств. Ядро
     * считает остатки только по переданным событиям, поэтому в журнал попадает
     * объединение всех активных событий затронутых долгов. Правка исключает
     * свою прежнюю версию по id заголовка.
     */
    private fun debtJournal(debtIds: Set<UUID>, previous: UUID? = null): DebtJournal {
        val eventIds = linkedSetOf<UUID>()
        debtIds.forEach { eventIds += dao.claimEvents(book, it) }
        val events = eventIds.mapNotNull { load(it) }
        val debts = dao.debtRows(book).map { it.toDebt(book) }
        return DebtJournal(EventFactory(book, accountsSnapshot(previous), categoriesSnapshot(previous), debts = debts), events)
    }

    internal fun load(id: UUID): FinancialEvent? {
        val event = dao.event(book, id) ?: return null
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
        return factory(cash, parts, claims, true).restore(header, event.type, cash, parts, claims)
    }

    suspend fun read(id: UUID): FinancialEvent? = db.withTransaction { load(id) }

    private companion object {
        val OPERATION_TYPES = setOf(EventType.INCOME, EventType.EXPENSE, EventType.TRANSFER)
        val DEBT_SETTLEMENT_TYPES = setOf(EventType.DEBT_REPAYMENT, EventType.DEBT_WRITE_OFF, EventType.DEBT_OFFSET)
    }
}
