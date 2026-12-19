package com.tallyra.ledger

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.ThemeMode
import com.tallyra.ledger.ui.screens.*
import com.tallyra.ledger.ui.theme.TallyraTheme

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab("transactions", "Trans.", Icons.Rounded.MenuBook),
    BottomNavTab("stats", "Stats", Icons.Rounded.BarChart),
    BottomNavTab("accounts", "Accounts", Icons.Rounded.AccountBalanceWallet),
    BottomNavTab("more", "More", Icons.Rounded.MoreHoriz)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        val container = (application as TallyraApplication).container
        setContent {
            val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
            val isLight = prefs.themeMode == ThemeMode.LIGHT
            val view = LocalView.current
            LaunchedEffect(isLight) {
                val barStyle = if (isLight) {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = isLight
                controller.isAppearanceLightNavigationBars = isLight
            }
            TallyraTheme(themeMode = prefs.themeMode, colorPalette = prefs.colorPalette) {
                TallyraAppRoot(container)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Foreground-only check for due SIP investments & recurring bills (no background service)
        (application as TallyraApplication).container.runForegroundRecurringCheck(forceIgnoreCadence = false)
    }
}

@Composable
private fun TallyraAppRoot(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(tab.route) {
                                        popUpTo("transactions") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "transactions",
            modifier = Modifier.padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else androidx.compose.ui.unit.Dp(0f))
        ) {
            composable("transactions") {
                TransactionsScreen(
                    container = container,
                    onAddTransaction = { date ->
                        val dateArg = date?.toString().orEmpty()
                        navController.navigate("transaction_editor?txUid=&date=$dateArg")
                    },
                    onEditTransaction = { uid ->
                        navController.navigate("transaction_editor?txUid=$uid&date=")
                    },
                    onNavigateBudgets = { navController.navigate("budgets") },
                    onNavigateRecurring = { navController.navigate("recurring_rules") }
                )
            }
            composable("stats") {
                StatsScreen(container = container)
            }
            composable("accounts") {
                AccountsScreen(
                    container = container,
                    onOpenTotalStats = { navController.navigate("total_stats") },
                    onOpenManageAccounts = { navController.navigate("accounts_manage") }
                )
            }
            composable("more") {
                MoreScreen(
                    container = container,
                    onOpenConfiguration = { navController.navigate("configuration") },
                    onOpenAccounts = { navController.navigate("accounts_manage") },
                    onOpenRecurring = { navController.navigate("recurring_rules") },
                    onOpenSavingsGoals = { navController.navigate("savings_goals") },
                    onOpenLlmExport = { navController.navigate("llm_export") },
                    onOpenBackup = { navController.navigate("backup") },
                    onOpenBudgets = { navController.navigate("budgets") },
                    onOpenTags = { navController.navigate("tags") }
                )
            }
            composable(
                route = "transaction_editor?txUid={txUid}&date={date}",
                arguments = listOf(
                    navArgument("txUid") { type = NavType.StringType; defaultValue = "" },
                    navArgument("date") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val txUid = entry.arguments?.getString("txUid").orEmpty().ifBlank { null }
                val date = entry.arguments?.getString("date").orEmpty().ifBlank { null }
                TransactionEditorScreen(
                    container = container,
                    existingTxUid = txUid,
                    initialDateIso = date,
                    onDone = { navController.popBackStack() }
                )
            }
            composable("total_stats") {
                TotalStatsScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("accounts_manage") {
                AccountManageScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("configuration") {
                ConfigurationScreen(
                    container = container,
                    onBack = { navController.popBackStack() },
                    onOpenCategories = { t -> navController.navigate("categories/$t") },
                    onOpenBudgets = { navController.navigate("budgets") },
                    onOpenTags = { navController.navigate("tags") },
                    onOpenRepeats = { navController.navigate("repeats") }
                )
            }
            composable(
                route = "categories/{type}",
                arguments = listOf(navArgument("type") { type = NavType.IntType })
            ) { entry ->
                val type = entry.arguments?.getInt("type") ?: 1
                CategorySettingsScreen(container = container, categoryType = type, onBack = { navController.popBackStack() })
            }
            composable("budgets") {
                BudgetSettingsScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("tags") {
                TagSettingsScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("repeats") {
                RepeatTemplatesScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("backup") {
                BackupScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("recurring_rules") {
                RecurringRulesScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("savings_goals") {
                SavingsGoalsScreen(container = container, onBack = { navController.popBackStack() })
            }
            composable("llm_export") {
                LlmExportScreen(container = container, onBack = { navController.popBackStack() })
            }
        }
    }
}
