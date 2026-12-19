package com.expeysi.app.ui.debts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.data.db.CounterpartyDao
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.sync.SyncEngine
import com.expeysi.app.domain.CounterpartyType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class EditCounterpartyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val counterpartyDao: CounterpartyDao,
    private val counterpartyIconStore: CounterpartyIconStore,
    private val syncEngine: SyncEngine,
) : ViewModel() {

    val editId: String? = savedStateHandle["counterpartyId"]
    val isEdit: Boolean = editId != null

    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()

    private val _type = MutableStateFlow(CounterpartyType.PERSON)
    val type: StateFlow<CounterpartyType> = _type.asStateFlow()

    private val _note = MutableStateFlow("")
    val note: StateFlow<String> = _note.asStateFlow()

    /** Черновик локального выбора иконки и цвета; пишется в хранилище при сохранении. */
    private val _iconPref = MutableStateFlow(CounterpartyIconPref())
    val iconPref: StateFlow<CounterpartyIconPref> = _iconPref.asStateFlow()

    /** Созданный или изменённый контрагент после сохранения: null — ещё не сохранён. */
    private val _savedCounterpartyId = MutableStateFlow<String?>(null)
    val savedCounterpartyId: StateFlow<String?> = _savedCounterpartyId.asStateFlow()

    init {
        viewModelScope.launch {
            if (editId != null) {
                counterpartyDao.byId(editId)?.let { counterparty ->
                    _name.value = counterparty.name
                    _type.value = CounterpartyType.fromWire(counterparty.type)
                    _note.value = counterparty.note
                    _iconPref.value = counterpartyIconStore.prefOf(counterparty.id)
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _name.value = value
    }

    fun onTypeChange(value: CounterpartyType) {
        _type.value = value
    }

    fun onNoteChange(value: String) {
        _note.value = value
    }

    /** Правка локального выбора иконки и цвета до сохранения контрагента. */
    fun onIconPrefChange(value: CounterpartyIconPref) {
        _iconPref.value = value
    }

    fun save(nameError: () -> Unit) {
        val trimmed = _name.value.trim()
        if (trimmed.isEmpty()) {
            nameError()
            return
        }
        viewModelScope.launch {
            val id = editId ?: UUID.randomUUID().toString()
            val counterparty = CounterpartyEntity(
                id = id,
                name = trimmed,
                type = _type.value.wire,
                note = _note.value.trim(),
                // Правки сохраняются поверх текущего архивного состояния.
                archived = editId?.let { counterpartyDao.byId(it)?.archived } ?: false,
                updatedAt = System.currentTimeMillis(),
            )
            counterpartyDao.upsert(counterparty)
            // Иконка и цвет — локальные предпочтения устройства, не синхронизируются.
            val pref = _iconPref.value
            if (pref == CounterpartyIconPref()) {
                counterpartyIconStore.reset(id)
            } else {
                counterpartyIconStore.update(id, pref)
            }
            syncEngine.uploadCounterparty(counterparty)
            _savedCounterpartyId.value = counterparty.id
        }
    }
}
