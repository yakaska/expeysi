package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.DebtSide
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/*
 * Только демонстрационные данные для предпросмотров нового списка
 * контрагентов. В продакшене эти функции не используются.
 */

private const val CP_PREVIEW_MINOR_PER_UNIT: Long = 10_000L

private fun cpPreviewMoney(units: Long): Long = units * CP_PREVIEW_MINOR_PER_UNIT

private fun cpPreviewUuid(index: Int): UUID = UUID(0x43505459L, index.toLong())

private fun cpPreviewOpening(day: Int): Long = LocalDate.of(2026, 11, day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun cpPreviewDue(day: Int): Long = LocalDate.of(2026, 12, day).toEpochDay()

private fun cpPreviewParty(
    index: Int,
    name: String,
    type: String = "PERSON",
    archived: Boolean = false,
): PartySummary = PartySummary(
    id = cpPreviewUuid(index),
    name = name,
    type = type,
    note = "",
    archived = archived,
)

private fun cpPreviewDebt(
    index: Int,
    party: PartySummary,
    side: DebtSide,
    units: Long,
    currency: String = "RUB",
    dueDay: Int? = null,
    overdue: Boolean = false,
    closed: Boolean = false,
): DebtSummary = DebtSummary(
    id = cpPreviewUuid(1000 + index),
    partyId = party.id,
    currency = currency,
    originalSide = side,
    title = "",
    dueDate = dueDay?.let { cpPreviewDue(it) },
    note = "",
    balanceMinor = if (closed) {
        0L
    } else if (side == DebtSide.RECEIVABLE) {
        cpPreviewMoney(units)
    } else {
        -cpPreviewMoney(units)
    },
    partial = false,
    overdue = overdue && !closed,
    closed = closed,
    currentSide = if (closed) null else side,
    openingDate = cpPreviewOpening((index % 9) + 1),
)

private val cpPreviewMaria = cpPreviewParty(1, "Мария Соколова")
private val cpPreviewIgor = cpPreviewParty(2, "Игорь Кузнецов")
private val cpPreviewAnna = cpPreviewParty(3, "Анна Петрова")
private val cpPreviewOrg = cpPreviewParty(4, "ООО «Ромашка и партнёры»", type = "ORGANIZATION")
private val cpPreviewLong = cpPreviewParty(5, "Константин Александрович Воронцов-Свиридов")
private val cpPreviewArchived = cpPreviewParty(6, "Ольга Кузнецова", archived = true)
private val cpPreviewArchivedEmpty = cpPreviewParty(7, "Пётр Смирнов", archived = true)

private fun cpPreviewList(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(
        cpPreviewMaria,
        cpPreviewIgor,
        cpPreviewAnna,
        cpPreviewOrg,
        cpPreviewLong,
        cpPreviewArchived,
        cpPreviewArchivedEmpty,
    )
    val debts = listOf(
        cpPreviewDebt(1, cpPreviewMaria, DebtSide.RECEIVABLE, 18_500, dueDay = 25),
        cpPreviewDebt(2, cpPreviewMaria, DebtSide.PAYABLE, 7_500, dueDay = 20),
        cpPreviewDebt(3, cpPreviewMaria, DebtSide.RECEIVABLE, 300, currency = "USD"),
        cpPreviewDebt(4, cpPreviewMaria, DebtSide.PAYABLE, 120, currency = "USD"),
        cpPreviewDebt(5, cpPreviewMaria, DebtSide.RECEIVABLE, 220, currency = "EUR"),
        cpPreviewDebt(6, cpPreviewMaria, DebtSide.RECEIVABLE, 75, currency = "GBP"),
        cpPreviewDebt(7, cpPreviewIgor, DebtSide.PAYABLE, 2_500, dueDay = 5, overdue = true),
        cpPreviewDebt(8, cpPreviewOrg, DebtSide.RECEIVABLE, 42_000),
        cpPreviewDebt(9, cpPreviewLong, DebtSide.RECEIVABLE, 12_345_678),
        cpPreviewDebt(10, cpPreviewLong, DebtSide.RECEIVABLE, 50_000, currency = "USD"),
        cpPreviewDebt(11, cpPreviewArchived, DebtSide.RECEIVABLE, 1_000, closed = true),
    )
    return parties to debts
}

private fun cpPreviewMutual(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(cpPreviewMaria, cpPreviewIgor)
    val debts = listOf(
        cpPreviewDebt(21, cpPreviewMaria, DebtSide.RECEIVABLE, 5_000, dueDay = 25),
        cpPreviewDebt(22, cpPreviewMaria, DebtSide.PAYABLE, 5_000, dueDay = 20),
        cpPreviewDebt(23, cpPreviewIgor, DebtSide.PAYABLE, 2_500),
    )
    return parties to debts
}

private fun cpPreviewLongName(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(cpPreviewLong, cpPreviewOrg)
    val debts = listOf(
        cpPreviewDebt(31, cpPreviewLong, DebtSide.RECEIVABLE, 12_345_678, dueDay = 25),
        cpPreviewDebt(32, cpPreviewLong, DebtSide.RECEIVABLE, 987_654_321, currency = "USD"),
        cpPreviewDebt(33, cpPreviewOrg, DebtSide.PAYABLE, 2_100_000),
    )
    return parties to debts
}

@Composable
private fun PreviewCounterpartiesScreen(
    data: Pair<List<PartySummary>, List<DebtSummary>>,
    darkTheme: Boolean,
    initialFilter: CounterpartyListFilter = CounterpartyListFilter.ALL,
    initialQuery: String = "",
) {
    ExpeysiTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            CounterpartiesScreen(
                parties = data.first,
                debts = data.second,
                preferredCurrency = "RUB",
                readOnly = false,
                onOpenCounterparty = {},
                modifier = Modifier.fillMaxSize(),
                initialFilter = initialFilter,
                initialQuery = initialQuery,
            )
        }
    }
}

