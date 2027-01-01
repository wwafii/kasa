package dev.wafiul.kasa.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.wafiul.kasa.ui.accounts.AccountsScreen
import dev.wafiul.kasa.ui.dashboard.DashboardScreen
import dev.wafiul.kasa.ui.debt.DebtScreen
import dev.wafiul.kasa.ui.inbox.InboxScreen
import dev.wafiul.kasa.ui.onboarding.OnboardingScreen
import dev.wafiul.kasa.ui.budget.BudgetScreen
import dev.wafiul.kasa.ui.settings.SettingsScreen
import dev.wafiul.kasa.ui.transactions.TransactionsScreen

object KasaDestinations {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val INBOX = "inbox"
    const val TRANSACTIONS = "transactions"
    const val ACCOUNTS = "accounts"
    const val DEBT = "debt"
    const val SETTINGS = "settings"
    const val BUDGET = "budget"
}

@Composable
fun KasaNavHost(
    startDestination: String,
    deepLinkRoute: String? = null,
    onRequestNotificationPermission: () -> Unit
) {
    val navController = rememberNavController()
    val navigationViewModel: NavigationViewModel = hiltViewModel()
    val pendingCount by navigationViewModel.pendingCount.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: startDestination

    LaunchedEffect(deepLinkRoute) {
        if (deepLinkRoute != null && deepLinkRoute != startDestination) {
            navController.navigate(deepLinkRoute) {
                popUpTo(startDestination) { inclusive = startDestination == KasaDestinations.ONBOARDING }
                launchSingleTop = true
            }
        }
    }

    KasaAppScaffold(
        currentRoute = currentRoute,
        pendingCount = pendingCount,
        onNavigate = { route ->
            navController.navigate(route) {
                popUpTo(KasaDestinations.DASHBOARD) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        },
        onBack = { navController.popBackStack() },
        onOpenSettings = { navController.navigate(KasaDestinations.SETTINGS) }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination
        ) {
            composable(KasaDestinations.ONBOARDING) {
                OnboardingScreen(
                    contentPadding = padding,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onComplete = {
                        navController.navigate(KasaDestinations.DASHBOARD) {
                            popUpTo(KasaDestinations.ONBOARDING) { inclusive = true }
                        }
                    }
                )
            }
            composable(KasaDestinations.DASHBOARD) {
                DashboardScreen(
                    contentPadding = padding,
                    onOpenInbox = { navController.navigate(KasaDestinations.INBOX) }
                )
            }
            composable(KasaDestinations.INBOX) {
                InboxScreen(contentPadding = padding)
            }
            composable(KasaDestinations.TRANSACTIONS) {
                TransactionsScreen(contentPadding = padding)
            }
            composable(KasaDestinations.ACCOUNTS) {
                AccountsScreen(contentPadding = padding)
            }
            composable(KasaDestinations.DEBT) {
                DebtScreen(contentPadding = padding)
            }
            composable(KasaDestinations.SETTINGS) {
                SettingsScreen(contentPadding = padding)
            }
            composable(KasaDestinations.BUDGET) {
                BudgetScreen(contentPadding = padding)
            }
        }
    }
}
