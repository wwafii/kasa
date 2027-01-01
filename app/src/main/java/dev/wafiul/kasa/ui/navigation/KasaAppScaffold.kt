package dev.wafiul.kasa.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KasaAppScaffold(
    currentRoute: String,
    pendingCount: Int,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    val showBottomBar = currentRoute != KasaDestinations.ONBOARDING
    val title = when (currentRoute) {
        KasaDestinations.DASHBOARD -> "Kasa"
        KasaDestinations.INBOX -> "Perlu dirapikan" + if (pendingCount > 0) " ($pendingCount)" else ""
        KasaDestinations.TRANSACTIONS -> "Transaksi"
        KasaDestinations.ACCOUNTS -> "Akun"
        KasaDestinations.DEBT -> "Hutang & Piutang"
        KasaDestinations.SETTINGS -> "Pengaturan"
        else -> "Kasa"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (currentRoute == KasaDestinations.INBOX) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                },
                actions = {
                    if (showBottomBar && currentRoute != KasaDestinations.SETTINGS) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Pengaturan")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomDestinations.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onNavigate(destination.route) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (destination.route == KasaDestinations.INBOX && pendingCount > 0) {
                                            Badge { Text(pendingCount.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(destination.icon, contentDescription = destination.label)
                                }
                            },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
        },
        content = content
    )
}

private data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomDestinations = listOf(
    BottomDestination(KasaDestinations.DASHBOARD, "Beranda", Icons.Outlined.Home),
    BottomDestination(KasaDestinations.INBOX, "Inbox", Icons.Outlined.Inbox),
    BottomDestination(KasaDestinations.TRANSACTIONS, "Transaksi", Icons.AutoMirrored.Outlined.ReceiptLong),
    BottomDestination(KasaDestinations.DEBT, "Hutang", Icons.Outlined.AccountBalance),
    BottomDestination(KasaDestinations.ACCOUNTS, "Akun", Icons.Outlined.AccountBalanceWallet)
)
