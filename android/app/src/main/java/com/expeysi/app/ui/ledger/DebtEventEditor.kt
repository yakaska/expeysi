package com.expeysi.app.ui.ledger

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R
import com.expeysi.app.SessionViewModel
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.UiText
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.util.UUID
import kotlin.math.abs

@Composable
internal fun DebtEventEditor(
    bookId: UUID,
    debt: DebtSummary,
    event: DebtEventSummary,
    debts: List<DebtSummary>,
    accounts: List<AccountSummary>,
    categories: List<CategorySummary>,
    parties: List<PartySummary>,
    viewModel: SessionViewModel,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
) {
    val cash = event.accountMovements.singleOrNull()
    val allocation = event.categoryAllocations.singleOrNull()
    val opening = isInitialDebtEvent(event.type)
    val movements = event.debtMovements.associateBy { it.debtId }
    // Для всех долей общего платежа восстанавливаем остатки без редактируемой версии.
    val available = debts.map { item ->
        val movement = movements[item.id] ?: return@map item
        if (opening) return@map item
        val balance = Math.subtractExact(item.balanceMinor, movement.amountMinor)
        item.copy(
            balanceMinor = balance,
            closed = balance == 0L,
            currentSide = when {
                balance > 0 -> DebtSide.RECEIVABLE
                balance < 0 -> DebtSide.PAYABLE
                else -> null
            },
        )
    }
    val adjustedAccounts = accounts.map {
        if (it.id == cash?.accountId) it.copy(balanceMinor = Math.subtractExact(it.balanceMinor, cash.amountMinor)) else it
    }
    val current = available.first { it.id == debt.id }
    val affected = available.filter { it.id in movements }
    val unavailable = affected.size != movements.size ||
        affected.any { item ->
            parties.none { it.id == item.partyId && !it.archived } ||
                (!opening && (item.closed || (item.balanceMinor > 0) == (movements.getValue(item.id).amountMinor > 0)))
        } ||
        (cash != null && accounts.none { it.id == cash.accountId && !it.archived }) ||
        (allocation != null && categories.none { it.id == allocation.categoryId && !it.archived })
    if (unavailable) {
        LedgerUnavailableScreen(
            title = stringResource(R.string.debt_unavailable_title),
            body = stringResource(R.string.debt_unavailable_body),
            onBack = onBack,
        )
        return
    }
    val shares = event.debtMovements.associate { it.debtId.toString() to formatExactMoney(abs(it.amountMinor)) }
    when (event.type) {
        EventType.DEBT_REPAYMENT -> RepaymentFormScreen(
            debt = current,
            party = parties.firstOrNull { it.id == debt.partyId },
            debts = available,
            accounts = adjustedAccounts,
            categories = categories,
            event = event,
            lastAccount = cash?.accountId,
            lastCategory = allocation?.categoryId,
            initiallyPaymentText = cash?.let { formatExactMoney(abs(it.amountMinor)) }.orEmpty(),
            initiallyCreditText = shares[debt.id.toString()],
            initiallyShareTexts = shares,
            initiallySelectedDebtIds = shares.keys,
            initiallySurplusMode = allocation != null,
            initiallyNote = event.note,
            initiallyNoteOpen = event.note.isNotEmpty(),
            busy = busy,
            error = error,
            onBack = onBack,
            onClearError = viewModel::clearError,
            onSave = { account, payment, parts, surplus, date, note ->
                viewModel.saveRepayment(bookId, event.id, account, payment, parts, surplus, date, note) { onBack() }
            },
        )
        EventType.DEBT_WRITE_OFF -> WriteOffFormScreen(
            debt = current,
            categories = categories,
            event = event,
            lastCategory = allocation?.categoryId,
            busy = busy,
            error = error,
            onBack = onBack,
            onClearError = viewModel::clearError,
            onSave = { amount, category, date, note ->
                viewModel.saveWriteOff(bookId, event.id, debt.id, amount, category, date, note) { onBack() }
            },
        )
        EventType.DEBT_OFFSET -> OffsetFormScreen(
            debts = available,
            parties = parties,
            event = event,
            initialFirstDebtId = affected.single { it.balanceMinor > 0 }.id,
            initialSecondDebtId = affected.single { it.balanceMinor < 0 }.id,
            busy = busy,
            error = error,
            onBack = onBack,
            onClearError = viewModel::clearError,
            onSave = { first, amount, second, other, date, note ->
                viewModel.saveOffset(bookId, event.id, first, amount, second, other, date, note) { onBack() }
            },
        )
        else -> DebtFormScreen(
            accounts = adjustedAccounts,
            parties = parties,
            debt = debt,
            eventDate = event.date,
            preselectedAccountId = cash?.accountId,
            initiallyAmountText = shares.getValue(debt.id.toString()),
            initiallyPaymentText = cash?.let { formatExactMoney(abs(it.amountMinor)) }.orEmpty(),
            busy = busy,
            error = error,
            onBack = onBack,
            onClearError = viewModel::clearError,
            onCreate = { _, _, _, title, due, note, amount, account, payment, date ->
                viewModel.editDebtIssue(bookId, debt.id, event.id, amount, account, payment, date, note, title, due, onBack)
            },
        )
    }
}
