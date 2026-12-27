package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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

/*
 * Демонстрационные данные только для предпросмотров экрана контрагента.
 * В продакшене эти функции не используются.
 */

private val CP_PREVIEW_LOCALE: Locale = Locale.forLanguageTag("ru-RU")
private val cpZone: ZoneId = ZoneId.systemDefault()
private val cpToday: LocalDate = LocalDate.now(cpZone)
private val cpPartyId: UUID = UUID(0x43504C41L, 1L)

private fun cpUuid(n: Int): UUID = UUID(0x43504C41L, n.toLong())

private fun cpMillis(daysAgo: Long, hour: Int = 12): Long = cpToday.minusDays(daysAgo).atTime(hour, 0).atZone(cpZone).toInstant().toEpochMilli()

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

private val cpCard: UUID = cpUuid(101)
private val cpCash: UUID = cpUuid(102)

private data class CpFixture(
    val party: PartySummary,
    val debts: List<DebtSummary>,
    val events: List<DebtEventSummary>,
)

private fun cpDebt(
    id: UUID,
    side: DebtSide,
    amountMinor: Long,
    title: String = "",
    currency: String = "RUB",
    partyId: UUID = cpPartyId,
    openedDaysAgo: Long = 10,
    dueInDays: Long? = null,
    partial: Boolean = false,
    overdue: Boolean = false,
    closed: Boolean = false,
    note: String = "",
): DebtSummary = DebtSummary(
    id = id,
    partyId = partyId,
    currency = currency,
    originalSide = side,
    title = title,
    dueDate = dueInDays?.let { cpToday.plusDays(it).toEpochDay() },
    note = note,
    balanceMinor = if (closed) {
        0L
    } else if (side == DebtSide.RECEIVABLE) {
        amountMinor
    } else {
        -amountMinor
    },
    partial = partial && !closed,
    overdue = overdue && !closed,
    closed = closed,
    currentSide = if (closed) null else side,
    openingDate = cpMillis(openedDaysAgo),
)

private fun cpEvent(
    id: UUID,
    type: EventType,
    daysAgo: Long,
    hour: Int = 12,
    note: String = "",
    accountMovements: List<OperationMovement> = emptyList(),
    debtMovements: List<DebtMovementSummary>,
): DebtEventSummary = DebtEventSummary(
    id = id,
    type = type,
    date = cpMillis(daysAgo, hour),
    note = note,
    accountMovements = accountMovements,
    categoryAllocations = emptyList(),
    debtMovements = debtMovements,
    updatedAt = 0L,
)

