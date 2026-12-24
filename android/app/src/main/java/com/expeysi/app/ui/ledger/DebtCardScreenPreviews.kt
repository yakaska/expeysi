package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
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
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

private val DEBT_PREVIEW_LOCALE: Locale = Locale.forLanguageTag("ru-RU")
private val previewYear: Int = LocalDate.now().year
private val previewPartyId = UUID.fromString("00000000-0000-0000-0000-000000000501")
private val previewCard = AccountSummary(
    id = UUID.fromString("00000000-0000-0000-0000-000000000502"),
    name = "Карта",
    currency = "RUB",
    iconKey = "credit_card",
    colorKey = "blue",
    archived = false,
    balanceMinor = 0L,
    used = true,
)
private val previewCash = previewCard.copy(
    id = UUID.fromString("00000000-0000-0000-0000-000000000503"),
    name = "Наличные",
    iconKey = "payments",
    colorKey = "green",
)
private val previewAccounts = listOf(previewCard, previewCash)

private fun previewParty(name: String = "Анна Петрова", type: String = "PERSON") = PartySummary(
    id = previewPartyId,
    name = name,
    type = type,
    note = "",
    archived = false,
)

private fun previewMillis(day: Int, hour: Int = 0, minute: Int = 0, year: Int = previewYear): Long =
    LocalDateTime.of(year, 12, day, hour, minute)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

private fun previewEvent(
    type: EventType,
    amountMinor: Long,
    day: Int,
    hour: Int = 0,
    minute: Int = 0,
    accountId: UUID? = previewCard.id,
    year: Int = previewYear,
) = DebtEventSummary(
    id = UUID.randomUUID(),
    type = type,
    date = previewMillis(day, hour, minute, year),
    note = "",
    accountMovements = accountId?.let { listOf(OperationMovement(it, -amountMinor, "RUB")) }.orEmpty(),
    categoryAllocations = emptyList(),
    debtMovements = listOf(DebtMovementSummary(previewDebtId, amountMinor, "RUB")),
    updatedAt = 0L,
)

private val previewDebtId: UUID = UUID.fromString("00000000-0000-0000-0000-000000000504")

private data class DebtPreviewState(
    val party: PartySummary,
    val debt: DebtSummary,
    val events: List<DebtEventSummary>,
)

private fun previewState(
    partyName: String = "Анна Петрова",
    partyType: String = "PERSON",
    originalSide: DebtSide = DebtSide.RECEIVABLE,
    originalMinor: Long = 5_000_000L,
    balanceMinor: Long = originalMinor,
    currentSide: DebtSide? = originalSide,
    closed: Boolean = false,
    openingYear: Int = previewYear,
    openingDay: Int = 23,
    title: String = "",
    dueDay: Int? = null,
    note: String = "",
    overdue: Boolean = false,
    extraEvents: List<DebtEventSummary> = emptyList(),
): DebtPreviewState {
    val initialAmount = if (originalSide == DebtSide.RECEIVABLE) originalMinor else -originalMinor
    val initialType = if (originalSide == DebtSide.RECEIVABLE) EventType.DEBT_LEND else EventType.DEBT_BORROW
    val initial = previewEvent(
        type = initialType,
        amountMinor = initialAmount,
        day = openingDay,
        accountId = previewCard.id,
        year = openingYear,
    )
    val debt = DebtSummary(
        id = previewDebtId,
        partyId = previewPartyId,
        currency = "RUB",
        originalSide = originalSide,
        title = title,
        dueDate = dueDay?.let { LocalDate.of(previewYear, 12, it).toEpochDay() },
        note = note,
        balanceMinor = balanceMinor,
        partial = extraEvents.isNotEmpty(),
        overdue = overdue,
        closed = closed,
        currentSide = currentSide,
        openingDate = initial.date,
    )
    return DebtPreviewState(
        party = previewParty(partyName, partyType),
        debt = debt,
        events = listOf(initial) + extraEvents,
    )
}

private const val LONG_NOTE =
    "Взяли на ремонт кухни: материалы, столешница и работа мастеров. " +
        "Часть суммы уже вернули наличными, остаток договорились закрыть после получения премии. " +
        "Обсудили с Анной удобный график платежей и сроки, а также условились не добавлять новые траты до полного погашения."

@Composable
private fun DebtPreview(
    state: DebtPreviewState,
    dark: Boolean,
    noteExpanded: Boolean = false,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            DebtCardScreen(
                debt = state.debt,
                party = state.party,
                events = state.events,
                accounts = previewAccounts,
                busy = false,
                error = null,
                onBack = {},
                onClearError = {},
                onEdit = {},
                onOpenCounterparty = {},
                onRepay = {},
                onWriteOff = {},
                onDeleteDebt = {},
                onDeleteEvent = {},
                initiallyNoteExpanded = noteExpanded,
                locale = DEBT_PREVIEW_LOCALE,
            )
        }
    }
}

@Preview(
    name = "Debt · new · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 720,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtNewLightPreview() {
    DebtPreview(
        previewState(title = "Поездка"),
        dark = false,
    )
}

