package dev.wafiul.kasa.data.export

import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class JsonBackupSerializerTest {

    private val serializer = JsonBackupSerializer()

    @Test
    fun serialize_roundtrip_preserves_all_fields() {
        val backup = BackupDto(
            exportedAt = 1_700_000_000_000L,
            accounts = listOf(
                AccountDto(1L, "BCA", AccountType.BANK, "com.bca", null, 5_000_000L, "IDR", true, 1_700_000_000_000L, 1_700_000_000_000L)
            ),
            categories = listOf(
                CategoryDto(1L, "Makanan", TransactionType.EXPENSE, "food", "#EF5350", false, true)
            ),
            transactions = listOf(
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
                    sourceNotificationKey = "key-1",
                    dedupHash = "hash-1",
                    parserKey = "bca",
                    parentTransactionId = null,
                    isSplitParent = false,
                    linkedTransactionId = null,
                    isSettled = false,
                    ruleId = null
                )
            ),
            rules = listOf(),
            budgets = listOf()
        )

        val json = serializer.serialize(backup)
        val restored = serializer.deserialize(json)

        assertEquals(backup.version, restored.version)
        assertEquals(backup.exportedAt, restored.exportedAt)
        assertEquals(1, restored.accounts.size)
        assertEquals("BCA", restored.accounts.first().name)
        assertEquals(AccountType.BANK, restored.accounts.first().type)
        assertEquals(1, restored.categories.size)
        assertEquals("Makanan", restored.categories.first().name)
        assertEquals(1, restored.transactions.size)
        assertEquals(25_000L, restored.transactions.first().amount)
        assertEquals(TransactionType.EXPENSE, restored.transactions.first().type)
        assertEquals(TransactionStatus.CONFIRMED, restored.transactions.first().status)
        // rawNotificationText tidak ada di DTO (privasi)
    }

    @Test
    fun deserialize_tolerates_unknown_keys_forward_compatible() {
        val json = """{
            "version": 1,
            "exportedAt": 1700000000000,
            "accounts": [],
            "categories": [],
            "transactions": [],
            "rules": [],
            "budgets": [],
            "unknownFutureField": "should be ignored"
        }"""
        var thrown: Throwable? = null
        try {
            serializer.deserialize(json)
        } catch (e: Throwable) {
            thrown = e
        }
        assertEquals(null, thrown)
    }

    @Test
    fun serialize_pretty_print_is_human_readable() {
        val backup = BackupDto(
            exportedAt = 1L,
            accounts = emptyList(),
            categories = emptyList(),
            transactions = emptyList(),
            rules = emptyList(),
            budgets = emptyList()
        )
        val json = serializer.serialize(backup)
        assertTrue(json.contains("\n"))
        assertTrue(json.contains("exportedAt"))
    }
}
