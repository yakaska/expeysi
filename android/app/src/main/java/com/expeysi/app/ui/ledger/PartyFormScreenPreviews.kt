package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.theme.ExpeysiTheme
import java.util.UUID

private val pfAnna = UUID.fromString("00000000-0000-0000-0000-000000000901")
private val pfSameName = UUID.fromString("00000000-0000-0000-0000-000000000902")
private val pfOrg = UUID.fromString("00000000-0000-0000-0000-000000000903")

private val pfAnnaParty = PartySummary(
    id = pfAnna,
    name = "Анна Петрова",
    type = PARTY_TYPE_PERSON,
    note = "Подруга, вместе ездили в Казань.",
    archived = false,
)
private val pfOtherAnna = PartySummary(
    id = pfSameName,
    name = "  анна петрова  ",
    type = PARTY_TYPE_PERSON,
    note = "",
    archived = false,
)
private val pfOrganization = PartySummary(
    id = pfOrg,
    name = "ООО «Ромашка и партнёры»",
    type = PARTY_TYPE_ORGANIZATION,
    note = "Поставщик материалов.",
    archived = false,
)

@Composable
private fun PFormPreview(
    parties: List<PartySummary>,
    party: PartySummary?,
    dark: Boolean,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            PartyFormScreen(
                parties = parties,
                party = party,
                busy = false,
                error = null,
                onBack = {},
                onClearError = {},
                onSave = { _, _, _ -> },
            )
        }
    }
}

@Preview(
    name = "New counterparty · empty, name focused · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun PartyFormNewPersonLightPreview() {
    PFormPreview(
        parties = listOf(pfAnnaParty),
        party = null,
        dark = false,
    )
}

@Preview(
    name = "Edit counterparty · duplicate hint · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun PartyFormEditDuplicateLightPreview() {
    PFormPreview(
        parties = listOf(pfAnnaParty, pfOtherAnna),
        party = pfAnnaParty,
        dark = false,
    )
}

@Preview(
    name = "Edit organization · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PartyFormEditOrgDarkPreview() {
    PFormPreview(
        parties = listOf(pfOrganization),
        party = pfOrganization,
        dark = true,
    )
}
