package com.expeysi.app.domain.ledger

import java.time.Instant
import java.util.UUID

enum class EventType { OPENING_BALANCE, INCOME, EXPENSE, TRANSFER, DEBT_OPENING, DEBT_LEND, DEBT_BORROW, DEBT_REPAYMENT, DEBT_OFFSET, DEBT_WRITE_OFF }

enum class Direction { INCOME, EXPENSE }

enum class AllocationRole { REGULAR, SOURCE_FEE, TARGET_FEE }

enum class CategoryRole { NONE, TRANSFER_FEE, DEBT_WRITE_OFF_EXPENSE, DEBT_WRITE_OFF_INCOME }

data class LedgerAccount(
    val id: UUID,
    val ledgerId: UUID,
    val currencyCode: String,
    val archived: Boolean = false,
)

data class LedgerCategory(
    val id: UUID,
    val ledgerId: UUID,
    val direction: Direction,
    val role: CategoryRole = CategoryRole.NONE,
    val archived: Boolean = false,
)

data class EventHeader(
    val ledgerId: UUID,
    val date: Instant,
    val createdAt: Instant,
    val createdBy: String,
    val note: String = "",
    val id: UUID = UUID.randomUUID(),
    val updatedAt: Instant = createdAt,
    val updatedBy: String = createdBy,
    val deleted: Boolean = false,
)

data class AccountMovement(val accountId: UUID, val amount: LedgerMoney, val id: UUID = UUID.randomUUID())

data class DebtMovement(val debtId: UUID, val amount: LedgerMoney, val id: UUID = UUID.randomUUID())

data class CategoryAllocation(
    val categoryId: UUID,
    val amount: LedgerMoney,
    val direction: Direction,
    val role: AllocationRole = AllocationRole.REGULAR,
    val id: UUID = UUID.randomUUID(),
)

@ConsistentCopyVisibility
data class FinancialEvent internal constructor(
    val header: EventHeader,
    val type: EventType,
    val accountMovements: List<AccountMovement>,
    val categoryAllocations: List<CategoryAllocation> = emptyList(),
    val debtMovements: List<DebtMovement> = emptyList(),
) {
    /** Восстанавливаем исходные суммы из движений, сохраняя обе комиссии в их валютах. */
    fun exchange(): Exchange {
        ensure(type == EventType.TRANSFER && accountMovements.size == 2, LedgerError.INVALID_SHAPE)
        val debit = accountMovements.singleOrNull { it.amount.amountMinor < 0 }
            ?: throw LedgerException(LedgerError.INVALID_SHAPE)
        val credit = accountMovements.singleOrNull { it.amount.amountMinor > 0 }
            ?: throw LedgerException(LedgerError.INVALID_SHAPE)
        ensure(debit.accountId != credit.accountId, LedgerError.SAME_ACCOUNT)
        var source = -debit.amount
        var target = credit.amount
        val roles = mutableSetOf<AllocationRole>()
        for (fee in categoryAllocations) {
            ensure(roles.add(fee.role) && fee.amount.amountMinor > 0, LedgerError.INVALID_FEE)
            when (fee.role) {
                AllocationRole.SOURCE_FEE -> source -= fee.amount
                AllocationRole.TARGET_FEE -> target += fee.amount
                AllocationRole.REGULAR -> throw LedgerException(LedgerError.INVALID_FEE)
            }
        }
        ensure(source.amountMinor > 0, LedgerError.INVALID_FEE)
        return Exchange(source, target)
    }
}

/** Все сохранённые движения сразу влияют на остатки. Интервал задаётся только для явного среза. */
internal fun Iterable<FinancialEvent>.ledgerEvents(
    ledgerId: UUID,
    from: Instant? = null,
    before: Instant? = null,
): Sequence<FinancialEvent> = asSequence()
    .filter { !it.header.deleted && it.header.ledgerId == ledgerId }
    .filter { from == null || it.header.date >= from }
    .filter { before == null || it.header.date < before }

/** Запросы к уже выбранным актуальным версиям. Для текущего остатка дата сверху не ограничена. */
fun Iterable<FinancialEvent>.accountBalance(
    account: LedgerAccount,
    before: Instant? = null,
): LedgerMoney = LedgerMoney.sum(
    account.currencyCode,
    ledgerEvents(account.ledgerId, before = before)
        .flatMap { it.accountMovements.asSequence() }
        .filter { it.accountId == account.id }
        .map { it.amount },
)

fun Iterable<FinancialEvent>.categoryTotal(
    ledgerId: UUID,
    direction: Direction,
    currencyCode: String,
    from: Instant,
    until: Instant,
): LedgerMoney = LedgerMoney.sum(
    currencyCode,
    ledgerEvents(ledgerId, from, until)
        .flatMap { it.categoryAllocations.asSequence() }
        .filter { it.direction == direction && it.amount.currencyCode == currencyCode }
        .map { it.amount },
)
