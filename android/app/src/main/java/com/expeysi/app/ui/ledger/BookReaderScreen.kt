package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.HomeExpanded
import com.expeysi.app.data.ledger.HomeVisibility
import com.expeysi.app.data.ledger.LoadIssue
import com.expeysi.app.data.ledger.SessionState
import com.expeysi.app.ui.common.AppEmptyState
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.fab.ExpeysiFabAccent
import com.expeysi.app.ui.fab.ExpeysiFabAction
import com.expeysi.app.ui.fab.ExpeysiFabHost
import com.expeysi.app.ui.fab.rememberExpeysiFabScrollState
import com.expeysi.app.ui.fab.rememberExpeysiFabState
import com.expeysi.app.ui.home.HomeDestination
import com.expeysi.app.ui.home.HomeNavigationDrawer
import com.expeysi.app.ui.motion.LocalMotionContentActive
import com.expeysi.app.ui.motion.fadeThrough
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.LedgerMoney
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private const val TAB_HISTORY_SEPARATOR = "|"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookReaderScreen(
    readHomeVisibility: (UUID) -> HomeVisibility,
    saveHomeVisibility: (UUID, HomeVisibility) -> Unit,
    readHomeExpanded: (UUID) -> HomeExpanded,
    saveHomeExpanded: (UUID, HomeExpanded) -> Unit,
    onInvite: () -> Unit,
    onLeaveFamily: () -> Unit,
    onSignOut: () -> Unit,
    bookId: UUID,
    journal: JournalLoader,
    eventDetails: EventLoader,
    family: SessionState.Family,
    busy: Boolean,
    error: UiText?,
    onClearError: () -> Unit,
    onOpenBook: (UUID) -> Unit,
    onNewBook: () -> Unit,
    onManage: () -> Unit,
    onCurrency: (String) -> Unit,
    onOpenCategoryOperations: (CategoryOperationsRequest) -> Unit,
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
    onAddDebt: () -> Unit,
    onAddParty: () -> Unit,
    onOpenDebt: (UUID) -> Unit,
    onEditParty: (UUID) -> Unit,
    onArchiveParty: (UUID) -> Unit,
    onRestoreParty: (UUID) -> Unit,
    onDeleteParty: (UUID) -> Unit,
    onOffset: () -> Unit,
    onOpenCounterpartyDebts: (UUID) -> Unit,
    onOffsetForParty: (UUID, UUID, UUID) -> Unit,
    onOpenDebtHistory: () -> Unit,
    onOpenDebtAnalytics: () -> Unit,
    onConfirmOffset: (
        firstDebtId: UUID,
        firstAmount: LedgerMoney,
        secondDebtId: UUID,
        secondAmount: LedgerMoney,
        onSuccess: () -> Unit,
    ) -> Unit,
    onRepayDebt: (UUID) -> Unit,
) {
    val catalog = family.catalog
    val activeBook = catalog.active.firstOrNull { it.id == bookId }
    val archivedBook = catalog.archived.firstOrNull { it.id == bookId }
    val book = activeBook ?: archivedBook
    val inTrash = catalog.trash.any { it.id == bookId }
    val removed = book == null && inTrash
    val missing = book == null && !inTrash
    val readOnly = book?.archived == true
    var tab by rememberSaveable(bookId) { mutableStateOf(HomeDestination.HOME) }
    val zone = remember { ZoneId.systemDefault() }
    var categoryFlow by rememberSaveable(bookId, stateSaver = CategoryReportFlowSaver) {
        mutableStateOf(initialCategoryReportFlow(bookId, LocalDate.now(zone)))
    }
    var account by rememberSaveable(bookId) { mutableStateOf<UUID?>(null) }
    var category by rememberSaveable(bookId) { mutableStateOf<UUID?>(null) }
    var period by rememberSaveable(bookId) { mutableIntStateOf(0) }
    var days by rememberSaveable(bookId) { mutableIntStateOf(30) }
    var debtCurrency by rememberSaveable(bookId) { mutableStateOf("") }
    var historySearchActive by rememberSaveable(bookId) { mutableStateOf(false) }
    var historySearchQuery by rememberSaveable(bookId) { mutableStateOf("") }
    var historyMode by rememberSaveable(bookId) { mutableStateOf(HistoryView.OPERATIONS) }
    var filtersOpen by rememberSaveable(bookId) { mutableStateOf(false) }
    var filterCount by remember(bookId) { mutableIntStateOf(0) }
    var historyVisit by rememberSaveable(bookId) { mutableIntStateOf(0) }
    var historyGroupTitle by rememberSaveable(bookId) { mutableStateOf<String?>(null) }
    var historyCurrency by rememberSaveable(bookId) { mutableStateOf<String?>(null) }
    var historyInitialDirectionName by rememberSaveable(bookId) { mutableStateOf("") }
    var tabHistory by rememberSaveable(bookId) { mutableStateOf("") }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val list = androidx.compose.runtime.key(bookId, catalog.currency) { rememberLazyListState() }
    val debtsList = androidx.compose.runtime.key(bookId) { rememberLazyListState() }
    val counterpartiesList = androidx.compose.runtime.key(bookId) { rememberLazyListState() }
    val accountsList = androidx.compose.runtime.key(bookId) { rememberLazyListState() }
    val categoriesList = androidx.compose.runtime.key(bookId) { rememberLazyListState() }
    val homeFabScrollState = rememberExpeysiFabScrollState(list)
    val debtsFabScrollState = rememberExpeysiFabScrollState(debtsList)
    val counterpartiesFabScrollState = rememberExpeysiFabScrollState(counterpartiesList)
    val accountsFabScrollState = rememberExpeysiFabScrollState(accountsList)
    val categoriesFabScrollState = rememberExpeysiFabScrollState(categoriesList)
    val fabState = androidx.compose.runtime.key(bookId) { rememberExpeysiFabState() }
    var books by remember { mutableStateOf(false) }
    // Контекстное меню «Долгов»; семейные действия теперь живут в drawer.
    var moreOpen by remember { mutableStateOf(false) }
    if (books) BookPicker(catalog.active, bookId, { books = false }, onOpenBook, onNewBook, onManage)
    val home = tab == HomeDestination.HOME
    var visibility by remember(family.familyId, bookId) { mutableStateOf(readHomeVisibility(bookId)) }
    var homeExpanded by remember(family.familyId, bookId) { mutableStateOf(readHomeExpanded(bookId)) }
    var customizing by rememberSaveable(family.familyId, bookId) { mutableStateOf(false) }
    if (home && customizing && book != null) {
        HomeCustomizationSheet(
            visibility = visibility,
            onChange = {
                visibility = it
                saveHomeVisibility(bookId, it)
            },
            onDismiss = { customizing = false },
        )
    }
    val dataReady = catalog.bookLoaded && catalog.readingBookId == bookId && catalog.dataBook == bookId
    val scope = rememberCoroutineScope()
    fun navigate(
        target: HomeDestination,
        selectedAccount: UUID? = null,
        selectedCategory: UUID? = null,
        selectedHistoryDirection: Direction? = null,
        range: Int = if (target == HomeDestination.COMPARISON) days else 0,
    ) {
        if (target == HomeDestination.BOOKS) {
            onManage()
            return
        }
        account = selectedAccount
        category = selectedCategory
        historyInitialDirectionName = selectedHistoryDirection?.name.orEmpty()
        moreOpen = false
        period = range
        historySearchActive = false
        historySearchQuery = ""
        historyMode = HistoryView.OPERATIONS
        filtersOpen = false
        filterCount = 0
        historyGroupTitle = null
        if (target == HomeDestination.HISTORY) {
            historyVisit++
            historyCurrency = null
        }
        if (target == HomeDestination.HOME) {
            tabHistory = ""
        } else if (target != tab) {
            tabHistory = if (tabHistory.isEmpty()) {
                tab.name
            } else {
                tabHistory + TAB_HISTORY_SEPARATOR + tab.name
            }
        }
        tab = target
    }
    fun goBackTab() {
        val stack = tabHistory.split(TAB_HISTORY_SEPARATOR).filter { it.isNotBlank() }
        val previousName = stack.lastOrNull()
        if (previousName == null) {
            tabHistory = ""
            if (tab != HomeDestination.HOME) tab = HomeDestination.HOME
            return
        }
        tabHistory = stack.dropLast(1).joinToString(TAB_HISTORY_SEPARATOR)
        moreOpen = false
        tab = HomeDestination.entries.firstOrNull { it.name == previousName } ?: HomeDestination.HOME
    }
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val defaultHistoryCurrency = catalog.currency ?: catalog.currencies.firstOrNull().orEmpty()
    val historyCurrencyCode = historyCurrency?.takeIf { it in catalog.currencies } ?: defaultHistoryCurrency
    val historyRoot = tab == HomeDestination.HISTORY && historyGroupTitle == null
    val focus = LocalFocusManager.current
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    fun closeSearch() {
        if (ime.getBottom(density) > 0) {
            focus.clearFocus()
        } else {
            focus.clearFocus()
            historySearchActive = false
            filtersOpen = false
        }
    }
    val transfersCurrencyCode = catalog.currency?.takeIf { it.isNotBlank() }
        ?: catalog.currencies.firstOrNull().orEmpty()
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !home && drawer.isClosed) { goBackTab() }
    BackHandler(
        enabled = tab == HomeDestination.COMPARISON &&
            drawer.isClosed &&
            categoryFlow.mode != CategoryReportMode.REPORT,
    ) {
        categoryFlow = when (categoryFlow.mode) {
            CategoryReportMode.RESULT -> categoryFlow.backFromResult()
            CategoryReportMode.SELECTION -> categoryFlow.exitSelection()
            CategoryReportMode.REPORT -> categoryFlow
        }
    }
    val moreContent: (@Composable () -> Unit)?
    if (historyRoot && moreOpen) {
        moreContent = {
            HistoryViewMenu(historyMode, onDismiss = { moreOpen = false }) {
                moreOpen = false
                historyMode = it
            }
        }
    } else if (!home && tab == HomeDestination.DEBTS && moreOpen) {
        moreContent = {
            DropdownMenu(expanded = true, onDismissRequest = { moreOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.debt_analytics_title)) },
                    onClick = {
                        moreOpen = false
                        onOpenDebtAnalytics()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.debt_history_title)) },
                    onClick = {
                        moreOpen = false
                        onOpenDebtHistory()
                    },
                )
                if (!readOnly) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.debts_offset_action)) },
                        onClick = {
                            moreOpen = false
                            onOffset()
                        },
                    )
                }
            }
        }
    } else {
        moreContent = null
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val errorText = error?.asString()
    val offsetSavedText = stringResource(R.string.debts_offset_saved)
    val homeFabVisible = home && book != null && !readOnly && !busy && catalog.bookLoaded
    val debtsFabVisible = book != null && !readOnly && !busy && dataReady && tab == HomeDestination.DEBTS && catalog.debts.isNotEmpty()
    val counterpartiesFabVisible = book != null && !readOnly && !busy && dataReady && tab == HomeDestination.COUNTERPARTIES && catalog.parties.isNotEmpty()
    val accountsFabVisible = book != null && !readOnly && !busy && tab == HomeDestination.ACCOUNTS && catalog.accounts.isNotEmpty() && dataReady
    val categoriesFabVisible = book != null && !readOnly && !busy && tab == HomeDestination.CATEGORIES && catalog.categories.isNotEmpty() && dataReady
    val fabActions: List<ExpeysiFabAction> = when {
        homeFabVisible -> listOf(
            ExpeysiFabAction(
                id = "new_debt",
                label = stringResource(R.string.debt_new_title),
                icon = Icons.Filled.Handshake,
                accent = ExpeysiFabAccent.Tertiary,
                onClick = onAddDebt,
            ),
            ExpeysiFabAction(
                id = "transfer",
                label = stringResource(R.string.add_mode_transfer),
                icon = Icons.Filled.SwapHoriz,
                accent = ExpeysiFabAccent.Primary,
                onClick = onCreateTransfer,
            ),
            ExpeysiFabAction(
                id = "income",
                label = stringResource(R.string.operation_type_income),
                icon = Icons.Filled.Payments,
                accent = ExpeysiFabAccent.Income,
                onClick = onCreateIncome,
            ),
            ExpeysiFabAction(
                id = "expense",
                label = stringResource(R.string.operation_type_expense),
                icon = Icons.Filled.ReceiptLong,
                accent = ExpeysiFabAccent.Expense,
                onClick = onCreateExpense,
            ),
        )
        debtsFabVisible -> listOf(
            ExpeysiFabAction(
                id = "new_debt",
                label = stringResource(R.string.debts_add),
                icon = Icons.Filled.Add,
                onClick = onAddDebt,
            ),
        )
        counterpartiesFabVisible -> listOf(
            ExpeysiFabAction(
                id = "new_counterparty",
                label = stringResource(R.string.parties_add),
                icon = Icons.Filled.Add,
                onClick = onAddParty,
            ),
        )
        accountsFabVisible -> listOf(
            ExpeysiFabAction(
                id = "new_account",
                label = stringResource(R.string.home_add_account),
                icon = Icons.Filled.Add,
                onClick = onCreateAccount,
            ),
        )
        categoriesFabVisible -> listOf(
            ExpeysiFabAction(
                id = "new_category",
                label = stringResource(R.string.categories_add_cd),
                icon = Icons.Filled.Add,
                onClick = onCreateCategory,
            ),
        )
        else -> emptyList()
    }
    val fabExtendedLabel = when {
        debtsFabVisible -> stringResource(R.string.debts_add)
        counterpartiesFabVisible -> stringResource(R.string.parties_add)
        else -> null
    }
    val fabCollapsedDescription = when {
        homeFabVisible -> stringResource(R.string.home_add_transaction)
        debtsFabVisible -> stringResource(R.string.debts_add)
        counterpartiesFabVisible -> stringResource(R.string.parties_add)
        accountsFabVisible -> stringResource(R.string.home_add_account)
        categoriesFabVisible -> stringResource(R.string.categories_add_cd)
        else -> ""
    }
    val activeFabScrollState = when (tab) {
        HomeDestination.HOME -> homeFabScrollState
        HomeDestination.DEBTS -> debtsFabScrollState
        HomeDestination.COUNTERPARTIES -> counterpartiesFabScrollState
        HomeDestination.ACCOUNTS -> accountsFabScrollState
        HomeDestination.CATEGORIES -> categoriesFabScrollState
        else -> null
    }

    LaunchedEffect(errorText) {
        if (errorText != null) {
            onClearError()
            snackbarScope.launch { snackbarHostState.showSnackbar(errorText) }
        }
    }

    fun closeThen(action: () -> Unit) {
        scope.launch {
            drawer.close()
            action()
        }
    }
    HomeNavigationDrawer(
        drawerState = drawer,
        selected = tab,
        onNavigate = { target -> closeThen { navigate(target) } },
        onInvite = onInvite,
        onLeaveFamily = onLeaveFamily,
        onSignOut = onSignOut,
        familyCode = family.invite.code,
    ) {
        ExpeysiFabHost(
            state = fabState,
            actions = fabActions,
            scrollState = activeFabScrollState.takeIf { fabActions.isNotEmpty() },
            collapsedContentDescription = fabCollapsedDescription,
            extendedLabel = fabExtendedLabel,
            resetKey = bookId to tab,
        ) { backgroundModifier ->
            Scaffold(
                modifier = backgroundModifier,
                topBar = {
                    val topTitle = when {
                        home -> book?.name ?: stringResource(R.string.books_title)
                        tab == HomeDestination.HISTORY && historyGroupTitle != null -> historyGroupTitle.orEmpty()
                        historyRoot -> stringResource(historyMode.title)
                        else -> stringResource(tab.title)
                    }
                    when {
                        tab == HomeDestination.COMPARISON && categoryFlow.mode == CategoryReportMode.SELECTION -> {
                            CategorySelectionTopBar(
                                selectedCount = categoryFlow.selectedCategoryIds.size,
                                onClose = { categoryFlow = categoryFlow.exitSelection() },
                                onReset = { categoryFlow = categoryFlow.clearSelection() },
                            )
                        }
                        tab == HomeDestination.COMPARISON && categoryFlow.mode == CategoryReportMode.RESULT -> {
                            CategoryResultTopBar(onBack = { categoryFlow = categoryFlow.backFromResult() })
                        }
                        else -> BookTopBar(
                            title = topTitle,
                            home = home,
                            titleEmphasis = tab == HomeDestination.HISTORY,
                            onMenu = { scope.launch { drawer.open() } },
                            onBack = { backDispatcher?.onBackPressed() ?: navigate(HomeDestination.HOME) },
                            onBooks = { books = true },
                            onHistory = { navigate(HomeDestination.HISTORY) },
                            onCustomize = if (home && book != null) ({ customizing = true }) else null,
                            onMore = if (historyRoot || (!home && tab == HomeDestination.DEBTS)) ({ moreOpen = true }) else null,
                            moreContent = moreContent,
                            searchActive = tab == HomeDestination.HISTORY && historySearchActive,
                            searchQuery = historySearchQuery,
                            searchCount = filterCount,
                            onTune = {
                                focus.clearFocus()
                                filtersOpen = !filtersOpen
                            },
                            onSearchQueryChange = if (historyMode == HistoryView.OPERATIONS) {
                                { query ->
                                    historySearchQuery = query
                                    if (query.isNotEmpty()) filtersOpen = false
                                }
                            } else {
                                null
                            },
                            onSearchOpen = if (historyRoot && !historySearchActive) {
                                {
                                    historySearchActive = true
                                    filtersOpen = true
                                }
                            } else {
                                null
                            },
                            onSearchClose = if (historyRoot && historySearchActive) ::closeSearch else null,
                            currencyCode = when {
                                catalog.currencies.size <= 1 -> null
                                tab == HomeDestination.TRANSFERS -> transfersCurrencyCode
                                else -> null
                            },
                            currencies = if (
                                catalog.currencies.size > 1 &&
                                tab == HomeDestination.TRANSFERS
                            ) {
                                catalog.currencies
                            } else {
                                emptyList()
                            },
                            onCurrency = { code ->
                                when (tab) {
                                    HomeDestination.TRANSFERS -> {
                                        if (code != transfersCurrencyCode) onCurrency(code)
                                    }
                                    else -> Unit
                                }
                            },
                            onCounterparties = if (!home && tab == HomeDestination.DEBTS && book != null) {
                                { navigate(HomeDestination.COUNTERPARTIES) }
                            } else {
                                null
                            },
                            onSelectCategories = if (
                                tab == HomeDestination.COMPARISON &&
                                dataReady &&
                                catalog.currency != null
                            ) {
                                { categoryFlow = categoryFlow.enterSelection() }
                            } else {
                                null
                            },
                        )
                    }
                },
                // Невидимый резерв сохраняет прежнее положение Snackbar над FAB.
                floatingActionButton = {
                    if (fabActions.isNotEmpty()) Spacer(Modifier.size(56.dp))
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
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = { fadeThrough() },
                            modifier = Modifier.fillMaxSize(),
                            label = "BookReaderDestination",
                        ) { destination ->
                            val active = destination == tab
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (active) {
                                            Modifier
                                        } else {
                                            Modifier.pointerInput(Unit) {
                                                awaitPointerEventScope {
                                                    while (true) {
                                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                }
                                            }
                                        },
                                    ),
                            ) {
                                CompositionLocalProvider(LocalMotionContentActive provides active) {
                                    if (dataReady &&
                                        catalog.currency == null &&
                                        (destination == HomeDestination.ANALYSIS || destination == HomeDestination.COMPARISON)
                                    ) {
                                        AppEmptyState(
                                            illustration = R.drawable.empty_accounts,
                                            title = stringResource(R.string.accounts_empty_title),
                                            body = if (readOnly) null else stringResource(R.string.accounts_empty_body),
                                            actionLabel = stringResource(R.string.account_create_action),
                                            onAction = if (readOnly || busy) null else onCreateAccount,
                                            addAction = true,
                                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                        )
                                    } else {
                                        when (destination) {
                                            HomeDestination.HOME -> if (catalog.bookLoaded && catalog.readingBookId == bookId && catalog.dataBook == bookId) {
                                                BookHome(
                                                    book, catalog, journal, list, days,
                                                    visibility = visibility,
                                                    expanded = homeExpanded,
                                                    onExpandedChange = {
                                                        homeExpanded = it
                                                        saveHomeExpanded(bookId, it)
                                                    },
                                                    onCustomize = { customizing = true },
                                                    onPeriod = { days = it },
                                                    onCurrency = { code ->
                                                        account = null
                                                        category = null
                                                        onCurrency(code)
                                                    },
                                                    selectedDebtCurrency = debtCurrency,
                                                    onDebtCurrency = { debtCurrency = it },
                                                    onDebts = { navigate(HomeDestination.DEBTS) },
                                                    onAccount = { navigate(HomeDestination.HISTORY, selectedAccount = it) },
                                                    onAddAccount = if (readOnly) null else onCreateAccount,
                                                    onSummary = { income ->
                                                        navigate(
                                                            HomeDestination.HISTORY,
                                                            selectedHistoryDirection = if (income) Direction.INCOME else Direction.EXPENSE,
                                                            range = days,
                                                        )
                                                    },
                                                    onAnalysis = { categoryId ->
                                                        if (categoryId == null) {
                                                            navigate(HomeDestination.ANALYSIS, range = days)
                                                        } else {
                                                            navigate(
                                                                HomeDestination.HISTORY,
                                                                selectedCategory = categoryId,
                                                                selectedHistoryDirection = Direction.EXPENSE,
                                                                range = days,
                                                            )
                                                        }
                                                    },
                                                    onHistory = { navigate(HomeDestination.HISTORY) },
                                                    onAdd = if (readOnly || busy || !catalog.bookLoaded) null else ({ fabState.open() }),
                                                    onOperation = onEditOperation,
                                                    onDebt = onOpenDebt,
                                                )
                                            }
                                            HomeDestination.ACCOUNTS -> if (dataReady) {
                                                AccountsTab(
                                                    onCreate = if (readOnly || busy) null else onCreateAccount,
                                                    accounts = catalog.accounts,
                                                    readOnly = readOnly,
                                                    onAccount = { accountId -> navigate(HomeDestination.HISTORY, selectedAccount = accountId) },
                                                    onEdit = onEditAccount,
                                                    onArchive = onArchiveAccount,
                                                    onRestore = onRestoreArchivedAccount,
                                                    onDelete = onDeleteAccount,
                                                    listState = accountsList,
                                                )
                                            }
                                            HomeDestination.CATEGORIES -> if (dataReady) {
                                                CategoriesTab(
                                                    onCreate = if (readOnly || busy) null else onCreateCategory,
                                                    categories = catalog.categories,
                                                    readOnly = readOnly,
                                                    onEdit = onEditCategory,
                                                    onArchive = onArchiveCategory,
                                                    onRestore = onRestoreArchivedCategory,
                                                    onDelete = onDeleteCategory,
                                                    listState = categoriesList,
                                                )
                                            }
                                            HomeDestination.DEBTS -> if (dataReady) {
                                                DebtsScreen(
                                                    onCreate = if (readOnly || busy) null else onAddDebt,
                                                    debts = catalog.debts,
                                                    parties = catalog.parties,
                                                    preferredCurrency = catalog.currency,
                                                    busy = busy,
                                                    readOnly = readOnly,
                                                    onOpenCounterparty = onOpenCounterpartyDebts,
                                                    onRepayDebt = onRepayDebt,
                                                    onOpenGeneralOffset = onOffset,
                                                    onOpenDebtHistory = onOpenDebtHistory,
                                                    onConfirmOffset = { firstId, firstAmount, secondId, secondAmount, onSuccess ->
                                                        onConfirmOffset(firstId, firstAmount, secondId, secondAmount) {
                                                            onSuccess()
                                                            snackbarScope.launch { snackbarHostState.showSnackbar(offsetSavedText) }
                                                        }
                                                    },
                                                    errorText = errorText,
                                                    listState = debtsList,
                                                )
                                            }
                                            HomeDestination.COUNTERPARTIES -> if (dataReady) {
                                                CounterpartiesScreen(
                                                    onCreate = if (readOnly || busy) null else onAddParty,
                                                    parties = catalog.parties,
                                                    debts = catalog.debts,
                                                    preferredCurrency = catalog.currency,
                                                    readOnly = readOnly,
                                                    onOpenCounterparty = onOpenCounterpartyDebts,
                                                    listState = counterpartiesList,
                                                )
                                            }
                                            HomeDestination.ANALYSIS -> {
                                                val currency = catalog.currency
                                                if (dataReady && currency != null) {
                                                    LedgerAnalysisScreen(
                                                        bookId = bookId,
                                                        catalog = catalog,
                                                        load = journal,
                                                        periodDays = period,
                                                        currency = currency,
                                                        onOpenCategory = onOpenCategoryOperations,
                                                        onCurrency = onCurrency,
                                                        onRetry = onRetry,
                                                    )
                                                }
                                            }
                                            HomeDestination.COMPARISON -> {
                                                val currency = catalog.currency
                                                if (dataReady && currency != null) {
                                                    LedgerCategoryReportScreen(
                                                        bookId = bookId,
                                                        catalog = catalog,
                                                        load = journal,
                                                        currency = currency,
                                                        onOpenCategory = onOpenCategoryOperations,
                                                        onEditOperation = if (readOnly) null else onEditOperation,
                                                        onCurrency = onCurrency,
                                                        onRetry = onRetry,
                                                        flow = categoryFlow,
                                                        onFlowChange = { categoryFlow = it },
                                                    )
                                                }
                                            }
                                            HomeDestination.HISTORY -> if (dataReady) {
                                                androidx.compose.runtime.key(historyVisit) {
                                                    HistoryJournalScreen(
                                                        book = bookId,
                                                        catalog = catalog,
                                                        load = journal,
                                                        initialAccountId = account,
                                                        initialPeriodDays = period,
                                                        initialCategoryId = category,
                                                        initialDirection = historyInitialDirectionName
                                                            .takeIf { it.isNotBlank() }
                                                            ?.let { runCatching { Direction.valueOf(it) }.getOrNull() },
                                                        eventDetails = eventDetails,
                                                        edit = onEditOperation,
                                                        openDebt = onOpenDebt,
                                                        searchActive = historySearchActive,
                                                        searchQuery = historySearchQuery,
                                                        onSearchQueryChange = { if (active) historySearchQuery = it },
                                                        onSearchClose = { if (active) closeSearch() },
                                                        mode = historyMode,
                                                        filtersOpen = filtersOpen,
                                                        onCollapse = { if (active) filtersOpen = false },
                                                        onCount = { if (active) filterCount = it },
                                                        currency = historyCurrencyCode,
                                                        defaultCurrency = defaultHistoryCurrency,
                                                        onCurrency = { historyCurrency = it },
                                                        onCreate = when {
                                                            readOnly || busy -> null
                                                            catalog.accounts.isEmpty() -> onCreateAccount
                                                            else -> onCreateExpense
                                                        },
                                                        onGroupTitleChange = { if (active) historyGroupTitle = it },
                                                    )
                                                }
                                            }
                                            HomeDestination.TRANSFERS -> if (dataReady) {
                                                TransfersReportScreen(
                                                    bookId = bookId,
                                                    catalog = catalog,
                                                    load = journal,
                                                    periodDays = period,
                                                    accountId = account,
                                                    currency = catalog.currency,
                                                    onOpen = onEditOperation,
                                                    onEdit = onEditOperation,
                                                    onOpenDebt = onOpenDebt,
                                                    onRetry = onRetry,
                                                )
                                            }
                                            else -> if (dataReady) {
                                                androidx.compose.runtime.key(destination, catalog.currency) {
                                                    JournalScreen(bookId, catalog, journal, destination, account, period, category, eventDetails, onEditOperation, onOpenDebt)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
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
