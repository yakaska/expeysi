package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.core.ledger.Direction
import java.util.Locale
import java.util.UUID

private data class HistoryFilterOption(
    val id: UUID,
    val title: String,
    val iconKey: String,
    val colorKey: String,
    val supporting: String? = null,
    val badge: String? = null,
)

private data class HistoryFilterSection(
    val title: String?,
    val options: List<HistoryFilterOption>,
)

/** Выбор нескольких счетов History; пустой набор означает «все счета». */
@Composable
internal fun HistoryAccountFilterSheet(
    accounts: List<AccountSummary>,
    currency: String,
    initialSelection: Set<UUID>,
    onApply: (Set<UUID>) -> Unit,
    onDismiss: () -> Unit,
) {
    val badge = stringResource(R.string.account_archived_badge)
    val options = accounts
        .filter { it.currency == currency }
        .map {
            HistoryFilterOption(
                id = it.id,
                title = it.name,
                iconKey = it.iconKey,
                colorKey = it.colorKey,
                supporting = homeMoney(it.balanceMinor, it.currency),
                badge = if (it.archived) badge else null,
            )
        }
    HistoryMultiSelectSheet(
        title = stringResource(R.string.home_accounts),
        sections = listOf(HistoryFilterSection(null, options)),
        initialSelection = initialSelection,
        onApply = onApply,
        onDismiss = onDismiss,
        fillHeight = false,
    )
}

/** Выбор нескольких категорий History с группами по направлению. */
@Composable
internal fun HistoryCategoryFilterSheet(
    categories: List<CategorySummary>,
    initialSelection: Set<UUID>,
    onApply: (Set<UUID>) -> Unit,
    onDismiss: () -> Unit,
    popularity: Map<UUID, Int> = emptyMap(),
) {
    val locale = Locale.getDefault()
    fun options(direction: Direction) = categories
        .filter { it.direction == direction }
        .sortedWith(
            compareByDescending<CategorySummary> { popularity[it.id] ?: 0 }
                .thenBy { it.name.lowercase(locale) },
        )
        .map {
            HistoryFilterOption(
                id = it.id,
                title = it.name,
                iconKey = it.iconKey,
                colorKey = it.colorKey,
            )
        }

    HistoryMultiSelectSheet(
        title = stringResource(R.string.history_mode_categories),
        sections = listOf(
            HistoryFilterSection(stringResource(R.string.home_expenses), options(Direction.EXPENSE)),
            HistoryFilterSection(stringResource(R.string.home_income), options(Direction.INCOME)),
        ),
        initialSelection = initialSelection,
        onApply = onApply,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryMultiSelectSheet(
    title: String,
    sections: List<HistoryFilterSection>,
    initialSelection: Set<UUID>,
    onApply: (Set<UUID>) -> Unit,
    onDismiss: () -> Unit,
    fillHeight: Boolean = true,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember { mutableStateOf(initialSelection) }
    var query by remember { mutableStateOf("") }
    val total = sections.sumOf { it.options.size }
    val filtered = sections.map { section ->
        section to section.options.filter { it.title.contains(query.trim(), ignoreCase = true) }
    }
    val hasResults = filtered.any { it.second.isNotEmpty() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = if (fillHeight) {
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.9f)
            } else {
                Modifier.fillMaxWidth()
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { draft = emptySet() }) {
                    Text(stringResource(R.string.history_filter_reset))
                }
            }
            if (total > 7) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.common_search)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f, fill = fillHeight)
                    .fillMaxWidth(),
            ) {
                filtered.forEach { (section, options) ->
                    if (options.isNotEmpty()) {
                        section.title?.let { heading ->
                            item(key = "heading-$heading") {
                                Text(
                                    text = heading,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                                )
                            }
                        }
                        items(options, key = { it.id }) { option ->
                            HistoryFilterOptionRow(
                                option = option,
                                checked = option.id in draft,
                                onToggle = {
                                    draft = if (option.id in draft) draft - option.id else draft + option.id
                                },
                            )
                        }
                    }
                }
                if (!hasResults) {
                    item {
                        Text(
                            stringResource(R.string.history_search_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            HorizontalDivider()
            Button(
                onClick = { onApply(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(stringResource(R.string.history_filter_show))
            }
        }
    }
}

@Composable
private fun HistoryFilterOptionRow(
    option: HistoryFilterOption,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .height(56.dp)
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(option.iconKey, option.colorKey, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = option.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (option.supporting != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    option.badge?.let { badge ->
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = option.supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Checkbox(checked = checked, onCheckedChange = null)
    }
}
