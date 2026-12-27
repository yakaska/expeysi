package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.domain.PeriodBounds
import com.expeysi.app.domain.Periods
import com.expeysi.core.ledger.DebtSide
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Доля контрагента в выбранном направлении. [amountMinor] — модуль
 * исторического остатка на выбранную дату, [debtCount] — число ненулевых
 * долгов этого контрагента на этой стороне (не количество событий).
 */
data class DebtCounterpartyShare(
    val partyId: UUID,
    val name: String?,
    val type: String?,
    val amountMinor: Long,
    val debtCount: Int,
)

/**
 * Снимок долгов в одной валюте на момент [asOfExclusiveMillis] (события
 * строго раньше границы). Суммы — восстановленные по DebtMovement остатки,
 * не исходные суммы и не оборот. Если метаданных долга нет, движение
 * пропускается; валюта и контрагент берутся из DebtSummary. Нулевые остатки
 * не попадают ни в одну сторону и не считаются в debtCount.
 * [asOfExclusiveMillis] == null означает все переданные события (текущий
 * остаток, включая будущие даты). Закрытые долги участвуют как метаданные:
 * их исторический остаток на прошлую дату восстанавливается.
 */
data class DebtAnalyticsSnapshot(
    val currency: String,
    val asOfExclusiveMillis: Long?,
    val receivableMinor: Long,
    val payableMinor: Long,
    val receivableDebtCount: Int,
    val payableDebtCount: Int,
    val receivableShares: List<DebtCounterpartyShare>,
    val payableShares: List<DebtCounterpartyShare>,
) {
    val netMinor: Long get() = receivableMinor - payableMinor
    val grossMinor: Long get() = receivableMinor + payableMinor

    fun shares(direction: DebtSide): List<DebtCounterpartyShare> =
        if (direction == DebtSide.RECEIVABLE) receivableShares else payableShares
}

/**
 * Точка динамики на границе [atMillis] (исключительной): учтены все
 * события с датой строго меньше границы. [date] — локальная дата границы.
 */
data class DebtDynamicsPoint(
    val date: LocalDate,
    val atMillis: Long,
    val receivableMinor: Long,
    val payableMinor: Long,
) {
    val netMinor: Long get() = receivableMinor - payableMinor
}

/** Ряд динамики; [hasData] истинно, только если есть точка с ненулевой стороной. */
data class DebtDynamicsSeries(
    val points: List<DebtDynamicsPoint>,
) {
    val hasData: Boolean get() = points.any { it.receivableMinor != 0L || it.payableMinor != 0L }
}

/**
 * Воспроизводит остатки долгов выбранной валюты по событиям строго раньше
 * [asOfExclusiveMillis]. Движение без известного DebtSummary или с валютой,
 * отличной от валюты долга, пропускается. Валюту и контрагента определяет
 * метаданные долга, а не движение.
 */
private fun replayDebtBalances(
    events: List<DebtEventSummary>,
    debtsById: Map<UUID, DebtSummary>,
    currency: String,
    asOfExclusiveMillis: Long?,
): Map<UUID, Long> {
    val balances = HashMap<UUID, Long>()
    for (event in events) {
        if (asOfExclusiveMillis != null && event.date >= asOfExclusiveMillis) continue
        for (movement in event.debtMovements) {
            val debt = debtsById[movement.debtId] ?: continue
            if (debt.currency != currency || movement.currency != debt.currency) continue
            balances.merge(debt.id, movement.amountMinor, Long::plus)
        }
    }
    return balances
}

