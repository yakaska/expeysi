package com.expeysi.app.domain

import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import kotlin.math.abs

/**
 * Чистая математика долгов: знаки операций, вывод kind из направления денег
 * и знака остатка, списание и перепогашение. Остаток нигде не хранится и
 * каждый раз выводится из операций и корректировок ([balances]).
 *
 * Ограничение модели: погашение обычно ни к чему не привязано — история
 * плоская, а kind выводится из направления и знака остатка ([kindFor]).
 * Сколько из выданного погашено и что именно списано, модель не различает:
 * смешение сторон долга в одной валюте отражается общим остатком пары.
 * Единственная привязка «погашение → долг» — опциональный debtTargetId у
 * погашений: возврат со строки истории помнит выдачу или заём, который он
 * уменьшает, и гасит именно её ([allocation]), а остаток суммы продолжает
 * простой FIFO. Приложению по-прежнему достаточно остатка отношений с
 * контрагентом, а не учёта по каждому займу. Для отображения ([allocation])
 * строится аллокация на лету: сколько из каждой выданной или взятой суммы
 * ещё не вернулось.
 */
object DebtCalculator {

    /** Вклад одной операции или корректировки в остаток по паре «контрагент × валюта». */
    data class Delta(val counterpartyId: String, val currencyCode: String, val deltaMinor: Long)

    /**
     * Роль записи в FIFO-аллокации: что запись делает с открытым долгом
     * стороны. Стороны не смешиваются: уменьшающая запись гасит только
     * открытые долги своей стороны, излишек на разметку строк не влияет.
     */
    enum class AllocationRole {
        /** Открывает долг контрагента: выдача или плюс начального остатка. */
        OPEN_THEIR,

        /** Открывает мой долг: заём или минус начального остатка. */
        OPEN_MINE,

        /** Гасит долги контрагента: возврат от него или списание его долга. */
        REDUCE_THEIR,

        /** Гасит мои долги: мой возврат или списание в мою пользу. */
        REDUCE_MINE,
    }

    /** Запись аллокации: id операции или корректировки, вклад в остаток пары и роль. */
    data class AllocationEntry(
        val id: String,
        val deltaMinor: Long,
        val role: AllocationRole,
        /** Цель уменьшающей записи: долг, который она гасит первой (см. [allocation]). */
        val targetId: String? = null,
    )

    /**
     * Остатки открытых долгов после FIFO-аллокации погашений и списаний —
     * только для отображения строк истории. Записи подаются в хронологическом
     * порядке свёртки истории (дата, затем updatedAt, затем id): уменьшающие
     * записи гасят открытые долги своей стороны от самого старого к свежим.
     * Уменьшающая запись с целью ([AllocationEntry.targetId]) гасит сначала
     * свою цель, где бы та ни стояла в очереди своей стороны, а остаток
     * суммы продолжает общий FIFO; цели в очереди нет (чужая сторона, уже
     * погашена) — привязка игнорируется, работает обычный FIFO.
     * Переплата и смешение сторон в одной валюте остатки строк не трогают:
     * излишек аллокации пропадает и ниже нуля остаток не опускается.
     *
     * Возвращает остаток по id открывающих записей, включая полностью
     * погашенные (ноль); уменьшающие записи остатка не имеют и не включаются.
     */
    fun allocation(entries: List<AllocationEntry>): Map<String, Long> {
        val openTheirs = ArrayDeque<AllocationEntry>()
        val openMine = ArrayDeque<AllocationEntry>()
        val remaining = mutableMapOf<String, Long>()
        entries.forEach { entry ->
            when (entry.role) {
                AllocationRole.OPEN_THEIR -> {
                    openTheirs.addLast(entry)
                    remaining[entry.id] = abs(entry.deltaMinor)
                }
                AllocationRole.OPEN_MINE -> {
                    openMine.addLast(entry)
                    remaining[entry.id] = abs(entry.deltaMinor)
                }
                AllocationRole.REDUCE_THEIR -> allocate(openTheirs, entry.deltaMinor, remaining, entry.targetId)
                AllocationRole.REDUCE_MINE -> allocate(openMine, entry.deltaMinor, remaining, entry.targetId)
            }
        }
        return remaining
    }

