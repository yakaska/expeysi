package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookTopBar(
    title: String,
    home: Boolean,
    titleEmphasis: Boolean = false,
    onMenu: () -> Unit,
    onBack: () -> Unit,
    onBooks: () -> Unit,
    onHistory: () -> Unit,
    onMore: (() -> Unit)? = null,
    moreContent: (@Composable () -> Unit)? = null,
    searchActive: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    onSearchOpen: (() -> Unit)? = null,
    onSearchClose: (() -> Unit)? = null,
    currencyCode: String? = null,
    currencies: List<String> = emptyList(),
    onCurrency: (String) -> Unit = {},
    onCounterparties: (() -> Unit)? = null,
) {
    TopAppBar(
        title = {
            if (searchActive && onSearchQueryChange != null) {
                val focusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                        .focusRequester(focusRequester),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(end = if (searchQuery.isNotEmpty()) 40.dp else 0.dp),
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        stringResource(R.string.common_search),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                inner()
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.common_search_clear),
                                    )
                                }
                            }
                        }
                    },
                )
            } else {
                Row(
                    modifier = if (home) {
                        Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onBooks)
                    } else {
                        Modifier
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = if (home || titleEmphasis) {
                            MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.sp,
                            )
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                    )
                    if (home) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.ArrowDropDown, stringResource(R.string.books_title))
                    }
                }
            }
        },
        navigationIcon = {
            val closingSearch = searchActive && onSearchClose != null
            IconButton(
                onClick = when {
                    closingSearch -> requireNotNull(onSearchClose)
                    home -> onMenu
                    else -> onBack
                },
            ) {
                if (closingSearch) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
                } else if (home) Icon(Icons.Filled.Menu, stringResource(R.string.home_open_menu))
                else Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
            }
        },
        actions = {
            if (!searchActive) {
                if (home) IconButton(onClick = onHistory) {
                    Icon(Icons.Filled.History, stringResource(R.string.home_transaction_history))
                }
                if (onCounterparties != null) IconButton(onClick = onCounterparties) {
                    Icon(
                        Icons.Outlined.People,
                        contentDescription = stringResource(R.string.debts_open_counterparties_cd),
                    )
                }
                if (currencyCode != null) {
                    ReportCurrencyChip(
                        currency = currencyCode,
                        currencies = currencies,
                        onCurrency = onCurrency,
                    )
                }
                if (onSearchOpen != null) IconButton(onClick = onSearchOpen) {
                    Icon(Icons.Filled.Search, stringResource(R.string.common_search))
                }
                // Контекстные действия текущего экрана (например, смещение долгов).
                if (onMore != null) {
                    Box {
                        IconButton(onClick = onMore) {
                            Icon(Icons.Filled.MoreVert, stringResource(R.string.references_more_cd))
                        }
                        moreContent?.invoke()
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddEntrySheet(
    onDismiss: () -> Unit,
    expense: () -> Unit,
    income: () -> Unit,
    transfer: () -> Unit,
    debt: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.home_add_transaction), Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        listOf(
            Triple(R.string.operation_type_expense, Icons.Filled.ReceiptLong, expense),
            Triple(R.string.operation_type_income, Icons.Filled.Payments, income),
            Triple(R.string.add_mode_transfer, Icons.Filled.SwapHoriz, transfer),
            Triple(R.string.debt_new_title, Icons.Filled.Handshake, debt),
        ).forEach { (label, icon, action) ->
            ListItem(
                headlineContent = { Text(stringResource(label)) },
                leadingContent = { Icon(icon, null) },
                modifier = Modifier.clickable {
                    onDismiss()
                    action()
                },
            )
        }
    }
}
