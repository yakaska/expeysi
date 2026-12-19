package com.expeysi.app.ui.debts

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expeysi.app.R
import com.expeysi.app.data.db.CurrencyDao
import com.expeysi.app.data.db.DebtAdjustmentDao
import com.expeysi.app.data.db.TransactionDao
import com.expeysi.app.data.sync.SyncEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Применитель отмены: закрытие и частичное погашение удаляются, удаление
 * возвращается. Запись должна быть в ожидаемом состоянии с момента
 * действия: если её тем временем правили (синк, другое устройство), отмена
 * не применяется — поздние правки поверх чужих изменений не откатываем.
 * Отмена одной записи применяется ровно раз в момент: параллельные вызовы
 * (двойной тап, совпавшие события двух механизмов) пропускаются, пока
 * применение в работе; повторная отсекается и проверкой записи — после
 * первой отмены её updatedAt уже отличается от момента действия события.
 */
@Singleton
class DebtsUndoApplier @Inject constructor(
    private val transactionDao: TransactionDao,
    private val debtAdjustmentDao: DebtAdjustmentDao,
    private val syncEngine: SyncEngine,
) {
    /** opId применяющихся сейчас отмен: защита от параллельного повтора. */
    private val applying = ConcurrentHashMap.newKeySet<String>()

    /** Применяет отмену события; параллельный повтор на той же записи пропускает. */
    suspend fun apply(event: DebtUndoEvent) {
        if (!applying.add(event.opId)) return
        try {
            when (event) {
                is DebtUndoEvent.Closed ->
                    if (event.isAdjustment) {
                        deleteAdjustmentIfUnchanged(event)
                    } else {
                        deleteTransactionIfUnchanged(event)
                    }
                is DebtUndoEvent.RepaymentSaved -> deleteTransactionIfUnchanged(event)
                is DebtUndoEvent.Deleted ->
                    if (event.isAdjustment) {
                        restoreAdjustmentIfUnchanged(event)
                    } else {
                        restoreTransactionIfUnchanged(event)
                    }
            }
        } finally {
            applying.remove(event.opId)
        }
    }

    private suspend fun deleteTransactionIfUnchanged(event: DebtUndoEvent) {
        val transaction = transactionDao.byId(event.opId) ?: return
        if (transaction.deleted || transaction.updatedAt != event.actionUpdatedAt) return
        val deleted = transaction.copy(deleted = true, updatedAt = System.currentTimeMillis())
        transactionDao.upsert(deleted)
        syncEngine.uploadTransaction(deleted)
    }

    private suspend fun deleteAdjustmentIfUnchanged(event: DebtUndoEvent) {
        val adjustment = debtAdjustmentDao.byId(event.opId) ?: return
        if (adjustment.deleted || adjustment.updatedAt != event.actionUpdatedAt) return
        val deleted = adjustment.copy(deleted = true, updatedAt = System.currentTimeMillis())
        debtAdjustmentDao.upsert(deleted)
        syncEngine.uploadDebtAdjustment(deleted)
    }

    private suspend fun restoreTransactionIfUnchanged(event: DebtUndoEvent) {
        val transaction = transactionDao.byId(event.opId) ?: return
        if (!transaction.deleted || transaction.updatedAt != event.actionUpdatedAt) return
        val restored = transaction.copy(deleted = false, updatedAt = System.currentTimeMillis())
        transactionDao.upsert(restored)
        syncEngine.uploadTransaction(restored)
    }

    private suspend fun restoreAdjustmentIfUnchanged(event: DebtUndoEvent) {
        val adjustment = debtAdjustmentDao.byId(event.opId) ?: return
        if (!adjustment.deleted || adjustment.updatedAt != event.actionUpdatedAt) return
        val restored = adjustment.copy(deleted = false, updatedAt = System.currentTimeMillis())
        debtAdjustmentDao.upsert(restored)
        syncEngine.uploadDebtAdjustment(restored)
    }
}

/**
 * Единый снекбар хоста: события форм, у которых не нашлось живого экрана
 * контрагента (форма открыта со списка долгов, истории или отчёта), тут
 * показываются MainActivity поверх видимого экрана. ViewModel живёт на
 * активности: событие в [DebtsUndoHub.hostResult] переживает и паузу, и
 * пересоздание экрана — не показанное событие снекбар показывает заново.
 */
@HiltViewModel
class DebtsHostUndoViewModel @Inject constructor(
    private val hub: DebtsUndoHub,
    private val undoApplier: DebtsUndoApplier,
    currencyDao: CurrencyDao,
) : ViewModel() {

    /** Событие, ждущее снекбара хоста; null — нечего показывать. */
    val debtEvent: StateFlow<DebtUndoEvent?> = hub.hostResult

    /** Символы валют справочника: код → символ, для суммы в сообщении закрытия. */
    val currencySymbols: StateFlow<Map<String, String>> = currencyDao.observeAll()
        .map { list -> list.associate { it.code to it.symbol } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Снекбар хоста завершён (действие, тайм-аут или свайп): очередь пуста. */
    fun consumeDebtEvent() {
        hub.consumeHostResult()
    }

    /** Отмена события: тот же строгий применитель, что у экрана контрагента. */
    fun undoDebtEvent(event: DebtUndoEvent) {
        viewModelScope.launch { undoApplier.apply(event) }
    }
}

/** Строка снекбара по виду события: те же фразы, что и на экране контрагента.
 * Закрытие — с суммой: эффект [DebtsUndoSnackbarEffect] подставляет её вторым
 * аргументом, у остальных событий аргументов нет. */
@StringRes
fun DebtUndoEvent.messageRes(): Int = when (this) {
    is DebtUndoEvent.Closed -> R.string.debts_closed_message
    is DebtUndoEvent.RepaymentSaved -> R.string.debts_safe_repayment_saved
    is DebtUndoEvent.Deleted -> R.string.debts_safe_entry_deleted
}