@Preview(
    name = "Debt · partial repayment, note · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtPartialDarkPreview() {
    DebtPreview(
        previewState(
            title = "Ремонт кухни",
            balanceMinor = 1_000_000L,
            dueDay = 30,
            note = LONG_NOTE,
            overdue = true,
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_REPAYMENT,
                    amountMinor = -4_000_000L,
                    day = 24,
                    hour = 10,
                    minute = 5,
                    accountId = previewCash.id,
                ),
            ),
        ),
        dark = true,
    )
}

@Preview(
    name = "Debt · partial repayment, note expanded · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtPartialExpandedLightPreview() {
    DebtPreview(
        previewState(
            title = "Ремонт кухни",
            balanceMinor = 1_000_000L,
            dueDay = 30,
            note = LONG_NOTE,
            overdue = true,
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_REPAYMENT,
                    amountMinor = -4_000_000L,
                    day = 24,
                    hour = 10,
                    minute = 5,
                    accountId = previewCash.id,
                ),
            ),
        ),
        dark = false,
        noteExpanded = true,
    )
}

@Preview(
    name = "Debt · write-off · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtWriteOffLightPreview() {
    DebtPreview(
        previewState(
            title = "Долг за материалы",
            balanceMinor = 1_000_000L,
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_WRITE_OFF,
                    amountMinor = -4_000_000L,
                    day = 24,
                    accountId = null,
                ),
            ),
        ),
        dark = false,
    )
}

@Preview(
    name = "Debt · offset · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtOffsetDarkPreview() {
    DebtPreview(
        previewState(
            title = "Взаимный долг",
            balanceMinor = 1_000_000L,
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_OFFSET,
                    amountMinor = -4_000_000L,
                    day = 24,
                    accountId = null,
                ),
            ),
        ),
        dark = true,
    )
}

@Preview(
    name = "Debt · closed, previous year · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 860,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtClosedLightPreview() {
    DebtPreview(
        previewState(
            title = "Старый долг",
            balanceMinor = 0L,
            currentSide = null,
            closed = true,
            openingYear = previewYear - 1,
            note = "Закрыто досрочно",
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_REPAYMENT,
                    amountMinor = -5_000_000L,
                    day = 24,
                    hour = 10,
                    minute = 5,
                    accountId = previewCash.id,
                ),
            ),
        ),
        dark = false,
    )
}

@Preview(
    name = "Debt · payable, overdue · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 860,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtPayableDarkPreview() {
    DebtPreview(
        previewState(
            originalSide = DebtSide.PAYABLE,
            balanceMinor = -4_000_000L,
            title = "Долг другу",
            dueDay = 20,
            overdue = true,
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_REPAYMENT,
                    amountMinor = 1_000_000L,
                    day = 24,
                    hour = 10,
                    minute = 5,
                    accountId = previewCash.id,
                ),
            ),
        ),
        dark = true,
    )
}

@Preview(
    name = "Debt · direction changed by overpayment · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 860,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtDirectionFlipLightPreview() {
    DebtPreview(
        previewState(
            title = "Переплата",
            balanceMinor = -1_000_000L,
            currentSide = DebtSide.PAYABLE,
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_REPAYMENT,
                    amountMinor = -6_000_000L,
                    day = 24,
                    hour = 10,
                    minute = 5,
                    accountId = previewCash.id,
                ),
            ),
        ),
        dark = false,
    )
}

@Preview(
    name = "Debt · long name, large amount · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtLongNameLargeAmountDarkPreview() {
    DebtPreview(
        previewState(
            partyName = "Константин Александрович Воронцов-Свиридов",
            originalMinor = 1_234_567_890_000L,
            balanceMinor = 234_567_890_000L,
            title = "Крупный долг",
            extraEvents = listOf(
                previewEvent(
                    type = EventType.DEBT_REPAYMENT,
                    amountMinor = -1_000_000_000_000L,
                    day = 24,
                    hour = 10,
                    minute = 5,
                    accountId = previewCash.id,
                ),
            ),
        ),
        dark = true,
    )
}

@Preview(
    name = "Debt · organization · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 720,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtOrganizationLightPreview() {
    DebtPreview(
        previewState(
            partyName = "ООО «Ромашка и партнёры»",
            partyType = "ORGANIZATION",
            title = "Оплата счёта",
        ),
        dark = false,
    )
}

@Preview(
    name = "Debt · 23 history rows · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1400,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtHistory20LightPreview() {
    val repayments = (2..23).map { day ->
        previewEvent(
            type = EventType.DEBT_REPAYMENT,
            amountMinor = -100_000L,
            day = day,
            hour = if (day % 2 == 0) 10 else 0,
            minute = if (day % 2 == 0) 5 else 0,
            accountId = if (day % 2 == 0) previewCash.id else previewCard.id,
        )
    }
    DebtPreview(
        previewState(
            title = "Долгосрочный долг",
            openingDay = 1,
            balanceMinor = 2_800_000L,
            extraEvents = repayments,
        ),
        dark = false,
    )
}
