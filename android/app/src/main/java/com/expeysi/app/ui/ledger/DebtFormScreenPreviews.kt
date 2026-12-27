package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.DebtSide
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

private val DEBT_FORM_PREVIEW_LOCALE: Locale = Locale.forLanguageTag("ru-RU")
private val formPartyAnna = UUID.fromString("00000000-0000-0000-0000-000000000601")
private val formPartyLong = UUID.fromString("00000000-0000-0000-0000-000000000602")
private val formCard = AccountSummary(
    id = UUID.fromString("00000000-0000-0000-0000-000000000603"),
    name = "Карта",
    currency = "RUB",
    iconKey = "credit_card",
    colorKey = "blue",
    archived = false,
    balanceMinor = -5_100_000L,
    used = true,
)
private val formCash = AccountSummary(
    id = UUID.fromString("00000000-0000-0000-0000-000000000604"),
    name = "Наличные",
    currency = "RUB",
    iconKey = "payments",
    colorKey = "green",
    archived = false,
    balanceMinor = 900_000L,
    used = true,
)
private val formUsd = AccountSummary(
    id = UUID.fromString("00000000-0000-0000-0000-000000000605"),
    name = "Валютный счёт",
    currency = "USD",
    iconKey = "account_balance",
    colorKey = "teal",
    archived = false,
    balanceMinor = 9_800_000L,
    used = true,
)
private val formParties = listOf(
    PartySummary(formPartyAnna, "Анна Петрова", "PERSON", "", false),
    PartySummary(formPartyLong, "Константин Александрович Воронцов-Свиридов", "PERSON", "", false),
)

@Composable
private fun DebtFormPreview(
    dark: Boolean,
    editing: Boolean = false,
    partyId: UUID? = null,
    accountId: UUID? = null,
    currency: String? = null,
    longNames: Boolean = false,
    currencies: List<String> = listOf("RUB", "USD"),
    initiallyPartyError: Boolean = false,
    amount: String = "",
    payment: String = "",
    dueDate: LocalDate? = null,
    side: DebtSide = DebtSide.RECEIVABLE,
) {
    val accounts = if (longNames) {
        listOf(
            formCard.copy(name = "Карта для ежедневных расходов и крупных покупок"),
            formCash,
            formUsd,
        )
    } else {
        listOf(formCard, formCash, formUsd)
    }
    val visibleAccounts = if (currencies.size == 1) {
        accounts.filter { it.currency == currencies.first() }
    } else {
        accounts
    }
    val parties = if (longNames) formParties else listOf(formParties.first())
    val debt = if (editing) {
        DebtSummary(
            id = UUID.fromString("00000000-0000-0000-0000-000000000606"),
            partyId = formPartyLong,
            currency = "RUB",
            originalSide = DebtSide.RECEIVABLE,
            title = "Ремонт кухни",
            dueDate = LocalDate.now().plusDays(7).toEpochDay(),
            note = "Взяли на материалы и работу мастеров. Остаток вернём после получения премии.",
            balanceMinor = 1_000_000L,
            partial = true,
            overdue = false,
            closed = false,
            currentSide = DebtSide.RECEIVABLE,
            openingDate = System.currentTimeMillis(),
        )
    } else {
        null
    }
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            DebtFormScreen(
                accounts = visibleAccounts,
                parties = parties,
                currencies = currencies,
                debt = debt,
                busy = false,
                error = null,
                onBack = {},
                onClearError = {},
                onCreate = { _, _, _, _, _, _, _, _, _, _ -> },
                onUpdate = { _, _, _, _ -> },
                preselectedPartyId = partyId,
                preselectedCurrency = currency,
                preselectedAccountId = accountId,
                initiallyPartyError = initiallyPartyError,
                initiallyAmountText = amount,
                initiallyPaymentText = payment,
                initiallyDueDate = dueDate,
                initiallySide = side,
            )
        }
    }
}

@Preview(
    name = "New debt · empty · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 860,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormNewEmptyLightPreview() {
    DebtFormPreview(dark = false)
}

@Preview(
    name = "New debt · account, one currency · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtFormNewAccountDarkPreview() {
    DebtFormPreview(
        dark = true,
        partyId = formPartyAnna,
        accountId = formCard.id,
        currencies = listOf("RUB"),
    )
}

@Preview(
    name = "New debt · no account, several currencies · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 940,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormNewNoAccountMultiLightPreview() {
    DebtFormPreview(
        dark = false,
        partyId = formPartyAnna,
        currency = "RUB",
    )
}

@Preview(
    name = "New debt · cross-currency · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtFormNewCrossCurrencyDarkPreview() {
    DebtFormPreview(
        dark = true,
        partyId = formPartyAnna,
        accountId = formCard.id,
        currency = "USD",
    )
}

@Preview(
    name = "New debt · long names · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormNewLongNamesLightPreview() {
    DebtFormPreview(
        dark = false,
        partyId = formPartyLong,
        accountId = formCard.id,
        longNames = true,
    )
}

@Preview(
    name = "Edit debt · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormEditLightPreview() {
    DebtFormPreview(dark = false, editing = true, longNames = true)
}

@Preview(
    name = "Edit debt · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DebtFormEditDarkPreview() {
    DebtFormPreview(dark = true, editing = true, longNames = true)
}

@Preview(
    name = "New debt · several currencies, account · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 960,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormNewAccountMultiLightPreview() {
    DebtFormPreview(
        dark = false,
        partyId = formPartyAnna,
        accountId = formCash.id,
    )
}

@Preview(
    name = "New debt · party error on row · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 860,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormPartyErrorLightPreview() {
    DebtFormPreview(dark = false, initiallyPartyError = true)
}

@Preview(
    name = "New debt · filled, save enabled · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormNewFilledLightPreview() {
    DebtFormPreview(
        dark = false,
        partyId = formPartyAnna,
        accountId = formCard.id,
        currencies = listOf("RUB"),
        amount = "100",
    )
}

@Preview(
    name = "New debt · due date set · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormNewDueDateLightPreview() {
    DebtFormPreview(
        dark = false,
        partyId = formPartyAnna,
        accountId = formCard.id,
        currencies = listOf("RUB"),
        dueDate = LocalDate.of(2026, 12, 31),
    )
}

@Preview(
    name = "New debt · payable, due set · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DebtFormNewPayableDueLightPreview() {
    DebtFormPreview(
        dark = false,
        partyId = formPartyAnna,
        accountId = formCard.id,
        currencies = listOf("RUB"),
        dueDate = LocalDate.of(2026, 12, 31),
        side = DebtSide.PAYABLE,
    )
}
