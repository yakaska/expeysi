package com.expeysi.app.domain.ledger

import java.time.LocalDate
import java.util.UUID

enum class DebtSide(val sign: Int) { RECEIVABLE(1), PAYABLE(-1) }

data class Debt(
    val id: UUID,
    val ledgerId: UUID,
    val counterpartyId: UUID,
    val currencyCode: String,
    val originalDirection: DebtSide,
    val title: String = "",
    val dueDate: LocalDate? = null,
    val note: String = "",
    val deleted: Boolean = false,
)

data class DebtState(val balance: LedgerMoney, val partial: Boolean, val overdue: Boolean) {
    val closed get() = balance.amountMinor == 0L
    val direction get() = when {
        balance.amountMinor > 0 -> DebtSide.RECEIVABLE
        balance.amountMinor < 0 -> DebtSide.PAYABLE
        else -> null
    }
}

data class DebtShare(val debtId: UUID, val amount: LedgerMoney)

data class DebtRemoval(val debt: Debt, val changes: List<FinancialEvent>)

private fun LedgerMoney.signed(sign: Int): LedgerMoney {
    ensure(amountMinor > 0, LedgerError.INVALID_AMOUNT)
    return if (sign > 0) this else -this
}

private fun LedgerMoney.absolute() = if (amountMinor < 0) -this else this

private val initialTypes = setOf(EventType.DEBT_OPENING, EventType.DEBT_LEND, EventType.DEBT_BORROW)

/** Структура проверяется и для истории. Доступный остаток проверяется только при вводе. */
internal fun FinancialEvent.validateDebtShape(debts: Map<UUID, Debt>, ids: MutableSet<UUID>) {
    val rows = debtMovements
    ensure(rows.isNotEmpty() && rows.distinctBy { it.debtId }.size == rows.size, LedgerError.INVALID_SHAPE)
    val refs = rows.map {
        ensure(ids.add(it.id), LedgerError.DUPLICATE_ID)
        val ref = debts[it.debtId] ?: throw LedgerException(LedgerError.UNKNOWN_REFERENCE)
        ensure(ref.ledgerId == header.ledgerId, LedgerError.WRONG_LEDGER)
        ensure(ref.currencyCode == it.amount.currencyCode, LedgerError.CURRENCY_MISMATCH)
        ensure(it.amount.amountMinor != 0L, LedgerError.INVALID_AMOUNT)
        it.amount.absolute()
        ref
    }
    val first = rows.first().amount
    val sign = first.amountMinor.compareTo(0)
    val cash = accountMovements.singleOrNull()?.amount
    val part = categoryAllocations.singleOrNull()
    ensure(accountMovements.size <= 1 && categoryAllocations.size <= 1, LedgerError.INVALID_SHAPE)
    ensure(part == null || part.role == AllocationRole.REGULAR, LedgerError.INVALID_CATEGORY)
    when (type) {
        EventType.DEBT_OFFSET -> {
            ensure(rows.size == 2 && cash == null && part == null, LedgerError.INVALID_SHAPE)
            val second = rows.last().amount
            ensure(second.amountMinor.compareTo(0) == -sign, LedgerError.INVALID_AMOUNT)
            Exchange(first.absolute(), second.absolute())
        }
        EventType.DEBT_WRITE_OFF -> {
            ensure(rows.size == 1 && cash == null && part?.amount == first.absolute(), LedgerError.ALLOCATION_MISMATCH)
            ensure(part?.direction == if (sign < 0) Direction.EXPENSE else Direction.INCOME, LedgerError.INVALID_CATEGORY)
        }
        EventType.DEBT_OPENING -> {
            ensure(rows.size == 1 && cash == null && part == null, LedgerError.INVALID_SHAPE)
            ensure(sign == refs.first().originalDirection.sign, LedgerError.INVALID_AMOUNT)
        }
        EventType.DEBT_BORROW, EventType.DEBT_LEND, EventType.DEBT_REPAYMENT -> {
            if (cash == null) throw LedgerException(LedgerError.INVALID_SHAPE)
            ensure(cash.amountMinor.compareTo(0) == -sign, LedgerError.INVALID_AMOUNT)
            if (type != EventType.DEBT_REPAYMENT) {
                ensure(rows.size == 1 && part == null, LedgerError.INVALID_SHAPE)
                ensure(sign == refs.first().originalDirection.sign && (sign > 0) == (type == EventType.DEBT_LEND), LedgerError.INVALID_AMOUNT)
            }
            ensure(refs.all { it.counterpartyId == refs.first().counterpartyId }, LedgerError.INVALID_SHAPE)
            ensure(rows.all { it.amount.amountMinor.compareTo(0) == sign }, LedgerError.INVALID_AMOUNT)
            ensure(rows.size == 1 || cash.currencyCode == first.currencyCode, LedgerError.CURRENCY_MISMATCH)
            val total = LedgerMoney.sum(first.currencyCode, rows.asSequence().map { it.amount.absolute() })
            if (part != null) {
                ensure(part.direction == if (sign < 0) Direction.INCOME else Direction.EXPENSE, LedgerError.INVALID_CATEGORY)
            }
            val net = if (part == null) cash.absolute() else cash.absolute() - part.amount
            Exchange(net, total)
        }
        else -> throw LedgerException(LedgerError.INVALID_SHAPE)
    }
}

