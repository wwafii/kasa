package dev.wafiul.kasa.ui.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TextButton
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
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.PickerField
import dev.wafiul.kasa.ui.components.displayDate
import dev.wafiul.kasa.ui.components.displayTitle
import dev.wafiul.kasa.ui.components.labelForPackage
import dev.wafiul.kasa.ui.components.semanticColor
import dev.wafiul.kasa.ui.components.transactionIcon
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.mutedColor
import dev.wafiul.kasa.ui.transactions.DeleteConfirmationDialog
import dev.wafiul.kasa.ui.transactions.EditTransactionDialog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionsScreen(
    contentPadding: PaddingValues,
    viewModel: TransactionsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showForm by remember { mutableStateOf(false) }
    var splitting by remember { mutableStateOf<TransactionEntity?>(null) }
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    var deleting by remember { mutableStateOf<TransactionEntity?>(null) }

    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(error.orEmpty())
            viewModel.clearError()
        }
    }
    LaunchedEffect(viewModel.splitCompleted) {
        viewModel.splitCompleted.collect {
            splitting = null
            snackbarHostState.showSnackbar("Transaksi berhasil dipecah")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.typeFilter == null,
                        onClick = { viewModel.setTypeFilter(null) },
                        label = { Text("Semua") }
                    )
                    typeLabels.forEach { (type, label) ->
                        FilterChip(
                            selected = state.typeFilter == type,
                            onClick = {
                                viewModel.setTypeFilter(if (state.typeFilter == type) null else type)
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text("Cari lawan transaksi atau catatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            val next = when (state.monthOffset) {
                                0 -> -1
                                -1 -> -2
                                else -> 0
                            }
                            viewModel.shiftMonth(next)
                        },
                        label = { Text(monthLabel(state.monthOffset)) }
                    )
                    PickerField(
                        label = state.accounts.firstOrNull { it.id == state.accountFilter }?.name ?: "Semua akun",
                        options = listOf(null to "Semua akun") + state.accounts.map { it.id to it.name },
                        selectedId = state.accountFilter,
                        onSelect = viewModel::setAccountFilter,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { showForm = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Text("Tambah")
                    }
                }
            }
            HorizontalDivider(color = hairlineColor())

            if (state.transactions.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        transactionIcon(state.typeFilter ?: TransactionType.EXPENSE),
                        contentDescription = null,
                        tint = mutedColor()
                    )
                    Text(
                        "Tidak ada transaksi pada filter ini",
                        style = MaterialTheme.typography.bodyMedium,
                        color = mutedColor(),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn {
                    items(state.transactions, key = { it.id }) { tx ->
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Icon(
                                    transactionIcon(tx.type),
                                    contentDescription = null,
                                    tint = semanticColor(tx.type, tx.status)
                                )
                            },
                            headlineContent = { Text(displayTitle(tx), maxLines = 1) },
                            supportingContent = {
                                Text(
                                    listOfNotNull(
                                        displayDate(tx.occurredAt),
                                        typeLabels[tx.type],
                                        labelForStatus(tx.status),
                                        labelForPackage(tx.sourcePackage)
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = mutedColor()
                                )
                            },
                            trailingContent = {
                                Column(horizontalAlignment = Alignment.End) {
                                    AmountText(
                                        amount = tx.amount,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = semanticColor(tx.type, tx.status)
                                    )
                                    if (tx.status == TransactionStatus.CONFIRMED &&
                                        !tx.isSplitParent && tx.parentTransactionId == null &&
                                        tx.linkedTransactionId == null
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(onClick = { splitting = tx }) {
                                                Text("Pecah", style = MaterialTheme.typography.labelSmall)
                                            }
                                            TextButton(onClick = { editing = tx }) {
                                                Text("Edit", style = MaterialTheme.typography.labelSmall)
                                            }
                                            TextButton(onClick = { deleting = tx }) {
                                                Text("Hapus", style = MaterialTheme.typography.labelSmall, color = KasaPalette.Expense)
                                            }
                                        }
                                    }
                                }
                            }
                        )
                        HorizontalDivider(color = hairlineColor(), modifier = Modifier.padding(horizontal = 20.dp))
                    }
                }
            }
        }

        if (showForm) {
            ModalBottomSheet(
                onDismissRequest = { showForm = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                ManualTransactionForm(
                    accounts = state.accounts,
                    categories = state.categories,
                    onDismiss = { showForm = false },
                    onSave = { input ->
                        if (viewModel.addManual(input)) showForm = false
                    }
                )
            }
        }

        splitting?.let { target ->
            ModalBottomSheet(
                onDismissRequest = { splitting = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                SplitTransactionSheet(
                    transaction = target,
                    onDismiss = { splitting = null },
                    onConfirm = viewModel::splitTransaction
                )
            }
        }

        editing?.let { target ->
            ModalBottomSheet(
                onDismissRequest = { editing = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                EditTransactionDialog(
                    transaction = target,
                    accounts = state.accounts,
                    categories = state.categories,
                    onDismiss = { editing = null },
                    onSave = { updated ->
                        val saved = viewModel.updateTransaction(updated)
                        if (saved) editing = null
                        saved
                    }
                )
            }
        }

        deleting?.let { target ->
            ModalBottomSheet(
                onDismissRequest = { deleting = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                DeleteConfirmationDialog(
                    transaction = target,
                    onDismiss = { deleting = null },
                    onConfirm = {
                        val success = viewModel.deleteTransaction(target.id)
                        if (success) deleting = null
                    }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ManualTransactionForm(
    accounts: List<dev.wafiul.kasa.data.local.entity.AccountEntity>,
    categories: List<dev.wafiul.kasa.data.local.entity.CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (ManualTransactionInput) -> Unit
) {
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amountText by remember { mutableStateOf("") }
    var feeText by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf<Long?>(accounts.firstOrNull()?.id) }
    var targetAccountId by remember { mutableStateOf<Long?>(null) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var counterparty by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Tambah transaksi manual", style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            typeLabels.forEach { (candidate, label) ->
                FilterChip(
                    selected = type == candidate,
                    onClick = {
                        type = candidate
                        categoryId = null
                    },
                    label = { Text(label) }
                )
            }
        }
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter(Char::isDigit) },
            label = { Text("Nominal (Rp)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        AmountText(
            amount = amountText.toLongOrNull() ?: 0L,
            style = MaterialTheme.typography.titleMedium
        )
        PickerField(
            label = "Akun",
            options = accounts.map { it.id to it.name },
            selectedId = accountId,
            onSelect = { accountId = it },
            modifier = Modifier.fillMaxWidth()
        )
        if (type == TransactionType.TRANSFER) {
            PickerField(
                label = "Akun tujuan",
                options = accounts.filter { it.id != accountId }.map { it.id to it.name },
                selectedId = targetAccountId,
                onSelect = { targetAccountId = it },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = feeText,
                onValueChange = { feeText = it.filter(Char::isDigit) },
                label = { Text("Biaya admin (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        PickerField(
            label = "Kategori (opsional)",
            options = listOf(null to "Tanpa kategori") + categories
                .filter { it.type == type }
                .map { it.id to it.name },
            selectedId = categoryId,
            onSelect = { categoryId = it },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = counterparty,
            onValueChange = { counterparty = it },
            label = { Text("Lawan transaksi") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Catatan") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Batal") }
            Button(
                onClick = {
                    onSave(
                        ManualTransactionInput(
                            type = type,
                            amount = amountText.toLongOrNull() ?: 0L,
                            feeAmount = feeText.toLongOrNull() ?: 0L,
                            accountId = accountId,
                            targetAccountId = targetAccountId,
                            categoryId = categoryId,
                            counterparty = counterparty,
                            note = note
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Simpan")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun labelForStatus(status: TransactionStatus): String? = when (status) {
    TransactionStatus.PENDING -> "Perlu dirapikan"
    TransactionStatus.IGNORED, TransactionStatus.DELETED -> null
    TransactionStatus.CONFIRMED -> null
}

private fun monthLabel(offset: Int): String = when (offset) {
    0 -> "Bulan ini"
    -1 -> "Bulan lalu"
    -2 -> "2 bulan lalu"
    else -> "$offset bulan"
}

private val typeLabels: Map<TransactionType, String> = mapOf(
    TransactionType.EXPENSE to "Pengeluaran",
    TransactionType.INCOME to "Pemasukan",
    TransactionType.TRANSFER to "Transfer",
    TransactionType.DEBT to "Hutang",
    TransactionType.RECEIVABLE to "Piutang"
)
