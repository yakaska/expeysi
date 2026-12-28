package com.expeysi.app.ui.ledger

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.JournalPage
import com.expeysi.app.ui.common.ContentLoadingIndicator
import java.util.UUID

/**
 * Существующая лента операций по дням: заголовок дня считается по тем же
 * страницам выборки, строка — общий [HomeEntryRow], поэтому карточки,
 * иконки, счета, комментарии и переход к правке не дублируются.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.ledgerOperationsFeed(
    pages: List<JournalPage>,
    entries: List<DebtEventSummary>,
    catalog: BookCatalog,
    onEntryClick: ((UUID) -> Unit)?,
) {
    val days = entries.groupBy { millisToLocalDate(it.date) }
    days.forEach { (date, rows) ->
        stickyHeader(key = "operations-day-${date.toEpochDay()}") {
            LedgerDayHeader(date, pages.firstNotNullOfOrNull { it.daily[date] }.orEmpty())
        }
        items(rows, key = { it.id }) { entry ->
            Column {
                HomeEntryRow(
                    entry = entry,
                    catalog = catalog,
                    onClick = onEntryClick?.let { edit -> { edit(entry.id) } },
                    categoryOnly = true,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    if (pages.lastOrNull()?.next != null) {
        item(key = "operations-more") {
            ContentLoadingIndicator(Modifier.fillMaxWidth())
        }
    }
}
