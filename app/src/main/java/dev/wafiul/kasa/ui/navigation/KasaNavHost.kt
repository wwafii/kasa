package dev.wafiul.kasa.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.wafiul.kasa.ui.dashboard.DashboardScreen
import dev.wafiul.kasa.ui.inbox.InboxScreen
import dev.wafiul.kasa.ui.onboarding.OnboardingScreen

object KasaDestinations {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val INBOX = "inbox"
}

@Composable
fun KasaNavHost(
    startDestination: String,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(KasaDestinations.ONBOARDING) {
            OnboardingScreen(
                onRequestNotificationPermission = onRequestNotificationPermission,
                onComplete = {
                    navController.navigate(KasaDestinations.DASHBOARD) {
                        popUpTo(KasaDestinations.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }
        composable(KasaDestinations.DASHBOARD) {
            DashboardScreen(onOpenInbox = { navController.navigate(KasaDestinations.INBOX) })
        }
        composable(KasaDestinations.INBOX) {
            InboxScreen(onBack = { navController.popBackStack() })
        }
    }
}
