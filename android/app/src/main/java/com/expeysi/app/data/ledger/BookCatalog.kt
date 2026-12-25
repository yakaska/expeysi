package com.expeysi.app.data.ledger

import com.expeysi.core.ledger.AccountMovement
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryAllocation
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.FinancialEvent
import java.util.UUID

/** Состояние загрузки области каталога или открытой книги для интерфейса. */
enum class LoadIssue { NO_CONNECTION, ACCESS_DENIED, ERROR }

/** Книга в том виде, в котором её показывает UI; источник — только Room. */
data class BookSummary(
    val id: UUID,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
    val deleted: Boolean,
)

/**
 * Локальный каталог книг семьи. Активная книга и открытая для чтения книга —
 * локальные состояния устройства, они не синхронизируются между участниками.
 */
data class BookCatalog(
    val localReady: Boolean = false,
    val dataBook: UUID? = null,
    val currencies: List<String> = emptyList(),
    val currency: String? = null,
    val active: List<BookSummary> = emptyList(),
    val archived: List<BookSummary> = emptyList(),
    val trash: List<BookSummary> = emptyList(),
    val activeBookId: UUID? = null,
    val readingBookId: UUID? = null,
    val catalogLoaded: Boolean = false,
    val catalogIssue: LoadIssue? = null,
    val bookLoaded: Boolean = false,
    val bookIssue: LoadIssue? = null,
    val accounts: List<AccountSummary> = emptyList(),
    val categories: List<CategorySummary> = emptyList(),
    val operations: List<OperationSummary> = emptyList(),
    val parties: List<PartySummary> = emptyList(),
    val debts: List<DebtSummary> = emptyList(),
    val debtEvents: List<DebtEventSummary> = emptyList(),
)

/** Счёт открытой книги; остаток считается по неудалённым событиям, включая архивные счета. */
data class AccountSummary(
    val id: UUID,
    val name: String,
    val currency: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
    val balanceMinor: Long,
    val used: Boolean,
) {
    val canDelete: Boolean get() = !used && balanceMinor == 0L
}

/** Категория открытой книги; системная роль неизменна и не архивируется. */
data class CategorySummary(
    val id: UUID,
    val name: String,
    val direction: Direction,
    val role: CategoryRole,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
    val used: Boolean,
) {
    val isSystem: Boolean get() = role != CategoryRole.NONE
    val canArchive: Boolean get() = !isSystem && !archived
    val canDelete: Boolean get() = !isSystem && !used
}

/** Движение денег по счёту в сохранённой обычной операции или переводе. */
data class OperationMovement(
    val accountId: UUID,
    val amountMinor: Long,
    val currency: String,
)

/** Распределение обычной операции или комиссия перевода по категории. */
data class OperationAllocation(
    val categoryId: UUID,
    val amountMinor: Long,
    val currency: String,
    val direction: Direction,
    val role: AllocationRole,
)

/**
 * Сохранённая операция в том виде, в котором её показывает UI. Дата — момент
 * операции в epoch millis, как в EventRow.
 */
data class OperationSummary(
    val id: UUID,
    val type: EventType,
    val date: Long,
    val note: String,
    val accountMovements: List<OperationMovement>,
    val categoryAllocations: List<OperationAllocation>,
    val updatedAt: Long,
)

/** Контрагент открытой книги; архивный остаётся в истории и не участвует в новом выборе. */
data class PartySummary(
    val id: UUID,
    val name: String,
    val type: String,
    val note: String,
    val archived: Boolean,
)

/** Вклад одного события в обязательство; знак — изменение требования семьи. */
data class DebtMovementSummary(
    val debtId: UUID,
    val amountMinor: Long,
    val currency: String,
)

/**
 * Сохранённое долговое событие: выдача, получение, погашение, списание или зачёт.
 * Движения счёта и распределения — те же по смыслу, что у обычной операции.
 */
