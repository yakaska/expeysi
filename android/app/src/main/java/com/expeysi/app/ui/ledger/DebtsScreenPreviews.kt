package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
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
import java.util.Locale
import java.util.UUID

private val PREVIEW_LOCALE: Locale = Locale.forLanguageTag("ru-RU")

private fun previewMillis(day: Int, month: Int = 12): Long =
    LocalDate.of(2026, month, day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun previewParty(id: UUID, name: String, type: String = "PERSON") = PartySummary(
    id = id,
    name = name,
    type = type,
    note = "",
    archived = false,
)

private fun previewDebt(
    partyId: UUID,
    side: DebtSide,
    amountMinor: Long,
    currency: String = "RUB",
    openedDay: Int = 12,
    closed: Boolean = false,
    title: String = "",
) = DebtSummary(
    id = UUID.randomUUID(),
    partyId = partyId,
    currency = currency,
    originalSide = side,
    title = title,
    dueDate = null,
    note = "",
    balanceMinor = if (closed) 0L else if (side == DebtSide.RECEIVABLE) amountMinor else -amountMinor,
    partial = false,
    overdue = false,
    closed = closed,
    currentSide = if (closed) null else side,
    openingDate = previewMillis(openedDay),
)

private val pAnna = UUID.fromString("00000000-0000-0000-0000-000000000101")
private val pIgor = UUID.fromString("00000000-0000-0000-0000-000000000102")
private val pLong = UUID.fromString("00000000-0000-0000-0000-000000000103")
private val pMaria = UUID.fromString("00000000-0000-0000-0000-000000000104")
private val pDmitry = UUID.fromString("00000000-0000-0000-0000-000000000105")

private fun oneDirection(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(
        previewParty(pAnna, "Анна Петрова"),
        previewParty(pIgor, "Игорь Кузнецов"),
        previewParty(pLong, "Константин Александрович Воронцов-Свиридов"),
    )
    val debts = listOf(
        previewDebt(pAnna, DebtSide.RECEIVABLE, 100_0000L, openedDay = 12),
        previewDebt(pIgor, DebtSide.PAYABLE, 250_0000L, openedDay = 3),
        previewDebt(pLong, DebtSide.RECEIVABLE, 1000_0000L, openedDay = 5),
    )
    return parties to debts
}

private fun counterparties(): Pair<List<PartySummary>, List<DebtSummary>> {
    val pOrg = UUID.fromString("00000000-0000-0000-0000-000000000201")
    val pArchived = UUID.fromString("00000000-0000-0000-0000-000000000202")
    val parties = listOf(
        previewParty(pAnna, "Анна Петрова"),
        previewParty(pIgor, "Игорь Кузнецов"),
        previewParty(pLong, "Константин Александрович Воронцов-Свиридов"),
        previewParty(pOrg, "ООО «Ромашка и партнёры»", "ORGANIZATION"),
        previewParty(pArchived, "Мария Соколова"),
    )
    val debts = listOf(
        previewDebt(pAnna, DebtSide.RECEIVABLE, 100_0000L, openedDay = 12),
        previewDebt(pIgor, DebtSide.RECEIVABLE, 50_0000L, openedDay = 2),
        previewDebt(pIgor, DebtSide.PAYABLE, 20_0000L, openedDay = 4),
        previewDebt(pLong, DebtSide.RECEIVABLE, 1000_0000L, openedDay = 5),
        previewDebt(pOrg, DebtSide.RECEIVABLE, 500_0000L, closed = true),
        previewDebt(pArchived, DebtSide.RECEIVABLE, 100_0000L, closed = true),
    )
    return parties to debts
}

private fun mutual(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(
        previewParty(pMaria, "Мария Соколова"),
        previewParty(pLong, "Константин Александрович Воронцов-Свиридов"),
        previewParty(pAnna, "Анна Петрова"),
    )
    val debts = listOf(
        previewDebt(pMaria, DebtSide.RECEIVABLE, 300_0000L, openedDay = 12),
        previewDebt(pMaria, DebtSide.PAYABLE, 80_0000L, openedDay = 7),
        previewDebt(pLong, DebtSide.RECEIVABLE, 50_0000L, openedDay = 2),
        previewDebt(pLong, DebtSide.PAYABLE, 500_0000L, openedDay = 8),
        previewDebt(pAnna, DebtSide.RECEIVABLE, 100_0000L, openedDay = 1),
    )
    return parties to debts
}

private fun onlyClosed(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(
        previewParty(pAnna, "Анна Петрова"),
        previewParty(pIgor, "Игорь Кузнецов"),
    )
    val debts = listOf(
        previewDebt(pAnna, DebtSide.RECEIVABLE, 100_0000L, closed = true, title = "Ремонт"),
        previewDebt(pIgor, DebtSide.PAYABLE, 250_0000L, closed = true, title = "Поездка"),
    )
    return parties to debts
}

private fun manyDebts(): Pair<List<PartySummary>, List<DebtSummary>> {
    val names = listOf(
        "Константин Александрович Воронцов-Свиридов",
        "Анна Петрова",
        "Игорь Кузнецов",
        "Мария Соколова",
        "ООО «Ромашка и партнёры»",
        "Дмитрий Орлов",
        "Елена Васильева",
        "Алексей Смирнов",
        "Ольга Кузнецова",
        "Сергей Иванов",
        "Наталья Морозова",
        "Павел Соколов",
        "Татьяна Волкова",
        "Михаил Лебедев",
        "Ирина Новикова",
        "Андрей Фёдоров",
        "Светлана Павлова",
        "Виктор Семёнов",
        "Юлия Голубева",
        "Роман Виноградов",
        "Екатерина Богданова",
        "Артём Воробьёв",
        "Валентина Романова",
        "Григорий Захаров",
    )
    val parties = names.mapIndexed { index, name ->
        previewParty(UUID.nameUUIDFromBytes("debts-screen-party-$index".toByteArray()), name)
    }
    val debts = parties.flatMapIndexed { index, person ->
        val base = previewDebt(
            person.id,
            if (index % 5 == 4) DebtSide.PAYABLE else DebtSide.RECEIVABLE,
            (index + 1) * 12_345_600L,
            openedDay = (index % 28) + 1,
        )
        val extra = if (index < 3) {
            listOf(
                previewDebt(
                    person.id,
                    if (index % 5 == 4) DebtSide.RECEIVABLE else DebtSide.PAYABLE,
                    (index + 1) * 1_200_000L,
                    openedDay = 20,
                ),
            )
        } else {
            emptyList()
        }
        // Вторая валюта показывается при любой выбранной: сначала строки выбранной, затем остальные.
        val usd = if (index in 20..22) {
            listOf(previewDebt(person.id, DebtSide.RECEIVABLE, 500_0000L, currency = "USD", openedDay = 6))
        } else {
            emptyList()
        }
        listOf(base) + extra + usd
    }
    return parties to debts
}

private fun multiCurrencyDebts(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(
        previewParty(pAnna, "Анна Петрова"),
        previewParty(pIgor, "Игорь Кузнецов"),
        previewParty(pLong, "Константин Александрович Воронцов-Свиридов"),
    )
    val debts = listOf(
        previewDebt(pAnna, DebtSide.RECEIVABLE, 100_0000L, currency = "RUB", openedDay = 12, title = "Поездка"),
        previewDebt(pAnna, DebtSide.PAYABLE, 30_0000L, currency = "RUB", openedDay = 7, title = "За билеты"),
        previewDebt(pAnna, DebtSide.RECEIVABLE, 500_0000L, currency = "USD", openedDay = 9, title = "Долг в долларах"),
        previewDebt(pAnna, DebtSide.PAYABLE, 100_0000L, currency = "USD", openedDay = 4, title = "Аванс"),
        previewDebt(pAnna, DebtSide.RECEIVABLE, 200_0000L, currency = "EUR", openedDay = 6, title = "Сувениры"),
        previewDebt(pIgor, DebtSide.RECEIVABLE, 12_345_675_000L, currency = "RUB", openedDay = 15, title = "Ремонт"),
        previewDebt(pIgor, DebtSide.RECEIVABLE, 1_234_567_800L, currency = "USD", openedDay = 11, title = "Ноутбук"),
        previewDebt(pIgor, DebtSide.PAYABLE, 5_432_100_000L, currency = "EUR", openedDay = 8, title = "Штраф"),
        previewDebt(pAnna, DebtSide.RECEIVABLE, 100_0000L, currency = "RUB", openedDay = 2, closed = true, title = "Старый долг"),
        previewDebt(pAnna, DebtSide.PAYABLE, 50_0000L, currency = "USD", openedDay = 3, closed = true, title = "Закрытый валютный"),
    )
    return parties to debts
}

private fun usdOnlyDebts(): Pair<List<PartySummary>, List<DebtSummary>> {
    val parties = listOf(previewParty(pAnna, "Анна Петрова"))
    val debts = listOf(
        previewDebt(pAnna, DebtSide.RECEIVABLE, 500_0000L, currency = "USD", openedDay = 12, title = "Долг в долларах"),
    )
    return parties to debts
}

@Composable
private fun DebtsScreenPreview(
    parties: List<PartySummary>,
    debts: List<DebtSummary>,
    currency: String,
    dark: Boolean,
    expandedClosed: Boolean = false,
    partiesTab: Boolean = false,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                BookTopBar(
                    title = "Долги",
                    home = false,
                    onMenu = {},
                    onBack = {},
                    onBooks = {},
                    onHistory = {},
                )
                DebtsTab(
                    parties = parties,
                    debts = debts,
                    currency = currency,
                    readOnly = false,
                    onAddDebt = {},
                    onAddParty = {},
                    onOpenDebt = {},
                    onOpenCounterparty = {},
                    onOffsetForParty = { _, _, _ -> },
                    onEditParty = {},
                    onArchiveParty = {},
                    onRestoreParty = {},
                    onDeleteParty = {},
                    initiallyClosedExpanded = expandedClosed,
                    initiallySection = if (partiesTab) 1 else 0,
                    locale = PREVIEW_LOCALE,
                )
            }
        }
    }
}

