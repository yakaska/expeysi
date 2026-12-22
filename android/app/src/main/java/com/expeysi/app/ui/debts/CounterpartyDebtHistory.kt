package com.expeysi.app.ui.debts

import androidx.annotation.StringRes
import com.expeysi.app.R
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.DebtCalculator
import com.expeysi.app.domain.DebtCalculator.AllocationRole
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Чистая логика истории контрагента: вид операции, тон и знак строки
 * (направление наличных, а не остаток долга), бегущий остаток после каждой
 * операции, сводки по валютам и статус срока возврата. Здесь нет Compose:
 * расчёт живёт в ViewModel, экран только отображает готовые значения.
 */
object CounterpartyDebtHistory {

    /** Вид долговой операции: транзакции дают первые четыре, корректировки — последние два. */
    enum class DebtOpKind {
        LEND,
        BORROW,
        REPAY_IN,
        REPAY_OUT,
        WRITE_OFF,
        OPENING_BALANCE,
    }

    /** Из долгового типа транзакции: null — тип не долговая операция. */
    fun debtKindOf(type: TxType): DebtOpKind? = when (type) {
        TxType.DEBT_LEND -> DebtOpKind.LEND
        TxType.DEBT_BORROW -> DebtOpKind.BORROW
        TxType.DEBT_REPAY_IN -> DebtOpKind.REPAY_IN
        TxType.DEBT_REPAY_OUT -> DebtOpKind.REPAY_OUT
        else -> null
    }

    /** Из вида корректировки. */
    fun debtKindOf(kind: DebtAdjustmentKind): DebtOpKind = when (kind) {
        DebtAdjustmentKind.OPENING_BALANCE -> DebtOpKind.OPENING_BALANCE
        DebtAdjustmentKind.WRITE_OFF -> DebtOpKind.WRITE_OFF
    }

    /** Направление наличных строки: зелёное «пришли», красное «ушли» или нейтральное. */
    enum class DebtHistoryTone { POSITIVE, NEGATIVE, NEUTRAL }

    /** Знак суммы строки: «+», «−» или null — суммы без знака (наличных нет). */
    enum class DebtHistorySign { PLUS, MINUS }

    /**
     * Семантика строки истории: цвет суммы с иконкой и знак. Карта одна
     * на весь экран: тон идёт от потока наличных.
     */
    data class DebtRowSemantics(val tone: DebtHistoryTone, val sign: DebtHistorySign?)

    /**
     * Тон и знак по виду операции и вкладу в остаток:
     * - выданный долг и отправленное погашение — деньги ушли: минус, красный;
     * - взятый долг и полученное погашение — деньги пришли: плюс, зелёный;
     * - списание — наличных нет: нейтрально и без знака;
     * - начальный остаток — наличных нет: нейтрально, знак по вкладу
     *   (плюс — контрагент должен, минус — должен я).
     */
    fun debtRowSemantics(kind: DebtOpKind, deltaMinor: Long): DebtRowSemantics = when (kind) {
        DebtOpKind.LEND, DebtOpKind.REPAY_OUT -> DebtRowSemantics(
            tone = DebtHistoryTone.NEGATIVE,
            sign = DebtHistorySign.MINUS,
        )
        DebtOpKind.BORROW, DebtOpKind.REPAY_IN -> DebtRowSemantics(
            tone = DebtHistoryTone.POSITIVE,
            sign = DebtHistorySign.PLUS,
        )
        DebtOpKind.WRITE_OFF -> DebtRowSemantics(tone = DebtHistoryTone.NEUTRAL, sign = null)
        DebtOpKind.OPENING_BALANCE -> DebtRowSemantics(
            tone = DebtHistoryTone.NEUTRAL,
            sign = if (deltaMinor >= 0) DebtHistorySign.PLUS else DebtHistorySign.MINUS,
        )
    }

