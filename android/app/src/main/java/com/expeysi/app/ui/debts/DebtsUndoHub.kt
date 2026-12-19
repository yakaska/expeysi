package com.expeysi.app.ui.debts

import com.expeysi.app.domain.TxType
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Отменяемое снекбаром действие с долгами одной пары: форма публикует его
 * после записи в базе, и его показывает ровно один получатель — экран
 * контрагента или единый снекбар хоста. Синк и прочие действия пользователя
 * событий не создают: события только явные результаты форм.
 */
sealed interface DebtUndoEvent {
    /** Контрагент, чье действие отменяется. */
    val counterpartyId: String

    /** id долговой операции или корректировки. */
    val opId: String

    /** Корректировка (true) или долговая транзакция (false). */
    val isAdjustment: Boolean

    /**
     * updatedAt записи на момент действия: отмена применяется, только если
     * запись с тех пор не правили — защита от поздних отмен поверх чужих
     * правок (синк, другое устройство).
     */
    val actionUpdatedAt: Long

    /** Долг закрыт: отменяется операция, обнулившая остаток этой записью. */
    data class Closed(
        override val counterpartyId: String,
        override val opId: String,
        override val isAdjustment: Boolean,
        override val actionUpdatedAt: Long,
        /**
         * Сумма закрывшей операции (погашения или списания) без знака: снекбар
         * называет «Долг в размере… закрыт» точной суммой из момента закрытия,
         * а не пересчитанным позже остатком — правки после закрытия его менять
         * не вправе.
         */
        val amountMinor: Long,
        /** Валюта пары «контрагент × валюта», чей остаток обнулился. */
        val currencyCode: String,
    ) : DebtUndoEvent

    /**
     * Частичное погашение сохранено: закрытия не было, отмена удаляет то же
     * погашение. Погашение, занувшее остаток, публикуется как [Closed]:
     * снекбар «Долг закрыт» предлагают и свёртка экрана контрагента на
     * переходе остатка в ноль — одинаковые события в очередь не встают,
     * дубля не будет.
     */
    data class RepaymentSaved(
        override val counterpartyId: String,
        override val opId: String,
        override val actionUpdatedAt: Long,
    ) : DebtUndoEvent {
        override val isAdjustment: Boolean get() = false
    }

    /** Долговая операция или корректировка удалена: отмена возвращает запись. */
    data class Deleted(
        override val counterpartyId: String,
        override val opId: String,
        override val isAdjustment: Boolean,
        override val actionUpdatedAt: Long,
    ) : DebtUndoEvent
}

/**
 * Событие сохранения долговой операции по виду типа и фактическому остатку
 * пары «контрагент × валюта» сразу после записи: ноль — запись закрыла
 * [DebtUndoEvent.Closed], иначе частичное [DebtUndoEvent.RepaymentSaved].
 * Не погашение события не создаёт (null) — у выдачи и займа отмены нет.
 * Классификация по остатку после записи, а не до: за время формы остаток
 * правили синх или другое устройство, и прежний «остаток до» устарел —
 * по нему частичное погашение попадало в закрытие, и отмена предлагалась
 * дважды: событием и свёрткой экрана контрагента.
 */
internal fun savedRepaymentUndoEvent(
    type: TxType,
    counterpartyId: String,
    opId: String,
    actionUpdatedAt: Long,
    pairBalanceMinorAfter: Long,
    paymentAmountMinor: Long,
    currencyCode: String,
): DebtUndoEvent? = when (type) {
    TxType.DEBT_REPAY_IN, TxType.DEBT_REPAY_OUT ->
        if (pairBalanceMinorAfter == 0L) {
            DebtUndoEvent.Closed(
                counterpartyId,
                opId,
                isAdjustment = false,
                actionUpdatedAt,
                amountMinor = paymentAmountMinor,
                currencyCode = currencyCode,
            )
        } else {
            DebtUndoEvent.RepaymentSaved(counterpartyId, opId, actionUpdatedAt)
        }
    else -> null
}

/**
 * Шина «явных сохранённых результатов» долговых форм: ViewModel сохранения
 * или удаления публикует событие, и его показывает ровно один получатель.
 * Живой экран контрагента (его ViewModel жива, экран в стеке) собирает
 * события в свою очередь снекбаров — пока он жив, события адресуются
 * только ему, что переживает и возврат из формы, и паузу. Без живого экрана
 * контрагента (форма открыта со списка долгов, истории или отчёта) событие
 * уходит единому снекбару хоста [hostResult]: его показывает MainActivity
 * поверх видимого экрана. Ранее такое событие терялось: отмену показывать
 * было некому.
 */
@Singleton
class DebtsUndoHub @Inject constructor() {
    private val _events = MutableSharedFlow<DebtUndoEvent>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<DebtUndoEvent> = _events

    /** Контрагенты, чьи экраны живы: их ViewModel встали на события в init. */
    private val liveCounterpartyIds = MutableStateFlow(emptySet<String>())

    /** Экран контрагента жив: события его контрагента адресуются ему. */
    fun register(counterpartyId: String) {
        liveCounterpartyIds.update { it + counterpartyId }
    }

    /** Экран покинул стек: события снова может забрать снекбар хоста. */
    fun unregister(counterpartyId: String) {
        liveCounterpartyIds.update { it - counterpartyId }
    }

    /** Результат формы без живого экрана контрагента: показывает снекбар хоста. */
    private val _hostResult = MutableStateFlow<DebtUndoEvent?>(null)
    val hostResult: StateFlow<DebtUndoEvent?> = _hostResult.asStateFlow()

    /**
     * Публикация не блокирует форму. Ровно один получатель: событие
     * контрагента с живым экраном идёт ему через [events] и в снекбар хоста
     * попасть не может — дублей снекбаров нет; остальное достаётся хосту.
     */
    fun publish(event: DebtUndoEvent) {
        if (event.counterpartyId in liveCounterpartyIds.value) {
            _events.tryEmit(event)
        } else {
            _hostResult.value = event
        }
    }

    /** Снекбар хоста событие показал (или отменил): слот очищается. */
    fun consumeHostResult() {
        _hostResult.value = null
    }
}