@Preview(
    name = "Debts screen · empty · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenEmptyLightPreview() {
    DebtsScreenPreview(emptyList(), emptyList(), "RUB", dark = false)
}

@Preview(
    name = "Debts screen · empty · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsScreenEmptyDarkPreview() {
    DebtsScreenPreview(emptyList(), emptyList(), "RUB", dark = true)
}

@Preview(
    name = "Debts screen · one direction · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenOneDirectionLightPreview() {
    val (parties, debts) = oneDirection()
    DebtsScreenPreview(parties, debts, "RUB", dark = false)
}

@Preview(
    name = "Debts screen · one direction · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsScreenOneDirectionDarkPreview() {
    val (parties, debts) = oneDirection()
    DebtsScreenPreview(parties, debts, "RUB", dark = true)
}

@Preview(
    name = "Debts screen · mutual · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenMutualLightPreview() {
    val (parties, debts) = mutual()
    DebtsScreenPreview(parties, debts, "RUB", dark = false)
}

@Preview(
    name = "Debts screen · mutual · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsScreenMutualDarkPreview() {
    val (parties, debts) = mutual()
    DebtsScreenPreview(parties, debts, "RUB", dark = true)
}

@Preview(
    name = "Debts screen · only closed · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenOnlyClosedLightPreview() {
    val (parties, debts) = onlyClosed()
    DebtsScreenPreview(parties, debts, "RUB", dark = false)
}

