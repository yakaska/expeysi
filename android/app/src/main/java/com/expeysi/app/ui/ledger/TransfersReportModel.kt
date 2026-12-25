package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.core.ledger.AllocationRole
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

/** Денежные данные одного перевода: сумма списания включает комиссии, зачисление — уже за их вычетом. */
internal data class TransferRecord(
    val entryId: UUID,
    val date: Long,
    val sourceAccountId: UUID,
    val targetAccountId: UUID,
    val sourceCurrency: String,
    val targetCurrency: String,
    val debitMinor: Long,
    val creditMinor: Long,
    val sourceFeeMinor: Long,
    val targetFeeMinor: Long,
) {
    val isCrossCurrency: Boolean get() = sourceCurrency != targetCurrency

    /** Объём перевода без комиссий: сумма, ушедшая со счёта-источника без его комиссии. */
    val volumeMinor: Long get() = debitMinor - sourceFeeMinor

    fun feesMinorFor(currency: String): Long {
        if (!isCrossCurrency) return if (currency == sourceCurrency) sourceFeeMinor + targetFeeMinor else 0L
        return when (currency) {
            sourceCurrency -> sourceFeeMinor
            targetCurrency -> targetFeeMinor
            else -> 0L
        }
    }

    fun feesByCurrency(): Map<String, Long> = buildMap {
        if (sourceFeeMinor > 0L) put(sourceCurrency, (get(sourceCurrency) ?: 0L) + sourceFeeMinor)
        if (targetFeeMinor > 0L) put(targetCurrency, (get(targetCurrency) ?: 0L) + targetFeeMinor)
    }

    fun matchesAccount(accountId: UUID?): Boolean =
        accountId == null || sourceAccountId == accountId || targetAccountId == accountId
}

internal fun DebtEventSummary.toTransferRecord(): TransferRecord? {
    val source = accountMovements.firstOrNull { it.amountMinor < 0L } ?: return null
    val target = accountMovements.firstOrNull { it.amountMinor > 0L } ?: return null
    val fees = allCategoryAllocations.filter {
        it.role == AllocationRole.SOURCE_FEE || it.role == AllocationRole.TARGET_FEE
    }
    val sourceFee = fees.filter { it.role == AllocationRole.SOURCE_FEE }.sumOf { it.amountMinor }
    val targetFee = fees.filter { it.role == AllocationRole.TARGET_FEE }.sumOf { it.amountMinor }
    return TransferRecord(
        entryId = id,
        date = date,
        sourceAccountId = source.accountId,
        targetAccountId = target.accountId,
        sourceCurrency = source.currency,
        targetCurrency = target.currency,
        debitMinor = -source.amountMinor,
        creditMinor = target.amountMinor,
        sourceFeeMinor = sourceFee,
        targetFeeMinor = targetFee,
    )
}

internal fun List<DebtEventSummary>.toTransferRecords(): List<TransferRecord> = mapNotNull { it.toTransferRecord() }

internal fun List<TransferRecord>.filterByAccount(accountId: UUID?): List<TransferRecord> =
    filter { it.matchesAccount(accountId) }

internal data class TransferDirectionAggregate(
    val sourceAccountId: UUID,
    val targetAccountId: UUID,
    val currency: String,
    val volumeMinor: Long,
    val transferCount: Int,
    val feesMinor: Long,
)

internal data class TransferAccountTotal(
    val accountId: UUID,
    val totalMinor: Long,
)

internal data class TransferSummary(
    val volumeMinor: Long,
    val debitsMinor: Long,
    val creditsMinor: Long,
    val feesMinor: Long,
    val transferCount: Int,
) {
    /** Сегменты «зачислено + комиссии» корректно складываются в списание. */
    val feesReconcileWithDebits: Boolean
        get() = debitsMinor > 0L && debitsMinor == creditsMinor + feesMinor
}

internal data class TransferAnalytics(
    val currency: String,
    val summary: TransferSummary,
    val flows: List<TransferDirectionAggregate>,
    val sourceTotals: List<TransferAccountTotal>,
    val targetTotals: List<TransferAccountTotal>,
    val crossCurrencyCount: Int,
)

/**
 * Аналитика переводов в одной валюте. Межвалютные переводы не складываются
 * с одновалютными: их номиналы несопоставимы без курса, поэтому они только
 * учитываются счётчиком и остаются доступными в истории.
 */
