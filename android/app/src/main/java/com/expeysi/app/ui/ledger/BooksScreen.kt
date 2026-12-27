package com.expeysi.app.ui.ledger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.BookSummary
import com.expeysi.app.data.ledger.LoadIssue
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.fab.ExpeysiFabAction
import com.expeysi.app.ui.fab.ExpeysiFabHost
import com.expeysi.app.ui.fab.rememberExpeysiFabScrollState
import com.expeysi.app.ui.fab.rememberExpeysiFabState
import com.expeysi.app.ui.home.HomeDestination
import com.expeysi.app.ui.home.HomeNavigationDrawer
import com.expeysi.app.ui.icons.BalanceIcon
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BooksScreen(
    onBack: (() -> Unit)? = null,
    family: SessionState.Family,
    busy: Boolean,
    error: UiText?,
    onClearError: () -> Unit,
    onRetry: () -> Unit,
    onCreateBook: () -> Unit,
    onEditBook: (UUID) -> Unit,
    onOpenBook: (UUID) -> Unit,
    onArchiveBook: (UUID) -> Unit,
    onRestoreArchivedBook: (UUID) -> Unit,
    onTrashBook: (UUID) -> Unit,
    onRestoreTrashedBook: (UUID) -> Unit,
    onInvite: () -> Unit,
    onLeaveFamily: () -> Unit,
    onSignOut: () -> Unit,
    onNavigateBackup: () -> Unit,
) {
    val catalog = family.catalog
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val errorText = error?.asString()
    // Книга, для которой открыта шторка действий.
    var actionsTarget by remember { mutableStateOf<BookSummary?>(null) }
    // Цели подтверждений: архивирование, перемещение в корзину, восстановление из корзины.
    var archiveTarget by remember { mutableStateOf<UUID?>(null) }
    var trashTarget by remember { mutableStateOf<UUID?>(null) }
    var restoreTarget by remember { mutableStateOf<UUID?>(null) }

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
            text = stringResource(R.string.books_trash_family, (catalog.active + catalog.archived).firstOrNull { it.id == id }?.name.orEmpty()),
            confirm = stringResource(R.string.books_action_trash),
            onConfirm = {
                trashTarget = null
                onTrashBook(id)
            },
            onDismiss = { trashTarget = null },
        )
    }
    restoreTarget?.let { id ->
        // Восстановление из корзины возвращает книгу семье; подтверждение с названием книги.
        ConfirmDialog(
            title = catalog.trash.firstOrNull { it.id == id }?.name.orEmpty(),
            text = stringResource(R.string.books_restore_info),
            confirm = stringResource(R.string.books_action_restore_trash),
            onConfirm = {
                restoreTarget = null
                onRestoreTrashedBook(id)
            },
            onDismiss = { restoreTarget = null },
        )
    }
    actionsTarget?.let { book ->
        // Состав действий зависит от состояния книги: из корзины только восстановление,
        // архивная восстанавливается сразу, активная — полное меню. Порядок прежний:
        // шторка закрывается, затем при необходимости показывается диалог подтверждения.
        val actions = buildList {
            when {
                // Книга в корзине.
                book.deleted -> {
                    add(
                        GroupSheetAction(stringResource(R.string.books_action_restore_trash)) {
                            actionsTarget = null
                            restoreTarget = book.id
                        },
                    )
                }
                // Книга в архиве.
                book.archived -> {
                    add(
                        GroupSheetAction(stringResource(R.string.books_action_restore_archive)) {
                            actionsTarget = null
                            onRestoreArchivedBook(book.id)
                        },
                    )
                    add(
                        GroupSheetAction(stringResource(R.string.books_action_trash)) {
                            actionsTarget = null
                            trashTarget = book.id
                        },
                    )
                }
                // Активная книга.
                else -> {
                    add(
                        GroupSheetAction(stringResource(R.string.books_action_edit)) {
                            actionsTarget = null
                            onEditBook(book.id)
                        },
                    )
                    add(
                        GroupSheetAction(stringResource(R.string.books_action_archive)) {
                            actionsTarget = null
                            archiveTarget = book.id
                        },
                    )
                    add(
                        GroupSheetAction(stringResource(R.string.books_action_trash)) {
                            actionsTarget = null
                            trashTarget = book.id
                        },
                    )
                }
            }
        }
        if (actions.isNotEmpty()) {
            GroupActionsSheet(
                name = book.name,
                actions = actions,
                onDismiss = { actionsTarget = null },
            )
        }
    }

    val drawer = rememberDrawerState(DrawerValue.Closed)
    androidx.activity.compose.BackHandler(enabled = drawer.isOpen) {
        snackbarScope.launch { drawer.close() }
    }
    val booksListState = rememberLazyListState()
    val fabScrollState = rememberExpeysiFabScrollState(booksListState)
    val fabState = rememberExpeysiFabState()
    val fabActions = if (catalog.catalogLoaded) {
        listOf(
            ExpeysiFabAction(
                id = "new_book",
                label = stringResource(R.string.books_add),
                icon = Icons.Filled.Add,
                enabled = !busy,
                onClick = { if (!busy) onCreateBook() },
            ),
        )
    } else {
        emptyList()
    }
    val content: @Composable () -> Unit = {
        ExpeysiFabHost(
            state = fabState,
            actions = fabActions,
            scrollState = fabScrollState.takeIf { fabActions.isNotEmpty() },
            collapsedContentDescription = stringResource(R.string.books_add),
            extendedLabel = stringResource(R.string.books_add),
        ) { backgroundModifier ->
            Scaffold(
                modifier = backgroundModifier,
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            if (onBack != null) {
                                IconButton(onClick = onBack) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
                                }
                            } else {
                                IconButton(onClick = { snackbarScope.launch { drawer.open() } }) {
                                    Icon(Icons.Filled.Menu, stringResource(R.string.home_open_menu))
                                }
                            }
                        },
                        title = { Text(stringResource(R.string.books_title), style = MaterialTheme.typography.titleLarge) },
                        actions = {
                            IconButton(onClick = onNavigateBackup) {
                                Icon(Icons.Outlined.ImportExport, stringResource(R.string.backup_title))
                            }
                        },
                    )
                },
                // Невидимый резерв сохраняет прежнее положение Snackbar над FAB.
                floatingActionButton = {
                    if (fabActions.isNotEmpty()) Spacer(Modifier.size(56.dp))
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (!catalog.catalogLoaded) {
                        CatalogUnavailable(
                            issue = catalog.catalogIssue,
                            onRetry = onRetry,
                        )
                    } else {
                        val issue = catalog.catalogIssue
                        if (issue != null) {
                            CatalogIssueBanner(issue, onRetry)
                        }
                        BooksCatalog(
                            catalog = catalog,
                            onCreateBook = onCreateBook,
                            onNavigateBackup = onNavigateBackup,
                            onOpenBook = onOpenBook,
                            onShowActions = { actionsTarget = it },
                            onRestoreFromTrash = { restoreTarget = it },
                            listState = booksListState,
                        )
                    }
                }
            }
        }
    }
    if (onBack != null) {
        content()
    } else {
        HomeNavigationDrawer(
            drawerState = drawer,
            selected = HomeDestination.BOOKS,
            onNavigate = { snackbarScope.launch { drawer.close() } },
            onInvite = onInvite,
            onLeaveFamily = onLeaveFamily,
            onSignOut = onSignOut,
            familyCode = family.invite.code,
            content = content,
        )
    }
}

