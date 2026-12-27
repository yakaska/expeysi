package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtMovementSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.domain.HistoryPeriod
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.EventType
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/*
 * Демонстрационные данные только для предпросмотров истории и аналитики долгов.
 * В продакшене эти функции не используются; все даты привязаны к текущему дню,
 * чтобы периоды MONTH/ALL всегда содержали события.
 */

private val haZone: ZoneId = ZoneId.systemDefault()
private val haToday: LocalDate = LocalDate.now(haZone)

private fun haUuid(n: Int): UUID = UUID(0x48495354L, n.toLong())

private fun haMillis(daysAgo: Long, hour: Int = 12): Long = haToday.minusDays(daysAgo).atTime(hour, 0).atZone(haZone).toInstant().toEpochMilli()

private fun haDebt(
    id: UUID,
    partyId: UUID,
    side: DebtSide,
    balanceMinor: Long,
    title: String,
    currency: String = "RUB",
    openedDaysAgo: Long,
    closed: Boolean = false,
    partial: Boolean = false,
    overdue: Boolean = false,
    dueInDays: Long? = null,
): DebtSummary = DebtSummary(
    id = id,
    partyId = partyId,
    currency = currency,
    originalSide = side,
    title = title,
    dueDate = dueInDays?.let { haToday.plusDays(it).toEpochDay() },
    note = "",
    balanceMinor = if (closed) 0L else balanceMinor,
    partial = partial && !closed,
    overdue = overdue && !closed,
    closed = closed,
    currentSide = if (closed) null else side,
    openingDate = haMillis(openedDaysAgo),
)

private fun haEvent(
    id: UUID,
    type: EventType,
    daysAgo: Long,
    hour: Int = 12,
    note: String = "",
    movements: List<DebtMovementSummary>,
): DebtEventSummary = DebtEventSummary(
    id = id,
    type = type,
    date = haMillis(daysAgo, hour),
    note = note,
    accountMovements = emptyList(),
    categoryAllocations = emptyList(),
    debtMovements = movements,
    updatedAt = 0L,
)

private fun haMovement(debtId: UUID, amountMinor: Long, currency: String = "RUB") = DebtMovementSummary(debtId = debtId, amountMinor = amountMinor, currency = currency)

/**
 * Реалистичная книга: взаимные долги нескольких контрагентов в RUB, USD и EUR,
 * погашения, зачёт, списание и закрытые долги (включая запись без событий).
 */
