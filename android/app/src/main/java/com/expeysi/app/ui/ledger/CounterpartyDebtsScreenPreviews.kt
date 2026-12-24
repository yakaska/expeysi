package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtMovementSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

private val CP_PREVIEW_LOCALE: Locale = Locale.forLanguageTag("ru-RU")
private val cpParty = UUID.fromString("00000000-0000-0000-0000-000000000301")
private val cpCard = UUID.fromString("00000000-0000-0000-0000-000000000302")
private val cpCash = UUID.fromString("00000000-0000-0000-0000-000000000303")

private fun cpMillis(day: Int): Long =
    LocalDate.of(2026, 12, day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun cpAccount(id: UUID, name: String) = AccountSummary(
    id = id,
    name = name,
    currency = "RUB",
    iconKey = "",
    colorKey = "blue",
    archived = false,
    balanceMinor = 0L,
    used = true,
)

private data class CpFixture(
    val party: PartySummary,
    val debts: List<DebtSummary>,
    val events: List<DebtEventSummary>,
)

private fun cpFixture(includeClosed: Boolean = false, mutual: Boolean = false): CpFixture {
    val party = PartySummary(cpParty, "Анна Петрова", "PERSON", "", false)
    val newest = cpDebt(DebtSide.RECEIVABLE, 100_0000L, 20, title = "Поездка в Казань", dueDay = 31)
    val partial = cpDebt(
        DebtSide.RECEIVABLE,
        300_0000L,
        12,
        partial = true,
        title = "",
        dueDay = 20,
        overdue = true,
    )
    val payable = cpDebt(DebtSide.PAYABLE, 80_0000L, 8, title = "За билеты", dueDay = 28)
    val closed = cpDebt(DebtSide.RECEIVABLE, 200_0000L, 2, closed = true, title = "Старый долг")
    val debts = buildList {
        add(newest)
        add(partial)
        if (mutual) add(payable)
        if (includeClosed) add(closed)
    }
    val events = buildList {
        add(cpOpening(newest, 100_0000L, cpCash, 20))
        add(cpOpening(partial, 500_0000L, cpCard, 12))
        if (mutual) add(cpOpening(payable, 80_0000L, cpCard, 8))
        if (includeClosed) add(cpOpening(closed, 200_0000L, cpCard, 2))
    }
    return CpFixture(party, debts, events)
}

private fun cpMultiCurrencyFixture(): CpFixture {
    val party = PartySummary(cpParty, "Анна Петрова", "PERSON", "", false)
    val rubReceivable = cpDebt(DebtSide.RECEIVABLE, 100_0000L, 20, title = "Поездка в Казань", dueDay = 31)
    val rubPayable = cpDebt(DebtSide.PAYABLE, 30_0000L, 9, title = "За билеты", dueDay = 28)
    val usdReceivable = cpDebt(DebtSide.RECEIVABLE, 12_345_675_000L, 12, title = "Долг в долларах", currency = "USD")
    val usdPayable = cpDebt(DebtSide.PAYABLE, 1_234_567_800L, 7, title = "Аванс", currency = "USD")
    val eurReceivable = cpDebt(DebtSide.RECEIVABLE, 200_0000L, 6, title = "Сувениры", dueDay = 25, currency = "EUR")
    val closedUsd = cpDebt(DebtSide.RECEIVABLE, 0L, 2, closed = true, title = "Закрытый валютный", currency = "USD")
    return CpFixture(
        party = party,
        debts = listOf(rubReceivable, rubPayable, usdReceivable, usdPayable, eurReceivable, closedUsd),
        events = listOf(
            cpOpening(rubReceivable, 100_0000L, cpCash, 20),
            cpOpening(rubPayable, 30_0000L, cpCard, 9),
            cpOpening(usdReceivable, 12_345_675_000L, cpCard, 12),
            cpOpening(usdPayable, 1_234_567_800L, cpCard, 7),
            cpOpening(eurReceivable, 200_0000L, cpCard, 6),
            cpOpening(closedUsd, 200_0000L, cpCard, 2),
        ),
    )
}

private fun cpDebt(
    side: DebtSide,
    amountMinor: Long,
    day: Int,
    partial: Boolean = false,
    closed: Boolean = false,
    id: UUID = UUID.randomUUID(),
    title: String = "",
    dueDay: Int? = null,
    overdue: Boolean = false,
    currency: String = "RUB",
) = DebtSummary(
    id = id,
    partyId = cpParty,
    currency = currency,
    originalSide = side,
    title = title,
    dueDate = dueDay?.let { LocalDate.of(2026, 12, it).toEpochDay() },
    note = "",
    balanceMinor = if (closed) 0L else if (side == DebtSide.RECEIVABLE) amountMinor else -amountMinor,
    partial = partial,
    overdue = overdue,
    closed = closed,
    currentSide = if (closed) null else side,
    openingDate = cpMillis(day),
)

private fun cpOpening(
    debt: DebtSummary,
    originalAmountMinor: Long,
    accountId: UUID,
    day: Int,
) = DebtEventSummary(
    id = UUID.randomUUID(),
    type = EventType.DEBT_OPENING,
    date = cpMillis(day),
    note = "",
    accountMovements = listOf(OperationMovement(accountId, -originalAmountMinor, "RUB")),
    categoryAllocations = emptyList(),
    debtMovements = listOf(DebtMovementSummary(debt.id, originalAmountMinor, debt.currency)),
    updatedAt = 0L,
)

@Composable
private fun CpPreview(
    fixture: CpFixture,
    dark: Boolean,
    closedExpanded: Boolean = false,
    currency: String = "RUB",
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
            CounterpartyDebtsScreen(
                party = fixture.party,
                debts = fixture.debts,
                debtEvents = fixture.events,
                accounts = listOf(
                    cpAccount(cpCard, "Карта для ежедневных расходов"),
                    cpAccount(cpCash, "Наличные"),
                ),
                currency = currency,
                readOnly = false,
                onBack = {},
                onOpenDebt = {},
                onEdit = {},
                onDelete = {},
                onRestore = {},
                onAddDebt = {},
                onOffsetForParty = { _, _, _ -> },
                initiallyClosedExpanded = closedExpanded,
                locale = CP_PREVIEW_LOCALE,
            )
        }
    }
}

