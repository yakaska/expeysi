package com.expeysi.app.ui.home

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.backup.BackupFormatException
import com.expeysi.app.data.backup.BackupTooLargeException
import com.expeysi.app.data.backup.BackupImportService
import com.expeysi.app.data.backup.BackupInvalidPasswordException
import com.expeysi.app.data.backup.BackupPasswordRequiredException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class BackupImportState { Idle, Confirm, Password, InvalidPassword, Importing, Done, InvalidFile, TooLarge, Failed }

@HiltViewModel
class BackupImportViewModel @Inject constructor(
    private val service: BackupImportService,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupImportState.Idle)
    val state = _state.asStateFlow()
    private var selected: Uri? = null

    fun select(uri: Uri) {
        if (_state.value != BackupImportState.Idle) return
        selected = uri
        _state.value = BackupImportState.Confirm
    }

    fun dismiss() {
        if (_state.value == BackupImportState.Importing) return
        selected = null
        _state.value = BackupImportState.Idle
    }

    fun confirm(input: String?) {
        val uri = selected ?: return
        when (_state.value) {
            BackupImportState.Confirm -> if (input != null) return
            BackupImportState.Password, BackupImportState.InvalidPassword -> if (input.isNullOrBlank()) return
            else -> return
        }
        _state.value = BackupImportState.Importing
        val password = input?.toCharArray()
        viewModelScope.launch {
            _state.value = try {
                withContext(Dispatchers.IO) { service.importBackup(uri, password) }
                BackupImportState.Done
            } catch (e: CancellationException) {
                throw e
            } catch (_: BackupPasswordRequiredException) {
                BackupImportState.Password
            } catch (error: BackupInvalidPasswordException) {
                logBackupFailure(error)
                BackupImportState.InvalidPassword
            } catch (_: BackupTooLargeException) {
                BackupImportState.TooLarge
            } catch (error: BackupFormatException) {
                logBackupFailure(error)
                BackupImportState.InvalidFile
            } catch (_: Exception) {
                BackupImportState.Failed
            } finally {
                password?.fill(Char.MIN_VALUE)
            }
        }
    }
}

// Сообщения исключений могут содержать данные из файла или URI пользователя.
private fun logBackupFailure(error: Throwable) {
    val locations = generateSequence(error) { it.cause }.take(8).joinToString(" <- ") { cause ->
        val frame = cause.stackTrace.firstOrNull {
            it.className.startsWith("com.expeysi.app.") &&
                it.fileName?.matches(Regex("[A-Za-z0-9_]+[.](kt|java)")) == true &&
                it.methodName != "valid"
        }
        val type = cause.javaClass.simpleName
        if (frame == null) type else "$type ${frame.fileName}:${frame.lineNumber}"
    }
    Log.w("BackupImport", locations)
}