private fun haCatalog(): BookCatalog {
    val anna = PartySummary(haUuid(1), "Анна Петрова", "PERSON", "", false)
    val igor = PartySummary(haUuid(2), "Игорь Кузнецов", "PERSON", "", false)
    val org = PartySummary(haUuid(3), "ООО «Ромашка и партнёры»", "ORGANIZATION", "", false)
    val longName = PartySummary(
        haUuid(4),
        "Константин Александрович Воронцов-Свиридов",
        "PERSON",
        "",
        false,
    )

    val rent = haDebt(
        haUuid(101),
        anna.id,
        DebtSide.RECEIVABLE,
        10_000_000L,
        "Аренда квартиры",
        openedDaysAgo = 70,
        partial = true,
        dueInDays = 7,
    )
    val tickets = haDebt(
        haUuid(102),
        anna.id,
        DebtSide.PAYABLE,
        -3_000_000L,
        "Билеты на концерт",
        openedDaysAgo = 60,
    )
    val taxi = haDebt(
        haUuid(103),
        igor.id,
        DebtSide.RECEIVABLE,
        1_500_000L,
        "Такси",
        openedDaysAgo = 20,
    )
    val office = haDebt(
        haUuid(104),
        org.id,
        DebtSide.PAYABLE,
        -2_500_000L,
        "Канцтовары",
        openedDaysAgo = 15,
    )
    val trip = haDebt(
        haUuid(105),
        anna.id,
        DebtSide.RECEIVABLE,
        40_000L,
        "Поездка в Нью-Йорк",
        currency = "USD",
        openedDaysAgo = 50,
        partial = true,
    )
    val hotel = haDebt(
        haUuid(106),
        igor.id,
        DebtSide.PAYABLE,
        -12_000L,
        "Отель",
        currency = "USD",
        openedDaysAgo = 35,
    )
    val souvenirs = haDebt(
        haUuid(107),
        org.id,
        DebtSide.RECEIVABLE,
        0L,
        "Сувениры",
        currency = "EUR",
        openedDaysAgo = 45,
        closed = true,
    )
    val oldLoan = haDebt(
        haUuid(108),
        igor.id,
        DebtSide.PAYABLE,
        0L,
        "Старый заём",
        openedDaysAgo = 100,
        closed = true,
    )
    val noEvents = haDebt(
        haUuid(109),
        longName.id,
        DebtSide.RECEIVABLE,
        0L,
        "Без событий",
        openedDaysAgo = 110,
        closed = true,
    )
    val flat = haDebt(
        haUuid(110),
        longName.id,
        DebtSide.RECEIVABLE,
        1_234_567_890_123L,
        "Квартира у моря — годовая аренда с коммунальными платежами",
        openedDaysAgo = 25,
        partial = true,
        dueInDays = 10,
    )
    val repair = haDebt(
        haUuid(111),
        longName.id,
        DebtSide.PAYABLE,
        -98_765_432_100L,
        "Ремонт и мебель",
        openedDaysAgo = 20,
    )
    val dinner = haDebt(
        haUuid(112),
        anna.id,
        DebtSide.RECEIVABLE,
        7_000L,
        "Ужин",
        currency = "EUR",
        openedDaysAgo = 8,
    )

    val events = listOf(
        haEvent(haUuid(201), EventType.DEBT_OPENING, 70, movements = listOf(haMovement(rent.id, 12_000_000L))),
        haEvent(haUuid(202), EventType.DEBT_REPAYMENT, 45, hour = 15, movements = listOf(haMovement(rent.id, -2_000_000L))),
        haEvent(haUuid(203), EventType.DEBT_OPENING, 60, movements = listOf(haMovement(tickets.id, -4_000_000L))),
        haEvent(
            haUuid(204),
            EventType.DEBT_OFFSET,
            30,
            note = "Взаимный зачёт",
            movements = listOf(haMovement(rent.id, -1_000_000L), haMovement(tickets.id, 1_000_000L)),
        ),
        haEvent(haUuid(205), EventType.DEBT_OPENING, 20, movements = listOf(haMovement(taxi.id, 1_500_000L))),
        haEvent(haUuid(206), EventType.DEBT_OPENING, 15, movements = listOf(haMovement(office.id, -2_500_000L))),
        haEvent(haUuid(207), EventType.DEBT_OPENING, 50, movements = listOf(haMovement(trip.id, 50_000L, "USD"))),
        haEvent(haUuid(208), EventType.DEBT_REPAYMENT, 25, movements = listOf(haMovement(trip.id, -10_000L, "USD"))),
        haEvent(haUuid(209), EventType.DEBT_OPENING, 35, movements = listOf(haMovement(hotel.id, -12_000L, "USD"))),
        haEvent(haUuid(210), EventType.DEBT_OPENING, 45, movements = listOf(haMovement(souvenirs.id, 20_000L, "EUR"))),
        haEvent(haUuid(211), EventType.DEBT_REPAYMENT, 12, movements = listOf(haMovement(souvenirs.id, -20_000L, "EUR"))),
        haEvent(haUuid(212), EventType.DEBT_OPENING, 100, movements = listOf(haMovement(oldLoan.id, -500_000L))),
        haEvent(haUuid(213), EventType.DEBT_WRITE_OFF, 80, movements = listOf(haMovement(oldLoan.id, 500_000L))),
        haEvent(haUuid(214), EventType.DEBT_OPENING, 25, hour = 10, movements = listOf(haMovement(flat.id, 1_500_000_000_000L))),
        haEvent(haUuid(215), EventType.DEBT_REPAYMENT, 8, hour = 16, movements = listOf(haMovement(flat.id, -265_432_109_877L))),
        haEvent(haUuid(216), EventType.DEBT_OPENING, 20, hour = 11, movements = listOf(haMovement(repair.id, -98_765_432_100L))),
        haEvent(haUuid(217), EventType.DEBT_OPENING, 8, hour = 19, movements = listOf(haMovement(dinner.id, 7_000L, "EUR"))),
    )

    return BookCatalog(
        parties = listOf(anna, igor, org, longName),
        debts = listOf(rent, tickets, taxi, office, trip, hotel, souvenirs, oldLoan, noEvents, flat, repair, dinner),
        debtEvents = events,
    )
}

