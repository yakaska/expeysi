package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.LoadIssue
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.ui.icons.BalanceIcon
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookReaderScreen(
    bookId: UUID,
    family: SessionState.Family,
    onShowBook: (UUID) -> Unit,
    onCloseBook: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRestore: (UUID) -> Unit,
) {
    DisposableEffect(bookId) {
        onShowBook(bookId)
        onDispose { onCloseBook() }
    }

    val catalog = family.catalog
    val activeBook = catalog.active.firstOrNull { it.id == bookId }
    val archivedBook = catalog.archived.firstOrNull { it.id == bookId }
    val book = activeBook ?: archivedBook
    val inTrash = catalog.trash.any { it.id == bookId }
    val removed = book == null && inTrash
    val missing = book == null && !inTrash

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = book?.name ?: stringResource(R.string.books_title),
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                removed -> ReaderMessage(
                    title = stringResource(R.string.book_removed_title),
                    body = stringResource(R.string.book_removed_body),
                    onBack = onBack,
                )
                missing || book == null -> ReaderMessage(
                    title = stringResource(R.string.book_not_found_title),
                    body = stringResource(R.string.book_not_found_body),
                    onBack = onBack,
                )
                else -> {
                    BalanceIcon(
                        name = book.name,
                        iconKey = book.iconKey,
                        colorKey = book.colorKey,
                        size = 72.dp,
                    )
                    Text(
                        text = book.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    if (book.archived) {
                        ReaderNotice(
                            icon = Icons.Outlined.Lock,
                            title = stringResource(R.string.book_archived_title),
                            body = stringResource(R.string.book_archived_body),
                        )
                        OutlinedButton(onClick = { onRestore(book.id) }) {
                            Text(stringResource(R.string.book_restore_action))
                        }
                        Text(
                            text = stringResource(R.string.book_reader_placeholder_archived),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.book_reader_placeholder_active),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    SyncStatus(
                        loaded = catalog.bookLoaded,
                        issue = catalog.bookIssue,
                        onRetry = onRetry,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncStatus(
    loaded: Boolean,
    issue: LoadIssue?,
    onRetry: () -> Unit,
) {
    val textRes = when {
        issue == LoadIssue.NO_CONNECTION && loaded -> R.string.book_sync_offline
        issue == LoadIssue.NO_CONNECTION -> R.string.book_sync_first_connection
        issue == LoadIssue.ACCESS_DENIED -> R.string.book_sync_access_denied
        issue == LoadIssue.ERROR -> R.string.book_sync_error
        loaded -> R.string.book_sync_synced
        else -> R.string.book_sync_loading
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    issue != null -> Icon(
                        Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = if (issue == LoadIssue.NO_CONNECTION) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    loaded -> Icon(
                        Icons.Outlined.Sync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    else -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                Text(
                    text = stringResource(textRes),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
            if (issue != null) {
                Button(onClick = onRetry) {
                    Text(stringResource(R.string.common_retry))
                }
            }
        }
    }
}

@Composable
private fun ReaderNotice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ReaderMessage(
    title: String,
    body: String,
    onBack: () -> Unit,
) {
    Spacer(modifier = Modifier.height(24.dp))
    Icon(
        imageVector = Icons.Outlined.CloudOff,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(56.dp),
    )
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )
    Text(
        text = body,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Button(onClick = onBack) {
        Text(stringResource(R.string.books_back_action))
    }
}
