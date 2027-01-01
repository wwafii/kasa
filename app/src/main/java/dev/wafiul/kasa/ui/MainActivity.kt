package dev.wafiul.kasa.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import dev.wafiul.kasa.domain.repository.SettingsRepository
import dev.wafiul.kasa.ui.navigation.KasaDeepLinks
import dev.wafiul.kasa.ui.navigation.KasaDestinations
import dev.wafiul.kasa.ui.navigation.KasaNavHost
import dev.wafiul.kasa.ui.theme.KasaTheme
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository

    private val notificationPermissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private var pendingDeepLink: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDeepLink = KasaDeepLinks.routeFrom(intent?.data?.toString())
        setContent {
            KasaTheme {
                var startDestination by rememberSaveable { mutableStateOf<String?>(null) }
                var deepLinkRoute by rememberSaveable { mutableStateOf(pendingDeepLink) }
                LaunchedEffect(pendingDeepLink) {
                    if (pendingDeepLink != null) deepLinkRoute = pendingDeepLink
                }
                LaunchedEffect(Unit) {
                    startDestination = if (settingsRepository.onboardingCompleted.first()) {
                        KasaDestinations.DASHBOARD
                    } else {
                        KasaDestinations.ONBOARDING
                    }
                }
                val destination = startDestination
                if (destination == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    KasaNavHost(
                        startDestination = destination,
                        deepLinkRoute = deepLinkRoute,
                        onRequestNotificationPermission = ::requestNotificationPermission
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink = KasaDeepLinks.routeFrom(intent.data?.toString())
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