/** Взаимные долги с нулевым net: обе стороны по 5 000 ₽. */
private fun haZeroBalanceCatalog(): BookCatalog {
    val maria = PartySummary(haUuid(21), "Мария Соколова", "PERSON", "", false)
    val trip = haDebt(
        haUuid(31),
        maria.id,
        DebtSide.RECEIVABLE,
        500_000L,
        "Поездка",
        openedDaysAgo = 20,
        dueInDays = 14,
    )
    val groceries = haDebt(
        haUuid(32),
        maria.id,
        DebtSide.PAYABLE,
        -500_000L,
        "Продукты",
        openedDaysAgo = 15,
    )
    return BookCatalog(
        parties = listOf(maria),
        debts = listOf(trip, groceries),
        debtEvents = listOf(
            haEvent(haUuid(41), EventType.DEBT_OPENING, 20, movements = listOf(haMovement(trip.id, 500_000L))),
            haEvent(haUuid(42), EventType.DEBT_OPENING, 15, movements = listOf(haMovement(groceries.id, -500_000L))),
        ),
    )
}

/** Валюта есть по текущему долгу, но событий нет: аналитика должна показать пустые состояния. */
private fun haActiveWithoutEventsCatalog(): BookCatalog {
    val maria = PartySummary(haUuid(51), "Мария Соколова", "PERSON", "", false)
    val debt = haDebt(
        haUuid(61),
        maria.id,
        DebtSide.RECEIVABLE,
        500_000L,
        "Поездка",
        openedDaysAgo = 3,
    )
    return BookCatalog(parties = listOf(maria), debts = listOf(debt), debtEvents = emptyList())
}

@Composable
private fun HaPreview(dark: Boolean, content: @Composable () -> Unit) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            content()
        }
    }
}

@Preview(
    name = "Debt history · events · multi-currency · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1750,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtHistoryEventsLightPreview() {
    HaPreview(dark = false) {
        DebtHistoryScreenContent(
            catalog = haCatalog(),
            onBack = {},
            onOpenDebt = {},
        )
    }
}

@Preview(
    name = "Debt history · events · multi-currency · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1750,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtHistoryEventsDarkPreview() {
    HaPreview(dark = true) {
        DebtHistoryScreenContent(
            catalog = haCatalog(),
            onBack = {},
            onOpenDebt = {},
        )
    }
}

@Preview(
    name = "Debt history · closed · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1050,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtHistoryClosedLightPreview() {
    HaPreview(dark = false) {
        DebtHistoryScreenContent(
            catalog = haCatalog(),
            onBack = {},
            onOpenDebt = {},
            initialMode = DebtHistoryMode.CLOSED,
            initialPeriod = HistoryPeriod.ALL,
        )
    }
}

@Preview(
    name = "Debt history · closed · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1050,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtHistoryClosedDarkPreview() {
    HaPreview(dark = true) {
        DebtHistoryScreenContent(
            catalog = haCatalog(),
            onBack = {},
            onOpenDebt = {},
            initialMode = DebtHistoryMode.CLOSED,
            initialPeriod = HistoryPeriod.ALL,
        )
    }
}