/** Работаем с одним снимком актуальных версий. Изменения возвращаем вызывающему коду целиком. */
class DebtJournal(
    private val factory: EventFactory,
    events: Iterable<FinancialEvent>,
) {
    // Слияние разных версий выполняет синхронизация. Точный повтор не меняет остатки.
    private val active = buildMap<UUID, FinancialEvent> {
        for (event in events) {
            if (event.header.ledgerId != factory.ledgerId) continue
            val old = put(event.header.id, event)
            ensure(old == null || old == event, LedgerError.DUPLICATE_ID)
        }
    }.values.filterNot { it.header.deleted }
    private val history = active.flatMap { event -> event.debtMovements.map { it.debtId to event } }
        .groupBy({ it.first }, { it.second })

    private fun debt(id: UUID) = factory.debtsById[id]?.takeUnless { it.deleted }
        ?: throw LedgerException(LedgerError.UNKNOWN_REFERENCE)

    private fun entries(id: UUID, except: UUID? = null) = history[id].orEmpty().filter { it.header.id != except }

    private fun balance(id: UUID, except: UUID? = null): LedgerMoney =
        LedgerMoney.sum(
            debt(id).currencyCode,
            entries(id, except).asSequence().map { e -> e.debtMovements.single { it.debtId == id }.amount },
        )

    fun state(id: UUID, today: LocalDate): DebtState {
        val ref = debt(id)
        val value = balance(id)
        val originalSide = value.amountMinor.compareTo(0) == ref.originalDirection.sign
        val changed = entries(id).any { it.type !in initialTypes }
        return DebtState(value, originalSide && changed, originalSide && ref.dueDate?.isBefore(today) == true)
    }

    private fun checkedEvent(event: FinancialEvent): FinancialEvent {
        val old = active.find { it.header.id == event.header.id }
        ensure(old == null || old.type == event.type, LedgerError.INVALID_SHAPE)
        val checked = factory.validate(event)
        for (row in checked.debtMovements) {
            val previous = balance(row.debtId, event.header.id)
            val result = previous + row.amount
            result.absolute()
        }
        return checked
    }

    /** Без счёта фиксируется входящий остаток обязательства. Для правки передаётся прежний ID события. */
    fun issue(header: EventHeader, id: UUID, amount: LedgerMoney, payment: AccountMovement? = null): FinancialEvent {
        val ref = debt(id)
        ensure(amount.currencyCode == ref.currencyCode, LedgerError.CURRENCY_MISMATCH)
        val other = entries(id, header.id)
        ensure(other.none { it.type in initialTypes }, LedgerError.DUPLICATE_OPENING)
        val old = active.find { it.header.id == header.id }
        ensure(old == null || old.debtMovements.singleOrNull()?.debtId == id, LedgerError.INVALID_SHAPE)
        val signed = amount.signed(ref.originalDirection.sign)
        val after = balance(id, header.id) + signed
        if (other.isNotEmpty() && old?.debtMovements?.single()?.amount != signed) {
            ensure(after.amountMinor == 0L || after.amountMinor.compareTo(0) == ref.originalDirection.sign, LedgerError.INVALID_AMOUNT)
        }
        val type = when {
            payment == null -> EventType.DEBT_OPENING
            ref.originalDirection == DebtSide.RECEIVABLE -> EventType.DEBT_LEND
            else -> EventType.DEBT_BORROW
        }
        return checkedEvent(FinancialEvent(header, type, listOfNotNull(payment), debtMovements = listOf(DebtMovement(id, signed))))
    }

    fun editDebt(original: Debt, updated: Debt): Debt {
        ensure(original == debt(original.id) && original.id == updated.id && original.ledgerId == updated.ledgerId, LedgerError.WRONG_LEDGER)
        ensure(!updated.deleted, LedgerError.INVALID_SHAPE)
        if (entries(original.id).isNotEmpty()) {
            ensure(original.currencyCode == updated.currencyCode, LedgerError.CURRENCY_MISMATCH)
            ensure(original.originalDirection == updated.originalDirection && original.counterpartyId == updated.counterpartyId, LedgerError.INVALID_SHAPE)
        }
        return updated
    }

    /** Остаток сверх всех выбранных позиций меняет знак последнего обязательства. */
    fun oldestFirst(ids: Collection<UUID>, amount: LedgerMoney, except: UUID? = null): List<DebtShare> {
        ensure(ids.isNotEmpty() && ids.distinct().size == ids.size, LedgerError.INVALID_SHAPE)
        val first = debt(ids.first())
        val sign = balance(first.id, except).amountMinor.compareTo(0)
        ensure(sign != 0 && amount.amountMinor > 0, LedgerError.INVALID_AMOUNT)
        val ordered = ids.map { id ->
            val ref = debt(id)
            ensure(ref.counterpartyId == first.counterpartyId && ref.currencyCode == amount.currencyCode, LedgerError.INVALID_SHAPE)
            ensure(balance(id, except).amountMinor.compareTo(0) == sign, LedgerError.INVALID_AMOUNT)
            val opening = entries(id, except).singleOrNull { it.type in initialTypes } ?: throw LedgerException(LedgerError.INVALID_SHAPE)
            id to opening.header.date
        }.sortedWith(compareBy({ it.second }, { it.first }))
        var left = amount
        return buildList {
            for ((id, _) in ordered) {
                if (left.amountMinor == 0L) break
                val portion = if (id == ordered.last().first) left else minOf(left, balance(id, except).absolute(), compareBy { it.amountMinor })
                add(DebtShare(id, portion))
                left -= portion
            }
        }
    }

    fun repay(
        header: EventHeader,
        accountId: UUID,
        payment: LedgerMoney,
        shares: List<DebtShare>,
        surplus: AllocationPart? = null,
    ): FinancialEvent {
        val first = shares.firstOrNull() ?: throw LedgerException(LedgerError.INVALID_SHAPE)
        val sign = balance(first.debtId, header.id).amountMinor.compareTo(0)
        ensure(sign != 0, LedgerError.INVALID_AMOUNT)
        val rows = shares.map {
            val current = balance(it.debtId, header.id)
            ensure(current.amountMinor.compareTo(0) == sign, LedgerError.INVALID_AMOUNT)
            if (surplus != null) ensure(it.amount == current.absolute(), LedgerError.INVALID_AMOUNT)
            DebtMovement(it.debtId, it.amount.signed(-sign))
        }
        val part = surplus?.let {
            CategoryAllocation(it.categoryId, it.amount, if (sign > 0) Direction.INCOME else Direction.EXPENSE)
        }
        val cash = AccountMovement(accountId, payment.signed(sign))
        return checkedEvent(FinancialEvent(header, EventType.DEBT_REPAYMENT, listOf(cash), listOfNotNull(part), rows))
    }

    private fun reduce(share: DebtShare, eventId: UUID): DebtMovement {
        val value = balance(share.debtId, eventId)
        ensure(share.amount.amountMinor <= value.absolute().amountMinor, LedgerError.INVALID_AMOUNT)
        return DebtMovement(share.debtId, share.amount.signed(-value.amountMinor.compareTo(0)))
    }

    fun offset(header: EventHeader, first: DebtShare, second: DebtShare): FinancialEvent =
        checkedEvent(
            FinancialEvent(header, EventType.DEBT_OFFSET, emptyList(), debtMovements = listOf(reduce(first, header.id), reduce(second, header.id))),
        )

    fun writeOff(header: EventHeader, share: DebtShare, categoryId: UUID? = null): FinancialEvent {
        val row = reduce(share, header.id)
        val expense = row.amount.amountMinor < 0
        val role = if (expense) CategoryRole.DEBT_WRITE_OFF_EXPENSE else CategoryRole.DEBT_WRITE_OFF_INCOME
        val category = categoryId ?: factory.categoriesById.values.singleOrNull { it.role == role }?.id
            ?: throw LedgerException(LedgerError.INVALID_CATEGORY)
        val part = CategoryAllocation(category, share.amount, if (expense) Direction.EXPENSE else Direction.INCOME)
        return checkedEvent(FinancialEvent(header, EventType.DEBT_WRITE_OFF, emptyList(), listOf(part), listOf(row)))
    }

    /** Старые версии нужны для синхронизации. Независимые доли сохраняют ID и дату платежа. */
    fun remove(id: UUID, version: EventHeader): DebtRemoval {
        ensure(version.ledgerId == factory.ledgerId, LedgerError.WRONG_LEDGER)
        val changes = entries(id).map { event ->
            val header = event.header.copy(updatedAt = version.updatedAt, updatedBy = version.updatedBy)
            val remaining = event.debtMovements.filterNot { it.debtId == id }
            if (event.type != EventType.DEBT_REPAYMENT || (remaining.isEmpty() && event.categoryAllocations.isEmpty())) {
                event.copy(header = header.copy(deleted = true))
            } else {
                val cash = event.accountMovements.single()
                val excess = event.categoryAllocations.singleOrNull()
                val changed = if (remaining.isEmpty()) {
                    val amount = requireNotNull(excess).amount.signed(cash.amount.amountMinor.compareTo(0))
                    val type = if (amount.amountMinor > 0) EventType.INCOME else EventType.EXPENSE
                    event.copy(header = header, type = type, accountMovements = listOf(cash.copy(amount = amount)), debtMovements = emptyList())
                } else {
                    val amount = cash.amount + event.debtMovements.single { it.debtId == id }.amount
                    event.copy(header = header, accountMovements = listOf(cash.copy(amount = amount)), debtMovements = remaining)
                }
                factory.validate(changed, historical = true)
            }
        }
        return DebtRemoval(debt(id).copy(deleted = true), changes)
    }
}