    /** Подпись вида операции: «Долг выдан», «Погашение получено»… */
    @StringRes
    fun debtKindLabelRes(kind: DebtOpKind): Int = when (kind) {
        DebtOpKind.LEND -> R.string.debts_kind_lend
        DebtOpKind.BORROW -> R.string.debts_kind_borrow
        DebtOpKind.REPAY_IN -> R.string.debts_kind_repay_in
        DebtOpKind.REPAY_OUT -> R.string.debts_kind_repay_out
        DebtOpKind.WRITE_OFF -> R.string.debts_kind_write_off
        DebtOpKind.OPENING_BALANCE -> R.string.debts_action_opening_balance
    }

    /**
     * Операция истории в общем виде: долговая транзакция или корректировка.
     * [deltaMinor] — знаковый вклад в остаток долга.
     */
    data class DebtOp(
        val id: String,
        val isAdjustment: Boolean,
        val date: Long,
        val updatedAt: Long,
        val currencyCode: String,
        val kind: DebtOpKind,
        val deltaMinor: Long,
        val note: String,
        /** Срок возврата: только у выданного и взятого долга. */
        val dueDate: Long? = null,
        /** Цель погашения: выдача или заём, который возврат уменьшает (только у REPAY_*). */
        val targetId: String? = null,
    )

    /** Из транзакции: валюта резолвится в ViewModel по счёту. */
    fun transactionOp(transaction: TransactionEntity, currencyCode: String): DebtOp? {
        val type = TxType.fromWire(transaction.type)
        val delta = DebtCalculator.transactionDelta(type, transaction.amountMinor) ?: return null
        val kind = debtKindOf(type) ?: return null
        return DebtOp(
            id = transaction.id,
            isAdjustment = false,
            date = transaction.date,
            updatedAt = transaction.updatedAt,
            currencyCode = currencyCode,
            kind = kind,
            deltaMinor = delta,
            note = transaction.note,
            dueDate = transaction.dueDate,
            targetId = transaction.debtTargetId,
        )
    }

    /** Из корректировки: валюта и знак вклада живут в записи. */
    fun adjustmentOp(adjustment: DebtAdjustmentEntity): DebtOp = DebtOp(
        id = adjustment.id,
        isAdjustment = true,
        date = adjustment.date,
        updatedAt = adjustment.updatedAt,
        currencyCode = adjustment.currencyCode,
        kind = debtKindOf(DebtAdjustmentKind.fromWire(adjustment.kind)),
        deltaMinor = adjustment.amountMinor,
        note = adjustment.note,
    )

    /** Статус срока возврата у строки истории. */
    sealed interface DebtDueStatus {
        /**
         * Долг не закрыт: срок вернули строке как есть, [overdueDays] —
         * число просроченных дней (0 — срок ещё не прошёл).
         */
        data class Open(val overdueDays: Int) : DebtDueStatus

        /**
         * Долг закрыт: [daysDelta] — дней от срока, минус раньше срока,
         * ноль вовремя, плюс позже.
         */
        data class Closed(val daysDelta: Int) : DebtDueStatus
    }

    /** Дней между сроком и закрытием: минус — раньше срока, плюс — позже. */
    fun closedDaysDelta(closingDate: LocalDate, dueDate: LocalDate): Int = ChronoUnit.DAYS.between(dueDate, closingDate).toInt()

    /**
     * Статус срока строки: у закрытого долга — разница от даты закрытия,
     * у открытого — просрочка от сегодня (0 — срок не прошёл).
     */
    fun dueStatus(
        dueDate: LocalDate,
        closingDate: LocalDate?,
        today: LocalDate,
    ): DebtDueStatus = when {
        closingDate != null -> DebtDueStatus.Closed(daysDelta = closedDaysDelta(closingDate, dueDate))
        dueDate < today -> DebtDueStatus.Open(overdueDays = ChronoUnit.DAYS.between(dueDate, today).toInt())
        else -> DebtDueStatus.Open(overdueDays = 0)
    }

    /** Строка истории: операция, остаток долга сразу после неё и статус срока. */
    data class DebtHistoryRow(
        val op: DebtOp,
        /** Остаток пары «контрагент × валюта» после этой операции. */
        val runningBalanceMinor: Long,
        /** Срок возврата: задан только у LEND и BORROW. */
        val dueStatus: DebtDueStatus?,
        /**
         * Остаток самой операции после FIFO-аллокации ([DebtCalculator.allocation]):
         * меньше суммы операции — частично погашен, ноль — погашен полностью,
         * null — запись не открывает долг (погашения, списания, остатки).
         */
        val remainingMinor: Long? = null,
    )