@Preview(
    name = "Debt history · party filter · 320dp · 1.3×",
    showBackground = true,
    widthDp = 320,
    heightDp = 1350,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtHistoryPartyFilterNarrowPreview() {
    HaPreview(dark = false) {
        DebtHistoryScreenContent(
            catalog = haCatalog(),
            onBack = {},
            onOpenDebt = {},
            initialPartyId = haUuid(1),
        )
    }
}

@Preview(
    name = "Debt history · empty · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtHistoryEmptyLightPreview() {
    HaPreview(dark = false) {
        DebtHistoryScreenContent(
            catalog = BookCatalog(),
            onBack = {},
            onOpenDebt = {},
        )
    }
}

@Preview(
    name = "Debt history · closed empty · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtHistoryClosedEmptyDarkPreview() {
    HaPreview(dark = true) {
        DebtHistoryScreenContent(
            catalog = BookCatalog(),
            onBack = {},
            onOpenDebt = {},
            initialMode = DebtHistoryMode.CLOSED,
        )
    }
}

@Preview(
    name = "Debt analytics · structure · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1750,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsStructureLightPreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = haCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
        )
    }
}

@Preview(
    name = "Debt analytics · structure · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1750,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtAnalyticsStructureDarkPreview() {
    HaPreview(dark = true) {
        DebtAnalyticsScreenContent(
            catalog = haCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
        )
    }
}

@Preview(
    name = "Debt analytics · structure · USD · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1350,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsStructureUsdPreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = haCatalog(),
            initialCurrency = "USD",
            onBack = {},
            onOpenCounterparty = {},
        )
    }
}

@Preview(
    name = "Debt analytics · dynamics · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1100,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsDynamicsLightPreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = haCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
            initialMode = DebtAnalyticsMode.DYNAMICS,
            initialPeriod = HistoryPeriod.MONTH,
        )
    }
}

@Preview(
    name = "Debt analytics · dynamics selected point · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 1150,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtAnalyticsDynamicsSelectedDarkPreview() {
    HaPreview(dark = true) {
        DebtAnalyticsScreenContent(
            catalog = haCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
            initialMode = DebtAnalyticsMode.DYNAMICS,
            initialPeriod = HistoryPeriod.MONTH,
            initialSelectedPointIndex = 10,
        )
    }
}

@Preview(
    name = "Debt analytics · dynamics · year · light · 320dp · 1.3×",
    showBackground = true,
    widthDp = 320,
    heightDp = 1250,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsDynamicsYearNarrowPreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = haCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
            initialMode = DebtAnalyticsMode.DYNAMICS,
            initialPeriod = HistoryPeriod.YEAR,
        )
    }
}

@Preview(
    name = "Debt analytics · structure · 320dp · 1.3×",
    showBackground = true,
    widthDp = 320,
    heightDp = 1750,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsStructureNarrowPreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = haCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
        )
    }
}

@Preview(
    name = "Debt analytics · zero balance mutual · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 1500,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsZeroBalancePreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = haZeroBalanceCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
        )
    }
}

@Preview(
    name = "Debt analytics · no data · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsEmptyPreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = BookCatalog(),
            initialCurrency = null,
            onBack = {},
            onOpenCounterparty = {},
        )
    }
}

@Preview(
    name = "Debt analytics · no outstanding · structure · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 950,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtAnalyticsNoOutstandingPreview() {
    HaPreview(dark = false) {
        DebtAnalyticsScreenContent(
            catalog = haActiveWithoutEventsCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
        )
    }
}

@Preview(
    name = "Debt analytics · dynamics empty · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 850,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtAnalyticsDynamicsEmptyPreview() {
    HaPreview(dark = true) {
        DebtAnalyticsScreenContent(
            catalog = haActiveWithoutEventsCatalog(),
            initialCurrency = "RUB",
            onBack = {},
            onOpenCounterparty = {},
            initialMode = DebtAnalyticsMode.DYNAMICS,
        )
    }
}
