package com.ledgerly.app.ui.approot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ledgerly.app.R
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.ledgerly.app.ui.components.LocalNavAnimatedScope
import com.ledgerly.app.ui.components.LocalSharedScope
import com.ledgerly.app.ui.screens.detail.TransactionDetailScreen
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.ui.components.FloatingTabBar
import com.ledgerly.app.ui.components.TabItem
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.screens.add.AddTransactionSheet
import com.ledgerly.app.ui.screens.budgets.BudgetsScreen
import com.ledgerly.app.ui.screens.history.HistoryScreen
import com.ledgerly.app.ui.screens.home.DashboardScreen
import com.ledgerly.app.ui.screens.onboarding.OnboardingScreen
import com.ledgerly.app.ui.screens.settings.SettingsScreen
import com.ledgerly.app.ui.screens.stats.StatsScreen
import kotlinx.coroutines.launch

@Composable
private fun rememberTabs(): List<TabItem> {
    val home = stringResource(R.string.app_tab_home)
    val activity = stringResource(R.string.app_tab_activity)
    val budgets = stringResource(R.string.app_tab_budgets)
    val insights = stringResource(R.string.app_tab_insights)
    return remember(home, activity, budgets, insights) {
        listOf(
            TabItem("home", home, R.drawable.ph_house_regular, R.drawable.ph_house_fill),
            TabItem("history?cat={cat}", activity, R.drawable.ph_receipt_regular, R.drawable.ph_receipt_fill),
            TabItem("budgets", budgets, R.drawable.ph_piggy_bank_regular, R.drawable.ph_piggy_bank_fill),
            TabItem("stats", insights, R.drawable.ph_chart_donut_regular, R.drawable.ph_chart_donut_fill),
        )
    }
}