    /** Сводка пары «контрагент × валюта»: остаток и итоги потоков наличных. */
    data class DebtCurrencySummary(
        val currencyCode: String,
        val balanceMinor: Long,
        /** Всего выдано контрагенту. */
        val lentMinor: Long,
        /** Всего получено погашений. */
        val repaidInMinor: Long,
        /** Всего взято у контрагента. */
        val borrowedMinor: Long,
        /** Всего отправлено погашений. */
        val repaidOutMinor: Long,
        /** Последняя операция, обнулившая остаток; null — долг не закрыт. */
        val closingOp: DebtOp?,
    ) {
        val isSettled: Boolean get() = balanceMinor == 0L

        /** Дата закрытия долга: у закрытого пары — дата последней обнулившей операции. */
        val closingDate: Long? get() = closingOp?.date
    }

    /** Результат свёртки истории контрагента. */
    data class DebtHistoryFold(
        /** Строки списка: по убыванию даты, с бегущим остатком в каждой. */
        val rows: List<DebtHistoryRow>,
        /** Сводки по валютам, по убыванию модуля остатка. */
        val summaries: List<DebtCurrencySummary>,
        /** Дата первой операции; null — операций нет. */
        val firstDate: Long?,
        /**
         * Дата полного закрытия долга: последняя по всем валютам дата
         * обнуления, когда все пары закрыты; null — долг открыт или пуст.
         */
        val closingDate: Long?,
    )

    /**
     * Хронологическая свёртка операций: по возрастанию даты (при равенстве
     * — updatedAt, затем id), остаток пары копится по валюте. Список же
     * показывает строки по убыванию — бегущий остаток уже посчитан в каждой.
     */
    fun fold(ops: List<DebtOp>, today: LocalDate, zone: ZoneId): DebtHistoryFold {
        val ordered = ops.sortedWith(compareBy({ it.date }, { it.updatedAt }, { it.id }))
        val remainders = opRemainders(ordered)

        val accumulators = mutableMapOf<String, Accumulator>()
        val runningById = mutableMapOf<String, Long>()
        ordered.forEach { op ->
            val acc = accumulators.getOrPut(op.currencyCode) { Accumulator() }
            acc.add(op)
            runningById[op.id] = acc.balance
        }

        val closingOpByCurrency = accumulators
            .filterValues { it.balance == 0L }
            .mapValues { (_, acc) -> acc.lastZeroOp }

        val summaries = accumulators
            .map { (code, acc) ->
                DebtCurrencySummary(
                    currencyCode = code,
                    balanceMinor = acc.balance,
                    lentMinor = acc.lent,
                    repaidInMinor = acc.repaidIn,
                    borrowedMinor = acc.borrowed,
                    repaidOutMinor = acc.repaidOut,
                    closingOp = closingOpByCurrency[code],
                )
            }
            .sortedByDescending { abs(it.balanceMinor) }

        val rows = ordered.asReversed().map { op ->
            val closingDate = closingOpByCurrency[op.currencyCode]?.date
                ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            DebtHistoryRow(
                op = op,
                runningBalanceMinor = runningById[op.id] ?: 0L,
                dueStatus = op.dueDate
                    ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                    ?.let { dueStatus(it, closingDate, today) },
                remainingMinor = when (op.kind) {
                    DebtOpKind.LEND, DebtOpKind.BORROW -> remainders[op.id]
                    else -> null
                },
            )
        }

        return DebtHistoryFold(
            rows = rows,
            summaries = summaries,
            firstDate = ordered.firstOrNull()?.date,
            closingDate = summaries
                .takeIf { it.isNotEmpty() && it.all(DebtCurrencySummary::isSettled) }
                ?.maxOf { it.closingDate ?: 0L },
        )
    }