@Preview(
    name = "Debts screen · closed expanded · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsScreenClosedExpandedDarkPreview() {
    val (parties, debts) = onlyClosed()
    DebtsScreenPreview(parties, debts, "RUB", dark = true, expandedClosed = true)
}

@Preview(
    name = "Debts screen · 24 · RUB · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenManyLightPreview() {
    val (parties, debts) = manyDebts()
    DebtsScreenPreview(parties, debts, "RUB", dark = false)
}

@Preview(
    name = "Debts screen · 24 · RUB · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsScreenManyDarkPreview() {
    val (parties, debts) = manyDebts()
    DebtsScreenPreview(parties, debts, "RUB", dark = true)
}

@Preview(
    name = "Debts screen · 24 · USD · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenManyUsdPreview() {
    val (parties, debts) = manyDebts()
    DebtsScreenPreview(parties, debts, "USD", dark = false)
}

@Preview(
    name = "Debts screen · three currencies, mutual by currency · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenMultiCurrencyLightPreview() {
    val (parties, debts) = multiCurrencyDebts()
    DebtsScreenPreview(parties, debts, "RUB", dark = false, expandedClosed = true)
}

@Preview(
    name = "Debts screen · three currencies, mutual by currency · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtsScreenMultiCurrencyDarkPreview() {
    val (parties, debts) = multiCurrencyDebts()
    DebtsScreenPreview(parties, debts, "RUB", dark = true, expandedClosed = true)
}

@Preview(
    name = "Debts screen · USD only, RUB selected · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 560,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtsScreenUsdOnlyLightPreview() {
    val (parties, debts) = usdOnlyDebts()
    DebtsScreenPreview(parties, debts, "RUB", dark = false)
}

@Preview(
    name = "Counterparties · empty · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun PartiesEmptyLightPreview() {
    DebtsScreenPreview(emptyList(), emptyList(), "RUB", dark = false, partiesTab = true)
}

@Preview(
    name = "Counterparties · empty · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PartiesEmptyDarkPreview() {
    DebtsScreenPreview(emptyList(), emptyList(), "RUB", dark = true, partiesTab = true)
}

@Preview(
    name = "Counterparties · list · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun PartiesListLightPreview() {
    val (parties, debts) = counterparties()
    DebtsScreenPreview(parties, debts, "RUB", dark = false, partiesTab = true)
}

@Preview(
    name = "Counterparties · list · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PartiesListDarkPreview() {
    val (parties, debts) = counterparties()
    DebtsScreenPreview(parties, debts, "RUB", dark = true, partiesTab = true)
}

@Preview(
    name = "Counterparties · 24 · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun PartiesManyLightPreview() {
    val (parties, debts) = manyDebts()
    DebtsScreenPreview(parties, debts, "RUB", dark = false, partiesTab = true)
}
