package com.expeysi.app.ui.ledger

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.expeysi.app.R
import com.expeysi.app.SessionViewModel
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.ui.auth.AuthScreen
import java.util.UUID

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
    fun back() {
        navController.popBackStack()
    }

    NavHost(navController = navController, startDestination = "books") {
        composable("books") {
            val family = currentFamily(viewModel) ?: return@composable
            val busy by viewModel.busy.collectAsStateWithLifecycle()
            val error by viewModel.error.collectAsStateWithLifecycle()
            BooksScreen(
                family = family,
                busy = busy,
                error = error,
                onClearError = viewModel::clearError,
                onRetry = viewModel::retry,
                onInvite = { navController.navigate("invite") },
                onCreateBook = { navController.navigate("book/new") },
                onEditBook = { navController.navigate("book/$it/edit") },
                onOpenBook = {
                    viewModel.showBook(it)
                    navController.navigate("book/$it")
                },
                onArchiveBook = viewModel::archiveBook,
                onRestoreArchivedBook = viewModel::restoreArchivedBook,
                onTrashBook = viewModel::trashBook,
                onRestoreTrashedBook = viewModel::restoreTrashedBook,
                onLeaveFamily = viewModel::leaveFamily,
                onSignOut = viewModel::signOut,
                onNavigateMigration = { navController.navigate("migration") },
            )
        }
        composable("book/new") {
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
                        onSuccess = { navController.popBackStack() },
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
                    bookId = id,
                    family = family,
                    busy = busy,
                    error = error,
                    onClearError = viewModel::clearError,
                    onShowBook = viewModel::showBook,
                    onCloseBook = viewModel::closeBook,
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
                )
            }
        }
        composable(
            route = "book/{bookId}/categories/new",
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
                )
            }
        }
        composable("invite") {
            val family = currentFamily(viewModel) ?: return@composable
            LedgerInviteScreen(invite = family.invite, onBack = ::back)
        }
        composable("migration") {
            MigrationScreen(onBack = ::back)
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