    /**
     * Остатки долговых операций после аллокации погашений и списаний:
     * сколько из каждой выданной или взятой суммы ещё не вернулось.
     * Аллокация идёт по открытым долгам своей стороны от старых к свежим
     * ([DebtCalculator.allocation]); погашение со целью гасит цель первой,
     * а излишек к будущей цели — при её открытии. Аллокация только для
     * отображения. Валюты не смешиваются: пары
     * «контрагент × валюта» аллоцируются независимо.
     */
    fun opRemainders(ops: List<DebtOp>): Map<String, Long> = ops
        .groupBy { it.currencyCode }
        .flatMap { (_, pairOps) ->
            DebtCalculator.allocation(
                pairOps.map { op ->
                    DebtCalculator.AllocationEntry(
                        id = op.id,
                        deltaMinor = op.deltaMinor,
                        role = op.allocationRole(),
                        targetId = op.targetId,
                    )
                },
            ).entries
        }
        .associate { it.key to it.value }

    /** Накопитель одной пары «контрагент × валюта» внутри свёртки. */
    private class Accumulator {
        var balance = 0L
        var lent = 0L
        var repaidIn = 0L
        var borrowed = 0L
        var repaidOut = 0L
        var lastZeroOp: DebtOp? = null

        fun add(op: DebtOp) {
            balance += op.deltaMinor
            val amount = abs(op.deltaMinor)
            when (op.kind) {
                DebtOpKind.LEND -> lent += amount
                DebtOpKind.BORROW -> borrowed += amount
                DebtOpKind.REPAY_IN -> repaidIn += amount
                DebtOpKind.REPAY_OUT -> repaidOut += amount
                DebtOpKind.WRITE_OFF, DebtOpKind.OPENING_BALANCE -> Unit
            }
            // Остаток обнулился: последняя такая операция закрывает долг.
            if (balance == 0L) lastZeroOp = op
        }
    }

    /* ------------------- Карточки долгов: группировка строк ------------------- */

    /** Погашение или списание внутри карточки долга и его доля в этом долге. */
    data class DebtLoanEntry(
        /** Оригинальная строка истории: вид и дата берутся из неё. */
        val row: DebtHistoryRow,
        /** Сколько из этой записи пришлось на данный долг: привязка к цели и FIFO. */
        val allocatedMinor: Long,
    )

    /**
     * Карточка одного долга: выдача или заём и всё, что её гасит.
     * [principalMinor] — без знака: модуль вклада выдачи или займа; сумма
     * печатается один раз, в шапке-строке оригинала, второй копии нет.
     */
    data class DebtLoanGroup(
        /** Строка выдачи или займа: она же шапка карточки в UI. */
        val loan: DebtHistoryRow,
        /** Неподписанная сумма долга: модуль вклада выдачи или займа. */
        val principalMinor: Long,
        /** Остаток долга после аллокации погашений и списаний. */
        val outstandingMinor: Long,
        /** Погашения и списания долга, от свежих к старым: как весь список. */
        val entries: List<DebtLoanEntry>,
    ) {
        /** Долг закрыт: остаток после аллокации нулевой. */
        val isSettled: Boolean get() = outstandingMinor <= 0L

        /** Погашенная доля 0..1; пустая сумма считается погашенной целиком. */
        val progress: Float
            get() = if (principalMinor <= 0L) {
                1f
            } else {
                ((principalMinor - outstandingMinor).toFloat() / principalMinor.toFloat()).coerceIn(0f, 1f)
            }
    }

    /** Группировка истории в карточки долгов. */
    data class DebtLoanGroups(
        /** Долги с открытым остатком, в порядке входных строк. */
        val open: List<DebtLoanGroup>,
        /** Погашенные долги: свёрнутая секция с количеством. */
        val settled: List<DebtLoanGroup>,
        /**
         * Строки вне карточек: начальные остатки и погашения или списания,
         * не доставшие своей долей ни одной карточки. Видны обычными строками;
         * излишка у такой строки нет: без долей вся сумма записи вне карточек.
         */
        val unmatched: List<DebtHistoryRow>,
        /**
         * Излишки записей с карточными долями: перепогашение и перелив сверх
         * всех долгов своей пары «контрагент × валюта». Каждый излишек один:
         * строки без карточных долей целиком видны в unmatched и сюда не
         * попадают, а доли внутри карточек излишек не дублируют. Валюты не
         * смешиваются: излишек считается внутри своей пары.
         */
        val residuals: List<DebtUnallocatedResidual> = emptyList(),
    )

