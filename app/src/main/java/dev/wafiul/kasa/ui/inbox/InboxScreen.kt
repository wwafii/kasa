package dev.wafiul.kasa.ui.inbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.displayDate
import dev.wafiul.kasa.ui.components.displayTitle
import dev.wafiul.kasa.ui.components.labelForPackage
import dev.wafiul.kasa.ui.components.semanticColor
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.ui.theme.mutedColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InboxScreen(
    contentPadding: PaddingValues,
    viewModel: InboxViewModel = hiltViewModel()
) {
    val pendingItems by viewModel.items.collectAsStateWithLifecycle()
    val saveRule by viewModel.saveRule.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel.message) {
        viewModel.message.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                role = Role.Checkbox,
                                onClick = { viewModel.setSaveRule(!saveRule) }
                            )
                            .semantics { role = Role.Checkbox },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = saveRule,
                            onCheckedChange = null
                        )
                        Text(
                            "Simpan pilihan ini sebagai aturan otomatis",
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedColor()
                        )
                    }
                }
            }

            if (pendingItems.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = KasaPalette.Income)
                        Text(
                            "Semua transaksi sudah dirapikan",
                            style = MaterialTheme.typography.bodyMedium,
                            color = mutedColor(),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(pendingItems, key = { it.transaction.id }) { item ->
                    val tx = item.transaction
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, hairlineColor())
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(displayTitle(tx), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(
                                    listOfNotNull(
                                        displayDate(tx.occurredAt),
                                        labelForPackage(tx.sourcePackage)
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = mutedColor()
                                )
                                AmountText(
                                    amount = tx.amount,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = semanticColor(tx.type, tx.status)
                                )
                            }
                            HorizontalDivider(color = hairlineColor())
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item.options.forEach { option ->
                                    OutlinedButton(
                                        onClick = { viewModel.act(tx.id, option.action) }
                                    ) {
                                        Text(option.label)
                                    }
                                }
                            }
                            TextButton(
                                onClick = { viewModel.ignore(tx.id) },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Abaikan", color = mutedColor())
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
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
