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

private fun pickerParty(index: Int, name: String, type: String = "PERSON") = PartySummary(
    UUID.fromString("00000000-0000-0000-0000-0000000008%02d".format(index)),
    name,
    type,
    "",
    false,
)

private val shortParties = listOf(
    pickerParty(1, "Анна Петрова"),
    pickerParty(2, "ООО «Ромашка и партнёры»", "ORGANIZATION"),
    pickerParty(3, "Константин Александрович Воронцов-Свиридов"),
)

private val manyParties = listOf(
    pickerParty(1, "Анна Петрова"),
    pickerParty(2, "Борис Иванов"),
    pickerParty(3, "Вера Смирнова"),
    pickerParty(4, "Глеб Кузнецов"),
    pickerParty(5, "Дарья Попова"),
    pickerParty(6, "Егор Соколов"),
    pickerParty(7, "Жанна Лебедева"),
    pickerParty(8, "Зоя Новикова"),
    pickerParty(9, "ООО «Ромашка и партнёры»", "ORGANIZATION"),
)

@Composable
private fun PickerPreview(parties: List<PartySummary>, dark: Boolean, selected: UUID?) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            PartyPickerDialog(
                title = "Контрагент",
                parties = parties,
                selectedId = selected,
                onSelect = {},
                onAdd = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(
    name = "Party picker · short list wraps · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 640,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun PartyPickerShortLightPreview() {
    PickerPreview(shortParties, dark = false, selected = shortParties.first().id)
}

@Preview(
    name = "Party picker · search over 7 · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 720,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun PartyPickerManyDarkPreview() {
    PickerPreview(manyParties, dark = true, selected = manyParties[7].id)
}