    /**
     * Непопавший в долги излишек одной уменьшающей записи. Строка с карточными
     * долями уже видна внутри карточек — здесь только её излишек сверх всех
     * долгов своей пары, включая начальные остатки: у записи без привязки
     * аллокация излишек не списывает ([DebtCalculator.allocation] оставляет
     * сумму без открытых долгов своей стороны нераспределённой), а излишек
     * с привязкой к будущему долгу гасит его при открытии — остаётся видна
     * лишь часть сверх суммы этого долга. Сумма карточных долей записи и
     * [unallocatedMinor] сходится с суммой записи — учёт прослеживается по
     * нетто-остатку. Запись без карточных долей излишка здесь не имеет: она
     * целиком видна строкой [DebtLoanGroups.unmatched], и её нераспределённая
     * сумма — вся сумма записи.
     */
    data class DebtUnallocatedResidual(
        /** Оригинальная строка истории: вид, дата, валюта и сумма записи. */
        val row: DebtHistoryRow,
        /** Излишек сверх всех долгов пары: строго больше нуля, в минорных единицах. */
        val unallocatedMinor: Long,
    )

    /**
     * Группировка строк истории в карточки долгов: один долг — выдача или
     * заём; погашения и списания пристраиваются к долгам своей стороны
     * ([DebtCalculator.allocation], как в [opRemainders]: цель в очереди
     * гасится первой, отложенный к будущей цели излишек — при её открытии,
     * остаток суммы ведёт FIFO от старых долгов к свежим). Доли считаются
     * одним полным прогоном калькулятора: чёрный ящик не меняется, учёт не
     * пересчитывается и не двоится — сумма долей карточки и её остаток
     * сходятся с principal.
     *
     * Вход — отфильтрованные строки [DebtHistoryRow]. Фильтр по валюте
     * безопасен: пары «контрагент × валюта» аллоцируются независимо. Доли и
     * остатки считаются только по поданным строкам: чтобы карточки совпали со
     * свёрткой [fold], набор должен покрывать каждую пару целиком.
     *
     * Классификация: LEND и BORROW — карточки (при нулевом остатке — settled);
     * начальные остатки всегда вне карточек; погашения и списания попадают в
     * карточки, у которых получили ненулевую долю, иначе остаются видимыми
     * строками unmatched. Доли, ушедшие на начальный остаток, карточкам не
     * приписываются и нигде не дублируются. Излишек сверх всех долгов пары
     * (включая начальные остатки) не пропадает: у записи с долями он попадает
     * в [DebtLoanGroups.residuals] с точной суммой, у записи без долей вся
     * сумма и так видна строкой unmatched — каждый излишек виден ровно один
     * раз, а доли с излишком сходятся с суммой записи.
     */
    fun groupLoans(rows: List<DebtHistoryRow>): DebtLoanGroups {
        val chrono = rows.sortedWith(compareBy({ it.op.date }, { it.op.updatedAt }, { it.op.id }))
        // Доли уменьшающих записей: id записи -> пары «долг -> доля»,
        // только для карточных долгов — LEND и BORROW.
        val sharesByEntry = HashMap<String, MutableList<Pair<String, Long>>>()
        // Остатки открывающих записей после полной аллокации: тот же расчёт,
        // что в [opRemainders], поэтому шапка и карточка говорят одно и то же.
        val remainings = HashMap<String, Long>()
        // Излишки уменьшающих записей своей пары: не досталось ни одному долгу,
        // включая начальные остатки.
        val unallocatedByEntry = HashMap<String, Long>()

        chrono.groupBy { it.op.currencyCode }.forEach { (_, pairRows) ->
            val split = pairSplit(pairRows.map { it.op }, openers = { it.kind in loanKinds })
            split.shares.forEach { (id, shares) -> sharesByEntry.getOrPut(id) { ArrayList() }.addAll(shares) }
            split.remainders.forEach { (id, remaining) -> remainings[id] = remaining }
            split.unallocated.forEach { (id, excess) -> unallocatedByEntry[id] = excess }
        }

        // Записи собираются по долгам в хронологии их обработки: обход хронологии
        // детерминирован (HashMap обход не гарантирует), карточка покажет
        // записи от свежих к старым — как весь список.
        val entriesByLoan = HashMap<String, MutableList<DebtLoanEntry>>()
        chrono.forEach { entryRow ->
            sharesByEntry[entryRow.op.id]?.forEach { (loanId, share) ->
                entriesByLoan.getOrPut(loanId) { ArrayList() }.add(DebtLoanEntry(entryRow, share))
            }
        }

        val open = ArrayList<DebtLoanGroup>()
        val settled = ArrayList<DebtLoanGroup>()
        val unmatched = ArrayList<DebtHistoryRow>()
        val residuals = ArrayList<DebtUnallocatedResidual>()
        // Порядок входных строк сохраняется: список показывает от свежих к старым.
        rows.forEach { row ->
            when (row.op.kind) {
                DebtOpKind.LEND, DebtOpKind.BORROW -> {
                    val group = DebtLoanGroup(
                        loan = row,
                        principalMinor = abs(row.op.deltaMinor),
                        outstandingMinor = remainings[row.op.id] ?: 0L,
                        entries = entriesByLoan[row.op.id].orEmpty().asReversed(),
                    )
                    if (group.isSettled) settled.add(group) else open.add(group)
                }
                // Начальный остаток карточки не открывает: он и так виден строкой.
                DebtOpKind.OPENING_BALANCE -> unmatched.add(row)
                else -> {
                    // Погашение или списание с ненулевой долей показывается
                    // внутри карточек своих долей; без доли остаётся строкой
                    // со всей суммой. Излишек сверх всех долгов пары остаётся
                    // видимым ровно один раз и точной суммой.
                    if (sharesByEntry[row.op.id].orEmpty().isEmpty()) {
                        unmatched.add(row)
                    } else {
                        val excess = unallocatedByEntry[row.op.id] ?: 0L
                        if (excess > 0L) residuals.add(DebtUnallocatedResidual(row, excess))
                    }
                }
            }
        }
        return DebtLoanGroups(
            open = open,
            settled = settled,
            unmatched = unmatched,
            residuals = residuals,
        )
    }