/**
 * Единый список книг по секциям: активные, архив и корзина — все построчно,
 * в стиле справочников счетов и категорий.
 */
@Composable
private fun BooksCatalog(
    catalog: BookCatalog,
    onCreateBook: () -> Unit,
    onNavigateBackup: () -> Unit,
    onOpenBook: (UUID) -> Unit,
    onShowActions: (BookSummary) -> Unit,
    onRestoreFromTrash: (UUID) -> Unit,
    listState: LazyListState,
) {
    // Полностью пустой каталог: приветствие первого запуска, без секций.
    // Вне LazyColumn: содержимое само прокручивается вертикально, внутри элемента списка это запрещено.
    if (catalog.active.isEmpty() && catalog.archived.isEmpty() && catalog.trash.isEmpty()) {
        FirstLaunchContent(
            onCreateBook = onCreateBook,
            onNavigateBackup = onNavigateBackup,
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // «Активные»: секция видна всегда, даже когда все книги в архиве или корзине.
        item(key = "header-active") {
            GroupHeaderRow(
                label = stringResource(R.string.books_tab_active),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (catalog.active.isEmpty()) {
            // Активных нет, но архив или корзина заняты: подсказка вместо пустого места.
            item(key = "empty-active") {
                Column {
                    Text(
                        text = stringResource(R.string.books_empty_active_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.books_empty_active_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        } else {
            // Активных книг может быть много — строятся построчно, лениво.
            catalog.active.forEachIndexed { index, book ->
                item(key = "book-active-" + book.id) {
                    val current = catalog.activeBookId == book.id
                    GroupCardRowItem(
                        isFirst = index == 0,
                        isLast = index == catalog.active.lastIndex,
                    ) {
                        GroupItemRow(
                            icon = { BalanceIcon(name = book.name, iconKey = book.iconKey, colorKey = book.colorKey, size = 48.dp) },
                            iconKey = book.iconKey,
                            colorKey = book.colorKey,
                            headline = book.name,
                            onClick = { onOpenBook(book.id) },
                            onLongClick = { onShowActions(book) },
                            subtitle = if (current) {
                                // Подпись «Текущая» только у активной книги.
                                {
                                    Text(
                                        text = stringResource(R.string.books_current_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                null
                            },
                            trailing = if (current) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        // «Архив»: секция появляется только при наличии архивных книг.
        if (catalog.archived.isNotEmpty()) {
            item(key = "gap-archive") { Spacer(modifier = Modifier.height(24.dp)) }
            item(key = "header-archive") {
                GroupHeaderRow(
                    label = stringResource(R.string.books_tab_archive),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            // Архивная книга открывается для чтения, действия — по долгому нажатию.
            catalog.archived.forEachIndexed { index, book ->
                item(key = "book-archived-" + book.id) {
                    GroupCardRowItem(
                        isFirst = index == 0,
                        isLast = index == catalog.archived.lastIndex,
                    ) {
                        GroupItemRow(
                            icon = { BalanceIcon(name = book.name, iconKey = book.iconKey, colorKey = book.colorKey, size = 48.dp) },
                            iconKey = book.iconKey,
                            colorKey = book.colorKey,
                            headline = book.name,
                            onClick = { onOpenBook(book.id) },
                            onLongClick = { onShowActions(book) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        // «Корзина»: секция появляется только при наличии удалённых книг.
        if (catalog.trash.isNotEmpty()) {
            item(key = "gap-trash") { Spacer(modifier = Modifier.height(24.dp)) }
            item(key = "header-trash") {
                GroupHeaderRow(
                    label = stringResource(R.string.books_tab_trash),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            // Тап по книге из корзины открывает подтверждение восстановления.
            catalog.trash.forEachIndexed { index, book ->
                item(key = "book-trashed-" + book.id) {
                    GroupCardRowItem(
                        isFirst = index == 0,
                        isLast = index == catalog.trash.lastIndex,
                    ) {
                        GroupItemRow(
                            icon = { BalanceIcon(name = book.name, iconKey = book.iconKey, colorKey = book.colorKey, size = 48.dp) },
                            iconKey = book.iconKey,
                            colorKey = book.colorKey,
                            headline = book.name,
                            onClick = { onRestoreFromTrash(book.id) },
                            onLongClick = { onShowActions(book) },
                            modifier = Modifier.fillMaxWidth(),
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
private fun FirstLaunchContent(
    onCreateBook: () -> Unit,
    onNavigateBackup: () -> Unit,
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
            onClick = onNavigateBackup,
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
