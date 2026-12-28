package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.data.db.CurrencyEntity
import com.expeysi.app.data.seed.CurrencySeed
import com.expeysi.app.data.seed.CurrencyTier
import com.expeysi.app.ui.balances.PickerSection
import com.expeysi.app.ui.balances.SectionKind
import com.expeysi.app.ui.balances.buildPickerSections
import com.expeysi.app.ui.balances.searchCurrencies
import com.expeysi.app.ui.common.CurrencyLabels
import java.util.Locale

/** Общий выбор валюты для книги и счёта; курс и валюту существующего счёта не меняет. */
@Composable
fun LedgerCurrencyDialog(
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    asSheet: Boolean = false,
) {
    val currencies = remember {
        CurrencySeed.all
            .filter { CurrencySeed.tierOf(it.code) != CurrencyTier.HIDDEN }
            .map { CurrencyEntity(it.code, it.name, it.symbol) }
    }
    var query by remember { mutableStateOf("") }
    val userLocaleCountry = Locale.getDefault().country
    val sections: List<PickerSection> = remember(currencies, selectedCode, query, userLocaleCountry) {
        if (query.isBlank()) {
            buildPickerSections(
                all = currencies,
                selectedCode = selectedCode,
                usedCodes = emptyList(),
                recentCodes = emptyList(),
                userLocaleCode = userLocaleCountry,
                showAll = true,
            )
        } else {
            searchCurrencies(
                all = currencies,
                selectedCode = selectedCode,
                usedCodes = emptyList(),
                query = query,
            )
        }
    }
    if (asSheet) {
        AccountCurrencySheet(selectedCode, sections, query, { query = it }, onSelect, onDismiss)
        return
    }

    val labels = remember(currencies) { currencies.associate { it.code to CurrencyLabels.title(it.code) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.book_currency_title)) },
        text = {
            Column {
                FinancialSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.common_search),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp)
                        .padding(top = 8.dp),
                ) {
                    if (sections.all { it.items.isEmpty() }) {
                        item {
                            AppEmptyState(R.drawable.empty_search, stringResource(R.string.currency_picker_no_results), compact = true)
                        }
                    }
                    sections.forEach { section ->
                        if (section.kind != SectionKind.SEARCH) {
                            item(key = "header-${section.kind}") {
                                Text(
                                    text = stringResource(sectionTitle(section.kind)),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(start = 4.dp, top = 6.dp, bottom = 4.dp),
                                )
                            }
                        }
                        items(section.items, key = { "${section.kind}-${it.code}" }) { currency ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = labels[currency.code].orEmpty().ifBlank { currency.code },
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        if (currency.symbol.equals(currency.code, ignoreCase = true)) {
                                            currency.code
                                        } else {
                                            "${currency.code} · ${currency.symbol}"
                                        },
                                    )
                                },
                                trailingContent = {
                                    if (currency.code == selectedCode) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                modifier = Modifier.clickable { onSelect(currency.code) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

internal fun sectionTitle(kind: SectionKind): Int = when (kind) {
    SectionKind.CURRENT -> R.string.balance_currency_current
    SectionKind.RECENT -> R.string.balance_currency_recent
    SectionKind.USED -> R.string.balance_currency_used
    SectionKind.POPULAR -> R.string.balance_currency_popular
    SectionKind.REST -> R.string.balance_currency_rest
    SectionKind.SEARCH -> R.string.balance_currency_rest
}
