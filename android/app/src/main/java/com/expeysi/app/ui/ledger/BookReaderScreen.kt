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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.LoadIssue
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAB_ACCOUNTS = 1
private const val TAB_CATEGORIES = 2
private const val TAB_OPERATIONS = 3
private const val TAB_DEBTS = 4
private const val TAB_JOURNAL = 0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookReaderScreen(
    bookId: UUID,
    journal: JournalLoader,
    moreOperations: () -> Unit,
    family: SessionState.Family,
    busy: Boolean,
    error: UiText?,
    onClearError: () -> Unit,
    onShowBook: (UUID) -> Unit,
    onCloseBook: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRestoreBook: (UUID) -> Unit,
    onCreateAccount: () -> Unit,
    onEditAccount: (UUID) -> Unit,
    onArchiveAccount: (UUID) -> Unit,
    onRestoreArchivedAccount: (UUID) -> Unit,
    onDeleteAccount: (UUID) -> Unit,
    onCreateCategory: () -> Unit,
    onEditCategory: (UUID) -> Unit,
    onArchiveCategory: (UUID) -> Unit,
    onRestoreArchivedCategory: (UUID) -> Unit,
    onDeleteCategory: (UUID) -> Unit,
    onCreateIncome: () -> Unit,
    onCreateExpense: () -> Unit,
    onCreateTransfer: () -> Unit,
    onEditOperation: (UUID) -> Unit,
    onDeleteOperation: (UUID) -> Unit,
    onAddDebt: () -> Unit,
    onAddParty: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onEditParty: (UUID) -> Unit,
    onArchiveParty: (UUID) -> Unit,
    onRestoreParty: (UUID) -> Unit,
    onDeleteParty: (UUID) -> Unit,
    onOffset: () -> Unit,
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
    val readOnly = book?.archived == true
    var tab by rememberSaveable(bookId) { mutableIntStateOf(TAB_JOURNAL) }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val errorText = error?.asString()

    LaunchedEffect(errorText) {
        if (errorText != null) {
            onClearError()
            snackbarScope.launch { snackbarHostState.showSnackbar(errorText) }
        }
    }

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
        floatingActionButton = {
            if (book != null && !readOnly && !busy && (tab == TAB_ACCOUNTS || tab == TAB_CATEGORIES)) {
                ExtendedFloatingActionButton(
                    onClick = { if (tab == TAB_ACCOUNTS) onCreateAccount() else onCreateCategory() },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = {
                        Text(
                            stringResource(
                                if (tab == TAB_ACCOUNTS) R.string.accounts_add else R.string.categories_add,
                            ),
                        )
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            removed -> ReaderMessage(
                title = stringResource(R.string.book_removed_title),
                body = stringResource(R.string.book_removed_body),
                onBack = onBack,
                modifier = Modifier.padding(innerPadding),
            )
            missing || book == null -> ReaderMessage(
                title = stringResource(R.string.book_not_found_title),
                body = stringResource(R.string.book_not_found_body),
                onBack = onBack,
                modifier = Modifier.padding(innerPadding),
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (book.archived) {
                    ArchiveBanner(onRestore = { onRestoreBook(book.id) })
                }
                if (!catalog.bookLoaded || catalog.bookIssue != null) {
                    SyncStatus(
                        loaded = catalog.bookLoaded,
                        issue = catalog.bookIssue,
                        onRetry = onRetry,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 4.dp) {
                    Tab(selected = tab == TAB_JOURNAL, onClick = { tab = TAB_JOURNAL }, text = { Text(stringResource(R.string.drawer_home)) })
                    Tab(
                        selected = tab == TAB_ACCOUNTS,
                        onClick = { tab = TAB_ACCOUNTS },
                        text = { Text(stringResource(R.string.references_accounts_tab)) },
                    )
                    Tab(
                        selected = tab == TAB_CATEGORIES,
                        onClick = { tab = TAB_CATEGORIES },
                        text = { Text(stringResource(R.string.references_categories_tab)) },
                    )
                    Tab(
                        selected = tab == TAB_OPERATIONS,
                        onClick = { tab = TAB_OPERATIONS },
                        text = { Text(stringResource(R.string.references_operations_tab)) },
                    )
                    Tab(
                        selected = tab == TAB_DEBTS,
                        onClick = { tab = TAB_DEBTS },
                        text = { Text(stringResource(R.string.references_debts_tab)) },
                    )
                }
                when (tab) {
                    TAB_JOURNAL -> if (catalog.bookLoaded && catalog.readingBookId == bookId) {
                        JournalScreen(bookId, catalog, journal)
                    }
                    TAB_ACCOUNTS -> AccountsTab(
                        accounts = catalog.accounts,
                        readOnly = readOnly,
                        onEdit = onEditAccount,
                        onArchive = onArchiveAccount,
                        onRestore = onRestoreArchivedAccount,
                        onDelete = onDeleteAccount,
                    )
                    TAB_CATEGORIES -> CategoriesTab(
                        categories = catalog.categories,
                        readOnly = readOnly,
                        onEdit = onEditCategory,
                        onArchive = onArchiveCategory,
                        onRestore = onRestoreArchivedCategory,
                        onDelete = onDeleteCategory,
                    )
                    TAB_OPERATIONS -> OperationsTab(
                        operations = catalog.operations,
                        more = catalog.moreOperations,
                        loadMore = moreOperations,
                        accounts = catalog.accounts,
                        categories = catalog.categories,
                        readOnly = readOnly,
                        onAddIncome = onCreateIncome,
                        onAddExpense = onCreateExpense,
                        onAddTransfer = onCreateTransfer,
                        onEdit = onEditOperation,
                        onDelete = onDeleteOperation,
                    )
                    else -> DebtsTab(
                        parties = catalog.parties,
                        debts = catalog.debts,
                        readOnly = readOnly,
                        onAddDebt = onAddDebt,
                        onAddParty = onAddParty,
                        onOpenDebt = onOpenDebt,
                        onEditParty = onEditParty,
                        onArchiveParty = onArchiveParty,
                        onRestoreParty = onRestoreParty,
                        onDeleteParty = onDeleteParty,
                        onOffset = onOffset,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchiveBanner(onRestore: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = stringResource(R.string.book_archived_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.book_archived_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                textAlign = TextAlign.Center,
            )
            OutlinedButton(onClick = onRestore) {
                Text(stringResource(R.string.book_restore_action))
            }
        }
    }
}

@Composable
private fun SyncStatus(
    loaded: Boolean,
    issue: LoadIssue?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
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
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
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
private fun ReaderMessage(
    title: String,
    body: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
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
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.books_back_action))
        }
    }
}