/** Снимок выбранной валюты на дату; см. [DebtAnalyticsSnapshot]. */
fun buildDebtAnalyticsSnapshot(
    events: List<DebtEventSummary>,
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    currency: String,
    asOfExclusiveMillis: Long? = null,
): DebtAnalyticsSnapshot {
    val debtsById = debts.associateBy { it.id }
    val partiesById = parties.associateBy { it.id }
    val balances = replayDebtBalances(events, debtsById, currency, asOfExclusiveMillis)
    val receivableByParty = HashMap<UUID, Long>()
    val payableByParty = HashMap<UUID, Long>()
    val receivableCounts = HashMap<UUID, Int>()
    val payableCounts = HashMap<UUID, Int>()
    var receivableMinor = 0L
    var payableMinor = 0L
    var receivableDebtCount = 0
    var payableDebtCount = 0
    for ((debtId, balance) in balances) {
        if (balance == 0L) continue
        val debt = debtsById[debtId] ?: continue
        if (debt.currency != currency) continue
        if (balance > 0L) {
            receivableMinor += balance
            receivableDebtCount++
            receivableByParty.merge(debt.partyId, balance, Long::plus)
            receivableCounts.merge(debt.partyId, 1, Int::plus)
        } else {
            val amount = abs(balance)
            payableMinor += amount
            payableDebtCount++
            payableByParty.merge(debt.partyId, amount, Long::plus)
            payableCounts.merge(debt.partyId, 1, Int::plus)
        }
    }

    fun shares(
        amounts: Map<UUID, Long>,
        counts: Map<UUID, Int>,
    ): List<DebtCounterpartyShare> = amounts.map { (partyId, amount) ->
        val party = partiesById[partyId]
        DebtCounterpartyShare(
            partyId = partyId,
            name = resolvedPartyName(party),
            type = party?.type,
            amountMinor = amount,
            debtCount = counts.getValue(partyId),
        )
    }.sortedWith(
        compareByDescending<DebtCounterpartyShare> { it.amountMinor }
            .thenBy { it.name?.lowercase(Locale.ROOT).orEmpty() }
            .thenBy { it.partyId.toString() },
    )

    return DebtAnalyticsSnapshot(
        currency = currency,
        asOfExclusiveMillis = asOfExclusiveMillis,
        receivableMinor = receivableMinor,
        payableMinor = payableMinor,
        receivableDebtCount = receivableDebtCount,
        payableDebtCount = payableDebtCount,
        receivableShares = shares(receivableByParty, receivableCounts),
        payableShares = shares(payableByParty, payableCounts),
    )
}

/**
 * Динамика долгов выбранной валюты за [startMillis, endExclusiveMillis).
 * Все события раньше границы точки учитываются накопительно; события до
 * начала периода входят в базовый остаток. Точки стоят на локальных концах
 * календарных бакетов: до ~62 дневных, недельных (с понедельника) или
 * месячных (с шагом по месяцам для очень длинных периодов). Последняя точка
 * всегда ровно на конце периода. Пустой или перевёрнутый период даёт пустой
 * ряд. Ряд без ненулевых точек возвращается, но [DebtDynamicsSeries.hasData]
 * ложно.
 */
fun buildDebtDynamics(
    events: List<DebtEventSummary>,
    debts: List<DebtSummary>,
    currency: String,
    startMillis: Long,
    endExclusiveMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): DebtDynamicsSeries {
    if (endExclusiveMillis <= startMillis) return DebtDynamicsSeries(emptyList())
    val startDate = Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDate()
    val endDate = Instant.ofEpochMilli(endExclusiveMillis).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(startDate, endDate)
    val boundaries = when {
        days <= MAX_DAILY_DAYS -> dailyBoundaries(startMillis, endExclusiveMillis, startDate, zone)
        days <= MAX_WEEKLY_DAYS -> weeklyBoundaries(startMillis, endExclusiveMillis, startDate, zone)
        else -> monthlyBoundaries(startMillis, endExclusiveMillis, startDate, endDate, zone)
    }
    val debtsById = debts.associateBy { it.id }
    val points = boundaries.map { at ->
        val balances = replayDebtBalances(events, debtsById, currency, at)
        var receivableMinor = 0L
        var payableMinor = 0L
        for (balance in balances.values) {
            if (balance > 0L) {
                receivableMinor += balance
            } else if (balance < 0L) {
                payableMinor += abs(balance)
            }
        }
        DebtDynamicsPoint(
            date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate(),
            atMillis = at,
            receivableMinor = receivableMinor,
            payableMinor = payableMinor,
        )
    }
    return DebtDynamicsSeries(points = points)
}

/**
 * Границы календарного периода аналитики для [anchorEpochDay]: DAY, WEEK
 * (с понедельника), MONTH, QUARTER, HALF_YEAR, YEAR — через [Periods.unit].
 * ALL — от начала местного дня самого раннего события (или дня [nowMillis],
 * если событий нет) до [nowMillis] исключительно. Если события датированы
 * будущим, [latestEventMillis] расширяет конец периода, чтобы они вошли в
 * «всё время»; без него учитывается хотя бы самое раннее будущее событие.
 * Это согласуется с текущими остатками: будущая запись уже влияет на них.
 */
