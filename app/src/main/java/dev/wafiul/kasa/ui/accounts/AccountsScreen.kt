package dev.wafiul.kasa.ui.accounts

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.tabular
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.ui.theme.mutedColor
import dev.wafiul.kasa.util.MoneyFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    contentPadding: PaddingValues,
    viewModel: AccountsViewModel = hiltViewModel()
) {
    val balances by viewModel.balances.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<AccountInput?>(null) }

    LaunchedEffect(viewModel.saveResult) {
        viewModel.saveResult.collect { result ->
            if (result.isSuccess) editing = null
        }
    }

    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(error.orEmpty())
            viewModel.clearError()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(
                    "Saldo dihitung dari saldo awal ditambah transaksi terverifikasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { editing = AccountInput() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Text("Tambah akun")
                }
            }
            HorizontalDivider(color = hairlineColor())

            if (balances.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = mutedColor())
                    Text(
                        "Belum ada akun",
                        style = MaterialTheme.typography.bodyMedium,
                        color = mutedColor(),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn {
                    items(balances, key = { it.account.id }) { item ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                editing = AccountInput(
                                    id = item.account.id,
                                    name = item.account.name,
                                    type = item.account.type,
                                    sourcePackage = item.account.sourcePackage,
                                    initialBalance = item.account.initialBalance
                                )
                            },
                            leadingContent = {
                                Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = mutedColor())
                            },
                            headlineContent = { Text(item.account.name, maxLines = 1) },
                            supportingContent = {
                                Text(
                                    listOfNotNull(
                                        accountTypeLabel(item.account.type),
                                        item.account.sourcePackage,
                                        "Saldo awal: " + MoneyFormatter.formatRupiah(item.account.initialBalance)
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = mutedColor()
                                )
                            },
                            trailingContent = {
                                AmountText(amount = item.balance, style = MaterialTheme.typography.titleMedium)
                            }
                        )
                        HorizontalDivider(color = hairlineColor(), modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }

        editing?.let { input ->
            ModalBottomSheet(
                onDismissRequest = { editing = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                AccountForm(
                    input = input,
                    supportedPackages = viewModel.supportedPackages,
                    onDismiss = { editing = null },
                    saving = isSaving,
                    onSave = viewModel::save
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(contentPadding)
                .padding(16.dp)
        )
    }
}

@Composable
private fun AccountForm(
    input: AccountInput,
    supportedPackages: Set<String>,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (AccountInput) -> Boolean
) {
    var name by remember { mutableStateOf(input.name) }
    var type by remember { mutableStateOf(input.type) }
    var sourcePackage by remember { mutableStateOf(input.sourcePackage) }
    var initialBalance by remember { mutableStateOf(input.initialBalance.toString()) }
    var typeExpanded by remember { mutableStateOf(false) }
    var packageExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (input.id == 0L) "Tambah akun" else "Ubah akun",
            style = MaterialTheme.typography.titleLarge
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nama akun") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Box {
            OutlinedButton(onClick = { typeExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Tipe: " + accountTypeLabel(type))
            }
            DropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
                AccountType.entries.forEach { candidate ->
                    DropdownMenuItem(
                        text = { Text(accountTypeLabel(candidate)) },
                        onClick = {
                            type = candidate
                            typeExpanded = false
                        }
                    )
                }
            }
        }
        if (type != AccountType.CASH) {
            Box {
                OutlinedButton(onClick = { packageExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Paket sumber: " + (sourcePackage ?: "Tidak terikat"))
                }
                DropdownMenu(expanded = packageExpanded, onDismissRequest = { packageExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Tidak terikat") },
                        onClick = {
                            sourcePackage = null
                            packageExpanded = false
                        }
                    )
                    supportedPackages.sorted().forEach { candidate ->
                        DropdownMenuItem(
                            text = { Text(candidate) },
                            onClick = {
                                sourcePackage = candidate
                                packageExpanded = false
                            }
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = initialBalance,
            onValueChange = { initialBalance = it.filter { char -> char.isDigit() } },
            label = { Text("Saldo awal (Rp)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        AmountText(
            amount = initialBalance.toLongOrNull() ?: 0L,
            style = MaterialTheme.typography.titleMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Batal") }
            Button(
                onClick = {
                    onSave(
                        input.copy(
                            name = name,
                            type = type,
                            sourcePackage = sourcePackage.takeIf { type != AccountType.CASH },
                            initialBalance = initialBalance.toLongOrNull() ?: 0L
                        )
                    )
                },
                enabled = !saving,
                modifier = Modifier.weight(1f)
            ) {
                Text("Simpan")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun accountTypeLabel(type: AccountType): String = when (type) {
    AccountType.BANK -> "Bank"
    AccountType.EWALLET -> "E-Wallet"
    AccountType.CASH -> "Tunai"
}
