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
 * простой FIFO. Цель из будущего (открывается позже платежа) тоже
 * поддержана: излишек платежа сверх старых долгов стороны откладывается до
 * её открытия и гасит её с самого старта, не выше суммы долга
 * ([allocate]) — раскладка, а не учёт: нетто-остатки пар не трогаются.
 * Приложению по-прежнему достаточно остатка отношений с контрагентом,
 * а не учёта по каждому займу. Для отображения ([allocate]) строится
 * аллокация на лету: сколько из каждой выданной или взятой суммы ещё
 * не вернулось и куда ушли доли погашений.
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
     * Доля аллокации: сколько из уменьшающей записи ушло на конкретный долг.
     */
    data class AllocationShare(
        /** Id уменьшающей записи: погашение или списание. */
        val reducerId: String,
        /** Id долга: открывающая запись, которой досталась доля. */
        val loanId: String,
        /** Доля записи в этом долге: строго больше нуля. */
        val amountMinor: Long,
        /**
         * Доля отложена до открытия долга: цель не встречалась к моменту
         * платежа и открылась позже — излишек подождал её в очереди переносов.
         */
        val deferred: Boolean,
    )

    /**
     * Полный результат аллокации: остатки и перекачки денег. [shares] — все
     * доли уменьшающих записей в порядке обработки записей, включая доли в
     * начальные остатки: по нему сумма долей записи и её излишек сходятся
     * с суммой самой записи.
     */
    data class AllocationResult(
        /** Остаток по id открывающих записей, включая полностью погашенные (ноль). */
        val remainders: Map<String, Long>,
        /** Доли уменьшающих записей по долгам, в порядке гашения. */
        val shares: List<AllocationShare>,
    )

    /**
     * Остатки открытых долгов после FIFO-аллокации погашений и списаний —
     * только для отображения строк истории. Записи подаются в хронологическом
     * порядке свёртки истории (дата, затем updatedAt, затем id): уменьшающие
     * записи гасят открытые долги своей стороны от самого старого к свежим.
     * Уменьшающая запись с целью ([AllocationEntry.targetId]) гасит сначала
     * свою цель, где бы та ни стояла в очереди своей стороны, а остаток
     * суммы продолжает общий FIFO. Цель из будущего, ещё не встречавшаяся
     * записи, излишек не теряет: он откладывается до её открытия и гасит
     * долг с самого старта, не выше суммы самого долга
     * ([allocate]); цели в очереди нет (чужая сторона или уже погашена) —
     * привязка игнорируется, работает обычный FIFO.
     * Переплата и смешение сторон в одной валюте остатки строк не трогают:
     * излишек без отложенной цели пропадает и ниже нуля остаток не опускается.
     *
     * Возвращает остаток по id открывающих записей, включая полностью
     * погашенные (ноль); уменьшающие записи остатка не имеют и не включаются.
     */
    fun allocation(entries: List<AllocationEntry>): Map<String, Long> = allocate(entries).remainders

    /**
     * Полная аллокация: остатки долгов и доли уменьшающих записей. Правила
     * те же, что в [allocation]; доли называют, куда именно ушла каждая
     * уменьшающая запись — в очередь своей стороны или в отложенную цель
     * из будущего. Излишек сверх всех долгов своей стороны (и сверх
     * отложенных целей) ни в остатки, ни в доли не попадает.
     */
    fun allocate(entries: List<AllocationEntry>): AllocationResult {
        val openTheirs = ArrayDeque<AllocationEntry>()
        val openMine = ArrayDeque<AllocationEntry>()
        val remaining = mutableMapOf<String, Long>()
        val shares = ArrayList<AllocationShare>()
        // Отложенный излишек: id ещё не встреченной цели → очередь переносов
        // («кто принёс и сколько») в хронологическом порядке записей.
        val carriedTheirs = HashMap<String, ArrayDeque<CarriedExcess>>()
        val carriedMine = HashMap<String, ArrayDeque<CarriedExcess>>()
        // Долги, чья открывающая запись уже прошла: излишек к ним больше
        // не откладывается — цель либо в очереди, либо уже закрыта.
        val opened = HashSet<String>()
        entries.forEach { entry ->
            when (entry.role) {
                AllocationRole.OPEN_THEIR ->
                    openDebt(entry, openTheirs, remaining, shares, carriedTheirs, opened)
                AllocationRole.OPEN_MINE ->
                    openDebt(entry, openMine, remaining, shares, carriedMine, opened)
                AllocationRole.REDUCE_THEIR ->
                    reduce(entry, openTheirs, remaining, shares, carriedTheirs, opened)
                AllocationRole.REDUCE_MINE ->
                    reduce(entry, openMine, remaining, shares, carriedMine, opened)
            }
        }
        return AllocationResult(remaining, shares)
    }

    /** Неиспользованный излишек записи, ожидающий открытия своей цели. */
    private class CarriedExcess(val reducerId: String, var amountMinor: Long)

    /**
     * Открывает долг своей стороны: сначала отложенный излишек прошлых
     * записей к этой цели — в порядке их хронологии и не выше суммы самого
     * долга, затем непогашенный остаток встаёт в общую очередь. Хвост
     * переносов сверх долга цели остаётся излишком своих записей: долга
     * больше нет, ниже нуля аллокация не идёт.
     */
    private fun openDebt(
        entry: AllocationEntry,
        openQueue: ArrayDeque<AllocationEntry>,
        remaining: MutableMap<String, Long>,
        shares: MutableList<AllocationShare>,
        carried: MutableMap<String, ArrayDeque<CarriedExcess>>,
        opened: MutableSet<String>,
    ) {
        opened.add(entry.id)
        var openMinor = abs(entry.deltaMinor)
        carried.remove(entry.id)?.let { queue ->
            while (openMinor > 0L && queue.isNotEmpty()) {
                val carrier = queue.first()
                val share = minOf(carrier.amountMinor, openMinor)
                shares.add(AllocationShare(carrier.reducerId, entry.id, share, deferred = true))
                openMinor -= share
                carrier.amountMinor -= share
                if (carrier.amountMinor == 0L) queue.removeFirst()
            }
        }
        remaining[entry.id] = openMinor
        if (openMinor > 0L) openQueue.addLast(entry)
    }

    /**
     * Гасит открытые долги своей стороны. Цель в очереди гасится первой,
     * остаток суммы продолжает общий FIFO. Цель ещё не встречалась (откроется
     * позже): сначала общий FIFO, неиспользованный излишек откладывается
     * до её открытия и гасит долг с самого старта, не выше суммы долга.
     * Цель, уже прошедшая очередь (погашена), или чужой стороны игнорируется:
     * работает и дальше обычный FIFO. Ниже нуля остаток не опускается,
     * излишек без отложенной цели пропадает.
     */
    private fun reduce(
        entry: AllocationEntry,
        openQueue: ArrayDeque<AllocationEntry>,
        remaining: MutableMap<String, Long>,
        shares: MutableList<AllocationShare>,
        carried: MutableMap<String, ArrayDeque<CarriedExcess>>,
        opened: Set<String>,
    ) {
        var left = abs(entry.deltaMinor)
        val targetId = entry.targetId
        if (targetId != null) {
            val targetIndex = openQueue.indexOfFirst { it.id == targetId }
            if (targetIndex >= 0) {
                val targetRemaining = remaining.getValue(targetId)
                val targetShare = minOf(targetRemaining, left)
                if (targetShare > 0L) {
                    shares.add(AllocationShare(entry.id, targetId, targetShare, deferred = false))
                    remaining[targetId] = targetRemaining - targetShare
                    left -= targetShare
                    if (remaining.getValue(targetId) == 0L) openQueue.removeAt(targetIndex)
                }
            }
            // Цели в очереди нет: будущая подождёт излишек, прошедшая и
            // чужая игнорируются — в обоих случаях дальше общий FIFO.
        }
        while (left > 0L) {
            val head = openQueue.firstOrNull() ?: break
            val headRemaining = remaining.getValue(head.id)
            val headShare = minOf(headRemaining, left)
            shares.add(AllocationShare(entry.id, head.id, headShare, deferred = false))
            remaining[head.id] = headRemaining - headShare
            left -= headShare
            if (remaining.getValue(head.id) == 0L) openQueue.removeFirst()
        }
        if (targetId != null && left > 0L && targetId !in opened) {
            carried.getOrPut(targetId) { ArrayDeque() }.addLast(CarriedExcess(entry.id, left))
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
