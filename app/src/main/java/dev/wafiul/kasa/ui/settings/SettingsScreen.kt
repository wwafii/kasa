package dev.wafiul.kasa.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.wafiul.kasa.data.export.ImportResult
import dev.wafiul.kasa.domain.repository.HealthReport
import dev.wafiul.kasa.ui.components.labelForPackage
import dev.wafiul.kasa.ui.theme.hairlineColor
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val healthReport by viewModel.healthReport.collectAsStateWithLifecycle()
    val backupResult by viewModel.backupResult.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var retentionInput by remember(state.retentionDays) { mutableStateOf(state.retentionDays.toString()) }

    // --- SAF launchers untuk export/import via Storage Access Framework ---
    var exportUri by remember { mutableStateOf<Uri?>(null) }
    var importUri by remember { mutableStateOf<Uri?>(null) }

    val createDocumentLauncher: ActivityResultLauncher<String> =
        rememberLauncherForActivityResult<String, android.net.Uri?>(
            ActivityResultContracts.CreateDocument()
        ) { uri ->
            if (uri != null) {
                exportUri = uri
            }
        }

    val openDocumentLauncher: ActivityResultLauncher<Array<String>> =
        rememberLauncherForActivityResult<Array<String>, android.net.Uri?>(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                importUri = uri
            }
        }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearError()
    }

    LaunchedEffect(exportUri) {
        val uri = exportUri ?: return@LaunchedEffect
        exportUri = null // consume
        scope.launch {
            try {
                val bytes = viewModel.exportJsonBytes()
                context.contentResolver.openOutputStream(uri).use { out ->
                    out?.write(bytes)
                }
                viewModel.backupResult // already set by viewModel.exportJson()
            } catch (e: Exception) {
                // ViewModel sudah set _error via exportJson()
            }
        }
    }

    LaunchedEffect(importUri) {
        val uri = importUri ?: return@LaunchedEffect
        importUri = null // consume
        scope.launch {
            try {
                context.contentResolver.openInputStream(uri).use { input ->
                    val bytes = input?.readBytes() ?: throw IllegalStateException("Membaca berkas kosong")
                    viewModel.importJson(bytes)
                }
            } catch (e: Exception) {
                // ViewModel sudah set _error via importJson()
            }
        }
    }

    fun open(intent: Intent) {
        runCatching { context.startActivity(intent) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Sumber notifikasi", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Kosong = semua paket yang didukung aktif. Kasa hanya membaca notifikasi dari sumber ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(state.supportedPackages, key = { it }) { pkg ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(labelForPackage(pkg), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = pkg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = pkg in state.enabledPackages,
                            onCheckedChange = { viewModel.setPackageEnabled(pkg, it) }
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = hairlineColor())
            }
            item {
                Text("Privasi", style = MaterialTheme.typography.titleMedium)
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "Retensi teks notifikasi mentah",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Teks mentah disimpan maksimal ${state.retentionDays} hari lalu dihapus. Data terstruktur tetap tersimpan di perangkat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = retentionInput,
                            onValueChange = { retentionInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Hari (1–90)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.setRetentionDays(retentionInput.toIntOrNull() ?: 0) },
                            enabled = retentionInput.toIntOrNull() in 1..90
                        ) {
                            Text("Simpan retensi")
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = hairlineColor())
            }
            item {
                Text("Backup & Export", style = MaterialTheme.typography.titleMedium)
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "Ekspor atau impor semua data terstruktur ke berkas JSON/CSV. Teks notifikasi mentah tidak termasuk (privasi).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.exportJson()
                                    createDocumentLauncher.launch("kasa-backup.json")
                                },
                                enabled = backupResult != SettingsViewModel.BackupResult.InProgress
                            ) {
                                Text("Ekspor JSON")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.exportCsv()
                                    createDocumentLauncher.launch("kasa-transactions.csv")
                                },
                                enabled = backupResult != SettingsViewModel.BackupResult.InProgress
                            ) {
                                Text("Ekspor CSV")
                            }
                            OutlinedButton(
                                onClick = { openDocumentLauncher.launch(arrayOf("application/json")) },
                                enabled = backupResult != SettingsViewModel.BackupResult.InProgress
                            ) {
                                Text("Impor JSON")
                            }
                        }
                        backupResult?.let { result ->
                            Spacer(Modifier.height(8.dp))
                            when (result) {
                                is SettingsViewModel.BackupResult.SuccessJson ->
                                    Text("Diekspor JSON (${result.byteCount} byte)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                is SettingsViewModel.BackupResult.SuccessCsv ->
                                    Text("Diekspor CSV (${result.byteCount} byte)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                is SettingsViewModel.BackupResult.SuccessImport ->
                                    Text(
                                        "Diimpor: ${result.result.transactions} transaksi, ${result.result.accounts} akun, ${result.result.categories} kategori",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                is SettingsViewModel.BackupResult.Failure ->
                                    Text(result.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                SettingsViewModel.BackupResult.InProgress -> Text("")
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = hairlineColor())
            }
            item {
                Text("Pemeriksaan Kesehatan OEM", style = MaterialTheme.typography.titleMedium)
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            text = "Verifikasi izin notifikasi, battery optimization, dan akses database. Diperiksa otomatis oleh WorkManager setiap hari.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { scope.launch { viewModel.checkHealth() } }
                            ) {
                                Text("Periksa sekarang")
                            }
                        }
                        healthReport?.let { report ->
                            Spacer(Modifier.height(8.dp))
                            HealthRow("Akses notifikasi", report.notificationListenerEnabled)
                            HealthRow("Izin notifikasi", report.notificationPermissionGranted)
                            HealthRow("Battery optimization", report.batteryOptimizationDisabled)
                            HealthRow("Database", report.databaseAccessible)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Overall: ${if (report.overallHealthy) "Sehat" else "Perlu perhatian"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (report.overallHealthy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                HorizontalDivider(color = hairlineColor())
            }
            item {
                Text(
                    text = "Kasa · 100% offline · tanpa AI, cloud, OCR, atau SMS",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(contentPadding)
        )
    }
}

@Composable
private fun HealthRow(title: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = if (ok) "OK" else "Perlu diatur",
            style = MaterialTheme.typography.bodySmall,
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (granted) "Aktif" else "Belum aktif",
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        OutlinedButton(onClick = onAction) { Text(actionLabel) }
    }
}