    /**
     * Гасит открытые долги: сначала цель, если она задана и ждёт в очереди
     * этой стороны, затем открытые долги FIFO — от старейшей записи к свежим.
     * Ниже нуля остаток не опускается, излишек пропадает.
     */
    private fun allocate(
        openQueue: ArrayDeque<AllocationEntry>,
        deltaMinor: Long,
        remaining: MutableMap<String, Long>,
        targetId: String? = null,
    ) {
        var left = abs(deltaMinor)
        if (targetId != null) {
            val targetIndex = openQueue.indexOfFirst { it.id == targetId }
            if (targetIndex >= 0) {
                val target = openQueue.removeAt(targetIndex)
                val targetRemaining = remaining.getValue(target.id)
                if (targetRemaining <= left) {
                    remaining[target.id] = 0L
                    left -= targetRemaining
                } else {
                    remaining[target.id] = targetRemaining - left
                    left = 0L
                }
            }
        }
        while (left > 0) {
            val head = openQueue.firstOrNull() ?: return
            val headRemaining = remaining.getValue(head.id)
            if (headRemaining <= left) {
                remaining[head.id] = 0L
                left -= headRemaining
                openQueue.removeFirst()
            } else {
                remaining[head.id] = headRemaining - left
                left = 0L
            }
        }
    }

    /** Остаток по контрагенту в одной валюте, выведенный из истории. */
    data class Balance(val counterpartyId: String, val currencyCode: String, val balanceMinor: Long) {
        /** Расчёт закрыт: ноль во всех валютах контрагента выводится по каждой. */
        val isSettled: Boolean get() = balanceMinor == 0L

        /** Положительный остаток — контрагент должен, отрицательный — должен он. */
        val theyOwe: Boolean get() = balanceMinor > 0
    }

    /**
     * Знак вклада долговой транзакции в остаток: выданный долг и отправленное
     * погашение увеличивают остаток (контрагент должен или должен меньше в
     * минусе), взятый долг и полученное погашение — уменьшают. null — операция
     * не долговая и в остаток долга не попадает.
     */
    fun transactionDelta(type: TxType, amountMinor: Long): Long? = when (type) {
        TxType.DEBT_LEND, TxType.DEBT_REPAY_OUT -> amountMinor
        TxType.DEBT_BORROW, TxType.DEBT_REPAY_IN -> -amountMinor
        else -> null
    }

    /** Деньги выходят из счёта? У выданного долга и отправленного погашения — да. */
    fun isOutgoing(type: TxType): Boolean = type == TxType.DEBT_LEND || type == TxType.DEBT_REPAY_OUT

    /**
     * Kind записи из направления денег и знака текущего остатка: деньги из
     * счёта при положительном остатке — новый долг выдан, при минусе —
     * погашение; деньги на счёт при остатке в вашу пользу — полученное
     * погашение, иначе — новый долг взят.
     */
    fun kindFor(outgoing: Boolean, balanceMinor: Long): TxType = when {
        outgoing && balanceMinor < 0 -> TxType.DEBT_REPAY_OUT
        outgoing -> TxType.DEBT_LEND
        balanceMinor > 0 -> TxType.DEBT_REPAY_IN
        else -> TxType.DEBT_BORROW
    }

    /**
     * Kind записи при правке. Пока направление денег не переведено, запись
     * остаётся прежним kind — частично погашенный долг не «переименовывается»
     * в выданный долг из-за изменившегося знака остатка. При смене направления
     * kind выводится заново из направления и знака остатка ([kindFor]).
     */
    fun editKind(
        originalType: TxType,
        directionChanged: Boolean,
        outgoing: Boolean,
        balanceMinor: Long,
    ): TxType = if (!directionChanged) originalType else kindFor(outgoing, balanceMinor)