/** Взаимные долги в трёх валютах, несколько долгов на направление и закрытые записи. */
private fun cpMutualMultiCurrencyFixture(): CpFixture {
    val party = PartySummary(
        id = cpPartyId,
        name = "Анна Петрова",
        type = "PERSON",
        note = "Коллега: общие поездки и аренда",
        archived = false,
    )
    val rent = cpDebt(
        cpUuid(1001),
        side = DebtSide.RECEIVABLE,
        amountMinor = 6_000_000L,
        title = "Аренда квартиры",
        openedDaysAgo = 35,
        dueInDays = 10,
        partial = true,
    )
    val tickets = cpDebt(
        cpUuid(1002),
        side = DebtSide.PAYABLE,
        amountMinor = 2_000_000L,
        title = "Билеты на концерт",
        openedDaysAgo = 28,
        dueInDays = 4,
    )
    val groceries = cpDebt(
        cpUuid(1003),
        side = DebtSide.RECEIVABLE,
        amountMinor = 100_000L,
        title = "",
        openedDaysAgo = 6,
        dueInDays = 25,
    )
    val trip = cpDebt(
        cpUuid(1004),
        side = DebtSide.RECEIVABLE,
        amountMinor = 30_000L,
        title = "Поездка в Нью-Йорк",
        currency = "USD",
        openedDaysAgo = 20,
        dueInDays = 30,
    )
    val hotel = cpDebt(
        cpUuid(1005),
        side = DebtSide.PAYABLE,
        amountMinor = 12_000L,
        title = "Отель",
        currency = "USD",
        openedDaysAgo = 12,
        dueInDays = 9,
    )
    val souvenirs = cpDebt(
        cpUuid(1006),
        side = DebtSide.RECEIVABLE,
        amountMinor = 20_000L,
        title = "Сувениры",
        currency = "EUR",
        openedDaysAgo = 6,
        dueInDays = 18,
    )
    val oldRub = cpDebt(
        cpUuid(1007),
        side = DebtSide.RECEIVABLE,
        amountMinor = 0L,
        title = "Старый долг",
        openedDaysAgo = 60,
        closed = true,
    )
    val oldUsd = cpDebt(
        cpUuid(1008),
        side = DebtSide.PAYABLE,
        amountMinor = 0L,
        title = "Закрытый заём",
        currency = "USD",
        openedDaysAgo = 90,
        closed = true,
    )
    val events = listOf(
        cpEvent(
            cpUuid(2001),
            EventType.DEBT_OPENING,
            daysAgo = 35,
            accountMovements = listOf(OperationMovement(cpCard, -8_500_000L, "RUB")),
            debtMovements = listOf(DebtMovementSummary(rent.id, 8_500_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2002),
            EventType.DEBT_OPENING,
            daysAgo = 28,
            accountMovements = listOf(OperationMovement(cpCard, 3_000_000L, "RUB")),
            debtMovements = listOf(DebtMovementSummary(tickets.id, -3_000_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2003),
            EventType.DEBT_REPAYMENT,
            daysAgo = 20,
            hour = 15,
            accountMovements = listOf(OperationMovement(cpCash, 1_500_000L, "RUB")),
            debtMovements = listOf(DebtMovementSummary(rent.id, -1_500_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2004),
            EventType.DEBT_OFFSET,
            daysAgo = 10,
            note = "Взаимный зачёт",
            debtMovements = listOf(
                DebtMovementSummary(rent.id, -1_000_000L, "RUB"),
                DebtMovementSummary(tickets.id, 1_000_000L, "RUB"),
            ),
        ),
        cpEvent(
            cpUuid(2005),
            EventType.DEBT_OPENING,
            daysAgo = 6,
            hour = 10,
            accountMovements = listOf(OperationMovement(cpCash, -100_000L, "RUB")),
            debtMovements = listOf(DebtMovementSummary(groceries.id, 100_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2006),
            EventType.DEBT_OPENING,
            daysAgo = 20,
            hour = 11,
            debtMovements = listOf(DebtMovementSummary(trip.id, 30_000L, "USD")),
        ),
        cpEvent(
            cpUuid(2007),
            EventType.DEBT_OPENING,
            daysAgo = 12,
            hour = 9,
            debtMovements = listOf(DebtMovementSummary(hotel.id, -12_000L, "USD")),
        ),
        cpEvent(
            cpUuid(2008),
            EventType.DEBT_OPENING,
            daysAgo = 6,
            hour = 14,
            debtMovements = listOf(DebtMovementSummary(souvenirs.id, 20_000L, "EUR")),
        ),
        cpEvent(
            cpUuid(2009),
            EventType.DEBT_OPENING,
            daysAgo = 60,
            debtMovements = listOf(DebtMovementSummary(oldRub.id, 5_000_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2010),
            EventType.DEBT_REPAYMENT,
            daysAgo = 5,
            hour = 17,
            debtMovements = listOf(DebtMovementSummary(oldRub.id, -5_000_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2011),
            EventType.DEBT_OPENING,
            daysAgo = 90,
            debtMovements = listOf(DebtMovementSummary(oldUsd.id, -20_000L, "USD")),
        ),
        cpEvent(
            cpUuid(2012),
            EventType.DEBT_REPAYMENT,
            daysAgo = 40,
            hour = 16,
            debtMovements = listOf(DebtMovementSummary(oldUsd.id, 20_000L, "USD")),
        ),
    )
    return CpFixture(
        party = party,
        debts = listOf(rent, tickets, groceries, trip, hotel, souvenirs, oldRub, oldUsd),
        events = events,
    )
}

/** Односторонний контрагент: только «Нам должны», два долга с частичным и просроченным. */
private fun cpOneSidedFixture(): CpFixture {
    val party = PartySummary(cpPartyId, "Игорь Кузнецов", "PERSON", "", false)
    val trip = cpDebt(
        cpUuid(1101),
        side = DebtSide.RECEIVABLE,
        amountMinor = 1_000_000L,
        title = "Поездка в Казань",
        openedDaysAgo = 18,
        dueInDays = 12,
    )
    val gift = cpDebt(
        cpUuid(1102),
        side = DebtSide.RECEIVABLE,
        amountMinor = 500_000L,
        title = "Подарок",
        openedDaysAgo = 40,
        dueInDays = -5,
        partial = true,
        overdue = true,
    )
    val events = listOf(
        cpEvent(
            cpUuid(2101),
            EventType.DEBT_OPENING,
            daysAgo = 18,
            accountMovements = listOf(OperationMovement(cpCard, -1_000_000L, "RUB")),
            debtMovements = listOf(DebtMovementSummary(trip.id, 1_000_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2102),
            EventType.DEBT_OPENING,
            daysAgo = 40,
            accountMovements = listOf(OperationMovement(cpCard, -800_000L, "RUB")),
            debtMovements = listOf(DebtMovementSummary(gift.id, 800_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2103),
            EventType.DEBT_REPAYMENT,
            daysAgo = 15,
            hour = 13,
            accountMovements = listOf(OperationMovement(cpCash, 300_000L, "RUB")),
            debtMovements = listOf(DebtMovementSummary(gift.id, -300_000L, "RUB")),
        ),
    )
    return CpFixture(party = party, debts = listOf(trip, gift), events = events)
}

/** Контрагент без долгов и событий: только нейтральные пустые состояния. */
private fun cpNoDebtsFixture(): CpFixture = CpFixture(
    party = PartySummary(cpPartyId, "Мария Соколова", "PERSON", "Подруга семьи", false),
    debts = emptyList(),
    events = emptyList(),
)

/** Длинное имя и очень крупные суммы: проверка переноса, многоточий и автокегля. */
private fun cpLargeSumsFixture(): CpFixture {
    val party = PartySummary(
        cpPartyId,
        "Константин Александрович Воронцов-Свиридов",
        "PERSON",
        "Совместный ремонт и бронирование; все детали — в переписке.",
        false,
    )
    val flat = cpDebt(
        cpUuid(1201),
        side = DebtSide.RECEIVABLE,
        amountMinor = 1_234_567_890_123L,
        title = "Квартира у моря — годовая аренда с коммунальными платежами",
        openedDaysAgo = 25,
        dueInDays = 10,
        partial = true,
    )
    val repair = cpDebt(
        cpUuid(1202),
        side = DebtSide.PAYABLE,
        amountMinor = 98_765_432_100L,
        title = "Ремонт и мебель",
        openedDaysAgo = 20,
    )
    val contract = cpDebt(
        cpUuid(1203),
        side = DebtSide.RECEIVABLE,
        amountMinor = 99_999_999_999L,
        currency = "USD",
        title = "Годовой контракт на перевозку грузов",
        openedDaysAgo = 12,
        dueInDays = 30,
    )
    val closed = cpDebt(
        cpUuid(1204),
        side = DebtSide.RECEIVABLE,
        amountMinor = 0L,
        title = "Старый крупный долг",
        openedDaysAgo = 70,
        closed = true,
    )
    val events = listOf(
        cpEvent(
            cpUuid(2201),
            EventType.DEBT_OPENING,
            daysAgo = 25,
            debtMovements = listOf(DebtMovementSummary(flat.id, 1_500_000_000_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2202),
            EventType.DEBT_REPAYMENT,
            daysAgo = 8,
            hour = 16,
            debtMovements = listOf(DebtMovementSummary(flat.id, -265_432_109_877L, "RUB")),
        ),
        cpEvent(
            cpUuid(2203),
            EventType.DEBT_OPENING,
            daysAgo = 20,
            hour = 11,
            debtMovements = listOf(DebtMovementSummary(repair.id, -98_765_432_100L, "RUB")),
        ),
        cpEvent(
            cpUuid(2204),
            EventType.DEBT_OPENING,
            daysAgo = 12,
            hour = 9,
            debtMovements = listOf(DebtMovementSummary(contract.id, 99_999_999_999L, "USD")),
        ),
        cpEvent(
            cpUuid(2205),
            EventType.DEBT_OPENING,
            daysAgo = 70,
            debtMovements = listOf(DebtMovementSummary(closed.id, 50_000_000_000L, "RUB")),
        ),
        cpEvent(
            cpUuid(2206),
            EventType.DEBT_REPAYMENT,
            daysAgo = 9,
            hour = 15,
            debtMovements = listOf(DebtMovementSummary(closed.id, -50_000_000_000L, "RUB")),
        ),
    )
    return CpFixture(party = party, debts = listOf(flat, repair, contract, closed), events = events)
}

@Composable
private fun CpPreview(
    fixture: CpFixture,
    dark: Boolean,
    closedExpanded: Boolean = false,
    currency: String = "RUB",
    readOnly: Boolean = false,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            CounterpartyDebtsScreen(
                party = fixture.party,
                debts = fixture.debts,
                debtEvents = fixture.events,
                accounts = listOf(
                    cpAccount(cpCard, "Карта для ежедневных расходов"),
                    cpAccount(cpCash, "Наличные"),
                ),
                currency = currency,
                readOnly = readOnly,
                onBack = {},
                onOpenDebt = {},
                onEdit = {},
                onDelete = {},
                onRestore = {},
                onAddDebt = {},
                onOffsetForParty = { _, _, _ -> },
                initiallyClosedExpanded = closedExpanded,
                locale = CP_PREVIEW_LOCALE,
                onRepayDebt = {},
                onArchive = {},
                onOpenDebtHistory = {},
                onConfirmOffset = { _, _, _, _, _ -> },
                onOffsetSaved = {},
            )
        }
    }
}

@Preview(
    name = "Counterparty · mutual multi-currency · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1700,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyMutualMultiCurrencyLightPreview() {
    CpPreview(cpMutualMultiCurrencyFixture(), dark = false)
}

@Preview(
    name = "Counterparty · mutual multi-currency · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1700,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartyMutualMultiCurrencyDarkPreview() {
    CpPreview(cpMutualMultiCurrencyFixture(), dark = true)
}

@Preview(
    name = "Counterparty · mutual + closed expanded · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 2000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyMutualClosedExpandedLightPreview() {
    CpPreview(cpMutualMultiCurrencyFixture(), dark = false, closedExpanded = true)
}

@Preview(
    name = "Counterparty · one-sided · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyOneSidedLightPreview() {
    CpPreview(cpOneSidedFixture(), dark = false)
}

@Preview(
    name = "Counterparty · no debts · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyNoDebtsLightPreview() {
    CpPreview(cpNoDebtsFixture(), dark = false)
}

@Preview(
    name = "Counterparty · archived book read-only · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1700,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartyReadOnlyDarkPreview() {
    CpPreview(cpMutualMultiCurrencyFixture(), dark = true, readOnly = true)
}

@Preview(
    name = "Counterparty · long name, large sums · 320dp · 1.3×",
    showBackground = true,
    widthDp = 320,
    heightDp = 1700,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyLargeSumsNarrowLightPreview() {
    CpPreview(cpLargeSumsFixture(), dark = false)
}

@Preview(
    name = "Counterparty · long name, large sums · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1700,
    fontScale = 1.15f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartyLargeSumsDarkPreview() {
    CpPreview(cpLargeSumsFixture(), dark = true)
}

@Preview(
    name = "Counterparty repay sheet · light",
    showBackground = true,
    widthDp = 400,
    heightDp = 820,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyRepaySheetPreview() {
    val fixture = cpMutualMultiCurrencyFixture()
    val openDebts = buildDebtPartySummary(fixture.party.id, fixture.debts, preferredCurrency = "RUB").openDebts
    ExpeysiTheme(darkTheme = false) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            CounterpartyRepaySheetContent(
                debts = openDebts,
                locale = CP_PREVIEW_LOCALE,
                onSelect = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(
    name = "Counterparty repay sheet · dark",
    showBackground = true,
    widthDp = 400,
    heightDp = 820,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartyRepaySheetDarkPreview() {
    val fixture = cpMutualMultiCurrencyFixture()
    val openDebts = buildDebtPartySummary(fixture.party.id, fixture.debts, preferredCurrency = "RUB").openDebts
    ExpeysiTheme(darkTheme = true) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            CounterpartyRepaySheetContent(
                debts = openDebts,
                locale = CP_PREVIEW_LOCALE,
                onSelect = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(
    name = "Counterparty offset options · light",
    showBackground = true,
    widthDp = 400,
    heightDp = 820,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun CounterpartyOffsetOptionsPreview() {
    val fixture = cpMutualMultiCurrencyFixture()
    val options = buildDebtOffsetOptions(
        debts = fixture.debts,
        parties = listOf(fixture.party),
        preferredCurrency = "RUB",
        partyId = fixture.party.id,
    )
    ExpeysiTheme(darkTheme = false) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            DebtOffsetOptionsSheetContent(
                options = options,
                onSelect = {},
                onOpenGeneralOffset = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
