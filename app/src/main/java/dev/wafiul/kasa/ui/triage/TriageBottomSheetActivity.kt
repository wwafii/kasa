package dev.wafiul.kasa.ui.triage

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.wafiul.kasa.BuildConfig
import dev.wafiul.kasa.R
import dev.wafiul.kasa.domain.model.PendingTriageItem
import dev.wafiul.kasa.ui.components.AmountText
import dev.wafiul.kasa.ui.components.displayDate
import dev.wafiul.kasa.ui.components.labelForPackage
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.ui.theme.KasaTheme
import dev.wafiul.kasa.ui.theme.hairlineColor
import dev.wafiul.kasa.ui.theme.mutedColor

/** Bottom sheet transparan dari tap body notifikasi triage: tidak membuka aplikasi penuh. */
@AndroidEntryPoint
class TriageBottomSheetActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setGravity(android.view.Gravity.BOTTOM)
        window.setLayout(
            android.view.WindowManager.LayoutParams.MATCH_PARENT,
            android.view.WindowManager.LayoutParams.WRAP_CONTENT
        )
        val transactionId = intent.getLongExtra(EXTRA_TRANSACTION_ID, -1L)
        setContent {
            KasaTheme {
                TriageSheet(
                    transactionId = transactionId,
                    onDismiss = { finish() }
                )
            }
        }
    }

    companion object {
        const val EXTRA_TRANSACTION_ID = "${BuildConfig.APPLICATION_ID}.extra.TRIAGE_TRANSACTION_ID"
    }
}

@Composable
private fun TriageSheet(
    transactionId: Long,
    onDismiss: () -> Unit,
    viewModel: TriageBottomSheetViewModel = hiltViewModel()
) {
    val item by viewModel.item.collectAsStateWithLifecycle()
    val saveRule by viewModel.saveRule.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()

    LaunchedEffect(transactionId) {
        viewModel.bind(transactionId)
    }
    LaunchedEffect(status) {
        if (status == TriageSheetStatus.Applied) onDismiss()
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.notification_title_triage),
                style = MaterialTheme.typography.titleLarge
            )
            if (status == TriageSheetStatus.Working) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (item == null) {
                Text(
                    stringResource(R.string.triage_already_resolved),
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedColor()
                )
            } else {
                TriageDetails(item!!)
                HorizontalDivider(color = hairlineColor())
                (item!!.options).forEach { option ->
                    Button(
                        onClick = { viewModel.confirm(option.action) },
                        enabled = status != TriageSheetStatus.Working,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(option.label)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Checkbox,
                            onClick = { viewModel.setSaveRule(!saveRule) }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = saveRule, onCheckedChange = null)
                    Text(
                        stringResource(R.string.triage_save_rule),
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor()
                    )
                }
            }
            when (status) {
                is TriageSheetStatus.Rejected -> Text(
                    stringResource(
                        R.string.triage_rejected,
                        (status as TriageSheetStatus.Rejected).reason.javaClass.simpleName
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = KasaPalette.Expense
                )
                TriageSheetStatus.Failed -> Text(
                    stringResource(R.string.triage_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = KasaPalette.Expense
                )
                else -> Unit
            }
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.triage_dismiss))
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun TriageDetails(item: PendingTriageItem) {
    val tx = item.transaction
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AmountText(
            amount = tx.amount,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            tx.counterparty ?: "Transaksi baru",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1
        )
        Text(
            listOfNotNull(displayDate(tx.occurredAt), labelForPackage(tx.sourcePackage)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = mutedColor()
        )
    }
}
