package dev.wafiul.kasa.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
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
import dev.wafiul.kasa.domain.policy.SplitChildInput
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.tabular
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.mutedColor

@Composable
fun SplitTransactionSheet(
    transaction: TransactionEntity,
    onDismiss: () -> Unit,
    onConfirm: (Long, List<SplitChildInput>) -> Boolean
) {
    val first = transaction.amount / 2L
    var parts by remember(transaction.id) {
        mutableStateOf(listOf(first.toString(), (transaction.amount - first).toString()))
    }
    val amounts = parts.map { it.toLongOrNull() ?: 0L }
    val remaining = transaction.amount - amounts.fold(0L) { acc, value ->
        if (value > Long.MAX_VALUE - acc) Long.MAX_VALUE else acc + value
    }
    val canSave = parts.size >= 2 && amounts.all { it > 0L } && remaining == 0L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.split_title), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.split_remaining, formatRemaining(remaining)),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = if (remaining == 0L) mutedColor() else KasaPalette.Expense
        )
        AmountText(amount = transaction.amount, style = MaterialTheme.typography.titleMedium)

        parts.forEachIndexed { index, value ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { raw ->
                        parts = parts.toMutableList().also { it[index] = raw.filter(Char::isDigit) }
                    },
                    label = { Text("Bagian ${index + 1} (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (parts.size > 2) {
                    TextButton(
                        onClick = { parts = parts.toMutableList().also { it.removeAt(index) } }
                    ) {
                        Text("Hapus")
                    }
                }
            }
            AmountText(
                amount = value.toLongOrNull() ?: 0L,
                style = MaterialTheme.typography.bodySmall
            )
        }

        TextButton(
            onClick = { parts = parts + "0" }
        ) {
            Text(stringResource(R.string.split_add_part))
        }
        if (remaining != 0L) {
            Text(
                stringResource(R.string.split_invalid_sum),
                style = MaterialTheme.typography.bodySmall,
                color = KasaPalette.Expense
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Batal") }
            Button(
                onClick = {
                    val inputs = amounts.map { amount -> SplitChildInput(amount = amount) }
                    // Jangan dismiss di sini: tunggu splitCompleted dari ViewModel
                    // sehingga sheet hanya tertutup setelah penulisan DB selesai.
                    onConfirm(transaction.id, inputs)
                },
                enabled = canSave,
                modifier = Modifier.weight(1f)
            ) {
                Text("Simpan")
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

private fun formatRemaining(remaining: Long): String =
    if (remaining >= 0L) "Rp $remaining" else "Rp ${-remaining} (kelebihan)"