internal fun buildTransferAnalytics(
    records: List<TransferRecord>,
    currency: String,
): TransferAnalytics {
    val sameCurrency = records.filter {
        !it.isCrossCurrency && it.sourceCurrency == currency && it.targetCurrency == currency
    }
    val flows = sameCurrency
        .groupBy { it.sourceAccountId to it.targetAccountId }
        .map { (route, rows) ->
            TransferDirectionAggregate(
                sourceAccountId = route.first,
                targetAccountId = route.second,
                currency = currency,
                volumeMinor = rows.sumOf { it.volumeMinor },
                transferCount = rows.size,
                feesMinor = rows.sumOf { it.sourceFeeMinor + it.targetFeeMinor },
            )
        }
        .sortedWith(
            compareByDescending<TransferDirectionAggregate> { it.volumeMinor }
                .thenBy { it.sourceAccountId.toString() }
                .thenBy { it.targetAccountId.toString() },
        )
    val sourceTotals = flows
        .groupBy { it.sourceAccountId }
        .map { (accountId, rows) -> TransferAccountTotal(accountId, rows.sumOf { it.volumeMinor }) }
        .sortedWith(
            compareByDescending<TransferAccountTotal> { it.totalMinor }
                .thenBy { it.accountId.toString() },
        )
    val targetTotals = flows
        .groupBy { it.targetAccountId }
        .map { (accountId, rows) -> TransferAccountTotal(accountId, rows.sumOf { it.volumeMinor }) }
        .sortedWith(
            compareByDescending<TransferAccountTotal> { it.totalMinor }
                .thenBy { it.accountId.toString() },
        )
    return TransferAnalytics(
        currency = currency,
        summary = TransferSummary(
            volumeMinor = sameCurrency.sumOf { it.volumeMinor },
            debitsMinor = sameCurrency.sumOf { it.debitMinor },
            creditsMinor = sameCurrency.sumOf { it.creditMinor },
            feesMinor = sameCurrency.sumOf { it.sourceFeeMinor + it.targetFeeMinor },
            transferCount = sameCurrency.size,
        ),
        flows = flows,
        sourceTotals = sourceTotals,
        targetTotals = targetTotals,
        crossCurrencyCount = records.count { it.isCrossCurrency },
    )
}

/**
 * Доля комиссий от суммы списаний (включая комиссии источника): это единая
 * база процента во всём отчёте. Для нулевой суммы списаний возвращает null.
 */
internal fun transferFeePercentOfDebited(
    feesMinor: Long,
    debitsMinor: Long,
    locale: Locale = Locale.getDefault(),
): String? {
    if (debitsMinor <= 0L || feesMinor < 0L) return null
    val ratio = BigDecimal.valueOf(feesMinor)
        .divide(BigDecimal.valueOf(debitsMinor), 4, RoundingMode.HALF_UP)
    return NumberFormat.getPercentInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(ratio)
}

internal enum class TransferBucketSize { DAY, WEEK, MONTH }

internal fun chooseTransferBucketSize(first: LocalDate?, last: LocalDate?): TransferBucketSize {
    if (first == null || last == null) return TransferBucketSize.MONTH
    val days = ChronoUnit.DAYS.between(first, last) + 1L
    return when {
        days <= 31L -> TransferBucketSize.DAY
        days <= 180L -> TransferBucketSize.WEEK
        else -> TransferBucketSize.MONTH
    }
}

internal data class TransferDynamicsBucket(
    val start: LocalDate,
    val currency: String,
    val debitsMinor: Long,
    val creditsMinor: Long,
    val feesMinor: Long,
    val count: Int,
)

internal fun buildTransferDynamics(
    records: List<TransferRecord>,
    currency: String,
    size: TransferBucketSize,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TransferDynamicsBucket> {
    val sameCurrency = records.filter {
        !it.isCrossCurrency && it.sourceCurrency == currency && it.targetCurrency == currency
    }
    return sameCurrency
        .groupBy { bucketStart(Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate(), size) }
        .map { (start, rows) ->
            TransferDynamicsBucket(
                start = start,
                currency = currency,
                debitsMinor = rows.sumOf { it.debitMinor },
                creditsMinor = rows.sumOf { it.creditMinor },
                feesMinor = rows.sumOf { it.sourceFeeMinor + it.targetFeeMinor },
                count = rows.size,
            )
        }
        .sortedBy { it.start }
}

internal fun bucketStart(date: LocalDate, size: TransferBucketSize): LocalDate = when (size) {
    TransferBucketSize.DAY -> date
    TransferBucketSize.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    TransferBucketSize.MONTH -> date.withDayOfMonth(1)
}
