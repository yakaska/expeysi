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
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.DebtSide
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/*
 * Только демонстрационные данные для предпросмотров нового экрана долгов.
 * В продакшене эти функции не используются.
 */

private const val PREVIEW_MINOR_PER_UNIT: Long = 10_000L

private fun previewMoney(units: Long): Long = units * PREVIEW_MINOR_PER_UNIT

private fun previewUuid(index: Int): UUID = UUID(0x4D455448L, index.toLong())

private fun previewOpening(day: Int, month: Int = 11): Long = LocalDate.of(2026, month, day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun previewDue(day: Int, month: Int = 12): Long = LocalDate.of(2026, month, day).toEpochDay()

private fun previewParty(
    index: Int,
    name: String,
    type: String = "PERSON",
    archived: Boolean = false,
): PartySummary = PartySummary(
    id = previewUuid(index),
    name = name,
    type = type,
    note = "",
    archived = archived,
)

private fun previewDebt(
    index: Int,
    party: PartySummary,
    side: DebtSide,
    units: Long,
    currency: String = "RUB",
    title: String = "",
    dueDay: Int? = null,
    overdue: Boolean = false,
    openedDay: Int = 10,
    partial: Boolean = false,
    closed: Boolean = false,
): DebtSummary = DebtSummary(
    id = previewUuid(1000 + index),
    partyId = party.id,
    currency = currency,
    originalSide = side,
    title = title,
    dueDate = dueDay?.let { previewDue(it) },
    note = "",
    balanceMinor = if (closed) {
        0L
    } else if (side == DebtSide.RECEIVABLE) {
        previewMoney(units)
    } else {
        -previewMoney(units)
    },
    partial = partial && !closed,
    overdue = overdue && !closed,
    closed = closed,
    currentSide = if (closed) null else side,
    openingDate = previewOpening(openedDay),
)

private val previewMaria = previewParty(1, "Мария Соколова")
private val previewIgor = previewParty(2, "Игорь Кузнецов")
private val previewAnna = previewParty(3, "Анна Петрова")
private val previewOrg = previewParty(4, "ООО «Ромашка и партнёры»", type = "ORGANIZATION")
private val previewLongName = previewParty(5, "Константин Александрович Воронцов-Свиридов")
private val previewLongOrg = previewParty(6, "Акционерное общество «Северо-Западная логистическая компания»", type = "ORGANIZATION")

private fun previewSingleCurrency(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(previewMaria, previewIgor, previewAnna, previewOrg)
    val debts = listOf(
        previewDebt(1, previewMaria, DebtSide.RECEIVABLE, 18_500, title = "Аренда квартиры", dueDay = 25, openedDay = 2),
        previewDebt(2, previewMaria, DebtSide.PAYABLE, 7_500, title = "Билеты на концерт", dueDay = 20, openedDay = 5),
        previewDebt(3, previewIgor, DebtSide.PAYABLE, 2_500, dueDay = 5, overdue = true, openedDay = 3),
        previewDebt(4, previewOrg, DebtSide.RECEIVABLE, 42_000, title = "Оплата поставки", openedDay = 4),
        previewDebt(5, previewAnna, DebtSide.RECEIVABLE, 1_200, title = "Такси", dueDay = 28, openedDay = 8),
    )
    return parties to debts
}

private fun previewMultiCurrency(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(previewMaria, previewIgor, previewAnna, previewOrg)
    val debts = listOf(
        previewDebt(11, previewMaria, DebtSide.RECEIVABLE, 18_500, title = "Аренда квартиры", dueDay = 25, openedDay = 2),
        previewDebt(12, previewMaria, DebtSide.PAYABLE, 7_500, title = "Билеты на концерт", openedDay = 5),
        previewDebt(13, previewMaria, DebtSide.RECEIVABLE, 300, currency = "USD", title = "Поездка", openedDay = 3),
        previewDebt(14, previewMaria, DebtSide.PAYABLE, 120, currency = "USD", openedDay = 6),
        previewDebt(15, previewIgor, DebtSide.PAYABLE, 50, currency = "USD", dueDay = 18, openedDay = 4),
        previewDebt(16, previewIgor, DebtSide.RECEIVABLE, 220, currency = "EUR", title = "Отель", openedDay = 7),
        previewDebt(17, previewAnna, DebtSide.RECEIVABLE, 3_000, currency = "RUB", openedDay = 8),
        previewDebt(18, previewOrg, DebtSide.PAYABLE, 900, currency = "EUR", dueDay = 5, overdue = true, openedDay = 9),
    )
    return parties to debts
}

private fun previewZeroNet(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(previewMaria)
    val debts = listOf(
        previewDebt(21, previewMaria, DebtSide.RECEIVABLE, 5_000, title = "Поездка", openedDay = 2),
        previewDebt(22, previewMaria, DebtSide.PAYABLE, 5_000, title = "Продукты", openedDay = 5),
    )
    return parties to debts
}

private fun previewNoDebts(): Pair<List<PartySummary>, List<DebtSummary>> = listOf(previewMaria, previewIgor, previewOrg) to emptyList()

private fun previewLargeSums(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(previewLongName, previewLongOrg)
    val debts = listOf(
        previewDebt(31, previewLongName, DebtSide.RECEIVABLE, 12_345_678, title = "Квартира у моря", dueDay = 25, openedDay = 2),
        previewDebt(32, previewLongName, DebtSide.PAYABLE, 2_100_000, title = "Ремонт", dueDay = 20, openedDay = 5),
        previewDebt(33, previewLongOrg, DebtSide.RECEIVABLE, 987_654_321, title = "Годовой контракт на перевозку грузов", dueDay = 30, openedDay = 4),
    )
    return parties to debts
}

private fun previewOffsetOption(
    partyName: String,
    receivable: Long,
    payable: Long,
    currency: String = "RUB",
): DebtOffsetOption = DebtOffsetOption(
    partyId = previewMaria.id,
    partyName = partyName,
    partyType = "PERSON",
    currency = currency,
    receivableMinor = previewMoney(receivable),
    payableMinor = previewMoney(payable),
    receivableDebtId = previewUuid(5001),
    payableDebtId = previewUuid(5002),
)

@Composable
private fun PreviewDebtsScreen(
    data: Pair<List<PartySummary>, List<DebtSummary>>,
    preferredCurrency: String?,
    darkTheme: Boolean,
) {
    ExpeysiTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            DebtsScreen(
                debts = data.second,
                parties = data.first,
                preferredCurrency = preferredCurrency,
                busy = false,
                readOnly = false,
                onOpenCounterparty = {},
                onRepayDebt = {},
                onOpenGeneralOffset = {},
                onOpenDebtHistory = {},
                onConfirmOffset = { _, _, _, _, _ -> },
            )
        }
    }
}

