package com.expeysi.app

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.accounts.AccountsScreen
import com.expeysi.app.ui.accounts.EditAccountScreen
import com.expeysi.app.ui.add.AddTransactionScreen
import com.expeysi.app.ui.analysis.AnalysisScreen
import com.expeysi.app.ui.auth.AuthScreen
import com.expeysi.app.ui.balances.EditBalanceScreen
import com.expeysi.app.ui.categories.CategoriesScreen
import com.expeysi.app.ui.categories.EditCategoryScreen
import com.expeysi.app.ui.categoryoperations.CategoryOperationsScreen
import com.expeysi.app.ui.categoryreport.CategoryReportScreen
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.debts.CounterpartyIconStore
import com.expeysi.app.ui.debts.CounterpartyScreen
import com.expeysi.app.ui.debts.DEBTS_PICKED_COUNTERPARTY_ID
import com.expeysi.app.ui.debts.DebtAdjustmentScreen
import com.expeysi.app.ui.debts.DebtDirection
import com.expeysi.app.ui.debts.DebtOperationScreen
import com.expeysi.app.ui.debts.DebtOperationViewModel
import com.expeysi.app.ui.debts.DebtsHostUndoViewModel
import com.expeysi.app.ui.debts.DebtsScreen
import com.expeysi.app.ui.debts.DebtsUndoSnackbarEffect
import com.expeysi.app.ui.debts.DebtsUndoSnackbarHost
import com.expeysi.app.ui.debts.EditCounterpartyScreen
import com.expeysi.app.ui.debts.LocalCounterpartyIconStore
import com.expeysi.app.ui.export.ExportScreen
import com.expeysi.app.ui.family.FamilyScreen
import com.expeysi.app.ui.family.InviteScreen
import com.expeysi.app.ui.history.HistoryScreen
import com.expeysi.app.ui.home.HomeNavigationDrawer
import com.expeysi.app.ui.home.HomeScreen
import com.expeysi.app.ui.home.HomeViewModel
import com.expeysi.app.ui.home.ImportBalancesScreen
import com.expeysi.app.ui.theme.ExpeysiTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var counterpartyIconStore: CounterpartyIconStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // expeysi://join?code=КОД — предзаполняем поле кода на экране онбординга;
        // отправка только вручную. Открывается и через сканирование QR-кода.
        val deepLinkCode = intent?.data
            ?.takeIf { it.scheme == "expeysi" && it.host == "join" }
            ?.getQueryParameter("code")
        setContent {
            ExpeysiTheme {
                CompositionLocalProvider(
                    LocalCounterpartyIconStore provides counterpartyIconStore,
                ) {
                    val sessionViewModel: SessionViewModel = hiltViewModel()
                    val isSignedIn by sessionViewModel.isSignedIn.collectAsStateWithLifecycle()
                    val familyId by sessionViewModel.familyId.collectAsStateWithLifecycle()
                    when {
                        !isSignedIn -> AuthScreen()
                        familyId == null -> FamilyScreen(initialCode = deepLinkCode)
                        else -> AppNavigation()
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavigation() {
    val navController = rememberNavController()
    val homeViewModel: HomeViewModel = hiltViewModel()
    // Снекбар хоста: отмены форм, открытых не с экрана контрагента.
    val hostUndoViewModel: DebtsHostUndoViewModel = hiltViewModel()
    val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val importState by homeViewModel.importState.collectAsStateWithLifecycle()
    val importBalancesState by homeViewModel.importBalancesState.collectAsStateWithLifecycle()
    val leaveState by homeViewModel.leaveState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        homeViewModel.importBudget(uri?.let(context.contentResolver::openInputStream))
    }

    fun navigateBack() {
        if (navController.previousBackStackEntry != null) navController.popBackStack()
    }

    LaunchedEffect(importState.message) {
        importState.message?.let {
            Toast.makeText(context, it.asString(context), Toast.LENGTH_LONG).show()
            homeViewModel.consumeImportMessage()
        }
    }
    LaunchedEffect(leaveState.failed) {
        if (leaveState.failed) {
            Toast.makeText(context, R.string.family_leave_error, Toast.LENGTH_LONG).show()
            homeViewModel.consumeLeaveFamilyError()
        }
    }
    if (importBalancesState.visible) {
        ImportBalancesScreen(
            state = importBalancesState,
            onConfirm = homeViewModel::confirmImportBalances,
            onDismiss = homeViewModel::dismissImportBalances,
        )
    }

    HomeNavigationDrawer(
        drawerState = drawerState,
        importing = importState.inProgress,
        leavingFamily = leaveState.inProgress,
        onHomeClick = {
            scope.launch {
                drawerState.close()
                navController.popBackStack("home", inclusive = false)
            }
        },
        onAnalysisClick = {
            scope.launch {
                drawerState.close()
                navController.navigate("analysis")
            }
        },
        onCategoryComparisonClick = {
            scope.launch {
                drawerState.close()
                navController.navigate("category-report")
            }
        },
        onExpensesReportClick = {
            scope.launch {
                drawerState.close()
                // Как клик по карточке сводки: детализация за период выбранного баланса.
                // Без баланса перехода нет — карточка в этом случае тоже ничего не делает.
                homeUiState.selectedBalance?.let { balance ->
                    navController.navigate(
                        "history/balance/${balance.id}?type=${TxType.EXPENSE.wire}&days=${homeUiState.periodDays}",
                    )
                }
            }
        },
        onIncomesReportClick = {
            scope.launch {
                drawerState.close()
                homeUiState.selectedBalance?.let { balance ->
                    navController.navigate(
                        "history/balance/${balance.id}?type=${TxType.INCOME.wire}&days=${homeUiState.periodDays}",
                    )
                }
            }
        },
        onTransfersReportClick = {
            scope.launch {
                drawerState.close()
                homeUiState.selectedBalance?.let { balance ->
                    navController.navigate(
                        "history/balance/${balance.id}?type=transfer&days=${homeUiState.periodDays}",
                    )
                }
            }
        },
        onImportClick = {
            scope.launch {
                drawerState.close()
                importLauncher.launch(
                    arrayOf("text/*", "text/comma-separated-values", "application/octet-stream"),
                )
            }
        },
        onExportClick = {
            scope.launch {
                drawerState.close()
                navController.navigate("data-export")
            }
        },
        onCategoriesClick = {
            scope.launch {
                drawerState.close()
                navController.navigate("categories")
            }
        },
        onAccountsClick = {
            scope.launch {
                drawerState.close()
                navController.navigate("accounts")
            }
        },
        onDebtsClick = {
            scope.launch {
                drawerState.close()
                navController.navigate("debts")
            }
        },
        onInviteClick = {
            scope.launch {
                drawerState.close()
                navController.navigate("family-invite")
            }
        },
        onLeaveFamilyClick = homeViewModel::leaveFamily,
        familyCode = homeUiState.familyId,
    ) {
        NavHost(
            navController = navController,
            startDestination = "home",
            enterTransition = { slideInHorizontally(animationSpec = tween(300)) { it } },
            exitTransition = { slideOutHorizontally(animationSpec = tween(300)) { -it } },
            popEnterTransition = { slideInHorizontally(animationSpec = tween(300)) { -it } },
            popExitTransition = { slideOutHorizontally(animationSpec = tween(300)) { it } },
        ) {
            composable("home") {
                HomeScreen(
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onAddClick = { navController.navigate("add") },
                    onDebtsClick = { navController.navigate("debts") },
                    onItemClick = { id, isDebt ->
                        // Долговая запись открывается единой формой долгов:
                        // обычный редактор не знает долговых типов.
                        if (isDebt) {
                            navController.navigate("debts/operation/edit/$id")
                        } else {
                            navController.navigate("edit/$id")
                        }
                    },
                    onAddBalanceClick = { navController.navigate("balances/add") },
                    onEditBalanceClick = { id -> navController.navigate("balances/edit/$id") },
                    onBalanceHistoryClick = { id -> navController.navigate("history/balance/$id") },
                    onAccountHistoryClick = { id -> navController.navigate("history/account/$id") },
                    onAddAccountClick = { balanceId ->
                        if (balanceId == null) {
                            navController.navigate("accounts/add")
                        } else {
                            navController.navigate("accounts/add?balanceId=$balanceId")
                        }
                    },
                    onSummaryClick = { id, type, days ->
                        navController.navigate("history/balance/$id?type=${type.wire}&days=$days")
                    },
                    onAnalysisClick = { days -> navController.navigate("analysis?days=$days") },
                    viewModel = homeViewModel,
                )
            }
            composable("category-report") {
                CategoryReportScreen(
                    onBack = { navigateBack() },
                    onItemClick = { id -> navController.navigate("edit/$id") },
                )
            }
            composable(
                route = "analysis?days={days}",
                arguments = listOf(
                    navArgument("days") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                ),
            ) {
                AnalysisScreen(
                    onBack = { navigateBack() },
                    onOpenCategory = { request ->
                        val accounts = request.accountIds
                            ?.joinToString(",")
                            ?.takeIf { it.isNotEmpty() }
                            ?.let(Uri::encode)
                            .orEmpty()
                        val start = request.startMillis?.toString().orEmpty()
                        val end = request.endMillisExclusive?.toString().orEmpty()
                        navController.navigate(
                            "analysis/category/${Uri.encode(request.categoryId)}" +
                                "?type=${request.type.wire}&start=$start&end=$end" +
                                "&label=${Uri.encode(request.periodLabel)}" +
                                "&balance=${Uri.encode(request.balanceId.orEmpty())}" +
                                "&accounts=${Uri.encode(accounts)}",
                        )
                    },
                    // Контрагент из долгового отчёта открывается экраном деталей,
                    // как из списка долгов.
                    onOpenPerson = { id -> navController.navigate("debts/counterparty/$id") },
                )
            }
            composable(
                route = "analysis/category/{categoryId}?type={type}&start={start}&end={end}&label={label}&balance={balance}&accounts={accounts}",
                arguments = listOf(
                    navArgument("categoryId") { type = NavType.StringType },
                    navArgument("type") {
                        type = NavType.StringType
                        defaultValue = "expense"
                    },
                    navArgument("start") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("end") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("label") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("balance") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("accounts") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                CategoryOperationsScreen(
                    onBack = { navigateBack() },
                    onItemClick = { id -> navController.navigate("edit/$id") },
                    onWriteOffClick = { id -> navController.navigate("debts/adjustment/edit/$id") },
                )
            }
            composable("data-export") {
                ExportScreen(onBack = { navigateBack() })
            }
            composable("debts") {
                DebtsScreen(
                    onBack = { navigateBack() },
                    onCounterpartyClick = { id -> navController.navigate("debts/counterparty/$id") },
                    onEditCounterpartyClick = { id -> navController.navigate("counterparties/edit/$id") },
                    // Направление из кругового speed dial: «Дать» — OUT, «Взять» — IN.
                    onAddOperationClick = { lend ->
                        val direction = if (lend) DebtDirection.OUT.wire else DebtDirection.IN.wire
                        navController.navigate("debts/operation/add?direction=$direction")
                    },
                )
            }
            composable(
                route = "debts/counterparty/{counterpartyId}",
                arguments = listOf(navArgument("counterpartyId") { type = NavType.StringType }),
            ) { entry ->
                val counterpartyId = entry.arguments?.getString("counterpartyId").orEmpty()
                CounterpartyScreen(
                    onBack = { navigateBack() },
                    onEditClick = { id -> navController.navigate("counterparties/edit/$id") },
                    onOperationClick = { id -> navController.navigate("debts/operation/edit/$id") },
                    onAdjustmentClick = { id -> navController.navigate("debts/adjustment/edit/$id") },
                    onLendClick = { lend ->
                        navController.navigate(
                            "debts/operation/add?counterpartyId=$counterpartyId&" +
                                "direction=${if (lend) DebtDirection.OUT.wire else DebtDirection.IN.wire}",
                        )
                    },
                    onRepayClick = { direction, currency, amount, targetId ->
                        navController.navigate(
                            "debts/operation/add?counterpartyId=$counterpartyId&" +
                                "direction=${direction.wire}&currency=$currency&amount=$amount" +
                                "&targetId=$targetId",
                        ) {
                            // Один экран погашения за раз: даже если навигация
                            // сработает повторно до первой рекомпозиции,
                            // второй записи «debts/operation/add» в стеке не
                            // будет — защитный launchSingleTop.
                            launchSingleTop = true
                        }
                    },
                    // Отмена погашения карточки: существующий маршрут правки
                    // этой записи с одноразовым флагом — подтверждение
                    // удаления открыто сразу, удаление сам флаг не делает.
                    onCancelRepaymentClick = { id ->
                        navController.navigate("debts/operation/edit/$id?confirmDelete=true")
                    },
                    onWriteOffClick = { currency, remaining ->
                        navController.navigate(
                            "debts/adjustment/add?counterpartyId=$counterpartyId&" +
                                "kind=write_off&currency=$currency&remaining=$remaining",
                        )
                    },
                    onOpeningBalanceClick = {
                        navController.navigate(
                            "debts/adjustment/add?counterpartyId=$counterpartyId&kind=opening_balance",
                        )
                    },
                )
            }
            composable("counterparties/add") {
                EditCounterpartyScreen(
                    onClose = { navigateBack() },
                    // Свежесозданный контрагент возвращается в форму долговой
                    // операции: без подстановки кнопку сохранения не включить.
                    onSaved = { id ->
                        navController.previousBackStackEntry?.savedStateHandle
                            ?.set(DEBTS_PICKED_COUNTERPARTY_ID, id)
                    },
                )
            }
            composable(
                route = "counterparties/edit/{counterpartyId}",
                arguments = listOf(navArgument("counterpartyId") { type = NavType.StringType }),
            ) {
                EditCounterpartyScreen(onClose = { navigateBack() })
            }
            composable(
                route = "debts/operation/add?counterpartyId={counterpartyId}&direction={direction}" +
                    "&currency={currency}&amount={amount}&targetId={targetId}",
                arguments = listOf(
                    navArgument("counterpartyId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("direction") {
                        type = NavType.StringType
                        defaultValue = DebtDirection.OUT.wire
                    },
                    navArgument("currency") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("amount") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("targetId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                // Свежесозданный контрагент возвращается на savedStateHandle
                // ЗАПИСИ: у ViewModel отдельный handle, и set() записи до него
                // не доходит. Результат читаем по записи и подставляем в форму;
                // ключ одноразовый — пересоздание VM не переигрывает подстановку
                // поверх ручного выбора.
                val formViewModel = hiltViewModel<DebtOperationViewModel>(entry)
                val pickedCounterpartyId by entry.savedStateHandle
                    .getStateFlow(DEBTS_PICKED_COUNTERPARTY_ID, "")
                    .collectAsStateWithLifecycle()
                LaunchedEffect(pickedCounterpartyId) {
                    if (pickedCounterpartyId.isNotEmpty()) {
                        formViewModel.onCounterpartySelect(pickedCounterpartyId)
                        entry.savedStateHandle[DEBTS_PICKED_COUNTERPARTY_ID] = ""
                    }
                }
                DebtOperationScreen(
                    onClose = { navigateBack() },
                    onCreateCounterpartyClick = { navController.navigate("counterparties/add") },
                )
            }
            composable(
                route = "debts/operation/edit/{transactionId}?confirmDelete={confirmDelete}",
                arguments = listOf(
                    navArgument("transactionId") { type = NavType.StringType },
                    // Одноразовый заход со ссылки «Отменить погашение»:
                    // подтверждение удаления открыто сразу; потребляет его
                    // сама форма — повторного показа на возврате нет.
                    navArgument("confirmDelete") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                DebtOperationScreen(
                    onClose = { navigateBack() },
                    onCreateCounterpartyClick = { navController.navigate("counterparties/add") },
                )
            }
            composable(
                route = "debts/adjustment/add?counterpartyId={counterpartyId}&kind={kind}" +
                    "&currency={currency}&remaining={remaining}",
                arguments = listOf(
                    navArgument("counterpartyId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("kind") {
                        type = NavType.StringType
                        defaultValue = "opening_balance"
                    },
                    navArgument("currency") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("remaining") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) {
                DebtAdjustmentScreen(onClose = { navigateBack() })
            }
            composable(
                route = "debts/adjustment/edit/{adjustmentId}",
                arguments = listOf(navArgument("adjustmentId") { type = NavType.StringType }),
            ) {
                DebtAdjustmentScreen(onClose = { navigateBack() })
            }
            composable("family-invite") {
                InviteScreen(
                    onBack = { navigateBack() },
                    familyCode = homeUiState.familyId.orEmpty(),
                )
            }
            composable(
                route = "add?type={type}",
                arguments = listOf(
                    navArgument("type") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                AddTransactionScreen(
                    onClose = { navigateBack() },
                    onAddCategoryClick = { type -> navController.navigate("categories/add?type=${type.wire}") },
                )
            }
            composable(
                route = "edit/{transactionId}",
                arguments = listOf(navArgument("transactionId") { type = NavType.StringType }),
            ) {
                AddTransactionScreen(
                    onClose = { navigateBack() },
                    onAddCategoryClick = { type -> navController.navigate("categories/add?type=${type.wire}") },
                )
            }
            composable("accounts") {
                AccountsScreen(
                    onBack = { navigateBack() },
                    onAddClick = { navController.navigate("accounts/add") },
                    onItemClick = { id -> navController.navigate("accounts/edit/$id") },
                )
            }
            composable(
                route = "accounts/add?balanceId={balanceId}",
                arguments = listOf(
                    navArgument("balanceId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                EditAccountScreen(onClose = { navigateBack() })
            }
            composable(
                route = "accounts/edit/{accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.StringType }),
            ) {
                EditAccountScreen(onClose = { navigateBack() })
            }
            composable("categories") {
                CategoriesScreen(
                    onBack = { navigateBack() },
                    onAddClick = { navController.navigate("categories/add") },
                    onItemClick = { id -> navController.navigate("categories/edit/$id") },
                )
            }
            composable(
                route = "categories/add?type={type}",
                arguments = listOf(
                    navArgument("type") {
                        type = NavType.StringType
                        defaultValue = "expense"
                    },
                ),
            ) {
                EditCategoryScreen(onClose = { navigateBack() })
            }
            composable(
                route = "categories/edit/{categoryId}",
                arguments = listOf(navArgument("categoryId") { type = NavType.StringType }),
            ) {
                EditCategoryScreen(onClose = { navigateBack() })
            }
            composable("balances/add") {
                EditBalanceScreen(onClose = { navigateBack() })
            }
            composable(
                route = "history/balance/{balanceId}?type={type}&days={days}",
                arguments = listOf(
                    navArgument("balanceId") { type = NavType.StringType },
                    navArgument("type") {
                        type = NavType.StringType
                        nullable = true
                    },
                    navArgument("days") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                ),
            ) {
                HistoryScreen(
                    onBack = { navigateBack() },
                    onAddClick = { type ->
                        if (type == null) {
                            navController.navigate("add")
                        } else {
                            navController.navigate("add?type=${type.wire}")
                        }
                    },
                    onItemClick = { id, isDebt ->
                        if (isDebt) navController.navigate("debts/operation/edit/$id") else navController.navigate("edit/$id")
                    },
                )
            }
            composable(
                route = "history/account/{accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.StringType }),
            ) {
                HistoryScreen(
                    onBack = { navigateBack() },
                    onAddClick = { type ->
                        if (type == null) {
                            navController.navigate("add")
                        } else {
                            navController.navigate("add?type=${type.wire}")
                        }
                    },
                    onItemClick = { id, isDebt ->
                        if (isDebt) navController.navigate("debts/operation/edit/$id") else navController.navigate("edit/$id")
                    },
                    onEditAccountClick = { id -> navController.navigate("accounts/edit/$id") },
                )
            }
            composable(
                route = "balances/edit/{balanceId}",
                arguments = listOf(navArgument("balanceId") { type = NavType.StringType }),
            ) {
                EditBalanceScreen(onClose = { navigateBack() })
            }
        }
        DebtsHostUndoSnackbar(navController, hostUndoViewModel)
    }
}

/**
 * Единый снекбар хоста: отмены долговых форм, открытых не с экрана
 * контрагента (со списка долгов, истории, отчёта), показывает этот хост
 * поверх видимого экрана. Событие ждёт в [DebtsUndoHub.hostResult], пока
 * не будет показано или отменено; применяется один раз — тем же строгим
 * применителем, что и на экране контрагента, через тот же общий эффект
 * [DebtsUndoSnackbarEffect]: тайм-аут с авто-скрытием и кнопка «Отменить»
 * — как на экране контрагента, и единой версткой [DebtsUndoSnackbarHost].
 * Пустой хост невидим и касания не перехватывает: наложение ни на чей
 * экран не влияет.
 *
 * Оверлей наложен на текущий экран с его нижним конечным FAB: там, где
 * FAB есть ([screenWithBottomEndFab]), плашка хоста резервирует под него
 * 80dp над навбаром — встаёт над FAB, не накрывая кнопку. Инсет навбара
 * остаётся ровно один — внутри [DebtsUndoSnackbarHost]; запас — обычный
 * паддинг, инсет не дублирует. Сама плашка — карточка с полями 16dp,
 * версткой единой с экраном контрагента — тоже внутри [DebtsUndoSnackbarHost].
 */
@Composable
private fun DebtsHostUndoSnackbar(
    navController: NavHostController,
    viewModel: DebtsHostUndoViewModel,
) {
    val debtEvent by viewModel.debtEvent.collectAsStateWithLifecycle()
    val currencySymbols by viewModel.currencySymbols.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    DebtsUndoSnackbarEffect(
        debtEvent = debtEvent,
        snackbarHostState = snackbarHostState,
        currencySymbols = currencySymbols,
        onUndo = viewModel::undoDebtEvent,
        onConsume = viewModel::consumeDebtEvent,
    )

    // Паттерн маршрута (с плейсхолдерами), а не адрес с аргументами.
    val route = navController.currentBackStackEntryAsState().value?.destination?.route
    val fabUnderneath = screenWithBottomEndFab(route)

    Box(modifier = Modifier.fillMaxSize()) {
        DebtsUndoSnackbarHost(
            snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(
                    if (fabUnderneath) {
                        Modifier.padding(bottom = FabReservedSpace)
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/** Резерв плашки хоста под нижний FAB: FAB 56dp + отступ 16dp + 8dp запас. */
private val FabReservedSpace = 80.dp

/** Маршруты списков без аргументов, где нижний конечный FAB есть всегда. */
private val EndFabRoutes = setOf("home", "debts", "accounts", "categories")

/**
 * Под каким маршрутом оверлей хоста должен подняться над нижним конечным
 * FAB: списки долгов, главная, история и счета, категории, экран
 * контрагента. Остальное (формы, отчёты, экспорт) — без FAB: резерв не
 * нужен, плашка встаёт вплотную к навбару.
 */
private fun screenWithBottomEndFab(route: String?): Boolean = when {
    route == null -> false
    route in EndFabRoutes -> true
    route.startsWith("history/") -> true
    route.startsWith("debts/counterparty/") -> true
    else -> false
}
