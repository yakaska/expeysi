package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.LocalDate

@Composable
internal fun debtSideLabel(side: DebtSide?): String = when (side) {
    DebtSide.RECEIVABLE -> stringResource(R.string.debt_direction_receivable)
    DebtSide.PAYABLE -> stringResource(R.string.debt_direction_payable)
    null -> stringResource(R.string.debt_closed_badge)
}

@Composable
internal fun partyTypeLabel(type: String): String = when (type) {
    "PERSON" -> stringResource(R.string.party_type_person)
    "ORGANIZATION" -> stringResource(R.string.party_type_org)
    else -> type
}

@Composable
internal fun debtEventTypeLabel(type: EventType): String = stringResource(
    when (type) {
        EventType.DEBT_OPENING -> R.string.debt_event_opening
        EventType.DEBT_LEND -> R.string.debt_event_lend
        EventType.DEBT_BORROW -> R.string.debt_event_borrow
        EventType.DEBT_REPAYMENT -> R.string.debt_event_repayment
        EventType.DEBT_WRITE_OFF -> R.string.debt_event_write_off
        EventType.DEBT_OFFSET -> R.string.debt_event_offset
        else -> R.string.debt_event_opening
    },
)

internal fun isInitialDebtEvent(type: EventType): Boolean =
    type == EventType.DEBT_OPENING || type == EventType.DEBT_LEND || type == EventType.DEBT_BORROW

@Composable
internal fun DebtCard(
    debt: DebtSummary,
    partyName: String?,
    readOnly: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !readOnly, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partyName ?: stringResource(R.string.debt_party_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (debt.title.isNotBlank()) {
                        Text(
                            text = debt.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (debt.closed) {
                        Text(
                            text = stringResource(R.string.debt_closed_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = debtSideLabel(debt.currentSide),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (debt.currentSide == DebtSide.PAYABLE) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        Text(
                            text = formatMoney(kotlin.math.abs(debt.balanceMinor), debt.currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (!debt.closed) {
                Text(
                    text = stringResource(
                        R.string.accounts_balance_row,
                        formatMoney(debt.balanceMinor, debt.currency),
                        debt.currency,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (debt.partial) {
                    Text(
                        text = stringResource(R.string.debt_partial_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (debt.overdue) {
                    Text(
                        text = stringResource(R.string.debt_overdue_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                debt.dueDate?.let { day ->
                    Text(
                        text = stringResource(
                            R.string.common_day_header_total,
                            stringResource(R.string.debt_due_date),
                            formatOperationDate(LocalDate.ofEpochDay(day)),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PartyAvatar(
    party: PartySummary,
    size: Dp = 32.dp,
) {
    CounterpartyAvatar(name = party.name, type = party.type, size = size, seed = party.id)
}
