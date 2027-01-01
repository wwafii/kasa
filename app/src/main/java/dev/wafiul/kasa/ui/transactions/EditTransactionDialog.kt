package dev.wafiul.kasa.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.wafiul.kasa.R
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.PickerField
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.mutedColor

@Composable
fun EditTransactionDialog(
    transaction: TransactionEntity,
    accounts: List<dev.wafiul.kasa.data.local.entity.AccountEntity>,
    categories: List<dev.wafiul.kasa.data.local.entity.CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Boolean
) {
    var amountText by remember { mutableStateOf(transaction.amount.toString()) }
    var counterparty by remember { mutableStateOf(transaction.counterparty ?: "") }
    var note by remember { mutableStateOf(transaction.note ?: "") }
    var accountId by remember { mutableStateOf(transaction.accountId) }
    var categoryId by remember { mutableStateOf(transaction.categoryId) }
    var error by remember { mutableStateOf<String?>(null) }

    val editableCategories = categories.filter { it.type == transaction.type }
    val errorAmountPositive = stringResource(R.string.edit_error_amount_positive)
    val errorSaveFailed = stringResource(R.string.edit_error_save_failed)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.edit_transaction_title), style = MaterialTheme.typography.titleLarge)

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter(Char::isDigit) },
            label = { Text(stringResource(R.string.edit_amount_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        AmountText(
            amount = amountText.toLongOrNull() ?: 0L,
            style = MaterialTheme.typography.titleMedium
        )

        PickerField(
            label = stringResource(R.string.edit_account_label),
            options = accounts.map { it.id to it.name },
            selectedId = accountId,
            onSelect = { accountId = it },
            modifier = Modifier.fillMaxWidth()
        )

        if (transaction.type == TransactionType.TRANSFER) {
            PickerField(
                label = stringResource(R.string.edit_target_account_label),
                options = accounts.filter { it.id != accountId }.map { it.id to it.name },
                selectedId = transaction.targetAccountId,
                onSelect = { /* target account not editable in this version */ },
                modifier = Modifier.fillMaxWidth()
            )
        }

        PickerField(
            label = stringResource(R.string.edit_category_label),
            options = listOf(null to stringResource(R.string.edit_no_category)) + editableCategories.map { it.id to it.name },
            selectedId = categoryId,
            onSelect = { categoryId = it },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = counterparty,
            onValueChange = { counterparty = it.trim().takeIf { it.length <= 100 } ?: "" },
            label = { Text(stringResource(R.string.edit_counterparty_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = note,
            onValueChange = { note = it.trim().takeIf { it.length <= 500 } ?: "" },
            label = { Text(stringResource(R.string.edit_note_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        error?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = KasaPalette.Expense
            )
            Spacer(Modifier.height(4.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.edit_cancel))
            }
            Button(
                onClick = {
                    val amount = amountText.toLongOrNull() ?: 0L
                    if (amount <= 0L) {
                        error = errorAmountPositive
                        return@Button
                    }
                    val updated = transaction.copy(
                        amount = amount,
                        accountId = accountId,
                        targetAccountId = if (transaction.type == TransactionType.TRANSFER) transaction.targetAccountId else null,
                        categoryId = categoryId,
                        counterparty = counterparty.takeIf { it.isNotEmpty() },
                        note = note.takeIf { it.isNotEmpty() }
                    )
                    val saved = onSave(updated)
                    if (!saved) {
                        error = errorSaveFailed
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.edit_save))
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
fun DeleteConfirmationDialog(
    transaction: TransactionEntity,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.delete_confirm_title), style = MaterialTheme.typography.titleLarge)
        Text(
            text = stringResource(R.string.delete_confirm_message, transaction.amount),
            style = MaterialTheme.typography.bodyMedium,
            color = mutedColor()
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.delete_confirm_warning),
            style = MaterialTheme.typography.bodySmall,
            color = KasaPalette.Expense
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.delete_cancel))
            }
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.delete_confirm))
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
