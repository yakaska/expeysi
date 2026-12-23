package com.expeysi.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.ledger.LedgerFailure
import com.expeysi.app.data.ledger.LedgerFailureException
import com.expeysi.app.data.ledger.LedgerSessionManager
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.data.ledger.Template
import com.expeysi.app.ui.common.UiText
import com.expeysi.core.ledger.Direction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val manager: LedgerSessionManager,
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
        onSuccess: () -> Unit,
    ) = launchOperation {
        manager.createBook(name, iconKey, colorKey, seedAccounts, currency, categories, accountNames)
        onSuccess()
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

    fun deleteAccount(bookId: UUID, accountId: UUID) = launchOperation {
        manager.deleteAccount(bookId, accountId)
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

    fun deleteCategory(bookId: UUID, categoryId: UUID) = launchOperation {
        manager.deleteCategory(bookId, categoryId)
    }

    fun showBook(id: UUID) = manager.showBook(id)

    fun closeBook() = manager.closeBook()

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

    private fun failureText(error: Throwable): UiText = when ((error as? LedgerFailureException)?.failure) {
        LedgerFailure.NO_CONNECTION -> UiText.Res(R.string.ledger_error_no_connection)
        LedgerFailure.INVALID_INVITE -> UiText.Res(R.string.ledger_error_invalid_invite)
        LedgerFailure.INCOMPATIBLE_FAMILY -> UiText.Res(R.string.ledger_error_incompatible_family)
        LedgerFailure.ACCESS_DENIED -> UiText.Res(R.string.ledger_error_access_denied)
        LedgerFailure.NOT_SIGNED_IN -> UiText.Res(R.string.ledger_error_not_signed_in)
        LedgerFailure.NOT_ALLOWED -> UiText.Res(R.string.ledger_error_not_allowed)
        LedgerFailure.UNKNOWN, null -> UiText.Res(R.string.ledger_error_unknown)
    }
}
