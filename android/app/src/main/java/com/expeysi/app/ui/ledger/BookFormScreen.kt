package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.db.CurrencyEntity
import com.expeysi.app.data.ledger.BookSummary
import com.expeysi.app.data.ledger.Template
import com.expeysi.app.data.seed.CurrencySeed
import com.expeysi.app.ui.balances.PickerSection
import com.expeysi.app.ui.balances.SectionKind
import com.expeysi.app.ui.balances.buildPickerSections
import com.expeysi.app.ui.balances.searchCurrencies
import com.expeysi.app.ui.common.CurrencyLabels
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.icons.BalanceIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.ColorGrid
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.icons.IconGrid
import java.util.Locale

private const val DEFAULT_ICON = "wallet"
private const val DEFAULT_COLOR = "orange"
private const val DEFAULT_CURRENCY = "RUB"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookFormScreen(
    book: BookSummary?,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onCreate: (
        name: String,
        iconKey: String,
        colorKey: String,
        seedAccounts: Boolean,
        currency: String,
        categories: List<Template>,
        accountNames: List<String>,
    ) -> Unit,
    onUpdate: (name: String, iconKey: String, colorKey: String) -> Unit,
) {
    val editing = book != null
    var name by rememberSaveable(book?.id) { mutableStateOf(book?.name.orEmpty()) }
    var iconKey by rememberSaveable(book?.id) { mutableStateOf(book?.iconKey?.ifBlank { DEFAULT_ICON } ?: DEFAULT_ICON) }
    var colorKey by rememberSaveable(book?.id) { mutableStateOf(book?.colorKey?.ifBlank { DEFAULT_COLOR } ?: DEFAULT_COLOR) }
    var seedAccounts by rememberSaveable { mutableStateOf(true) }
    var currency by rememberSaveable { mutableStateOf(DEFAULT_CURRENCY) }
    var showNameError by remember { mutableStateOf(false) }
    var showCurrency by remember { mutableStateOf(false) }
    val nameError = showNameError && name.isBlank()
    val errorText = error?.asString()
    val templates = BookSeeds.templates()
    val accountNames = BookSeeds.accountNames()

    if (showCurrency) {
        BookCurrencyDialog(
            selectedCode = currency,
            onSelect = {
                currency = it
                showCurrency = false
            },
            onDismiss = { showCurrency = false },
        )
    }

    fun clearErrors() {
        if (error != null) onClearError()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (editing) R.string.book_edit_title else R.string.book_new_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            SaveButton(
                enabled = name.isNotBlank() && !busy,
                onClick = {
                    if (name.isBlank()) {
                        showNameError = true
                    } else if (editing) {
                        onUpdate(name.trim(), iconKey, colorKey)
                    } else {
                        onCreate(name.trim(), iconKey, colorKey, seedAccounts, currency, templates, accountNames)
                    }
                },
                onDisabledClick = { if (name.isBlank()) showNameError = true },
                textRes = if (editing) R.string.common_save else R.string.book_create_action,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(16.dp),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BalanceIcon(
                    name = name,
                    iconKey = iconKey,
                    colorKey = colorKey,
                    size = 52.dp,
                )
                Text(
                    text = name.ifBlank { stringResource(R.string.book_new_title) },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) showNameError = false
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.common_name)) },
                isError = nameError,
                supportingText = { if (nameError) Text(stringResource(R.string.common_name_error)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.common_icon), style = MaterialTheme.typography.titleSmall)
                IconGrid(
                    iconKeys = IconCatalog.availableKeys,
                    selectedColor = CategoryPalette.color(colorKey),
                    selectedKey = iconKey,
                    onSelect = {
                        iconKey = it
                        clearErrors()
                    },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.common_color), style = MaterialTheme.typography.titleSmall)
                ColorGrid(
                    colorKeys = CategoryPalette.availableKeys,
                    selectedKey = colorKey,
                    onSelect = {
                        colorKey = it
                        clearErrors()
                    },
                )
            }
            if (!editing) {
                Text(
                    text = stringResource(R.string.book_categories_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.book_accounts_toggle),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.book_accounts_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = seedAccounts,
                        onCheckedChange = {
                            seedAccounts = it
                            clearErrors()
                        },
                    )
                }
                if (seedAccounts) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.book_currency_title), style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(
                            onClick = { showCurrency = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(CurrencyLabels.title(currency))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCurrencyDialog(
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val currencies = remember {
        CurrencySeed.all
            .filter { CurrencySeed.tierOf(it.code) != com.expeysi.app.data.seed.CurrencyTier.HIDDEN }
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
    val labels = remember(currencies) { currencies.associate { it.code to CurrencyLabels.title(it.code) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(R.string.book_currency_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.common_search)) },
                    singleLine = true,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp)
                        .padding(top = 8.dp),
                ) {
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
                                    Text(if (currency.symbol.equals(currency.code, ignoreCase = true)) currency.code else "${currency.code} · ${currency.symbol}")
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

private fun sectionTitle(kind: SectionKind): Int = when (kind) {
    SectionKind.CURRENT -> R.string.balance_currency_current
    SectionKind.RECENT -> R.string.balance_currency_recent
    SectionKind.USED -> R.string.balance_currency_used
    SectionKind.POPULAR -> R.string.balance_currency_popular
    SectionKind.REST -> R.string.balance_currency_rest
    SectionKind.SEARCH -> R.string.balance_currency_rest
}
