package com.expeysi.app.ui.ledger

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BackupChanged
import com.expeysi.app.data.ledger.BackupService
import com.expeysi.app.data.ledger.ImportPreview
import com.expeysi.app.data.ledger.PasswordInvalid
import com.expeysi.app.data.ledger.PasswordNeeded
import com.expeysi.app.data.ledger.SnapshotUnavailable
import com.expeysi.sync.Temporary
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

internal sealed interface BackupState {
    data class Ready(val message: Int = 0, val lastSavedAt: Long? = null) : BackupState
    data class Unlock(val uri: Uri, val failed: Boolean) : BackupState
    data class Review(val preview: ImportPreview) : BackupState
    data class Working(val label: Int, val lastSavedAt: Long? = null) : BackupState
}

@HiltViewModel
internal class BackupViewModel @Inject constructor(private val service: BackupService) : ViewModel() {
    val state = MutableStateFlow<BackupState>(BackupState.Ready())
    private val target by lazy { service.target() }
    private var operation: Job? = null

    @Volatile
    private var lastSavedAt: Long? = null

    @Volatile
    private var approval: CompletableDeferred<Unit>? = null
    private var pending: Pair<CharArray?, CharArray>? = null

    private fun ready(message: Int = 0) = BackupState.Ready(message, lastSavedAt)

    fun prepare(password: String?, confirmation: String): Boolean {
        if (password != null && (password != confirmation || password.codePointCount(0, password.length) < 8)) {
            state.value = ready(R.string.backup_password_invalid)
            return false
        }
        clearPending()
        pending = password?.toCharArray() to confirmation.toCharArray()
        return true
    }

    private fun clearPending() {
        pending?.first?.fill('\u0000')
        pending?.second?.fill('\u0000')
        pending = null
    }

    fun export(uri: Uri?) {
        if (uri == null) return clearPending()
        val input = pending ?: return
        pending = null
        val job = run(R.string.backup_saving) {
            service.export(uri, target, input.first, input.second)
            val savedAt = System.currentTimeMillis()
            lastSavedAt = savedAt
            BackupState.Ready(R.string.backup_saved, savedAt)
        }
        // Очищаем и тогда, когда coroutine так и не начала выполняться.
        job.invokeOnCompletion {
            input.first?.fill('\u0000')
            input.second.fill('\u0000')
        }
    }

    fun inspect(uri: Uri, password: CharArray? = null) {
        val job = run(R.string.backup_reading) {
            val preview = try {
                service.preview(uri, target, password)
            } catch (_: PasswordNeeded) {
                return@run BackupState.Unlock(uri, false)
            } catch (_: PasswordInvalid) {
                return@run BackupState.Unlock(uri, true)
            } finally {
                password?.fill('\u0000')
            }
            preview.use {
                val decision = CompletableDeferred<Unit>()
                approval = decision
                state.value = BackupState.Review(it)
                decision.await()
                state.value = BackupState.Working(R.string.backup_publishing, lastSavedAt)
                service.confirm(it)
            }
            ready(R.string.backup_imported)
        }
        job.invokeOnCompletion {
            password?.fill('\u0000')
        }
    }

    fun confirm() {
        approval?.complete(Unit)
    }

    fun cancel() {
        operation?.cancel()
        if (state.value is BackupState.Unlock) state.value = ready()
    }

    private fun run(label: Int, action: suspend () -> BackupState): Job {
        state.value = BackupState.Working(label, lastSavedAt)
        val job = viewModelScope.launch(Dispatchers.IO) {
            val result = try {
                action()
            } catch (_: CancellationException) {
                ready()
            } catch (_: SnapshotUnavailable) {
                ready(R.string.backup_incomplete)
            } catch (_: BackupChanged) {
                ready(R.string.backup_changed)
            } catch (_: FirebaseFirestoreException) {
                ready(R.string.backup_cloud_error)
            } catch (_: Temporary) {
                ready(R.string.backup_cloud_error)
            } catch (_: IOException) {
                ready(R.string.backup_io_error)
            } catch (_: Exception) {
                ready(R.string.backup_invalid)
            } finally {
                approval = null
            }
            state.value = result
        }
        operation = job
        return job
    }

    override fun onCleared() {
        clearPending()
    }
}
