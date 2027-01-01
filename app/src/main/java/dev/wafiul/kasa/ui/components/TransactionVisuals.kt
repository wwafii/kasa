package dev.wafiul.kasa.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.ui.theme.KasaPalette
import dev.wafiul.kasa.util.DateTimeUtil

@Composable
fun semanticColor(type: TransactionType, status: TransactionStatus): Color = when (status) {
    TransactionStatus.PENDING -> KasaPalette.Pending
    TransactionStatus.IGNORED, TransactionStatus.DELETED -> MaterialTheme.colorScheme.onSurfaceVariant
    TransactionStatus.CONFIRMED -> when (type) {
        TransactionType.EXPENSE -> KasaPalette.Expense
        TransactionType.INCOME -> KasaPalette.Income
        TransactionType.TRANSFER -> KasaPalette.Transfer
        else -> MaterialTheme.colorScheme.onSurface
    }
}

@Composable
fun transactionIcon(type: TransactionType): ImageVector = when (type) {
    TransactionType.EXPENSE, TransactionType.DEBT -> Icons.AutoMirrored.Outlined.ReceiptLong
    TransactionType.INCOME, TransactionType.RECEIVABLE -> Icons.Outlined.Payments
    TransactionType.TRANSFER -> Icons.Outlined.SwapHoriz
    else -> Icons.Outlined.CreditCard
}

fun labelForPackage(sourcePackage: String?): String = when (sourcePackage) {
    "com.bca" -> "BCA Mobile"
    "com.bca.mybca.omni.android" -> "myBCA"
    "com.gojek.app" -> "GoPay"
    null -> "Manual"
    else -> sourcePackage
}

fun displayTitle(tx: TransactionEntity): String =
    tx.counterparty?.trim()?.takeIf { it.isNotEmpty() }
        ?: tx.note?.trim()?.takeIf { it.isNotEmpty() }
        ?: labelForPackage(tx.sourcePackage)

fun displayDate(epochMillis: Long): String = DateTimeUtil.formatShortDate(epochMillis)