@Preview(name = "Counterparties · with debts · light", showBackground = true, widthDp = 400, heightDp = 1000)
@Composable
private fun CounterpartiesListLightPreview() {
    PreviewCounterpartiesScreen(cpPreviewList(), darkTheme = false)
}

@Preview(
    name = "Counterparties · with debts · dark",
    showBackground = true,
    widthDp = 400,
    heightDp = 1000,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartiesListDarkPreview() {
    PreviewCounterpartiesScreen(cpPreviewList(), darkTheme = true)
}

@Preview(name = "Counterparties · mutual zero net · light", showBackground = true, widthDp = 400, heightDp = 760)
@Composable
private fun CounterpartiesMutualPreview() {
    PreviewCounterpartiesScreen(cpPreviewMutual(), darkTheme = false)
}

@Preview(name = "Counterparties · long name · light", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun CounterpartiesLongNamePreview() {
    PreviewCounterpartiesScreen(cpPreviewLongName(), darkTheme = false)
}

@Preview(name = "Counterparties · no parties · light", showBackground = true, widthDp = 400, heightDp = 700)
@Composable
private fun CounterpartiesEmptyPreview() {
    PreviewCounterpartiesScreen(emptyList<PartySummary>() to emptyList(), darkTheme = false)
}

@Preview(name = "Counterparties · archive · light", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun CounterpartiesArchivePreview() {
    PreviewCounterpartiesScreen(
        cpPreviewList(),
        darkTheme = false,
        initialFilter = CounterpartyListFilter.ARCHIVED,
    )
}

@Preview(
    name = "Counterparties · no results · dark",
    showBackground = true,
    widthDp = 400,
    heightDp = 760,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun CounterpartiesNoResultsPreview() {
    PreviewCounterpartiesScreen(
        cpPreviewList(),
        darkTheme = true,
        initialQuery = "Нет такого контрагента",
    )
}

@Preview(
    name = "Counterparties · 320dp · large font",
    showBackground = true,
    widthDp = 320,
    heightDp = 1150,
    fontScale = 1.3f,
)
@Composable
private fun CounterpartiesNarrowLargeFontPreview() {
    PreviewCounterpartiesScreen(cpPreviewList(), darkTheme = false)
}
