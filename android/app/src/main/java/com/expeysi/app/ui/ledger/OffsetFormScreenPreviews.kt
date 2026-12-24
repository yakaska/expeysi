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

private val ofAnna = UUID.fromString("00000000-0000-0000-0000-000000001001")
private val ofIvan = UUID.fromString("00000000-0000-0000-0000-000000001002")
private val ofLong = UUID.fromString("00000000-0000-0000-0000-000000001003")
private val ofOrg = UUID.fromString("00000000-0000-0000-0000-000000001004")

private fun ofParty(id: UUID, name: String, type: String = PARTY_TYPE_PERSON) = PartySummary(
    id = id,
    name = name,
    type = type,
    note = "",
    archived = false,
)

private fun ofDebt(
    id: UUID,
    partyId: UUID,
    side: DebtSide,
    amountMinor: Long,
    currency: String = "RUB",
    title: String = "",
) = DebtSummary(
    id = id,
    partyId = partyId,
    currency = currency,
    originalSide = side,
    title = title,
    dueDate = null,
    note = "",
    balanceMinor = if (side == DebtSide.RECEIVABLE) amountMinor else -amountMinor,
    partial = false,
    overdue = false,
    closed = false,
    currentSide = side,
    openingDate = LocalDate.of(2026, 12, 10)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli(),
)

private val ofFullAnna = listOf(
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001011"), ofAnna, DebtSide.RECEIVABLE, 1_000_000L),
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001012"), ofAnna, DebtSide.PAYABLE, 1_000_000L),
)

private val ofPartialAnna = listOf(
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001021"), ofAnna, DebtSide.RECEIVABLE, 1_000_000L),
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001022"), ofAnna, DebtSide.PAYABLE, 10_000_000L),
)

private val ofDifferentParties = listOf(
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001031"), ofAnna, DebtSide.RECEIVABLE, 5_000_000L),
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001032"), ofIvan, DebtSide.PAYABLE, 10_000_000L),
)

private val ofCrossCurrency = listOf(
    ofDebt(
        UUID.fromString("00000000-0000-0000-0000-000000001041"),
        ofAnna,
        DebtSide.RECEIVABLE,
        1_000_000L,
        currency = "USD",
        title = "Поездка в Казань",
    ),
    ofDebt(
        UUID.fromString("00000000-0000-0000-0000-000000001042"),
        ofAnna,
        DebtSide.PAYABLE,
        10_000_000L,
        currency = "RUB",
    ),
)

private val ofLongNames = listOf(
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001051"), ofLong, DebtSide.RECEIVABLE, 5_000_000L),
    ofDebt(UUID.fromString("00000000-0000-0000-0000-000000001052"), ofOrg, DebtSide.PAYABLE, 10_000_000L),
)

private val ofParties = listOf(
    ofParty(ofAnna, "Анна Петрова"),
    ofParty(ofIvan, "Иван Петров"),
    ofParty(ofLong, "Константин Александрович Воронцов-Свиридов"),
    ofParty(ofOrg, "ООО «Ромашка и партнёры»", PARTY_TYPE_ORGANIZATION),
)

@Composable
private fun OffsetPreview(
    debts: List<DebtSummary>,
    parties: List<PartySummary>,
    firstId: UUID?,
    secondId: UUID?,
    dark: Boolean,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            OffsetFormScreen(
                debts = debts,
                parties = parties,
                busy = false,
                error = null,
                onBack = {},
                onClearError = {},
                onSave = { _, _, _, _, _, _ -> },
                initialFirstDebtId = firstId,
                initialSecondDebtId = secondId,
            )
        }
    }
}

@Preview(
    name = "Offset · same currency · full · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun OffsetFullSameCurrencyLightPreview() {
    OffsetPreview(
        debts = ofFullAnna,
        parties = ofParties,
        firstId = ofFullAnna[0].id,
        secondId = ofFullAnna[1].id,
        dark = false,
    )
}

@Preview(
    name = "Offset · same currency · partial 100 / 1 000 · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun OffsetPartialSameCurrencyLightPreview() {
    OffsetPreview(
        debts = ofPartialAnna,
        parties = ofParties,
        firstId = ofPartialAnna[0].id,
        secondId = ofPartialAnna[1].id,
        dark = false,
    )
}

@Preview(
    name = "Offset · different counterparties · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun OffsetDifferentPartiesLightPreview() {
    OffsetPreview(
        debts = ofDifferentParties,
        parties = ofParties,
        firstId = ofDifferentParties[0].id,
        secondId = ofDifferentParties[1].id,
        dark = false,
    )
}

@Preview(
    name = "Offset · different currencies, debt title · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1040,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun OffsetCrossCurrencyLightPreview() {
    OffsetPreview(
        debts = ofCrossCurrency,
        parties = ofParties,
        firstId = ofCrossCurrency[0].id,
        secondId = ofCrossCurrency[1].id,
        dark = false,
    )
}

@Preview(
    name = "Offset · different currencies · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1040,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun OffsetCrossCurrencyDarkPreview() {
    OffsetPreview(
        debts = ofCrossCurrency,
        parties = ofParties,
        firstId = ofCrossCurrency[0].id,
        secondId = ofCrossCurrency[1].id,
        dark = true,
    )
}

@Preview(
    name = "Offset · long names · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun OffsetLongNamesLightPreview() {
    OffsetPreview(
        debts = ofLongNames,
        parties = ofParties,
        firstId = ofLongNames[0].id,
        secondId = ofLongNames[1].id,
        dark = false,
    )
}

@Preview(
    name = "Offset · no debts selected · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 860,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun OffsetNoDebtsLightPreview() {
    OffsetPreview(
        debts = emptyList(),
        parties = ofParties,
        firstId = null,
        secondId = null,
        dark = false,
    )
}
