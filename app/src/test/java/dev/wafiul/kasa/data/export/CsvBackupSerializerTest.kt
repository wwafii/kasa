package dev.wafiul.kasa.data.export

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class CsvBackupSerializerTest {

    private val serializer = CsvBackupSerializer()

    @Test
    fun serialize_transactions_includes_header_and_rows() {
        val transactions = listOf(
            TransactionDto(
                id = 1L,
                type = TransactionType.EXPENSE,
                status = TransactionStatus.CONFIRMED,
                direction = Direction.OUT,
                amount = 25_000L,
                feeAmount = 0L,
                occurredAt = 1_700_000_000_000L,
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_000_000L,
                accountId = 1L,
                targetAccountId = null,
                categoryId = 1L,
                counterparty = "Toko A",
                note = "Beli kopi",
                sourcePackage = "com.bca",
                sourceNotificationKey = null,
                dedupHash = null,
                parserKey = null,
                parentTransactionId = null,
                isSplitParent = false,
                linkedTransactionId = null,
                isSettled = false,
                ruleId = null
            )
        )

        val csv = serializer.serializeTransactions(transactions)

        val lines = csv.lines().filter { it.isNotEmpty() }
        assertEquals(2, lines.size) // header + 1 row
        assertTrue(lines.first().startsWith("id,type,status,direction,amount"))
        assertTrue(lines.last().contains("Toko A"))
        assertTrue(lines.last().contains("Beli kopi"))
    }

    @Test
    fun serialize_transactions_escapes_comma_in_field() {
        val transactions = listOf(
            TransactionDto(
                id = 1L,
                type = TransactionType.EXPENSE,
                status = TransactionStatus.CONFIRMED,
                direction = Direction.OUT,
                amount = 25_000L,
                feeAmount = 0L,
                occurredAt = 1_700_000_000_000L,
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_000_000L,
                accountId = 1L,
                targetAccountId = null,
                categoryId = 1L,
                counterparty = "Toko, A",
                note = null,
                sourcePackage = null,
                sourceNotificationKey = null,
                dedupHash = null,
                parserKey = null,
                parentTransactionId = null,
                isSplitParent = false,
                linkedTransactionId = null,
                isSettled = false,
                ruleId = null
            )
        )

        val csv = serializer.serializeTransactions(transactions)
        val lines = csv.lines().filter { it.isNotEmpty() }
        // Field dengan koma harus di-wrap dalam kutip ganda
        assertTrue(lines.last().contains("\"Toko, A\""))
    }

    @Test
    fun serialize_empty_list_returns_header_only() {
        val csv = serializer.serializeTransactions(emptyList())
        val lines = csv.lines().filter { it.isNotEmpty() }
        assertEquals(1, lines.size)
        assertTrue(lines.first().startsWith("id,"))
    }
}
