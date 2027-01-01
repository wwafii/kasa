package dev.wafiul.kasa.ui.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.wafiul.kasa.R
import dev.wafiul.kasa.data.local.entity.BudgetWithCategory
import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.PickerField
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.ui.theme.mutedColor
import androidx.compose.material3.MaterialTheme
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.WindowWidthSizeClass
import androidx.compose.foundation.layout.WindowHeightSizeClass
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth

@Composable
fun BudgetScreen(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    viewModel: BudgetViewModel = hiltViewModel()
) {
    val state by viewModel.budgets.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val yearMonth by viewModel.yearMonth.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var amountInput by remember { mutableStateOf("") }

    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearError()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { viewModel.previousMonth() }) {
                Text("‹")
            }
            Text(
                text = yearMonth,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = { viewModel.nextMonth() }) {
                Text("›")
            }
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.budget_title),
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = stringResource(R.string.budget_subtitle, yearMonth),
            style = MaterialTheme.typography.bodySmall,
            color = mutedColor()
        )

        Spacer(Modifier.height(16.dp))

        if (state.isEmpty()) {
            Text(
                text = stringResource(R.string.budget_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = mutedColor()
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state, key = { it.budget.categoryId }) { budget ->
                    val spent = budget.spent
                    val remaining = budget.budget.amountLimit - spent
                    val overBudget = spent > budget.budget.amountLimit

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = MaterialTheme.cardColors()
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                text = budget.categoryName,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = budget.categoryType,
                                style = MaterialTheme.typography.bodySmall,
                                color = mutedColor()
                            )

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Terpakai",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = mutedColor()
                                    )
                                    AmountText(
                                        amount = spent,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (overBudget) KasaPalette.Expense else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Sisa",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = mutedColor()
                                    )
                                    AmountText(
                                        amount = remaining.coerceAtLeast(0L),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (remaining < 0L) KasaPalette.Expense else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                progress = if (budget.budget.amountLimit > 0L) (spent.toFloat() / budget.budget.amountLimit).coerceIn(0f, 1f) else 0f,
                                color = if (overBudget) KasaPalette.Expense else MaterialTheme.colorScheme.primary
                            )

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        amountInput = budget.budget.amountLimit.toString()
                                        // In a full implementation, this would open an edit dialog.
                                        // For now, we update directly.
                                        viewModel.setBudget(budget.budget.categoryId, budget.budget.amountLimit)
                                    }
                                ) {
                                    Text("Refresh")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.deleteBudget(budget.budget.categoryId) }
                                ) {
                                    Text("Hapus")
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        HorizontalDivider(modifier = Modifier.fillMaxWidth())

        Spacer(Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.budget_add_title),
            style = MaterialTheme.typography.titleMedium
        )

        val expenseCategories = categories.filter { it.type == TransactionType.EXPENSE }

        if (expenseCategories.isEmpty()) {
            Text(
                text = stringResource(R.string.budget_no_expense_categories),
                style = MaterialTheme.typography.bodySmall,
                color = mutedColor()
            )
        } else {
            var selectedCategory by remember { mutableStateOf(expenseCategories.firstOrNull()?.id) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PickerField(
                    label = stringResource(R.string.budget_category_label),
                    options = expenseCategories.map { it.id to it.name },
                    selectedId = selectedCategory,
                    onSelect = { selectedCategory = it },
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.budget_amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = {
                        val catId = selectedCategory ?: return@Button
                        val amount = amountInput.toLongOrNull() ?: 0L
                        if (amount <= 0L) return@Button
                        viewModel.setBudget(catId, amount)
                        amountInput = ""
                    },
                    modifier = Modifier.width(80.dp)
                ) {
                    Text(stringResource(R.string.budget_save))
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(contentPadding)
        )
    }
}
