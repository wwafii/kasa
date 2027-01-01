package dev.wafiul.kasa.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.ui.theme.mutedColor

@Composable
fun OnboardingScreen(
    contentPadding: PaddingValues,
    onRequestNotificationPermission: () -> Unit,
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val listenerEnabled by viewModel.listenerEnabled.collectAsStateWithLifecycle()
    val notificationGranted by viewModel.notificationGranted.collectAsStateWithLifecycle()
    val isCompleting by viewModel.isCompleting.collectAsStateWithLifecycle()
    val completed by viewModel.completed.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    LaunchedEffect(completed) {
        if (completed) onComplete()
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Catat otomatis, tetap privat", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Kasa membaca notifikasi dari aplikasi perbankan dan dompet digital terpilih untuk mencatat transaksi secara otomatis. Semua diproses di perangkat: tanpa AI, tanpa cloud, tanpa izin SMS.",
                style = MaterialTheme.typography.bodyMedium,
                color = mutedColor()
            )
            Text(
                "Sumber didukung: " + viewModel.supportedPackages.sorted().joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor()
            )
        }

        HorizontalDivider(color = hairlineColor())

        PermissionRow(
            title = "Akses notifikasi",
            description = "Wajib agar transaksi baru terbaca otomatis",
            granted = listenerEnabled,
            actionLabel = "Buka pengaturan",
            onAction = { context.startActivity(viewModel.listenerSettingsIntent()) }
        )

        PermissionRow(
            title = "Notifikasi Kasa",
            description = "Untuk konfirmasi transaksi 1-tap",
            granted = notificationGranted,
            actionLabel = "Izinkan",
            onAction = onRequestNotificationPermission
        )

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Privasi & retensi", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Teks notifikasi mentah tidak pernah ditampilkan atau dikirim keluar, dan dihapus otomatis setelah 7 hari.",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor()
                )
            }
        }

        if (!listenerEnabled) {
            Text(
                "Tanpa akses listener, transaksi tetap bisa dicatat manual setelah masuk.",
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor()
            )
        }

        Spacer(Modifier.height(4.dp))

        if (error != null) {
            Text(
                text = error.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = KasaPalette.Expense
            )
        }

        Button(
            onClick = viewModel::complete,
            enabled = !isCompleting && !completed,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Mulai")
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = mutedColor())
            Text(
                text = if (granted) "Aktif" else "Belum aktif",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) KasaPalette.Income else KasaPalette.Pending
            )
        }
        if (!granted) {
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}