@Preview(
    name = "Counterparty · open + partial · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyOpenLightPreview() {
    CpPreview(cpFixture(), dark = false)
}

@Preview(
    name = "Counterparty · mutual + closed · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartyMutualDarkPreview() {
    CpPreview(cpFixture(includeClosed = true, mutual = true), dark = true)
}

@Preview(
    name = "Counterparty · mutual + closed · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyMutualLightPreview() {
    CpPreview(cpFixture(includeClosed = true, mutual = true), dark = false)
}

@Preview(
    name = "Counterparty · three currencies · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyMultiCurrencyLightPreview() {
    CpPreview(cpMultiCurrencyFixture(), dark = false, closedExpanded = true)
}

@Preview(
    name = "Counterparty · three currencies · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartyMultiCurrencyDarkPreview() {
    CpPreview(cpMultiCurrencyFixture(), dark = true, closedExpanded = true)
}

@Preview(
    name = "Counterparty · USD only, RUB selected · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyUsdOnlyLightPreview() {
    val usd = cpDebt(DebtSide.RECEIVABLE, 500_0000L, 12, title = "Долг в долларах", dueDay = 31, currency = "USD")
    CpPreview(
        CpFixture(
            party = PartySummary(cpParty, "Анна Петрова", "PERSON", "", false),
            debts = listOf(usd),
            events = listOf(cpOpening(usd, 500_0000L, cpCash, 12)),
        ),
        dark = false,
    )
}

@Preview(
    name = "Counterparty · only closed expanded · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyClosedExpandedPreview() {
    val closedDebt = cpDebt(DebtSide.RECEIVABLE, 0L, 2, closed = true)
    CpPreview(
        CpFixture(
            party = PartySummary(cpParty, "Анна Петрова", "PERSON", "", false),
            debts = listOf(closedDebt),
            events = listOf(cpOpening(closedDebt, 200_0000L, cpCard, 2)),
        ),
        dark = false,
        closedExpanded = true,
    )
}

@Preview(
    name = "Counterparty · empty · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyEmptyPreview() {
    CpPreview(
        CpFixture(
            party = PartySummary(cpParty, "Анна Петрова", "PERSON", "", false),
            debts = emptyList(),
            events = emptyList(),
        ),
        dark = false,
    )
}