    /**
     * Знаковая дельта списания: модуль задаёт сумма из формы, знак
     * противоположен остатку. Полное списание обнуляет остаток, частичное —
     * уменьшает модуль. Списание при нулевом остатке долга не меняет ничего:
     * возвращаем 0, иначе ноль «перевернулся» бы в долг обратной стороны.
     */
    fun writeOffDelta(balanceMinor: Long, amountMinor: Long): Long = when {
        balanceMinor == 0L -> 0L
        balanceMinor < 0 -> amountMinor
        else -> -amountMinor
    }

    /**
     * Перепогашение меняет знак: был должником — стал кредитором. Ноль до или
     * после сменой знака не считается — это закрытие или открытие остатка.
     */
    fun flipsSign(before: Long, after: Long): Boolean = before != 0L && after != 0L && (before < 0L) != (after < 0L)

    /** Поле «Погасить» префill — модулем остатка: погашают в сторону нуля. */
    fun repaymentAmount(balanceMinor: Long): Long = abs(balanceMinor)

    /** Срок прошёл раньше начала сегодняшнего дня: сам день ещё не просрочен. */
    fun isOverdue(dueDate: Long, todayStartMillis: Long): Boolean = dueDate < todayStartMillis

    /**
     * Остатки по всем парам «контрагент × валюта». Пустых пар нет: пара
     * появляется, когда по ней есть хотя бы одна операция или корректировка.
     */
    fun balances(deltas: List<Delta>): List<Balance> = deltas
        .groupBy { it.counterpartyId to it.currencyCode }
        .map { (key, rows) -> Balance(key.first, key.second, rows.sumOf { it.deltaMinor }) }

    /** Остаток конкретной пары «контрагент × валюта»; без истории — ноль. */
    fun balanceOf(deltas: List<Delta>, counterpartyId: String, currencyCode: String): Long = deltas
        .filter { it.counterpartyId == counterpartyId && it.currencyCode == currencyCode }
        .sumOf { it.deltaMinor }

    /**
     * Вклады транзакций в остатки долга: не-долговые операции пропускаются,
     * мягко удалённые записи фильтруются здесь же (DAO тоже фильтрует, но
     * расчёт не доверяет вызывающему). Валюта берётся у счёта операции —
     * резолвер получает код по id счёта.
     */
    fun transactionDeltas(
        transactions: List<TransactionEntity>,
        currencyCodeOfAccount: (String) -> String,
    ): List<Delta> = transactions
        .filterNot { it.deleted }
        .mapNotNull { transaction ->
            val type = TxType.fromWire(transaction.type)
            val delta = transactionDelta(type, transaction.amountMinor) ?: return@mapNotNull null
            val counterpartyId = transaction.counterpartyId
            if (counterpartyId.isEmpty()) {
                return@mapNotNull null
            }
            Delta(counterpartyId, currencyCodeOfAccount(transaction.accountId), delta)
        }

    /** Вклады корректировок в остатки долга: знаковая сумма и валюта — внутри записи. */
    fun adjustmentDeltas(adjustments: List<DebtAdjustmentEntity>): List<Delta> = adjustments
        .filterNot { it.deleted }
        .map { Delta(it.counterpartyId, it.currencyCode, it.amountMinor) }

    /**
     * Пары «контрагент × валюта», чей долг закрыт списанием: суммарный вклад
     * пары ноль (расчёты закрыты) и среди её корректировок есть живое
     * списание. Учёт списания в отчётах (countInStats) роли не играет —
     * долг списан независимо от того, попадает ли оно в отчёты. Пары,
     * закрытые деньгами, пометки не требуют: погашение видно в ленте.
     */
    fun pairsClosedByWriteOff(
        deltas: List<Delta>,
        adjustments: List<DebtAdjustmentEntity>,
    ): Set<Pair<String, String>> {
        val settledPairs = deltas
            .groupBy(keySelector = { it.counterpartyId to it.currencyCode }) { it.deltaMinor }
            .filterValues { rows -> rows.sum() == 0L }
            .keys
        val writeOffPairs = adjustments
            .filterNot { it.deleted }
            .filter { DebtAdjustmentKind.fromWire(it.kind) == DebtAdjustmentKind.WRITE_OFF }
            .map { it.counterpartyId to it.currencyCode }
            .toSet()
        return settledPairs intersect writeOffPairs
    }
}