@Composable
fun LedgerlyAppRoot(
    vm: LedgerViewModel,
    darkTheme: Boolean,
    updateReady: Boolean = false,
    onRestartForUpdate: () -> Unit = {},
) {
    val current by vm.ledger.collectAsStateWithLifecycle()
    val usedBefore by vm.usedBefore.collectAsStateWithLifecycle()

    if (current == null) {
        OnboardingScreen(vm = vm, showIntro = !usedBefore, darkTheme = darkTheme)
    } else {
        MainScaffold(vm = vm, darkTheme = darkTheme, updateReady = updateReady, onRestartForUpdate = onRestartForUpdate)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MainScaffold(
    vm: LedgerViewModel,
    darkTheme: Boolean,
    updateReady: Boolean = false,
    onRestartForUpdate: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val tabs = rememberTabs()
    val updateReadyMsg = stringResource(R.string.app_update_ready)
    val restartLabel = stringResource(R.string.app_update_restart)
    val txUpdatedMsg = stringResource(R.string.app_transaction_updated)
    val txAddedMsg = stringResource(R.string.app_transaction_added)
    val txDeletedMsg = stringResource(R.string.common_transaction_deleted)
    val undoLabel = stringResource(R.string.common_undo)
    val savedAddNextMsg = stringResource(R.string.app_saved_add_next)

    var sheetEditTx by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    val pendingAdd by vm.pendingAdd.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(pendingAdd) {
        if (pendingAdd) {
            sheetEditTx = null
            showAddSheet = true
            vm.pendingAdd.value = false
        }
    }
    val pendingPro by vm.pendingPro.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(pendingPro) {
        if (pendingPro) {
            vm.pendingPro.value = false
            navController.navigate("pro") { launchSingleTop = true }
        }
    }

    // A Play update finished downloading: offer the restart quietly; it stays until acted on or
    // closed. Its own host, so the everyday "Transaction added" snackbars don't queue behind it.
    val updateHostState = remember { SnackbarHostState() }
    androidx.compose.runtime.LaunchedEffect(updateReady) {
        if (updateReady) {
            val result = updateHostState.showSnackbar(
                message = updateReadyMsg,
                actionLabel = restartLabel,
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
            if (result == SnackbarResult.ActionPerformed) onRestartForUpdate()
        }
    }

    fun openEditor(tx: TransactionWithCategory?) {
        sheetEditTx = tx
        showAddSheet = true
    }

    fun notifySaved() {
        scope.launch {
            snackbarHostState.showSnackbar(
                if (sheetEditTx != null) txUpdatedMsg else txAddedMsg,
            )
        }
    }

    fun snack(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onAction?.invoke()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute !in setOf("settings", "accounts", "recurring", "debts", "goals", "pro") && currentRoute?.startsWith("tx/") != true) {
                FloatingTabBar(
                    tabs = tabs,
                    currentRoute = currentRoute,
                    onSelect = { tab ->
                        navController.navigate(tab.route.substringBefore("?")) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onAdd = { openEditor(null) },
                )
            }
        },
        snackbarHost = {
            Column {
                SnackbarHost(updateHostState)
                SnackbarHost(snackbarHostState)
            }
        },
    ) { padding ->
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedScope provides this) {
                NavHost(
                    navController = navController,
                    startDestination = "home",
                    modifier = Modifier.padding(padding),
                ) {
                    composable("home") {
                        CompositionLocalProvider(LocalNavAnimatedScope provides this) {
                            DashboardScreen(
                                vm = vm,
                                darkTheme = darkTheme,
                                onAdd = { openEditor(null) },
                                onEdit = { navController.navigate("tx/${it.transaction.id}") },
                                onNavigate = { route -> navController.navigate(route) },
                            )
                        }
                    }
                    composable(
                        "history?cat={cat}",
                        arguments = listOf(navArgument("cat") { type = NavType.LongType; defaultValue = -1L }),
                    ) { entry ->
                        CompositionLocalProvider(LocalNavAnimatedScope provides this) {
                            HistoryScreen(
                                vm = vm,
                                darkTheme = darkTheme,
                                onAdd = { openEditor(null) },
                                onEdit = { openEditor(it) },
                                onOpen = { navController.navigate("tx/${it.transaction.id}") },
                                snack = { message, label, action -> snack(message, label, action) },
                                initialCategoryId = entry.arguments?.getLong("cat")?.takeIf { it > 0 },
                            )
                        }
                    }
                    composable("stats") {
                        StatsScreen(vm = vm, darkTheme = darkTheme, onOpenCategory = { navController.navigate("history?cat=$it") })
                    }
                    composable("budgets") {
                        BudgetsScreen(vm = vm, darkTheme = darkTheme)
                    }
                    composable("settings") {
                        SettingsScreen(vm = vm, darkTheme = darkTheme, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
                    }
                    composable("accounts") {
                        com.ledgerly.app.ui.screens.accounts.AccountsScreen(vm = vm, onBack = { navController.popBackStack() }, snack = { m, l, a -> snack(m, l, a) })
                    }
                    composable("debts") {
                        com.ledgerly.app.ui.screens.debts.DebtsScreen(vm = vm, onBack = { navController.popBackStack() })
                    }
                    composable("goals") {
                        com.ledgerly.app.ui.screens.goals.GoalsScreen(vm = vm, onBack = { navController.popBackStack() })
                    }
                    composable("pro") {
                        com.ledgerly.app.ui.screens.pro.ProScreen(vm = vm, onBack = { navController.popBackStack() })
                    }
                    composable("recurring") {
                        com.ledgerly.app.ui.screens.recurring.RecurringScreen(vm = vm, onBack = { navController.popBackStack() })
                    }
                    composable(
                        "tx/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType }),
                    ) { entry ->
                        CompositionLocalProvider(LocalNavAnimatedScope provides this) {
                            TransactionDetailScreen(
                                vm = vm,
                                txId = entry.arguments?.getLong("id") ?: 0L,
                                onBack = { navController.popBackStack() },
                                onEdit = { openEditor(it) },
                                snack = { message, label, action -> snack(message, label, action) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddTransactionSheet(
            vm = vm,
            darkTheme = darkTheme,
            editing = sheetEditTx,
            onDismiss = { showAddSheet = false },
            onSaved = { notifySaved() },
            onDeleted = { deleted -> snack(txDeletedMsg, undoLabel) { vm.restoreTransaction(deleted.transaction) } },
            onSavedAnother = { snack(savedAddNextMsg) },
        )
    }
}