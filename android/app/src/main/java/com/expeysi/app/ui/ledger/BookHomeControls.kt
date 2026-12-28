package com.expeysi.app.ui.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.theme.ExpeysiMotion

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
    onCustomize: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    moreContent: (@Composable () -> Unit)? = null,
    searchActive: Boolean = false,
    searchCount: Int = 0,
    onTune: (() -> Unit)? = null,
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    onSearchOpen: (() -> Unit)? = null,
    onSearchClose: (() -> Unit)? = null,
    currencyCode: String? = null,
    currencies: List<String> = emptyList(),
    onCurrency: (String) -> Unit = {},
    onCounterparties: (() -> Unit)? = null,
    onSelectCategories: (() -> Unit)? = null,
) {
    var focusOnOpen by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            AnimatedContent(
                targetState = searchActive,
                transitionSpec = {
                    (
                        fadeIn(ExpeysiMotion.enter(if (targetState) 200 else 150)) togetherWith
                            fadeOut(ExpeysiMotion.exit(150))
                        ).using(null)
                },
                label = "HistorySearch",
            ) { searching ->
                if (searching && onSearchQueryChange != null) {
                    FinancialSearchField(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = stringResource(R.string.history_search_hint),
                        modifier = Modifier.padding(end = 8.dp),
                        requestFocus = searchActive && focusOnOpen,
                        onFocusRequested = { focusOnOpen = false },
                        onTune = onTune,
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
                            style = if (titleEmphasis) {
                                MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium)
                            } else if (home) {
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
                } else if (home) {
                    Icon(Icons.Filled.Menu, stringResource(R.string.home_open_menu))
                } else {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
                }
            }
        },
        actions = {
            if (searchActive && onSearchQueryChange == null && onTune != null) {
                IconButton(onClick = onTune) {
                    Icon(Icons.Filled.Tune, stringResource(R.string.analysis_filters))
                }
            }
            if (!searchActive) {
                if (home) {
                    IconButton(onClick = onHistory) {
                        Icon(Icons.Filled.History, stringResource(R.string.home_transaction_history))
                    }
                    if (onCustomize != null) {
                        IconButton(onClick = onCustomize) {
                            Icon(Icons.Filled.Tune, stringResource(R.string.home_cards_customize))
                        }
                    }
                }
                if (onCounterparties != null) {
                    IconButton(onClick = onCounterparties) {
                        Icon(
                            Icons.Outlined.People,
                            contentDescription = stringResource(R.string.debts_open_counterparties_cd),
                        )
                    }
                }
                if (onSelectCategories != null) {
                    IconButton(onClick = onSelectCategories) {
                        Icon(
                            Icons.Filled.Checklist,
                            contentDescription = stringResource(R.string.categoryreport_select_categories_cd),
                        )
                    }
                }
                if (currencyCode != null) {
                    ReportCurrencyChip(
                        currency = currencyCode,
                        currencies = currencies,
                        onCurrency = onCurrency,
                    )
                }
                if (onSearchOpen != null) {
                    IconButton(
                        onClick = {
                            focusOnOpen = onSearchQueryChange != null
                            onSearchOpen()
                        },
                    ) {
                        BadgedBox(
                            badge = {
                                if (searchCount > 0) Badge { Text(searchCount.toString()) }
                            },
                        ) {
                            Icon(Icons.Filled.Search, stringResource(R.string.common_search))
                        }
                    }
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
