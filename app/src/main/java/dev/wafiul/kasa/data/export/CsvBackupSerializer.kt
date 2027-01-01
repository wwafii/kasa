package dev.wafiul.kasa.data.export

/**
 * Ekspor transaksi ke format CSV (RFC 4180 sederhana).
 *
 * Kolom `rawNotificationText` sengaja tidak disertakan (privasi).
 * String yang mengandung koma, kutip, atau baris baru di-wrap dalam kutip ganda
 * dan kutip ganda di dalamnya di-escape dengan menggandakan.
 */
class CsvBackupSerializer {

    private val header =
        "id,type,status,direction,amount,feeAmount,occurredAt,createdAt,updatedAt," +
        "accountId,targetAccountId,categoryId,counterparty,note," +
        "sourcePackage,sourceNotificationKey,dedupHash,parserKey," +
        "parentTransactionId,isSplitParent,linkedTransactionId,isSettled,ruleId"

    fun serializeTransactions(transactions: List<TransactionDto>): String {
        val sb = StringBuilder()
        sb.append(header)
        sb.append('\n')
        transactions.forEach { tx ->
            sb.append(encodeCsvField(tx.id.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.type.name))
            sb.append(',')
            sb.append(encodeCsvField(tx.status.name))
            sb.append(',')
            sb.append(encodeCsvField(tx.direction.name))
            sb.append(',')
            sb.append(encodeCsvField(tx.amount.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.feeAmount.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.occurredAt.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.createdAt.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.updatedAt.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.accountId?.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.targetAccountId?.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.categoryId?.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.counterparty))
            sb.append(',')
            sb.append(encodeCsvField(tx.note))
            sb.append(',')
            sb.append(encodeCsvField(tx.sourcePackage))
            sb.append(',')
            sb.append(encodeCsvField(tx.sourceNotificationKey))
            sb.append(',')
            sb.append(encodeCsvField(tx.dedupHash))
            sb.append(',')
            sb.append(encodeCsvField(tx.parserKey))
            sb.append(',')
            sb.append(encodeCsvField(tx.parentTransactionId?.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.isSplitParent.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.linkedTransactionId?.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.isSettled.toString()))
            sb.append(',')
            sb.append(encodeCsvField(tx.ruleId?.toString()))
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun encodeCsvField(value: String?): String {
        val v = value ?: return ""
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\""
        }
        return v
    }
}