    /** Раздел пары «контрагент × валюта»: доли записей и остатки долгов. */
    private data class PairSplit(
        /** Доли уменьшающих записей: id записи → пары «долг → доля», в хронологии. */
        val shares: Map<String, List<Pair<String, Long>>>,
        /** Остатки открывающих записей после полной аллокации, включая нули. */
        val remainders: Map<String, Long>,
        /** Излишек уменьшающих записей сверх всех долгов пары, включая начальные остатки. */
        val unallocated: Map<String, Long>,
    )

    /**
     * Раздел одной пары «контрагент × валюта»: доли уменьшающих записей по
     * открывающим записям и остатки долгов после полной аллокации. Доли
     * отдаёт полный прогон калькулятора ([DebtCalculator.allocate]) — туда
     * входят и отложенные к будущим целям излишки, доля падает тому, кто
     * её принёс, даже если целевой долг открылся позже записи.
     * [openers] сужает, кому доли приписываются: карточки собирают только
     * доли в LEND и BORROW, весь раздел погашения ([repaymentCovers])
     * учитывает и долю в начальный остаток; излишек записи считается по всем
     * её долям, включая непопавшие в карточки.
     */
    private fun pairSplit(ops: List<DebtOp>, openers: (DebtOp) -> Boolean): PairSplit {
        val opsById = ops.associateBy { it.id }
        val result = DebtCalculator.allocate(ops.map { it.allocationEntry() })
        val shares = HashMap<String, MutableList<Pair<String, Long>>>()
        val consumed = HashMap<String, Long>()
        result.shares.forEach { share ->
            consumed[share.reducerId] = (consumed[share.reducerId] ?: 0L) + share.amountMinor
            val opener = opsById[share.loanId]
            if (opener != null && openers(opener)) {
                shares.getOrPut(share.reducerId) { ArrayList() }.add(share.loanId to share.amountMinor)
            }
        }
        val unallocated = HashMap<String, Long>()
        ops.forEach { op ->
            if (op.allocationRole().isOpener) return@forEach
            // Не доставшееся ни одному долгу пары — излишек записи: он не ниже
            // нуля, аллокация не списывает больше суммы записи. Учёт не меняется:
            // излишек только показывается, а не пересчитывается.
            val excess = abs(op.deltaMinor) - (consumed[op.id] ?: 0L)
            if (excess > 0L) unallocated[op.id] = excess
        }
        return PairSplit(shares, result.remainders, unallocated)
    }