data class DebtEventSummary(
    val id: UUID,
    val type: EventType,
    val date: Long,
    val note: String,
    val accountMovements: List<OperationMovement>,
    val categoryAllocations: List<OperationAllocation>,
    val debtMovements: List<DebtMovementSummary>,
    val updatedAt: Long,
    /** Все счета события для поиска: видимая проекция может быть сужена фильтром счёта. */
    val searchAccountIds: Set<UUID> = accountMovements.mapTo(mutableSetOf()) { it.accountId },
    /** Все категории события для поиска: видимая проекция может быть сужена фильтром категории. */
    val searchCategoryIds: Set<UUID> = categoryAllocations.mapTo(mutableSetOf()) { it.categoryId },
    /** Все распределения события без фильтров — для полной суммы разбиваемой операции. */
    val allCategoryAllocations: List<OperationAllocation> = categoryAllocations,
    /** Все движения денег без фильтров — для направления и сумм перевода в срезе счёта. */
    val allAccountMovements: List<OperationMovement> = accountMovements,
)

/**
 * Обязательство в том виде, в котором его показывает UI. Остаток, направление,
 * частичное погашение, просрочка и закрытие вычисляются по актуальным событиям.
 * Дата начального события — epoch millis для сортировки oldest-first.
 */
data class DebtSummary(
    val id: UUID,
    val partyId: UUID,
    val currency: String,
    val originalSide: DebtSide,
    val title: String,
    val dueDate: Long?,
    val note: String,
    val balanceMinor: Long,
    val partial: Boolean,
    val overdue: Boolean,
    val closed: Boolean,
    val currentSide: DebtSide?,
    val openingDate: Long?,
)

/** Параметры нового контрагента при совместном создании с долгом. */
data class NewParty(val name: String, val type: String, val note: String)

/** Идентификаторы созданной пары «контрагент — обязательство». */
data class CreatedDebt(val debtId: UUID, val partyId: UUID)

internal fun BookRow.summary() = BookSummary(
    id = id,
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    archived = archived,
    deleted = revision.deleted,
)

internal fun AccountWithBalance.summary() = AccountSummary(
    id = account.id,
    name = account.name,
    currency = account.currency,
    iconKey = account.iconKey,
    colorKey = account.colorKey,
    archived = account.archived,
    balanceMinor = balance,
    used = used,
)

internal fun CategoryWithUsage.summary() = CategorySummary(
    id = category.id,
    name = category.name,
    direction = category.direction,
    role = category.role,
    iconKey = category.iconKey,
    colorKey = category.colorKey,
    archived = category.archived,
    used = used,
)

internal fun PartyRow.summary() = PartySummary(
    id = id,
    name = name,
    type = type,
    note = note,
    archived = archived,
)

private fun AccountMovement.summary() = OperationMovement(
    accountId = accountId,
    amountMinor = amount.amountMinor,
    currency = amount.currencyCode,
)

private fun CategoryAllocation.summary() = OperationAllocation(
    categoryId = categoryId,
    amountMinor = amount.amountMinor,
    currency = amount.currencyCode,
    direction = direction,
    role = role,
)

internal fun FinancialEvent.operationSummary() = OperationSummary(
    id = header.id,
    type = type,
    date = header.date.toEpochMilli(),
    note = header.note,
    accountMovements = accountMovements.map { it.summary() },
    categoryAllocations = categoryAllocations.map { it.summary() },
    updatedAt = header.updatedAt.toEpochMilli(),
)

internal fun FinancialEvent.debtEventSummary() = DebtEventSummary(
    id = header.id,
    type = type,
    date = header.date.toEpochMilli(),
    note = header.note,
    accountMovements = accountMovements.map { it.summary() },
    categoryAllocations = categoryAllocations.map { it.summary() },
    debtMovements = debtMovements.map {
        DebtMovementSummary(
            debtId = it.debtId,
            amountMinor = it.amount.amountMinor,
            currency = it.amount.currencyCode,
        )
    },
    updatedAt = header.updatedAt.toEpochMilli(),
)
