package com.expeysi.app.ui.ledger

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.JournalCursor
import com.expeysi.app.data.ledger.JournalFilter
import com.expeysi.app.data.ledger.JournalPage
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.UUID

typealias JournalLoader = (JournalFilter, JournalCursor?) -> Flow<JournalPage?>

@Composable
internal fun JournalScreen(book: UUID, catalog: BookCatalog, load: JournalLoader) = key(book) {
    var account by rememberSaveable { mutableStateOf<UUID?>(null) }
    var category by rememberSaveable { mutableStateOf<UUID?>(null) }
    var first by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var last by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var transfers by rememberSaveable { mutableStateOf(false) }
    var comparison by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<LocalDate?>(null) }
    val selected = catalog.accounts.find { it.id == account }
    val detail = catalog.categories.find { it.id == category }
    val today = LocalDate.now()
    val filter = JournalFilter(book, first, last, selected?.id, detail?.id, transfers)
    fun range(days: Int) {
        first = if (days == 0) null else today.minusDays(days - 1L)
        last = if (days == 0) null else today
    }
    when (dialog) {
        "account", "category" -> {
            val accounts = dialog == "account"
            val all = stringResource(if (accounts) R.string.analysis_all_accounts else R.string.journal_all_categories)
            val options = if (accounts) catalog.accounts.map { LedgerChoice(it.id.toString(), it.name, it.currency) } else catalog.categories.map { LedgerChoice(it.id.toString(), it.name) }
            LedgerChoiceDialog(
                title = stringResource(if (accounts) R.string.home_accounts else R.string.history_mode_categories),
                choices = listOf(LedgerChoice("", all)) + options,
                selectedKey = (if (accounts) account else category)?.toString().orEmpty(),
                onSelect = { value ->
                    val id = value.takeIf { it.isNotEmpty() }?.let(UUID::fromString)
                    if (accounts) account = id else category = id
                    dialog = ""
                },
                onDismiss = { dialog = "" },
            )
        }
        "first" -> LedgerDatePickerDialog(first ?: today, {
            pending = it
            dialog = "last"
        }, { dialog = "" })
        "last" -> LedgerDatePickerDialog(last ?: requireNotNull(pending), {
            first = minOf(it, requireNotNull(pending))
            last = maxOf(it, requireNotNull(pending))
            dialog = ""
        }, { dialog = "" })
    }
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((days, label) in listOf(0 to R.string.period_all, 1 to R.string.home_today, 7 to R.string.home_seven_days, 30 to R.string.home_thirty_days)) {
                FilterChip(selected = if (days == 0) first == null else first == today.minusDays(days - 1L) && last == today, onClick = { range(days) }, label = { Text(stringResource(label)) })
            }
            AssistChip(onClick = { dialog = "first" }, label = { Text(stringResource(R.string.period_custom_range)) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = { dialog = "account" }, label = { Text(selected?.name ?: stringResource(R.string.analysis_all_accounts)) })
            if (!transfers) AssistChip(onClick = { dialog = "category" }, label = { Text(detail?.name ?: stringResource(R.string.journal_all_categories)) })
            FilterChip(selected = transfers, onClick = {
                transfers = !transfers
                category = null
                comparison = false
            }, label = { Text(stringResource(R.string.drawer_transfers_report)) })
            FilterChip(selected = comparison, onClick = {
                comparison = !comparison
                transfers = false
                if (comparison && first == null) range(30)
            }, label = { Text(stringResource(R.string.drawer_category_comparison)) })
        }
        key(filter, comparison) {
            val stack = remember { mutableStateListOf<JournalCursor>() }
            val cursor = stack.lastOrNull()
            key(cursor) {
                val source = remember { load(filter, cursor) }
                val result by source.collectAsStateWithLifecycle(initialValue = null)
                val page = result
                if (page == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (cursor == null) {
                            item { JournalOverview(page, catalog, comparison) { category = it } }
                        } else {
                            item { TextButton(onClick = { stack.removeAt(stack.lastIndex) }) { Text(stringResource(R.string.journal_prev)) } }
                        }
                        if (page.entries.isEmpty()) item { Text(stringResource(R.string.report_empty)) }
                        page.entries.groupBy { millisToLocalDate(it.date) }.forEach { (date, rows) ->
                            item {
                                Text(formatOperationDate(date), style = MaterialTheme.typography.titleMedium)
                                JournalTotals(page.daily[date].orEmpty())
                            }
                            items(rows, key = { it.id }) { entry -> JournalEntry(entry, catalog, filter.category != null) }
                        }
                        page.next?.let { next -> item { TextButton(onClick = { stack.add(next) }) { Text(stringResource(R.string.journal_next)) } } }
                    }
                }
            }
        }
    }
}