@Preview(name = "Debts · single currency · light", showBackground = true, widthDp = 400, heightDp = 1150)
@Composable
private fun DebtsSingleCurrencyLightPreview() {
    PreviewDebtsScreen(previewSingleCurrency(), preferredCurrency = "RUB", darkTheme = false)
}

@Preview(
    name = "Debts · single currency · dark",
    showBackground = true,
    widthDp = 400,
    heightDp = 1150,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsSingleCurrencyDarkPreview() {
    PreviewDebtsScreen(previewSingleCurrency(), preferredCurrency = "RUB", darkTheme = true)
}

@Preview(name = "Debts · multi-currency · light", showBackground = true, widthDp = 400, heightDp = 1350)
@Composable
private fun DebtsMultiCurrencyLightPreview() {
    PreviewDebtsScreen(previewMultiCurrency(), preferredCurrency = "RUB", darkTheme = false)
}

@Preview(
    name = "Debts · multi-currency · dark",
    showBackground = true,
    widthDp = 400,
    heightDp = 1350,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsMultiCurrencyDarkPreview() {
    PreviewDebtsScreen(previewMultiCurrency(), preferredCurrency = "RUB", darkTheme = true)
}

@Preview(name = "Debts · mutual zero net · light", showBackground = true, widthDp = 400, heightDp = 900)
@Composable
private fun DebtsZeroNetLightPreview() {
    PreviewDebtsScreen(previewZeroNet(), preferredCurrency = "RUB", darkTheme = false)
}

@Preview(name = "Debts · no debts · light", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun DebtsNoDebtsPreview() {
    PreviewDebtsScreen(previewNoDebts(), preferredCurrency = "RUB", darkTheme = false)
}

@Preview(name = "Debts · long names · large sums · light", showBackground = true, widthDp = 400, heightDp = 1050)
@Composable
private fun DebtsLargeSumsPreview() {
    PreviewDebtsScreen(previewLargeSums(), preferredCurrency = "RUB", darkTheme = false)
}

@Preview(
    name = "Debts · 320dp · large font",
    showBackground = true,
    widthDp = 320,
    heightDp = 1350,
    fontScale = 1.3f,
)
@Composable
private fun DebtsNarrowLargeFontPreview() {
    PreviewDebtsScreen(previewLargeSums(), preferredCurrency = "RUB", darkTheme = false)
}

@Preview(name = "Debt offset · partial · light", showBackground = true, widthDp = 400, heightDp = 900)
@Composable
private fun DebtOffsetPartialPreview() {
    val option = previewOffsetOption("Мария Соколова", receivable = 25_000, payable = 10_000)
    ExpeysiTheme(darkTheme = false) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            DebtOffsetSheetContent(
                option = option,
                busy = false,
                onConfirm = { _, _ -> },
                initialAmountMinor = previewMoney(4_000),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(
    name = "Debt offset · closed · dark",
    showBackground = true,
    widthDp = 400,
    heightDp = 900,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtOffsetClosedPreview() {
    val option = previewOffsetOption("Мария Соколова", receivable = 5_000, payable = 5_000)
    ExpeysiTheme(darkTheme = true) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            DebtOffsetSheetContent(
                option = option,
                busy = false,
                onConfirm = { _, _ -> },
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(name = "Offset options sheet · light", showBackground = true, widthDp = 400, heightDp = 760)
@Composable
private fun DebtOffsetOptionsPreview() {
    val options = listOf(
        previewOffsetOption("Мария Соколова", receivable = 25_000, payable = 10_000),
        previewOffsetOption("ООО «Ромашка и партнёры»", receivable = 4_500, payable = 4_500, currency = "USD"),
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

@Preview(name = "Debt selection sheet · light", showBackground = true, widthDp = 400, heightDp = 720)
@Composable
private fun DebtSelectionPreview() {
    val data = previewSingleCurrency()
    val receivable = data.second.filter { it.currentSide == DebtSide.RECEIVABLE }
    ExpeysiTheme(darkTheme = false) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            DebtSelectionSheetContent(
                direction = DebtSide.RECEIVABLE,
                debts = receivable,
                parties = data.first,
                onSelect = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
