package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookSummary
import com.expeysi.app.ui.icons.BalanceIcon
import java.util.UUID

@Composable
internal fun BookListItem(
    book: BookSummary,
    current: Boolean,
    onClick: (() -> Unit)?,
    menu: @Composable () -> Unit = {},
) {
    val status = when {
        current -> R.string.books_current_badge
        book.deleted -> R.string.books_tab_trash
        book.archived -> R.string.book_archived_title
        else -> null
    }
    ListItem(
        modifier = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick),
        headlineContent = { Text(book.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = if (status == null) null else ({ Text(stringResource(status)) }),
        leadingContent = {
            BalanceIcon(name = book.name, iconKey = book.iconKey, colorKey = book.colorKey, size = 44.dp)
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (current) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                menu()
            }
        },
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookPicker(
    books: List<BookSummary>,
    selected: UUID,
    dismiss: () -> Unit,
    open: (UUID) -> Unit,
    create: () -> Unit,
    manage: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = dismiss) {
        Text(stringResource(R.string.books_title), Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(books, key = { it.id }) { book ->
                BookListItem(book, book.id == selected, {
                    dismiss()
                    if (book.id != selected) open(book.id)
                })
            }
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.books_add)) },
            leadingContent = { Icon(Icons.Filled.Add, null) },
            modifier = Modifier.clickable {
                dismiss()
                create()
            },
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.books_manage)) },
            leadingContent = { Icon(Icons.Filled.Settings, null) },
            modifier = Modifier.clickable {
                dismiss()
                manage()
            },
        )
    }
}
