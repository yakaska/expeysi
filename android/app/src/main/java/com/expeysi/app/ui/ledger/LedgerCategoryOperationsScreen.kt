package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.core.ledger.Direction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

private val shortDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy")

/** Параметры перехода от анализа/сравнения категорий к списку операций категории. */
internal data class CategoryOperationsRequest(
    val categoryId: UUID,
    val direction: Direction,
    val first: LocalDate?,
    val last: LocalDate?,
    val currency: String,
    val account: UUID?,
)

internal fun categoryOperationsRoute(bookId: UUID, request: CategoryOperationsRequest): String =
    "book/$bookId/category-operations/${request.categoryId}" +
        "?type=${request.direction.name}" +
        "&first=${request.first?.toString().orEmpty()}" +
        "&last=${request.last?.toString().orEmpty()}" +
        "&currency=${request.currency}" +
        "&account=${request.account?.toString().orEmpty()}"

/**
 * Операции одной категории за переданный период и валюту. Повторяет экран
 * CategoryOperationsScreen v0.2.0: имя категории и итог в шапке, дни, строки
 * операций и переход к правке записи.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LedgerCategoryOperationsScreen(
    bookId: UUID,
    categoryId: UUID,
    category: CategorySummary?,
    direction: Direction,
    first: LocalDate?,
    last: LocalDate?,
    currency: String,
    account: UUID?,
    catalog: BookCatalog,
    load: JournalLoader,
    onCurrency: (String) -> Unit,
    onBack: () -> Unit,
    onEdit: ((UUID) -> Unit)?,
) {
    var selectedCurrency by rememberSaveable(bookId, categoryId) { mutableStateOf(currency) }
    val filter = remember(bookId, categoryId, direction, first, last, selectedCurrency, account) {
        JournalFilter(
            book = bookId,
            first = first,
            last = last,
            account = account,
            category = categoryId,
            direction = direction,
            currency = selectedCurrency,
        )
    }
    val list = androidx.compose.runtime.key(selectedCurrency) { rememberLazyListState() }
    val pages = rememberJournalPages(filter, list, load)
    val firstPage = pages.firstOrNull()
    val entries = pages.flatMap { it.entries }.distinctBy { it.id }
    val total = firstPage?.totals?.firstOrNull { it.categoryId == categoryId }?.total
    val periodText = if (first == null || last == null) {
        stringResource(R.string.period_all)
    } else {
        "${first.format(shortDateFormatter)}–${last.format(shortDateFormatter)}"
    }
    val title = category?.name?.ifBlank { null } ?: stringResource(R.string.category_unavailable_title)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = periodText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (total != null) {
                    ReportCurrencyAmount(
                        amount = total,
                        currency = selectedCurrency,
                        currencies = catalog.currencies,
                        onCurrency = { code ->
                            selectedCurrency = code
                            onCurrency(code)
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    firstPage == null -> LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                    entries.isEmpty() -> Text(
                        text = stringResource(R.string.categoryops_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 48.dp),
                    )
                    else -> {
                        val days = entries.groupBy { millisToLocalDate(it.date) }
                        LazyColumn(
                            state = list,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            days.forEach { (date, rows) ->
                                stickyHeader(key = date.toEpochDay()) {
                                    LedgerDayHeader(date, pages.firstNotNullOfOrNull { it.daily[date] }.orEmpty())
                                }
                                rows.forEach { entry ->
                                    item(key = entry.id) {
                                        HomeEntryRow(
                                            entry = entry,
                                            catalog = catalog,
                                            onClick = onEdit?.let { edit -> { edit(entry.id) } },
                                            categoryOnly = true,
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                            if (pages.lastOrNull()?.next != null) {
                                item(key = "more") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                            }
                        }
                    }
                }
            }
        }
    }
}
