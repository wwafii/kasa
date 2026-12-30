package dev.wafiul.kasa.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.displayDate
import dev.wafiul.kasa.ui.components.displayTitle
import dev.wafiul.kasa.ui.components.labelForPackage
import dev.wafiul.kasa.ui.components.semanticColor
import dev.wafiul.kasa.ui.components.transactionIcon
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.ui.theme.mutedColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenInbox: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Kasa") },
                actions = {
                    BadgedBox(
                        badge = {
                            if (state.pendingCount > 0) {
                                Badge { Text(state.pendingCount.toString()) }
                            }
                        }
                    ) {
                        IconButton(onClick = onOpenInbox) {
                            Icon(Icons.Outlined.Inbox, contentDescription = "Perlu dirapikan")
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, hairlineColor())
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Arus kas bulan ini", style = MaterialTheme.typography.labelLarge, color = mutedColor())
                            AmountText(
                                amount = state.net,
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (state.net >= 0) KasaPalette.Income else KasaPalette.Expense
                            )
                            HorizontalDivider(color = hairlineColor())
                            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("Pemasukan", style = MaterialTheme.typography.labelMedium, color = mutedColor())
                                    AmountText(
                                        amount = state.income,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = KasaPalette.Income
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Pengeluaran", style = MaterialTheme.typography.labelMedium, color = mutedColor())
                                    AmountText(
                                        amount = state.expense,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = KasaPalette.Expense
                                    )
                                }
                            }
                            if (state.pendingCount > 0) {
                                HorizontalDivider(color = hairlineColor())
                                Text(
                                    text = "${state.pendingCount} transaksi perlu dirapikan ›",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = KasaPalette.Pending,
                                    modifier = Modifier.clickable(onClick = onOpenInbox)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Transaksi terakhir", style = MaterialTheme.typography.titleMedium)
                }
            }

            if (state.recent.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Inbox,
                            contentDescription = null,
                            tint = mutedColor()
                        )
                        Text(
                            "Belum ada transaksi tercatat",
                            style = MaterialTheme.typography.bodyMedium,
                            color = mutedColor(),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(state.recent, key = { it.id }) { tx ->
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
                            }
                        }
                    )
                    HorizontalDivider(color = hairlineColor(), modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
        }
    }
}

private fun labelForStatus(status: TransactionStatus): String? = when (status) {
    TransactionStatus.PENDING -> "Perlu dirapikan"
    TransactionStatus.IGNORED -> "Diabaikan"
    TransactionStatus.CONFIRMED -> null
}
