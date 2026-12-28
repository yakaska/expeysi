package com.expeysi.app.ui.ledger

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.expeysi.app.R
import com.expeysi.app.SessionViewModel
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.ui.auth.AuthScreen
import com.expeysi.app.ui.motion.sharedAxisEnter
import com.expeysi.app.ui.motion.sharedAxisExit
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.util.UUID

private const val DEBT_CREATED_PARTY_KEY = "debt_created_party_id"
private const val PARTY_CREATE_RETURN_DEBT = "debt"

@Composable
fun LedgerRoot(
    viewModel: SessionViewModel = hiltViewModel(),
    initialInvite: String? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    when (val current = state) {
        SessionState.SignedOut -> AuthScreen()
        SessionState.Checking -> CheckingScreen()
        SessionState.UpdateRequired -> UpdateRequiredScreen()
        SessionState.FirstConnection -> ConnectionRequiredScreen(
            onRetry = viewModel::retry,
            onSignOut = viewModel::signOut,
            busy = busy,
        )
        SessionState.AccessDenied -> AccessDeniedScreen(
            onRetry = viewModel::retry,
            onChooseAnotherFamily = viewModel::forgetFamily,
            onSignOut = viewModel::signOut,
            busy = busy,
        )
        SessionState.FamilyRequired -> FamilySetupScreen(
            initialInvite = initialInvite,
            busy = busy,
            error = error,
            onCreate = viewModel::createFamily,
            onJoin = viewModel::joinFamily,
            onSignOut = viewModel::signOut,
            onClearError = viewModel::clearError,
        )
        is SessionState.Family -> LedgerNavigation(viewModel = viewModel)
    }
}

/**
 * Состояние семьи читается внутри каждого пункта назначения: изменение каталога
 * не должно зависеть от того, обновит ли NavHost сохранённый builder графа.
 */
@Composable
private fun currentFamily(viewModel: SessionViewModel): SessionState.Family? = (viewModel.state.collectAsStateWithLifecycle().value as? SessionState.Family)