    /** Долг или начальный остаток, который гасило погашение, и доля платежа в нём. */
    data class DebtRepaymentCover(
        /** Сама открывающая запись: id, вид, дата и вклад в остаток пары. */
        val debt: DebtOp,
        /** Сколько из погашения пришлось на этот долг. */
        val coveredMinor: Long,
    )

    /**
     * Весь раздел одного погашения по долгам своей пары «контрагент × валюта»:
     * каждый долг, который платёж гасил, с непустой долей платежа — аллокация
     * идёт FIFO и по целям, включая начальный остаток, долю в котором карточки
     * не показывают. Подтверждение отмены погашения называет весь раздел: платёж
     * один, удаление вернёт доли всех долгов. Свёртка долей требует
     * хронологии пары (дата, updatedAt, id), а вход подаётся от свежих к
     * старым, как показывает свёртка истории, — порядок восстанавливается
     * здесь. Долги называются в порядке гашения: целевой долг первым
     * ([DebtOp.targetId]), остаток суммы — FIFO от старых к свежим; доля,
     * отложенная к будущему долгу, названа в разделе тем же порядком — цель
     * первой, хоть погашена она и по открытии долга.
     * Не погашение и неизвестная запись раздела не имеют.
     */
    fun repaymentCovers(ops: List<DebtOp>, repaymentId: String): List<DebtRepaymentCover> {
        val repayment = ops.firstOrNull { it.id == repaymentId }
            ?.takeIf { it.kind == DebtOpKind.REPAY_IN || it.kind == DebtOpKind.REPAY_OUT }
            ?: return emptyList()
        val pairOps = ops.filter { it.currencyCode == repayment.currencyCode }
            .sortedWith(compareBy({ it.date }, { it.updatedAt }, { it.id }))
        val opsById = pairOps.associateBy { it.id }
        val covers = pairSplit(pairOps, openers = { true }).shares[repaymentId]
            .orEmpty()
            .mapNotNull { (debtId, coveredMinor) ->
                opsById[debtId]?.let { DebtRepaymentCover(it, coveredMinor) }
            }
        // Доли делятся FIFO-порядком хронологии, а цель гасится до очереди:
        // раздел называет её первой, остальное — как гасилось.
        val targetId = repayment.targetId ?: return covers
        val (targeted, rest) = covers.partition { it.debt.id == targetId }
        return targeted + rest
    }

    /** Открывающая запись: держит остаток, к которому привязана аллокация. */
    private val DebtCalculator.AllocationRole.isOpener: Boolean
        get() = this == AllocationRole.OPEN_THEIR || this == AllocationRole.OPEN_MINE

    private val loanKinds: Set<DebtOpKind> = setOf(DebtOpKind.LEND, DebtOpKind.BORROW)
}

/* ------------------- Явная привязка погашения к долгу ------------------- */

/** Роль операции в FIFO-аллокации: вид записи и знак её вклада в остаток. */
internal fun DebtOp.allocationRole(): DebtCalculator.AllocationRole = when (kind) {
    DebtOpKind.LEND -> DebtCalculator.AllocationRole.OPEN_THEIR
    DebtOpKind.BORROW -> DebtCalculator.AllocationRole.OPEN_MINE
    DebtOpKind.REPAY_IN -> DebtCalculator.AllocationRole.REDUCE_THEIR
    DebtOpKind.REPAY_OUT -> DebtCalculator.AllocationRole.REDUCE_MINE
    // Начальный остаток открывает свою сторону; списание гасит свою.
    DebtOpKind.OPENING_BALANCE ->
        if (deltaMinor >= 0) DebtCalculator.AllocationRole.OPEN_THEIR else DebtCalculator.AllocationRole.OPEN_MINE
    DebtOpKind.WRITE_OFF ->
        if (deltaMinor < 0) DebtCalculator.AllocationRole.REDUCE_THEIR else DebtCalculator.AllocationRole.REDUCE_MINE
}

