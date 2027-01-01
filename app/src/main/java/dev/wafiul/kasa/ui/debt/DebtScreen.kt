package dev.wafiul.kasa.ui.debt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.domain.model.LoanItem
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.PickerField
import dev.wafiul.kasa.ui.components.semanticColor
import dev.wafiul.kasa.ui.components.tabular
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.util.MoneyFormatter

@Composable
fun DebtScreen(
    contentPadding: PaddingValues,
    viewModel: DebtViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var selected by remember { mutableStateOf<LoanItem?>(null) }

    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearError()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.tab == TransactionType.DEBT,
                    onClick = { viewModel.setTab(TransactionType.DEBT) },
                    label = { Text("Hutang") }
                )
                FilterChip(
                    selected = state.tab == TransactionType.RECEIVABLE,
                    onClick = { viewModel.setTab(TransactionType.RECEIVABLE) },
                    label = { Text("Piutang") }
                )
            }
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = if (state.tab == TransactionType.DEBT) "Total hutang belum lunas" else "Total piutang belum lunas",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    AmountText(
                        amount = state.outstanding,
                        color = semanticColor(state.tab, TransactionStatus.CONFIRMED),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Daftar belum lunas",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            if (state.items.isEmpty()) {
                val noun = if (state.tab == TransactionType.DEBT) "hutang" else "piutang"
                Text(
                    text = "Belum ada $noun terbuka.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.items, key = { it.transaction.id }) { item ->
                        LoanRow(item = item, onSettle = { selected = item })
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(contentPadding)
        )
    }

    selected?.let { item ->
        SettlementSheet(
            item = item,
            accounts = state.accounts,
            onDismiss = { selected = null },
            onSave = { amount, accountId ->
                viewModel.recordSettlement(item.transaction.id, amount, accountId)
                selected = null
            }
        )
    }
}

@Composable
private fun LoanRow(item: LoanItem, onSettle: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.transaction.counterparty?.takeIf { it.isNotBlank() } ?: "Tanpa nama",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Awal ${MoneyFormatter.formatRupiah(item.transaction.amount)} · Terbayar ${MoneyFormatter.formatRupiah(item.paid)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AmountText(
                    amount = item.remaining,
                    color = semanticColor(item.transaction.type, TransactionStatus.CONFIRMED),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = hairlineColor())
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSettle) {
                Text("Catat pelunasan")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettlementSheet(
    item: LoanItem,
    accounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountInput by remember { mutableStateOf(item.remaining.toString()) }
    var accountId by remember { mutableStateOf<Long?>(null) }
    val amount = amountInput.filter { it.isDigit() }.toLongOrNull() ?: 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Catat pelunasan",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${item.transaction.counterparty ?: "Tanpa nama"} · Sisa ${MoneyFormatter.formatRupiah(item.remaining)}",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it.filter { ch -> ch.isDigit() } },
                label = { Text("Nominal pelunasan") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            AmountText(amount = amount, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            PickerField(
                label = "Akun",
                options = accounts.map { it.id to it.name },
                selectedId = accountId,
                onSelect = { accountId = it }
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { accountId?.let { onSave(amount, it) } },
                enabled = amount > 0L && amount <= item.remaining && accountId != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan pelunasan")
            }
        }
    }
}