@Composable
private fun LedgerNavigation(viewModel: SessionViewModel) {
    val navController = rememberNavController()
    var restoreBook by rememberSaveable { mutableStateOf(true) }
    val navigationOffsetPx = with(LocalDensity.current) { ExpeysiMotion.NavigationOffset.roundToPx() }
    val layoutDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    fun back() {
        navController.popBackStack()
    }

    val familyState = currentFamily(viewModel) ?: return
    val catalog = familyState.catalog
    if (!catalog.localReady) {
        CheckingScreen()
        return
    }
    fun openBook(id: UUID) {
        restoreBook = false
        viewModel.showBook(id)
        navController.navigate("book/$id") {
            popUpTo("books")
            launchSingleTop = true
        }
    }
    val entry by navController.currentBackStackEntryAsState()
    val reading = entry?.arguments?.getString("bookId")?.toUuid()
    val route = entry?.destination?.route
    val deleted = catalog.trash.any { it.id == reading }
    val archived = catalog.archived.any { it.id == reading }
    LaunchedEffect(route, reading, deleted, archived) {
        when {
            route == "books" && !restoreBook -> viewModel.closeBook()
            deleted -> navController.popBackStack("books", false)
            archived && (route?.endsWith("/edit") == true || route?.endsWith("/new") == true) -> back()
            reading != null && route == "book/{bookId}" -> viewModel.showBook(reading)
        }
    }

    NavHost(
        navController = navController,
        startDestination = "books",
        enterTransition = { sharedAxisEnter(layoutDirection * navigationOffsetPx) },
        exitTransition = { sharedAxisExit(-layoutDirection * navigationOffsetPx) },
        popEnterTransition = { sharedAxisEnter(-layoutDirection * navigationOffsetPx) },
        popExitTransition = { sharedAxisExit(layoutDirection * navigationOffsetPx) },
    ) {
        listOf("books", "manage").forEach { path ->
            composable(path) {
                val family = currentFamily(viewModel) ?: return@composable
                val busy by viewModel.busy.collectAsStateWithLifecycle()
                val error by viewModel.error.collectAsStateWithLifecycle()
                val active = family.catalog.activeBookId
                if (path == "books" && restoreBook) {
                    LaunchedEffect(active) {
                        restoreBook = false
                        if (active != null && family.catalog.active.any { it.id == active }) openBook(active)
                    }
                    CheckingScreen()
                    return@composable
                }
                BooksScreen(
                    onBack = if (path == "manage") ::back else null,
                    family = family,
                    busy = busy,
                    error = error,
                    onClearError = viewModel::clearError,
                    onRetry = viewModel::retry,
                    onCreateBook = { navController.navigate("book/new") },
                    onEditBook = { navController.navigate("book/$it/edit") },
                    onOpenBook = ::openBook,
                    onArchiveBook = viewModel::archiveBook,
                    onRestoreArchivedBook = viewModel::restoreArchivedBook,
                    onTrashBook = viewModel::trashBook,
                    onRestoreTrashedBook = viewModel::restoreTrashedBook,
                    onInvite = { navController.navigate("invite") },
                    onLeaveFamily = viewModel::leaveFamily,
                    onSignOut = viewModel::signOut,
                    onNavigateBackup = { navController.navigate("backup") },
                )
            }
        }
        composable("book/new") {
            val family = currentFamily(viewModel) ?: return@composable
            var created by rememberSaveable { mutableStateOf<UUID?>(null) }
            LaunchedEffect(created, family.catalog.active) {
                created?.takeIf { id -> family.catalog.active.any { it.id == id } }?.let(::openBook)
            }
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            BookFormScreen(
                book = null,
                busy = busy,
                error = error,
                onBack = ::back,
                onClearError = viewModel::clearError,
                onCreate = { name, iconKey, colorKey, seedAccounts, currency, categories, accountNames ->
                    viewModel.createBook(
                        name = name,
                        iconKey = iconKey,
                        colorKey = colorKey,
                        seedAccounts = seedAccounts,
                        currency = currency,
                        categories = categories,
                        accountNames = accountNames,
                        onSuccess = { created = it },
                    )
                },
                onUpdate = { _, _, _ -> },
            )
        }
        composable(
            route = "book/{bookId}/edit",
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val id = entry.arguments?.getString("bookId")?.toUuid()
            val book = id?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            if (book == null) {
                EditUnavailable(family = family, id = id, onBack = ::back)
            } else {
                BookFormScreen(
                    book = book,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreate = { _, _, _, _, _, _, _ -> },
                    onUpdate = { name, iconKey, colorKey ->
                        viewModel.updateBook(book.id, name, iconKey, colorKey) {
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}",
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val id = entry.arguments?.getString("bookId")?.toUuid()
            if (id == null) {
                LedgerUnavailableScreen(
                    title = stringResource(R.string.book_not_found_title),
                    body = stringResource(R.string.book_not_found_body),
                    onBack = ::back,
                )
            } else {
                BookReaderScreen(
                    readHomeVisibility = viewModel::homeVisibility,
                    saveHomeVisibility = viewModel::setHomeVisibility,
                    readHomeExpanded = viewModel::homeExpanded,
                    saveHomeExpanded = viewModel::setHomeExpanded,
                    onInvite = { navController.navigate("invite") },
                    onLeaveFamily = viewModel::leaveFamily,
                    onSignOut = viewModel::signOut,
                    journal = viewModel::journal,
                    eventDetails = viewModel::operation,
                    bookId = id,
                    family = family,
                    busy = busy,
                    error = error,
                    onClearError = viewModel::clearError,
                    onOpenBook = ::openBook,
                    onNewBook = { navController.navigate("book/new") { launchSingleTop = true } },
                    onManage = { navController.navigate("manage") { launchSingleTop = true } },
                    onCurrency = { viewModel.chooseCurrency(id, it) },
                    onOpenCategoryOperations = { request ->
                        navController.navigate(categoryOperationsRoute(id, request))
                    },
                    onBack = ::back,
                    onRetry = viewModel::retry,
                    onRestoreBook = viewModel::restoreArchivedBook,
                    onCreateAccount = { navController.navigate("book/$id/accounts/new") },
                    onEditAccount = { accountId ->
                        navController.navigate("book/$id/accounts/$accountId/edit")
                    },
                    onArchiveAccount = { accountId -> viewModel.archiveAccount(id, accountId) },
                    onRestoreArchivedAccount = { accountId -> viewModel.restoreArchivedAccount(id, accountId) },
                    onDeleteAccount = { accountId -> viewModel.deleteAccount(id, accountId) },
                    onCreateCategory = { navController.navigate("book/$id/categories/new") },
                    onEditCategory = { categoryId ->
                        navController.navigate("book/$id/categories/$categoryId/edit")
                    },
                    onArchiveCategory = { categoryId -> viewModel.archiveCategory(id, categoryId) },
                    onRestoreArchivedCategory = { categoryId ->
                        viewModel.restoreArchivedCategory(id, categoryId)
                    },
                    onDeleteCategory = { categoryId -> viewModel.deleteCategory(id, categoryId) },
                    onCreateIncome = { navController.navigate("book/$id/operations/new/${EventType.INCOME.name}") },
                    onCreateExpense = { navController.navigate("book/$id/operations/new/${EventType.EXPENSE.name}") },
                    onCreateTransfer = { navController.navigate("book/$id/operations/new/${EventType.TRANSFER.name}") },
                    onEditOperation = { eventId ->
                        navController.navigate("book/$id/operations/$eventId/edit")
                    },
                    onAddDebt = { navController.navigate("book/$id/debt/new") },
                    onAddParty = { navController.navigate("book/$id/party/new") },
                    onOpenDebt = { debtId -> navController.navigate("book/$id/debt/$debtId") },
                    onEditParty = { partyId -> navController.navigate("book/$id/party/$partyId/edit") },
                    onArchiveParty = { partyId -> viewModel.archiveParty(id, partyId) },
                    onRestoreParty = { partyId -> viewModel.restoreArchivedParty(id, partyId) },
                    onDeleteParty = { partyId -> viewModel.deleteParty(id, partyId) },
                    onOffset = { navController.navigate("book/$id/debt/offset") },
                    onOpenCounterpartyDebts = { partyId ->
                        navController.navigate("book/$id/counterparty/$partyId/debts")
                    },
                    onOffsetForParty = { partyId, firstDebtId, secondDebtId ->
                        navController.navigate("book/$id/debt/offset/for/$partyId/$firstDebtId/$secondDebtId")
                    },
                    onOpenDebtHistory = { navController.navigate("book/$id/debts/history") },
                    onOpenDebtAnalytics = { navController.navigate("book/$id/debts/analytics") },
                    onConfirmOffset = { firstId, firstAmount, secondId, secondAmount, onSuccess ->
                        viewModel.saveOffset(
                            id,
                            null,
                            firstId,
                            firstAmount,
                            secondId,
                            secondAmount,
                            java.time.LocalDateTime.now(),
                            "",
                            { _ -> onSuccess() },
                        )
                    },
                    onRepayDebt = { debtId ->
                        navController.navigate("book/$id/debt/$debtId/repay")
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/debts/history?partyId={partyId}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("partyId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val partyId = entry.arguments?.getString("partyId")?.toUuid()
            val book = bookId?.let { wanted ->
                family.catalog.active.firstOrNull { it.id == wanted }
                    ?: family.catalog.archived.firstOrNull { it.id == wanted }
            }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                DebtHistoryScreen(
                    catalog = family.catalog,
                    initialPartyId = partyId,
                    onBack = ::back,
                    onOpenDebt = { debtId ->
                        navController.navigate("book/${book.id}/debt/$debtId")
                    },
                    readOnly = book.archived,
                )
            }
        }
        composable(
            route = "book/{bookId}/debts/analytics",
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val book = bookId?.let { wanted ->
                family.catalog.active.firstOrNull { it.id == wanted }
                    ?: family.catalog.archived.firstOrNull { it.id == wanted }
            }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                DebtAnalyticsScreen(
                    catalog = family.catalog,
                    initialCurrency = family.catalog.currency,
                    onBack = ::back,
                    onOpenCounterparty = { partyId ->
                        navController.navigate("book/${book.id}/counterparty/$partyId/debts")
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/accounts/new",
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                AccountFormScreen(
                    account = null,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreate = { name, currency, iconKey, colorKey, openingMinor ->
                        viewModel.createAccount(book.id, name, currency, iconKey, colorKey, openingMinor) {
                            navController.popBackStack()
                        }
                    },
                    onUpdate = { _, _, _ -> },
                    preferredCurrency = family.catalog.currency,
                    onDelete = null,
                )
            }
        }
        composable(
            route = "book/{bookId}/accounts/{accountId}/edit",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("accountId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val accountId = entry.arguments?.getString("accountId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val account = accountId?.let { wanted ->
                family.catalog.accounts.firstOrNull { it.id == wanted && !it.archived }
            }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else if (account == null) {
                LedgerUnavailableScreen(
                    title = stringResource(R.string.account_unavailable_title),
                    body = stringResource(R.string.account_unavailable_body),
                    onBack = ::back,
                )
            } else {
                AccountFormScreen(
                    account = account,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreate = { _, _, _, _, _ -> },
                    onUpdate = { name, iconKey, colorKey ->
                        viewModel.updateAccount(book.id, account.id, name, iconKey, colorKey) {
                            navController.popBackStack()
                        }
                    },
                    onDelete = { viewModel.deleteAccount(book.id, account.id) { navController.popBackStack() } },
                )
            }
        }
        composable(
            route = "book/{bookId}/categories/new?direction={direction}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("direction") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val initialDirection = entry.arguments?.getString("direction")?.let {
                runCatching { Direction.valueOf(it) }.getOrNull()
            }
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                CategoryFormScreen(
                    category = null,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreate = { name, direction, iconKey, colorKey ->
                        viewModel.createCategory(book.id, name, direction, iconKey, colorKey) {
                            navController.popBackStack()
                        }
                    },
                    onUpdate = { _, _, _, _ -> },
                    initialDirection = initialDirection,
                    onDelete = null,
                )
            }
        }
        composable(
            route = "book/{bookId}/categories/{categoryId}/edit",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("categoryId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val categoryId = entry.arguments?.getString("categoryId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val category = categoryId?.let { wanted ->
                family.catalog.categories.firstOrNull { it.id == wanted && !it.archived }
            }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else if (category == null) {
                LedgerUnavailableScreen(
                    title = stringResource(R.string.category_unavailable_title),
                    body = stringResource(R.string.category_unavailable_body),
                    onBack = ::back,
                )
            } else {
                CategoryFormScreen(
                    category = category,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreate = { _, _, _, _ -> },
                    onUpdate = { name, direction, iconKey, colorKey ->
                        viewModel.updateCategory(book.id, category.id, name, direction, iconKey, colorKey) {
                            navController.popBackStack()
                        }
                    },
                    onDelete = { viewModel.deleteCategory(book.id, category.id) { navController.popBackStack() } },
                )
            }
        }
        composable(
            route = "book/{bookId}/operations/new/{kind}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("kind") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val type = entry.arguments?.getString("kind")?.let { runCatching { EventType.valueOf(it) }.getOrNull() }
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                type == null || type !in setOf(EventType.INCOME, EventType.EXPENSE, EventType.TRANSFER) -> {
                    LedgerUnavailableScreen(
                        title = stringResource(R.string.operation_unavailable_title),
                        body = stringResource(R.string.operation_unavailable_body),
                        onBack = ::back,
                    )
                }
                else -> TransactionEditorScreen(
                    bookId = book.id,
                    initialType = type,
                    event = null,
                    lastAccount = viewModel.lastDebtAccountId(family.familyId, book.id),
                    lastTarget = viewModel.lastSelection(family.familyId, book.id, "target"),
                    lastExpense = viewModel.lastSelection(family.familyId, book.id, "expense"),
                    lastIncome = viewModel.lastSelection(family.familyId, book.id, "income"),
                    accounts = family.catalog.accounts,
                    categories = family.catalog.categories,
                    preferredCurrency = family.catalog.currency,
                    noteSuggestions = family.catalog.operations.map { it.note },
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreateAccount = { navController.navigate("book/${book.id}/accounts/new") },
                    onCreateCategory = { direction ->
                        navController.navigate("book/${book.id}/categories/new?direction=${direction.name}")
                    },
                    onSaveIncome = { eventId, accountId, amount, categoryId, dateTime, note ->
                        viewModel.saveIncome(
                            book.id,
                            eventId,
                            accountId,
                            amount,
                            categoryId,
                            dateTime,
                            note,
                        ) {
                            viewModel.rememberSelection(family.familyId, book.id, "account", accountId)
                            viewModel.rememberSelection(family.familyId, book.id, "income", categoryId)
                            navController.popBackStack()
                        }
                    },
                    onSaveExpense = { eventId, accountId, amount, parts, dateTime, note ->
                        viewModel.saveExpense(book.id, eventId, accountId, amount, parts, dateTime, note) {
                            viewModel.rememberSelection(family.familyId, book.id, "account", accountId)
                            parts.lastOrNull()?.let { viewModel.rememberSelection(family.familyId, book.id, "expense", it.categoryId) }
                            navController.popBackStack()
                        }
                    },
                    onSaveTransfer = { eventId, sourceId, targetId, exchange, sourceFee, targetFee, dateTime, note ->
                        viewModel.saveTransfer(
                            book.id,
                            eventId,
                            sourceId,
                            targetId,
                            exchange,
                            sourceFee,
                            targetFee,
                            dateTime,
                            note,
                        ) {
                            viewModel.rememberSelection(family.familyId, book.id, "account", sourceId)
                            viewModel.rememberSelection(family.familyId, book.id, "target", targetId)
                            navController.popBackStack()
                        }
                    },
                    onDelete = { eventId ->
                        viewModel.deleteOperation(book.id, eventId) { navController.popBackStack() }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/operations/{eventId}/edit",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("eventId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val eventId = entry.arguments?.getString("eventId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val results = if (bookId != null && eventId != null) {
                androidx.compose.runtime.remember(bookId, eventId) {
                    viewModel.operation(bookId, eventId)
                }.collectAsStateWithLifecycle(initialValue = null).value
            } else {
                null
            }
            val event = results?.singleOrNull()?.asOperation()
            val editable = event != null &&
                event.type in setOf(EventType.INCOME, EventType.EXPENSE, EventType.TRANSFER) &&
                !(event.type == EventType.INCOME && event.categoryAllocations.size > 1) &&
                event.accountMovements.all { movement ->
                    family.catalog.accounts.any { it.id == movement.accountId && !it.archived }
                } &&
                event.categoryAllocations.all { allocation ->
                    family.catalog.categories.any { it.id == allocation.categoryId && !it.archived }
                }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                results == null -> CheckingScreen()
                event == null || !editable -> LedgerUnavailableScreen(
                    title = stringResource(R.string.operation_unavailable_title),
                    body = stringResource(R.string.operation_unavailable_body),
                    onBack = ::back,
                )
                else -> TransactionEditorScreen(
                    bookId = book.id,
                    initialType = event.type,
                    event = event,
                    accounts = family.catalog.accounts,
                    categories = family.catalog.categories,
                    preferredCurrency = family.catalog.currency,
                    noteSuggestions = family.catalog.operations.map { it.note },
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreateAccount = { navController.navigate("book/${book.id}/accounts/new") },
                    onCreateCategory = { direction ->
                        navController.navigate("book/${book.id}/categories/new?direction=${direction.name}")
                    },
                    onSaveIncome = { eventId, accountId, amount, categoryId, dateTime, note ->
                        viewModel.saveIncome(book.id, eventId ?: event.id, accountId, amount, categoryId, dateTime, note) {
                            navController.popBackStack()
                        }
                    },
                    onSaveExpense = { eventId, accountId, amount, parts, dateTime, note ->
                        viewModel.saveExpense(book.id, eventId ?: event.id, accountId, amount, parts, dateTime, note) {
                            navController.popBackStack()
                        }
                    },
                    onSaveTransfer = { eventId, sourceId, targetId, exchange, sourceFee, targetFee, dateTime, note ->
                        viewModel.saveTransfer(
                            book.id,
                            eventId ?: event.id,
                            sourceId,
                            targetId,
                            exchange,
                            sourceFee,
                            targetFee,
                            dateTime,
                            note,
                        ) {
                            navController.popBackStack()
                        }
                    },
                    onDelete = { id ->
                        viewModel.deleteOperation(book.id, id) { navController.popBackStack() }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/category-operations/{categoryId}?type={type}&first={first}&last={last}&currency={currency}&account={account}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("categoryId") { type = NavType.StringType },
                navArgument("type") {
                    type = NavType.StringType
                    defaultValue = Direction.EXPENSE.name
                },
                navArgument("first") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("last") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("currency") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("account") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val categoryId = entry.arguments?.getString("categoryId")?.toUuid()
            val book = bookId?.let { wanted ->
                family.catalog.active.firstOrNull { it.id == wanted }
                    ?: family.catalog.archived.firstOrNull { it.id == wanted }
            }
            val category = categoryId?.let { id -> family.catalog.categories.firstOrNull { it.id == id } }
            val direction = entry.arguments?.getString("type")?.let {
                runCatching { Direction.valueOf(it) }.getOrNull()
            }
            val requestedCurrency = entry.arguments?.getString("currency").orEmpty()
            val currency = requestedCurrency.takeIf { it in family.catalog.currencies }
                ?: family.catalog.currency.orEmpty()
            val parsedFirst = entry.arguments?.getString("first").orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            val parsedLast = entry.arguments?.getString("last").orEmpty().takeIf { it.isNotBlank() }
                ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            val validRange = parsedFirst != null && parsedLast != null && !parsedLast.isBefore(parsedFirst)
            val first = if (validRange) parsedFirst else null
            val last = if (validRange) parsedLast else null
            val account = entry.arguments?.getString("account").orEmpty()
                .takeIf { it.isNotBlank() }?.toUuid()
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                categoryId == null || direction == null || currency.isBlank() -> LedgerUnavailableScreen(
                    title = stringResource(R.string.operation_unavailable_title),
                    body = stringResource(R.string.operation_unavailable_body),
                    onBack = ::back,
                )
                category == null -> LedgerUnavailableScreen(
                    title = stringResource(R.string.category_unavailable_title),
                    body = stringResource(R.string.category_unavailable_body),
                    onBack = ::back,
                )
                else -> LedgerCategoryOperationsScreen(
                    bookId = book.id,
                    categoryId = categoryId,
                    category = category,
                    direction = direction,
                    first = first,
                    last = last,
                    currency = currency,
                    account = account,
                    catalog = family.catalog,
                    load = viewModel::journal,
                    onCurrency = { code -> viewModel.chooseCurrency(book.id, code) },
                    onBack = ::back,
                    onEdit = if (book.archived) {
                        null
                    } else {
                        { eventId -> navController.navigate("book/${book.id}/operations/$eventId/edit") }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/party/new?returnTo={returnTo}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("returnTo") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val returnToDebt = entry.arguments?.getString("returnTo") == PARTY_CREATE_RETURN_DEBT
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                PartyFormScreen(
                    parties = family.catalog.parties,
                    party = null,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onSave = { name, type, note ->
                        viewModel.createParty(book.id, name, type, note) { createdPartyId ->
                            if (returnToDebt) {
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(DEBT_CREATED_PARTY_KEY, createdPartyId.toString())
                            }
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/party/{partyId}/edit",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("partyId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val partyId = entry.arguments?.getString("partyId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val party = partyId?.let { wanted -> family.catalog.parties.firstOrNull { it.id == wanted } }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                party == null || party.archived -> LedgerUnavailableScreen(
                    title = stringResource(R.string.party_unavailable_title),
                    body = stringResource(R.string.party_unavailable_body),
                    onBack = ::back,
                )
                else -> PartyFormScreen(
                    parties = family.catalog.parties,
                    party = party,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onSave = { name, type, note ->
                        viewModel.updateParty(book.id, party.id, name, type, note) {
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/debt/new",
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val returnedPartyId by entry.savedStateHandle
                .getStateFlow<String?>(DEBT_CREATED_PARTY_KEY, null)
                .collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                DebtFormScreen(
                    accounts = family.catalog.accounts,
                    parties = family.catalog.parties,
                    currencies = family.catalog.currencies,
                    debt = null,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreate = { partyId, currency, side, title, dueDate, note, openingAmount, accountId, paymentAmount, date ->
                        viewModel.createDebt(
                            book.id,
                            partyId,
                            null,
                            currency,
                            side,
                            title,
                            dueDate,
                            note,
                            openingAmount,
                            accountId,
                            paymentAmount,
                            date,
                        ) { created ->
                            viewModel.rememberDebtFormSelection(family.familyId, book.id, created.partyId, accountId)
                            navController.popBackStack()
                        }
                    },
                    preselectedPartyId = viewModel.lastDebtPartyId(family.familyId, book.id),
                    preselectedAccountId = viewModel.lastDebtAccountId(family.familyId, book.id),
                    onCreateParty = {
                        navController.navigate("book/${book.id}/party/new?returnTo=$PARTY_CREATE_RETURN_DEBT")
                    },
                    returnedPartyId = returnedPartyId?.toUuid(),
                    onReturnedPartyHandled = {
                        entry.savedStateHandle.remove<String>(DEBT_CREATED_PARTY_KEY)
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/debt/new/for/{partyId}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("partyId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val returnedPartyId by entry.savedStateHandle
                .getStateFlow<String?>(DEBT_CREATED_PARTY_KEY, null)
                .collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val partyId = entry.arguments?.getString("partyId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val party = partyId?.let { wanted -> family.catalog.parties.firstOrNull { it.id == wanted } }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                party == null -> LedgerUnavailableScreen(
                    title = stringResource(R.string.party_unavailable_title),
                    body = stringResource(R.string.party_unavailable_body),
                    onBack = ::back,
                )
                else -> DebtFormScreen(
                    accounts = family.catalog.accounts,
                    parties = family.catalog.parties,
                    currencies = family.catalog.currencies,
                    debt = null,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onCreate = { partyIdValue, currency, side, title, dueDate, note, openingAmount, accountId, paymentAmount, date ->
                        viewModel.createDebt(
                            book.id,
                            partyIdValue,
                            null,
                            currency,
                            side,
                            title,
                            dueDate,
                            note,
                            openingAmount,
                            accountId,
                            paymentAmount,
                            date,
                        ) { created ->
                            viewModel.rememberDebtFormSelection(family.familyId, book.id, created.partyId, accountId)
                            navController.popBackStack()
                        }
                    },
                    preselectedPartyId = partyId,
                    preselectedAccountId = viewModel.lastDebtAccountId(family.familyId, book.id),
                    preselectedCurrency = family.catalog.currency,
                    onCreateParty = {
                        navController.navigate("book/${book.id}/party/new?returnTo=$PARTY_CREATE_RETURN_DEBT")
                    },
                    returnedPartyId = returnedPartyId?.toUuid(),
                    onReturnedPartyHandled = {
                        entry.savedStateHandle.remove<String>(DEBT_CREATED_PARTY_KEY)
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/debt/offset",
            arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                OffsetFormScreen(
                    debts = family.catalog.debts,
                    parties = family.catalog.parties,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onSave = { firstId, firstAmount, secondId, secondAmount, date, note ->
                        viewModel.saveOffset(
                            book.id,
                            null,
                            firstId,
                            firstAmount,
                            secondId,
                            secondAmount,
                            date,
                            note,
                        ) {
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/debt/offset/for/{partyId}/{firstDebtId}/{secondDebtId}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("partyId") { type = NavType.StringType },
                navArgument("firstDebtId") { type = NavType.StringType },
                navArgument("secondDebtId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val partyId = entry.arguments?.getString("partyId")?.toUuid()
            val firstDebtId = entry.arguments?.getString("firstDebtId")?.toUuid()
            val secondDebtId = entry.arguments?.getString("secondDebtId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            if (book == null) {
                EditUnavailable(family = family, id = bookId, onBack = ::back)
            } else {
                OffsetFormScreen(
                    debts = family.catalog.debts,
                    parties = family.catalog.parties,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onSave = { firstId, firstAmount, secondId, secondAmount, date, note ->
                        viewModel.saveOffset(
                            book.id,
                            null,
                            firstId,
                            firstAmount,
                            secondId,
                            secondAmount,
                            date,
                            note,
                        ) {
                            navController.popBackStack()
                        }
                    },
                    partyFilter = partyId,
                    initialFirstDebtId = firstDebtId,
                    initialSecondDebtId = secondDebtId,
                )
            }
        }
        composable(
            route = "book/{bookId}/counterparty/{partyId}/debts",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("partyId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val partyId = entry.arguments?.getString("partyId")?.toUuid()
            val book = bookId?.let { wanted ->
                family.catalog.active.firstOrNull { it.id == wanted }
                    ?: family.catalog.archived.firstOrNull { it.id == wanted }
            }
            val party = partyId?.let { wanted -> family.catalog.parties.firstOrNull { it.id == wanted } }
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                party == null -> LedgerUnavailableScreen(
                    title = stringResource(R.string.party_unavailable_title),
                    body = stringResource(R.string.party_unavailable_body),
                    onBack = ::back,
                )
                else -> CounterpartyDebtsScreen(
                    party = party,
                    debts = family.catalog.debts,
                    debtEvents = family.catalog.debtEvents,
                    accounts = family.catalog.accounts,
                    currency = family.catalog.currency,
                    readOnly = book.archived,
                    onBack = ::back,
                    onOpenDebt = { debtId -> navController.navigate("book/${book.id}/debt/$debtId") },
                    onEdit = { navController.navigate("book/${book.id}/party/${party.id}/edit") },
                    onDelete = {
                        viewModel.deleteParty(book.id, party.id) {
                            navController.popBackStack()
                        }
                    },
                    onRestore = { viewModel.restoreArchivedParty(book.id, party.id) },
                    onAddDebt = { navController.navigate("book/${book.id}/debt/new/for/${party.id}") },
                    onOffsetForParty = { partyId, firstDebtId, secondDebtId ->
                        navController.navigate("book/${book.id}/debt/offset/for/$partyId/$firstDebtId/$secondDebtId")
                    },
                    busy = busy,
                    onRepayDebt = { debtId ->
                        navController.navigate("book/${book.id}/debt/$debtId/repay")
                    },
                    onArchive = { viewModel.archiveParty(book.id, party.id) },
                    onOpenDebtHistory = { selectedPartyId ->
                        navController.navigate("book/${book.id}/debts/history?partyId=$selectedPartyId")
                    },
                    onConfirmOffset = { firstId, firstAmount, secondId, secondAmount, onSuccess ->
                        viewModel.saveOffset(
                            book.id,
                            null,
                            firstId,
                            firstAmount,
                            secondId,
                            secondAmount,
                            java.time.LocalDateTime.now(),
                            "",
                            { _ -> onSuccess() },
                        )
                    },
                    error = error,
                    onClearError = viewModel::clearError,
                )
            }
        }
        composable(
            route = "book/{bookId}/debt/{debtId}",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("debtId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val debtId = entry.arguments?.getString("debtId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val debt = debtId?.let { wanted -> family.catalog.debts.firstOrNull { it.id == wanted } }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                debt == null -> LedgerUnavailableScreen(
                    title = stringResource(R.string.debt_unavailable_title),
                    body = stringResource(R.string.debt_unavailable_body),
                    onBack = ::back,
                )
                else -> DebtCardScreen(
                    debt = debt,
                    party = family.catalog.parties.firstOrNull { it.id == debt.partyId },
                    events = family.catalog.debtEvents,
                    accounts = family.catalog.accounts,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onEdit = { navController.navigate("book/${book.id}/debt/${debt.id}/edit") },
                    onOpenCounterparty = {
                        val previous = navController.previousBackStackEntry
                        val fromSameCounterparty = previous?.destination?.route ==
                            "book/{bookId}/counterparty/{partyId}/debts" &&
                            previous.arguments?.getString("bookId")?.toUuid() == book.id &&
                            previous.arguments?.getString("partyId")?.toUuid() == debt.partyId
                        if (fromSameCounterparty) {
                            navController.popBackStack()
                        } else {
                            navController.navigate("book/${book.id}/counterparty/${debt.partyId}/debts")
                        }
                    },
                    onRepay = { navController.navigate("book/${book.id}/debt/${debt.id}/repay") },
                    onWriteOff = { navController.navigate("book/${book.id}/debt/${debt.id}/write-off") },
                    onDeleteDebt = {
                        viewModel.removeDebt(book.id, debt.id) {
                            navController.popBackStack()
                        }
                    },
                    onEditEvent = { event ->
                        navController.navigate("book/${book.id}/debt/${debt.id}/edit?eventId=${event.id}")
                    },
                    onDeleteEvent = { eventId -> viewModel.deleteDebtEvent(book.id, eventId) },
                )
            }
        }
        composable(
            route = "book/{bookId}/debt/{debtId}/edit?eventId={eventId}",
            arguments = listOf(
                navArgument("eventId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("bookId") { type = NavType.StringType },
                navArgument("debtId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val debtId = entry.arguments?.getString("debtId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val debt = debtId?.let { wanted -> family.catalog.debts.firstOrNull { it.id == wanted } }
            val party = debt?.let { item -> family.catalog.parties.firstOrNull { it.id == item.partyId } }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                debt == null -> LedgerUnavailableScreen(
                    title = stringResource(R.string.debt_unavailable_title),
                    body = stringResource(R.string.debt_unavailable_body),
                    onBack = ::back,
                )
                party?.archived == true -> LedgerUnavailableScreen(
                    title = stringResource(R.string.party_unavailable_title),
                    body = stringResource(R.string.party_unavailable_body),
                    onBack = ::back,
                )
                else -> {
                    val requested = entry.arguments?.getString("eventId")
                    val event = family.catalog.debtEvents.firstOrNull { candidate ->
                        candidate.debtMovements.any { it.debtId == debt.id } &&
                            if (requested == null) isInitialDebtEvent(candidate.type) else candidate.id.toString() == requested
                    }
                    if (event == null) {
                        EditUnavailable(family = family, id = bookId, onBack = ::back)
                    } else {
                        DebtEventEditor(
                            book.id, debt, event, family.catalog.debts, family.catalog.accounts,
                            family.catalog.categories, family.catalog.parties, viewModel, busy, error, ::back,
                        )
                    }
                }
            }
        }
        composable(
            route = "book/{bookId}/debt/{debtId}/repay",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("debtId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val debtId = entry.arguments?.getString("debtId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val debt = debtId?.let { wanted -> family.catalog.debts.firstOrNull { it.id == wanted } }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                debt == null || debt.closed -> LedgerUnavailableScreen(
                    title = stringResource(R.string.debt_unavailable_title),
                    body = stringResource(R.string.debt_unavailable_body),
                    onBack = ::back,
                )
                else -> RepaymentFormScreen(
                    lastAccount = viewModel.lastDebtAccountId(family.familyId, book.id),
                    lastCategory = viewModel.lastSelection(
                        family.familyId,
                        book.id,
                        if (debt.balanceMinor > 0L) "income" else "expense",
                    ),
                    debt = debt,
                    party = family.catalog.parties.firstOrNull { it.id == debt.partyId },
                    debts = family.catalog.debts,
                    accounts = family.catalog.accounts,
                    categories = family.catalog.categories,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onSave = { accountId, payment, shares, surplus, date, note ->
                        viewModel.saveRepayment(
                            book.id,
                            null,
                            accountId,
                            payment,
                            shares,
                            surplus,
                            date,
                            note,
                        ) {
                            viewModel.rememberSelection(family.familyId, book.id, "account", accountId)
                            surplus?.let {
                                val field = if (debt.balanceMinor > 0L) "income" else "expense"
                                viewModel.rememberSelection(family.familyId, book.id, field, it.categoryId)
                            }
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
        composable(
            route = "book/{bookId}/debt/{debtId}/write-off",
            arguments = listOf(
                navArgument("bookId") { type = NavType.StringType },
                navArgument("debtId") { type = NavType.StringType },
            ),
        ) { entry ->
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            val bookId = entry.arguments?.getString("bookId")?.toUuid()
            val debtId = entry.arguments?.getString("debtId")?.toUuid()
            val book = bookId?.let { wanted -> family.catalog.active.firstOrNull { it.id == wanted } }
            val debt = debtId?.let { wanted -> family.catalog.debts.firstOrNull { it.id == wanted } }
            when {
                book == null -> EditUnavailable(family = family, id = bookId, onBack = ::back)
                debt == null || debt.closed -> LedgerUnavailableScreen(
                    title = stringResource(R.string.debt_unavailable_title),
                    body = stringResource(R.string.debt_unavailable_body),
                    onBack = ::back,
                )
                else -> WriteOffFormScreen(
                    lastCategory = viewModel.lastSelection(
                        family.familyId,
                        book.id,
                        if (debt.balanceMinor > 0L) "writeExpense" else "writeIncome",
                    ),
                    debt = debt,
                    categories = family.catalog.categories,
                    busy = busy,
                    error = error,
                    onBack = ::back,
                    onClearError = viewModel::clearError,
                    onSave = { amount, categoryId, date, note ->
                        viewModel.saveWriteOff(book.id, null, debt.id, amount, categoryId, date, note) {
                            val field = if (debt.balanceMinor > 0L) "writeExpense" else "writeIncome"
                            viewModel.rememberSelection(family.familyId, book.id, field, categoryId)
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
        composable("invite") {
            val family = currentFamily(viewModel) ?: return@composable
            LedgerInviteScreen(invite = family.invite, onBack = ::back)
        }
        composable("backup") {
            val family = currentFamily(viewModel) ?: return@composable
            BackupScreen(catalog = family.catalog, onBack = ::back)
        }
    }
}

@Composable
private fun EditUnavailable(
    family: SessionState.Family,
    id: UUID?,
    onBack: () -> Unit,
) {
    val archived = id != null && family.catalog.archived.any { it.id == id }
    val inTrash = id != null && family.catalog.trash.any { it.id == id }
    val title = when {
        inTrash -> stringResource(R.string.book_removed_title)
        archived -> stringResource(R.string.book_archived_title)
        else -> stringResource(R.string.book_not_found_title)
    }
    val body = when {
        inTrash -> stringResource(R.string.book_removed_body)
        archived -> stringResource(R.string.book_archived_body)
        else -> stringResource(R.string.book_not_found_body)
    }
    LedgerUnavailableScreen(title = title, body = body, onBack = onBack)
}

private fun String.toUuid(): UUID? = runCatching { UUID.fromString(this) }.getOrNull()