fun debtAnalyticsPeriodBounds(
    unit: HistoryPeriod,
    anchorEpochDay: Long,
    zone: ZoneId = ZoneId.systemDefault(),
    nowMillis: Long = System.currentTimeMillis(),
    earliestEventMillis: Long? = null,
    latestEventMillis: Long? = null,
): PeriodBounds {
    if (unit != HistoryPeriod.ALL) {
        return Periods.unit(unit, LocalDate.ofEpochDay(anchorEpochDay), zone)
    }
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val earliestDate = earliestEventMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
    // Нет смысла начинать «всё время» в будущем: если раннее событие ещё
    // впереди, берём сегодняшний день, а конец расширяем до события.
    val startDate = earliestDate?.takeIf { it.isBefore(today) } ?: today
    fun inclusiveEnd(value: Long?): Long = value?.let {
        if (it == Long.MAX_VALUE) it else it + 1L
    } ?: Long.MIN_VALUE
    return PeriodBounds(
        startMillis = startDate.atStartOfDay(zone).toInstant().toEpochMilli(),
        endMillisExclusive = maxOf(nowMillis, inclusiveEnd(earliestEventMillis), inclusiveEnd(latestEventMillis)),
    )
}

/**
 * Сдвиг якоря периода на [delta] календарных единиц. Для ALL якорь не
 * используется и возвращается без изменений. Месяцы считаются как в
 * LocalDate.plusMonths (31 января + 1 месяц = 28/29 февраля).
 */
fun shiftDebtAnalyticsAnchor(unit: HistoryPeriod, anchorEpochDay: Long, delta: Int): Long {
    val date = LocalDate.ofEpochDay(anchorEpochDay)
    val shifted = when (unit) {
        HistoryPeriod.DAY -> date.plusDays(delta.toLong())
        HistoryPeriod.WEEK -> date.plusWeeks(delta.toLong())
        HistoryPeriod.MONTH -> date.plusMonths(delta.toLong())
        HistoryPeriod.QUARTER -> date.plusMonths(3L * delta)
        HistoryPeriod.HALF_YEAR -> date.plusMonths(6L * delta)
        HistoryPeriod.YEAR -> date.plusYears(delta.toLong())
        HistoryPeriod.ALL -> date
    }
    return shifted.toEpochDay()
}

private const val MAX_DAILY_DAYS = 61L
private const val MAX_WEEKLY_DAYS = 427L

private fun dailyBoundaries(
    startMillis: Long,
    endExclusiveMillis: Long,
    startDate: LocalDate,
    zone: ZoneId,
): List<Long> {
    val boundaries = ArrayList<Long>()
    var date = startDate.plusDays(1)
    while (true) {
        val at = date.atStartOfDay(zone).toInstant().toEpochMilli()
        if (at >= endExclusiveMillis) break
        if (at > startMillis) boundaries += at
        date = date.plusDays(1)
    }
    boundaries += endExclusiveMillis
    return boundaries
}

private fun weeklyBoundaries(
    startMillis: Long,
    endExclusiveMillis: Long,
    startDate: LocalDate,
    zone: ZoneId,
): List<Long> {
    val boundaries = ArrayList<Long>()
    var date = startDate.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
    if (date.atStartOfDay(zone).toInstant().toEpochMilli() <= startMillis) {
        date = date.plusWeeks(1)
    }
    while (true) {
        val at = date.atStartOfDay(zone).toInstant().toEpochMilli()
        if (at >= endExclusiveMillis) break
        boundaries += at
        date = date.plusWeeks(1)
    }
    boundaries += endExclusiveMillis
    return boundaries
}

private fun monthlyBoundaries(
    startMillis: Long,
    endExclusiveMillis: Long,
    startDate: LocalDate,
    endDate: LocalDate,
    zone: ZoneId,
): List<Long> {
    val boundaries = ArrayList<Long>()
    val firstMonth = startDate.withDayOfMonth(1)
    val endMonth = endDate.withDayOfMonth(1)
    val totalMonths = ChronoUnit.MONTHS.between(firstMonth, endMonth)
    // Шаг по месяцам не даёт длинному периоду разрастись больше чем до ~61 точки.
    val step = ((totalMonths + 60) / 61).coerceAtLeast(1L)
    var date = firstMonth
    while (date.atStartOfDay(zone).toInstant().toEpochMilli() <= startMillis) {
        date = date.plusMonths(step)
    }
    while (true) {
        val at = date.atStartOfDay(zone).toInstant().toEpochMilli()
        if (at >= endExclusiveMillis) break
        boundaries += at
        date = date.plusMonths(step)
    }
    boundaries += endExclusiveMillis
    return boundaries
}
