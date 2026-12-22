package com.expeysi.app.ui.export

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.backup.BackupExportService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ExportUiState { Idle, ChoosingFile, Saving, Saved, Failed }

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val backup: BackupExportService,
) : ViewModel() {
    private val _state = MutableStateFlow(ExportUiState.Idle)
    val state = _state.asStateFlow()
    private var pendingPassword: CharArray? = null

    fun prepareExport(password: String?): Boolean {
        if (_state.value == ExportUiState.Saving || _state.value == ExportUiState.ChoosingFile) return false
        if (password != null && password.isBlank()) return false
        pendingPassword = password?.toCharArray()
        _state.value = ExportUiState.ChoosingFile
        return true
    }

    fun exportTo(uri: Uri?) {
        if (_state.value == ExportUiState.Saving) return
        // После гибели процесса результат системного диалога может прийти без пароля.
        if (_state.value != ExportUiState.ChoosingFile) {
            if (uri != null) _state.value = ExportUiState.Failed
            return
        }
        val password = pendingPassword
        pendingPassword = null
        if (uri == null) {
            password?.fill(Char.MIN_VALUE)
            _state.value = ExportUiState.Idle
            return
        }
        _state.value = ExportUiState.Saving
        viewModelScope.launch {
            _state.value = try {
                backup.export(uri, password)
                ExportUiState.Saved
            } catch (e: CancellationException) {
                _state.value = ExportUiState.Idle
                throw e
            } catch (_: Exception) {
                ExportUiState.Failed
            } finally {
                password?.fill(Char.MIN_VALUE)
            }
        }
    }

    override fun onCleared() {
        pendingPassword?.fill(Char.MIN_VALUE)
        pendingPassword = null
        super.onCleared()
    }
}