/** Запись аллокации из операции: тот же чёрный ящик, что и в [CounterpartyDebtHistory.opRemainders]. */
internal fun DebtOp.allocationEntry(): DebtCalculator.AllocationEntry = DebtCalculator.AllocationEntry(
    id = id,
    deltaMinor = deltaMinor,
    role = allocationRole(),
    targetId = targetId,
)

/**
 * Долги, которым погашение [repaymentId] может быть привязано явно: договор
 * для UI-пира, запись делает [CounterpartyViewModel.applyToDebt].
 *
 * Вход — строки истории одного контрагента (экран уже одного человека), а
 * «тот же человек» перепроверяется по записи при записи: у [DebtOp] нет
 * поля контрагента. Строки [DebtHistoryRow] даёт [CounterpartyDebtHistory.fold].
 *
 * Правила отбора:
 * - погашение — REPAY_IN или REPAY_OUT без существующей цели: привязку не
 *   перевязывают и не снимают, поэтому у целевого погашения список пуст;
 * - кандидат — открытый долг своей стороны и той же валюты: LEND для
 *   REPAY_IN, BORROW для REPAY_OUT, с остатком после аллокации;
 * - привязка обязана реально менять аллокацию: прогон чёрного ящика
 *   [DebtCalculator.allocation] до и после привязки обязан отличаться.
 *   Поэтому долг — голова очереди FIFO (платёж и так идёт ему первым,
 *   в том числе единственный открытый долг) — целью не становится.
 *
 * Долг, датированный ПОЗЖЕ платежа, тоже кандидат — и именно через него
 * применяется нераспределённый излишек: аллокация откладывает излишек
 * платежа сверх старых долгов стороны и гасит им будущую цель при её
 * открытии, не выше суммы самого долга ([DebtCalculator.allocate]). Без
 * излишка будущий долг откладывать нечего и целью не становится. Излишек
 * сверх суммы цели остаётся видимым излишком
 * ([CounterpartyDebtHistory.DebtLoanGroups.residuals]).
 *
 * Результат — от старых долгов к свежим, как очередь аллокации.
 */
internal fun eligibleDebtTargets(rows: List<DebtHistoryRow>, repaymentId: String): List<DebtHistoryRow> {
    val repayment = rows.firstOrNull { it.op.id == repaymentId } ?: return emptyList()
    // Уже привязано: существующая цель не перевязывается и не снимается.
    if (repayment.op.targetId != null) return emptyList()
    val loanKind = when (repayment.op.kind) {
        DebtOpKind.REPAY_IN -> DebtOpKind.LEND
        DebtOpKind.REPAY_OUT -> DebtOpKind.BORROW
        else -> return emptyList()
    }
    // Аллокация ведётся внутри пары «контрагент × валюта»: порядок — как в
    // свёртке (дата, updatedAt, id), пары друг друга не задевают.
    val pair = rows
        .filter { it.op.currencyCode == repayment.op.currencyCode }
        .sortedWith(compareBy({ it.op.date }, { it.op.updatedAt }, { it.op.id }))
    val entries = pair.map { it.op.allocationEntry() }
    val repaymentIndex = pair.indexOfFirst { it.op.id == repaymentId }
    val withoutTarget = DebtCalculator.allocation(entries)
    return pair
        .filter { it.op.kind == loanKind && (it.remainingMinor ?: 0L) > 0L }
        .filter { target ->
            // Реальная смена раскладки: цель получает долю платежа раньше
            // очереди, у остальных долгов раскладка едет — иначе цель
            // «на бумаге» и списка нет.
            val withTarget = DebtCalculator.allocation(
                entries.mapIndexed { index, entry ->
                    if (index == repaymentIndex) entry.copy(targetId = target.op.id) else entry
                },
            )
            withTarget != withoutTarget
        }
}
