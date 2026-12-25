package com.expeysi.app.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import com.expeysi.app.ui.ledger.debtCurrencyBalances
import com.expeysi.core.ledger.DebtSide
import java.util.Locale
import java.util.UUID

private val PREVIEW_LOCALE: Locale = Locale.forLanguageTag("ru-RU")
private val previewIvan = UUID.fromString("00000000-0000-0000-0000-000000000001")
private val previewAnna = UUID.fromString("00000000-0000-0000-0000-000000000002")
private val previewLong = UUID.fromString("00000000-0000-0000-0000-000000000003")

private fun previewParty(id: UUID, name: String) = PartySummary(
    id = id,
    name = name,
    type = "PERSON",
    note = "",
    archived = false,
)

private fun previewDebt(
    partyId: UUID,
    side: DebtSide,
    amountMinor: Long,
    currency: String = "RUB",
    closed: Boolean = false,
) = DebtSummary(
    id = UUID.randomUUID(),
    partyId = partyId,
    currency = currency,
    originalSide = side,
    title = "",
    dueDate = null,
    note = "",
    balanceMinor = if (side == DebtSide.RECEIVABLE) amountMinor else -amountMinor,
    partial = false,
    overdue = false,
    closed = closed,
    currentSide = if (closed) null else side,
    openingDate = 1L,
)

private fun oneDirectionDebts(): List<DebtSummary> = listOf(
    previewDebt(previewIvan, DebtSide.RECEIVABLE, 12_345_675_000L),
)

private fun threeDebts(): List<DebtSummary> = listOf(
    previewDebt(previewLong, DebtSide.RECEIVABLE, 12_345_675_000L),
    previewDebt(previewAnna, DebtSide.RECEIVABLE, 2_500_000_000L, currency = "USD"),
    previewDebt(previewIvan, DebtSide.PAYABLE, 9_876_543_200L),
)

private fun tenDebts(): List<DebtSummary> {
    val names = listOf(
        "Иван Петров",
        "Анна Смирнова",
        "Константин Александрович Воронцов-Свиридов",
        "Мария",
        "ООО «Ромашка и партнёры»",
        "Дмитрий Кузнецов",
        "Елена Соколова",
        "Алексей",
        "Ольга Васильева",
        "Сергей Иванов",
    )
    return names.mapIndexed { index, name ->
        val id = UUID.nameUUIDFromBytes("preview-party-$index".toByteArray())
        val minor = (index + 1) * 123_456_700L
        if (index == 4 || index == 8) {
            previewDebt(id, DebtSide.PAYABLE, minor, currency = if (index == 8) "USD" else "RUB")
        } else {
            previewDebt(id, DebtSide.RECEIVABLE, minor, currency = if (index == 7) "USD" else "RUB")
        }
    }
}

private fun usdOnlyDebts(): List<DebtSummary> = listOf(
    previewDebt(previewIvan, DebtSide.RECEIVABLE, 123_456_789_000L, currency = "USD"),
)

private fun threeCurrencyDebts(): List<DebtSummary> = listOf(
    previewDebt(previewAnna, DebtSide.RECEIVABLE, 12_345_675_000L, currency = "RUB"),
    previewDebt(previewIvan, DebtSide.PAYABLE, 98_765_432_100L, currency = "RUB"),
    previewDebt(previewIvan, DebtSide.RECEIVABLE, 9_876_543_200L, currency = "USD"),
    previewDebt(previewAnna, DebtSide.PAYABLE, 1_234_567_800L, currency = "USD"),
    previewDebt(previewLong, DebtSide.RECEIVABLE, 5_432_100_000L, currency = "EUR"),
)

private fun tenParties(): List<PartySummary> {
    val names = listOf(
        "Иван Петров",
        "Анна Смирнова",
        "Константин Александрович Воронцов-Свиридов",
        "Мария",
        "ООО «Ромашка и партнёры»",
        "Дмитрий Кузнецов",
        "Елена Соколова",
        "Алексей",
        "Ольга Васильева",
        "Сергей Иванов",
    )
    return names.mapIndexed { index, name ->
        previewParty(UUID.nameUUIDFromBytes("preview-party-$index".toByteArray()), name)
    }
}

private fun threeParties(): List<PartySummary> = listOf(
    previewParty(previewLong, "Константин Александрович Воронцов-Свиридов"),
    previewParty(previewAnna, "Анна Смирнова"),
    previewParty(previewIvan, "Иван Петров"),
)

@Composable
private fun HomeDebtsPreview(
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    dark: Boolean,
) {
    val balances = debtCurrencyBalances(debts)
    val selected = "RUB".takeIf { code -> balances.any { it.currency == code } }
        ?: balances.firstOrNull()?.currency
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                HomeDebtsCard(
                    balances = balances,
                    selectedCurrency = selected,
                    onSelectCurrency = {},
                    onOpenDebts = {},
                    locale = PREVIEW_LOCALE,
                )
            }
        }
    }
}

@Preview(
    name = "Debts · empty · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 360,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeDebtsEmptyLightPreview() {
    HomeDebtsPreview(emptyList(), emptyList(), dark = false)
}

@Preview(
    name = "Debts · empty · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 360,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeDebtsEmptyDarkPreview() {
    HomeDebtsPreview(emptyList(), emptyList(), dark = true)
}

@Preview(
    name = "Debts · history only · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 360,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeDebtsHistoryOnlyLightPreview() {
    HomeDebtsPreview(
        debts = listOf(previewDebt(previewIvan, DebtSide.RECEIVABLE, 12_345_675_000L, closed = true)),
        parties = listOf(previewParty(previewIvan, "Иван Петров")),
        dark = false,
    )
}

@Preview(
    name = "Debts · one direction · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeDebtsOneDirectionLightPreview() {
    HomeDebtsPreview(
        debts = oneDirectionDebts(),
        parties = listOf(previewParty(previewIvan, "Иван Петров")),
        dark = false,
    )
}

@Preview(
    name = "Debts · one direction · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeDebtsOneDirectionDarkPreview() {
    HomeDebtsPreview(
        debts = oneDirectionDebts(),
        parties = listOf(previewParty(previewIvan, "Иван Петров")),
        dark = true,
    )
}

@Preview(
    name = "Debts · 3 · two currencies · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeDebtsThreeLightPreview() {
    HomeDebtsPreview(threeDebts(), threeParties(), dark = false)
}

@Preview(
    name = "Debts · 3 · two currencies · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeDebtsThreeDarkPreview() {
    HomeDebtsPreview(threeDebts(), threeParties(), dark = true)
}

@Preview(
    name = "Debts · 10 · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeDebtsTenLightPreview() {
    HomeDebtsPreview(tenDebts(), tenParties(), dark = false)
}

@Preview(
    name = "Debts · 10 · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 700,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeDebtsTenDarkPreview() {
    HomeDebtsPreview(tenDebts(), tenParties(), dark = true)
}

@Preview(
    name = "Debts · USD only, RUB selected · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 520,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeDebtsUsdOnlyLightPreview() {
    HomeDebtsPreview(
        usdOnlyDebts(),
        listOf(previewParty(previewIvan, "Иван Петров")),
        dark = false,
    )
}

@Preview(
    name = "Debts · three currencies · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun HomeDebtsThreeCurrenciesLightPreview() {
    HomeDebtsPreview(threeCurrencyDebts(), threeParties(), dark = false)
}

@Preview(
    name = "Debts · three currencies · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeDebtsThreeCurrenciesDarkPreview() {
    HomeDebtsPreview(threeCurrencyDebts(), threeParties(), dark = true)
}
