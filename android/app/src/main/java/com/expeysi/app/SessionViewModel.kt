package com.expeysi.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.AuthRepository
import com.expeysi.app.data.DebtFormSelectionStore
import com.expeysi.app.data.ledger.CreatedDebt
import com.expeysi.app.data.ledger.HomeExpanded
import com.expeysi.app.data.ledger.HomeVisibility
import com.expeysi.app.data.ledger.LedgerFailure
import com.expeysi.app.data.ledger.LedgerFailureException
import com.expeysi.app.data.ledger.LedgerSessionManager
import com.expeysi.app.data.ledger.NewParty
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.data.ledger.Template
import com.expeysi.app.ui.common.UiText
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerError
import com.expeysi.core.ledger.LedgerException
import com.expeysi.core.ledger.LedgerMoney
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val manager: LedgerSessionManager,
    private val debtFormSelectionStore: DebtFormSelectionStore,
    private val authRepository: AuthRepository,
) : ViewModel() {
    val state: StateFlow<SessionState> = manager.state

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<UiText?>(null)
    val error: StateFlow<UiText?> = _error.asStateFlow()

    fun clearError() {
        _error.value = null
    }

    fun retry() {
        _error.value = null
        manager.retry()
    }

    fun signOut() = launchOperation { manager.signOut() }

    fun forgetFamily() = launchOperation { manager.forgetFamily() }

    fun createFamily() = launchOperation { manager.createFamily() }

    fun joinFamily(rawCode: String) = launchOperation { manager.joinFamily(rawCode) }

    fun leaveFamily() = launchOperation { manager.leaveFamily() }

    fun createBook(
        name: String,
        iconKey: String,
        colorKey: String,
        seedAccounts: Boolean,
        currency: String,
        categories: List<Template>,
        accountNames: List<String>,
        onSuccess: (UUID) -> Unit,
    ) = launchOperation {
        onSuccess(manager.createBook(name, iconKey, colorKey, seedAccounts, currency, categories, accountNames))
    }

    fun updateBook(id: UUID, name: String, iconKey: String, colorKey: String, onSuccess: () -> Unit) = launchOperation {
        manager.updateBook(id, name, iconKey, colorKey)
        onSuccess()
    }

    fun archiveBook(id: UUID) = launchOperation { manager.archiveBook(id) }

    fun restoreArchivedBook(id: UUID) = launchOperation { manager.restoreArchivedBook(id) }

    fun trashBook(id: UUID) = launchOperation { manager.trashBook(id) }

    fun restoreTrashedBook(id: UUID) = launchOperation { manager.restoreTrashedBook(id) }

    fun createAccount(
        bookId: UUID,
        name: String,
        currency: String,
        iconKey: String,
        colorKey: String,
        openingMinor: Long,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.createAccount(bookId, name, currency, iconKey, colorKey, openingMinor)
        onSuccess()
    }

    fun updateAccount(
        bookId: UUID,
        accountId: UUID,
        name: String,
        iconKey: String,
        colorKey: String,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.updateAccount(bookId, accountId, name, iconKey, colorKey)
        onSuccess()
    }

    fun archiveAccount(bookId: UUID, accountId: UUID) = launchOperation {
        manager.archiveAccount(bookId, accountId)
    }

    fun restoreArchivedAccount(bookId: UUID, accountId: UUID) = launchOperation {
        manager.restoreArchivedAccount(bookId, accountId)
    }

    fun deleteAccount(bookId: UUID, accountId: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.deleteAccount(bookId, accountId)
        onSuccess()
    }

    fun createCategory(
        bookId: UUID,
        name: String,
        direction: Direction,
        iconKey: String,
        colorKey: String,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.createCategory(bookId, name, direction, iconKey, colorKey)
        onSuccess()
    }

    fun updateCategory(
        bookId: UUID,
        categoryId: UUID,
        name: String,
        direction: Direction,
        iconKey: String,
        colorKey: String,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.updateCategory(bookId, categoryId, name, direction, iconKey, colorKey)
        onSuccess()
    }

    fun archiveCategory(bookId: UUID, categoryId: UUID) = launchOperation {
        manager.archiveCategory(bookId, categoryId)
    }

    fun restoreArchivedCategory(bookId: UUID, categoryId: UUID) = launchOperation {
        manager.restoreArchivedCategory(bookId, categoryId)
    }

    fun deleteCategory(bookId: UUID, categoryId: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.deleteCategory(bookId, categoryId)
        onSuccess()
    }

    fun saveIncome(
        bookId: UUID,
        eventId: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        categoryId: UUID,
        date: java.time.LocalDateTime,
        note: String,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.saveIncome(bookId, eventId, accountId, amount, categoryId, date.toLocalDate(), note, date.toLocalTime())
        onSuccess()
    }

    fun saveExpense(
        bookId: UUID,
        eventId: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        parts: List<AllocationPart>,
        date: java.time.LocalDateTime,
        note: String,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.saveExpense(bookId, eventId, accountId, amount, parts, date.toLocalDate(), note, date.toLocalTime())
        onSuccess()
    }

    fun saveTransfer(
        bookId: UUID,
        eventId: UUID?,
        sourceAccountId: UUID,
        targetAccountId: UUID,
        exchange: Exchange,
        sourceFee: LedgerMoney,
        targetFee: LedgerMoney,
        date: java.time.LocalDateTime,
        note: String,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.saveTransfer(bookId, eventId, sourceAccountId, targetAccountId, exchange, sourceFee, targetFee, date.toLocalDate(), note, date.toLocalTime())
        onSuccess()
    }

    fun deleteOperation(bookId: UUID, eventId: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.deleteOperation(bookId, eventId)
        onSuccess()
    }

    fun createParty(
        bookId: UUID,
        name: String,
        type: String,
        note: String,
        onSuccess: (UUID) -> Unit = {},
    ) = launchOperation {
        onSuccess(manager.createParty(bookId, name, type, note))
    }

    fun updateParty(
        bookId: UUID,
        id: UUID,
        name: String,
        type: String,
        note: String,
        onSuccess: () -> Unit = {},
    ) = launchOperation {
        manager.updateParty(bookId, id, name, type, note)
        onSuccess()
    }

    fun archiveParty(bookId: UUID, id: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.archiveParty(bookId, id)
        onSuccess()
    }

    fun restoreArchivedParty(bookId: UUID, id: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.restoreArchivedParty(bookId, id)
        onSuccess()
    }

    fun deleteParty(bookId: UUID, id: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.deleteParty(bookId, id)
        onSuccess()
    }

    fun createDebt(
        bookId: UUID,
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
        date: java.time.LocalDateTime,
        onSuccess: (CreatedDebt) -> Unit = {},
    ) = launchOperation {
        onSuccess(
            manager.createDebt(
                bookId,
                partyId,
                newParty,
                currency,
                originalSide,
                title,
                dueDate,
                note,
                openingAmount,
                accountId,
                paymentAmount,
                date.toLocalDate(),
                date.toLocalTime(),
            ),
        )
    }

    /** Последний контрагент, выбранный при создании долга в этой книге, или null. */
    fun lastDebtPartyId(familyId: String, bookId: UUID): UUID? = parseUuid(
        debtFormSelectionStore.partyId(currentUserId(), familyId, bookId.toString()),
    )

    fun lastSelection(familyId: String, bookId: UUID, field: String): UUID? = parseUuid(debtFormSelectionStore.selection(currentUserId(), familyId, bookId.toString(), field))

    fun rememberSelection(familyId: String, bookId: UUID, field: String, id: UUID) {
        debtFormSelectionStore.rememberSelection(currentUserId(), familyId, bookId.toString(), field, id.toString())
    }

    /** Последний счёт, выбранный при создании операции в этой книге. */
    fun lastDebtAccountId(familyId: String, bookId: UUID): UUID? = parseUuid(
        debtFormSelectionStore.accountId(currentUserId(), familyId, bookId.toString()),
    )

    /** Запоминает фактические контрагента и счёт успешно созданного долга. */
    fun rememberDebtFormSelection(
        familyId: String,
        bookId: UUID,
        partyId: UUID,
        accountId: UUID?,
    ) {
        debtFormSelectionStore.select(
            userId = currentUserId(),
            familyId = familyId,
            bookId = bookId.toString(),
            partyId = partyId.toString(),
            accountId = accountId?.toString(),
        )
    }

    fun updateDebt(
        bookId: UUID,
        debtId: UUID,
        title: String,
        dueDate: LocalDate?,
        note: String,
        onSuccess: () -> Unit = {},
    ) = launchOperation {
        manager.updateDebt(bookId, debtId, title, dueDate, note)
        onSuccess()
    }

    fun editDebtIssue(
        bookId: UUID,
        debtId: UUID,
        eventId: UUID,
        amount: LedgerMoney,
        accountId: UUID?,
        paymentAmount: LedgerMoney?,
        date: java.time.LocalDateTime,
        note: String,
        title: String,
        dueDate: LocalDate?,
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.editDebtIssue(
            bookId, debtId, eventId, amount, accountId, paymentAmount, date.toLocalDate(), note, title, dueDate, date.toLocalTime(),
        )
        onSuccess()
    }

    fun saveRepayment(
        bookId: UUID,
        eventId: UUID?,
        accountId: UUID,
        payment: LedgerMoney,
        shares: List<DebtShare>,
        surplus: AllocationPart?,
        date: java.time.LocalDateTime,
        note: String,
        onSuccess: (UUID) -> Unit = {},
    ) = launchOperation {
        onSuccess(manager.saveRepayment(bookId, eventId, accountId, payment, shares, surplus, date.toLocalDate(), note, date.toLocalTime()))
    }

    fun saveWriteOff(
        bookId: UUID,
        eventId: UUID?,
        debtId: UUID,
        amount: LedgerMoney,
        categoryId: UUID?,
        date: java.time.LocalDateTime,
        note: String,
        onSuccess: (UUID) -> Unit = {},
    ) = launchOperation {
        onSuccess(manager.saveWriteOff(bookId, eventId, debtId, amount, categoryId, date.toLocalDate(), note, date.toLocalTime()))
    }

    fun saveOffset(
        bookId: UUID,
        eventId: UUID?,
        firstDebtId: UUID,
        firstAmount: LedgerMoney,
        secondDebtId: UUID,
        secondAmount: LedgerMoney,
        date: java.time.LocalDateTime,
        note: String,
        onSuccess: (UUID) -> Unit = {},
    ) = launchOperation {
        onSuccess(manager.saveOffset(bookId, eventId, firstDebtId, firstAmount, secondDebtId, secondAmount, date.toLocalDate(), note, date.toLocalTime()))
    }

    fun deleteDebtEvent(bookId: UUID, eventId: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.deleteDebtEvent(bookId, eventId)
        onSuccess()
    }

    fun removeDebt(bookId: UUID, debtId: UUID, onSuccess: () -> Unit = {}) = launchOperation {
        manager.removeDebt(bookId, debtId)
        onSuccess()
    }

    fun operation(book: UUID, id: UUID) = manager.eventDetails(book, id)

    fun journal(filter: com.expeysi.app.data.ledger.JournalFilter, cursor: com.expeysi.app.data.ledger.JournalCursor?) = manager.journal(filter, cursor)

    fun chooseCurrency(book: UUID, code: String) = manager.chooseCurrency(book, code)

    fun homeVisibility(book: UUID) = manager.homeVisibility(book)

    fun setHomeVisibility(book: UUID, visibility: HomeVisibility) = manager.setHomeVisibility(book, visibility)

    fun homeExpanded(book: UUID) = manager.homeExpanded(book)

    fun setHomeExpanded(book: UUID, expanded: HomeExpanded) = manager.setHomeExpanded(book, expanded)

    fun showBook(id: UUID) = manager.showBook(id)

    fun closeBook() = manager.closeBook()

    private fun currentUserId(): String = authRepository.userId ?: "local"

    private fun parseUuid(value: String?): UUID? = value?.let { runCatching { UUID.fromString(it) }.getOrNull() }

    private fun launchOperation(block: suspend () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = failureText(e)
            } finally {
                _busy.value = false
            }
        }
    }

    private fun failureText(error: Throwable): UiText {
        var current: Throwable? = error
        while (current != null) {
            if (current is LedgerException) {
                when (current.error) {
                    LedgerError.INVALID_NUMBER, LedgerError.INVALID_CURRENCY, LedgerError.CURRENCY_MISMATCH ->
                        return UiText.Res(R.string.operation_error_number)
                    LedgerError.EXCESS_PRECISION -> return UiText.Res(R.string.operation_error_precision)
                    LedgerError.OVERFLOW, LedgerError.INVALID_AMOUNT -> return UiText.Res(R.string.operation_error_amount)
                    LedgerError.INVALID_RATE -> return UiText.Res(R.string.operation_error_rate)
                    LedgerError.INVALID_FEE -> return UiText.Res(R.string.operation_error_fee_high)
                    LedgerError.SAME_ACCOUNT -> return UiText.Res(R.string.add_transfer_error_same_account)
                    LedgerError.ARCHIVED_REFERENCE, LedgerError.UNKNOWN_REFERENCE ->
                        return UiText.Res(R.string.operation_error_archived)
                    LedgerError.INVALID_CATEGORY -> return UiText.Res(R.string.operation_error_category)
                    LedgerError.ALLOCATION_MISMATCH -> return UiText.Res(R.string.operation_error_split_sum)
                    LedgerError.COMMENT_TOO_LONG -> return UiText.Res(R.string.operation_error_comment)
                    LedgerError.WRONG_LEDGER -> return UiText.Res(R.string.operation_error_account)
                    // Несовместимый вид команды для текущей истории (например, смена
                    // наличия платежа у выдачи) — действие недоступно в этом состоянии.
                    LedgerError.DUPLICATE_ID, LedgerError.DUPLICATE_OPENING, LedgerError.INVALID_SHAPE ->
                        return UiText.Res(R.string.ledger_error_not_allowed)
                }
            }
            current = current.cause
        }
        return when ((error as? LedgerFailureException)?.failure) {
            LedgerFailure.NO_CONNECTION -> UiText.Res(R.string.ledger_error_no_connection)
            LedgerFailure.INVALID_INVITE -> UiText.Res(R.string.ledger_error_invalid_invite)
            LedgerFailure.INCOMPATIBLE_FAMILY -> UiText.Res(R.string.ledger_error_incompatible_family)
            LedgerFailure.ACCESS_DENIED -> UiText.Res(R.string.ledger_error_access_denied)
            LedgerFailure.NOT_SIGNED_IN -> UiText.Res(R.string.ledger_error_not_signed_in)
            LedgerFailure.NOT_ALLOWED -> UiText.Res(R.string.ledger_error_not_allowed)
            LedgerFailure.UNKNOWN, null -> UiText.Res(R.string.ledger_error_unknown)
        }
    }
}
