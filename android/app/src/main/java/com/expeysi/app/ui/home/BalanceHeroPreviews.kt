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
import com.expeysi.app.ui.common.MoneyText
import com.expeysi.app.ui.theme.ExpeysiTheme
import java.util.Locale

private const val PREVIEW_CURRENCY = "RUB"
private const val PREVIEW_TOTAL_MINOR = -12_345_675_000L
private val PREVIEW_LOCALE: Locale = Locale.forLanguageTag("ru-RU")
private val PREVIEW_CURRENCIES = listOf("RUB", "USD")

private fun previewAccount(
    id: String,
    name: String,
    iconKey: String,
    colorKey: String,
    balanceMinor: Long,
) = HomeAccount(
    id = id,
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    amount = MoneyText.money(balanceMinor, PREVIEW_CURRENCY, PREVIEW_LOCALE),
    negative = balanceMinor < 0,
)

private fun previewAccounts(): List<HomeAccount> = listOf(
    previewAccount("card", "Карта для ежедневных расходов и крупных покупок", "credit_card", "blue", 420_0000L),
    previewAccount("cash", "Наличные", "payments", "green", -12_349_875_000L),
    previewAccount("savings", "Вклад", "savings", "purple", 0L),
    previewAccount("wallet", "Кошелёк", "wallet", "orange", 0L),
    previewAccount("bank", "Банковский счёт", "account_balance", "teal", 0L),
    previewAccount("travel", "Дорожный счёт", "flight", "pink", 0L),
    previewAccount("business", "Счёт для бизнеса", "work", "brown", 0L),
)

@Composable
private fun BalanceHeroPreview(
    accounts: List<HomeAccount>,
    dark: Boolean,
    expanded: Boolean,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                BalanceHero(
                    name = null,
                    totals = listOf(
                        HomeTotal(
                            MoneyText.money(PREVIEW_TOTAL_MINOR, PREVIEW_CURRENCY, PREVIEW_LOCALE),
                            negative = true,
                        ),
                    ),
                    accounts = accounts,
                    onAccountClick = {},
                    onAddAccountClick = {},
                    onBalanceSwitcherClick = {},
                    switchLabel = null,
                    currencyCode = PREVIEW_CURRENCY,
                    currencies = PREVIEW_CURRENCIES,
                    onCurrencySelect = {},
                    initiallyExpanded = expanded,
                    expanded = expanded,
                )
            }
        }
    }
}

@Preview(
    name = "2 счёта · Light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 620,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun BalanceHeroTwoAccountsLightPreview() {
    BalanceHeroPreview(accounts = previewAccounts().take(2), dark = false, expanded = false)
}

@Preview(
    name = "2 счёта · Dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 620,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BalanceHeroTwoAccountsDarkPreview() {
    BalanceHeroPreview(accounts = previewAccounts().take(2), dark = true, expanded = false)
}

@Preview(
    name = "7 счетов · Light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun BalanceHeroSevenAccountsLightPreview() {
    BalanceHeroPreview(accounts = previewAccounts(), dark = false, expanded = false)
}

@Preview(
    name = "7 счетов · Dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 760,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BalanceHeroSevenAccountsDarkPreview() {
    BalanceHeroPreview(accounts = previewAccounts(), dark = true, expanded = false)
}

@Preview(
    name = "7 счетов раскрыто · Light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun BalanceHeroSevenAccountsExpandedLightPreview() {
    BalanceHeroPreview(accounts = previewAccounts(), dark = false, expanded = true)
}

@Preview(
    name = "7 счетов раскрыто · Dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BalanceHeroSevenAccountsExpandedDarkPreview() {
    BalanceHeroPreview(accounts = previewAccounts(), dark = true, expanded = true)
}
