package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** Вид операции в истории долга: выдача/получение, погашение, зачёт, списание. */
internal enum class DebtHistoryKind {
    Issue,
    Repayment,
    Offset,
    WriteOff,
}

internal enum class DebtProgressKind {
    Paid,
    Closed,
}

internal data class DebtProgress(
    val settledMinor: Long,
    val originalMinor: Long,
    val fraction: Float,
    val kind: DebtProgressKind,
)

internal data class DebtHistoryEntry(
    val event: DebtEventSummary,
    val kind: DebtHistoryKind,
    val primary: Boolean,
    val amountMinor: Long,
    val currency: String,
    val accountName: String?,
)

/** Всё, что экран долга показывает по данным долга, событий и справочника счетов. */
internal data class DebtDetailModel(
    val originalSide: DebtSide,
    val currentSide: DebtSide?,
    val closed: Boolean,
    val remainingMinor: Long,
    val openingDate: LocalDate?,
    val openingAccountName: String?,
    val progress: DebtProgress?,
    val history: List<DebtHistoryEntry>,
    /** Направление, по которому красятся погашения: текущее, а у закрытого — исходное. */
    val repaymentSide: DebtSide,
    val originalDirectionDiffers: Boolean,
    val showOverdue: Boolean,
)

/**
 * Чистая модель карточки долга. Сумма и направление текущего остатка считаются
 * по DebtSummary; исходная сумма, дата, счёт и история — по событиям.
 */
internal object DebtDetailBuilder {

    fun build(
        debt: DebtSummary,
        events: List<DebtEventSummary>,
        accounts: List<AccountSummary>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): DebtDetailModel {
        val debtEvents = events.filter { event -> event.debtMovements.any { it.debtId == debt.id } }
        val initial = debtEvents
            .filter { isInitialDebtEvent(it.type) }
            .minWithOrNull(compareBy<DebtEventSummary> { it.date }.thenBy { it.id.toString() })
        val initialMovement = initial?.debtMovements?.firstOrNull { it.debtId == debt.id }
        val originalMinor = initialMovement?.let { abs(it.amountMinor) }
        val openedAt = initial?.date ?: debt.openingDate
        val openingDate = openedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
        val openingAccountName = initial?.accountMovements
            ?.firstOrNull()
            ?.accountId
            ?.let { accountId -> accounts.firstOrNull { it.id == accountId }?.name }

        val history = debtEvents
            .sortedWith(compareByDescending<DebtEventSummary> { it.date }.thenByDescending { it.id.toString() })
            .mapNotNull { event ->
                val movement = event.debtMovements.firstOrNull { it.debtId == debt.id } ?: return@mapNotNull null
                DebtHistoryEntry(
                    event = event,
                    kind = historyKind(event.type),
                    primary = isInitialDebtEvent(event.type),
                    amountMinor = abs(movement.amountMinor),
                    currency = movement.currency,
                    accountName = event.accountMovements
                        .firstOrNull()
                        ?.accountId
                        ?.let { accountId -> accounts.firstOrNull { it.id == accountId }?.name },
                )
            }

        val closed = debt.closed
        val currentSide = if (closed) null else debt.currentSide ?: debt.originalSide
        val remainingMinor = if (closed) 0L else abs(debt.balanceMinor)
        val relativeBalance = if (debt.originalSide == DebtSide.RECEIVABLE) debt.balanceMinor else -debt.balanceMinor
        val hasWriteOffOrOffset = history.any { it.kind == DebtHistoryKind.Offset || it.kind == DebtHistoryKind.WriteOff }
        val progress = if (originalMinor != null && originalMinor > 0L) {
            val settled = (originalMinor - relativeBalance).coerceIn(0L, originalMinor)
            if (settled > 0L) {
                DebtProgress(
                    settledMinor = settled,
                    originalMinor = originalMinor,
                    fraction = (settled.toFloat() / originalMinor.toFloat()).coerceIn(0f, 1f),
                    kind = if (hasWriteOffOrOffset) DebtProgressKind.Closed else DebtProgressKind.Paid,
                )
            } else {
                null
            }
        } else {
            null
        }

        return DebtDetailModel(
            originalSide = debt.originalSide,
            currentSide = currentSide,
            closed = closed,
            remainingMinor = remainingMinor,
            openingDate = openingDate,
            openingAccountName = openingAccountName,
            progress = progress,
            history = history,
            repaymentSide = if (closed) debt.originalSide else currentSide ?: debt.originalSide,
            originalDirectionDiffers = !closed && currentSide != null && currentSide != debt.originalSide,
            showOverdue = !closed && debt.overdue,
        )
    }

    private fun historyKind(type: EventType): DebtHistoryKind = when (type) {
        EventType.DEBT_REPAYMENT -> DebtHistoryKind.Repayment
        EventType.DEBT_OFFSET -> DebtHistoryKind.Offset
        EventType.DEBT_WRITE_OFF -> DebtHistoryKind.WriteOff
        else -> DebtHistoryKind.Issue
    }
}
