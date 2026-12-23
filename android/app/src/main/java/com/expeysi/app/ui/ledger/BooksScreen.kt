package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.expeysi.app.data.ledger.BookSummary
import com.expeysi.app.data.ledger.LoadIssue
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.icons.BalanceIcon
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAB_ACTIVE = 0
private const val TAB_ARCHIVE = 1
private const val TAB_TRASH = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BooksScreen(
    family: SessionState.Family,
    busy: Boolean,
    error: UiText?,
    onClearError: () -> Unit,
    onRetry: () -> Unit,
    onInvite: () -> Unit,
    onCreateBook: () -> Unit,
    onEditBook: (UUID) -> Unit,
    onOpenBook: (UUID) -> Unit,
    onArchiveBook: (UUID) -> Unit,
    onRestoreArchivedBook: (UUID) -> Unit,
    onTrashBook: (UUID) -> Unit,
    onRestoreTrashedBook: (UUID) -> Unit,
    onLeaveFamily: () -> Unit,
    onSignOut: () -> Unit,
    onNavigateMigration: () -> Unit,
) {
    val catalog = family.catalog
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val errorText = error?.asString()
    var tab by rememberSaveable { mutableIntStateOf(TAB_ACTIVE) }
    var menuOpen by remember { mutableStateOf(false) }
    var archiveTarget by remember { mutableStateOf<UUID?>(null) }
    var trashTarget by remember { mutableStateOf<UUID?>(null) }
    var showLeave by remember { mutableStateOf(false) }
    var showSignOut by remember { mutableStateOf(false) }

    LaunchedEffect(errorText) {
        if (errorText != null) {
            onClearError()
            snackbarScope.launch { snackbarHostState.showSnackbar(errorText) }
        }
    }

    archiveTarget?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.books_archive_dialog_title),
            text = stringResource(R.string.books_archive_dialog_text),
            confirm = stringResource(R.string.books_action_archive),
            onConfirm = {
                archiveTarget = null
                onArchiveBook(id)
            },
            onDismiss = { archiveTarget = null },
        )
    }
    trashTarget?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.books_trash_dialog_title),
            text = stringResource(R.string.books_trash_dialog_text),
            confirm = stringResource(R.string.books_action_trash),
            onConfirm = {
                trashTarget = null
                onTrashBook(id)
            },
            onDismiss = { trashTarget = null },
        )
    }
    if (showLeave) {
        ConfirmDialog(
            title = stringResource(R.string.ledger_family_leave_title),
            text = stringResource(R.string.ledger_family_leave_confirmation),
            confirm = stringResource(R.string.family_leave_action),
            onConfirm = {
                showLeave = false
                onLeaveFamily()
            },
            onDismiss = { showLeave = false },
        )
    }
    if (showSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.auth_sign_out_title),
            text = stringResource(R.string.auth_sign_out_confirmation),
            confirm = stringResource(R.string.auth_sign_out_action),
            onConfirm = {
                showSignOut = false
                onSignOut()
            },
            onDismiss = { showSignOut = false },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.books_title), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = onInvite) {
                        Icon(
                            Icons.Outlined.PersonAdd,
                            contentDescription = stringResource(R.string.books_invite_cd),
                        )
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.books_more_cd),
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.family_leave_action)) },
                                onClick = {
                                    menuOpen = false
                                    showLeave = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.auth_sign_out_action)) },
                                onClick = {
                                    menuOpen = false
                                    showSignOut = true
                                },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (tab == TAB_ACTIVE && catalog.catalogLoaded) {
                ExtendedFloatingActionButton(
                    onClick = { if (!busy) onCreateBook() },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.books_add)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == TAB_ACTIVE,
                    onClick = { tab = TAB_ACTIVE },
                    text = { Text(stringResource(R.string.books_tab_active)) },
                )
                Tab(
                    selected = tab == TAB_ARCHIVE,
                    onClick = { tab = TAB_ARCHIVE },
                    text = { Text(stringResource(R.string.books_tab_archive)) },
                )
                Tab(
                    selected = tab == TAB_TRASH,
                    onClick = { tab = TAB_TRASH },
                    text = { Text(stringResource(R.string.books_tab_trash)) },
                )
            }

            when {
                !catalog.catalogLoaded -> CatalogUnavailable(
                    issue = catalog.catalogIssue,
                    onRetry = onRetry,
                )
                else -> {
                    val issue = catalog.catalogIssue
                    if (issue != null) {
                        CatalogIssueBanner(issue, onRetry)
                    }
                    when (tab) {
                        TAB_ACTIVE -> ActiveBooks(
                            family = family,
                            onOpenBook = onOpenBook,
                            onEditBook = onEditBook,
                            onArchive = { archiveTarget = it },
                            onTrash = { trashTarget = it },
                            onCreateBook = onCreateBook,
                            onNavigateMigration = onNavigateMigration,
                            onOpenArchive = { tab = TAB_ARCHIVE },
                            onOpenTrash = { tab = TAB_TRASH },
                        )
                        TAB_ARCHIVE -> ArchivedBooks(
                            books = catalog.archived,
                            onOpenBook = onOpenBook,
                            onRestore = onRestoreArchivedBook,
                            onTrash = { trashTarget = it },
                        )
                        else -> TrashBooks(
                            books = catalog.trash,
                            onRestore = onRestoreTrashedBook,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogUnavailable(issue: LoadIssue?, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (issue == null) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.books_loading),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp),
            )
            val firstConnection = issue == LoadIssue.NO_CONNECTION
            Text(
                text = stringResource(if (firstConnection) R.string.books_load_first_title else R.string.books_load_error_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                text = stringResource(
                    when (issue) {
                        LoadIssue.NO_CONNECTION -> R.string.books_load_first_body
                        LoadIssue.ACCESS_DENIED -> R.string.ledger_error_access_denied
                        LoadIssue.ERROR -> R.string.books_load_error_body
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            Button(onClick = onRetry, modifier = Modifier.padding(top = 20.dp)) {
                Text(stringResource(R.string.common_retry))
            }
        }
    }
}

@Composable
private fun CatalogIssueBanner(issue: LoadIssue, onRetry: () -> Unit) {
    val text = when (issue) {
        LoadIssue.NO_CONNECTION -> stringResource(R.string.books_offline)
        LoadIssue.ACCESS_DENIED -> stringResource(R.string.ledger_error_access_denied)
        LoadIssue.ERROR -> stringResource(R.string.books_load_error_body)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) {
            Text(stringResource(R.string.common_retry))
        }
    }
}

@Composable
private fun ActiveBooks(
    family: SessionState.Family,
    onOpenBook: (UUID) -> Unit,
    onEditBook: (UUID) -> Unit,
    onArchive: (UUID) -> Unit,
    onTrash: (UUID) -> Unit,
    onCreateBook: () -> Unit,
    onNavigateMigration: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    val catalog = family.catalog
    when {
        catalog.active.isNotEmpty() -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(catalog.active, key = { it.id }) { book ->
                BookCard(
                    book = book,
                    current = catalog.activeBookId == book.id,
                    onOpen = { onOpenBook(book.id) },
                    onEdit = { onEditBook(book.id) },
                    onArchive = { onArchive(book.id) },
                    onRestoreArchive = null,
                    onTrash = { onTrash(book.id) },
                    onRestoreTrash = null,
                )
            }
        }
        catalog.archived.isEmpty() && catalog.trash.isEmpty() -> FirstLaunchContent(
            onCreateBook = onCreateBook,
            onNavigateMigration = onNavigateMigration,
        )
        else -> EmptyActiveBooks(onCreateBook, onOpenArchive, onOpenTrash)
    }
}

@Composable
private fun FirstLaunchContent(
    onCreateBook: () -> Unit,
    onNavigateMigration: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoStories,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = stringResource(R.string.books_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.books_first_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        ChoiceCard(
            icon = Icons.Filled.Add,
            title = stringResource(R.string.books_first_start_title),
            body = stringResource(R.string.books_first_start_body),
            onClick = onCreateBook,
            primary = true,
        )
        ChoiceCard(
            icon = Icons.Outlined.ImportExport,
            title = stringResource(R.string.books_first_migrate_title),
            body = stringResource(R.string.books_first_migrate_body),
            onClick = onNavigateMigration,
            primary = false,
        )
    }
}

@Composable
private fun ChoiceCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    onClick: () -> Unit,
    primary: Boolean,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (primary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyActiveBooks(
    onCreateBook: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoStories,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = stringResource(R.string.books_empty_active_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = stringResource(R.string.books_empty_active_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        Button(onClick = onCreateBook) {
            Text(stringResource(R.string.books_add))
        }
        OutlinedButton(onClick = onOpenArchive, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.books_tab_archive))
        }
        TextButton(onClick = onOpenTrash) {
            Text(stringResource(R.string.books_tab_trash))
        }
    }
}

@Composable
private fun ArchivedBooks(
    books: List<BookSummary>,
    onOpenBook: (UUID) -> Unit,
    onRestore: (UUID) -> Unit,
    onTrash: (UUID) -> Unit,
) {
    if (books.isEmpty()) {
        BooksEmpty(stringResource(R.string.books_empty_archive))
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(books, key = { it.id }) { book ->
            BookCard(
                book = book,
                current = false,
                onOpen = { onOpenBook(book.id) },
                onEdit = null,
                onArchive = null,
                onRestoreArchive = { onRestore(book.id) },
                onTrash = { onTrash(book.id) },
                onRestoreTrash = null,
            )
        }
    }
}

@Composable
private fun TrashBooks(
    books: List<BookSummary>,
    onRestore: (UUID) -> Unit,
) {
    if (books.isEmpty()) {
        BooksEmpty(stringResource(R.string.books_empty_trash))
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(books, key = { it.id }) { book ->
            BookCard(
                book = book,
                current = false,
                onOpen = null,
                onEdit = null,
                onArchive = null,
                onRestoreArchive = null,
                onTrash = null,
                onRestoreTrash = { onRestore(book.id) },
            )
        }
    }
}

@Composable
private fun BooksEmpty(text: String) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BookCard(
    book: BookSummary,
    current: Boolean,
    onOpen: (() -> Unit)?,
    onEdit: (() -> Unit)?,
    onArchive: (() -> Unit)?,
    onRestoreArchive: (() -> Unit)?,
    onTrash: (() -> Unit)?,
    onRestoreTrash: (() -> Unit)?,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BalanceIcon(
                name = book.name,
                iconKey = book.iconKey,
                colorKey = book.colorKey,
                size = 44.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (current && !book.archived && !book.deleted) {
                    Text(
                        text = stringResource(R.string.books_current_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (book.archived && !book.deleted) {
                    Text(
                        text = stringResource(R.string.book_archived_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.books_menu_cd),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onEdit != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.books_action_edit)) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            },
                        )
                    }
                    if (onArchive != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.books_action_archive)) },
                            onClick = {
                                menuOpen = false
                                onArchive()
                            },
                        )
                    }
                    if (onRestoreArchive != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.books_action_restore_archive)) },
                            onClick = {
                                menuOpen = false
                                onRestoreArchive()
                            },
                        )
                    }
                    if (onTrash != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.books_action_trash)) },
                            onClick = {
                                menuOpen = false
                                onTrash()
                            },
                        )
                    }
                    if (onRestoreTrash != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.books_action_restore_trash)) },
                            onClick = {
                                menuOpen = false
                                onRestoreTrash()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
